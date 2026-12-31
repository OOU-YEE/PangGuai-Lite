package com.lite.shower

import com.lite.shower.ui.screens.UpdateLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class UpdateLogicTest {

    private val fullReleaseJson = """
        {
          "tag_name": "v0.1.3",
          "name": "v0.1.3",
          "body": "## 更新内容\r\n- 新增检查更新\t完成\r\n- 修复若干问题",
          "html_url": "https://github.com/OOU-YEE/PangGuai-Lite/releases/tag/v0.1.3",
          "assets": [
            {
              "name": "checksums.txt",
              "browser_download_url": "https://github.com/OOU-YEE/PangGuai-Lite/releases/download/v0.1.3/checksums.txt",
              "size": 128
            },
            {
              "name": "yueban-lite-0.1.3.apk",
              "browser_download_url": "https://github.com/OOU-YEE/PangGuai-Lite/releases/download/v0.1.3/yueban-lite-0.1.3.apk",
              "size": 30550017,
              "digest": "sha256:ABCDEF0123456789ABCDEF0123456789ABCDEF0123456789ABCDEF0123456789"
            }
          ]
        }
    """.trimIndent()

    @Test
    fun parseSemverAcceptsVPrefixAndPlain() {
        assertEquals(listOf(1, 2, 3), UpdateLogic.parseSemver("v1.2.3"))
        assertEquals(listOf(1, 2, 3), UpdateLogic.parseSemver("1.2.3"))
        assertEquals(listOf(2, 0, 1), UpdateLogic.parseSemver("V2.0.1"))
        assertEquals(listOf(0, 1, 12), UpdateLogic.parseSemver(" v0.1.12 "))
    }

    @Test
    fun parseSemverRejectsMalformed() {
        assertNull(UpdateLogic.parseSemver("1.2"))
        assertNull(UpdateLogic.parseSemver("1.2.3.4"))
        assertNull(UpdateLogic.parseSemver("abc"))
        assertNull(UpdateLogic.parseSemver(""))
        assertNull(UpdateLogic.parseSemver("v1.2.x"))
        assertNull(UpdateLogic.parseSemver("1.2.3-beta"))
        assertNull(UpdateLogic.parseSemver("v"))
    }

    @Test
    fun compareVersionsOrdersNumerically() {
        assertEquals(-1, UpdateLogic.compareVersions(listOf(1, 2, 3), listOf(1, 2, 4)))
        assertEquals(1, UpdateLogic.compareVersions(listOf(2, 0, 0), listOf(1, 9, 9)))
        assertEquals(0, UpdateLogic.compareVersions(listOf(0, 1, 2), listOf(0, 1, 2)))
        assertEquals(1, UpdateLogic.compareVersions(listOf(0, 10, 0), listOf(0, 9, 9)))
    }

    @Test
    fun parseLatestReleaseReadsAllFieldsAndPicksApkAsset() {
        val info = UpdateLogic.parseLatestRelease(fullReleaseJson)
        assertEquals("v0.1.3", info?.tagName)
        assertTrue(info?.notes!!.contains("新增检查更新"))
        assertEquals("https://github.com/OOU-YEE/PangGuai-Lite/releases/tag/v0.1.3", info.htmlUrl)
        assertEquals(
            "https://github.com/OOU-YEE/PangGuai-Lite/releases/download/v0.1.3/yueban-lite-0.1.3.apk",
            info.apkUrl
        )
        assertEquals(30550017L, info.apkSize)
        assertEquals("abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789", info.apkSha256)
        assertTrue(info.hasApk)
    }

    @Test
    fun parseLatestReleaseWithoutAssetsHasNoApk() {
        val info = UpdateLogic.parseLatestRelease(
            """{"tag_name":"v0.1.3","body":"notes","html_url":"https://github.com/OOU-YEE/PangGuai-Lite/releases/tag/v0.1.3","assets":[]}"""
        )
        assertEquals("v0.1.3", info?.tagName)
        assertFalse(info!!.hasApk)
        assertNull(info.apkUrl)
        assertNull(info.apkSha256)
    }

    @Test
    fun parseLatestReleaseAssetsWithoutApkHasNoApk() {
        val info = UpdateLogic.parseLatestRelease(
            """{"tag_name":"v0.1.3","assets":[{"name":"notes.txt","browser_download_url":"https://github.com/x/notes.txt","size":10}]}"""
        )
        assertFalse(info!!.hasApk)
        assertNull(info.apkUrl)
    }

    @Test
    fun parseLatestReleaseDigestMissingOrNullBecomesNull() {
        val missing = UpdateLogic.parseLatestRelease(
            """{"tag_name":"v0.1.3","assets":[{"name":"a.apk","browser_download_url":"https://github.com/a.apk","size":10}]}"""
        )
        val explicitNull = UpdateLogic.parseLatestRelease(
            """{"tag_name":"v0.1.3","assets":[{"name":"a.apk","browser_download_url":"https://github.com/a.apk","size":10,"digest":null}]}"""
        )
        assertNull(missing?.apkSha256)
        assertNull(explicitNull?.apkSha256)
        assertTrue(missing!!.hasApk)
    }

    @Test
    fun parseLatestReleaseDigestUppercaseAndPrefixStripped() {
        val info = UpdateLogic.parseLatestRelease(
            """{"tag_name":"v0.1.3","assets":[{"name":"a.apk","browser_download_url":"https://github.com/a.apk","size":10,"digest":"SHA256:0123456789ABCDEF0123456789ABCDEF0123456789ABCDEF0123456789ABCDEF"}]}"""
        )
        assertEquals("0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef", info?.apkSha256)
    }

    @Test
    fun parseLatestReleaseInvalidDigestBecomesNull() {
        val wrongAlgo = UpdateLogic.parseLatestRelease(
            """{"tag_name":"v0.1.3","assets":[{"name":"a.apk","browser_download_url":"https://github.com/a.apk","size":10,"digest":"md5:0123456789abcdef0123456789abcdef"}]}"""
        )
        val shortHex = UpdateLogic.parseLatestRelease(
            """{"tag_name":"v0.1.3","assets":[{"name":"a.apk","browser_download_url":"https://github.com/a.apk","size":10,"digest":"sha256:abc"}]}"""
        )
        assertNull(wrongAlgo?.apkSha256)
        assertNull(shortHex?.apkSha256)
    }

    @Test
    fun parseLatestReleaseRejectsMalformedJsonOrMissingTag() {
        assertNull(UpdateLogic.parseLatestRelease("not json"))
        assertNull(UpdateLogic.parseLatestRelease("""{"body":"no tag"}"""))
        assertNull(UpdateLogic.parseLatestRelease("""{"tag_name":""}"""))
        assertNull(UpdateLogic.parseLatestRelease("[]"))
    }

    @Test
    fun releaseNotesPreviewFoldsLineBreaksAndTabs() {
        assertEquals("line1\nline2 end", UpdateLogic.releaseNotesPreview("line1\r\nline2\tend"))
        assertEquals("a\nb", UpdateLogic.releaseNotesPreview("a\rb"))
        assertEquals("", UpdateLogic.releaseNotesPreview(null))
        assertEquals("", UpdateLogic.releaseNotesPreview("   \n  "))
    }

    @Test
    fun releaseNotesPreviewTruncatesWithEllipsis() {
        val longText = "x".repeat(400)
        val preview = UpdateLogic.releaseNotesPreview(longText, maxChars = 300)
        assertEquals(301, preview.length)
        assertTrue(preview.endsWith("…"))
        assertEquals(300, preview.removeSuffix("…").length)
        val exact = "y".repeat(300)
        assertEquals(exact, UpdateLogic.releaseNotesPreview(exact, maxChars = 300))
    }

    @Test
    fun formatSizeBoundaries() {
        assertEquals("0 B", UpdateLogic.formatSize(0))
        assertEquals("0 B", UpdateLogic.formatSize(-5))
        assertEquals("1023 B", UpdateLogic.formatSize(1023))
        assertEquals("1.0 KB", UpdateLogic.formatSize(1024))
        assertEquals("1.5 KB", UpdateLogic.formatSize(1536))
        assertEquals("1.0 MB", UpdateLogic.formatSize(1024L * 1024L))
        assertEquals("5.0 MB", UpdateLogic.formatSize(5L * 1024L * 1024L))
    }

    @Test
    fun canRequestInstallRequiresPermissionFromApi26() {
        assertFalse(UpdateLogic.canRequestInstall(26, false))
        assertTrue(UpdateLogic.canRequestInstall(26, true))
        assertFalse(UpdateLogic.canRequestInstall(33, false))
        assertTrue(UpdateLogic.canRequestInstall(25, false))
    }

    @Test
    fun downloadUrlWhitelistRejectsHttpAndEvilHosts() {
        assertFalse(UpdateLogic.isAllowedDownloadUrl("http://github.com/OOU-YEE/PangGuai-Lite/releases/download/v1/a.apk"))
        assertFalse(UpdateLogic.isAllowedDownloadUrl("https://evil.com/a.apk"))
        assertFalse(UpdateLogic.isAllowedDownloadUrl("https://github.com.evil.com/a.apk"))
        assertFalse(UpdateLogic.isAllowedDownloadUrl("https://evil.com/github.com/a.apk"))
        assertFalse(UpdateLogic.isAllowedDownloadUrl("https://github.com@evil.com/a.apk"))
        assertFalse(UpdateLogic.isAllowedDownloadUrl(""))
        assertFalse(UpdateLogic.isAllowedDownloadUrl("not a url"))
    }

    @Test
    fun downloadUrlWhitelistAcceptsThreeGithubHostsWithPathAndQuery() {
        assertTrue(UpdateLogic.isAllowedDownloadUrl("https://github.com/OOU-YEE/PangGuai-Lite/releases/download/v1/a.apk"))
        assertTrue(UpdateLogic.isAllowedDownloadUrl("https://objects.githubusercontent.com/github-production-release-asset/1/a.apk?sig=abc&x=1"))
        assertTrue(UpdateLogic.isAllowedDownloadUrl("https://release-assets.githubusercontent.com/github-production-release-asset/1/a.apk?X-Amz-Signature=xyz"))
        assertTrue(UpdateLogic.isAllowedDownloadUrl("https://GITHUB.COM/OOU-YEE/PangGuai-Lite/releases/download/v1/a.apk"))
    }

    @Test
    fun tagFromDownloadUrlExtractsReleaseTag() {
        assertEquals(
            "v9.9.9",
            UpdateLogic.tagFromDownloadUrl("https://github.com/OOU-YEE/PangGuai-Lite/releases/download/v9.9.9/yueban-lite-9.9.9.apk")
        )
        assertEquals(
            "v1.2.3-rc1",
            UpdateLogic.tagFromDownloadUrl("https://objects.githubusercontent.com/x/releases/download/v1.2.3-rc1/a.apk?sig=1")
        )
        assertNull(UpdateLogic.tagFromDownloadUrl("https://github.com/OOU-YEE/PangGuai-Lite/releases/latest"))
        assertNull(UpdateLogic.tagFromDownloadUrl(""))
    }

    @Test
    fun normalizeDigestValidatesSha256Format() {
        assertEquals("a".repeat(64), UpdateLogic.normalizeDigest("sha256:" + "A".repeat(64)))
        assertNull(UpdateLogic.normalizeDigest(null))
        assertNull(UpdateLogic.normalizeDigest(""))
        assertNull(UpdateLogic.normalizeDigest("sha256:"))
        assertNull(UpdateLogic.normalizeDigest("sha256:" + "a".repeat(63)))
        assertNull(UpdateLogic.normalizeDigest("sha256:" + "g".repeat(64)))
        assertNull(UpdateLogic.normalizeDigest("a".repeat(64)))
    }

    @Test
    fun browserFallbackOnlyAcceptsGithubHttpsPages() {
        val gh = "https://github.com/OOU-YEE/PangGuai-Lite/releases/tag/v0.1.3"
        assertEquals(gh, UpdateLogic.browserFallbackUrl(gh))
        assertEquals(UpdateLogic.RELEASES_URL, UpdateLogic.browserFallbackUrl(null))
        assertEquals(UpdateLogic.RELEASES_URL, UpdateLogic.browserFallbackUrl("https://evil.com/release"))
        assertEquals(UpdateLogic.RELEASES_URL, UpdateLogic.browserFallbackUrl("http://github.com/OOU-YEE/PangGuai-Lite"))
    }

    @Test
    fun statusTextsAreCentralized() {
        assertEquals("当前 v0.1.2", UpdateLogic.idleStatusText("0.1.2"))
        assertEquals("检查中…", UpdateLogic.STATUS_CHECKING)
        assertEquals("已是最新", UpdateLogic.STATUS_LATEST)
        assertEquals("发现新版本", UpdateLogic.STATUS_NEWER)
        assertEquals("检查失败", UpdateLogic.STATUS_FAILED)
    }

    @Test
    fun decideUpdateFailsSafeSilently() {
        assertEquals(UpdateLogic.UpdateDecision.IGNORE, UpdateLogic.decideUpdate("nightly", "0.1.2"))
        assertEquals(UpdateLogic.UpdateDecision.IGNORE, UpdateLogic.decideUpdate("v0.1.3", "dev"))
        assertEquals(UpdateLogic.UpdateDecision.IGNORE, UpdateLogic.decideUpdate("", ""))
        assertEquals(UpdateLogic.UpdateDecision.NEWER, UpdateLogic.decideUpdate("v0.1.3", "0.1.2"))
        assertEquals(UpdateLogic.UpdateDecision.LATEST, UpdateLogic.decideUpdate("v0.1.2", "0.1.2"))
        assertEquals(UpdateLogic.UpdateDecision.LATEST, UpdateLogic.decideUpdate("v0.1.1", "0.1.2"))
    }

    @Test
    fun parseLatestReleaseDigestInvalidStates() {
        val missing = UpdateLogic.parseLatestRelease(
            """{"tag_name":"v0.1.3","assets":[{"name":"a.apk","browser_download_url":"https://github.com/a.apk","size":10}]}"""
        )
        val explicitNull = UpdateLogic.parseLatestRelease(
            """{"tag_name":"v0.1.3","assets":[{"name":"a.apk","browser_download_url":"https://github.com/a.apk","size":10,"digest":null}]}"""
        )
        val invalid = UpdateLogic.parseLatestRelease(
            """{"tag_name":"v0.1.3","assets":[{"name":"a.apk","browser_download_url":"https://github.com/a.apk","size":10,"digest":"md5:abc"}]}"""
        )
        val empty = UpdateLogic.parseLatestRelease(
            """{"tag_name":"v0.1.3","assets":[{"name":"a.apk","browser_download_url":"https://github.com/a.apk","size":10,"digest":""}]}"""
        )
        val valid = UpdateLogic.parseLatestRelease(
            """{"tag_name":"v0.1.3","assets":[{"name":"a.apk","browser_download_url":"https://github.com/a.apk","size":10,"digest":"sha256:${"A".repeat(64)}"}]}"""
        )
        assertFalse(missing!!.digestInvalid)
        assertNull(missing.apkSha256)
        assertFalse(explicitNull!!.digestInvalid)
        assertNull(explicitNull.apkSha256)
        assertTrue(invalid!!.digestInvalid)
        assertNull(invalid.apkSha256)
        assertTrue(empty!!.digestInvalid)
        assertFalse(valid!!.digestInvalid)
        assertEquals("a".repeat(64), valid.apkSha256)
    }

    @Test
    fun parseLatestReleaseSkipsApkAssetWithoutUrlAndUsesNext() {
        val info = UpdateLogic.parseLatestRelease(
            """
            {"tag_name":"v0.1.3","assets":[
              {"name":"first.apk","size":1},
              {"name":"second.apk","browser_download_url":"https://github.com/OOU-YEE/PangGuai-Lite/releases/download/v0.1.3/second.apk","size":2048,"digest":"sha256:${"b".repeat(64)}"}
            ]}
            """.trimIndent()
        )
        assertEquals(
            "https://github.com/OOU-YEE/PangGuai-Lite/releases/download/v0.1.3/second.apk",
            info?.apkUrl
        )
        assertEquals(2048L, info?.apkSize)
        assertEquals("b".repeat(64), info?.apkSha256)
        assertFalse(info!!.digestInvalid)
    }

    @Test
    fun apiAndDownloadWhitelistsAreSeparate() {
        assertTrue(UpdateLogic.isAllowedApiUrl(UpdateLogic.LATEST_RELEASE_API))
        assertTrue(UpdateLogic.isAllowedApiUrl("https://github.com/OOU-YEE/PangGuai-Lite/releases/latest"))
        assertTrue(UpdateLogic.isAllowedApiUrl("https://objects.githubusercontent.com/x"))
        assertTrue(UpdateLogic.isAllowedApiUrl("https://release-assets.githubusercontent.com/x"))
        assertFalse(UpdateLogic.isAllowedApiUrl("http://api.github.com/repos/OOU-YEE/PangGuai-Lite/releases/latest"))
        assertFalse(UpdateLogic.isAllowedApiUrl("https://api.github.com.evil.com/x"))
        assertFalse(UpdateLogic.isAllowedApiUrl("https://api.github.com@evil.com/x"))
        assertFalse(UpdateLogic.isAllowedApiUrl("https://evil.com/x"))
        assertFalse(UpdateLogic.isAllowedApiUrl(""))
        assertFalse(UpdateLogic.isAllowedDownloadUrl("https://api.github.com/repos/OOU-YEE/PangGuai-Lite/releases/latest"))
    }

    @Test
    fun partFileNameIsUniqueAndSafeTagSanitized() {
        val a = UpdateLogic.partFileName("v9.9.9", "uuid-a")
        val b = UpdateLogic.partFileName("v9.9.9", "uuid-b")
        assertEquals("yueban-lite-v9.9.9-uuid-a.apk.part", a)
        assertEquals("yueban-lite-v9.9.9-uuid-b.apk.part", b)
        assertNotEquals(a, b)
        assertEquals("v9_9_9", UpdateLogic.safeTag("v9/9:9"))
        assertEquals("v1.2.3-rc_1", UpdateLogic.safeTag(" v1.2.3-rc/1 "))
        assertEquals("latest", UpdateLogic.safeTag("   "))
        assertEquals("yueban-lite-v9.9.9.apk", UpdateLogic.apkFileName("v9.9.9"))
    }

    @Test
    fun staleFilesFilterKeepsOwnFilesAndCleansOnlyStaleApks() {
        val ownPart = "yueban-lite-v9.9.9-uuid-b.apk.part"
        val ownTarget = "yueban-lite-v9.9.9.apk"
        val names = listOf(
            "yueban-lite-v9.9.9-uuid-a.apk.part",
            "yueban-lite-v9.8.0.apk",
            ownPart,
            ownTarget,
            "notes.txt"
        )
        assertEquals(
            listOf("yueban-lite-v9.9.9-uuid-a.apk.part", "yueban-lite-v9.8.0.apk"),
            UpdateLogic.staleFilesFilter(names, ownPartName = ownPart, ownTargetName = ownTarget)
        )
        assertEquals(
            listOf("yueban-lite-v9.9.9-uuid-a.apk.part"),
            UpdateLogic.staleFilesFilter(listOf(ownPart, "yueban-lite-v9.9.9-uuid-a.apk.part"), ownPartName = ownPart)
        )
    }

    @Test
    fun cleanupOwnPartDoesNotDeleteOtherTaskPart() {
        val dir = Files.createTempDirectory("update-cleanup").toFile()
        try {
            val own = File(dir, "yueban-lite-v9.9.9-uuid-a.apk.part").apply { writeText("own") }
            val other = File(dir, "yueban-lite-v9.9.9-uuid-b.apk.part").apply { writeText("other") }
            assertTrue(UpdateLogic.deleteOwnPart(dir, own.name))
            assertFalse(own.exists())
            assertTrue(other.exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    // ========== 批次 3（N-k）：真实 GitHub Releases 形状与解析边界回归 ==========
    // fixture 均为离线手写的 GitHub Releases latest 响应形状（脱敏），不向网络抓取。
    // 覆盖段落：A 真实形状与字段隔离 / B 转义·Unicode·URL / C assets·size·digest 边界 /
    //           D notes 与畸形 JSON fail-safe。只锁定 UpdateLogic.kt 现状，不改解析行为。

    private fun parseApkJson(
        name: String = "a.apk",
        url: String = "https://github.com/OOU-YEE/PangGuai-Lite/releases/download/v0.1.6/a.apk",
        extraFields: String = ""
    ): UpdateLogic.ReleaseInfo? =
        UpdateLogic.parseLatestRelease(
            """{"tag_name":"v0.1.6","assets":[{"name":"$name","browser_download_url":"$url"$extraFields}]}"""
        )

    private fun jsonString(s: String): String {
        val sb = StringBuilder("\"")
        for (c in s) {
            when (c) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> sb.append(c)
            }
        }
        sb.append('"')
        return sb.toString()
    }

    // ---------- A. 真实形状与字段隔离 ----------

    @Test
    fun parseLatestReleaseRealGithubShapeFieldsAndNestedIsolation() {
        val json = """
            {
              "url": "https://api.github.com/repos/OOU-YEE/PangGuai-Lite/releases/77",
              "assets_url": "https://api.github.com/repos/OOU-YEE/PangGuai-Lite/releases/77/assets",
              "upload_url": "https://uploads.github.com/repos/OOU-YEE/PangGuai-Lite/releases/77/assets{?name,label}",
              "html_url": "https://github.com/OOU-YEE/PangGuai-Lite/releases/tag/v0.1.6",
              "id": 123456789012,
              "author": {
                "login": "OOU-YEE",
                "id": 9001,
                "avatar_url": "https://avatars.githubusercontent.com/u/9001?v=4",
                "html_url": "https://evil.example/author-html-url-sentinel",
                "tag_name": "sentinel-author-tag",
                "body": "sentinel-author-body",
                "assets": [
                  {
                    "name": "sentinel.apk",
                    "browser_download_url": "https://evil.example/sentinel.apk",
                    "size": 1
                  }
                ],
                "site_admin": false,
                "bio": null,
                "extra": {"nested": ["x", 2, true, null, {"deep": [1]}]}
              },
              "node_id": "RE_kwDOAbcD",
              "tag_name": "v0.1.6",
              "target_commitish": "main",
              "name": "月半Lite v0.1.6",
              "draft": false,
              "immutable": true,
              "prerelease": false,
              "created_at": "2026-12-30T01:02:03Z",
              "updated_at": "2026-12-30T01:02:04Z",
              "published_at": "2026-12-30T01:02:05Z",
              "assets": [
                {
                  "url": "https://api.github.com/repos/OOU-YEE/PangGuai-Lite/releases/assets/501",
                  "id": 501,
                  "node_id": "RA_kwDOAbcD",
                  "name": "checksums.txt",
                  "label": "",
                  "uploader": {
                    "login": "OOU-YEE",
                    "id": 9001,
                    "tag_name": "sentinel-uploader-tag",
                    "body": "sentinel-uploader-body",
                    "html_url": "https://evil.example/uploader",
                    "assets": []
                  },
                  "content_type": "text/plain; charset=utf-8",
                  "state": "uploaded",
                  "size": 128,
                  "download_count": 3,
                  "created_at": "2026-12-30T01:02:06Z",
                  "updated_at": "2026-12-30T01:02:07Z",
                  "browser_download_url": "https://github.com/OOU-YEE/PangGuai-Lite/releases/download/v0.1.6/checksums.txt",
                  "digest": "sha256:BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB"
                },
                {
                  "url": "https://api.github.com/repos/OOU-YEE/PangGuai-Lite/releases/assets/502",
                  "id": 502,
                  "node_id": "RA_kwDOAbcE",
                  "name": "yueban-lite-0.1.6.apk",
                  "label": "android apk",
                  "uploader": {"login": "OOU-YEE", "id": 9001, "type": "User", "site_admin": false},
                  "content_type": "application/vnd.android.package-archive",
                  "state": "uploaded",
                  "size": 30550123,
                  "download_count": 12,
                  "created_at": "2026-12-30T01:02:08Z",
                  "updated_at": "2026-12-30T01:02:09Z",
                  "browser_download_url": "https://github.com/OOU-YEE/PangGuai-Lite/releases/download/v0.1.6/yueban-lite-0.1.6.apk",
                  "digest": "sha256:A1B2C3D4A1B2C3D4A1B2C3D4A1B2C3D4A1B2C3D4A1B2C3D4A1B2C3D4A1B2C3D4"
                }
              ],
              "tarball_url": "https://api.github.com/repos/OOU-YEE/PangGuai-Lite/tarball/v0.1.6",
              "zipball_url": "https://api.github.com/repos/OOU-YEE/PangGuai-Lite/zipball/v0.1.6",
              "body": "## 更新内容\r\n- 支持 中文 与 🚀 表情\r\n- tab\there"
            }
        """.trimIndent()

        val info = UpdateLogic.parseLatestRelease(json)!!
        assertEquals("v0.1.6", info.tagName)
        assertEquals("## 更新内容\r\n- 支持 中文 与 🚀 表情\r\n- tab\there", info.notes)
        assertEquals(
            "https://github.com/OOU-YEE/PangGuai-Lite/releases/tag/v0.1.6",
            info.htmlUrl
        )
        assertEquals(
            "https://github.com/OOU-YEE/PangGuai-Lite/releases/download/v0.1.6/yueban-lite-0.1.6.apk",
            info.apkUrl
        )
        assertEquals(30550123L, info.apkSize)
        assertEquals("a1b2c3d4".repeat(8), info.apkSha256)
        assertFalse(info.digestInvalid)
        assertTrue(info.hasApk)
        // ReleaseInfo 无 apkName 字段：资产名体现在 apkUrl，安装包文件名由 tag 经 safeTag 派生
        assertTrue(info.apkUrl!!.endsWith("/yueban-lite-0.1.6.apk"))
        assertEquals("yueban-lite-v0.1.6.apk", UpdateLogic.apkFileName(UpdateLogic.safeTag(info.tagName)))

        // 嵌套 author/uploader 中的同名哨兵不得被误取
        assertEquals("v0.1.6", info.tagName)
        assertNotEquals("sentinel-author-tag", info.tagName)
        assertEquals("https://github.com/OOU-YEE/PangGuai-Lite/releases/tag/v0.1.6", info.htmlUrl)
        assertFalse(info.notes!!.contains("sentinel-author-body"))
        assertFalse(info.notes!!.contains("sentinel-uploader-body"))
        assertFalse(info.apkUrl!!.contains("evil.example"))
        assertFalse(info.apkUrl!!.contains("sentinel.apk"))
        // checksums.txt 自带合法 digest，不得被当作 apk 的 digest
        assertNotEquals("b".repeat(64), info.apkSha256)
        assertEquals("a1b2c3d4".repeat(8), info.apkSha256)
    }

    @Test
    fun parseLatestReleaseOptionalFieldTypesAndTagTrimming() {
        // body 缺失 / null / 非字符串 → notes = null
        assertNull(UpdateLogic.parseLatestRelease("""{"tag_name":"v0.2.0"}""")!!.notes)
        assertNull(UpdateLogic.parseLatestRelease("""{"tag_name":"v0.2.0","body":null}""")!!.notes)
        assertNull(UpdateLogic.parseLatestRelease("""{"tag_name":"v0.2.0","body":123}""")!!.notes)
        assertNull(UpdateLogic.parseLatestRelease("""{"tag_name":"v0.2.0","body":true}""")!!.notes)
        assertNull(UpdateLogic.parseLatestRelease("""{"tag_name":"v0.2.0","body":{"md":"x"}}""")!!.notes)
        assertNull(UpdateLogic.parseLatestRelease("""{"tag_name":"v0.2.0","body":["x"]}""")!!.notes)

        // html_url 缺失 / 空白 / 非字符串 → htmlUrl = null，浏览器兜底仍回仓库 Releases 页
        assertNull(UpdateLogic.parseLatestRelease("""{"tag_name":"v0.2.0"}""")!!.htmlUrl)
        assertNull(UpdateLogic.parseLatestRelease("""{"tag_name":"v0.2.0","html_url":null}""")!!.htmlUrl)
        assertNull(UpdateLogic.parseLatestRelease("""{"tag_name":"v0.2.0","html_url":"   "}""")!!.htmlUrl)
        assertNull(UpdateLogic.parseLatestRelease("""{"tag_name":"v0.2.0","html_url":false}""")!!.htmlUrl)
        assertNull(UpdateLogic.parseLatestRelease("""{"tag_name":"v0.2.0","html_url":{"url":"https://github.com/x"}}""")!!.htmlUrl)
        assertEquals(UpdateLogic.RELEASES_URL, UpdateLogic.browserFallbackUrl(null))
        val blankHtml = UpdateLogic.parseLatestRelease("""{"tag_name":"v0.2.0","html_url":"   "}""")!!
        assertEquals(UpdateLogic.RELEASES_URL, UpdateLogic.browserFallbackUrl(blankHtml.htmlUrl))
        val okHtml = UpdateLogic.parseLatestRelease(
            """{"tag_name":"v0.2.0","html_url":"  https://github.com/OOU-YEE/PangGuai-Lite/releases/tag/v0.2.0  "}"""
        )!!
        assertEquals("https://github.com/OOU-YEE/PangGuai-Lite/releases/tag/v0.2.0", okHtml.htmlUrl)

        // tag_name 首尾空白 trim；非字符串 / 空串 / 纯空白 → null
        assertEquals("v0.2.1", UpdateLogic.parseLatestRelease("""{"tag_name":"  v0.2.1  "}""")!!.tagName)
        assertNull(UpdateLogic.parseLatestRelease("""{"tag_name":123}"""))
        assertNull(UpdateLogic.parseLatestRelease("""{"tag_name":true}"""))
        assertNull(UpdateLogic.parseLatestRelease("""{"tag_name":null}"""))
        assertNull(UpdateLogic.parseLatestRelease("""{"tag_name":["v0.2.1"]}"""))
        assertNull(UpdateLogic.parseLatestRelease("""{"tag_name":{"name":"v0.2.1"}}"""))
        assertNull(UpdateLogic.parseLatestRelease("""{"tag_name":" \t "}"""))
    }

    @Test
    fun parseLatestReleaseIgnoresDraftAndPrereleaseFlags() {
        // 既有设计登记：parseLatestRelease 不读 draft/prerelease，依赖 /releases/latest 平台保证。
        // 本用例仅锁定解析器现状，不代表上层应展示 draft/prerelease Release。
        val info = UpdateLogic.parseLatestRelease(
            """
            {"tag_name":"v0.9.0","draft":true,"prerelease":true,"html_url":"https://github.com/OOU-YEE/PangGuai-Lite/releases/tag/v0.9.0",
             "assets":[{"name":"a.apk","browser_download_url":"https://github.com/OOU-YEE/PangGuai-Lite/releases/download/v0.9.0/a.apk","size":10}]}
            """.trimIndent()
        )!!
        assertEquals("v0.9.0", info.tagName)
        assertEquals(10L, info.apkSize)
        assertTrue(info.hasApk)
    }

    // ---------- B. 转义、Unicode 与 URL ----------

    @Test
    fun parseLatestReleaseJsonEscapesAndUnicode() {
        // 必须用 raw string，否则 Kotlin 编译器先解码 \uXXXX，测试会绕过 JsonReader.readString 的 \u 分支
        val json = """{"tag_name":"  v0.2.0\u002drc  ","body":"q\"q b\\b s\/s bs\b ff\f nl\n cr\r tab\t \u4e2d\u4E2D pair\ud83d\ude80 lit\\u4e2d combo\\\""}"""
        val info = UpdateLogic.parseLatestRelease(json)!!
        assertEquals("v0.2.0-rc", info.tagName)
        val expected = "q\"q b\\b s/s bs\u0008 ff\u000C nl\n cr\r tab\t 中中 pair\uD83D\uDE80 lit\\u4e2d combo\\\""
        assertEquals(expected, info.notes)
        // 代理对按 UTF-16 码元对断言（2 个 char），不按代码点计数
        assertTrue(info.notes!!.contains("\uD83D\uDE80"))
        assertEquals(2, "\uD83D\uDE80".length)
        // \\u4e2d 保持字面 6 字符，不被二次解码
        assertTrue(info.notes!!.contains("lit\\u4e2d"))
        assertFalse(info.notes!!.contains("lit中"))
    }

    @Test
    fun parseLatestReleaseDownloadUrlQueryAndEscapesPreserved() {
        // URL 中 \u0026 解码为 &，\/ 解码为 /；查询串逐字节保留（%2F、#、X-Amz-*），仅 trim 首尾空白
        val json = """
            {"tag_name":"v0.1.6","assets":[{"name":"a.apk","size":10,
             "browser_download_url":"  https:\/\/objects.githubusercontent.com\/github-production-release-asset\/1\/a.apk?X-Amz-Algorithm=AWS4-HMAC-SHA256\u0026X-Amz-Signature=deadbeef\u0026X-Amz-Expires=300\u0026sig=abc\u0026x=%2Fkeep%2F#frag  "}]}
        """.trimIndent()
        val info = UpdateLogic.parseLatestRelease(json)!!
        val expected = "https://objects.githubusercontent.com/github-production-release-asset/1/a.apk?X-Amz-Algorithm=AWS4-HMAC-SHA256&X-Amz-Signature=deadbeef&X-Amz-Expires=300&sig=abc&x=%2Fkeep%2F#frag"
        assertEquals(expected, info.apkUrl)
        assertTrue(info.apkUrl!!.contains("sig=abc&x=%2Fkeep%2F#frag"))
        assertTrue(info.apkUrl!!.contains("X-Amz-Signature=deadbeef&X-Amz-Expires=300"))
        assertTrue(UpdateLogic.isAllowedDownloadUrl(info.apkUrl!!))
        assertFalse(info.apkUrl!!.startsWith(" "))
        assertFalse(info.apkUrl!!.endsWith(" "))

        // 普通查询串 ?sig=abc&x=1 与转义斜杠 URL
        val simple = UpdateLogic.parseLatestRelease(
            """{"tag_name":"v0.1.6","assets":[{"name":"b.apk","browser_download_url":"https:\/\/github.com\/OOU-YEE\/PangGuai-Lite\/releases\/download\/v0.1.6\/b.apk?sig=abc&x=1","size":2}]}"""
        )!!
        assertEquals(
            "https://github.com/OOU-YEE/PangGuai-Lite/releases/download/v0.1.6/b.apk?sig=abc&x=1",
            simple.apkUrl
        )
    }

    // ---------- C. assets / size / digest 边界 ----------

    @Test
    fun parseLatestReleaseNonArrayAssetsYieldNoApk() {
        val variants = listOf(
            """{"tag_name":"v0.1.6"}""",
            """{"tag_name":"v0.1.6","assets":null}""",
            """{"tag_name":"v0.1.6","assets":[]}""",
            """{"tag_name":"v0.1.6","assets":""}""",
            """{"tag_name":"v0.1.6","assets":"assets"}""",
            """{"tag_name":"v0.1.6","assets":0}""",
            """{"tag_name":"v0.1.6","assets":true}""",
            """{"tag_name":"v0.1.6","assets":{"name":"a.apk","browser_download_url":"https://github.com/a.apk","size":1}}"""
        )
        variants.forEachIndexed { i, json ->
            val info = UpdateLogic.parseLatestRelease(json)
            assertTrue("variant #$i should parse", info != null)
            assertFalse("variant #$i hasApk", info!!.hasApk)
            assertNull("variant #$i apkUrl", info.apkUrl)
            assertEquals("variant #$i apkSize", 0L, info.apkSize)
            assertNull("variant #$i apkSha256", info.apkSha256)
            assertFalse("variant #$i digestInvalid", info.digestInvalid)
        }
    }

    @Test
    fun parseLatestReleaseSkipsBadAssetElementsAndNonApkNames() {
        val json = """
            {"tag_name":"v0.1.6","assets":[
              null, "text", 42, [1,2], true,
              {"name":"checksums.txt","browser_download_url":"https://github.com/OOU-YEE/PangGuai-Lite/releases/download/v0.1.6/checksums.txt","size":3,"digest":"sha256:${"c".repeat(64)}"},
              {"name":"yueban-lite-0.1.6.apk.sha256","browser_download_url":"https://github.com/OOU-YEE/PangGuai-Lite/releases/download/v0.1.6/yueban-lite-0.1.6.apk.sha256","size":4,"digest":"sha256:${"d".repeat(64)}"},
              {"name":"yueban-lite-0.1.6.apk.txt","browser_download_url":"https://github.com/OOU-YEE/PangGuai-Lite/releases/download/v0.1.6/yueban-lite-0.1.6.apk.txt","size":5,"digest":"sha256:${"e".repeat(64)}"},
              {"name":"foo.apk.bak","browser_download_url":"https://github.com/OOU-YEE/PangGuai-Lite/releases/download/v0.1.6/foo.apk.bak","size":6},
              {"name":"YUEBAN-LITE-0.1.6.APK","browser_download_url":"https://github.com/OOU-YEE/PangGuai-Lite/releases/download/v0.1.6/YUEBAN-LITE-0.1.6.APK","size":12345}
            ]}
        """.trimIndent()
        val info = UpdateLogic.parseLatestRelease(json)!!
        assertEquals(
            "https://github.com/OOU-YEE/PangGuai-Lite/releases/download/v0.1.6/YUEBAN-LITE-0.1.6.APK",
            info.apkUrl
        )
        assertEquals(12345L, info.apkSize)
        assertTrue(info.hasApk)
        // .APK 大写按 lowercase().endsWith(".apk") 通过（锁定现状）
        // 非 .apk 资产自带的合法 digest 不得被误取
        assertNull(info.apkSha256)
        assertFalse(info.digestInvalid)
    }

    @Test
    fun parseLatestReleaseNonStringApkUrlSkipsWithoutUsingApiUrl() {
        val json = """
            {"tag_name":"v0.1.6","assets":[
              {"name":"first.apk","url":"https://api.github.com/repos/OOU-YEE/PangGuai-Lite/releases/assets/1","browser_download_url":123,"size":1},
              {"name":"second.apk","url":"https://api.github.com/repos/OOU-YEE/PangGuai-Lite/releases/assets/2","browser_download_url":true,"size":2},
              {"name":"third.apk","url":"https://api.github.com/repos/OOU-YEE/PangGuai-Lite/releases/assets/3","browser_download_url":{"href":"https://github.com/evil.apk"},"size":3},
              {"name":"fourth.apk","browser_download_url":["https://github.com/list.apk"],"size":4},
              {"name":"fifth.apk","browser_download_url":"   ","size":5},
              {"name":"sixth.apk","browser_download_url":"  https://github.com/OOU-YEE/PangGuai-Lite/releases/download/v0.1.6/sixth.apk  ","size":6,"digest":"sha256:${"f".repeat(64)}"}
            ]}
        """.trimIndent()
        val info = UpdateLogic.parseLatestRelease(json)!!
        assertEquals(
            "https://github.com/OOU-YEE/PangGuai-Lite/releases/download/v0.1.6/sixth.apk",
            info.apkUrl
        )
        assertEquals(6L, info.apkSize)
        assertEquals("f".repeat(64), info.apkSha256)
        assertFalse(info.digestInvalid)
        assertFalse(info.apkUrl!!.contains("api.github.com"))
        assertFalse(info.apkUrl!!.contains("evil"))
        assertFalse(info.apkUrl!!.contains("list.apk"))
    }

    @Test
    fun parseLatestReleaseFirstApkInvalidDigestFailsClosed() {
        // 首个有效 .apk 命中即 break：其 digest 非法时 digestInvalid=true，不回退到后续合法 APK
        val json = """
            {"tag_name":"v0.1.6","assets":[
              {"name":"first.apk","browser_download_url":"https://github.com/OOU-YEE/PangGuai-Lite/releases/download/v0.1.6/first.apk","size":100,"digest":"sha256:not-hex"},
              {"name":"second.apk","browser_download_url":"https://github.com/OOU-YEE/PangGuai-Lite/releases/download/v0.1.6/second.apk","size":200,"digest":"sha256:${"a".repeat(64)}"}
            ]}
        """.trimIndent()
        val info = UpdateLogic.parseLatestRelease(json)!!
        assertTrue(info.apkUrl!!.endsWith("/first.apk"))
        assertNotEquals(
            "https://github.com/OOU-YEE/PangGuai-Lite/releases/download/v0.1.6/second.apk",
            info.apkUrl
        )
        assertEquals(100L, info.apkSize)
        assertNull(info.apkSha256)
        assertTrue(info.digestInvalid)
        assertTrue(info.hasApk)
    }

    @Test
    fun parseLatestReleaseSizeBoundaryValues() {
        // size 缺失 / null / 字符串 / 布尔 / 对象 / 数组 → 0
        val zeroSizeExtras = listOf(
            "",
            ",\"size\":null",
            ",\"size\":\"10\"",
            ",\"size\":true",
            ",\"size\":{\"bytes\":10}",
            ",\"size\":[10]"
        )
        zeroSizeExtras.forEachIndexed { i, extra ->
            val info = parseApkJson(extraFields = extra)!!
            assertEquals("extra #$i size", 0L, info.apkSize)
            assertTrue("extra #$i hasApk", info.hasApk)
        }
        // URL 有效而 size 缺失 → hasApk=true, apkSize=0（已有上表第 0 项，另显式断言一次）
        val missingSize = UpdateLogic.parseLatestRelease(
            """{"tag_name":"v0.1.6","assets":[{"name":"a.apk","browser_download_url":"https://github.com/OOU-YEE/PangGuai-Lite/releases/download/v0.1.6/a.apk"}]}"""
        )!!
        assertTrue(missingSize.hasApk)
        assertEquals(0L, missingSize.apkSize)

        // 小数 → toLong() 截断；科学计数法按 Double 读入后截断
        assertEquals(10L, parseApkJson(extraFields = ",\"size\":10.9")!!.apkSize)
        assertEquals(10L, parseApkJson(extraFields = ",\"size\":10.999")!!.apkSize)
        assertEquals(1000L, parseApkJson(extraFields = ",\"size\":1e3")!!.apkSize)
        // 负数原样保留（解析层未钳制；展示层 formatSize 才把 <=0 显示为 0 B）
        assertEquals(-5L, parseApkJson(extraFields = ",\"size\":-5")!!.apkSize)
        assertEquals("0 B", UpdateLogic.formatSize(parseApkJson(extraFields = ",\"size\":-5")!!.apkSize))
        assertEquals(30550017L, parseApkJson(extraFields = ",\"size\":30550017")!!.apkSize)

        // 超过 Long 范围的整数字面量：JsonReader.readNumber 抛错 → 整包 parseLatestRelease 返回 null（不是 size=0）
        assertNull(
            UpdateLogic.parseLatestRelease(
                """{"tag_name":"v0.1.6","assets":[{"name":"a.apk","browser_download_url":"https://github.com/OOU-YEE/PangGuai-Lite/releases/download/v0.1.6/a.apk","size":99999999999999999999}]}"""
            )
        )
    }

    @Test
    fun parseLatestReleaseDigestSupplementMatrix() {
        val mixed = "AbCdEf0123456789".repeat(4)
        val lower = "abcdef0123456789".repeat(4)
        assertEquals(64, mixed.length)

        // 合法：首尾空白 + 大小写混合 hex
        val padded = UpdateLogic.parseLatestRelease(
            """{"tag_name":"v0.1.6","assets":[{"name":"a.apk","browser_download_url":"https://github.com/OOU-YEE/PangGuai-Lite/releases/download/v0.1.6/a.apk","size":10,"digest":"  sha256:$mixed  "}]}"""
        )!!
        assertEquals(lower, padded.apkSha256)
        assertFalse(padded.digestInvalid)

        // invalid 矩阵：字符串形态非法 → digestInvalid=true 且 apkSha256=null
        val invalidDigests = linkedMapOf(
            "whitespace-only" to jsonString("   "),
            "prefix-no-hex" to jsonString("sha256:"),
            "63-hex" to jsonString("sha256:" + "a".repeat(63)),
            "65-hex" to jsonString("sha256:" + "a".repeat(65)),
            "contains-g" to jsonString("sha256:" + "a".repeat(63) + "g"),
            "contains-dash" to jsonString("sha256:" + "a".repeat(63) + "-"),
            "sha512-prefix" to jsonString("sha512:" + "a".repeat(64)),
            "no-prefix" to jsonString("a".repeat(64)),
            "internal-spaces" to jsonString("sha256:  " + "a".repeat(64)),
            "uppercase-prefix-g" to jsonString("SHA256:" + "a".repeat(63) + "g"),
            // 非字符串：数字 / 布尔 / 对象 / 数组
            "non-string-number" to "123",
            "non-string-bool" to "true",
            "non-string-object" to """{"sha256":"${"a".repeat(64)}"}""",
            "non-string-array" to """["sha256:${"a".repeat(64)}"]"""
        )
        invalidDigests.forEach { (label, rawDigest) ->
            val info = UpdateLogic.parseLatestRelease(
                """{"tag_name":"v0.1.6","assets":[{"name":"a.apk","browser_download_url":"https://github.com/OOU-YEE/PangGuai-Lite/releases/download/v0.1.6/a.apk","size":10,"digest":$rawDigest}]}"""
            )!!
            assertNull("$label apkSha256", info.apkSha256)
            assertTrue("$label digestInvalid", info.digestInvalid)
            assertTrue("$label hasApk", info.hasApk)
        }

        // null → digestInvalid=false（缺失已在既有用例覆盖，此处补 null 对照）
        val nullDigest = UpdateLogic.parseLatestRelease(
            """{"tag_name":"v0.1.6","assets":[{"name":"a.apk","browser_download_url":"https://github.com/OOU-YEE/PangGuai-Lite/releases/download/v0.1.6/a.apk","size":10,"digest":null}]}"""
        )!!
        assertNull(nullDigest.apkSha256)
        assertFalse(nullDigest.digestInvalid)
    }

    // ---------- D. notes 与畸形 JSON fail-safe ----------

    @Test
    fun parseLatestReleaseLongNotesPreservedAndPreviewBounded() {
        val body = "## 更新\r\n- " + "x".repeat(2000) + "\t附注\r\n\n\n\n结尾"
        val info = UpdateLogic.parseLatestRelease(
            """{"tag_name":"v0.1.7","body":${jsonString(body)}}"""
        )!!
        assertEquals(body, info.notes)
        assertEquals(body.length, info.notes!!.length)

        val preview = UpdateLogic.releaseNotesPreview(info.notes)
        assertTrue(preview.endsWith("…"))
        assertTrue(preview.length <= 301)
        assertEquals(300, preview.removeSuffix("…").length)
        assertFalse(preview.contains("\r"))
        assertFalse(preview.contains("\t"))
        assertFalse(preview.contains("\n\n\n"))
        assertTrue(preview.startsWith("## 更新\n- xxx"))

        // 10k 字符：notes 完整保留不截断；预览有界
        val big = "z".repeat(10000)
        val bigInfo = UpdateLogic.parseLatestRelease(
            """{"tag_name":"v0.1.7","body":${jsonString(big)}}"""
        )!!
        assertEquals(10000, bigInfo.notes!!.length)
        assertEquals(big, bigInfo.notes)
        val bigPreview = UpdateLogic.releaseNotesPreview(bigInfo.notes)
        assertEquals(301, bigPreview.length)
        assertEquals("z".repeat(300) + "…", bigPreview)

        // Markdown / CRLF / tab：折叠 CRLF/CR/tab、trim 行尾、压缩 ≥3 换行并 trim
        val mixed = UpdateLogic.parseLatestRelease(
            """{"tag_name":"v0.1.7","body":${jsonString("a\r\n\r\n\r\n\r\nb\tc\r\nend   ")}}"""
        )!!
        assertEquals("a\n\nb c\nend", UpdateLogic.releaseNotesPreview(mixed.notes))
    }

    @Test
    fun parseLatestReleaseMalformedJsonReturnsNullWithoutThrow() {
        val malformed = linkedMapOf(
            "empty" to "",
            "whitespace-only" to "   ",
            "root-array" to """["x"]""",
            "root-string" to "\"str\"",
            "root-number" to "42",
            "root-bool" to "true",
            "root-null" to "null",
            "unknown-escape" to """{"tag_name":"v0.1.3","body":"bad \x escape"}""",
            "bad-unicode-hex" to """{"tag_name":"v0.1.3","body":"\u12G4"}""",
            "truncated-unicode" to """{"tag_name":"v0.1.3","body":"\u12""",
            "unclosed-string" to """{"tag_name":"v0.1.3""",
            "unclosed-object" to """{"tag_name":"v0.1.3","assets":[]""",
            "unclosed-array" to """{"tag_name":"v0.1.3","assets":[""",
            "trailing-second-json" to """{"tag_name":"v0.1.3"} {"tag_name":"v0.2.0"}""",
            "bad-true-literal" to "tru",
            "bad-null-literal" to "nul",
            "bad-number" to """{"tag_name":"v0.1.3","assets":[{"name":"a.apk","browser_download_url":"https://github.com/a.apk","size":1.2.3}]}""",
            "missing-colon" to """{"tag_name" "v0.1.3"}""",
            "missing-value" to """{"tag_name":}"""
        )
        malformed.forEach { (label, json) ->
            assertNull("$label should parse to null", UpdateLogic.parseLatestRelease(json))
        }
    }

    @Test
    fun failureTextMappingsCoverAllKinds() {
        // 仅覆盖枚举 → 文案映射（不覆盖 HttpUpdateDataSource 传输层分类；UNKNOWN 由 SettingsScreens 外层 catch 产生）
        assertEquals("网络异常，请检查网络后重试", UpdateLogic.failureText(UpdateLogic.UpdateFailureKind.NETWORK))
        assertEquals("更新服务暂时不可用，请稍后重试", UpdateLogic.failureText(UpdateLogic.UpdateFailureKind.HTTP))
        assertEquals("更新信息解析失败，请稍后重试", UpdateLogic.failureText(UpdateLogic.UpdateFailureKind.PARSE))
        assertEquals("检查更新失败，请稍后重试", UpdateLogic.failureText(UpdateLogic.UpdateFailureKind.UNKNOWN))
        assertEquals("下载地址不受信任，请到浏览器下载", UpdateLogic.downloadFailureText(UpdateLogic.DownloadFailureKind.BAD_URL))
        assertEquals("网络异常，下载失败", UpdateLogic.downloadFailureText(UpdateLogic.DownloadFailureKind.NETWORK))
        assertEquals("下载服务暂时不可用，请到浏览器下载", UpdateLogic.downloadFailureText(UpdateLogic.DownloadFailureKind.HTTP))
        assertEquals("写入安装包失败，请到浏览器下载", UpdateLogic.downloadFailureText(UpdateLogic.DownloadFailureKind.IO))
        assertEquals("安装包校验失败，请重新下载或到浏览器下载", UpdateLogic.downloadFailureText(UpdateLogic.DownloadFailureKind.CHECKSUM_MISMATCH))
    }
}
