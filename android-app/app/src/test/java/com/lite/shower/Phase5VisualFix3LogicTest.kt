package com.lite.shower

import com.lite.shower.data.TokenCachePolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase5VisualFix3LogicTest {

    @Test
    fun fingerprintHitSkipsDecrypt() {
        assertFalse(
            TokenCachePolicy.shouldDecrypt(
                cachedIv = "iv-a",
                cachedEnc = "enc-a",
                cachedPlaintext = "token-a",
                currentIv = "iv-a",
                currentEnc = "enc-a"
            )
        )
    }

    @Test
    fun ciphertextChangeRequiresDecrypt() {
        assertTrue(
            TokenCachePolicy.shouldDecrypt(
                cachedIv = "iv-a",
                cachedEnc = "enc-a",
                cachedPlaintext = "token-a",
                currentIv = "iv-b",
                currentEnc = "enc-a"
            )
        )
        assertTrue(
            TokenCachePolicy.shouldDecrypt(
                cachedIv = "iv-a",
                cachedEnc = "enc-a",
                cachedPlaintext = "token-a",
                currentIv = "iv-a",
                currentEnc = "enc-b"
            )
        )
    }

    @Test
    fun logoutNullFingerprintReturnsEmptyAndThenHits() {
        assertTrue(
            TokenCachePolicy.shouldDecrypt(
                cachedIv = "iv-a",
                cachedEnc = "enc-a",
                cachedPlaintext = "token-a",
                currentIv = null,
                currentEnc = null
            )
        )
        assertFalse(
            TokenCachePolicy.shouldDecrypt(
                cachedIv = null,
                cachedEnc = null,
                cachedPlaintext = "",
                currentIv = null,
                currentEnc = null
            )
        )
    }

    @Test
    fun logoutThenLoginRequiresDecrypt() {
        assertTrue(
            TokenCachePolicy.shouldDecrypt(
                cachedIv = null,
                cachedEnc = null,
                cachedPlaintext = "",
                currentIv = "iv-b",
                currentEnc = "enc-b"
            )
        )
    }

    @Test
    fun emptyPlaintextWithCiphertextFingerprintIsNotCacheable() {
        assertFalse(TokenCachePolicy.shouldCache("", "iv-a", "enc-a"))
        assertTrue(
            TokenCachePolicy.shouldDecrypt(
                cachedIv = "iv-a",
                cachedEnc = "enc-a",
                cachedPlaintext = "",
                currentIv = "iv-a",
                currentEnc = "enc-a"
            )
        )
    }

    @Test
    fun decryptFailureIsNotCachedAndRetriesOnNextLoad() {
        assertFalse(TokenCachePolicy.shouldCache("", "iv-a", "enc-a"))
        assertTrue(
            TokenCachePolicy.shouldDecrypt(
                cachedIv = null,
                cachedEnc = null,
                cachedPlaintext = null,
                currentIv = "iv-a",
                currentEnc = "enc-a"
            )
        )
    }

    @Test
    fun realLogoutNullFingerprintCachesEmptyResult() {
        assertTrue(TokenCachePolicy.shouldCache("", null, null))
        assertFalse(
            TokenCachePolicy.shouldDecrypt(
                cachedIv = null,
                cachedEnc = null,
                cachedPlaintext = "",
                currentIv = null,
                currentEnc = null
            )
        )
    }

    @Test
    fun noCacheEntryAlwaysDecryptsEvenForNullFingerprint() {
        assertTrue(
            TokenCachePolicy.shouldDecrypt(
                cachedIv = null,
                cachedEnc = null,
                cachedPlaintext = null,
                currentIv = null,
                currentEnc = null
            )
        )
        assertTrue(
            TokenCachePolicy.shouldDecrypt(
                cachedIv = null,
                cachedEnc = null,
                cachedPlaintext = null,
                currentIv = "iv-a",
                currentEnc = "enc-a"
            )
        )
    }

    @Test
    fun concurrentDoubleCheckedCacheDecryptsOnce() {
        // 两个调用方同时读到空缓存：纯函数层两者都判定需解密。
        val firstRead = TokenCachePolicy.shouldDecrypt(null, null, null, "iv-a", "enc-a")
        val secondRead = TokenCachePolicy.shouldDecrypt(null, null, null, "iv-a", "enc-a")
        assertTrue(firstRead)
        assertTrue(secondRead)
        // 第一个调用方完成解密并写入缓存后，第二个在锁内复检命中缓存。
        val secondRecheck = TokenCachePolicy.shouldDecrypt("iv-a", "enc-a", "token-a", "iv-a", "enc-a")
        assertFalse(secondRecheck)
    }
}
