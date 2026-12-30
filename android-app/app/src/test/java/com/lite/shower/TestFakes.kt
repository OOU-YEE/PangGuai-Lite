package com.lite.shower

import com.lite.shower.data.CouponSelection
import com.lite.shower.data.KeyValueStore
import com.lite.shower.data.PrecheckResult
import com.lite.shower.data.SkuInfo
import com.lite.shower.session.LocationGateway
import com.lite.shower.session.RawLocation
import com.lite.shower.session.ShowerNetworkGateway
import com.lite.shower.session.ShowerSyncReading
import kotlinx.coroutines.CompletableDeferred
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

class FakeKeyValueStore : KeyValueStore {
    val map = mutableMapOf<String, String>()
    var writes: Int = 0
        private set
    override fun getString(key: String): String? = map[key]
    override fun putString(key: String, value: String?) {
        writes++
        if (value == null) map.remove(key) else map[key] = value
    }
    override fun remove(key: String) {
        writes++
        map.remove(key)
    }
}

fun makePrecheck(
    sn: String = "SN1234567890123",
    skuId: String = "SKU_10023",
    blockers: List<String> = emptyList(),
    warnings: List<String> = emptyList(),
    supportAppUserFinish: Boolean? = true,
    goodsId: String = "GID123"
): PrecheckResult {
    return PrecheckResult(
        sn = sn,
        goodsId = goodsId,
        skuId = skuId,
        categoryCode = "08",
        isBluetooth = 0,
        payment = "按时",
        deviceErrorCode = null,
        needRealName = false,
        locNeedCheck = false,
        supportAppUserFinish = supportAppUserFinish,
        skus = listOf(SkuInfo(skuId, "1号淋浴口", "1号淋浴", "1.50", 1, true)),
        warnings = warnings,
        blockers = blockers
    )
}

class FakeNetworkGateway : ShowerNetworkGateway {
    val unlockCalls = AtomicInteger(0)
    val remoteEndCalls = AtomicInteger(0)
    val showerSyncCalls = AtomicInteger(0)
    val precheckCalls = AtomicInteger(0)
    val smsCalls = AtomicInteger(0)

    @Volatile var precheckHandler: suspend (String) -> PrecheckResult = { makePrecheck(it) }
    @Volatile var unlockHandler: suspend (String) -> Pair<Boolean, String> = { Pair(true, "MSG001|ORDER001") }
    @Volatile var pollMsgSyncHandler: suspend (String, (Int, Boolean, String) -> Unit) -> Boolean = { _, cb ->
        cb(1, true, "state=OK")
        true
    }
    val syncResponses = CopyOnWriteArrayList<Any>()
    val syncGate = CompletableDeferred<Unit>()
    @Volatile var syncSuspends = false
    @Volatile var remoteEndResult: Pair<Boolean, String> = Pair(true, "远程结束请求已受理")
    val lastRemoteEndArgs = CopyOnWriteArrayList<Pair<String, String>>()
    @Volatile var smsResult: String = "验证码已发送"

    override suspend fun precheck(sn: String, onLog: (String) -> Unit): PrecheckResult {
        precheckCalls.incrementAndGet()
        return precheckHandler(sn)
    }

    @Volatile var lastSelectedCoupon: CouponSelection? = null
    val unlockSelectedCoupons = CopyOnWriteArrayList<CouponSelection?>()

    override suspend fun unlockOnce(
        pre: PrecheckResult,
        skuId: String,
        lat: Double,
        lng: Double,
        onLog: (String) -> Unit,
        useIntegral: Boolean,
        selectedCoupon: CouponSelection?
    ): Pair<Boolean, String> {
        unlockCalls.incrementAndGet()
        lastSelectedCoupon = selectedCoupon
        unlockSelectedCoupons.add(selectedCoupon)
        return unlockHandler(skuId)
    }

    override suspend fun pollMsgSync(msgId: String, onAttempt: (Int, Boolean, String) -> Unit): Boolean {
        return pollMsgSyncHandler(msgId, onAttempt)
    }

    override suspend fun showerSync(skuId: String): ShowerSyncReading {
        val callIndex = showerSyncCalls.getAndIncrement()
        if (syncSuspends) {
            syncGate.await()
        }
        val item = synchronized(syncResponses) {
            if (syncResponses.size > callIndex) syncResponses[callIndex] else syncResponses.lastOrNull()
        } ?: ShowerSyncReading(status = 1)
        return when (item) {
            is ShowerSyncReading -> item
            is Throwable -> throw item
            else -> ShowerSyncReading(status = 1)
        }
    }

    override suspend fun remoteEnd(goodsId: String, orderNo: String): Pair<Boolean, String> {
        remoteEndCalls.incrementAndGet()
        lastRemoteEndArgs.add(goodsId to orderNo)
        return remoteEndResult
    }

    override suspend fun sendSmsWithCaptcha(phone: String, captchaVerifyParam: String): String {
        smsCalls.incrementAndGet()
        return smsResult
    }
}

class FakeLocationGateway : LocationGateway {
    var permissionGranted = true
    var locationEnabled = true
    val cached = mutableListOf<RawLocation>()
    var singleResult: RawLocation = RawLocation(31.23040123, 121.47370123, 30f, 0L)
    var singleDelayMs: Long = 0L
    var singleCalls = 0

    override fun hasLocationPermission(): Boolean = permissionGranted
    override fun isLocationEnabled(): Boolean = locationEnabled
    override fun lastKnownFixes(): List<RawLocation> = cached.toList()
    override suspend fun requestSingleLocation(): RawLocation {
        singleCalls++
        if (singleDelayMs > 0) kotlinx.coroutines.delay(singleDelayMs)
        return singleResult
    }
}
