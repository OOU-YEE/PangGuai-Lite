package com.lite.shower.ui.screens

import java.io.File
import java.net.URI
import java.util.Locale

/**
 * T11 应用内检查更新纯逻辑（无 Android View / org.json 依赖，供 JVM 直接单测）。
 * 口径约束：
 * - 解析失败 fail-safe：semver 解析不了就不提示更新；
 * - 下载地址强制 https + GitHub 域名白名单；
 * - 绝不承诺安装成功，系统安装确认页由用户操作。
 */
object UpdateLogic {
    const val REPO_OWNER = "OOU-YEE"
    const val REPO_NAME = "PangGuai-Lite"
    const val REPO_URL = "https://github.com/$REPO_OWNER/$REPO_NAME"
    const val RELEASES_URL = "$REPO_URL/releases"
    const val LATEST_RELEASE_API = "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"

    private val ALLOWED_DOWNLOAD_HOSTS = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com"
    )
    private val ALLOWED_API_HOSTS = ALLOWED_DOWNLOAD_HOSTS + "api.github.com"
    private val SAFE_TAG_INVALID = Regex("[^A-Za-z0-9._-]")

    const val STATUS_CHECKING = "检查中…"
    const val STATUS_LATEST = "已是最新"
    const val STATUS_NEWER = "发现新版本"
    const val STATUS_FAILED = "检查失败"

    enum class UpdateFailureKind { NETWORK, HTTP, PARSE, UNKNOWN }

    enum class UpdateDecision { NEWER, LATEST, IGNORE }

    enum class DownloadFailureKind { BAD_URL, NETWORK, HTTP, IO, CHECKSUM_MISMATCH }

    data class ReleaseInfo(
        val tagName: String,
        val notes: String?,
        val htmlUrl: String?,
        val apkUrl: String?,
        val apkSize: Long,
        val apkSha256: String?,
        val digestInvalid: Boolean = false
    ) {
        val hasApk: Boolean get() = !apkUrl.isNullOrBlank()
    }

    fun idleStatusText(versionName: String): String = "当前 v$versionName"

    fun failureText(kind: UpdateFailureKind): String = when (kind) {
        UpdateFailureKind.NETWORK -> "网络异常，请检查网络后重试"
        UpdateFailureKind.HTTP -> "更新服务暂时不可用，请稍后重试"
        UpdateFailureKind.PARSE -> "更新信息解析失败，请稍后重试"
        UpdateFailureKind.UNKNOWN -> "检查更新失败，请稍后重试"
    }

    fun downloadFailureText(kind: DownloadFailureKind): String = when (kind) {
        DownloadFailureKind.BAD_URL -> "下载地址不受信任，请到浏览器下载"
        DownloadFailureKind.NETWORK -> "网络异常，下载失败"
        DownloadFailureKind.HTTP -> "下载服务暂时不可用，请到浏览器下载"
        DownloadFailureKind.IO -> "写入安装包失败，请到浏览器下载"
        DownloadFailureKind.CHECKSUM_MISMATCH -> "安装包校验失败，请重新下载或到浏览器下载"
    }

    /** 容忍前缀 v/V，只接受「数字.数字.数字」，其余返回 null。 */
    fun parseSemver(tag: String): List<Int>? {
        val raw = tag.trim()
        val body = if (raw.startsWith("v") || raw.startsWith("V")) raw.substring(1) else raw
        val parts = body.split('.')
        if (parts.size != 3) return null
        val nums = parts.map { p -> if (p.isEmpty() || !p.all { it in '0'..'9' }) return null else p.toIntOrNull() ?: return null }
        return nums
    }

    fun compareVersions(a: List<Int>, b: List<Int>): Int {
        val n = minOf(a.size, b.size)
        for (i in 0 until n) {
            if (a[i] != b[i]) return if (a[i] > b[i]) 1 else -1
        }
        return a.size.compareTo(b.size)
    }

    /** 解析失败静默（IGNORE），解析成功按版本比较给出 NEWER / LATEST。 */
    fun decideUpdate(remoteTag: String, localName: String): UpdateDecision {
        val remote = parseSemver(remoteTag) ?: return UpdateDecision.IGNORE
        val local = parseSemver(localName) ?: return UpdateDecision.IGNORE
        return if (compareVersions(remote, local) > 0) UpdateDecision.NEWER else UpdateDecision.LATEST
    }

    /** digest 形如 sha256:<hex>，剥前缀小写化；缺失/格式不对返回 null。 */
    fun normalizeDigest(raw: String?): String? {
        val lower = raw?.trim()?.lowercase(Locale.US).orEmpty()
        if (lower.isEmpty() || !lower.startsWith("sha256:")) return null
        val hex = lower.removePrefix("sha256:")
        if (hex.length != 64) return null
        if (!hex.all { it in '0'..'9' || it in 'a'..'f' }) return null
        return hex
    }

    /**
     * 解析 GitHub Releases latest 响应（纯 Kotlin JSON 读取，避开 JVM org.json not-mocked）。
     * 取 assets[] 中首个 name 以 .apk 结尾的项；无 apk 时 apkUrl=null（仅浏览器入口）。
     */
    fun parseLatestRelease(json: String): ReleaseInfo? {
        val root = runCatching { JsonReader(json).parse() }.getOrNull() as? Map<*, *> ?: return null
        val tag = (root["tag_name"] as? String)?.trim().orEmpty()
        if (tag.isEmpty()) return null
        val body = root["body"] as? String
        val htmlUrl = (root["html_url"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
        val assets = root["assets"] as? List<*> ?: emptyList<Any?>()
        var apkUrl: String? = null
        var apkSize = 0L
        var apkSha: String? = null
        var digestInvalid = false
        for (item in assets) {
            val asset = item as? Map<*, *> ?: continue
            val name = (asset["name"] as? String).orEmpty()
            if (!name.lowercase(Locale.US).endsWith(".apk")) continue
            val candidateUrl = (asset["browser_download_url"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
            if (candidateUrl == null) continue
            apkUrl = candidateUrl
            apkSize = (asset["size"] as? Number)?.toLong() ?: 0L
            val digestValue = asset["digest"]
            apkSha = normalizeDigest(digestValue as? String)
            digestInvalid = digestValue != null && apkSha == null
            break
        }
        return ReleaseInfo(
            tagName = tag,
            notes = body,
            htmlUrl = htmlUrl,
            apkUrl = apkUrl,
            apkSize = apkSize,
            apkSha256 = apkSha,
            digestInvalid = digestInvalid
        )
    }

    /** 保留换行用于多行展示，折叠 \r\n/\r/\t，超长截断加省略号。 */
    fun releaseNotesPreview(body: String?, maxChars: Int = 300): String {
        if (body.isNullOrBlank()) return ""
        val normalized = body
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .replace("\t", " ")
            .lines()
            .joinToString("\n") { it.trimEnd() }
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
        if (maxChars <= 0 || normalized.length <= maxChars) return normalized
        return normalized.take(maxChars).trimEnd() + "…"
    }

    fun formatSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
        return String.format(Locale.US, "%.1f GB", mb / 1024.0)
    }

    /** >=26 需 canRequest；<26 无需授权。 */
    fun canRequestInstall(sdkInt: Int, canRequest: Boolean): Boolean =
        if (sdkInt >= 26) canRequest else true

    /** 下载 URL 必须 https 且 host 属于 GitHub 白名单（带路径/query 允许）。 */
    private fun isAllowedHttpsHost(url: String, hosts: Set<String>): Boolean {
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return false
        if (!"https".equals(uri.scheme, ignoreCase = true)) return false
        if (!uri.userInfo.isNullOrEmpty()) return false
        val host = uri.host?.lowercase(Locale.US) ?: return false
        return host in hosts
    }

    fun isAllowedDownloadUrl(url: String): Boolean = isAllowedHttpsHost(url, ALLOWED_DOWNLOAD_HOSTS)

    /** API 请求白名单：https + api.github.com 或 GitHub 资源域。 */
    fun isAllowedApiUrl(url: String): Boolean = isAllowedHttpsHost(url, ALLOWED_API_HOSTS)

    /** 文件名安全 tag：非法字符替换为下划线，空白回退 latest。 */
    fun safeTag(rawTag: String): String =
        rawTag.trim().replace(SAFE_TAG_INVALID, "_").ifBlank { "latest" }

    fun apkFileName(safeTag: String): String = "yueban-lite-$safeTag.apk"

    fun partFileName(safeTag: String, uuid: String): String = "yueban-lite-$safeTag-$uuid.apk.part"

    /** 只删除本次任务的 part 文件，不触碰目录中其他任务的文件。 */
    fun deleteOwnPart(dir: File, ownPartName: String): Boolean = File(dir, ownPartName).delete()

    /** 开始下载前可清理的旧文件：仅 .apk / .part，且排除本次的 part 与目标 apk。 */
    fun staleFilesFilter(fileNames: List<String>, ownPartName: String, ownTargetName: String = ""): List<String> =
        fileNames.filter { name ->
            (name.endsWith(".apk") || name.endsWith(".part")) &&
                name != ownPartName &&
                name != ownTargetName
        }

    /** 从 GitHub Release 下载 URL 提取 tag（/releases/download/<tag>/...），无法提取返回 null。 */
    fun tagFromDownloadUrl(url: String): String? =
        Regex("/releases/download/([^/?#]+)").find(url)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }

    /** 浏览器兜底：仅接受 github.com 的 https 页面，否则退回仓库 Releases 页常量。 */
    fun browserFallbackUrl(htmlUrl: String?): String {
        val u = htmlUrl?.trim().orEmpty()
        return if (u.startsWith("https://github.com/")) u else RELEASES_URL
    }

    private class JsonReader(private val s: String) {
        private var pos = 0

        fun parse(): Any? {
            skipWs()
            val v = readValue()
            skipWs()
            require(pos == s.length) { "Trailing JSON content" }
            return v
        }

        private fun skipWs() {
            while (pos < s.length && s[pos].isWhitespace()) pos++
        }

        private fun readValue(): Any? {
            skipWs()
            require(pos < s.length) { "Unexpected end of JSON" }
            return when (s[pos]) {
                '"' -> readString()
                '{' -> readObject()
                '[' -> readArray()
                't' -> readLiteral("true", true)
                'f' -> readLiteral("false", false)
                'n' -> readLiteral("null", null)
                else -> readNumber()
            }
        }

        private fun readObject(): Map<String, Any?> {
            val map = LinkedHashMap<String, Any?>()
            pos++
            skipWs()
            if (pos < s.length && s[pos] == '}') {
                pos++
                return map
            }
            while (pos < s.length) {
                skipWs()
                val key = readString()
                skipWs()
                require(pos < s.length && s[pos] == ':') { "Expected ':'" }
                pos++
                map[key] = readValue()
                skipWs()
                when {
                    pos < s.length && s[pos] == ',' -> pos++
                    pos < s.length && s[pos] == '}' -> {
                        pos++
                        return map
                    }
                    else -> throw IllegalArgumentException("Expected ',' or '}'")
                }
            }
            throw IllegalArgumentException("Unclosed object")
        }

        private fun readArray(): List<Any?> {
            val list = ArrayList<Any?>()
            pos++
            skipWs()
            if (pos < s.length && s[pos] == ']') {
                pos++
                return list
            }
            while (pos < s.length) {
                list.add(readValue())
                skipWs()
                when {
                    pos < s.length && s[pos] == ',' -> pos++
                    pos < s.length && s[pos] == ']' -> {
                        pos++
                        return list
                    }
                    else -> throw IllegalArgumentException("Expected ',' or ']'")
                }
            }
            throw IllegalArgumentException("Unclosed array")
        }

        private fun readString(): String {
            require(pos < s.length && s[pos] == '"') { "Expected string" }
            pos++
            val sb = StringBuilder()
            while (pos < s.length) {
                val c = s[pos++]
                if (c == '"') return sb.toString()
                if (c == '\\') {
                    require(pos < s.length) { "Bad escape" }
                    when (val e = s[pos++]) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            require(pos + 4 <= s.length) { "Bad unicode escape" }
                            sb.append(s.substring(pos, pos + 4).toInt(16).toChar())
                            pos += 4
                        }
                        else -> throw IllegalArgumentException("Unknown escape $e")
                    }
                } else {
                    sb.append(c)
                }
            }
            throw IllegalArgumentException("Unclosed string")
        }

        private fun readNumber(): Any {
            val start = pos
            while (pos < s.length && (s[pos].isDigit() || s[pos] == '-' || s[pos] == '+' || s[pos] == '.' || s[pos] == 'e' || s[pos] == 'E')) {
                pos++
            }
            val text = s.substring(start, pos)
            require(text.isNotEmpty()) { "Expected value" }
            if (text.any { it == '.' || it == 'e' || it == 'E' }) {
                return text.toDoubleOrNull() ?: throw IllegalArgumentException("Bad number")
            }
            return text.toLongOrNull() ?: throw IllegalArgumentException("Bad number")
        }

        private fun readLiteral(literal: String, value: Any?): Any? {
            require(s.startsWith(literal, pos)) { "Expected $literal" }
            pos += literal.length
            return value
        }
    }
}
