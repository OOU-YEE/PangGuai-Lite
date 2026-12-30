package com.lite.shower.debug

import android.content.Context
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.widget.TextViewCompat
import com.lite.shower.data.CouponFetchResult
import com.lite.shower.data.CouponItem
import com.lite.shower.data.CouponPolicy
import com.lite.shower.ui.components.AppDialogs
import com.lite.shower.ui.components.ControlBarView
import com.lite.shower.ui.components.CouponRowView
import com.lite.shower.ui.components.CouponTileSpec
import com.lite.shower.ui.components.CouponWidgets
import com.lite.shower.ui.components.D2DialogSpec
import com.lite.shower.ui.components.D4DialogSpec
import com.lite.shower.ui.components.ModalController
import com.lite.shower.ui.components.PageHeaders
import com.lite.shower.ui.components.PointsDeductMode
import com.lite.shower.ui.components.PointsDeductSpec
import com.lite.shower.ui.components.StatusTone
import com.lite.shower.ui.components.StatusWidgets
import com.lite.shower.ui.components.ThemeCards
import com.lite.shower.ui.components.UiButtons
import com.lite.shower.ui.components.UiBtnView
import com.lite.shower.ui.components.UiCards
import com.lite.shower.ui.screens.CouponLogic
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.InkDarkPalette
import com.lite.shower.ui.theme.ThemeManager
import com.lite.shower.ui.theme.ThemePalette
import com.lite.shower.ui.theme.WarmStonePalette
import com.lite.shower.ui.theme.bindPalette
import com.lite.shower.ui.theme.dp

/**
 * Phase 1B 三处样板壳（仅 debug source set；全部为显式「样例数据」，不接网络、不写 Token、不做自动定时跳转）。
 * 页面颜色只从 ThemeManager.current 读取，换肤只替换 Palette。
 */
object SampleScreens {

    const val DEMO_SN = "869108060000001"
    const val DEMO_SKU = "SKU_10023"
    const val DEMO_LAT = 31.23042
    const val DEMO_LNG = 121.47370

    fun text(
        ctx: Context,
        value: CharSequence,
        sp: Float,
        bold: Boolean = false,
        lineHeightDp: Float = sp + 7f,
        colorSlot: (ThemePalette) -> Int
    ): AppCompatTextView = AppCompatTextView(ctx).apply {
        text = value
        textSize = sp
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        includeFontPadding = false
        TextViewCompat.setLineHeight(this, ctx.dp(lineHeightDp * resources.configuration.fontScale))
        bindPalette { p -> setTextColor(colorSlot(p)) }
    }

    fun vlp(ctx: Context, topMarginDp: Int = 0, width: Int = LinearLayout.LayoutParams.MATCH_PARENT): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(width, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = ctx.dp(topMarginDp)
        }

    /** 画廊/样板通用的换肤按钮（固定文案便于 uiautomator 按文字定位，不盲坐标）。 */
    fun themeSwitchRow(ctx: Context): LinearLayout {
        val row = LinearLayout(ctx).apply {
            orientation = if (ctx.resources.configuration.fontScale > 1f) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        }
        val btnWarm = UiButtons.secondary(ctx, "切到浅色暖石") { ThemeManager.apply(WarmStonePalette) }
        val btnInk = UiButtons.primary(ctx, "切到暗色墨玉") { ThemeManager.apply(InkDarkPalette) }
        if (ctx.resources.configuration.fontScale > 1f) {
            row.addView(btnWarm, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            row.addView(btnInk, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = ctx.dp(8) })
        } else {
            row.addView(btnWarm, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = ctx.dp(10) })
            row.addView(btnInk, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        return row
    }

    private fun dockContainer(ctx: Context, bar: ControlBarView): FrameLayout {
        val holder = FrameLayout(ctx).apply {
            tag = "dock_layer"
            bindPalette { p -> setBackgroundColor(p.pageBg) }
        }
        holder.addView(bar, FrameLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        return holder
    }

    /**
     * 1. 首页样板：01 常规态与 09 首启态（隐藏 Dock，BrandMark 72 + 扫码主按钮）。
     */
    class HomeSampleView(context: Context) : FrameLayout(context) {
        private val screenHolder: FrameLayout = FrameLayout(context)
        private val dockHolder: FrameLayout
        val barView: ControlBarView = ControlBarView(context)
        var isFirstLaunch: Boolean = false
            private set

        init {
            bindPalette { p -> setBackgroundColor(p.pageBg) }
            addView(screenHolder, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            dockHolder = dockContainer(context, barView)
            addView(dockHolder, LayoutParams(LayoutParams.MATCH_PARENT, context.dp(DesignTokens.DOCK_DESIGN_HEIGHT)).apply {
                gravity = Gravity.BOTTOM
            })
            barView.onSwitchDevice = { renderHome(!isFirstLaunch) }
            renderHome(false)
        }

        fun renderHome(first: Boolean) {
            isFirstLaunch = first
            screenHolder.removeAllViews()
            val ctx = context
            val top = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
            val header = PageHeaders.home(ctx, "未登录") { renderHome(!isFirstLaunch) }
            header.contentDescription = "HomeTopBar"
            top.addView(header, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, ctx.dp(DesignTokens.HEIGHT_HEADER)))

            if (!first) {
                val body = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    val px = ctx.dp(DesignTokens.SPACING_PAGE_X)
                    setPadding(px, ctx.dp(16), px, ctx.dp(120))
                }
                val deviceCard = UiCards.card(ctx)
                deviceCard.tag = "home_device_card"
                val topLine = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                topLine.addView(
                    text(ctx, "当前默认设备 · 样例数据", DesignTokens.TEXT_SIZE_CAPTION, lineHeightDp = 20f, colorSlot = { p -> p.textBody }),
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                )
                topLine.addView(StatusWidgets.pill(ctx, StatusTone.SAGE, "待机 · 可启动"))
                deviceCard.addView(topLine)
                deviceCard.addView(
                    text(ctx, "宿舍淋浴 01", DesignTokens.SAMPLE_HOME_DEVICE_NAME_TEXT_SIZE, bold = true, lineHeightDp = DesignTokens.SAMPLE_HOME_DEVICE_NAME_LINE_HEIGHT, colorSlot = { p -> p.textPrimary }),
                    vlp(ctx, 12)
                )
                deviceCard.addView(
                    text(ctx, "1号淋浴出水口 · 支付宝免密", DesignTokens.SAMPLE_HOME_SUBTITLE_TEXT_SIZE, lineHeightDp = DesignTokens.SAMPLE_HOME_SUBTITLE_LINE_HEIGHT, colorSlot = { p -> p.textBody }),
                    vlp(ctx, 8)
                )
                val divider = View(ctx).apply { bindPalette { p -> setBackgroundColor(p.border) } }
                deviceCard.addView(divider, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ctx.dp(1)).apply { topMargin = ctx.dp(14) })
                val bottomLine = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
                bottomLine.addView(text(ctx, "设备编号 ···00001", DesignTokens.TEXT_SIZE_CAPTION, colorSlot = { p -> p.textBody }), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { topMargin = ctx.dp(10) })
                bottomLine.addView(text(ctx, "启动前自动完成检查", DesignTokens.TEXT_SIZE_CAPTION, colorSlot = { p -> p.textBody }), LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = ctx.dp(10) })
                deviceCard.addView(bottomLine)
                body.addView(deviceCard)
                body.addView(
                    UiCards.textCard(ctx, "一键启动，自动检查", "点击「开始热水」后，自动检测设备与定位状态，确认弹窗核对无误即可出水。按实际用水由支付宝免密结算。"),
                    vlp(ctx, DesignTokens.SAMPLE_HOME_CARD_GAP)
                )
                val tileModel = CouponLogic.tileModel(
                    loggedIn = true,
                    loading = false,
                    result = CouponFetchResult.Success(FakeCouponData.sampleGroups())
                )
                val couponTile = CouponWidgets.tile(
                    ctx,
                    CouponTileSpec(
                        state = tileModel.state,
                        numberText = tileModel.numberText,
                        subText = tileModel.subText,
                        linkText = tileModel.linkText,
                        onClick = {}
                    )
                ).apply { tag = "sample_home_coupon_tile" }
                body.addView(
                    couponTile,
                    LinearLayout.LayoutParams(ctx.dp(DesignTokens.HOME_TILE_WIDTH), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = ctx.dp(DesignTokens.HOME_TILE_GAP)
                    }
                )
                body.addView(
                    text(ctx, "异常重进未识别设备时，可在设备管理中重新识别", DesignTokens.TEXT_SIZE_CAPTION, colorSlot = { p -> p.textMuted }).apply { gravity = Gravity.CENTER },
                    vlp(ctx, 16)
                )
                body.addView(themeSwitchRow(ctx), vlp(ctx, 16))
                body.addView(UiButtons.secondary(ctx, "演示切换到 09 首启态") { renderHome(true) }, vlp(ctx, 10))
                top.addView(body)
                dockHolder.visibility = View.VISIBLE
                barView.setIdleState(hasDevice = true, animate = false)
            } else {
                val body = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                    val px = ctx.dp(DesignTokens.SPACING_PAGE_X)
                    setPadding(px, ctx.dp(96), px, ctx.dp(32))
                }
                body.addView(ThemeCards.brandMark(ctx, DesignTokens.SIZE_BRAND_MARK_FIRST_LAUNCH))
                body.addView(
                    text(ctx, "先绑定一台淋浴设备", DesignTokens.SAMPLE_HOME_FIRST_TITLE_TEXT_SIZE, bold = true, lineHeightDp = DesignTokens.SAMPLE_HOME_FIRST_TITLE_LINE_HEIGHT, colorSlot = { p -> p.textPrimary }).apply { gravity = Gravity.CENTER },
                    vlp(ctx, 16)
                )
                body.addView(
                    text(ctx, "扫码识别机身设备后保存为默认设备\n以后打开 App 即可直接开启热水", DesignTokens.SAMPLE_HOME_FIRST_DESC_TEXT_SIZE, lineHeightDp = DesignTokens.SAMPLE_HOME_FIRST_DESC_LINE_HEIGHT, colorSlot = { p -> p.textBody }).apply { gravity = Gravity.CENTER },
                    vlp(ctx, 14)
                )
                val scanBtn = UiButtons.primary(ctx, "扫码添加设备") { renderHome(false) }
                scanBtn.tag = "first_launch_scan_btn"
                body.addView(scanBtn, vlp(ctx, 44))
                body.addView(
                    text(ctx, "也可在「设置 → 设备管理」手动输入编号添加", DesignTokens.TEXT_SIZE_CAPTION, colorSlot = { p -> p.textMuted }).apply { gravity = Gravity.CENTER },
                    vlp(ctx, 14)
                )
                body.addView(themeSwitchRow(ctx), vlp(ctx, 24))
                body.addView(UiButtons.secondary(ctx, "演示切回 01 常规主页") { renderHome(false) }, vlp(ctx, 10))
                top.addView(body)
                dockHolder.visibility = View.GONE
            }
            screenHolder.addView(top, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        }
    }

    /**
     * 2. 运行页样板：S04/S05 同一 Screen 只换 Palette。
     * 本地计时以打开时刻 SystemClock.elapsedRealtime() 为锚点真实累计；不出现金额、订单号、状态码或 SN 明细表。
     */
    class RunningSampleView(context: Context) : FrameLayout(context) {
        val timerBigView: AppCompatTextView
        val hintView: AppCompatTextView
        val contentScroll: android.widget.ScrollView
        val barView: ControlBarView
        val modal: ModalController = ModalController(context)
        private val rootFrame: FrameLayout = FrameLayout(context)
        private val handler = Handler(Looper.getMainLooper())
        private var anchorElapsedMs: Long = SystemClock.elapsedRealtime()
        val switchBtnRef: UiBtnView = UiButtons.secondary(context, if (ThemeManager.current.id == ThemeManager.INK_DARK_ID) "切到浅色暖石" else "切到暗色墨玉") {
            if (ThemeManager.current.id == ThemeManager.INK_DARK_ID) ThemeManager.apply(WarmStonePalette)
            else ThemeManager.apply(InkDarkPalette)
        }
        private val themeListener = ThemeManager.PaletteChangeListener { p ->
            switchBtnRef.text = if (p.id == ThemeManager.INK_DARK_ID) "切到浅色暖石" else "切到暗色墨玉"
        }
        private val tickRunnable = object : Runnable {
            override fun run() {
                val now = currentElapsedMs()
                val formatted = ControlBarView.formatElapsed(now)
                if (timerBigView.text.toString() != formatted) timerBigView.text = formatted
                barView.updateTimer(now)
                handler.postDelayed(this, 500L)
            }
        }

        fun currentElapsedMs(): Long = SystemClock.elapsedRealtime() - anchorElapsedMs

        init {
            bindPalette { p -> setBackgroundColor(p.pageBg) }
            val rootColumn = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            rootColumn.addView(PageHeaders.running(context, "淋浴进行中"), LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, context.dp(DesignTokens.HEIGHT_HEADER)))
            val inner = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
            }
            inner.addView(StatusWidgets.pill(context, StatusTone.SAGE, "正常出水"), vlp(context, 6, LinearLayout.LayoutParams.WRAP_CONTENT))
            switchBtnRef.textSize = DesignTokens.TEXT_SIZE_CAPTION
            switchBtnRef.contentDescription = "运行样板换肤按钮"
            val switchRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
                val px = context.dp(DesignTokens.SPACING_PAGE_X)
                setPadding(px, 0, px, 0)
            }
            switchRow.addView(switchBtnRef, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            inner.addView(switchRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = context.dp(6) })
            timerBigView = text(context, "00:00", DesignTokens.TEXT_SIZE_TIMER, bold = true, lineHeightDp = DesignTokens.SAMPLE_RUNNING_TIMER_LINE_HEIGHT, colorSlot = { p -> p.textPrimary }).apply {
                gravity = Gravity.CENTER
                typeface = Typeface.create("sans-serif", Typeface.BOLD)
            }
            inner.addView(timerBigView, vlp(context, 10))
            inner.addView(text(context, "已用水时长（本地计时）", DesignTokens.TEXT_SIZE_BODY, lineHeightDp = 20f, colorSlot = { p -> p.textMuted }).apply { gravity = Gravity.CENTER }, vlp(context, 4))
            inner.addView(text(context, "宿舍淋浴 01", DesignTokens.TEXT_SIZE_DEVICE_NAME, bold = true, lineHeightDp = 34f, colorSlot = { p -> p.textPrimary }).apply { gravity = Gravity.CENTER }, vlp(context, 20))
            inner.addView(text(context, "1号出水口", DesignTokens.SAMPLE_RUNNING_DEVICE_TEXT_SIZE, lineHeightDp = DesignTokens.SAMPLE_RUNNING_DEVICE_LINE_HEIGHT, colorSlot = { p -> p.textBody }).apply { gravity = Gravity.CENTER }, vlp(context, 4))
            val cardHolder = LinearLayout(context).apply {
                val px = context.dp(DesignTokens.SPACING_PAGE_X)
                setPadding(px, 0, px, 0)
                addView(
                    UiCards.textCard(context, "免密自动结算", "结束后按实际用水自动扣费，不预估当前费用。\n具体扣款明细以支付宝账单为准。"),
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                )
            }
            inner.addView(cardHolder, vlp(context, 24))
            hintView = text(context, "远程结束未响应时，请长按设备机身的结束键", DesignTokens.TEXT_SIZE_CAPTION, lineHeightDp = 18f, colorSlot = { p -> p.textMuted }).apply { gravity = Gravity.CENTER; maxLines = 3 }
            contentScroll = android.widget.ScrollView(context).apply { isFillViewport = true; addView(inner) }

            rootColumn.addView(contentScroll, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
            barView = ControlBarView(context)
            barView.showRunning(0L, animate = false)
            barView.onEndClick = { showD4() }
            val hintBand = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                bindPalette { p -> setBackgroundColor(p.pageBg) }
                addView(hintView, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    marginStart = context.dp(DesignTokens.SPACING_PAGE_X); marginEnd = context.dp(DesignTokens.SPACING_PAGE_X)
                })
            }
            
            hintBand.setPadding(0, context.dp(6), 0, context.dp(4))
            rootColumn.addView(hintBand, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            val dockHolder = dockContainer(context, barView).apply {
                bindPalette { p -> setBackgroundColor(p.pageBg) }
            }
            rootColumn.addView(dockHolder, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, context.dp(DesignTokens.DOCK_DESIGN_HEIGHT)))
            rootFrame.addView(rootColumn, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            addView(rootFrame, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            ThemeManager.addOnPaletteChangedListener(themeListener)
        }

        private fun showD4() {
            val spec = D4DialogSpec(
                fullSn = DEMO_SN,
                deviceName = "宿舍淋浴 01（样例数据）",
                outletText = "1号淋浴出水口",
                skuId = DEMO_SKU,
                onConfirm = { modal.dismissOverlay(notifyCallback = false) },
                onCancel = { modal.dismissOverlay(notifyCallback = false) }
            )
            val shell = AppDialogs.buildD4Shell(context, spec) { modal.dismissOverlay(notifyCallback = false) }
            modal.showInOverlay(rootFrame, 1, shell, cancelableOutside = false, kind = "d4", onCancel = null)
        }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            anchorElapsedMs = SystemClock.elapsedRealtime()
            handler.post(tickRunnable)
        }

        override fun onDetachedFromWindow() {
            handler.removeCallbacks(tickRunnable)
            ThemeManager.removeOnPaletteChangedListener(themeListener)
            modal.dismissAll(notifyCallback = false)
            super.onDetachedFromWindow()
        }
    }

    /**
     * 3. D2 样板：Transition 合并轨道背景上弹 D2。
     * 图层顺序：[0] 过渡背景 Screen -> [1] Overlay（ModalController 插入）-> [2] ControlBarHost。
     */
    class D2SampleView(context: Context) : FrameLayout(context) {
        val rootFrame: FrameLayout = FrameLayout(context)
        val barView: ControlBarView = ControlBarView(context)
        val modal: ModalController = ModalController(context)
        private val bgScreen: LinearLayout = LinearLayout(context)
        var pointsSpec: PointsDeductSpec? = null
        private var sampleCouponItems: List<CouponItem> = emptyList()
        private var sampleSelectedCoupon: CouponItem? = null
        private var sampleCouponRow: CouponRowView? = null
        val deductEnabledForSample: Boolean
            get() = pointsSpec != null && pointsSpec?.mode != PointsDeductMode.HIDDEN
        private var timerAnchorMs: Long = SystemClock.elapsedRealtime()
        private val handler = Handler(Looper.getMainLooper())
        private val tickRunnable = object : Runnable {
            override fun run() {
                barView.updateTimer(SystemClock.elapsedRealtime() - timerAnchorMs)
                handler.postDelayed(this, 500L)
            }
        }

        init {
            bgScreen.orientation = LinearLayout.VERTICAL
            bgScreen.bindPalette { p -> bgScreen.setBackgroundColor(p.pageBg) }
            bgScreen.addView(PageHeaders.running(context, "正在启动"), LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, context.dp(DesignTokens.HEIGHT_HEADER)))
            val center = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                val px = context.dp(DesignTokens.SPACING_PAGE_X)
                setPadding(px, context.dp(20), px, context.dp(120))
            }
            center.addView(StatusWidgets.pill(context, StatusTone.SAGE, "检查已通过"), vlp(context, 0, LinearLayout.LayoutParams.WRAP_CONTENT))
            center.addView(text(context, "宿舍淋浴 01 · 1号出水口", DesignTokens.TEXT_SIZE_BODY, colorSlot = { p -> p.textBody }).apply { gravity = Gravity.CENTER }, vlp(context, 20))
            center.addView(
                StatusWidgets.steps(context, listOf("检查设备", "现场定位", "出水确认"), activeIndex = 2, completedCount = 2),
                vlp(context, 24)
            )
            center.addView(UiButtons.secondary(context, "演示：推进到运行计时") {
                timerAnchorMs = SystemClock.elapsedRealtime()
                barView.showRunning(0L, animate = true)
                handler.removeCallbacks(tickRunnable)
                handler.post(tickRunnable)
            }, vlp(context, 24))
            center.addView(UiButtons.secondary(context, "演示：切到过渡阶段文案") {
                handler.removeCallbacks(tickRunnable)
                barView.showTransition("等待出水确认", animate = true)
            }, vlp(context, 10))
            center.addView(UiButtons.secondary(context, "重新打开 D2 弹窗") { showD2() }, vlp(context, 10))
            center.addView(themeSwitchRow(context), vlp(context, 18))
            bgScreen.addView(center, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))

            rootFrame.addView(bgScreen, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            rootFrame.addView(dockContainer(context, barView), LayoutParams(LayoutParams.MATCH_PARENT, context.dp(DesignTokens.DOCK_DESIGN_HEIGHT)).apply { gravity = Gravity.BOTTOM })
            barView.showTransition("检查通过 · 待确认出水口", animate = false)
            barView.onEndClick = {
                if (modal.activeKind != "d4") showD4()
            }
            addView(rootFrame, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        }

        fun showD2() {
            val spec = D2DialogSpec(
                fullSn = DEMO_SN,
                deviceName = "宿舍淋浴 01（样例数据）",
                outletText = "1号淋浴出水口",
                skuId = DEMO_SKU,
                latitude = DEMO_LAT,
                longitude = DEMO_LNG,
                referencePriceText = "样例参考价 ¥1.00/次",
                pointsSpec = pointsSpec,
                onConfirm = {
                    modal.dismissOverlay(notifyCallback = false)
                    timerAnchorMs = SystemClock.elapsedRealtime()
                    barView.showRunning(0L, animate = true)
                },
                onCancel = {
                    modal.dismissOverlay(notifyCallback = false)
                    barView.setIdleState(hasDevice = true, animate = true)
                }
            )
            val shell = AppDialogs.buildD2Shell(context, spec) {
                modal.dismissOverlay(notifyCallback = false)
                barView.setIdleState(hasDevice = true, animate = true)
            }
            sampleCouponItems = CouponPolicy.availableItems(FakeCouponData.sampleGroups())
            sampleSelectedCoupon = null
            val couponRow = CouponWidgets.row(
                context,
                CouponLogic.d2RowSpec(
                    fetched = true,
                    items = sampleCouponItems,
                    selected = null,
                    onClick = { openSampleCouponSelector() }
                )
            ).apply { tag = "sample_d2_coupon_row" }
            shell.addSlotView(couponRow, DesignTokens.MODAL_ITEM_SPACING)
            sampleCouponRow = couponRow
            modal.showInOverlay(rootFrame, 1, shell, cancelableOutside = false, kind = "d2", onCancel = null)
        }

        private fun bindSampleCouponRow() {
            val row = sampleCouponRow ?: return
            row.bindSpec(
                CouponLogic.d2RowSpec(
                    fetched = true,
                    items = sampleCouponItems,
                    selected = sampleSelectedCoupon,
                    onClick = { openSampleCouponSelector() }
                )
            )
        }

        private fun openSampleCouponSelector() {
            if (modal.activeKind == "d2_selector") return
            val spec = CouponLogic.selectorSpec(sampleCouponItems, sampleSelectedCoupon)
            val shell = CouponWidgets.selector(
                context,
                spec,
                onCancel = { if (modal.activeKind == "d2_selector") modal.popOverlay() },
                onConfirm = { chosenIndex ->
                    sampleSelectedCoupon = chosenIndex?.let { sampleCouponItems.getOrNull(it) }
                    bindSampleCouponRow()
                    if (modal.activeKind == "d2_selector") modal.popOverlay()
                }
            )
            modal.pushOverlay(rootFrame, shell, cancelableOutside = false, kind = "d2_selector", onCancel = null)
        }

        fun showD4() {
            val spec = D4DialogSpec(
                fullSn = DEMO_SN,
                deviceName = "宿舍淋浴 01（样例数据）",
                outletText = "1号淋浴出水口",
                skuId = DEMO_SKU,
                supportAppUserFinish = false,
                onConfirm = { modal.dismissOverlay(notifyCallback = false) },
                onCancel = { modal.dismissOverlay(notifyCallback = false) }
            )
            val shell = AppDialogs.buildD4Shell(context, spec) { modal.dismissOverlay(notifyCallback = false) }
            modal.showInOverlay(rootFrame, 1, shell, cancelableOutside = false, kind = "d4", onCancel = null)
        }

        fun autoOpenInitialD2() {
            post { if (!modal.isShowing()) showD2() }
        }

        override fun onDetachedFromWindow() {
            handler.removeCallbacks(tickRunnable)
            modal.dismissAll(notifyCallback = false)
            super.onDetachedFromWindow()
        }
    }
}
