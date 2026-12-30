package com.lite.shower.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.lite.shower.ui.theme.ThemeManager

interface KeyValueStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String?)
    fun remove(key: String)
}

class SharedPreferencesKeyValueStore(private val prefs: SharedPreferences) : KeyValueStore {
    override fun getString(key: String): String? = prefs.getString(key, null)

    override fun putString(key: String, value: String?) {
        prefs.edit { putString(key, value) }
    }

    override fun remove(key: String) {
        prefs.edit { remove(key) }
    }
}

data class SavedDevice(
    val sn: String,
    val name: String,
    val skuId: String,
    val skuLabel: String = "",
    val referencePrice: String = "",
    val goodsId: String = "",
    val categoryCode: String = "",
    val payment: String = "",
    val supportAppUserFinish: Boolean? = null,
    val lastPrecheckSummary: String = "",
    val lastPrecheckAt: Long = 0L,
    val customName: Boolean = false,
    val orgId: String = ""
)

data class SessionClue(
    val lastActiveSn: String,
    val skuId: String,
    val startWallMs: Long,
    val bootCount: Long,
    val bootWallMs: Long = 0L,
    val goodsId: String = ""
)

class DeviceStore(private val kv: KeyValueStore) {
    companion object {
        const val PREFS_NAME = "device_store_prefs"
        const val WARM_STONE_PALETTE_ID = "warm_stone"
        const val INK_DARK_PALETTE_ID = "ink_dark"
        const val DEFAULT_PALETTE_ID = WARM_STONE_PALETTE_ID

        private const val KEY_DEVICES = "devices_json"
        private const val KEY_DEFAULT_SN = "defaultSn"
        private const val KEY_PALETTE_ID = "paletteId"
        private const val KEY_SMS_COOLDOWN = "smsCooldownUntilMs"
        private const val KEY_CLUE_SN = "lastActiveSn"
        private const val KEY_CLUE_SKU = "activeSessionSkuId"
        private const val KEY_CLUE_START_WALL = "startWallMs"
        private const val KEY_CLUE_BOOT_COUNT = "bootCount"
        private const val KEY_CLUE_BOOT_WALL = "bootWallMs"
        private const val KEY_CLUE_GOODS_ID = "activeSessionGoodsId"

        fun create(context: Context): DeviceStore {
            val app = context.applicationContext
            val prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return DeviceStore(SharedPreferencesKeyValueStore(prefs))
        }
    }

    fun listDevices(): List<SavedDevice> {
        val raw = kv.getString(KEY_DEVICES) ?: return emptyList()
        return try {
            val arr = MiniJson.parseArray(raw)
            arr.mapNotNull { item ->
                val obj = item as? Map<*, *> ?: return@mapNotNull null
                val sn = (obj["sn"] as? String).orEmpty()
                if (sn.isEmpty()) return@mapNotNull null
                val parsedName = (obj["name"] as? String).orEmpty().ifBlank { defaultDeviceName(sn) }
                val parsedCustom = if (obj.containsKey("customName")) {
                    obj["customName"] as? Boolean ?: false
                } else {
                    !isTailFallbackName(parsedName)
                }
                SavedDevice(
                    sn = sn,
                    name = parsedName,
                    skuId = (obj["skuId"] as? String).orEmpty(),
                    skuLabel = (obj["skuLabel"] as? String).orEmpty(),
                    referencePrice = (obj["referencePrice"] as? String).orEmpty(),
                    goodsId = (obj["goodsId"] as? String).orEmpty(),
                    categoryCode = (obj["categoryCode"] as? String).orEmpty(),
                    payment = (obj["payment"] as? String).orEmpty(),
                    supportAppUserFinish = obj["supportAppUserFinish"] as? Boolean,
                    lastPrecheckSummary = (obj["lastPrecheckSummary"] as? String).orEmpty(),
                    lastPrecheckAt = (obj["lastPrecheckAt"] as? Number)?.toLong() ?: 0L,
                    customName = parsedCustom,
                    orgId = (obj["orgId"] as? String).orEmpty()
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun getDevice(sn: String): SavedDevice? = listDevices().firstOrNull { it.sn == sn }

    fun defaultSn(): String? {
        val saved = kv.getString(KEY_DEFAULT_SN)?.takeIf { it.isNotBlank() }
        val devices = listDevices()
        if (saved != null && devices.any { it.sn == saved }) return saved
        return devices.firstOrNull()?.sn
    }

    fun defaultDevice(): SavedDevice? = defaultSn()?.let { getDevice(it) }

    fun saveDevice(device: SavedDevice, setAsDefault: Boolean = false) {
        val cleaned = device.copy(sn = device.sn.trim())
        if (cleaned.sn.isEmpty()) return
        val current = listDevices().toMutableList()
        val existingIndex = current.indexOfFirst { it.sn == cleaned.sn }
        val existing = if (existingIndex >= 0) current[existingIndex] else null
        val merged = if (existing != null) {
            cleaned.copy(
                name = when {
                    existing.customName && existing.name.isNotBlank() -> existing.name
                    cleaned.name.isNotBlank() -> cleaned.name
                    existing.name.isNotBlank() -> existing.name
                    else -> defaultDeviceName(cleaned.sn)
                },
                customName = existing.customName || cleaned.customName,
                skuId = cleaned.skuId.ifBlank { existing.skuId },
                orgId = cleaned.orgId.ifBlank { existing.orgId }
            )
        } else {
            cleaned.copy(
                name = cleaned.name.ifBlank { defaultDeviceName(cleaned.sn) },
                customName = cleaned.customName
            )
        }
        if (existingIndex >= 0) current[existingIndex] = merged else current.add(merged)
        persistDevices(current)
        val isFirst = current.size == 1
        if (setAsDefault || isFirst || defaultSn().let { it == null || current.none { d -> d.sn == it } }) {
            setDefaultDevice(cleaned.sn)
        }
    }

    fun upsertFromPrecheck(pre: PrecheckResult, summary: String, nowMs: Long, setAsDefault: Boolean = false): SavedDevice {
        val previous = getDevice(pre.sn)
        val chosenSku = pre.skus.firstOrNull { it.skuId == previous?.skuId && it.skuId.isNotEmpty() }
            ?: pre.skus.firstOrNull { it.skuId == pre.skuId }
        val label = chosenSku?.let { it.feature.ifBlank { it.name } }.orEmpty()
        val serverName = pre.deviceName.trim().takeIf { it.isNotEmpty() && it != "null" }
        val resolvedName = when {
            previous?.customName == true && previous.name.isNotBlank() -> previous.name
            !serverName.isNullOrEmpty() -> serverName
            !previous?.name.isNullOrBlank() -> previous!!.name
            else -> defaultDeviceName(pre.sn)
        }
        val saved = SavedDevice(
            sn = pre.sn,
            name = resolvedName,
            customName = previous?.customName ?: false,
            skuId = chosenSku?.skuId ?: pre.skuId,
            skuLabel = label.ifBlank { previous?.skuLabel.orEmpty() },
            referencePrice = chosenSku?.price ?: previous?.referencePrice.orEmpty(),
            goodsId = pre.goodsId,
            categoryCode = pre.categoryCode,
            payment = pre.payment,
            supportAppUserFinish = pre.supportAppUserFinish,
            lastPrecheckSummary = summary,
            lastPrecheckAt = nowMs,
            orgId = pre.orgId.ifBlank { previous?.orgId.orEmpty() }
        )
        saveDevice(saved, setAsDefault = setAsDefault)
        return saved
    }

    /**
     * 定向回写已保存设备的优惠券身份字段（orgId / categoryCode / goodsId）。
     * 入参 trim 后为空或字面量 "null" 视为空，空值不覆盖已有值；不新建、不改变其他字段。
     * 返回是否实际发生变化并落盘。
     */
    fun updateCouponIdentity(
        sn: String,
        orgId: String = "",
        categoryCode: String = "",
        goodsId: String = ""
    ): Boolean {
        val targetSn = sn.trim()
        if (targetSn.isEmpty()) return false
        val org = normalizeIdentityField(orgId)
        val cat = normalizeIdentityField(categoryCode)
        val goods = normalizeIdentityField(goodsId)
        if (org.isEmpty() && cat.isEmpty() && goods.isEmpty()) return false
        val current = listDevices().toMutableList()
        val index = current.indexOfFirst { it.sn == targetSn }
        if (index < 0) return false
        val existing = current[index]
        val updated = existing.copy(
            orgId = org.ifEmpty { existing.orgId },
            categoryCode = cat.ifEmpty { existing.categoryCode },
            goodsId = goods.ifEmpty { existing.goodsId }
        )
        if (updated == existing) return false
        current[index] = updated
        persistDevices(current)
        return true
    }

    private fun normalizeIdentityField(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed == "null") "" else trimmed
    }

    fun updateSku(sn: String, skuId: String, skuLabel: String = "", referencePrice: String? = null): Boolean {
        val current = listDevices().toMutableList()
        val index = current.indexOfFirst { it.sn == sn }
        if (index < 0) return false
        current[index] = current[index].copy(
            skuId = skuId,
            skuLabel = skuLabel.ifBlank { current[index].skuLabel },
            referencePrice = referencePrice ?: current[index].referencePrice
        )
        persistDevices(current)
        return true
    }

    fun renameDevice(sn: String, newName: String): Boolean {
        val current = listDevices().toMutableList()
        val index = current.indexOfFirst { it.sn == sn }
        if (index < 0 || newName.isBlank()) return false
        current[index] = current[index].copy(name = newName.trim(), customName = true)
        persistDevices(current)
        return true
    }

    fun setDefaultDevice(sn: String): Boolean {
        if (listDevices().none { it.sn == sn }) return false
        kv.putString(KEY_DEFAULT_SN, sn)
        return true
    }

    fun removeDevice(sn: String): Boolean {
        val current = listDevices()
        if (current.none { it.sn == sn }) return false
        val remaining = current.filterNot { it.sn == sn }
        persistDevices(remaining)
        val currentDefault = kv.getString(KEY_DEFAULT_SN)
        if (currentDefault == sn || (currentDefault != null && remaining.none { it.sn == currentDefault })) {
            val fallback = remaining.firstOrNull()?.sn
            if (fallback != null) kv.putString(KEY_DEFAULT_SN, fallback) else kv.remove(KEY_DEFAULT_SN)
        }
        return true
    }

    fun paletteId(): String = kv.getString(KEY_PALETTE_ID)
        ?.takeIf { it == WARM_STONE_PALETTE_ID || it == INK_DARK_PALETTE_ID }
        ?: DEFAULT_PALETTE_ID

    fun savePaletteId(id: String): Boolean {
        if (id != WARM_STONE_PALETTE_ID && id != INK_DARK_PALETTE_ID) return false
        kv.putString(KEY_PALETTE_ID, id)
        return true
    }

    fun smsCooldownUntilMs(): Long = kv.getString(KEY_SMS_COOLDOWN)?.toLongOrNull() ?: 0L

    fun setSmsCooldownUntilMs(untilMs: Long) {
        kv.putString(KEY_SMS_COOLDOWN, untilMs.toString())
    }

    fun smsCooldownRemainingSeconds(nowMs: Long): Int {
        val remaining = smsCooldownUntilMs() - nowMs
        return if (remaining <= 0L) 0 else ((remaining + 999L) / 1000L).toInt()
    }

    fun saveSessionClue(clue: SessionClue) {
        if (clue.lastActiveSn.isBlank() || clue.skuId.isBlank()) return
        kv.putString(KEY_CLUE_SN, clue.lastActiveSn)
        kv.putString(KEY_CLUE_SKU, clue.skuId)
        kv.putString(KEY_CLUE_START_WALL, clue.startWallMs.toString())
        kv.putString(KEY_CLUE_BOOT_COUNT, clue.bootCount.toString())
        kv.putString(KEY_CLUE_BOOT_WALL, clue.bootWallMs.toString())
        kv.putString(KEY_CLUE_GOODS_ID, clue.goodsId)
    }

    fun loadSessionClue(): SessionClue? {
        val sn = kv.getString(KEY_CLUE_SN)?.takeIf { it.isNotBlank() } ?: return null
        val sku = kv.getString(KEY_CLUE_SKU)?.takeIf { it.isNotBlank() } ?: return null
        val startWall = kv.getString(KEY_CLUE_START_WALL)?.toLongOrNull() ?: return null
        val bootCount = kv.getString(KEY_CLUE_BOOT_COUNT)?.toLongOrNull() ?: -1L
        val bootWall = kv.getString(KEY_CLUE_BOOT_WALL)?.toLongOrNull() ?: 0L
        val goodsId = kv.getString(KEY_CLUE_GOODS_ID).orEmpty()
        return SessionClue(sn, sku, startWall, bootCount, bootWall, goodsId)
    }

    fun clearSessionClue() {
        kv.remove(KEY_CLUE_SN)
        kv.remove(KEY_CLUE_SKU)
        kv.remove(KEY_CLUE_START_WALL)
        kv.remove(KEY_CLUE_BOOT_COUNT)
        kv.remove(KEY_CLUE_BOOT_WALL)
        kv.remove(KEY_CLUE_GOODS_ID)
    }

    private fun persistDevices(devices: List<SavedDevice>) {
        val arr = devices.map { d ->
            linkedMapOf<String, Any?>(
                "sn" to d.sn,
                "name" to d.name,
                "skuId" to d.skuId,
                "skuLabel" to d.skuLabel,
                "referencePrice" to d.referencePrice,
                "goodsId" to d.goodsId,
                "categoryCode" to d.categoryCode,
                "payment" to d.payment,
                "supportAppUserFinish" to d.supportAppUserFinish,
                "lastPrecheckSummary" to d.lastPrecheckSummary,
                "lastPrecheckAt" to d.lastPrecheckAt,
                "customName" to d.customName,
                "orgId" to d.orgId
            )
        }
        kv.putString(KEY_DEVICES, MiniJson.stringify(arr))
    }

    private fun defaultDeviceName(sn: String): String {
        val tail = sn.takeLast(5)
        return "淋浴设备 · 尾号 $tail"
    }

    private fun isTailFallbackName(name: String): Boolean {
        return name.isBlank() || name.trim().matches(Regex("^淋浴设备 · 尾号 \\S+$"))
    }
}

class DeviceStoreThemeBridge(private val store: DeviceStore) {
    fun restoreOnColdStart(): String {
        val id = store.paletteId()
        ThemeManager.restoreById(id)
        return id
    }

    fun persistAndApply(id: String): Boolean {
        if (!store.savePaletteId(id)) return false
        ThemeManager.restoreById(id)
        return true
    }
}

internal object MiniJson {
    fun parseArray(text: String): List<Any?> {
        val parser = Parser(text)
        val value = parser.parseValue()
        parser.skipWhitespace()
        require(parser.pos == text.length) { "Trailing JSON content" }
        @Suppress("UNCHECKED_CAST")
        return value as? List<Any?> ?: throw IllegalArgumentException("Expected JSON array")
    }

    fun stringify(value: Any?): String = when (value) {
        null -> "null"
        is String -> quote(value)
        is Boolean -> value.toString()
        is Number -> value.toString()
        is Map<*, *> -> value.entries.joinToString(prefix = "{", postfix = "}", separator = ",") { (k, v) ->
            quote(k.toString()) + ":" + stringify(v)
        }
        is Iterable<*> -> value.joinToString(prefix = "[", postfix = "]", separator = ",") { stringify(it) }
        else -> quote(value.toString())
    }

    private fun quote(s: String): String {
        val sb = StringBuilder("\"")
        for (c in s) {
            when (c) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (c.code < 0x20) sb.append(String.format("\\u%04x", c.code)) else sb.append(c)
            }
        }
        return sb.append('"').toString()
    }

    private class Parser(private val s: String) {
        var pos = 0

        fun skipWhitespace() {
            while (pos < s.length && s[pos].isWhitespace()) pos++
        }

        fun parseValue(): Any? {
            skipWhitespace()
            require(pos < s.length) { "Unexpected end of JSON" }
            return when (s[pos]) {
                '"' -> parseString()
                '{' -> parseObject()
                '[' -> parseList()
                't' -> readLiteral("true", true)
                'f' -> readLiteral("false", false)
                'n' -> readLiteral("null", null)
                else -> parseNumber()
            }
        }

        private fun parseObject(): Map<String, Any?> {
            val map = LinkedHashMap<String, Any?>()
            pos++
            skipWhitespace()
            if (pos < s.length && s[pos] == '}') { pos++; return map }
            while (pos < s.length) {
                skipWhitespace()
                val key = parseString()
                skipWhitespace()
                require(pos < s.length && s[pos] == ':') { "Expected ':'" }
                pos++
                map[key] = parseValue()
                skipWhitespace()
                when {
                    pos < s.length && s[pos] == ',' -> pos++
                    pos < s.length && s[pos] == '}' -> { pos++; return map }
                    else -> throw IllegalArgumentException("Expected ',' or '}'")
                }
            }
            throw IllegalArgumentException("Unclosed object")
        }

        private fun parseList(): List<Any?> {
            val list = ArrayList<Any?>()
            pos++
            skipWhitespace()
            if (pos < s.length && s[pos] == ']') { pos++; return list }
            while (pos < s.length) {
                list.add(parseValue())
                skipWhitespace()
                when {
                    pos < s.length && s[pos] == ',' -> pos++
                    pos < s.length && s[pos] == ']' -> { pos++; return list }
                    else -> throw IllegalArgumentException("Expected ',' or ']'")
                }
            }
            throw IllegalArgumentException("Unclosed array")
        }

        private fun parseString(): String {
            require(s[pos] == '"') { "Expected string" }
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

        private fun readLiteral(lit: String, value: Any?): Any? {
            require(s.startsWith(lit, pos)) { "Invalid literal" }
            pos += lit.length
            return value
        }

        private fun parseNumber(): Any {
            val start = pos
            while (pos < s.length && (s[pos].isDigit() || s[pos] in "-+." || s[pos] in "eE")) pos++
            val token = s.substring(start, pos)
            return token.toLongOrNull() ?: token.toDouble()
        }
    }
}
