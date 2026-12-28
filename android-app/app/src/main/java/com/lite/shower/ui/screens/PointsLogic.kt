package com.lite.shower.ui.screens

import com.lite.shower.ui.components.BtnCapsuleType
import com.lite.shower.ui.components.PointsDeductMode
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * P1 积分模块纯逻辑（无 Android View / org.json 依赖，供 JVM 直接单测）。
 * 口径约束：
 * - 账户约合金额首选服务端 user/balance.integralAmount，客户端绝不用 /400 冒充账户余额折算；
 * - /400 scale=2 HALF_UP 仅作「今日还可赚」等统计估算兜底；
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

    /** 仅用于统计项（如今日待获得积分折算参考），不得用于账户余额约合金额。 */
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

    /** 对齐原版 IntegralLimitRule：字段缺失或 JSON null 视为 true；显式 false 才判 false。 */
    fun resolveIsUserIntegral(fieldMissingOrNull: Boolean, presentValue: Boolean): Boolean =
        if (fieldMissingOrNull) true else presentValue

    /** limitRule 诊断日志输入（只装白名单字段，原始 data 不落盘）。 */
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

    /** limitRule 诊断日志行（单行；msg 换行折叠为空格）。 */
    fun limitRuleDiagLine(d: LimitRuleDiag): String =
        "limitRule version=${d.versionName} code=${d.code} msg=${singleLine(d.msg)} " +
            "dataObj=${d.dataIsObject} dataKeys=[${d.dataKeys.joinToString(",")}] " +
            "flag.has=${d.flagHas} flag.null=${d.flagNull} flag.type=${d.flagRawType} " +
            "flag.value=${d.flagRawValue} integralTotal=${d.integralTotalRaw} " +
            "minUsageCount=${d.minUsageCountRaw} resolved=${d.resolvedIsUserIntegral}"

    /** checkUserIsRisk 诊断日志输入（原始值仅在 Boolean 时透出）。 */
    data class RiskDiag(
        val code: Int?,
        val msg: String,
        val dataRawType: String,
        val dataRawValue: String,
        val parsedOk: Boolean,
        val parsedValue: Boolean?
    )

    /** checkUserIsRisk 诊断日志行（单行）。 */
    fun riskDiagLine(d: RiskDiag): String =
        "risk code=${d.code} msg=${singleLine(d.msg)} data.type=${d.dataRawType} " +
            "data.value=${d.dataRawValue} parsed.ok=${d.parsedOk} parsed.value=${d.parsedValue}"

    private fun singleLine(text: String): String = text.replace("\r", " ").replace("\n", " ")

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

    fun centerDailyRows(s: PointsSnapshot): List<PointsDailyRowModel> {
        val list = mutableListOf<PointsDailyRowModel>()
        when {
            !s.dailyStatsFailed && s.dailyEarned != null && s.dailyUnearned != null -> {
                list.add(PointsDailyRowModel(true, "今日已获积分", "日统计累计入账", "+${s.dailyEarned}", "points_daily_earned_row"))
                list.add(PointsDailyRowModel(true, "今日待获积分", "完成任务可再获得", "${s.dailyUnearned}", "points_daily_unearned_row"))
            }
            (s.loading || s.dailyStatsLoading) && s.dailyEarned == null && !s.dailyStatsFailed -> {
                list.add(PointsDailyRowModel(true, "今日已获积分", "加载中…", "—", "points_daily_earned_loading_row"))
                list.add(PointsDailyRowModel(true, "今日待获积分", "加载中…", "—", "points_daily_unearned_loading_row"))
            }
            else -> {
                list.add(PointsDailyRowModel(true, "今日已获积分", "日统计加载失败", "—", "points_daily_earned_fallback_row"))
                list.add(PointsDailyRowModel(true, "今日待获积分", "日统计加载失败", "—", "points_daily_unearned_fallback_row"))
            }
        }
        if (!s.cumulateIntegralText.isNullOrBlank() && s.balanceLoaded && !s.balanceFailed) {
            list.add(PointsDailyRowModel(true, "累计积分", "账户历史累计口径", s.cumulateIntegralText, "points_cumulate_row"))
        }
        return list
    }

    fun shouldShowDailyEstimateNote(s: PointsSnapshot): Boolean =
        !s.loading && !s.dailyStatsLoading && s.dailyUnearned != null && !s.dailyStatsFailed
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
