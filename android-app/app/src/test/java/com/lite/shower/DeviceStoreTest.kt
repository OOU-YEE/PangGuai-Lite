package com.lite.shower

import com.lite.shower.data.DeviceStore
import com.lite.shower.data.SavedDevice
import com.lite.shower.data.SessionClue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceStoreTest {
    @Test
    fun addListUpdateAndPersistAcrossInstances() {
        val kv = FakeKeyValueStore()
        val store = DeviceStore(kv)
        store.saveDevice(SavedDevice(sn = "SN_A", name = "", skuId = "SKU_1"))
        store.saveDevice(SavedDevice(sn = "SN_B", name = "次卧设备", skuId = "SKU_2"))

        val reopened = DeviceStore(kv)
        assertEquals(2, reopened.listDevices().size)
        assertEquals("SN_A", reopened.defaultSn())
        assertTrue(reopened.getDevice("SN_A")!!.name.contains("SN_A".takeLast(5)))
        assertEquals("次卧设备", reopened.getDevice("SN_B")!!.name)

        assertTrue(reopened.updateSku("SN_B", "SKU_2B", "2号淋浴"))
        assertEquals("SKU_2B", reopened.getDevice("SN_B")!!.skuId)
        assertFalse(reopened.updateSku("NOT_EXIST", "X"))
    }

    @Test
    fun firstDeviceBecomesDefaultLaterOnesDoNotStealUnlessExplicit() {
        val store = DeviceStore(FakeKeyValueStore())
        store.saveDevice(SavedDevice("SN_A", "", "S1"))
        store.saveDevice(SavedDevice("SN_B", "", "S2"))
        assertEquals("SN_A", store.defaultSn())

        assertTrue(store.setDefaultDevice("SN_B"))
        assertEquals("SN_B", store.defaultSn())
        store.saveDevice(SavedDevice("SN_C", "", "S3"))
        assertEquals("SN_B", store.defaultSn())

        store.saveDevice(SavedDevice("SN_D", "", "S4"), setAsDefault = true)
        assertEquals("SN_D", store.defaultSn())
    }

    @Test
    fun removeDefaultFallsBackToRemainingFirstOrClearsWhenEmpty() {
        val store = DeviceStore(FakeKeyValueStore())
        store.saveDevice(SavedDevice("SN_A", "", "S1"))
        store.saveDevice(SavedDevice("SN_B", "", "S2"))
        store.saveDevice(SavedDevice("SN_C", "", "S3"))
        assertEquals("SN_A", store.defaultSn())

        assertTrue(store.removeDevice("SN_A"))
        assertEquals("SN_B", store.defaultSn())
        store.removeDevice("SN_B")
        assertEquals("SN_C", store.defaultSn())
        store.removeDevice("SN_C")
        assertNull(store.defaultSn())
        assertNull(store.defaultDevice())
    }

    @Test
    fun paletteAndSmsCooldownPersistAndValidate() {
        val kv = FakeKeyValueStore()
        val store = DeviceStore(kv)
        assertEquals("warm_stone", store.paletteId())
        assertFalse(store.savePaletteId("unknown_palette"))
        assertTrue(store.savePaletteId("ink_dark"))
        assertEquals("ink_dark", DeviceStore(kv).paletteId())

        store.setSmsCooldownUntilMs(100_000L)
        val reopened = DeviceStore(kv)
        assertEquals(50, reopened.smsCooldownRemainingSeconds(50_000L))
        assertEquals(49, reopened.smsCooldownRemainingSeconds(51_000L))
        assertEquals(0, reopened.smsCooldownRemainingSeconds(100_000L))
        assertEquals(0, reopened.smsCooldownRemainingSeconds(120_000L))
    }

    @Test
    fun sessionClueWriteReadAndClearPersistsWithoutTouchingTokens() {
        val kv = FakeKeyValueStore()
        val store = DeviceStore(kv)
        assertNull(store.loadSessionClue())
        val clue = SessionClue("SN_C8", "SKU_99", 1_700_000_000_000L, 42L, 1_699_999_000_000L)
        store.saveSessionClue(clue)
        assertEquals(clue, DeviceStore(kv).loadSessionClue())
        DeviceStore(kv).clearSessionClue()
        assertNull(store.loadSessionClue())
        assertTrue(kv.map.values.none { it.contains("token_enc") })
    }

    @Test
    fun precheckSummaryUpsertPreservesCustomSkuAndUnicodeEscapes() {
        val kv = FakeKeyValueStore()
        val store = DeviceStore(kv)
        store.saveDevice(SavedDevice("SN_U", "我的\"淋浴\"\n设备", "SKU_2", "2号口"))
        val pre = makePrecheck(sn = "SN_U", skuId = "SKU_1")
        val updated = store.upsertFromPrecheck(pre, summary = "预检通过（中文）", nowMs = 12345L)
        assertEquals("SKU_1", updated.skuId)
        assertEquals("我的\"淋浴\"\n设备", DeviceStore(kv).getDevice("SN_U")!!.name)
        assertNotNull(store.getDevice("SN_U")!!.lastPrecheckSummary)
    }

    @Test
    fun n1UpsertNewDeviceDoesNotStealExistingDefault() {
        val kv = FakeKeyValueStore()
        val store = DeviceStore(kv)
        store.saveDevice(SavedDevice("SN_DEFAULT_A", "默认 A", "SKU_1"))
        assertEquals("SN_DEFAULT_A", store.defaultSn())

        store.upsertFromPrecheck(makePrecheck(sn = "SN_NEW_B"), summary = "预检通过", nowMs = 1000L, setAsDefault = false)
        assertEquals("SN_DEFAULT_A", store.defaultSn())
        assertEquals("SN_DEFAULT_A", DeviceStore(kv).defaultSn())

        val fresh = DeviceStore(FakeKeyValueStore())
        fresh.upsertFromPrecheck(makePrecheck(sn = "SN_FIRST_UPSERT"), summary = "预检通过", nowMs = 1000L, setAsDefault = false)
        assertEquals("SN_FIRST_UPSERT", fresh.defaultSn())
    }

    @Test
    fun r4SessionCluePersistsGoodsIdAndReadsLegacyClueWithoutIt() {
        val kv = FakeKeyValueStore()
        val store = DeviceStore(kv)
        val clue = SessionClue("SN_G", "SKU_G", 1_700_000_000_000L, 3L, 1_699_999_000_000L, goodsId = "GID_777")
        store.saveSessionClue(clue)
        assertEquals("GID_777", DeviceStore(kv).loadSessionClue()!!.goodsId)
        assertEquals(clue, DeviceStore(kv).loadSessionClue())

        kv.map.remove("activeSessionGoodsId")
        val legacy = DeviceStore(kv).loadSessionClue()!!
        assertEquals("", legacy.goodsId)
        assertEquals("SN_G", legacy.lastActiveSn)

        store.clearSessionClue()
        assertFalse(kv.map.containsKey("activeSessionGoodsId"))
        assertNull(store.loadSessionClue())
    }

    @Test
    fun r1DeviceNamePriorityCoversAllFiveBranches() {
        // 分支 1：用户主动 renameDevice 重命名后，服务端名不覆盖用户名
        val kv1 = FakeKeyValueStore()
        val s1 = DeviceStore(kv1)
        s1.saveDevice(SavedDevice("869108060000001", "", "SKU_1"))
        assertTrue(s1.renameDevice("869108060000001", "我家浴室"))
        assertTrue(s1.getDevice("869108060000001")!!.customName)
        val afterRename = s1.upsertFromPrecheck(
            makePrecheck(sn = "869108060000001").copy(deviceName = "宿舍淋浴 1316"),
            summary = "预检通过", nowMs = 2000L
        )
        assertEquals("我家浴室", afterRename.name)
        assertEquals("我家浴室", DeviceStore(kv1).getDevice("869108060000001")!!.name)

        // 分支 2：未自定义 + 服务端 deviceName 非空 -> 服务端名覆盖并持久化（重启仍保留）
        val kv2 = FakeKeyValueStore()
        val s2 = DeviceStore(kv2)
        s2.saveDevice(SavedDevice("869108060000001", "淋浴设备 · 尾号 00001", "SKU_1"))
        val afterServer = s2.upsertFromPrecheck(
            makePrecheck(sn = "869108060000001").copy(deviceName = "宿舍淋浴 1316"),
            summary = "预检通过", nowMs = 2000L
        )
        assertEquals("宿舍淋浴 1316", afterServer.name)
        assertFalse(DeviceStore(kv2).getDevice("869108060000001")!!.customName)

        // 分支 3：未自定义 + 服务端 deviceName 为空 -> 尾号兜底
        val s3 = DeviceStore(FakeKeyValueStore())
        val afterFallback = s3.upsertFromPrecheck(
            makePrecheck(sn = "869108060000001").copy(deviceName = ""),
            summary = "预检通过", nowMs = 2000L
        )
        assertEquals("淋浴设备 · 尾号 00001", afterFallback.name)
        assertFalse(afterFallback.customName)

        // 分支 4：旧存量无 customName 键且 name 为尾号兜底格式 -> 视为未自定义，可被服务端名覆盖
        val kv4 = FakeKeyValueStore()
        kv4.putString(
            "devices_json",
            """[{"sn":"869108060000001","name":"淋浴设备 · 尾号 00001","skuId":"SKU_1"}]"""
        )
        val s4 = DeviceStore(kv4)
        assertFalse(s4.getDevice("869108060000001")!!.customName)
        val migrated = s4.upsertFromPrecheck(
            makePrecheck(sn = "869108060000001").copy(deviceName = "宿舍淋浴 1316"),
            summary = "预检通过", nowMs = 2000L
        )
        assertEquals("宿舍淋浴 1316", migrated.name)

        // 分支 5：旧存量无 customName 键且 name 为非尾号格式 -> 保守保留（视同自定义）
        val kv5 = FakeKeyValueStore()
        kv5.putString(
            "devices_json",
            """[{"sn":"869108060000001","name":"三楼老设备","skuId":"SKU_1"}]"""
        )
        val s5 = DeviceStore(kv5)
        assertTrue(s5.getDevice("869108060000001")!!.customName)
        val kept = s5.upsertFromPrecheck(
            makePrecheck(sn = "869108060000001").copy(deviceName = "宿舍淋浴 1316"),
            summary = "预检通过", nowMs = 2000L
        )
        assertEquals("三楼老设备", kept.name)
    }
}
