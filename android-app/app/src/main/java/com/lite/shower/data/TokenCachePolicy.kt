package com.lite.shower.data

/**
 * Token 读缓存指纹决策（生产 / 单测同源）。
 * 无缓存（cachedPlaintext == null）或密文指纹 (iv, enc) 变化时必须重新解密；
 * 指纹一致（含登出态 null/null 与缓存明文为空串）时直接命中缓存。
 */
object TokenCachePolicy {
    fun shouldDecrypt(
        cachedIv: String?,
        cachedEnc: String?,
        cachedPlaintext: String?,
        currentIv: String?,
        currentEnc: String?
    ): Boolean {
        if (cachedPlaintext == null) return true
        if (cachedPlaintext.isEmpty() && (cachedIv != null || cachedEnc != null)) return true
        return cachedIv != currentIv || cachedEnc != currentEnc
    }

    fun shouldCache(plaintext: String, iv: String?, enc: String?): Boolean =
        plaintext.isNotEmpty() || (iv == null && enc == null)
}
