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
}
