package com.lite.shower.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.appcompat.app.AppCompatActivity
import com.lite.shower.MainActivity
import com.lite.shower.data.CouponDataSource
import com.lite.shower.data.CouponDetail
import com.lite.shower.data.CouponFetchResult
import com.lite.shower.data.CouponGroup
import com.lite.shower.data.CouponItem
import com.lite.shower.data.CouponPolicy
import com.lite.shower.data.CouponSelection
import com.lite.shower.data.DeviceStore
import com.lite.shower.data.OrdersDataSource
import com.lite.shower.data.OrdersFetchResult
import com.lite.shower.data.DailyStatsData
import com.lite.shower.data.LimitRuleData
import com.lite.shower.data.PointsDataSource
import com.lite.shower.data.PointsFetch
import com.lite.shower.data.PointsRepository
import com.lite.shower.data.SignInActivityInfo
import com.lite.shower.data.SignInOutcome
import com.lite.shower.data.UserBalanceData
import com.lite.shower.data.QiekjClient
import com.lite.shower.data.PrecheckResult
import com.lite.shower.data.SavedDevice
import com.lite.shower.data.SessionClue
import com.lite.shower.data.SkuInfo
import com.lite.shower.data.TokenStore
import com.lite.shower.data.DownloadOutcome
import com.lite.shower.data.UpdateCheckResult
import com.lite.shower.data.UpdateDataSource
import com.lite.shower.ui.screens.OrderDetailSummary
import com.lite.shower.ui.screens.OrderItemSummary
import com.lite.shower.ui.screens.OrderPageResult
import com.lite.shower.ui.screens.OrderPromotionSummary
import com.lite.shower.ui.screens.OrderTradeItemSummary
import com.lite.shower.ui.screens.UpdateLogic
import com.lite.shower.session.LocationGateway
import com.lite.shower.session.LocationTracker
import com.lite.shower.session.RawLocation
import com.lite.shower.session.SessionRuntime
import com.lite.shower.session.ShowerNetworkGateway
import com.lite.shower.session.ShowerSessionController
import com.lite.shower.session.ShowerSyncReading
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/**
 * Debug-only fake session harness for walking the real MainActivity shell/screens/overlays
 * without a production token or real device. Never included in release builds.
 */
object FakeSessionRuntime {
    const val DEMO_SN = "869108060000001"
    const val DEMO_SKU = "SKU_10023"
    const val DEMO_GOODS_ID = "DEMO_GID_10023"
    const val DEMO_TOKEN = "FAKE_DEBUG_TOKEN_NOT_PRODUCTION"
    const val DEMO_ORG_ID = "200062473"
    const val DEMO_SHOP_ID = "202207151337080000021414087189"
    const val TAG = "Phase3FakeSession"

    @Volatile var syncMode: String = "ok"
    @Volatile var unlockMode: String = "ok"
    @Volatile var precheckWarnings: Boolean = false
    @Volatile var syncDelayMs: Long = 120L
    @Volatile var precheckDelayMs: Long = 900L
    @Volatile var unlockDelayMs: Long = 700L
    @Volatile var remoteEndDelayMs: Long = 500L
    @Volatile var pollTimeout: Boolean = false
    @Volatile var remoteEndFail: Boolean = false
    @Volatile var precheckBlock: Boolean = false
    @Volatile var multiSku: Boolean = false
    @Volatile var precheckThrowLoginRequired: Boolean = false
    @Volatile var fakeLoginDelayMs: Long = 900L
    @Volatile var flipSkuUnavailabilityOnNextCall: Boolean = false
    @Volatile var skuFlipMode: Boolean = false
    @Volatile var orderScenario: String = "normal"
    @Volatile var pointsScenario: String = "normal"
    @Volatile var isCaptchaDelayMs: Long = 150L
    @Volatile var rawDailyStatsJson: String? = null
    @Volatile var pointsStatsDelayMs: Long = 0L
    @Volatile var lastDailyStatsParserTrace: String = ""
    @Volatile var lastDoSignInTokenSuffix: String = ""
    @Volatile var lastDoSignInActivityId: String = ""
    const val SWITCH_TOKEN_B = "DEBUG_SWITCH_TOKEN_B_002"
    @Volatile var lastUnlockUseIntegral: Boolean = false
    @Volatile var lastUnlockPromotionsJson: String = ""
    @Volatile var lastUnlockSelectedCoupon: CouponSelection? = null
    @Volatile var precheckOrgId: String = DEMO_ORG_ID
    @Volatile var couponScenario: String = "normal"
    val couponCalls = AtomicInteger(0)
    val fakeLoginCalls = AtomicInteger(0)
    val signInDoCalls = AtomicInteger(0)
    val isCaptchaCalls = AtomicInteger(0)
    val balanceCalls = AtomicInteger(0)
    val todaySignInCalls = AtomicInteger(0)
    val limitRuleCalls = AtomicInteger(0)
    val riskCalls = AtomicInteger(0)
    val unlockUseIntegralLog = java.util.concurrent.CopyOnWriteArrayList<Boolean>()
    val bgDriveJobs = java.util.concurrent.CopyOnWriteArrayList<kotlinx.coroutines.Job>()
    val skuPrecheckCallCounter = AtomicInteger(0)

    val precheckCalls = AtomicInteger(0)
    val unlockCalls = AtomicInteger(0)
    val syncCalls = AtomicInteger(0)
    val remoteEndCalls = AtomicInteger(0)

    fun reset() {
        syncMode = "ok"
        unlockMode = "ok"
        precheckWarnings = false
        syncDelayMs = 120L
        precheckDelayMs = 900L
        unlockDelayMs = 700L
        remoteEndDelayMs = 500L
        fakeLoginDelayMs = 900L
        pollTimeout = false
        remoteEndFail = false
        precheckBlock = false
        multiSku = false
        precheckThrowLoginRequired = false
        fakeLoginCalls.set(0)
        flipSkuUnavailabilityOnNextCall = false
        skuFlipMode = false
        skuPrecheckCallCounter.set(0)
        bgDriveJobs.forEach { it.cancel() }
        bgDriveJobs.clear()
        precheckCalls.set(0)
        unlockCalls.set(0)
        syncCalls.set(0)
        remoteEndCalls.set(0)
        pointsScenario = "normal"
        isCaptchaDelayMs = 150L
        rawDailyStatsJson = null
        pointsStatsDelayMs = 0L
        lastDailyStatsParserTrace = ""
        lastDoSignInTokenSuffix = ""
        lastDoSignInActivityId = ""
        lastUnlockUseIntegral = false
        lastUnlockPromotionsJson = ""
        lastUnlockSelectedCoupon = null
        precheckOrgId = DEMO_ORG_ID
        couponScenario = "normal"
        couponCalls.set(0)
        signInDoCalls.set(0)
        isCaptchaCalls.set(0)
        balanceCalls.set(0)
        todaySignInCalls.set(0)
        limitRuleCalls.set(0)
        riskCalls.set(0)
        unlockUseIntegralLog.clear()
    }
}

object FakeSessionTracker {
    @Volatile var lastMainActivity: android.app.Activity? = null
}

/** Debug-only 订单 fake 数据源：覆盖列表正常/分页/空/失败、详情积分抵扣/退款/缺字段/佣金单，零真实写请求。 */
class FakeOrdersDataSource(private val scenario: String) : OrdersDataSource {
    override suspend fun orderList(
        page: Int,
        pageSize: Int,
        orderStatus: String,
        displayTag: String
    ): OrdersFetchResult<OrderPageResult> {
        if (scenario == "slow_home") {
            kotlinx.coroutines.delay(5000L)
            val slowItems = (0 until 7).map { idx ->
                OrderItemSummary(
                    id = "old_acct_$idx",
                    createTime = "2026-11-11 08:08:00",
                    orderStatus = 3,
                    machineName = "旧账号淋浴",
                    tradeItems = listOf(OrderTradeItemSummary(realPrice = "8.88", goodsCategory = "08"))
                )
            }
            return OrdersFetchResult(true, OrderPageResult(slowItems, 7, rawCount = 7))
        }
        if (scenario == "cross_page" || scenario == "cross_page_slow") {
            if (scenario == "cross_page_slow" && page == 2) kotlinx.coroutines.delay(8000L) else kotlinx.coroutines.delay(220L)
            val crossMain = OrderItemSummary(
                id = "cross_main", orderNo = "20261226090000000000099", createTime = "2026-12-26 09:00:00",
                orderStatus = 3, machineName = "跨页主单", waterChannels = listOf("1号出水口"),
                combineNo = "CB_CROSS",
                tradeItems = listOf(OrderTradeItemSummary(realPrice = "4.39", goodsCategory = "08"))
            )
            if (page == 1) {
                val fillers = (0 until 39).map { sampleItem(it + 100).copy(id = "p1_$it", combineNo = "") }
                return OrdersFetchResult(true, OrderPageResult(listOf(crossMain) + fillers, 41, rawCount = 40))
            }
            val crossExtra = OrderItemSummary(
                id = "cross_extra", orderNo = "20261226090000000000100", createTime = "2026-12-26 09:00:00",
                orderStatus = 3, orderType = 7, combineNo = "CB_CROSS",
                tradeItems = listOf(OrderTradeItemSummary(realPrice = "0.02", goodsCategory = "5001"))
            )
            val tail = sampleItem(999).copy(id = "p2_tail")
            return OrdersFetchResult(true, OrderPageResult(listOf(crossExtra, crossMain, sampleItem(100).copy(id = "p1_0"), tail), 41, rawCount = 4))
        }
        kotlinx.coroutines.delay(220L)
        if (scenario == "fail") return OrdersFetchResult(false, errorMessage = "服务端订单服务暂不可用（模拟 msg 原文）")
        if (scenario == "empty") return OrdersFetchResult(true, OrderPageResult(emptyList(), 0))
        if (scenario == "unpaid") {
            val unpaid = listOf(
                OrderItemSummary(id = "u1", orderNo = "20261226100000000000001", createTime = "2026-12-26 10:00:00", orderStatus = 0, orderType = 1, machineName = "淋浴设备", waterChannels = listOf("1号出水口"), tradeItems = listOf(OrderTradeItemSummary(realPrice = "0.09"))),
                OrderItemSummary(id = "u2", orderNo = "20261226090000000000002", createTime = "2026-12-26 09:00:00", orderStatus = 0, orderType = 3, machineName = "淋浴设备", waterChannels = listOf("1号出水口"), tradeItems = listOf(OrderTradeItemSummary(realPrice = "0.12"))),
                OrderItemSummary(id = "u3", orderNo = "20261225080000000000003", createTime = "2026-12-25 08:00:00", orderStatus = 1, orderType = 1, machineName = "淋浴设备", waterChannels = listOf("1号出水口"), tradeItems = listOf(OrderTradeItemSummary(realPrice = "0.06")))
            )
            return OrdersFetchResult(true, OrderPageResult(unpaid, 3))
        }
        val baseItems = sampleOrders()
        val total = if (scenario == "paged") 52 else baseItems.size
        val pageItems = if (scenario == "paged") {
            if (page == 1) (0 until 40).map { idx -> sampleItem(idx) }
            else (40 until total).map { idx -> sampleItem(idx) }
        } else {
            baseItems
        }
        return OrdersFetchResult(true, OrderPageResult(pageItems, total))
    }

    override suspend fun orderDetail(orderId: String, orderNo: String): OrdersFetchResult<OrderDetailSummary> {
        kotlinx.coroutines.delay(220L)
        if (scenario == "fail") return OrdersFetchResult(false, errorMessage = "订单详情加载失败：模拟服务端 msg 原文")
        val base = OrderDetailSummary(
            orderNo = "20261226210500123456789",
            orderStatus = 3,
            orderType = 1,
            createTime = "2026-12-26 21:05:03",
            beginTime = "2026-12-26 21:05:10",
            finishTime = "2026-12-26 21:18:40",
            completeTime = "2026-12-26 21:18:45",
            actualWaterUseTime = "13分钟",
            machineName = "淋浴设备",
            waterChannels = listOf("1号出水口"),
            imei = "86910806151512345",
            markPrice = "0.09",
            payPrice = "0.09",
            paymentDiscountPrice = "0.01",
            payTypeName = "支付宝免密支付",
            payTime = "2026-12-26 21:18:50",
            skuOriginPrices = listOf("0.00"),
            skuIds = listOf("SKU_00001"),
            promotions = listOf(OrderPromotionSummary(promotionType = 8, discountAmount = "0.02"))
        )
        val detail = when (scenario) {
            "refund" -> base.copy(
                orderStatus = 5,
                refundTime = "2026-12-26 21:40:00",
                promotions = emptyList(),
                paymentDiscountPrice = "0.00"
            )
            "missing_fields" -> base.copy(
                machineName = "",
                waterChannels = emptyList(),
                machineFunctionName = "",
                skuIds = emptyList(),
                imei = "",
                beginTime = "",
                finishTime = "",
                completeTime = "",
                actualWaterUseTime = "",
                waterUseValueDesc = "",
                payTypeName = "",
                payTime = "",
                promotions = emptyList(),
                paymentDiscountPrice = "0.00"
            )
            "commission" -> base.copy(commissionTrade = true, payPrice = "0.12")
            else -> if (orderId == "fake_3") base.copy(orderStatus = 5, refundTime = "2026-12-26 21:40:00") else base
        }
        return OrdersFetchResult(true, detail)
    }

    private fun sampleOrders(): List<OrderItemSummary> = listOf(
        sampleItem(0, "0.06", 3),
        sampleItem(1, "0.18", 3).copy(machineName = "宿舍淋浴 01", createTime = "2026-12-24 20:18:00"),
        sampleItem(2, "0.12", 5).copy(machineName = "宿舍淋浴 02", waterChannels = listOf("2号出水口"), createTime = "2026-12-20 19:42:00"),
        sampleItem(3, "0.09", 3).copy(machineName = "宿舍淋浴 01", createTime = "2026-12-18 21:30:00"),
        sampleItem(4, "0.24", 3).copy(machineName = "宿舍淋浴 02", createTime = "2026-12-15 20:06:00")
    )

    private fun sampleItem(idx: Int, price: String = "0.06", status: Int = 3): OrderItemSummary {
        val day = (26 - (idx % 25)).coerceAtLeast(1).toString().padStart(2, '0')
        return OrderItemSummary(
            id = "fake_${idx + 1}",
            orderNo = "202612${day}2105001234567${(10 + idx % 89)}",
            createTime = "2026-12-${day} 21:05:00",
            orderStatus = status,
            orderType = 1,
            machineName = if (idx % 2 == 0) "淋浴设备" else "宿舍淋浴 0${idx % 3 + 1}",
            waterChannels = listOf(if (idx % 2 == 0) "1号出水口" else "2号出水口"),
            tradeItems = listOf(OrderTradeItemSummary(realPrice = price))
        )
    }
}

/** T7 P3 优惠券 debug 假数据（全部虚构：示例门店，不含真实 SN/手机号/门店）。 */
object FakeCouponData {
    fun sampleGroups(): List<CouponGroup> = listOf(
        CouponGroup(
            promotionType = 6,
            isAvailable = true,
            isUsed = false,
            remark = "",
            items = listOf(
                CouponItem(
                    groupPromotionType = 6,
                    promotionId = "SAMPLE_M6_1",
                    oldPromotionId = "",
                    orgId = FakeSessionRuntime.DEMO_ORG_ID,
                    assetId = "SAMPLE_ASSET_1",
                    promotionType = 6,
                    isAvailable = true,
                    isUsed = false,
                    remark = "",
                    detail = CouponDetail(
                        couponType = 1,
                        shopName = "示例门店",
                        orderReachPrice = "20.00",
                        reduce = "3",
                        startDate = "2026-12-01",
                        endDate = "2026-12-31",
                        organizationType = "1"
                    )
                ),
                CouponItem(
                    groupPromotionType = 6,
                    promotionId = "SAMPLE_M6_2",
                    oldPromotionId = "",
                    orgId = FakeSessionRuntime.DEMO_ORG_ID,
                    assetId = "SAMPLE_ASSET_2",
                    promotionType = 6,
                    isAvailable = true,
                    isUsed = true,
                    remark = "",
                    detail = CouponDetail(
                        couponType = 3,
                        shopName = "示例门店",
                        percentage = "8",
                        orderReachPrice = "50.00",
                        startDate = "2026-12-01",
                        endDate = "2026-12-31",
                        organizationType = "1"
                    )
                )
            )
        ),
        CouponGroup(
            promotionType = 7,
            isAvailable = true,
            isUsed = false,
            remark = "",
            items = listOf(
                CouponItem(
                    groupPromotionType = 7,
                    promotionId = "SAMPLE_Q7_1",
                    oldPromotionId = "",
                    orgId = FakeSessionRuntime.DEMO_ORG_ID,
                    assetId = "SAMPLE_ASSET_3",
                    promotionType = 7,
                    isAvailable = false,
                    isUsed = false,
                    remark = "",
                    detail = CouponDetail(
                        couponType = 4,
                        isFree = true,
                        needPay = "0",
                        orderReachPrice = "0",
                        shopName = "",
                        startDate = "2026-12-01",
                        endDate = "2026-12-31"
                    )
                )
            )
        )
    )
}

/** T7 P3 优惠券 debug 假源：覆盖 normal/empty/fail/flaky/missing_identity，零真实请求。 */
class FakeCouponDataSource(private val scenario: String) : CouponDataSource {
    private val attempts = AtomicInteger(0)

    override suspend fun fetchCoupons(orgId: String, categoryCode: String, goodsId: String): CouponFetchResult {
        FakeSessionRuntime.couponCalls.incrementAndGet()
        Log.i(
            FakeSessionRuntime.TAG,
            "FAKE_COUPON_FETCH scenario=$scenario orgId=$orgId categoryCode=$categoryCode goodsId=$goodsId"
        )
        return when (scenario) {
            "normal" -> CouponFetchResult.Success(FakeCouponData.sampleGroups())
            "empty" -> CouponFetchResult.Success(emptyList())
            "fail" -> CouponFetchResult.Failure("模拟服务端原文：优惠券服务暂不可用\n请稍后重试", code = 500)
            "flaky" -> if (attempts.incrementAndGet() == 1) {
                CouponFetchResult.Failure("模拟服务端原文：优惠券服务暂不可用\n请稍后重试", code = 500)
            } else {
                CouponFetchResult.Success(FakeCouponData.sampleGroups())
            }
            "missing_identity" -> CouponFetchResult.MissingIdentity(listOf("orgId"))
            else -> CouponFetchResult.Failure("未知模拟场景：$scenario")
        }
    }
}

private fun wireFakeCouponScenario(scenario: String) {
    FakeSessionRuntime.couponScenario = scenario
    CouponDataSource.setDebugOverrideForTest(if (scenario == "real") null else FakeCouponDataSource(scenario))
}

private fun wireFakeOrdersScenario(scenario: String) {
    OrdersDataSource.setDebugOverrideForTest(if (scenario == "real") null else FakeOrdersDataSource(scenario))
}

private fun wireFakePointsScenario(scenario: String) {
    FakeSessionRuntime.pointsScenario = scenario
    PointsDataSource.setDebugOverrideForTest(
        if (scenario == "real") null else buildDebugPointsSource(scenario)
    )
}

private fun wireFakeUpdateScenario(context: Context, scenario: String) {
    UpdateDataSource.setDebugOverrideForTest(
        if (scenario == "real") null else FakeUpdateDataSource(context.applicationContext, scenario)
    )
}

/**
 * T11 检查更新 debug 假源：不发起任何真实网络/安装请求。
 * 场景：update_newer（默认）/ update_fast / update_same / update_fail / update_noapk /
 * update_baddigest / update_nodigest / update_invaliddigest。
 */
class FakeUpdateDataSource(private val context: Context, private val scenario: String) : UpdateDataSource {
    private val fakeApkUrl =
        "https://github.com/OOU-YEE/PangGuai-Lite/releases/download/v9.9.9/yueban-lite-9.9.9.apk"
    private val fakeApkSize = 5120L
    private val fakeBytes: ByteArray = ByteArray(fakeApkSize.toInt()) { (it % 251).toByte() }
    private val fakeSha: String =
        MessageDigest.getInstance("SHA-256").digest(fakeBytes).joinToString("") { String.format(Locale.US, "%02x", it) }

    override suspend fun fetchLatest(): UpdateCheckResult {
        delay(if (scenario == "update_slow") 3000L else 600L)
        Log.i(FakeSessionRuntime.TAG, "UPDATE_FAKE_FETCH scenario=$scenario")
        val html = "https://github.com/OOU-YEE/PangGuai-Lite/releases/tag/v9.9.9"
        return when (scenario) {
            "update_fail" -> UpdateCheckResult.Failure(UpdateLogic.UpdateFailureKind.NETWORK, "模拟网络异常")
            "update_same", "update_slow", "normal" -> UpdateCheckResult.Success(
                UpdateLogic.ReleaseInfo(
                    tagName = "v0.1.2",
                    notes = "- 修复若干问题",
                    htmlUrl = "https://github.com/OOU-YEE/PangGuai-Lite/releases/tag/v0.1.2",
                    apkUrl = null,
                    apkSize = 0L,
                    apkSha256 = null
                )
            )
            "update_noapk" -> UpdateCheckResult.Success(
                UpdateLogic.ReleaseInfo("v9.9.9", "无安装包场景", html, null, 0L, null)
            )
            "update_baddigest" -> UpdateCheckResult.Success(
                UpdateLogic.ReleaseInfo(
                    "v9.9.9",
                    "## 更新内容\n- 新增应用内检查更新\n- 修复若干问题",
                    html,
                    fakeApkUrl,
                    fakeApkSize,
                    "0".repeat(64)
                )
            )
            "update_nodigest" -> UpdateCheckResult.Success(
                UpdateLogic.ReleaseInfo(
                    "v9.9.9",
                    "## 更新内容\n- 未提供校验值场景",
                    html,
                    fakeApkUrl,
                    fakeApkSize,
                    null
                )
            )
            "update_invaliddigest" -> UpdateCheckResult.Success(
                UpdateLogic.ReleaseInfo(
                    tagName = "v9.9.9",
                    notes = "## 更新内容\n- 校验值格式无效场景",
                    htmlUrl = html,
                    apkUrl = fakeApkUrl,
                    apkSize = fakeApkSize,
                    apkSha256 = null,
                    digestInvalid = true
                )
            )
            else -> UpdateCheckResult.Success(
                UpdateLogic.ReleaseInfo(
                    tagName = "v9.9.9",
                    notes = "## 更新内容\n- 新增应用内检查更新\n- 优化下载与校验\n- 修复若干问题",
                    htmlUrl = html,
                    apkUrl = fakeApkUrl,
                    apkSize = fakeApkSize,
                    apkSha256 = fakeSha
                )
            )
        }
    }

    override suspend fun downloadApk(
        url: String,
        expectedSha256: String?,
        onProgress: (Long, Long) -> Unit
    ): DownloadOutcome {
        Log.i(FakeSessionRuntime.TAG, "UPDATE_FAKE_DOWNLOAD_START scenario=$scenario url=$url")
        val rawTag = UpdateLogic.tagFromDownloadUrl(url) ?: "v9.9.9"
        val safeTag = UpdateLogic.safeTag(rawTag)
        val dir = File(context.filesDir, "update").apply { mkdirs() }
        val target = File(dir, UpdateLogic.apkFileName(safeTag))
        val part = File(dir, UpdateLogic.partFileName(safeTag, UUID.randomUUID().toString()))
        UpdateLogic.staleFilesFilter(
            dir.list()?.toList().orEmpty(),
            ownPartName = part.name,
            ownTargetName = target.name
        ).forEach { stale -> File(dir, stale).delete() }
        return try {
            var done = 0
            FileOutputStream(part).use { out ->
                while (done < fakeBytes.size) {
                    delay(if (scenario == "update_fast") 120L else 500L)
                    val n = minOf(512, fakeBytes.size - done)
                    out.write(fakeBytes, done, n)
                    done += n
                    onProgress(done.toLong(), fakeBytes.size.toLong())
                    if (done == 512 && scenario != "update_fast") delay(5000L)
                }
            }
            if (!expectedSha256.isNullOrBlank() && !fakeSha.equals(expectedSha256, ignoreCase = true)) {
                UpdateLogic.deleteOwnPart(dir, part.name)
                Log.i(FakeSessionRuntime.TAG, "UPDATE_FAKE_DOWNLOAD_MISMATCH expected=$expectedSha256 actual=$fakeSha")
                DownloadOutcome.Failure(UpdateLogic.DownloadFailureKind.CHECKSUM_MISMATCH, fakeSha)
            } else {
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
                Log.i(FakeSessionRuntime.TAG, "UPDATE_FAKE_DOWNLOAD_OK bytes=${fakeBytes.size} path=${target.absolutePath}")
                DownloadOutcome.Success(target.absolutePath, fakeBytes.size.toLong())
            }
        } catch (e: CancellationException) {
            UpdateLogic.deleteOwnPart(dir, part.name)
            Log.i(FakeSessionRuntime.TAG, "UPDATE_FAKE_DOWNLOAD_CANCELLED part=${part.name}")
            throw e
        } catch (e: Throwable) {
            UpdateLogic.deleteOwnPart(dir, part.name)
            throw e
        }
    }
}

/**
 * A1 debug 桥接源：余额/签到等仍走 FakePointsDataSource（零真实网络），
 * 唯独 dailStatistics 走真实 QiekjPointsDataSource.dailStatistics（org.json + PointsLogic 字段解析），
 * 其 HTTP 层由 rawDailyStatsJson 在 ApiResult 层注入，绝不直返 DTO。
 */
private fun buildDebugPointsSource(scenario: String): PointsDataSource {
    val delegate = FakePointsDataSource(scenario)
    return object : PointsDataSource by delegate {
        override suspend fun dailStatistics(token: String): PointsFetch<DailyStatsData> {
            if (scenario == "token_switch_slow") {
                return accountSwitchStats(token)
            }
            val extraDelay = FakeSessionRuntime.pointsStatsDelayMs
            if (extraDelay > 0L) delay(extraDelay)
            val raw = FakeSessionRuntime.rawDailyStatsJson ?: return delegate.dailStatistics(token)
            val apiResult = try {
                val obj = org.json.JSONObject(raw)
                val code = if (obj.has("code")) obj.optInt("code") else 0
                val msg = obj.optString("msg", "ok")
                val data: Any? = when {
                    obj.has("data") && !obj.isNull("data") -> obj.get("data")
                    obj.has("dailyEarnIntegral") || obj.has("dailyUnearnedIntegral") || obj.has("dailyEarnedIntegral") -> obj
                    else -> null
                }
                com.lite.shower.data.ApiResult(httpStatus = 200, code = code, msg = msg, data = data)
            } catch (e: Exception) {
                com.lite.shower.data.ApiResult(httpStatus = 200, code = -1, msg = "raw json parse fail: ${e.message}")
            }
            val realSource = com.lite.shower.data.QiekjPointsDataSource(
                tokenProvider = { token },
                dailStatsApiOverride = { apiResult }
            )
            val res = realSource.dailStatistics(token)
            FakeSessionRuntime.lastDailyStatsParserTrace =
                "ok=${res.ok} earned=${res.value?.dailyEarned} unearned=${res.value?.dailyUnearned} msg=${res.msg}"
            Log.i(FakeSessionRuntime.TAG, "A1_REAL_PARSER_TRACE ${FakeSessionRuntime.lastDailyStatsParserTrace} raw=$raw")
            return res
        }

        override suspend fun userBalance(token: String): PointsFetch<UserBalanceData> =
            if (scenario == "token_switch_slow") accountSwitchBalance(token) else delegate.userBalance(token)

        override suspend fun todaySignIn(token: String): PointsFetch<Boolean> =
            if (scenario == "token_switch_slow") {
                delay(if (token == FakeSessionRuntime.SWITCH_TOKEN_B) 200L else 5000L)
                PointsFetch(true, token != FakeSessionRuntime.SWITCH_TOKEN_B)
            } else delegate.todaySignIn(token)

        override suspend fun signInActivity(token: String): PointsFetch<SignInActivityInfo> =
            if (scenario == "token_switch_slow") accountSwitchActivity(token) else delegate.signInActivity(token)

        override suspend fun doSignIn(token: String, activityId: String): PointsFetch<SignInOutcome> =
            if (scenario == "token_switch_slow") {
                FakeSessionRuntime.lastDoSignInTokenSuffix = token.takeLast(4)
                FakeSessionRuntime.lastDoSignInActivityId = activityId
                Log.i(FakeSessionRuntime.TAG, "DO_SIGNIN_TRACE tokenTail=${token.takeLast(4)} activityId=$activityId")
                PointsFetch(true, SignInOutcome("12", "8"))
            } else delegate.doSignIn(token, activityId)
    }
}

private suspend fun accountSwitchBalance(token: String): PointsFetch<UserBalanceData> {
    if (token == FakeSessionRuntime.SWITCH_TOKEN_B) {
        delay(200L)
        return PointsFetch(true, UserBalanceData("222", "0.55", "2220"))
    }
    delay(5000L)
    return PointsFetch(true, UserBalanceData("111", "0.11", "1110"))
}

private suspend fun accountSwitchActivity(token: String): PointsFetch<SignInActivityInfo> {
    if (token == FakeSessionRuntime.SWITCH_TOKEN_B) {
        delay(200L)
        return PointsFetch(true, SignInActivityInfo("ACT_B_DEBUG_002", 8))
    }
    delay(300L)
    return PointsFetch(true, SignInActivityInfo("ACT_A_DEBUG_001", 3))
}

private suspend fun accountSwitchStats(token: String): PointsFetch<DailyStatsData> {
    if (token == FakeSessionRuntime.SWITCH_TOKEN_B) {
        delay(250L)
        return PointsFetch(true, DailyStatsData(12, 36))
    }
    delay(5000L)
    return PointsFetch(true, DailyStatsData(0, 10))
}

/** Debug-only 积分/签到/抵扣 fake 源：零真实网络与扣费，覆盖四态、六态、滑块与自动签到分支。 */
class FakePointsDataSource(private val scenario: String) : PointsDataSource {
    @Volatile
    private var signedState: Boolean = scenario == "signed"

    private fun msgFail(text: String, code: Int = 500) = PointsFetch<Nothing>(false, msg = text, code = code)

    override suspend fun userBalance(token: String): PointsFetch<UserBalanceData> {
        FakeSessionRuntime.balanceCalls.incrementAndGet()
        delay(220L)
        if (scenario == "fail" || scenario == "balance_fail") {
            return PointsFetch(false, msg = "余额接口返回失败：系统维护中（模拟服务端原文）", code = 5001)
        }
        val integral = if (signedState) "132" else "120"
        val amount = if (scenario == "amount_invalid") "-5" else if (signedState) "0.33" else "0.30"
        return PointsFetch(
            true,
            UserBalanceData(integralText = integral, integralAmount = amount, cumulateIntegralText = "1250")
        )
    }

    override suspend fun todaySignIn(token: String): PointsFetch<Boolean> {
        FakeSessionRuntime.todaySignInCalls.incrementAndGet()
        delay(180L)
        if (scenario == "fail") return PointsFetch(false, msg = "签到状态查询失败：服务异常（模拟原文）", code = 5002)
        return PointsFetch(true, signedState)
    }

    override suspend fun signInActivity(token: String): PointsFetch<SignInActivityInfo> {
        delay(120L)
        return PointsFetch(true, SignInActivityInfo("FAKE_SIGN_ACT_001", if (signedState) 5 else 4))
    }

    override suspend fun doSignIn(token: String, activityId: String): PointsFetch<SignInOutcome> {
        FakeSessionRuntime.signInDoCalls.incrementAndGet()
        delay(if (scenario == "sign_inflight") 2000L else 700L)
        if (scenario == "sign_fail") {
            return PointsFetch(false, msg = "签到未成功：今日名额已满（模拟服务端 msg 原文）", code = 4101)
        }
        if (scenario == "sign_verify" || scenario == "auto_verify_captcha") {
            return PointsFetch(false, msg = "操作存在风险，请先完成滑块安全验证（模拟风控原文）", code = 4020)
        }
        signedState = true
        return PointsFetch(true, SignInOutcome(totalIntegral = "12", totalDays = "5"))
    }

    override suspend fun dailStatistics(token: String): PointsFetch<DailyStatsData> {
        delay(200L)
        if (scenario == "fail") return PointsFetch(false, msg = "日统计查询失败（模拟）", code = 5003)
        return PointsFetch(true, DailyStatsData(dailyEarned = if (signedState) 12 else 0, dailyUnearned = 36))
    }

    override suspend fun isCaptchaRequired(token: String): PointsFetch<Boolean> {
        FakeSessionRuntime.isCaptchaCalls.incrementAndGet()
        delay(FakeSessionRuntime.isCaptchaDelayMs)
        return PointsFetch(true, scenario == "need_captcha" || scenario == "auto_verify_captcha")
    }

    override suspend fun limitRule(token: String): PointsFetch<LimitRuleData> {
        FakeSessionRuntime.limitRuleCalls.incrementAndGet()
        delay(250L)
        return when (scenario) {
            "deduct_rule_fail" -> PointsFetch(false, msg = "抵扣规则请求失败（模拟原文）", code = 5031)
            "deduct_zero" -> PointsFetch(true, LimitRuleData(0, true, 100))
            "deduct_gate" -> PointsFetch(true, LimitRuleData(120, false, 200))
            else -> PointsFetch(true, LimitRuleData(120, true, 50))
        }
    }

    override suspend fun checkUserIsRisk(token: String): PointsFetch<Boolean> {
        FakeSessionRuntime.riskCalls.incrementAndGet()
        if (scenario == "deduct_slow_check") {
            delay(2500L)
            return PointsFetch(true, false)
        }
        delay(350L)
        return when (scenario) {
            "deduct_risk" -> PointsFetch(true, true)
            "deduct_risk_fail" -> PointsFetch(false, msg = "风控接口超时（模拟网络异常）", code = null)
            else -> PointsFetch(true, false)
        }
    }
}

class FakeNetworkGateway : ShowerNetworkGateway {
    override suspend fun precheck(sn: String, onLog: (String) -> Unit): PrecheckResult {
        FakeSessionRuntime.precheckCalls.incrementAndGet()
        delay(FakeSessionRuntime.precheckDelayMs)
        if (FakeSessionRuntime.precheckThrowLoginRequired) {
            throw IllegalStateException("模拟服务端鉴权失败：未登录或 Token 失效")
        }
        if (FakeSessionRuntime.precheckBlock) {
            return PrecheckResult(
                sn = sn,
                goodsId = "",
                skuId = "",
                categoryCode = "08",
                isBluetooth = 0,
                payment = "支付宝免密",
                deviceErrorCode = null,
                needRealName = false,
                locNeedCheck = false,
                supportAppUserFinish = true,
                skus = emptyList(),
                warnings = emptyList(),
                blockers = listOf("模拟停水预检拦截：未识别到可停止设备"),
                orgId = FakeSessionRuntime.precheckOrgId,
                shopId = FakeSessionRuntime.DEMO_SHOP_ID
            )
        }
        val flipCall = FakeSessionRuntime.skuPrecheckCallCounter.incrementAndGet()
        val skuList = if (FakeSessionRuntime.skuFlipMode) {
            // R7 走查：保持默认选中 SKU_10023 可用，翻转非选中 SKU_20002 可用性
            val secondStock = if (flipCall % 2 == 1) 1 else 0
            listOf(
                SkuInfo(
                    skuId = FakeSessionRuntime.DEMO_SKU,
                    name = "1号淋浴口",
                    feature = "1号出水口",
                    price = "1.50",
                    stockState = 1,
                    scanAvailable = true
                ),
                SkuInfo(
                    skuId = "SKU_20002",
                    name = "2号淋浴口",
                    feature = "2号出水口",
                    price = "2.00",
                    stockState = secondStock,
                    scanAvailable = true
                )
            )
        } else if (FakeSessionRuntime.multiSku) {
            listOf(
                SkuInfo(
                    skuId = FakeSessionRuntime.DEMO_SKU,
                    name = "1号淋浴口",
                    feature = "1号出水口",
                    price = "1.50",
                    stockState = 1,
                    scanAvailable = true
                ),
                SkuInfo(
                    skuId = "SKU_20002",
                    name = "2号淋浴口",
                    feature = "2号出水口",
                    price = "2.00",
                    stockState = 1,
                    scanAvailable = true
                ),
                SkuInfo(
                    skuId = "SKU_30003",
                    name = "3号淋浴口",
                    feature = "3号出水口",
                    price = "2.50",
                    stockState = 0,
                    scanAvailable = true
                )
            )
        } else {
            listOf(
                SkuInfo(
                    skuId = FakeSessionRuntime.DEMO_SKU,
                    name = "1号淋浴口",
                    feature = "1号出水口",
                    price = "1.50",
                    stockState = 1,
                    scanAvailable = true
                )
            )
        }
        return PrecheckResult(
            sn = sn,
            goodsId = FakeSessionRuntime.DEMO_GOODS_ID,
            skuId = FakeSessionRuntime.DEMO_SKU,
            categoryCode = "08",
            isBluetooth = 0,
            payment = "支付宝免密",
            deviceErrorCode = null,
            needRealName = false,
            locNeedCheck = false,
            supportAppUserFinish = true,
            skus = skuList,
            warnings = if (FakeSessionRuntime.precheckWarnings) {
                listOf("模拟非阻断提示：请确认设备旁无人")
            } else {
                emptyList()
            },
            blockers = emptyList(),
            orgId = FakeSessionRuntime.precheckOrgId,
            shopId = FakeSessionRuntime.DEMO_SHOP_ID
        )
    }

    override suspend fun unlockOnce(
        pre: PrecheckResult,
        skuId: String,
        lat: Double,
        lng: Double,
        onLog: (String) -> Unit,
        useIntegral: Boolean,
        selectedCoupon: CouponSelection?
    ): Pair<Boolean, String> {
        FakeSessionRuntime.unlockCalls.incrementAndGet()
        FakeSessionRuntime.lastUnlockUseIntegral = useIntegral
        FakeSessionRuntime.unlockUseIntegralLog.add(useIntegral)
        FakeSessionRuntime.lastUnlockSelectedCoupon = selectedCoupon
        FakeSessionRuntime.lastUnlockPromotionsJson = CouponPolicy.buildPromotionsJson(useIntegral, selectedCoupon)
        Log.i(
            FakeSessionRuntime.TAG,
            "FAKE_UNLOCK_RECEIVED useIntegral=$useIntegral coupon=${selectedCoupon?.promotionId ?: "-"} " +
                "couponType=${selectedCoupon?.promotionType ?: "-"} promotions=${FakeSessionRuntime.lastUnlockPromotionsJson}"
        )
        delay(FakeSessionRuntime.unlockDelayMs)
        return if (FakeSessionRuntime.unlockMode == "fail") {
            Pair(false, "启动失败：模拟风控拒绝\n第二行服务端原文")
        } else {
            Pair(true, "FAKE_MSG_001|FAKE_ORDER_001")
        }
    }

    override suspend fun pollMsgSync(msgId: String, onAttempt: (Int, Boolean, String) -> Unit): Boolean {
        if (FakeSessionRuntime.pollTimeout) return false
        onAttempt(1, true, "state=OK")
        return true
    }

    override suspend fun showerSync(skuId: String): ShowerSyncReading {
        FakeSessionRuntime.syncCalls.incrementAndGet()
        delay(FakeSessionRuntime.syncDelayMs)
        return when (FakeSessionRuntime.syncMode) {
            "transport" -> ShowerSyncReading(-1, transportError = "模拟断网")
            "device_error" -> ShowerSyncReading(6, msg = "设备异常（模拟）")
            "ended" -> ShowerSyncReading(3, msg = "用水已结束（模拟）")
            else -> ShowerSyncReading(1, msg = "运行中（模拟）")
        }
    }

    override suspend fun remoteEnd(goodsId: String, orderNo: String): Pair<Boolean, String> {
        FakeSessionRuntime.remoteEndCalls.incrementAndGet()
        delay(FakeSessionRuntime.remoteEndDelayMs)
        if (FakeSessionRuntime.remoteEndFail) {
            return Pair(false, "远程结束未成功（模拟；请检查现场水流并长按机身物理结束键）")
        }
        return Pair(true, "远程结束请求已受理（模拟；请现场确认已停止出水）")
    }

    override suspend fun sendSmsWithCaptcha(phone: String, captchaVerifyParam: String): String = "ok"
}

class FakeLocationGateway : LocationGateway {
    override fun hasLocationPermission(): Boolean = true
    override fun isLocationEnabled(): Boolean = true
    override fun lastKnownFixes(): List<RawLocation> = listOf(
        RawLocation(31.23040123, 121.47370123, 25f, SystemClock.elapsedRealtime())
    )
    override suspend fun requestSingleLocation(): RawLocation =
        RawLocation(31.23040123, 121.47370123, 25f, SystemClock.elapsedRealtime())
}

class FakeSessionLauncherActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FakeSessionRuntime.reset()
        val scenario = intent.getStringExtra("scenario") ?: "normal"
        wireFakeOrdersScenario(intent.getStringExtra("orderScenario") ?: scenario.takeIf {
            it in setOf("empty", "fail", "paged", "unpaid", "refund", "missing_fields", "commission")
        } ?: "normal")
        wireFakePointsScenario(intent.getStringExtra("pointsScenario") ?: "normal")
        val couponScenario = intent.getStringExtra("couponScenario") ?: "normal"
        wireFakeCouponScenario(couponScenario)
        FakeSessionRuntime.precheckOrgId = if (couponScenario == "missing_identity") "" else FakeSessionRuntime.DEMO_ORG_ID
        wireFakeUpdateScenario(this, intent.getStringExtra("updateScenario") ?: "normal")
        val autoSignPref = intent.hasExtra("autoSignInEnabled") && intent.getBooleanExtra("autoSignInEnabled", false)
        PointsRepository.setAutoSignInEnabled(this, autoSignPref)
        if (intent.hasExtra("autoSignInEnabled")) {
            getSharedPreferences(DeviceStore.PREFS_NAME, Context.MODE_PRIVATE)
                .edit().remove(PointsRepository.AUTO_SIGN_FAIL_DATE_KEY).apply()
        }
        val palette = intent.getStringExtra("palette")
        val syncMode = intent.getStringExtra("syncMode")
        val syncDelay = intent.getStringExtra("syncDelayMs")?.toLongOrNull()
        if (syncMode != null) FakeSessionRuntime.syncMode = syncMode
        if (syncDelay != null) FakeSessionRuntime.syncDelayMs = syncDelay
        if (intent.getBooleanExtra("warnings", false)) FakeSessionRuntime.precheckWarnings = true
        if (intent.getBooleanExtra("unlockFail", false)) FakeSessionRuntime.unlockMode = "fail"
        if (intent.getBooleanExtra("pollTimeout", false)) FakeSessionRuntime.pollTimeout = true
        if (intent.getBooleanExtra("remoteEndFail", false)) FakeSessionRuntime.remoteEndFail = true
        if (intent.getBooleanExtra("precheckBlock", false)) FakeSessionRuntime.precheckBlock = true

        val store = SessionRuntime.deviceStore(this)
        store.listDevices().forEach { store.removeDevice(it.sn) }
        store.clearSessionClue()
        if (!intent.getBooleanExtra("noDevice", false)) {
            store.saveDevice(
                SavedDevice(
                    sn = FakeSessionRuntime.DEMO_SN,
                    name = "宿舍淋浴 01",
                    skuId = FakeSessionRuntime.DEMO_SKU,
                    skuLabel = "1号出水口",
                    referencePrice = "1.50",
                    goodsId = FakeSessionRuntime.DEMO_GOODS_ID,
                    categoryCode = "08",
                    payment = "支付宝免密",
                    supportAppUserFinish = true,
                    orgId = if (couponScenario == "missing_identity") "" else FakeSessionRuntime.DEMO_ORG_ID
                ),
                setAsDefault = true
            )
        }
        if (!palette.isNullOrBlank()) {
            SessionRuntime.themeBridge(this).persistAndApply(palette)
        }

        val tokenStore = TokenStore(this)
        if (scenario == "recovery_notoken" || intent.getBooleanExtra("noToken", false)) {
            tokenStore.clear()
        } else {
            tokenStore.saveToken(FakeSessionRuntime.DEMO_TOKEN)
        }
        FakeSessionRuntime.orderScenario = intent.getStringExtra("orderScenario").orEmpty().ifBlank { "normal" }
        com.lite.shower.ui.screens.AccountScreen.setDebugSmsLoginExecutorForTest(null)

        if (scenario == "recovery" || scenario == "recovery_notoken") {
            val now = System.currentTimeMillis()
            val bootCount = try {
                Settings.Global.getLong(contentResolver, Settings.Global.BOOT_COUNT, -1L)
            } catch (_: Exception) {
                -1L
            }
            store.saveSessionClue(
                SessionClue(
                    lastActiveSn = FakeSessionRuntime.DEMO_SN,
                    skuId = FakeSessionRuntime.DEMO_SKU,
                    startWallMs = now - 70_000L,
                    bootCount = bootCount,
                    bootWallMs = now - SystemClock.elapsedRealtime(),
                    goodsId = FakeSessionRuntime.DEMO_GOODS_ID
                )
            )
        }

        val controller = ShowerSessionController(
            network = FakeNetworkGateway(),
            deviceStore = store,
            locationTracker = LocationTracker(
                FakeLocationGateway(),
                elapsedRealtimeProvider = { SystemClock.elapsedRealtime() }
            ),
            hasTokenProvider = { tokenStore.loadToken().isNotBlank() },
            elapsedRealtimeProvider = { SystemClock.elapsedRealtime() },
            wallClockProvider = { System.currentTimeMillis() },
            bootCountProvider = {
                try {
                    Settings.Global.getLong(contentResolver, Settings.Global.BOOT_COUNT, -1L)
                } catch (_: Exception) {
                    -1L
                }
            },
            bootWallMsProvider = { System.currentTimeMillis() - SystemClock.elapsedRealtime() },
            dispatcher = Dispatchers.Default
        )
        injectController(controller)
        Log.i(
            FakeSessionRuntime.TAG,
            "LAUNCH scenario=$scenario palette=${palette.orEmpty()} sync=${FakeSessionRuntime.syncMode} " +
                "warnings=${FakeSessionRuntime.precheckWarnings} unlock=${FakeSessionRuntime.unlockMode}"
        )
        startActivity(
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
        )
        finish()
    }

    private fun injectController(controller: ShowerSessionController) {
        try {
            val field = SessionRuntime::class.java.getDeclaredField("controllerInstance")
            field.isAccessible = true
            (field.get(null) as? ShowerSessionController)?.dispose()
            MainActivity.resetColdStartRecoveryForDebug()
            field.set(null, controller)
        } catch (e: Exception) {
            Log.e(FakeSessionRuntime.TAG, "INJECT_FAILED", e)
        }
    }
}

class FakeSessionControlReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_SET_SYNC -> {
                intent.getStringExtra("mode")?.let { FakeSessionRuntime.syncMode = it }
            }
            ACTION_SET_UNLOCK -> {
                intent.getStringExtra("mode")?.let { FakeSessionRuntime.unlockMode = it }
            }
            ACTION_SET_DELAYS -> {
                intent.getStringExtra("syncDelayMs")?.toLongOrNull()?.let {
                    FakeSessionRuntime.syncDelayMs = it
                }
                intent.getStringExtra("precheckDelayMs")?.toLongOrNull()?.let {
                    FakeSessionRuntime.precheckDelayMs = it
                }
                intent.getStringExtra("fakeLoginDelayMs")?.toLongOrNull()?.let {
                    FakeSessionRuntime.fakeLoginDelayMs = it
                    Log.i(FakeSessionRuntime.TAG, "DELAYS_UPDATED fakeLoginDelayMs=${FakeSessionRuntime.fakeLoginDelayMs}")
                }
            }
            ACTION_RESET -> {
                SessionRuntime.controller(context).resetToHome()
                FakeSessionRuntime.reset()
                com.lite.shower.ui.screens.AccountScreen.setDebugSmsLoginExecutorForTest(null)
                Log.i(FakeSessionRuntime.TAG, "FAKE_LOGIN_HOOK_CLEARED_BY_RESET fakeLoginDelayMs=${FakeSessionRuntime.fakeLoginDelayMs}")
            }
            ACTION_DEBUG_D1 -> {
                when (val d1Action = intent.getStringExtra("action")) {
                    "set_points_scenario" -> {
                        val ps = intent.getStringExtra("pointsScenario") ?: "normal"
                        FakeSessionRuntime.signInDoCalls.set(0)
                        FakeSessionRuntime.isCaptchaCalls.set(0)
                        FakeSessionRuntime.balanceCalls.set(0)
                        FakeSessionRuntime.todaySignInCalls.set(0)
                        FakeSessionRuntime.limitRuleCalls.set(0)
                        FakeSessionRuntime.riskCalls.set(0)
                        wireFakePointsScenario(ps)
                        if (intent.hasExtra("autoSignInEnabled")) {
                            PointsRepository.setAutoSignInEnabled(context, intent.getBooleanExtra("autoSignInEnabled", false))
                        }
                        if (intent.getBooleanExtra("noToken", false)) TokenStore(context).clear()
                        else if (intent.getBooleanExtra("restoreToken", false)) TokenStore(context).saveToken(FakeSessionRuntime.DEMO_TOKEN)
                        val act = FakeSessionTracker.lastMainActivity as? com.lite.shower.MainActivity
                        act?.runOnUiThread {
                            val routerField = act.javaClass.getDeclaredField("router").apply { isAccessible = true }
                            val router = routerField.get(act) as com.lite.shower.ui.nav.ScreenRouter
                            router.topScreen?.onShown()
                            router.topScreen?.onRefresh()
                            router.topScreen?.render(SessionRuntime.controller(context).state.value)
                        }
                        Log.i(
                            FakeSessionRuntime.TAG,
                            "POINTS_SCENARIO_SET scenario=$ps autoSign=${PointsRepository.autoSignInEnabled(context)}"
                        )
                    }
                    "set_update_scenario" -> {
                        val us = intent.getStringExtra("updateScenario") ?: "normal"
                        wireFakeUpdateScenario(context, us)
                        Log.i(FakeSessionRuntime.TAG, "UPDATE_SCENARIO_SET scenario=$us")
                    }
                    "set_coupon_scenario" -> {
                        val cs = intent.getStringExtra("couponScenario") ?: "normal"
                        wireFakeCouponScenario(cs)
                        Log.i(FakeSessionRuntime.TAG, "FAKE_COUPON_SCENARIO=$cs")
                    }
                    "open_coupons" -> {
                        val act = FakeSessionTracker.lastMainActivity as? com.lite.shower.MainActivity
                        if (act != null) {
                            act.runOnUiThread {
                                try {
                                    val m = com.lite.shower.MainActivity::class.java.getDeclaredMethod("openCouponCenter")
                                    m.isAccessible = true
                                    m.invoke(act)
                                    Log.i(FakeSessionRuntime.TAG, "FAKE_OPEN_COUPONS invoked")
                                } catch (e: Exception) {
                                    Log.e(FakeSessionRuntime.TAG, "FAKE_OPEN_COUPONS failed", e)
                                }
                            }
                        } else {
                            Log.e(FakeSessionRuntime.TAG, "FAKE_OPEN_COUPONS no MainActivity ref")
                        }
                    }
                    "open_about" -> {
                        val act = FakeSessionTracker.lastMainActivity as? com.lite.shower.MainActivity
                        act?.runOnUiThread {
                            val m = act.javaClass.getDeclaredMethod("openAbout").apply { isAccessible = true }
                            m.invoke(act)
                        }
                        Log.i(FakeSessionRuntime.TAG, "OPEN_ABOUT")
                    }
                    "auto_signin_reset_and_run" -> {
                        val repo = PointsRepository.getInstance(context) { TokenStore(context).loadToken() }
                        repo.resetAutoSignInAttemptForDebug()
                        if (intent.hasExtra("autoSignInEnabled")) {
                            PointsRepository.setAutoSignInEnabled(context, intent.getBooleanExtra("autoSignInEnabled", false))
                        }
                        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
                            val stage = SessionRuntime.controller(context).state.value
                            val ok = repo.tryAutoSignIn(stage.isStartLocked, "debug_trigger")
                            Log.i(
                                FakeSessionRuntime.TAG,
                                "AUTO_SIGNIN_DEBUG_RESULT ok=$ok log=${repo.lastAutoSignInAttemptLog} " +
                                    "signDo=${FakeSessionRuntime.signInDoCalls.get()} isCaptchaCalls=${FakeSessionRuntime.isCaptchaCalls.get()} " +
                                    "signedToday=${repo.snapshot.signedToday} verifyFlag=${repo.snapshot.autoSignVerifyRequired}"
                            )
                        }
                    }
                    "auto_signin_repeat_check" -> {
                        val prefs = context.getSharedPreferences(DeviceStore.PREFS_NAME, Context.MODE_PRIVATE)
                        val savedDate = prefs.getString(PointsRepository.AUTO_SIGN_FAIL_DATE_KEY, null)
                        val repo = PointsRepository.getInstance(context) { TokenStore(context).loadToken() }
                        repo.resetAutoSignInAttemptForDebug()
                        FakeSessionRuntime.signInDoCalls.set(0)
                        FakeSessionRuntime.isCaptchaCalls.set(0)
                        if (intent.getBooleanExtra("clearDate", false)) {
                            prefs.edit().remove(PointsRepository.AUTO_SIGN_FAIL_DATE_KEY).apply()
                        } else if (savedDate != null) {
                            prefs.edit().putString(PointsRepository.AUTO_SIGN_FAIL_DATE_KEY, savedDate).apply()
                        }
                        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
                            val stage = SessionRuntime.controller(context).state.value
                            val ok = repo.tryAutoSignIn(stage.isStartLocked, "repeat_check")
                            Log.i(
                                FakeSessionRuntime.TAG,
                                "AUTO_SIGNIN_DEBUG_RESULT ok=$ok log=${repo.lastAutoSignInAttemptLog} signDo=${FakeSessionRuntime.signInDoCalls.get()}"
                                    + " isCaptchaCalls=${FakeSessionRuntime.isCaptchaCalls.get()}"
                            )
                        }
                    }
                    "print_points_counts" -> {
                        Log.i(
                            FakeSessionRuntime.TAG,
                            "POINTS_COUNTS balance=${FakeSessionRuntime.balanceCalls.get()} " +
                                "today=${FakeSessionRuntime.todaySignInCalls.get()} signDo=${FakeSessionRuntime.signInDoCalls.get()} " +
                                "isCaptcha=${FakeSessionRuntime.isCaptchaCalls.get()} limit=${FakeSessionRuntime.limitRuleCalls.get()} " +
                                "risk=${FakeSessionRuntime.riskCalls.get()} stage=${SessionRuntime.controller(context).state.value.stage}"
                        )
                    }
                    "r2_switch_token" -> {
                        val mode = intent.getStringExtra("mode") ?: "B"
                        val ts = TokenStore(context)
                        when (mode) {
                            "B" -> ts.saveToken(FakeSessionRuntime.SWITCH_TOKEN_B)
                            "A" -> ts.saveToken(FakeSessionRuntime.DEMO_TOKEN)
                            "clear" -> ts.clear()
                        }
                        val act = FakeSessionTracker.lastMainActivity as? com.lite.shower.MainActivity
                        act?.runOnUiThread {
                            val hasTokenField = act.javaClass.getDeclaredField("hasToken").apply { isAccessible = true }
                            hasTokenField.setBoolean(act, ts.loadToken().isNotBlank())
                            val routerField = act.javaClass.getDeclaredField("router").apply { isAccessible = true }
                            val router = routerField.get(act) as com.lite.shower.ui.nav.ScreenRouter
                            // 触发存活首页 onShown + render，等价于真实 importToken 后的界面恢复路径
                            val cacheField = act.javaClass.getDeclaredField("screenCache").apply { isAccessible = true }
                            val cache = cacheField.get(act) as Map<*, *>
                            (cache.values.firstOrNull { it is com.lite.shower.ui.screens.HomeScreen } as? com.lite.shower.ui.screens.HomeScreen)?.let {
                                it.onShown()
                                it.onRefresh()
                                it.render(SessionRuntime.controller(context).state.value)
                            }
                            router.topScreen?.let { top ->
                                top.onShown()
                                top.onRefresh()
                                top.render(SessionRuntime.controller(context).state.value)
                            }
                            val m = act.javaClass.getDeclaredMethod("renderChrome", com.lite.shower.session.SessionState::class.java).apply { isAccessible = true }
                            m.invoke(act, SessionRuntime.controller(context).state.value)
                        }
                        Log.i(FakeSessionRuntime.TAG, "R2_SWITCH_TOKEN mode=$mode hasToken=${ts.loadToken().isNotBlank()} (value not logged)")
                    }
                    "set_raw_daily_stats" -> {
                        val raw = intent.getStringExtra("rawJson")
                        FakeSessionRuntime.rawDailyStatsJson = if (raw.isNullOrBlank() || raw == "null") null else raw
                        FakeSessionRuntime.lastDailyStatsParserTrace = ""
                        val scenario = intent.getStringExtra("pointsScenario") ?: FakeSessionRuntime.pointsScenario
                        wireFakePointsScenario(scenario)
                        if (!intent.getBooleanExtra("noRefresh", false)) {
                            val act = FakeSessionTracker.lastMainActivity as? com.lite.shower.MainActivity
                            act?.runOnUiThread {
                                val routerField = act.javaClass.getDeclaredField("router").apply { isAccessible = true }
                                val router = routerField.get(act) as com.lite.shower.ui.nav.ScreenRouter
                                router.topScreen?.onShown()
                                router.topScreen?.onRefresh()
                            }
                        }
                        Log.i(FakeSessionRuntime.TAG, "RAW_DAILY_SET hasRaw=${FakeSessionRuntime.rawDailyStatsJson != null} scenario=$scenario")
                    }
                    "set_points_stats_delay" -> {
                        FakeSessionRuntime.pointsStatsDelayMs = intent.getLongExtra("delayMs", 0L)
                        Log.i(FakeSessionRuntime.TAG, "POINTS_STATS_DELAY_SET ms=${FakeSessionRuntime.pointsStatsDelayMs}")
                    }
                    "set_is_captcha_delay" -> {
                        FakeSessionRuntime.isCaptchaDelayMs = intent.getLongExtra("delayMs", 150L)
                        Log.i(FakeSessionRuntime.TAG, "CAPTCHA_DELAY_SET ms=${FakeSessionRuntime.isCaptchaDelayMs}")
                    }
                    "a3_listener_diag" -> {
                        val act = FakeSessionTracker.lastMainActivity as? com.lite.shower.MainActivity
                        val repo = PointsRepository.getInstance(context) { TokenStore(context).loadToken() }
                        val lf = PointsRepository::class.java.getDeclaredField("listeners").apply { isAccessible = true }
                        val lockObj = lf.get(repo)!!
                        val listeners = synchronized(lockObj) { (lf.get(repo) as MutableList<*>).toList() }
                        val listenerStates = listeners.map { l ->
                            val outer = l?.let { fn -> runCatching { fn.javaClass.getDeclaredField("this$0").apply { isAccessible = true }.get(fn) }.getOrNull() }
                            if (outer == null) {
                                "fn(noOuter)"
                            } else {
                                val disp = runCatching { outer.javaClass.getDeclaredField("disposed").apply { isAccessible = true }.getBoolean(outer) }.getOrNull()
                                val rootV = runCatching { outer.javaClass.getMethod("getRootView").invoke(outer) as? android.view.View }.getOrNull()
                                "${outer.javaClass.simpleName}#${System.identityHashCode(outer)}(disposed=$disp,attached=${rootV?.isAttachedToWindow})"
                            }
                        }.joinToString(",")
                        val routerField = act?.javaClass?.getDeclaredField("router")?.apply { isAccessible = true }
                        val router = routerField?.get(act) as? com.lite.shower.ui.nav.ScreenRouter
                        val screensDesc = router?.let { r ->
                            val stackField = r.javaClass.getDeclaredField("stack").apply { isAccessible = true }
                            val entries = stackField.get(r) as List<*>
                            entries.joinToString(",") { e ->
                                val sf = e!!.javaClass.getDeclaredField("screen").apply { isAccessible = true }
                                val screenObj = sf.get(e)
                                val s = screenObj.javaClass.getMethod("getRootView").invoke(screenObj) as android.view.View
                                val dispField = runCatching { screenObj.javaClass.getDeclaredField("disposed") }.getOrNull()
                                val disp = try { dispField?.apply { isAccessible = true }?.getBoolean(screenObj) } catch (_: Exception) { null }
                                "${s.javaClass.simpleName}(attached=${s.isAttachedToWindow},disposed=$disp,hash=${System.identityHashCode(s)})"
                            }
                        } ?: "no_router"
                        Log.i(
                            FakeSessionRuntime.TAG,
                            "A3_DIAG actHash=${act?.let { System.identityHashCode(it) }} listeners=${listeners.size} " +
                                "depth=${router?.depth} tags=${router?.tags} screens=$screensDesc listenerStates=[$listenerStates]"
                        )
                    }
                    "test_router_dispose_all" -> {
                        val act = FakeSessionTracker.lastMainActivity as? com.lite.shower.MainActivity
                        act?.runOnUiThread {
                            val routerField = act.javaClass.getDeclaredField("router").apply { isAccessible = true }
                            val router = routerField.get(act) as com.lite.shower.ui.nav.ScreenRouter
                            val beforeTags = router.tags.toList()
                            val beforeDepth = router.depth
                            val beforeBase = router.baseRoute
                            router.disposeAll()
                            Log.i(
                                FakeSessionRuntime.TAG,
                                "DISPOSE_ALL_CHECK beforeDepth=$beforeDepth afterDepth=${router.depth} " +
                                    "beforeBase=$beforeBase afterBase=${router.baseRoute} tagsSame=${beforeTags == router.tags} tags=${router.tags}"
                            )
                        }
                    }
                    "b4_concurrent_projection" -> {
                        val repo = PointsRepository.getInstance(context) { TokenStore(context).loadToken() }
                        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
                            val fullJob = launch { repo.refresh(includeDailyStats = true) }
                            kotlinx.coroutines.delay(400L)
                            val baseJob = launch { repo.refresh(includeDailyStats = false) }
                            fullJob.join()
                            baseJob.join()
                            val s = repo.snapshot
                            Log.i(
                                FakeSessionRuntime.TAG,
                                "B4_PROJ_RESULT earned=${s.dailyEarned} unearned=${s.dailyUnearned} " +
                                    "statsFailed=${s.dailyStatsFailed} points=${s.pointsText} signedToday=${s.signedToday}"
                            )
                        }
                    }
                    "open_d2_fake" -> {
                        val controller = SessionRuntime.controller(context)
                        val act = FakeSessionTracker.lastMainActivity as? com.lite.shower.MainActivity
                        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
                            if (act != null) {
                                val mfField = act.javaClass.getDeclaredField("manualFlowActive").apply { isAccessible = true }
                                mfField.setBoolean(act, true)
                            }
                            val ok = controller.startPrecheck(FakeSessionRuntime.DEMO_SN, com.lite.shower.session.FlowMode.NORMAL_START, attachLocation = true)
                            var waited = 0
                            while (waited < 40 && controller.state.value.stage == com.lite.shower.session.SessionStage.PRECHECKING) {
                                kotlinx.coroutines.delay(100L)
                                waited++
                            }
                            val r2 = controller.confirmPrecheckAndOpenD2()
                            Log.i(FakeSessionRuntime.TAG, "OPEN_D2_FAKE startPre=$ok openD2=$r2 stage=${controller.state.value.stage}")
                        }
                    }
                    "set_order_scenario" -> {
                        val os = intent.getStringExtra("orderScenario") ?: "normal"
                        FakeSessionRuntime.orderScenario = os
                        wireFakeOrdersScenario(os)
                        if (intent.getBooleanExtra("noToken", false)) TokenStore(context).clear()
                        else if (intent.getBooleanExtra("restoreToken", false)) TokenStore(context).saveToken(FakeSessionRuntime.DEMO_TOKEN)
                        val act = FakeSessionTracker.lastMainActivity as? com.lite.shower.MainActivity
                        act?.runOnUiThread {
                            val routerField = act.javaClass.getDeclaredField("router").apply { isAccessible = true }
                            val router = routerField.get(act) as com.lite.shower.ui.nav.ScreenRouter
                            router.topScreen?.let { top ->
                                if (top is com.lite.shower.ui.screens.OrderListScreen) top.loadFirstPage()
                                else {
                                    top.onShown()
                                    top.onRefresh()
                                }
                            }
                        }
                        Log.i(FakeSessionRuntime.TAG, "ORDER_SCENARIO_SET scenario=$os")
                    }
                    "drive_flow_under_top" -> {
                        val act = FakeSessionTracker.lastMainActivity as? com.lite.shower.MainActivity
                        if (act != null) {
                            act.runOnUiThread {
                                val clazz = act.javaClass
                                val mfField = clazz.getDeclaredField("manualFlowActive").apply { isAccessible = true }
                                mfField.setBoolean(act, true)
                                val controller = SessionRuntime.controller(act)
                                controller.startPrecheck(FakeSessionRuntime.DEMO_SN)
                                Log.i(FakeSessionRuntime.TAG, "FLOW_UNDER_TOP_STARTED stage=${controller.state.value.stage}")
                            }
                        }
                    }
                    "inspect_home_geometry" -> {
                        val act = FakeSessionTracker.lastMainActivity as? com.lite.shower.MainActivity
                        if (act != null) {
                            act.runOnUiThread {
                                val root = act.window.decorView
                                var tileRow: android.view.View? = null
                                var lastUsed: android.view.View? = null
                                fun walk(v: android.view.View) {
                                    if (v.tag == "home_tile_row") tileRow = v
                                    if (v.tag == "home_last_used_line") lastUsed = v
                                    if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
                                }
                                walk(root)
                                val dockHostField = com.lite.shower.MainActivity::class.java.getDeclaredField("controlBarHost").apply { isAccessible = true }
                                val dockHost = dockHostField.get(act)
                                val dockLayer = dockHost.javaClass.getMethod("getDockLayer").invoke(dockHost) as android.view.View
                                val density = act.resources.displayMetrics.density
                                fun rectStr(v: android.view.View?): String {
                                    if (v == null) return "null"
                                    val loc = IntArray(2)
                                    v.getLocationInWindow(loc)
                                    return "leftDp=${loc[0] / density} topDp=${loc[1] / density} rightDp=${(loc[0] + v.width) / density} bottomDp=${(loc[1] + v.height) / density} vis=${v.visibility}"
                                }
                                val t = tileRow
                                val overlap = if (t != null && dockLayer.visibility == android.view.View.VISIBLE) {
                                    val tl = IntArray(2).also { t.getLocationInWindow(it) }
                                    val dl = IntArray(2).also { dockLayer.getLocationInWindow(it) }
                                    tl[1] + t.height > dl[1]
                                } else false
                                Log.i(
                                    FakeSessionRuntime.TAG,
                                    "HOME_GEO density=$density tile=[${rectStr(tileRow)}] lastUsed=[${rectStr(lastUsed)}] dock=[${rectStr(dockLayer)}] overlap=$overlap fontScale=${act.resources.configuration.fontScale}"
                                )
                            }
                        }
                    }
                    "query_stats" -> {
                        Log.i(
                            FakeSessionRuntime.TAG,
                            "D1_STATS createdRef=${com.lite.shower.ui.CaptchaDialog.lastCreatedWebViewForTest != null} " +
                                "destroyedCount=${com.lite.shower.ui.CaptchaDialog.lastDestroyedCountForTest}"
                        )
                    }
                    "set_fake_login" -> {
                        com.lite.shower.ui.screens.AccountScreen.setDebugSmsLoginExecutorForTest { _, _ ->
                            Log.i(FakeSessionRuntime.TAG, "FAKE_LOGIN_EXEC_START delayMs=${FakeSessionRuntime.fakeLoginDelayMs}")
                            kotlinx.coroutines.delay(FakeSessionRuntime.fakeLoginDelayMs)
                            val callNo = FakeSessionRuntime.fakeLoginCalls.incrementAndGet()
                            Log.i(FakeSessionRuntime.TAG, "FAKE_LOGIN_EXEC_DONE count=$callNo")
                            FakeSessionRuntime.DEMO_TOKEN + "_LOGIN_" + callNo
                        }
                        Log.i(FakeSessionRuntime.TAG, "FAKE_LOGIN_HOOK_SET")
                    }
                    "clear_fake_login" -> {
                        com.lite.shower.ui.screens.AccountScreen.setDebugSmsLoginExecutorForTest(null)
                        Log.i(FakeSessionRuntime.TAG, "FAKE_LOGIN_HOOK_CLEARED")
                    }
                    "set_multi_sku" -> {
                        FakeSessionRuntime.multiSku = intent.getBooleanExtra("enabled", true)
                        Log.i(FakeSessionRuntime.TAG, "MULTI_SKU_SET enabled=${FakeSessionRuntime.multiSku}")
                    }
                    "set_throw_login" -> {
                        FakeSessionRuntime.precheckThrowLoginRequired = intent.getBooleanExtra("enabled", true)
                        Log.i(FakeSessionRuntime.TAG, "PRECHECK_THROW_SET enabled=${FakeSessionRuntime.precheckThrowLoginRequired}")
                    }
                    "clear_token_only" -> {
                        TokenStore(context).clear()
                        SessionRuntime.syncTokenFromStore()
                        Log.i(FakeSessionRuntime.TAG, "TOKEN_CLEARED_BY_DEBUG")
                    }
                    "save_sku" -> {
                        val store = SessionRuntime.deviceStore(context)
                        val sn = intent.getStringExtra("sn") ?: FakeSessionRuntime.DEMO_SN
                        val skuId = intent.getStringExtra("skuId") ?: FakeSessionRuntime.DEMO_SKU
                        val label = intent.getStringExtra("label") ?: "2号出水口"
                        val ok = store.updateSku(sn, skuId, label, "2.00")
                        Log.i(FakeSessionRuntime.TAG, "SKU_SAVED ok=$ok sn=$sn skuId=$skuId current=${store.getDevice(sn)?.skuId}")
                    }
                    "reset_controller_home" -> {
                        SessionRuntime.controller(context).resetToHome()
                        Log.i(FakeSessionRuntime.TAG, "CONTROLLER_RESET_HOME")
                    }
                    "drive_background_running" -> {
                        val controller = SessionRuntime.controller(context)
                        val job = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch {
                            val ok = controller.startPrecheck(FakeSessionRuntime.DEMO_SN, com.lite.shower.session.FlowMode.NORMAL_START, attachLocation = true)
                            Log.i(FakeSessionRuntime.TAG, "BG_DRIVE startPrecheck=$ok")
                            delay(3500L)
                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                            val r1 = controller.confirmPrecheckAndOpenD2()
                            Log.i(FakeSessionRuntime.TAG, "BG_DRIVE openD2=$r1 stage=${controller.state.value.stage}")
                            delay(400L)
                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                            val r2 = controller.startUnlock()
                            Log.i(FakeSessionRuntime.TAG, "BG_DRIVE startUnlock=$r2")
                            delay(2500L)
                            Log.i(FakeSessionRuntime.TAG, "BG_DRIVE finalStage=${controller.state.value.stage} locked=${controller.state.value.isStartLocked}")
                        }
                        FakeSessionRuntime.bgDriveJobs.add(job)
                        job.invokeOnCompletion { FakeSessionRuntime.bgDriveJobs.remove(job) }
                        Log.i(FakeSessionRuntime.TAG, "BG_DRIVE_STARTED activeJobs=${FakeSessionRuntime.bgDriveJobs.size}")
                    }
                    "cancel_bg_drive" -> {
                        FakeSessionRuntime.bgDriveJobs.forEach { it.cancel() }
                        FakeSessionRuntime.bgDriveJobs.clear()
                        Log.i(FakeSessionRuntime.TAG, "BG_DRIVE_CANCELLED remaining=${FakeSessionRuntime.bgDriveJobs.size}")
                    }
                    "scan_result" -> {
                        val act = com.lite.shower.debug.FakeSessionTracker.lastMainActivity as? com.lite.shower.MainActivity
                        val modeWire = intent.getStringExtra("mode") ?: "start"
                        val scanSn = intent.getStringExtra("sn") ?: FakeSessionRuntime.DEMO_SN
                        if (act != null) {
                            val m = com.lite.shower.MainActivity::class.java.getDeclaredMethod(
                                "handleScanPrecheckResult",
                                String::class.java,
                                String::class.java,
                                Boolean::class.javaPrimitiveType
                            )
                            m.isAccessible = true
                            act.runOnUiThread {
                                m.invoke(act, scanSn, modeWire, false)
                                Log.i(FakeSessionRuntime.TAG, "SCAN_RESULT_INVOKED mode=$modeWire sn=$scanSn")
                            }
                        }
                    }
                    "same_frame_modal_dismiss" -> {
                        val act = com.lite.shower.debug.FakeSessionTracker.lastMainActivity as? com.lite.shower.MainActivity
                        if (act != null) {
                            act.runOnUiThread {
                                val parentField = com.lite.shower.MainActivity::class.java.getDeclaredField("rootFrame")
                                parentField.isAccessible = true
                                val root = parentField.get(act) as android.view.ViewGroup
                                val modal = com.lite.shower.ui.components.ModalController(act)
                                repeat(10) {
                                    val shell = com.lite.shower.ui.components.ModalShellView(act).configureShell("同帧开关测试", showCloseButton = false)
                                    modal.showInOverlay(root, 1, shell, cancelableOutside = false, kind = "r3_test", onCancel = null)
                                    modal.dismissOverlay(notifyCallback = false)
                                }
                                Log.i(FakeSessionRuntime.TAG, "R3_SAME_FRAME_DISMISS_DONE count=10")
                            }
                        }
                    }
                    "r6_orphan_flow_frame" -> {
                        val act = com.lite.shower.debug.FakeSessionTracker.lastMainActivity as? com.lite.shower.MainActivity
                        if (act != null) {
                            act.runOnUiThread {
                                val clazz = com.lite.shower.MainActivity::class.java
                                val routerField = clazz.getDeclaredField("router")
                                routerField.isAccessible = true
                                val router = routerField.get(act) as com.lite.shower.ui.nav.ScreenRouter
                                val flagsMethod = clazz.getDeclaredMethod("clearTransientChainFlags")
                                flagsMethod.isAccessible = true
                                flagsMethod.invoke(act)
                                val manualField = clazz.getDeclaredField("manualFlowActive")
                                manualField.isAccessible = true
                                manualField.setBoolean(act, true)
                                router.push(
                                    com.lite.shower.ui.nav.AppRoute.CHECKING,
                                    com.lite.shower.ui.screens.SnPrecheckLoadingScreen(act, com.lite.shower.session.FlowMode.NORMAL_START) {},
                                    "page_08_flow"
                                )
                                SessionRuntime.controller(act).resetToHome()
                                Log.i(FakeSessionRuntime.TAG, "R6_ORPHAN_TRIGGERED topTag=${router.topTag} depth=${router.depth}")
                            }
                        }
                    }
                    "t2_on_top_home_reset" -> {
                        val act = com.lite.shower.debug.FakeSessionTracker.lastMainActivity as? com.lite.shower.MainActivity
                        if (act != null) {
                            act.runOnUiThread {
                                val clazz = com.lite.shower.MainActivity::class.java
                                val routerField = clazz.getDeclaredField("router").apply { isAccessible = true }
                                val router = routerField.get(act) as com.lite.shower.ui.nav.ScreenRouter
                                val mfField = clazz.getDeclaredField("manualFlowActive").apply { isAccessible = true }
                                mfField.setBoolean(act, true)
                                SessionRuntime.controller(act).resetToHome()
                                act.window.decorView.postDelayed({
                                    Log.i(
                                        FakeSessionRuntime.TAG,
                                        "T2_ON_TOP_TRIGGERED tags=${router.tags} depth=${router.depth} " +
                                            "topTag=${router.topTag} base=${router.baseRoute} manual=${mfField.getBoolean(act)}"
                                    )
                                }, 300L)
                            }
                        }
                    }
                    "set_sku_flip" -> {
                        FakeSessionRuntime.skuFlipMode = intent.getBooleanExtra("enabled", true)
                        FakeSessionRuntime.skuPrecheckCallCounter.set(0)
                        Log.i(FakeSessionRuntime.TAG, "SKU_FLIP_SET enabled=${FakeSessionRuntime.skuFlipMode}")
                    }
                    "r7_render_sku_flip" -> {
                        val act = com.lite.shower.debug.FakeSessionTracker.lastMainActivity as? com.lite.shower.MainActivity
                        val unavailable = intent.getBooleanExtra("unavailable", true)
                        if (act != null) {
                            act.runOnUiThread {
                                val clazz = com.lite.shower.MainActivity::class.java
                                val routerField = clazz.getDeclaredField("router").apply { isAccessible = true }
                                val router = routerField.get(act) as com.lite.shower.ui.nav.ScreenRouter
                                val top = router.topScreen
                                val st = SessionRuntime.controller(act).state.value
                                val pre = st.precheckResult
                                if (top is com.lite.shower.ui.screens.PrecheckPassScreen && pre != null) {
                                    val flipped = pre.copy(
                                        skus = listOf(
                                            pre.skus.firstOrNull { it.skuId == FakeSessionRuntime.DEMO_SKU }
                                                ?: SkuInfo(FakeSessionRuntime.DEMO_SKU, "1号淋浴口", "1号出水口", "1.50", 1, true),
                                            SkuInfo("SKU_20002", "2号淋浴口", "2号出水口", "2.00", if (unavailable) 0 else 1, true)
                                        )
                                    )
                                    val sameKeyFieldsExceptSkus = st.copy(skuId = FakeSessionRuntime.DEMO_SKU, precheckResult = flipped)
                                    top.render(sameKeyFieldsExceptSkus)
                                    Log.i(
                                        FakeSessionRuntime.TAG,
                                        "R7_RENDER_FLIP_DONE unavailable=$unavailable topIdentity=${System.identityHashCode(top)} " +
                                            "stage=${st.stage} skuId=${sameKeyFieldsExceptSkus.skuId} tag=${router.topTag}"
                                    )
                                } else {
                                    Log.e(FakeSessionRuntime.TAG, "R7_RENDER_FLIP_SKIPPED topClass=${top?.javaClass?.simpleName} hasPre=${pre != null}")
                                }
                            }
                        }
                    }
                    "inspect_stack" -> {
                        val act = com.lite.shower.debug.FakeSessionTracker.lastMainActivity as? com.lite.shower.MainActivity
                        if (act != null) {
                            act.runOnUiThread {
                                val clazz = com.lite.shower.MainActivity::class.java
                                val routerField = clazz.getDeclaredField("router")
                                routerField.isAccessible = true
                                val router = routerField.get(act) as com.lite.shower.ui.nav.ScreenRouter
                                val mf = clazz.getDeclaredField("manualFlowActive").apply { isAccessible = true }.getBoolean(act)
                                val af = clazz.getDeclaredField("addFlowActive").apply { isAccessible = true }.getBoolean(act)
                                val dockField = clazz.getDeclaredField("controlBarHost")
                                dockField.isAccessible = true
                                val dockHost = dockField.get(act)
                                val dockLayerField = dockHost.javaClass.getMethod("getDockLayer")
                                val dockLayer = dockLayerField.invoke(dockHost) as android.view.View
                                val st = SessionRuntime.controller(act).state.value
                                Log.i(
                                    FakeSessionRuntime.TAG,
                                    "STACK_INFO tags=${router.tags} depth=${router.depth} base=${router.baseRoute} topTag=${router.topTag} " +
                                        "topClass=${router.topScreen?.javaClass?.simpleName} manual=$mf add=$af stage=${st.stage} " +
                                        "d2=${st.d2Visible} dockVis=${dockLayer.visibility} dockChildVis=${(dockLayer as? android.view.ViewGroup)?.getChildAt(0)?.visibility}"
                                )
                            }
                        }
                    }
                    "inspect_anim_frames" -> {
                        val act = FakeSessionTracker.lastMainActivity as? com.lite.shower.MainActivity
                        if (act != null) {
                            act.runOnUiThread {
                                val clazz = com.lite.shower.MainActivity::class.java
                                val routerField = clazz.getDeclaredField("router").apply { isAccessible = true }
                                val router = routerField.get(act) as com.lite.shower.ui.nav.ScreenRouter
                                val containerField = clazz.getDeclaredField("screenContainer").apply { isAccessible = true }
                                val container = containerField.get(act) as android.view.ViewGroup
                                fun snapshot(label: String) {
                                    val moving = (0 until container.childCount).mapNotNull { i ->
                                        val v = container.getChildAt(i)
                                        if (v.translationX != 0f) "child$i(tx=${"%.1f".format(v.translationX)}px,w=${v.width})" else null
                                    }
                                    Log.i(
                                        FakeSessionRuntime.TAG,
                                        "ANIM_FRAME label=$label childCount=${container.childCount} depth=${router.depth} topTag=${router.topTag} moving=${moving.size} ${moving.joinToString(",")}"
                                    )
                                }
                                snapshot("t0")
                                // 在点击返回后由外部触发本 action：记录当下正在滑出的视图与后续帧
                                listOf(50L, 110L, 200L, 350L).forEach { delayMs ->
                                    container.postDelayed({ snapshot("t+$delayMs") }, delayMs)
                                }
                            }
                        }
                    }
                    "router_finish_to" -> {
                        val act = FakeSessionTracker.lastMainActivity as? com.lite.shower.MainActivity
                        val target = intent.getStringExtra("tag") ?: "__base__"
                        if (act != null) {
                            act.runOnUiThread {
                                val clazz = com.lite.shower.MainActivity::class.java
                                val routerField = clazz.getDeclaredField("router").apply { isAccessible = true }
                                val router = routerField.get(act) as com.lite.shower.ui.nav.ScreenRouter
                                val ok = router.finishFlowToTag(target)
                                Log.i(FakeSessionRuntime.TAG, "ROUTER_FINISH_TO target=$target ok=$ok depth=${router.depth} tags=${router.tags}")
                            }
                        }
                    }
                    "open_guide_from_session" -> {
                        val act = FakeSessionTracker.lastMainActivity as? com.lite.shower.MainActivity
                        if (act != null) {
                            act.runOnUiThread {
                                val m = com.lite.shower.MainActivity::class.java.getDeclaredMethod("openGuideFromSession")
                                m.isAccessible = true
                                m.invoke(act)
                                Log.i(FakeSessionRuntime.TAG, "OPEN_GUIDE_FROM_SESSION invoked")
                            }
                        }
                    }
                    "inspect_scrim_geometry" -> {
                        val act = com.lite.shower.debug.FakeSessionTracker.lastMainActivity as? com.lite.shower.MainActivity
                        if (act != null) {
                            act.runOnUiThread {
                                val parentField = com.lite.shower.MainActivity::class.java.getDeclaredField("rootFrame").apply { isAccessible = true }
                                val root = parentField.get(act) as android.view.ViewGroup
                                var ovInfo = "none"
                                var scrimInfo = "none"
                                val overlaysSb = StringBuilder()
                                for (i in 0 until root.childCount) {
                                    val child = root.getChildAt(i)
                                    if (child.tag == "modal_overlay" && child is android.view.ViewGroup) {
                                        val loc = IntArray(2)
                                        child.getLocationInWindow(loc)
                                        ovInfo = "idx=$i top=${loc[1]} h=${child.height}"
                                        var oneScrim = "none"
                                        val box = child.getChildAt(0)
                                        if (box != null) {
                                            val bloc = IntArray(2)
                                            box.getLocationInWindow(bloc)
                                            scrimInfo = "top=${bloc[1]} bottom=${bloc[1] + box.height} h=${box.height}"
                                            oneScrim = scrimInfo
                                        }
                                        overlaysSb.append("[idx=$i vis=${child.visibility} scrim=$oneScrim]")
                                    }
                                }
                                val dockHostField = com.lite.shower.MainActivity::class.java.getDeclaredField("controlBarHost").apply { isAccessible = true }
                                val dockHost = dockHostField.get(act)
                                val dockLayer = dockHost.javaClass.getMethod("getDockLayer").invoke(dockHost) as android.view.View
                                val dloc = IntArray(2)
                                dockLayer.getLocationInWindow(dloc)
                                Log.i(
                                    FakeSessionRuntime.TAG,
                                    "SCRIM_GEO rootChildCount=${root.childCount} overlay=[$ovInfo] scrim=[$scrimInfo] " +
                                        "dockLayer=idx=${root.indexOfChild(dockLayer)} top=${dloc[1]} vis=${dockLayer.visibility} endY=${dloc[1] + dockLayer.height} " +
                                        "overlays=$overlaysSb dockLayerIdx=${root.indexOfChild(dockLayer)} dockTop=${dloc[1]}"
                                )
                            }
                        }
                    }
                    "open_manual_start" -> {
                        val act = com.lite.shower.debug.FakeSessionTracker.lastMainActivity
                        if (act != null) {
                            val m = com.lite.shower.MainActivity::class.java.getDeclaredMethod(
                                "openSnInput",
                                com.lite.shower.session.FlowMode::class.java,
                                String::class.java
                            )
                            m.isAccessible = true
                            val initSn = intent.getStringExtra("sn").orEmpty()
                            act.runOnUiThread { m.invoke(act, com.lite.shower.session.FlowMode.NORMAL_START, initSn) }
                            Log.i(FakeSessionRuntime.TAG, "OPEN_MANUAL_START_INVOKED initSn=$initSn")
                        } else {
                            Log.e(FakeSessionRuntime.TAG, "OPEN_MANUAL_START_FAILED no MainActivity ref")
                        }
                    }
                    "hide_keyboard" -> {
                        val act = com.lite.shower.debug.FakeSessionTracker.lastMainActivity
                        act?.runOnUiThread {
                            val imm = act.getSystemService(Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
                            val v = act.currentFocus ?: act.window.decorView
                            imm?.hideSoftInputFromWindow(v.windowToken, 0)
                            v.clearFocus()
                        }
                        Log.i(FakeSessionRuntime.TAG, "HIDE_KEYBOARD_DONE")
                    }
                    "inspect_and_click" -> {
                        val act = com.lite.shower.debug.FakeSessionTracker.lastMainActivity
                        val target = intent.getStringExtra("text") ?: "开始预检"
                        act?.runOnUiThread {
                            val root = act.window.decorView
                            val matches = ArrayList<android.view.View>()
                            fun walk(v: android.view.View) {
                                if (v is android.widget.TextView && v.text?.toString() == target) matches.add(v)
                                if (v is android.view.ViewGroup) {
                                    for (i in 0 until v.childCount) walk(v.getChildAt(i))
                                }
                            }
                            walk(root)
                            val sb = StringBuilder()
                            matches.forEachIndexed { idx, v ->
                                val loc = IntArray(2)
                                v.getLocationOnScreen(loc)
                                val parentLoc = IntArray(2)
                                (v.parent as? android.view.View)?.getLocationOnScreen(parentLoc)
                                sb.append("[$idx] w=${v.width} h=${v.height} screen=(${loc[0]},${loc[1]}) parentScreen=(${parentLoc[0]},${parentLoc[1]}) vis=${v.visibility} click=${v.isClickable} enabled=${v.isEnabled} ")
                            }
                            Log.i(FakeSessionRuntime.TAG, "INSPECT '$target' count=${matches.size}: $sb")
                            val v = matches.lastOrNull()
                            if (intent.getBooleanExtra("click", true) && v != null) {
                                var target: android.view.View? = v
                                while (target != null && !target.isClickable) {
                                    target = target.parent as? android.view.View
                                }
                                val ok = (target ?: v).performClick()
                                Log.i(FakeSessionRuntime.TAG, "INSPECT performClick result=$ok onClickable=${target != null}")
                            }
                        }
                    }
                    else -> d1Action?.let { com.lite.shower.ui.CaptchaDialog.debugInvokeBridgeActionForTest(it) }
                }
            }
            ACTION_DEBUG_COOLDOWN -> {
                val seconds = intent.getLongExtra("seconds", 60L)
                val store = SessionRuntime.deviceStore(context)
                store.setSmsCooldownUntilMs(System.currentTimeMillis() + seconds * 1000L)
                Log.i(FakeSessionRuntime.TAG, "COOLDOWN_SET seconds=$seconds until=${store.smsCooldownUntilMs()}")
            }
            ACTION_DEBUG_SEED_DEVICE -> {
                val store = SessionRuntime.deviceStore(context)
                val sn = intent.getStringExtra("sn") ?: "869108061515999"
                val asDefault = intent.getBooleanExtra("setDefault", false)
                store.saveDevice(
                    SavedDevice(
                        sn = sn,
                        name = intent.getStringExtra("name") ?: "宿舍淋浴 02",
                        skuId = "SKU_20002",
                        skuLabel = "2号出水口",
                        referencePrice = "2.00",
                        goodsId = "DEMO_GID_20002",
                        categoryCode = "08",
                        payment = "支付宝免密",
                        supportAppUserFinish = true,
                        orgId = FakeSessionRuntime.DEMO_ORG_ID
                    ),
                    setAsDefault = asDefault
                )
                Log.i(FakeSessionRuntime.TAG, "DEVICE_SEEDED sn=$sn default=${store.defaultSn()}")
            }
        }
        Log.i(
            FakeSessionRuntime.TAG,
            "CONTROL action=${intent.action} sync=${FakeSessionRuntime.syncMode} unlock=${FakeSessionRuntime.unlockMode} " +
                "precheckCalls=${FakeSessionRuntime.precheckCalls.get()} unlockCalls=${FakeSessionRuntime.unlockCalls.get()} " +
                "syncCalls=${FakeSessionRuntime.syncCalls.get()} remoteEndCalls=${FakeSessionRuntime.remoteEndCalls.get()}"
        )
    }

    companion object {
        const val ACTION_SET_SYNC = "com.lite.shower.debug.SET_SYNC_MODE"
        const val ACTION_SET_UNLOCK = "com.lite.shower.debug.SET_UNLOCK_MODE"
        const val ACTION_SET_DELAYS = "com.lite.shower.debug.SET_DELAYS"
        const val ACTION_RESET = "com.lite.shower.debug.RESET"
        const val ACTION_DEBUG_D1 = "com.lite.shower.debug.D1_TEST"
        const val ACTION_DEBUG_COOLDOWN = "com.lite.shower.debug.SET_COOLDOWN"
        const val ACTION_DEBUG_SEED_DEVICE = "com.lite.shower.debug.SEED_DEVICE"
    }
}
