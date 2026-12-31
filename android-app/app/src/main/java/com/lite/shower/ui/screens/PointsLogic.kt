package com.lite.shower.ui.screens

import com.lite.shower.ui.components.BtnCapsuleType
import com.lite.shower.ui.components.PointsDeductMode
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * P1 积分模块纯逻辑（无 Android View / org.json 依赖，供 JVM 直接单测）。
 * 口径约束：
 * - 账户约合金额首选服务端 user/balance.integralAmount，客户端绝不用 /400 冒充账户余额折算；
 * - /400 scale=2 HALF_UP 仅作统计估算兜底；
 * - 任何失败 fail-safe：积分「—」、签到状态 null（未知），绝不把失败当 0 积分或已签到。
 */
object PointsLogic {
    const val INTEGRAL_PER_YUAN: Long = 400L
    const val APPROX_AMOUNT_FALLBACK_TEXT = "—"

    fun serverApproxAmount(integralAmount: String?): String? {
        val t = integralAmount?.trim().orEmpty()
        if (t.isEmpty() || t == "null") return null
        val decimal = t.toBigDecimalOrNull() ?: return null
        return if (decimal.signum() >= 0) t else null
    }

    /** 仅用于统计项折算参考，不得用于账户余额约合金额。 */
    fun fallbackStatYuan(points: Long): String {
        if (points < 0L) return "0.00"
        return BigDecimal.valueOf(points)
            .divide(BigDecimal.valueOf(INTEGRAL_PER_YUAN), 2, RoundingMode.HALF_UP)
            .toPlainString()
    }

    fun balanceAmountLabel(integralAmount: String?): String =
        serverApproxAmount(integralAmount)?.let { "≈${it}元" } ?: "约合金额 —"

    fun promotionTypes(useIntegral: Boolean): List<String> =
        listOf("-6", "-7", if (useIntegral) "8" else "-8")

    fun promotionOldIds(): List<String> = listOf("", "", "0")

    fun isSignInSuccess(isCodeOk: Boolean, signInResult: Boolean?): Boolean =
        isCodeOk && signInResult == true

    /** 签到状态：请求失败/字段缺失 → null（未知），绝不当 false。 */
    fun parseSignState(isCodeOk: Boolean, isSignIn: Boolean?): Boolean? =
        if (!isCodeOk) null else isSignIn

    /** 登出 / 页面销毁 / 代际过期 / Token 已切换时一律丢弃迟到响应。 */
    fun shouldAcceptResult(
        disposed: Boolean,
        generation: Int,
        currentGeneration: Int,
        expectedToken: String,
        currentToken: String
    ): Boolean {
        if (disposed) return false
        if (generation != currentGeneration) return false
        val nowToken = currentToken.trim()
        if (nowToken.isEmpty() || nowToken != expectedToken.trim()) return false
        return true
    }

    fun initialDeductMode(
        loggedIn: Boolean,
        ruleOk: Boolean,
        integralTotal: Int,
        isUserIntegral: Boolean
    ): PointsDeductMode = when {
        !loggedIn || !ruleOk || integralTotal <= 0 -> PointsDeductMode.HIDDEN
        !isUserIntegral -> PointsDeductMode.GATE_ONLY
        else -> PointsDeductMode.DEFAULT_OFF
    }

    const val DEDUCT_DIAG_TAG = "PointsDeductDiag"

    /** 诊断文本字段长度上限（先单行折叠再截断；仅诊断日志，不影响生产解析/错误文案）。 */
    const val DIAG_RAW_VALUE_MAX_LEN = 64
    const val DIAG_MSG_MAX_LEN = 120

    /** 对齐原版 IntegralLimitRule：字段缺失或 JSON null 视为 true；显式 false 才判 false。 */
    fun resolveIsUserIntegral(fieldMissingOrNull: Boolean, presentValue: Boolean): Boolean =
        if (fieldMissingOrNull) true else presentValue

    /** isUserIntegral 字段解析结果：四态元数据 + 诊断派生值（生产解析与 debug 诊断共用）。 */
    data class IsUserIntegralFields(
        val dataPresent: Boolean,
        val hasField: Boolean,
        val isNull: Boolean,
        val rawType: String,
        val rawValue: String,
        val resolved: Boolean
    )

    /**
     * isUserIntegral 唯一解析来源（纯函数，无 Android View / org.json 依赖）。
     * Map 约定：键缺失 = 字段缺失；键存在且值为 null = JSON null（调用方必须先把 JSONObject.NULL 归一为 Kotlin null）。
     * - fields == null（无 data）/ 键缺失 / 值为 null（JSON null）→ true；
     * - Boolean → 原值；String → 仅 equals("true", ignoreCase = true) 为 true（不 trim）；
     * - Number / 嵌套对象 / 数组 / 其他类型 → 保守 false（沿用 optBoolean fallback 行为）；
     * - 只读 isUserIntegral，不读取 userIntegral / hzIsUserIntegral 等真实响应键。
     */
    fun resolveIsUserIntegralFields(fields: Map<String, Any?>?): IsUserIntegralFields {
        if (fields == null) {
            return IsUserIntegralFields(false, false, false, "no-data", "", true)
        }
        if (!fields.containsKey("isUserIntegral")) {
            return IsUserIntegralFields(true, false, false, "absent", "", true)
        }
        val raw = fields["isUserIntegral"]
        if (raw == null) {
            return IsUserIntegralFields(true, true, true, "null", "null", true)
        }
        val typeName = typeNameOf(raw)
        val resolved = when (raw) {
            is Boolean -> resolveIsUserIntegral(fieldMissingOrNull = false, presentValue = raw)
            is String -> resolveIsUserIntegral(
                fieldMissingOrNull = false,
                presentValue = raw.equals("true", ignoreCase = true)
            )
            else -> false
        }
        val rawValue = when (raw) {
            is Boolean, is String, is Number -> diagSafeText(raw.toString(), DIAG_RAW_VALUE_MAX_LEN)
            else -> typeName
        }
        return IsUserIntegralFields(true, true, false, typeName, rawValue, resolved)
    }

    /** 诊断白名单字段原始值：缺失/JSON null → ""；Boolean/String/Number → 折叠+限长；其他类型仅类型名。 */
    internal fun diagFieldRawValue(fields: Map<String, Any?>?, key: String): String {
        if (fields == null || !fields.containsKey(key)) return ""
        val raw = fields[key] ?: return ""
        return when (raw) {
            is Boolean, is String, is Number -> diagSafeText(raw.toString(), DIAG_RAW_VALUE_MAX_LEN)
            else -> typeNameOf(raw)
        }
    }

    private fun typeNameOf(raw: Any): String =
        raw.javaClass.simpleName?.takeIf { it.isNotBlank() } ?: "unknown"

    /**
     * limitRule 诊断行输入构建（生产 limitRule 与 debug 诊断共用同一纯函数解析结果）。
     * - dataKeys：全部顶层响应键名（仅键名、无键值；保持响应键序不排序，键名内 \r\n\t 折叠为单空格）；
     * - 值字段仅白名单：isUserIntegral / integralTotal / minUsageCount，原始 data 不落盘。
     */
    fun limitRuleDiag(
        versionName: String,
        code: Int?,
        msg: String,
        fields: Map<String, Any?>?
    ): LimitRuleDiag {
        val flag = resolveIsUserIntegralFields(fields)
        return LimitRuleDiag(
            versionName = versionName,
            code = code,
            msg = msg,
            dataIsObject = fields != null,
            dataKeys = fields?.keys?.map { singleLine(it) } ?: emptyList(),
            flagHas = flag.hasField,
            flagNull = flag.isNull,
            flagRawType = flag.rawType,
            flagRawValue = flag.rawValue,
            integralTotalRaw = diagFieldRawValue(fields, "integralTotal"),
            minUsageCountRaw = diagFieldRawValue(fields, "minUsageCount"),
            resolvedIsUserIntegral = flag.resolved
        )
    }

    /**
     * limitRule 诊断日志输入：dataKeys 为全部顶层键名（仅键名、无值），值字段仅白名单且已脱敏限长；
     * flagRawType/flagRawValue 等由 resolveIsUserIntegralFields 同源派生。
     */
    data class LimitRuleDiag(
        val versionName: String,
        val code: Int?,
        val msg: String,
        val dataIsObject: Boolean,
        val dataKeys: List<String>,
        val flagHas: Boolean,
        val flagNull: Boolean,
        val flagRawType: String,
        val flagRawValue: String,
        val integralTotalRaw: String,
        val minUsageCountRaw: String,
        val resolvedIsUserIntegral: Boolean
    )

    /** limitRule 诊断日志行（单行：各文本字段折叠 \r\n\t 并截断；极短值保持原样）。 */
    fun limitRuleDiagLine(d: LimitRuleDiag): String =
        "limitRule version=${d.versionName} code=${d.code} msg=${diagSafeText(d.msg, DIAG_MSG_MAX_LEN)} " +
            "dataObj=${d.dataIsObject} dataKeys=[${d.dataKeys.joinToString(",") { diagSafeText(it, DIAG_RAW_VALUE_MAX_LEN) }}] " +
            "flag.has=${d.flagHas} flag.null=${d.flagNull} flag.type=${d.flagRawType} " +
            "flag.value=${diagSafeText(d.flagRawValue, DIAG_RAW_VALUE_MAX_LEN)} " +
            "integralTotal=${diagSafeText(d.integralTotalRaw, DIAG_RAW_VALUE_MAX_LEN)} " +
            "minUsageCount=${diagSafeText(d.minUsageCountRaw, DIAG_RAW_VALUE_MAX_LEN)} resolved=${d.resolvedIsUserIntegral}"

    /** checkUserIsRisk 诊断日志输入（原始值仅在 Boolean 时透出）。 */
    data class RiskDiag(
        val code: Int?,
        val msg: String,
        val dataRawType: String,
        val dataRawValue: String,
        val parsedOk: Boolean,
        val parsedValue: Boolean?
    )

    /** checkUserIsRisk 诊断日志行（单行：msg/data.value 折叠 \r\n\t 并截断）。 */
    fun riskDiagLine(d: RiskDiag): String =
        "risk code=${d.code} msg=${diagSafeText(d.msg, DIAG_MSG_MAX_LEN)} data.type=${d.dataRawType} " +
            "data.value=${diagSafeText(d.dataRawValue, DIAG_RAW_VALUE_MAX_LEN)} parsed.ok=${d.parsedOk} parsed.value=${d.parsedValue}"

    private val DIAG_BREAK_RUN = Regex("[\\r\\n\\t]+")

    /** 诊断单行折叠：连续 \r、\n、\t 折叠为单个空格；保留普通空格、不 trim。 */
    internal fun singleLine(text: String): String = DIAG_BREAK_RUN.replace(text, " ")

    /** 诊断文本先单行折叠再按上限截断：超长输出前 maxLen-1 字符 + "…"（总长 ≤ maxLen）。 */
    internal fun diagSafeText(text: String, maxLen: Int): String {
        val folded = singleLine(text)
        if (folded.length <= maxLen) return folded
        return folded.take(maxLen - 1) + "…"
    }

    /** 风控 fail-closed：只有明确请求成功且 isRisk=false 才开启；接口失败/超时/null 一律 BLOCKED 强制回关。 */
    fun deductModeAfterRiskCheck(requestOk: Boolean, isRisk: Boolean?): PointsDeductMode =
        if (requestOk && isRisk == false) PointsDeductMode.ENABLED_ON else PointsDeductMode.BLOCKED

    /** 自动签到前置闸门（不含 todaySignIn 查询结果）。 */
    fun shouldStartAutoSignIn(
        settingEnabled: Boolean,
        hasToken: Boolean,
        alreadyAttemptedThisColdStart: Boolean,
        inFlight: Boolean,
        stageLocked: Boolean
    ): Boolean =
        settingEnabled && hasToken && !alreadyAttemptedThisColdStart && !inFlight && !stageLocked

    /** todaySignIn 查询后：仅在明确未签（isSignIn=false）时执行 doUserSignIn，未知/已签均不签。 */
    fun shouldExecuteAutoSignInAfterTodayCheck(todayCheckOk: Boolean, signedToday: Boolean?): Boolean =
        todayCheckOk && signedToday == false

    fun shouldSuppressAutoSignRetry(lastFailDate: String?, todayLocalDate: String): Boolean =
        !lastFailDate.isNullOrBlank() && lastFailDate == todayLocalDate

    fun isVerificationRequiredError(code: Int?, msg: String): Boolean {
        val low = msg.lowercase()
        val keywords = listOf("验证", "滑块", "风控", "captcha", "verify", "安全校验", "人机")
        return keywords.any { low.contains(it) }
    }

    /** 日统计字段纯解析（Map 来自 org.json 或 MiniJson，避开 JVM org.json not-mocked）。 */
    fun parseDailyStatsFields(map: Map<String, Any?>?): PointsDailyStatsValue? {
        if (map == null) return null
        val earnedRaw = map["dailyEarnIntegral"] ?: map["dailyEarnedIntegral"]
        val unearnedRaw = map["dailyUnearnedIntegral"]
        val earned = toStrictIntOrNull(earnedRaw) ?: return null
        val unearned = toStrictIntOrNull(unearnedRaw) ?: return null
        return PointsDailyStatsValue(earned, unearned)
    }

    private fun toStrictIntOrNull(raw: Any?): Int? = when (raw) {
        is Int -> raw
        is Long -> if (raw in Int.MIN_VALUE..Int.MAX_VALUE) raw.toInt() else null
        is Number -> runCatching { BigDecimal(raw.toString()).intValueExact() }.getOrNull()
        is String -> raw.trim().toIntOrNull()
        else -> null
    }

    /** B3：仅真实 doUserSignIn 请求已发出且失败才写当日抑制；锁竞争/本地拒绝不写。 */
    fun shouldRecordAutoSignFailDate(requestDispatched: Boolean, errorMsg: String): Boolean {
        if (!requestDispatched) return false
        if (errorMsg.contains("签到请求正在处理中")) return false
        return true
    }

    fun shouldShowCenterRetry(s: PointsSnapshot): Boolean =
        !s.loading && !s.dailyStatsLoading && s.loggedIn && (s.balanceFailed || s.signedToday == null || s.dailyStatsFailed)

    const val CENTER_DAILY_NOTE: String =
        "注：明细为今日积分日统计口径（非逐笔流水），余额与签到以服务端为准。"

    fun centerDailyRows(s: PointsSnapshot): List<PointsDailyRowModel> {
        val list = mutableListOf<PointsDailyRowModel>()
        when {
            !s.dailyStatsFailed && s.dailyEarned != null && s.dailyUnearned != null -> {
                list.add(PointsDailyRowModel(true, "今日已获积分", "日统计累计入账", "+${s.dailyEarned}", "points_daily_earned_row"))
            }
            (s.loading || s.dailyStatsLoading) && s.dailyEarned == null && !s.dailyStatsFailed -> {
                list.add(PointsDailyRowModel(true, "今日已获积分", "加载中…", "—", "points_daily_earned_loading_row"))
            }
            else -> {
                list.add(PointsDailyRowModel(true, "今日已获积分", "日统计加载失败", "—", "points_daily_earned_fallback_row"))
            }
        }
        if (!s.cumulateIntegralText.isNullOrBlank() && s.balanceLoaded && !s.balanceFailed) {
            list.add(PointsDailyRowModel(true, "累计积分", "账户历史累计口径", s.cumulateIntegralText, "points_cumulate_row"))
        }
        return list
    }
}

data class PointsDailyStatsValue(
    val dailyEarned: Int,
    val dailyUnearned: Int
)

data class PointsDailyRowModel(
    val positive: Boolean,
    val title: String,
    val subtitle: String,
    val value: String,
    val tag: String
)

enum class PointsTileBottomKind { PILL_SAGE, PILL_WARNING, PILL_NEUTRAL, LINK }

data class HomePointsTileModel(
    val numberText: String,
    val subText: String,
    val bottomKind: PointsTileBottomKind,
    val bottomText: String
)

data class PointsSnapshot(
    val loggedIn: Boolean = false,
    val loading: Boolean = false,
    val balanceLoaded: Boolean = false,
    val balanceFailed: Boolean = false,
    val pointsText: String = "—",
    val integralAmount: String? = null,
    val cumulateIntegralText: String? = null,
    val signedToday: Boolean? = null,
    val signDays: Int? = null,
    val activityId: String = "",
    val dailyEarned: Int? = null,
    val dailyUnearned: Int? = null,
    val dailyStatsFailed: Boolean = false,
    val dailyStatsLoading: Boolean = false,
    val balanceError: String = "",
    val signStatusError: String = "",
    val actionError: String = "",
    val autoSignVerifyRequired: Boolean = false
)

data class CenterCardModel(
    val signedToday: Boolean,
    val pointsText: String,
    val approxAmountText: String,
    val statusText: String,
    val signTitle: String,
    val signSubtitle: String,
    val ctaText: String?,
    val ctaType: BtnCapsuleType?,
    val cardClickable: Boolean
)

data class DeductRowPlan(
    val mode: PointsDeductMode,
    val integralTotalText: String = "0",
    val integralAmountText: String = "—",
    val minThresholdText: String = ""
)

fun homePointsTileModel(s: PointsSnapshot): HomePointsTileModel {
    if (!s.loggedIn) {
        return HomePointsTileModel("—", "登录后查看", PointsTileBottomKind.LINK, "登录后查看 ›")
    }
    val bottom = when (s.signedToday) {
        true -> PointsTileBottomKind.PILL_SAGE to "今日已签到"
        false -> PointsTileBottomKind.PILL_WARNING to "今日未签到"
        null -> PointsTileBottomKind.PILL_NEUTRAL to "签到状态未知"
    }
    if (s.balanceFailed || !s.balanceLoaded) {
        return HomePointsTileModel(
            numberText = "—",
            subText = if (s.loading) "加载中…" else "暂不可用",
            bottomKind = if (s.balanceFailed) bottom.first else PointsTileBottomKind.PILL_NEUTRAL,
            bottomText = if (s.balanceFailed) bottom.second else "加载中"
        )
    }
    return HomePointsTileModel(
        numberText = s.pointsText,
        subText = if (s.autoSignVerifyRequired) "今日签到需验证，点击处理" else PointsLogic.balanceAmountLabel(s.integralAmount),
        bottomKind = bottom.first,
        bottomText = bottom.second
    )
}

fun centerCardModel(s: PointsSnapshot, signingIn: Boolean): CenterCardModel {
    if (!s.loggedIn) {
        return CenterCardModel(
            signedToday = false,
            pointsText = "—",
            approxAmountText = "登录后查看",
            statusText = "未登录",
            signTitle = "每日签到",
            signSubtitle = "登录后可查询积分余额与今日签到状态",
            ctaText = "去登录",
            ctaType = BtnCapsuleType.PRIMARY,
            cardClickable = false
        )
    }
    if (s.balanceFailed && s.signedToday == null) {
        return CenterCardModel(
            signedToday = false,
            pointsText = "—",
            approxAmountText = PointsLogic.APPROX_AMOUNT_FALLBACK_TEXT,
            statusText = "状态未知",
            signTitle = "积分数据加载失败",
            signSubtitle = s.balanceError.ifBlank { "网络异常，请稍后重试" },
            ctaText = if (s.loading) "加载中…" else "重试",
            ctaType = BtnCapsuleType.PRIMARY,
            cardClickable = false
        )
    }
    return when (s.signedToday) {
        true -> CenterCardModel(
            signedToday = true,
            pointsText = if (s.balanceLoaded && !s.balanceFailed) s.pointsText else "—",
            approxAmountText = if (s.balanceLoaded && !s.balanceFailed) PointsLogic.balanceAmountLabel(s.integralAmount) else "约合金额 —",
            statusText = "今日已签到",
            signTitle = "今日已完成签到",
            signSubtitle = when {
                s.signDays != null && s.signDays > 0 -> "已连续签到 ${s.signDays} 天"
                s.balanceFailed -> "积分余额刷新失败：${s.balanceError}"
                else -> "积分与签到记录以服务端为准"
            },
            ctaText = null,
            ctaType = null,
            cardClickable = false
        )
        false -> CenterCardModel(
            signedToday = false,
            pointsText = if (s.balanceLoaded && !s.balanceFailed) s.pointsText else "—",
            approxAmountText = if (s.balanceLoaded && !s.balanceFailed) PointsLogic.balanceAmountLabel(s.integralAmount) else "约合金额 —",
            statusText = "今日未签到",
            signTitle = if (signingIn) "签到提交中…" else "每日签到",
            signSubtitle = when {
                signingIn -> "正在提交签到请求，请勿重复点击"
                s.actionError.isNotBlank() -> s.actionError
                s.autoSignVerifyRequired -> "自动签到需完成安全验证，点击下方按钮手动处理"
                s.balanceFailed -> "约合金额暂不可用，签到可正常提交"
                else -> "每日签到可领积分，具体奖励以服务端发放为准"
            },
            ctaText = if (signingIn) "签到中…" else "立即签到",
            ctaType = BtnCapsuleType.PRIMARY,
            cardClickable = false
        )
        null -> CenterCardModel(
            signedToday = false,
            pointsText = if (s.balanceLoaded && !s.balanceFailed) s.pointsText else "—",
            approxAmountText = if (s.balanceLoaded && !s.balanceFailed) PointsLogic.balanceAmountLabel(s.integralAmount) else "约合金额 —",
            statusText = "状态未知",
            signTitle = "签到状态查询失败",
            signSubtitle = s.signStatusError.ifBlank { "未能确认今日是否已签到，请重新查询" },
            ctaText = if (s.loading || signingIn) "查询中…" else "重新查询",
            ctaType = BtnCapsuleType.PRIMARY,
            cardClickable = false
        )
    }
}
