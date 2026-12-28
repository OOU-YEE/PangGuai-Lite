package com.lite.shower.data

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.lite.shower.BuildConfig
import com.lite.shower.ui.screens.UpdateLogic
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed class UpdateCheckResult {
    data class Success(val release: UpdateLogic.ReleaseInfo) : UpdateCheckResult()
    data class Failure(val kind: UpdateLogic.UpdateFailureKind, val detail: String = "") : UpdateCheckResult()
}

sealed class DownloadOutcome {
    data class Success(val filePath: String, val bytes: Long) : DownloadOutcome()
    data class Failure(val kind: UpdateLogic.DownloadFailureKind, val detail: String = "") : DownloadOutcome()
}

interface UpdateDataSource {
    suspend fun fetchLatest(): UpdateCheckResult

    /** onProgress 在 IO 线程回调，UI 侧需自行切主线程并节流。 */
    suspend fun downloadApk(url: String, expectedSha256: String?, onProgress: (Long, Long) -> Unit): DownloadOutcome

    companion object {
        @Volatile
        private var debugOverride: UpdateDataSource? = null

        fun debugOverride(): UpdateDataSource? = if (BuildConfig.DEBUG) debugOverride else null

        fun setDebugOverrideForTest(source: UpdateDataSource?) {
            if (BuildConfig.DEBUG) debugOverride = source
        }
    }
}

private fun whitelistInterceptor(allow: (String) -> Boolean): Interceptor = Interceptor { chain ->
    val request = chain.request()
    if (!allow(request.url.toString())) {
        throw IOException("URL 不在白名单")
    }
    chain.proceed(request)
}

private fun notifyProgress(onProgress: (Long, Long) -> Unit, done: Long, total: Long) {
    try {
        onProgress(done, total)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Throwable) {
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
private suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
    cont.invokeOnCancellation {
        try {
            this@await.cancel()
        } catch (_: Throwable) {
        }
    }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (cont.isActive) {
                try {
                    cont.resumeWithException(e)
                } catch (_: Throwable) {
                }
            }
        }

        override fun onResponse(call: Call, response: Response) {
            cont.resume(response) { response.close() }
        }
    })
}

private fun moveAtomically(part: File, target: File) {
    try {
        Files.move(
            part.toPath(),
            target.toPath(),
            StandardCopyOption.REPLACE_EXISTING,
            StandardCopyOption.ATOMIC_MOVE
        )
    } catch (e: AtomicMoveNotSupportedException) {
        Files.move(part.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }
}

/**
 * GitHub Releases 检查与 APK 下载（独立 OkHttp 实例，不复用 QiekjClient，不带任何 Authorization/Token）。
 */
class HttpUpdateDataSource(context: Context) : UpdateDataSource {
    private val appContext: Context = context.applicationContext

    private val apiClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followSslRedirects(false)
        .addInterceptor(whitelistInterceptor { UpdateLogic.isAllowedApiUrl(it) })
        .addNetworkInterceptor(whitelistInterceptor { UpdateLogic.isAllowedApiUrl(it) })
        .build()

    private val downloadClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followSslRedirects(false)
        .addInterceptor(whitelistInterceptor { UpdateLogic.isAllowedDownloadUrl(it) })
        .addNetworkInterceptor(whitelistInterceptor { UpdateLogic.isAllowedDownloadUrl(it) })
        .build()

    @Volatile
    private var lastTag: String = ""

    override suspend fun fetchLatest(): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(UpdateLogic.LATEST_RELEASE_API)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "YuebanLite/${BuildConfig.VERSION_NAME}")
                .get()
                .build()
            apiClient.newCall(request).await().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext UpdateCheckResult.Failure(
                        UpdateLogic.UpdateFailureKind.HTTP,
                        "HTTP ${resp.code}"
                    )
                }
                val body = resp.body?.string().orEmpty()
                val info = UpdateLogic.parseLatestRelease(body)
                    ?: return@withContext UpdateCheckResult.Failure(
                        UpdateLogic.UpdateFailureKind.PARSE,
                        "发布信息解析失败"
                    )
                lastTag = info.tagName
                UpdateCheckResult.Success(info)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            coroutineContext.ensureActive()
            UpdateCheckResult.Failure(UpdateLogic.UpdateFailureKind.NETWORK, e.message ?: "网络异常")
        } catch (e: Throwable) {
            UpdateCheckResult.Failure(UpdateLogic.UpdateFailureKind.NETWORK, e.message ?: "网络异常")
        }
    }

    override suspend fun downloadApk(
        url: String,
        expectedSha256: String?,
        onProgress: (Long, Long) -> Unit
    ): DownloadOutcome = withContext(Dispatchers.IO) {
        if (!UpdateLogic.isAllowedDownloadUrl(url)) {
            return@withContext DownloadOutcome.Failure(UpdateLogic.DownloadFailureKind.BAD_URL, "URL 不在白名单")
        }
        val dir = updateDir()
            ?: return@withContext DownloadOutcome.Failure(UpdateLogic.DownloadFailureKind.IO, "无法创建下载目录")
        val rawTag = UpdateLogic.tagFromDownloadUrl(url) ?: lastTag
        val safeTag = UpdateLogic.safeTag(rawTag)
        val target = File(dir, UpdateLogic.apkFileName(safeTag))
        val part = File(dir, UpdateLogic.partFileName(safeTag, UUID.randomUUID().toString()))
        UpdateLogic.staleFilesFilter(
            dir.list()?.toList().orEmpty(),
            ownPartName = part.name,
            ownTargetName = target.name
        ).forEach { stale -> File(dir, stale).delete() }
        var completed = false
        try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "YuebanLite/${BuildConfig.VERSION_NAME}")
                .get()
                .build()
            downloadClient.newCall(request).await().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext DownloadOutcome.Failure(
                        UpdateLogic.DownloadFailureKind.HTTP,
                        "HTTP ${resp.code}"
                    )
                }
                val body = resp.body
                    ?: return@withContext DownloadOutcome.Failure(UpdateLogic.DownloadFailureKind.IO, "响应体为空")
                val total = body.contentLength()
                val digest = MessageDigest.getInstance("SHA-256")
                var downloaded = 0L
                var lastEmit = 0L
                try {
                    body.byteStream().use { input ->
                        FileOutputStream(part).use { out ->
                            val buffer = ByteArray(8192)
                            while (true) {
                                ensureActive()
                                val n = input.read(buffer)
                                if (n < 0) break
                                out.write(buffer, 0, n)
                                digest.update(buffer, 0, n)
                                downloaded += n
                                val now = System.nanoTime() / 1_000_000L
                                if (now - lastEmit >= 100L) {
                                    lastEmit = now
                                    notifyProgress(onProgress, downloaded, total)
                                }
                            }
                            out.flush()
                        }
                    }
                } catch (e: IOException) {
                    UpdateLogic.deleteOwnPart(dir, part.name)
                    coroutineContext.ensureActive()
                    return@withContext DownloadOutcome.Failure(
                        UpdateLogic.DownloadFailureKind.NETWORK,
                        e.message ?: "网络异常"
                    )
                }
                ensureActive()
                val actual = digest.digest().joinToString("") { String.format(Locale.US, "%02x", it) }
                if (!expectedSha256.isNullOrBlank() && !actual.equals(expectedSha256, ignoreCase = true)) {
                    UpdateLogic.deleteOwnPart(dir, part.name)
                    return@withContext DownloadOutcome.Failure(
                        UpdateLogic.DownloadFailureKind.CHECKSUM_MISMATCH,
                        actual
                    )
                }
                try {
                    moveAtomically(part, target)
                } catch (e: Throwable) {
                    UpdateLogic.deleteOwnPart(dir, part.name)
                    return@withContext DownloadOutcome.Failure(
                        UpdateLogic.DownloadFailureKind.IO,
                        e.message ?: "重命名失败"
                    )
                }
                completed = true
                notifyProgress(onProgress, downloaded, if (total > 0) total else downloaded)
                DownloadOutcome.Success(target.absolutePath, downloaded)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            UpdateLogic.deleteOwnPart(dir, part.name)
            coroutineContext.ensureActive()
            DownloadOutcome.Failure(UpdateLogic.DownloadFailureKind.NETWORK, e.message ?: "网络异常")
        } catch (e: Throwable) {
            UpdateLogic.deleteOwnPart(dir, part.name)
            DownloadOutcome.Failure(UpdateLogic.DownloadFailureKind.IO, e.message ?: "下载失败")
        } finally {
            if (!completed) UpdateLogic.deleteOwnPart(dir, part.name)
        }
    }

    private fun updateDir(): File? {
        val base = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: appContext.filesDir
        val dir = File(base, "update")
        if (dir.exists() || dir.mkdirs()) return dir
        val fallback = File(appContext.filesDir, "update")
        if (fallback.exists() || fallback.mkdirs()) return fallback
        return null
    }
}

/** 系统安装确认页与未知来源授权（绝不静默安装）。 */
object UpdateInstaller {
    fun canRequestInstall(context: Context): Boolean =
        UpdateLogic.canRequestInstall(Build.VERSION.SDK_INT, context.packageManager.canRequestPackageInstalls())

    fun openUnknownSourcesSettings(context: Context): Boolean = runCatching {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            "package:${context.packageName}".toUri()
        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    fun buildInstallIntent(context: Context, file: File): Intent? = runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updatefileprovider", file)
        Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }.getOrNull()

    fun launchInstall(context: Context, file: File): Boolean = runCatching {
        val intent = buildInstallIntent(context, file) ?: return false
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}
