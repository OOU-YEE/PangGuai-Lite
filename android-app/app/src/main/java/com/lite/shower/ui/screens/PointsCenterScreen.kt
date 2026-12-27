package com.lite.shower.ui.screens

import android.content.Context
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.lite.shower.data.PointsRepository
import com.lite.shower.session.SessionState
import com.lite.shower.ui.CaptchaDialog
import com.lite.shower.ui.components.PageHeaders
import com.lite.shower.ui.components.PointsWidgets
import com.lite.shower.ui.components.UiButtons
import com.lite.shower.ui.components.UiCards
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.bindPalette
import com.lite.shower.ui.theme.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * 35 积分中心：SubPageHeader + PointsCard + SectionHeader「积分明细」+ 日统计分组卡 + 底部 12sp 说明。
 * 明细口径固定为 integralDailStatistics 日统计（不伪造逐笔流水）；二级页不显示 ControlBar。
 */
class PointsCenterScreen(
    private val context: Context,
    private val repository: PointsRepository,
    private val tokenProvider: () -> String,
    private val scope: CoroutineScope,
    private val onBack: () -> Unit,
    private val onOpenLogin: () -> Unit
) : Screen {
    override val rootView: FrameLayout = FrameLayout(context).apply {
        tag = "points_center_screen"
        bindPalette { p -> setBackgroundColor(p.pageBg) }
    }

    private var disposed = false
    private var generation = 0
    private var signingIn = false
    private var captchaOpen = false
    private var cardView: com.lite.shower.ui.components.PointsCardView? = null
    private var statsGroup: LinearLayout? = null
    private var retryBtn: com.lite.shower.ui.components.UiBtnView? = null
    private var lastLoggedInBound: Boolean? = null
    private var footerNoteView: android.widget.TextView? = null

    private val repoListener: (PointsSnapshot) -> Unit = {
        if (!disposed) renderContent()
    }

    override fun onShown() {
        disposed = false
        repository.addListener(repoListener)
        refresh(force = true)
    }

    override fun onDispose() {
        disposed = true
        generation++
        cardView = null
        statsGroup = null
        retryBtn = null
        footerNoteView = null
        repository.removeListener(repoListener)
    }

    override fun render(state: SessionState) {
        disposed = false
        repository.addListener(repoListener)
        if (cardView == null) renderContent()
    }

    private fun renderContent() {
        val snap = repository.snapshot.copy(loggedIn = tokenProvider().isNotBlank())
        if (cardView == null || statsGroup == null || lastLoggedInBound != snap.loggedIn) {
            rebuildSkeleton(snap)
        }
        val model = centerCardModel(snap, signingIn)
        cardView?.setContent(
            signedToday = model.signedToday,
            pointsText = model.pointsText,
            approxAmountText = model.approxAmountText,
            statusText = model.statusText,
            signTitle = model.signTitle,
            signSubtitle = model.signSubtitle,
            ctaText = model.ctaText,
            ctaType = model.ctaType,
            onCardClick = null,
            onCtaClick = { onPrimaryAction(model) }
        )
        rebuildStatsRows(snap)
        footerNoteView?.text = buildDailyNote(snap)
        retryBtn?.visibility = if (!snap.loading && snap.loggedIn && (snap.balanceFailed || snap.signedToday == null)) {
            android.view.View.VISIBLE
        } else {
            android.view.View.GONE
        }
    }

    private fun rebuildSkeleton(initialSnap: PointsSnapshot) {
        lastLoggedInBound = initialSnap.loggedIn
        rootView.removeAllViews()
        val scaffold = context.buildPageScaffold(PageHeaders.subPage(context, "积分中心", onBack))
        val content = scaffold.content
        val card = PointsWidgets.card(context).apply {
            tag = "points_center_card"
        }
        cardView = card
        content.addView(card, context.uiVlp(4))

        content.addView(UiCards.sectionHeader(context, "积分明细"), context.uiVlp(18))
        val group = UiCards.group(context).apply {
            tag = "points_daily_stats_group"
            setPadding(context.dp(20), context.dp(4), context.dp(20), context.dp(4))
        }
        statsGroup = group
        content.addView(group, context.uiVlp(4))

        val footer = context.uiText(
            buildDailyNote(initialSnap),
            DesignTokens.TEXT_SIZE_CAPTION,
            lineHeightDp = 18f,
            colorSlot = { it.textMuted }
        )
        footerNoteView = footer
        content.addView(footer, context.uiVlp(14))
        val retry = UiButtons.secondary(context, "重新加载积分数据") { refresh(force = true) }.apply {
            tag = "points_retry_btn"
        }
        retryBtn = retry
        content.addView(retry, context.uiVlp(12))
        rootView.addView(
            scaffold.root,
            FrameLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
        )
        rebuildStatsRows(initialSnap)
    }

    private fun rebuildStatsRows(snap: PointsSnapshot) {
        val group = statsGroup ?: return
        group.removeAllViews()
        val rows = buildDailyRows(snap)
        rows.forEachIndexed { idx, item ->
            val row = PointsWidgets.detailRow(
                ctx = context,
                positive = item.positive,
                title = item.title,
                timeText = item.subtitle,
                valueText = item.value,
                showDivider = idx < rows.size - 1
            ).apply { tag = item.tag }
            group.addView(
                row,
                LinearLayout.LayoutParams(
                    context.dp(DesignTokens.POINTS_DETAIL_WIDTH),
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }
    }

    private data class RowItem(val positive: Boolean, val title: String, val subtitle: String, val value: String, val tag: String)

    private fun buildDailyRows(snap: PointsSnapshot): List<RowItem> {
        val list = mutableListOf<RowItem>()
        if (snap.dailyEarned != null && snap.dailyUnearned != null && !snap.dailyStatsFailed) {
            list.add(RowItem(true, "今日已获积分", "日统计累计入账", "+${snap.dailyEarned}", "points_daily_earned_row"))
            list.add(RowItem(true, "今日待获积分", "完成任务可再获得", "${snap.dailyUnearned}", "points_daily_unearned_row"))
        } else {
            list.add(RowItem(true, "今日已获积分", "日统计加载失败", "—", "points_daily_earned_fallback_row"))
            list.add(RowItem(true, "今日待获积分", "日统计加载失败", "—", "points_daily_unearned_fallback_row"))
        }
        if (!snap.cumulateIntegralText.isNullOrBlank() && snap.balanceLoaded && !snap.balanceFailed) {
            list.add(RowItem(true, "累计积分", "账户历史累计口径", snap.cumulateIntegralText, "points_cumulate_row"))
        }
        return list
    }

    private fun buildDailyNote(snap: PointsSnapshot): String {
        val base = "注：明细为今日积分日统计口径（非逐笔流水），余额与签到以服务端为准。"
        return if (snap.dailyUnearned != null && !snap.dailyStatsFailed) {
            val est = PointsLogic.fallbackStatYuan(snap.dailyUnearned.toLong())
            "$base 今日待获积分按 1 元=400 积分估算约合 $est 元（仅估算，非承诺）。"
        } else base
    }

    private fun onPrimaryAction(model: CenterCardModel) {
        if (model.ctaText == "去登录") {
            onOpenLogin()
            return
        }
        val currentSnap = repository.snapshot
        if (currentSnap.signedToday == true || signingIn) return
        if (currentSnap.signedToday == null) {
            refresh(force = true)
            return
        }
        startManualSignIn()
    }

    fun refresh(force: Boolean = false) {
        val token = tokenProvider().trim()
        generation++
        val gen = generation
        if (token.isEmpty()) {
            repository.invalidateForLogout()
            renderContent()
            return
        }
        renderContent()
        scope.launch {
            try {
                repository.refresh(includeDailyStats = true)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (!disposed && gen == generation) {
                    repository.markActionError("积分数据刷新异常，请稍后重试")
                }
            }
            if (disposed || gen != generation) return@launch
            renderContent()
        }
    }

    /** 手动签到：预查 isCaptcha → 需要滑块则走 CaptchaDialog（取消返回不报错），否则直接活动查询+签到。 */
    fun startManualSignIn() {
        if (signingIn || captchaOpen || disposed) return
        if (tokenProvider().isBlank()) {
            onOpenLogin()
            return
        }
        val gen = ++generation
        val startToken = tokenProvider().trim()
        signingIn = true
        repository.clearActionError()
        renderContent()
        scope.launch {
            try {
                val captcha = repository.isCaptchaRequired()
                if (!PointsLogic.shouldAcceptResult(disposed, gen, generation, startToken, tokenProvider())) {
                    signingIn = false
                    if (!disposed) renderContent()
                    return@launch
                }
                if (captcha.ok && captcha.value == true) {
                    openCaptchaForSignIn(startToken, gen)
                    return@launch
                }
                val activity = repository.ensureActivityId()
                if (!PointsLogic.shouldAcceptResult(disposed, gen, generation, startToken, tokenProvider())) {
                    signingIn = false
                    if (!disposed) renderContent()
                    return@launch
                }
                if (!activity.ok || activity.value == null) {
                    finishSignInFailure(activity.msg.ifBlank { "签到活动加载失败" })
                    return@launch
                }
                val result = repository.performSignInActivity(activity.value)
                if (!PointsLogic.shouldAcceptResult(disposed, gen, generation, startToken, tokenProvider())) {
                    signingIn = false
                    if (!disposed) renderContent()
                    return@launch
                }
                if (result.ok) {
                    finishSignInSuccess(result.value?.totalDays.orEmpty(), gen)
                } else {
                    finishSignInFailure(result.msg.ifBlank { "签到未成功，请稍后重试" }, result.code, result.msg)
                }
            } catch (e: CancellationException) {
                signingIn = false
                throw e
            } catch (_: Exception) {
                finishSignInFailure("签到请求异常，请稍后重试")
            }
        }
    }

    private fun openCaptchaForSignIn(startToken: String, gen: Int) {
        captchaOpen = true
        CaptchaDialog.show(context) { param ->
            captchaOpen = false
            if (param.isNullOrBlank()) {
                signingIn = false
                if (!disposed) renderContent()
                return@show
            }
            if (disposed || gen != generation || tokenProvider().trim() != startToken) {
                signingIn = false
                if (!disposed) renderContent()
                return@show
            }
            scope.launch {
                try {
                    val activity = repository.ensureActivityId()
                    if (!PointsLogic.shouldAcceptResult(disposed, gen, generation, startToken, tokenProvider())) {
                        signingIn = false
                        if (!disposed) renderContent()
                        return@launch
                    }
                    if (!activity.ok || activity.value == null) {
                        finishSignInFailure(activity.msg.ifBlank { "签到活动加载失败" })
                        return@launch
                    }
                    val result = repository.performSignInActivity(activity.value)
                    if (!PointsLogic.shouldAcceptResult(disposed, gen, generation, startToken, tokenProvider())) {
                        signingIn = false
                        if (!disposed) renderContent()
                        return@launch
                    }
                    if (result.ok) {
                        finishSignInSuccess(result.value?.totalDays.orEmpty(), gen)
                    } else {
                        finishSignInFailure(result.msg.ifBlank { "签到未成功，请稍后重试" }, result.code, result.msg)
                    }
                } catch (e: CancellationException) {
                    signingIn = false
                    throw e
                } catch (e: Exception) {
                    signingIn = false
                    if (!disposed) {
                        finishSignInFailure("签到请求异常，请稍后重试")
                    }
                }
            }
        }
    }

    private suspend fun finishSignInSuccess(totalDays: String, gen: Int) {
        repository.applySignInSuccessLocal(totalDays)
        signingIn = false
        if (!disposed && gen == generation) renderContent()
        try {
            repository.refresh(includeDailyStats = true)
        } catch (_: Exception) {
            // 本地已确认签到成功，余额刷新失败只保留降级展示，不回滚已签状态
        }
        if (!disposed && gen == generation) renderContent()
    }

    private fun finishSignInFailure(msg: String, code: Int? = null, rawMsg: String = msg) {
        signingIn = false
        if (disposed) return
        repository.markActionError(msg, verifyRequired = PointsLogic.isVerificationRequiredError(code, rawMsg))
        renderContent()
    }
}
