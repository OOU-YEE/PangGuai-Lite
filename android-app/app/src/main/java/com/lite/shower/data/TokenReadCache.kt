package com.lite.shower.data

import android.content.Context

/**
 * Token 明文读缓存（进程级单例，仅内存）。
 *
 * 以 SharedPreferences 中密文 (iv, enc) 作为指纹：
 * - 指纹一致：直接返回缓存明文，不触碰 AndroidKeyStore；
 * - 指纹变化（saveToken / clear 的 apply() 写入在进程内立即可见，debug harness 直写同理）：
 *   调用 TokenStore.loadToken() 真解密并更新缓存；
 * - 解密段 synchronized 双检，防并发重复解密。
 *
 * 明文不持久化、不写日志；prefs 名与 key 字面量与 TokenStore.kt 私有实现保持同步
 *（TokenStore 冻结不可暴露常量，这是冻结约束下的唯一重复点）。
 */
object TokenReadCache {
    private const val PREFS_NAME = "shower_secure_prefs"
    private const val KEY_TOKEN_IV = "token_iv"
    private const val KEY_TOKEN_ENC = "token_enc"

    private class CachedToken(val iv: String?, val enc: String?, val plaintext: String)

    private val lock = Any()

    @Volatile
    private var cached: CachedToken? = null

    fun load(context: Context, store: TokenStore): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val iv = prefs.getString(KEY_TOKEN_IV, null)
        val enc = prefs.getString(KEY_TOKEN_ENC, null)
        val snap = cached
        if (!TokenCachePolicy.shouldDecrypt(snap?.iv, snap?.enc, snap?.plaintext, iv, enc)) {
            return snap?.plaintext ?: ""
        }
        synchronized(lock) {
            val iv2 = prefs.getString(KEY_TOKEN_IV, null)
            val enc2 = prefs.getString(KEY_TOKEN_ENC, null)
            val snap2 = cached
            if (!TokenCachePolicy.shouldDecrypt(snap2?.iv, snap2?.enc, snap2?.plaintext, iv2, enc2)) {
                return snap2?.plaintext ?: ""
            }
            val plaintext = store.loadToken()
            if (TokenCachePolicy.shouldCache(plaintext, iv2, enc2)) {
                cached = CachedToken(iv2, enc2, plaintext)
            }
            return plaintext
        }
    }
}
