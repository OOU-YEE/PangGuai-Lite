package com.lite.shower.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class ApiResult(
    val httpStatus: Int = 0,
    val code: Int? = null,
    val msg: String = "",
    val data: Any? = null,
    val transportError: String? = null
) {
    val isCodeOk: Boolean get() = transportError == null && code == 0
    val dataObj: JSONObject? get() = data as? JSONObject
}

data class SkuInfo(
    val skuId: String,
    val name: String,
    val feature: String,
    val price: String,
    val stockState: Int,
    val scanAvailable: Boolean
)

data class PrecheckResult(
    val sn: String,
    val goodsId: String,
    val skuId: String,
    val categoryCode: String,
    val isBluetooth: Int,
    val payment: String,
    val deviceErrorCode: String?,
    val needRealName: Boolean,
    val locNeedCheck: Boolean,
    val supportAppUserFinish: Boolean?,
    val skus: List<SkuInfo>,
    val warnings: List<String>,
    val blockers: List<String>,
    val deviceName: String = "",
    val orgId: String = "",
    val shopId: String = ""
) {
    val canAttemptUnlock: Boolean get() = blockers.isEmpty() && skuId.isNotEmpty()
}

enum class RunPhase { IDLE, PRECHECKED, UNLOCKING, CONFIRMING, RUNNING, TIMEOUT, ENDED, FAILED }

data class RunState(
    val phase: RunPhase = RunPhase.IDLE,
    val sn: String = "",
    val goodsId: String = "",
    val skuId: String = "",
    val msgId: String = "",
    val orderNo: String = "",
    val statusText: String = "空闲",
    val lastShower: JSONObject? = null,
    val logs: List<String> = emptyList()
)

class QiekjClient {
    companion object {
        const val BASE_URL = "https://userapi.qiekj.com"
        const val VERSION_NAME = "1.152.0"
        const val VERSION_CODE = "403"
        const val UNLOCK_PATH = "/goods/shower/unlock"
        const val REMOTE_END_PATH = "/shower/goods/remoteEnd"
        const val COUPON_PATH = "/activation/userVoucherCoupon"
        const val COUPON_IDENTITY_NETWORK_ERROR = "网络异常，请稍后重试"
        const val COUPON_IDENTITY_FORMAT_ERROR = "加载失败，请稍后重试"

        internal val POINTS_READ_PATHS: Set<String> = setOf(
            "/user/balance",
            "/userIntegral/limitRule",
            "/integralRecord/integralDailStatistics",
            "/userIntegral/checkUserIsRisk",
            "/integralCaptcha/isCaptcha"
        )
        internal val SIGNIN_APPROVED_PATHS: Set<String> = setOf(
            // 签到写动作，用户已批准（无资金/出水副作用）；固定精确路径，不放开 signin/ 通配
            "/signin/signInAcList",
            "/signin/todaySignIn",
            "/signin/doUserSignIn"
        )
        private val READ_PATHS = setOf(
            "/captcha/checkCaptchaValid",
            "/common/sms/sendCode/captcha",
            "/user/reg",
            "/goods/scan/v2",
            "/goods/normal/details",
            "/goods/normal/skus",
            "/orderRisk/isNeedRealName",
            "/orderRisk/isCheckLocation",
            "/machine/msg/sync",
            "/goods/shower/sync",
            "/order/list",
            "/order/detail",
            COUPON_PATH
        ) + POINTS_READ_PATHS + SIGNIN_APPROVED_PATHS
        private val BLACKLIST = listOf(
            "ble/shower/unlock", "water/unlock", "trade/create",
            "afterpay/creating", "alipay/", "user/info/edit"
        )
        private val APPROVED_SIGNIN_EXACT = SIGNIN_APPROVED_PATHS
        private val FORM_EXTRA = " \"':;<=>@[]^`{}|/\\?#&!\$(),~"
        private val lock = Mutex()

        fun formEncode(value: String): String {
            val sb = StringBuilder()
            val bytes = value.toByteArray(StandardCharsets.UTF_8)
            var i = 0
            while (i < bytes.size) {
                val unsigned = bytes[i].toInt() and 0xFF
                val ch = unsigned.toChar()
                when {
                    ch == ' ' -> sb.append('+')
                    unsigned in 0x21..0x7E && ch !in FORM_EXTRA -> sb.append(ch)
                    else -> {
                        sb.append('%')
                        val hex = unsigned.toString(16).uppercase()
                        if (hex.length < 2) sb.append('0')
                        sb.append(hex)
                    }
                }
                i++
            }
            return sb.toString()
        }

        fun sha256Hex(text: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(StandardCharsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }

        fun extractSnFromQr(raw: String): String? {
            val s = raw.trim()
            if (s.matches(Regex("^[A-Za-z0-9]{6,32}$"))) return s
            val m = Regex("[?&]SN=([^&#]+)", RegexOption.IGNORE_CASE).find(s)
            if (m != null) {
                return try { java.net.URLDecoder.decode(m.groupValues[1], "UTF-8").trim() } catch (_: Exception) { m.groupValues[1].trim() }
            }
            return null
        }

        fun defaultPromotionsJson(useIntegral: Boolean = false): String {
            val arr = JSONArray()
            val types = listOf("-6", "-7", if (useIntegral) "8" else "-8")
            val oldIds = listOf("", "", "0")
            for (i in types.indices) {
                arr.put(JSONObject().apply {
                    put("assetId", "0")
                    put("oldPromotionId", oldIds[i])
                    put("orgId", "0")
                    put("promotionId", "0")
                    put("promotionType", types[i])
                })
            }
            return arr.toString()
        }
    }

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    @Volatile
    var token: String = ""
        private set

    fun setToken(newToken: String) {
        token = newToken.trim()
    }

    private fun assertAllowed(path: String, kind: String = "") {
        val low = path.lowercase()
        if (path !in APPROVED_SIGNIN_EXACT) {
            for (bad in BLACKLIST) if (low.contains(bad)) throw IllegalStateException("黑名单接口拦截: $path")
        }
        if (path == UNLOCK_PATH || path == REMOTE_END_PATH) {
            if (kind != path) throw IllegalStateException("写接口必须通过专用流程调用: $path")
            return
        }
        if (path !in READ_PATHS && path != "/payChannelRoute/addUserAfterPayChannel") {
            throw IllegalStateException("接口不在白名单中: $path")
        }
    }

    suspend fun callApi(
        path: String,
        params: Map<String, String> = emptyMap(),
        extraHeaders: Map<String, String> = emptyMap(),
        kind: String = "",
        tokenOverride: String? = null
    ): ApiResult = withContext(Dispatchers.IO) {
        assertAllowed(path, kind)
        val tk = (tokenOverride ?: token).trim()
        val ts = System.currentTimeMillis().toString()
        val sign = sha256Hex("appSecret=${Secrets.secret}&channel=android_app&timestamp=$ts&token=$tk&version=$VERSION_NAME&$path")

        val formBuilder = StringBuilder()
        for ((k, v) in params) {
            if (formBuilder.isNotEmpty()) formBuilder.append('&')
            formBuilder.append(formEncode(k)).append('=').append(formEncode(v))
        }
        if (tk.isNotEmpty()) {
            if (formBuilder.isNotEmpty()) formBuilder.append('&')
            formBuilder.append("token=").append(formEncode(tk))
        }
        val bodyStr = formBuilder.toString()

        val reqBuilder = Request.Builder()
            .url(BASE_URL + path)
            .header("Authorization", tk)
            .header("Version", VERSION_NAME)
            .header("channel", "android_app")
            .header("phoneBrand", android.os.Build.BRAND ?: "Android")
            .header("deviceId", "")
            .header("timestamp", ts)
            .header("sign", sign)
            .header("User-Agent", "QEUser/$VERSION_NAME (com.qiekj.user; build:$VERSION_CODE; Android 14; userChannel:android_app; version:$VERSION_NAME) OkHttp/4.12.0")
            .header("Content-Type", "application/x-www-form-urlencoded;charset=UTF-8")

        if (path == UNLOCK_PATH) {
            val imeiH = extraHeaders["imei"].orEmpty()
            val catH = extraHeaders["categoryCode"].orEmpty()
            val latH = extraHeaders["lat"] ?: "0.0"
            val lngH = extraHeaders["lng"] ?: "0.0"
            val riskRaw = "appSecret=${Secrets.locSecret}&categoryCode=$catH&channel=android_app&imei=$imeiH&lat=$latH&lng=$lngH&timestamp=$ts&token=$tk&version=$VERSION_NAME&$path"
            reqBuilder.header("orderRiskSign", sha256Hex(riskRaw))
            reqBuilder.header("orderRiskTimestamp", ts)
        }
        for ((k, v) in extraHeaders) reqBuilder.header(k, v)

        try {
            httpClient.newCall(reqBuilder.post(bodyStr.toRequestBody("application/x-www-form-urlencoded;charset=UTF-8".toMediaType())).build()).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val json = try { JSONObject(raw) } catch (_: Exception) { null }
                if (json != null) {
                    ApiResult(
                        httpStatus = resp.code,
                        code = if (json.has("code") && !json.isNull("code")) json.optInt("code") else null,
                        msg = json.optString("msg", ""),
                        data = when {
                            json.isNull("data") -> null
                            else -> json.opt("data")
                        }
                    )
                } else {
                    ApiResult(httpStatus = resp.code, transportError = "非 JSON 响应 (HTTP ${resp.code})")
                }
            }
        } catch (e: Exception) {
            ApiResult(transportError = e.message ?: e.javaClass.simpleName)
        }
    }

    private var lastSmsAt = 0L

    suspend fun sendSmsWithCaptcha(phone: String, captchaVerifyParam: String): String {
        require(phone.matches(Regex("^1\\d{10}$"))) { "手机号格式不正确" }
        require(captchaVerifyParam.isNotBlank()) { "缺少 captchaVerifyParam" }
        val now = System.currentTimeMillis()
        if (now - lastSmsAt < 60000) throw IllegalStateException("短信冷却中，请等待 ${((60000 - (now - lastSmsAt)) / 1000) + 1} 秒")

        val base = mapOf(
            "phone" to phone,
            "businessType" to "ACCOUNT_AUTHORIZATION",
            "authorizationClientType" to "401"
        )
        val check = callApi("/captcha/checkCaptchaValid", base + mapOf("captchaVerifyParam" to captchaVerifyParam), tokenOverride = "")
        val okResult = check.dataObj?.let { if (it.has("result")) it.optBoolean("result") else null } ?: (check.data as? Boolean)
        if (!check.isCodeOk || okResult != true) {
            throw IllegalStateException("滑块复核未通过：code=${check.code} msg=${check.msg} ${check.transportError ?: ""}")
        }
        val send = callApi("/common/sms/sendCode/captcha", base, tokenOverride = "")
        if (!send.isCodeOk) throw IllegalStateException("发送短信失败：code=${send.code} msg=${send.msg}")
        lastSmsAt = System.currentTimeMillis()
        return "验证码已发送（${phone.substring(0, 3)}****${phone.substring(7)}）"
    }

    suspend fun loginBySms(phone: String, verify: String): String {
        require(phone.matches(Regex("^1\\d{10}$"))) { "手机号格式不正确" }
        require(verify.isNotBlank()) { "验证码不能为空" }
        val res = callApi("/user/reg", mapOf("channel" to "android_app", "phone" to phone, "verify" to verify), tokenOverride = "")
        val tk = res.dataObj?.optString("token").orEmpty()
        if (res.isCodeOk && tk.length >= 8) {
            token = tk
            return tk
        }
        throw IllegalStateException("登录失败：code=${res.code} msg=${res.msg} ${res.transportError ?: ""}")
    }

    suspend fun precheck(snRaw: String, onLog: (String) -> Unit): PrecheckResult {
        val sn = snRaw.trim()
        require(sn.matches(Regex("^[A-Za-z0-9]{6,32}$"))) { "SN 格式无效" }
        val blockers = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        val scan = callApi("/goods/scan/v2", mapOf("SN" to sn))
        onLog("scan/v2: code=${scan.code} ${scan.msg}")
        if (!scan.isCodeOk) blockers.add("scan/v2 失败：code=${scan.code} ${scan.msg}")
        val scanData = scan.dataObj ?: JSONObject()
        val goodsId = (if (!scanData.isNull("goodsId")) scanData.optString("goodsId") else scanData.optString("id")).trim()
        if (goodsId.isEmpty() || goodsId == "null") {
            blockers.add("未解析出 goodsId")
            return PrecheckResult(sn, "", "", "", -1, "", null, false, false, null, emptyList(), warnings, blockers)
        }

        val details = callApi("/goods/normal/details", mapOf("goodsId" to goodsId))
        onLog("details: code=${details.code} ${details.msg}")
        val skusRes = callApi("/goods/normal/skus", mapOf("goodsId" to goodsId))
        onLog("skus: code=${skusRes.code} ${skusRes.msg}")

        val det = details.dataObj ?: JSONObject()
        // 仅当 details 缺 categoryCode 键或值为 JSON null 时回退 scan 归一值；
        // details 显式返回 "" 或字符串 "null" 时归一为空串，保持非淋浴阻断（不绕过 categoryCode != "08"）
        val cat = if (det.has("categoryCode") && !det.isNull("categoryCode")) {
            normalizeIdentityField(det.optString("categoryCode", ""))
        } else {
            normalizeIdentityField(scanData.optString("categoryCode", ""))
        }
        val bt = det.optInt("isBluetooth", 0)
        val pay = det.optString("payment", "")
        val errCode = if (det.isNull("deviceErrorCode")) null else det.optString("deviceErrorCode", "")
        val supportFinish = if (det.has("supportAppUserFinish") && !det.isNull("supportAppUserFinish")) det.optBoolean("supportAppUserFinish") else null
        val detShopId = normalizeIdentityField(det.optString("shopId", ""))
        val orgIdLong = normalizeIdentityField(det.optString("orgId", ""))
        val shopShortId = when {
            detShopId.isNotEmpty() && detShopId != "null" -> detShopId
            orgIdLong.isNotEmpty() && orgIdLong.length <= 12 && orgIdLong.all { it.isDigit() } -> orgIdLong
            else -> ""
        }

        if (cat != "08") blockers.add("categoryCode=$cat，非淋浴(08)，拒绝启动")
        if (bt == 1) blockers.add("isBluetooth=1，蓝牙设备暂不支持")
        if (!errCode.isNullOrEmpty() && errCode != "null") blockers.add("设备故障码 deviceErrorCode=$errCode")

        var needRealName = false
        if (shopShortId.isNotEmpty()) {
            val rn = callApi("/orderRisk/isNeedRealName", mapOf("shopId" to shopShortId))
            needRealName = rn.data as? Boolean == true
            onLog("isNeedRealName: $needRealName")
            if (needRealName) blockers.add("服务端要求实名认证，请先在原 App 完成实名")
        }

        // 原 App 行为：isCheckLocation 失败按 false 继续，仅提示不阻断
        val loc = callApi("/orderRisk/isCheckLocation", mapOf("categoryCode" to cat, "imei" to sn, "orgId" to shopShortId))
        val locNeedCheck = loc.data as? Boolean == true
        if (!loc.isCodeOk) {
            warnings.add("isCheckLocation 返回异常（按原 App 逻辑忽略并继续）：${loc.msg}")
        } else if (locNeedCheck) {
            onLog("isCheckLocation=true（将使用现场 GPS 经纬度）")
        }

        val skus = mutableListOf<SkuInfo>()
        val rawArr = when (val d = skusRes.data) {
            is JSONArray -> d
            is JSONObject -> if (d.has("items")) d.optJSONArray("items") else null
            else -> null
        }
        if (rawArr != null) {
            for (i in 0 until rawArr.length()) {
                val o = rawArr.optJSONObject(i) ?: continue
                val id = if (o.isNull("skuId")) "" else o.optString("skuId")
                if (id.isNotEmpty()) {
                    skus.add(SkuInfo(
                        skuId = id,
                        name = o.optString("name", ""),
                        feature = o.optString("feature", ""),
                        price = o.optString("price", ""),
                        stockState = o.optInt("stockState", 1),
                        scanAvailable = o.optBoolean("scanAvailable", true)
                    ))
                }
            }
        }
        val chosen = skus.firstOrNull { it.scanAvailable && it.stockState != 0 } ?: skus.firstOrNull()
        val skuId = chosen?.skuId.orEmpty()
        if (skuId.isEmpty()) blockers.add("未找到可用 SKU")

        return PrecheckResult(
            sn = sn, goodsId = goodsId, skuId = skuId, categoryCode = cat,
            isBluetooth = bt, payment = pay, deviceErrorCode = errCode,
            needRealName = needRealName, locNeedCheck = locNeedCheck,
            supportAppUserFinish = supportFinish, skus = skus,
            warnings = warnings, blockers = blockers,
            deviceName = det.optString("name", "").let { if (it == "null") "" else it.trim() },
            orgId = orgIdLong,
            shopId = detShopId
        )
    }

    suspend fun unlockOnce(
        pre: PrecheckResult,
        skuId: String,
        lat: Double,
        lng: Double,
        onLog: (String) -> Unit,
        useIntegral: Boolean = false,
        selectedCoupon: CouponSelection? = null
    ): Pair<Boolean, String> = lock.withLock {
        if (token.isBlank()) return@withLock Pair(false, "未登录或 Token 为空")
        if (lat !in 18.0..54.0 || lng !in 73.0..136.0) return@withLock Pair(false, "经纬度不在合理范围，请先获取现场定位")

        val ch = callApi("/payChannelRoute/addUserAfterPayChannel", mapOf("method" to "15"))
        onLog("addUserAfterPayChannel(method=15): code=${ch.code} ${ch.msg}")
        if (!ch.isCodeOk) return@withLock Pair(false, "支付渠道绑定失败（需先在原 App 开通支付宝免密）：code=${ch.code} msg=${ch.msg}")

        val params = mapOf(
            "skuId" to skuId,
            "promotions" to CouponPolicy.buildPromotionsJson(useIntegral, selectedCoupon)
        )
        val extra = mapOf("imei" to pre.sn, "categoryCode" to pre.categoryCode, "lat" to lat.toString(), "lng" to lng.toString())
        val r = callApi(UNLOCK_PATH, params, extra, kind = UNLOCK_PATH)
        onLog("shower/unlock: code=${r.code} msg=${r.msg}")
        val data = r.dataObj
        val msgId = data?.optString("msgId").orEmpty()
        val orderNo = data?.optString("orderNo").orEmpty()
        if (r.isCodeOk && msgId.isNotEmpty()) {
            return@withLock Pair(true, "$msgId|$orderNo")
        }
        return@withLock Pair(false, "解锁未成功：code=${r.code} msg=${r.msg} ${r.transportError ?: ""}")
    }

    suspend fun signInAcList(tokenOverride: String? = null): ApiResult =
        callApi("/signin/signInAcList", tokenOverride = tokenOverride)

    suspend fun todaySignIn(tokenOverride: String? = null): ApiResult =
        callApi("/signin/todaySignIn", tokenOverride = tokenOverride)

    suspend fun doUserSignIn(activityId: String, tokenOverride: String? = null): ApiResult =
        callApi("/signin/doUserSignIn", mapOf("activityId" to activityId), tokenOverride = tokenOverride)

    suspend fun limitRule(tokenOverride: String? = null): ApiResult =
        callApi("/userIntegral/limitRule", tokenOverride = tokenOverride)

    suspend fun userBalance(tokenOverride: String? = null): ApiResult =
        callApi("/user/balance", tokenOverride = tokenOverride)

    suspend fun dailStatistics(tokenOverride: String? = null): ApiResult =
        callApi("/integralRecord/integralDailStatistics", tokenOverride = tokenOverride)

    suspend fun checkUserIsRisk(tokenOverride: String? = null): ApiResult =
        callApi("/userIntegral/checkUserIsRisk", tokenOverride = tokenOverride)

    suspend fun isCaptcha(tokenOverride: String? = null): ApiResult =
        callApi("/integralCaptcha/isCaptcha", tokenOverride = tokenOverride)

    /**
     * 只读解析优惠券身份：POST /goods/normal/details {goodsId}。
     * 成功且 orgId 非空 → Resolved；成功但 orgId 仍空 → MissingIdentity；
     * 请求/传输/格式失败或 code != 0 → Failure（保留服务端 msg 原文，空白用统一文案）。
     */
    suspend fun couponIdentity(goodsId: String, tokenOverride: String? = null): CouponIdentityResult {
        val inputGoods = normalizeIdentityField(goodsId)
        val res = callApi("/goods/normal/details", mapOf("goodsId" to inputGoods), tokenOverride = tokenOverride)
        if (!res.isCodeOk) {
            val message = res.msg.trim().ifBlank { COUPON_IDENTITY_NETWORK_ERROR }
            return CouponIdentityResult.Failure(message, res.code)
        }
        val det = res.dataObj ?: return CouponIdentityResult.Failure(COUPON_IDENTITY_FORMAT_ERROR, res.code)
        val org = normalizeIdentityField(det.optString("orgId", ""))
        val cat = normalizeIdentityField(det.optString("categoryCode", ""))
        val respGoods = normalizeIdentityField(det.optString("goodsId", ""))
        val goods = inputGoods.ifEmpty { respGoods }
        val missing = mutableListOf<String>()
        if (org.isEmpty()) missing.add("orgId")
        if (cat.isEmpty()) missing.add("categoryCode")
        if (goods.isEmpty()) missing.add("goodsId")
        if (org.isEmpty()) return CouponIdentityResult.MissingIdentity(missing)
        return CouponIdentityResult.Resolved(org, cat, goods)
    }

    private fun normalizeIdentityField(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed == "null") "" else trimmed
    }

    suspend fun userVoucherCoupon(
        orgId: String,
        categoryCode: String,
        goodsId: String,
        tokenOverride: String? = null
    ): ApiResult = callApi(
        COUPON_PATH,
        mapOf("shopId" to orgId, "categoryCode" to categoryCode, "goodsId" to goodsId),
        tokenOverride = tokenOverride
    )

    suspend fun pollMsgSync(msgId: String, onAttempt: (Int, Boolean, String) -> Unit): Boolean {
        for (attempt in 1..15) {
            val r = callApi("/machine/msg/sync", mapOf("msgId" to msgId))
            val d = r.dataObj
            val state = d?.optString("state").orEmpty()
            val codeStr = d?.let { if (it.isNull("code")) "" else it.optString("code") }.orEmpty()
            val ok = state.equals("OK", ignoreCase = true) || codeStr == "05"
            onAttempt(attempt, ok, "state=$state code=$codeStr msg=${r.msg}")
            if (ok) return true
            delay(1000)
        }
        return false
    }

    suspend fun remoteEnd(goodsId: String, orderNo: String): Pair<Boolean, String> {
        val params = mutableMapOf("goodsId" to goodsId)
        if (orderNo.isNotBlank()) params["orderNo"] = orderNo
        val r = callApi(REMOTE_END_PATH, params, kind = REMOTE_END_PATH)
        val ok = r.isCodeOk
        return Pair(ok, if (ok) "远程结束请求已受理（请确认现场已停止出水）" else "远程结束未成功：code=${r.code} msg=${r.msg} ${r.transportError ?: ""}，若仍在出水请长按设备结束键")
    }

    suspend fun orderList(
        page: Int = 1,
        pageSize: Int = 40,
        orderStatus: String = "",
        displayTag: String = "004"
    ): ApiResult {
        val params = mutableMapOf(
            "page" to page.toString(),
            "pageSize" to pageSize.toString(),
            "orderStatus" to orderStatus
        )
        if (displayTag.isNotBlank() && displayTag != "0") {
            params["displayTag"] = displayTag
        }
        return callApi("/order/list", params)
    }

    suspend fun orderDetail(orderId: String, orderNo: String = ""): ApiResult {
        val params = mutableMapOf<String, String>()
        if (orderId.isNotBlank()) {
            params["orderId"] = orderId
        } else if (orderNo.isNotBlank()) {
            params["orderNo"] = orderNo
        }
        return callApi("/order/detail", params)
    }
}
