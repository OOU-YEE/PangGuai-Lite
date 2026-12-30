package com.lite.shower.debug

import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.core.widget.TextViewCompat
import com.lite.shower.data.CouponFetchResult
import com.lite.shower.data.CouponPolicy
import com.lite.shower.ui.components.AppDialogs
import com.lite.shower.ui.components.BackButtonView
import com.lite.shower.ui.components.BasicIconType
import com.lite.shower.ui.components.CouponItemMode
import com.lite.shower.ui.components.CouponItemView
import com.lite.shower.ui.components.CouponRadioView
import com.lite.shower.ui.components.CouponRowView
import com.lite.shower.ui.components.CouponTileSpec
import com.lite.shower.ui.components.CouponTileView
import com.lite.shower.ui.components.CouponWidgets
import com.lite.shower.ui.components.BtnState
import com.lite.shower.ui.components.BtnCapsuleType
import com.lite.shower.ui.components.UiBtnCapsuleView
import com.lite.shower.ui.components.CircleIconView
import com.lite.shower.ui.components.PointsCardView
import com.lite.shower.ui.components.PointsDeductMode
import com.lite.shower.ui.components.PointsDeductRowView
import com.lite.shower.ui.components.PointsDeductSpec
import com.lite.shower.ui.components.PointsDetailRowView
import com.lite.shower.ui.components.PointsWidgets
import com.lite.shower.ui.components.BtnType
import com.lite.shower.ui.components.ControlBarMode
import com.lite.shower.ui.components.ControlBarView
import com.lite.shower.ui.components.D2DialogSpec
import com.lite.shower.ui.components.D4DialogSpec
import com.lite.shower.ui.components.InfoRowView
import com.lite.shower.ui.components.ListRows
import com.lite.shower.ui.components.ModalController
import com.lite.shower.ui.components.ModalShellView
import com.lite.shower.ui.components.PageHeaders
import com.lite.shower.ui.components.RowIcons
import com.lite.shower.ui.components.SettingsRowView
import com.lite.shower.ui.components.StatusTone
import com.lite.shower.ui.components.StatusWidgets
import com.lite.shower.ui.components.ThemeCards
import com.lite.shower.ui.components.ThemePreviewCard
import com.lite.shower.ui.components.UiBtnSmallView
import com.lite.shower.ui.components.UiBtnView
import com.lite.shower.ui.components.UiButtons
import com.lite.shower.ui.components.UiSwitchView
import com.lite.shower.ui.components.SwitchState
import com.lite.shower.ui.components.UiCardView
import com.lite.shower.ui.components.UiCards
import com.lite.shower.ui.components.UiInputView
import com.lite.shower.ui.components.UiInputs
import com.lite.shower.ui.components.UiNoticeBlockView
import com.lite.shower.ui.screens.CouponLogic
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.InkDarkPalette
import com.lite.shower.ui.theme.ThemeManager
import com.lite.shower.ui.theme.ThemePalette
import com.lite.shower.ui.theme.WarmStonePalette
import com.lite.shower.ui.theme.bindPalette
import com.lite.shower.ui.theme.dp

/**
 * Phase 1A + 1B 组件自检画廊与三处样板壳（仅 debug source set，不替换线上 MainActivity 入口）。
 * adb 示例：
 *   am start -n com.lite.shower/.debug.ComponentPreviewActivity -e palette warm_stone -e section all
 *   am start -n com.lite.shower/.debug.ComponentPreviewActivity -e palette warm_stone -e sample home|running|d2
 */
class ComponentPreviewActivity : AppCompatActivity() {
    private val logTag = "Phase1ACheck"
    private val logTag1B = "Phase1BCheck"
    private val logTagPoints = "PointsCheck"
    private val logTagCoupon = "CouponCheck"
    private val couponTiles = mutableListOf<CouponTileView>()
    private val couponRows = mutableListOf<CouponRowView>()
    private val couponItems = mutableListOf<CouponItemView>()
    private var couponSelectorShell: ModalShellView? = null
    private var couponSelectorEchoShell: ModalShellView? = null
    private var couponSectionBox: LinearLayout? = null
    private var d2PointsDeductRequested: Boolean = false
    private val btnInstances = mutableListOf<UiBtnView>()
    private val demoExtraButtons = mutableListOf<AppCompatTextView>()
    private val smallBtnInstances = mutableListOf<UiBtnSmallView>()
    private val inputInstances = mutableListOf<UiInputView>()
    private val cardInstances = mutableListOf<UiCardView>()
    private val headerInstances = mutableListOf<View>()
    private var sectionHeaderInstance: TextView? = null
    private var backButtonInstance: BackButtonView? = null
    private var settingsButtonInstance: View? = null
    private var paletteLabelView: TextView? = null
    private var focusInput: UiInputView? = null

    private val controlBars = mutableListOf<ControlBarView>()
    private val probeExtraControls = mutableListOf<ControlBarView>()
    private val modalShells = mutableListOf<ModalShellView>()
    private val infoRows = mutableListOf<InfoRowView>()
    private val settingsRows = mutableListOf<SettingsRowView>()
    private val themeCards = mutableListOf<ThemePreviewCard>()
    private val statusPills = mutableListOf<com.lite.shower.ui.components.StatusPillView>()
    private val noteBlocksForFontScale = mutableListOf<TextView>()
    private var themeCardSyncListener: ThemeManager.PaletteChangeListener? = null
    private val compactPills = mutableListOf<com.lite.shower.ui.components.StatusPillView>()
    private val defaultPillsForCompare = mutableListOf<com.lite.shower.ui.components.StatusPillView>()
    private val capsuleBtns = mutableListOf<UiBtnCapsuleView>()
    private val circleIcons = mutableListOf<CircleIconView>()
    private val pointsCards = mutableListOf<PointsCardView>()
    private val detailRows = mutableListOf<PointsDetailRowView>()
    private val deductRows = mutableListOf<PointsDeductRowView>()
    private val switches = mutableListOf<UiSwitchView>()
    private var accentDefaultProbe: com.lite.shower.ui.components.AccentNoteBlockView? = null
    private var d2WithPointsShell: ModalShellView? = null
    private var d2NullPointsShell: ModalShellView? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private var runningSampleRef: SampleScreens.RunningSampleView? = null
    private var d2SampleRef: SampleScreens.D2SampleView? = null
    private var homeSampleRef: SampleScreens.HomeSampleView? = null

    private val systemBarListener = ThemeManager.PaletteChangeListener { p ->
        ThemeManager.applySystemBars(this, p)
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(p.pageBg))
        paletteLabelView?.text = "当前 Palette：${p.displayName}（${p.id}）"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val initialPalette = when (intent.getStringExtra("palette")) {
            ThemeManager.INK_DARK_ID -> InkDarkPalette
            else -> WarmStonePalette
        }
        ThemeManager.apply(initialPalette)
        ThemeManager.addOnPaletteChangedListener(systemBarListener)
        ThemeManager.applySystemBars(this, initialPalette)
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(initialPalette.pageBg))
        val sample = intent.getStringExtra("sample")
        if (!sample.isNullOrBlank()) renderSample(sample) else renderContent(intent.getStringExtra("section") ?: "all")
    }

    override fun onDestroy() {
        super.onDestroy()
        ThemeManager.removeOnPaletteChangedListener(systemBarListener)
        themeCardSyncListener?.let { ThemeManager.removeOnPaletteChangedListener(it) }
    }

    private fun renderSample(sample: String) {
        controlBars.clear()
        probeExtraControls.clear()
        runningSampleRef = null
        d2SampleRef = null
        homeSampleRef = null
        val holder = FrameLayout(this)
        when (sample) {
            "home", "home_first" -> {
                val v = SampleScreens.HomeSampleView(this)
                homeSampleRef = v
                controlBars.add(v.barView)
                holder.addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                setContentView(holder)
                if (sample == "home_first") v.renderHome(true)
                holder.postDelayed({ runSampleSelfChecks(sample) }, 500)
            }
            "running" -> {
                val v = SampleScreens.RunningSampleView(this)
                runningSampleRef = v
                controlBars.add(v.barView)
                holder.addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                setContentView(holder)
                holder.postDelayed({ runSampleSelfChecks(sample) }, 600)
            }
            "d2" -> {
                val v = SampleScreens.D2SampleView(this)
                d2SampleRef = v
                // debug 自检：记录命令行 --ez 请求的积分开关，供 runSampleSelfChecks 校验是否真正注入
                d2PointsDeductRequested = intent.getBooleanExtra("pointsDeduct", false)
                if (d2PointsDeductRequested) {
                    v.pointsSpec = PointsDeductSpec(
                        mode = PointsDeductMode.DEFAULT_OFF,
                        integralTotalText = "1,280",
                        integralAmountText = "12.80",
                        onToggleRequest = { target ->
                            Log.i(logTagPoints, "D2_DEDUCT_TOGGLE_REQUEST target=$target")
                        }
                    )
                }
                controlBars.add(v.barView)
                holder.addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                setContentView(holder)
                v.autoOpenInitialD2()
                v.rootFrame.postDelayed({ runSampleSelfChecks(sample) }, 600)
            }
            else -> renderContent("all")
        }
    }

    private fun runSampleSelfChecks(sample: String) {
        val density = resources.displayMetrics.density
        fun pxToDp(px: Float): Int = (px / density + 0.5f).toInt()
        val checks = mutableListOf<String>()
        var allPass = true
        fun check(name: String, pass: Boolean, detail: String) {
            if (!pass) allPass = false
            checks.add("$name=${if (pass) "PASS" else "FAIL"}($detail)")
        }
        val fontScale = resources.configuration.fontScale
        when (sample) {
            "home", "home_first" -> {
                val h = homeSampleRef
                val texts = allTextIn(h)
                check("home_sample_present", h != null, "isFirstLaunch=${h?.isFirstLaunch}")
                if (sample == "home_first" || h?.isFirstLaunch == true) {
                    val dockLayer = h?.let { findByTag(it, "dock_layer") }
                    check("home_first_dock_hidden", dockLayer?.visibility == View.GONE, "dockVisibility=${dockLayer?.visibility}")
                    check("home_first_has_brand72_and_cta", texts.any { it.contains("扫码添加设备") } && texts.any { it.contains("先绑定一台淋浴设备") }, "09文案齐")
                } else {
                    check("home_idle_bar_present", h != null && h.barView.mode == ControlBarMode.IDLE && h.barView.visibility == View.VISIBLE, "mode=${h?.barView?.mode}")
                    check("home_device_card_present", h?.let { findByTag(it, "home_device_card") } != null, "设备信息卡在")
                    val couponTile = h?.let { findByTag(it, "sample_home_coupon_tile") }
                    check("home_coupon_tile_present", couponTile != null && pxToDp(couponTile.width.toFloat()) == DesignTokens.HOME_TILE_WIDTH, "w=${couponTile?.width?.let { pxToDp(it.toFloat()) }}dp")
                }
                val ellipsized = allTextViews(h).filter { ellipsized(it) }.map { it.text.toString() }
                check("sample_no_ellipsis", ellipsized.isEmpty(), "fontScale=$fontScale,ellipsized=${ellipsized.size}${ellipsized.joinToString("/")}")
            }
            "running" -> {
                val r = runningSampleRef
                val joined = allTextIn(r).joinToString("\n")
                check("running_timer_anchor_live", r != null && r.currentElapsedMs() >= 300L, "elapsedMs=${r?.currentElapsedMs()}")
                val forbidden = listOf("订单号", "orderNo", "status", "日志", "￥")
                check("running_no_forbidden_fields", forbidden.none { joined.contains(it) }, "forbiddenHits=${forbidden.filter { joined.contains(it) }}")
                check("running_bar_running_end_clickable", r != null && r.barView.mode == ControlBarMode.RUNNING && r.barView.endButtonView.isEnabled && r.barView.endButtonView.isClickable, "mode=${r?.barView?.mode}")
                val pillViews = allTextViews(r).filter { it.text.toString() == "正常出水" }
                val overlap = if (r != null) pillViews.any { tv -> val rA = android.graphics.Rect().also { tv.getHitRect(it) }; val rB = android.graphics.Rect().also { r2 -> r.switchBtnRef.getHitRect(r2) }; android.graphics.Rect.intersects(rA, rB) } else false
                check("running_switch_btn_no_overlap", r != null && !overlap, "overlap=$overlap")
                val locS = IntArray(2); val locB = IntArray(2)
                r?.contentScroll?.getLocationOnScreen(locS); r?.barView?.getLocationOnScreen(locB)
                val scrollBottom = locS[1] + (r?.contentScroll?.height ?: 0)
                val barTop = locB[1]
                check("running_content_not_under_track", r != null && scrollBottom <= barTop + 2 && r.hintView.height <= r.contentScroll.height, "scrollBottom=$scrollBottom barTop=$barTop")
                val ellipsized = allTextViews(r).filter { ellipsized(it) }.map { it.text.toString() }
                check("sample_no_ellipsis", ellipsized.isEmpty(), "fontScale=$fontScale,ellipsized=${ellipsized.size}${ellipsized.joinToString("/")}")
            }
            "d2" -> {
                val d = d2SampleRef
                val shell = d?.modal?.shellView
                val requestedPoints = d2PointsDeductRequested
                val deductEnabled = d?.deductEnabledForSample == true
                val contextLine = "deductEnabledForSample=$deductEnabled,pointsSpec=${d?.pointsSpec != null},pointsDeductRequested=$requestedPoints"
                Log.i(logTag1B, "D2_SAMPLE_POINTS_CONTEXT $contextLine")
                Log.i(logTag, "D2_SAMPLE_POINTS_CONTEXT $contextLine")
                check(
                    "d2_points_deduct_requested_state",
                    !(requestedPoints && !deductEnabled),
                    contextLine + if (requestedPoints && !deductEnabled) " 请求开启积分但未注入" else ""
                )
                check("d2_overlay_showing", d != null && d.modal.isShowing() && shell != null, "activeKind=${d?.modal?.activeKind}")
                var pointsPresentExecuted = false
                var pointsIdxInSlots = -1
                if (d != null && shell != null && d.modal.overlayView != null) {
                    check("d2_shell_width_pad", shell.paddingLeft.let { pxToDp(it.toFloat()) } == 20, "pad=${shell.paddingLeft.let { pxToDp(it.toFloat()) }}dp,w=${shell.width.let { pxToDp(it.toFloat()) }}dp")
                    val joined = allTextIn(shell).joinToString("\n")
                    check("d2_contains_sn_sku_coord_method", joined.contains(SampleScreens.DEMO_SN) && joined.contains(SampleScreens.DEMO_SKU) && joined.contains("31.23042") && joined.contains("121.47370") && joined.contains("method=15") && joined.contains("非封顶价"), "完整SN+SKU+5位坐标+method=15+非封顶价")
                    val slotContainer = shell.slotContainer
                    for (i in 0 until slotContainer.childCount) {
                        if (slotContainer.getChildAt(i) is PointsDeductRowView) pointsIdxInSlots = i
                    }
                    if (deductEnabled) {
                        pointsPresentExecuted = true
                        check("d2_points_deduct_present", joined.contains("积分抵扣") && joined.contains("可用积分 1,280") && joined.contains("抵扣金额以结算为准"), "含抵扣行且不承诺具体抵扣金额")
                    }
                    val barIndex = findAncestorIndex(d.rootFrame, d.barView)
                    val overlayIndex = findAncestorIndex(d.rootFrame, d.modal.overlayView!!)
                    check("d2_overlay_below_track", overlayIndex in 0 until barIndex, "overlayIdx=$overlayIndex,trackIdx=$barIndex")
                    check("d2_end_button_clickable_above_overlay", d.barView.endButtonView.isEnabled && d.barView.endButtonView.isClickable, "endEnabled=${d.barView.endButtonView.isEnabled}")
                    val scrimBox = findByTag(d.modal.overlayView!!, "modal_scrim_box")
                    val ovH = scrimBox?.height ?: 0
                    val expectedMaxH = (d.rootFrame.height * (778f / 844f)).toInt() + density.toInt()
                    val scrimLoc = IntArray(2)
                    scrimBox?.getLocationInWindow(scrimLoc)
                    val barLoc = IntArray(2)
                    d.barView.getLocationInWindow(barLoc)
                    val scrimBottom = scrimLoc[1] + ovH
                    check("d2_overlay_778_uncover_track", ovH in 1..expectedMaxH && kotlin.math.abs(scrimBottom - barLoc[1]) <= dp(6), "overlayH=$ovH,scrimBottom=$scrimBottom,trackTop=${barLoc[1]}")
                    val couponRow = findByTag(shell, "sample_d2_coupon_row") as? CouponRowView
                    check("d2_coupon_row_present", couponRow != null, "sample_d2_coupon_row=${couponRow != null}")
                    if (couponRow != null) {
                        val couponIdx = slotContainer.indexOfChild(couponRow)
                        val pointsIdx = pointsIdxInSlots
                        val buttonsIdx = shell.childCount - 1
                        val slotIdx = shell.indexOfChild(slotContainer)
                        val orderPass = if (deductEnabled) {
                            pointsIdx in 0 until couponIdx && couponIdx < slotContainer.childCount
                        } else {
                            pointsIdx == -1 && couponIdx > 0 && couponIdx < slotContainer.childCount
                        }
                        val pointsMissing = deductEnabled && (pointsIdx < 0 || !pointsPresentExecuted)
                        check(
                            "d2_coupon_row_below_points",
                            orderPass && couponIdx < slotContainer.childCount && slotIdx < buttonsIdx && !pointsMissing,
                            "pointsIdx=$pointsIdx,couponIdx=$couponIdx,slotCount=${slotContainer.childCount},slotIdx=$slotIdx,buttonsIdx=$buttonsIdx" + if (pointsMissing) " 请求开启积分但未注入" else ""
                        )
                        check(
                            "d2_coupon_row_texts",
                            couponRow.subtitleView.text.toString() == "2 张可用" &&
                                couponRow.hintView.text.toString() == "默认不使用 · 优惠金额以结算为准" &&
                                couponRow.linkView.text.toString() == "去选择 ›" && couponRow.isClickable,
                            "sub=${couponRow.subtitleView.text},hint=${couponRow.hintView.text},link=${couponRow.linkView.text}"
                        )
                    }
                }
                if (deductEnabled) {
                    val pointsInjected = pointsPresentExecuted && pointsIdxInSlots >= 0
                    check(
                        "d2_points_row_injected",
                        pointsInjected,
                        "pointsIdx=$pointsIdxInSlots,pointsPresentChecked=$pointsPresentExecuted" + if (!pointsInjected) " 请求开启积分但未注入" else ""
                    )
                }
                val ellipsized = allTextViews(d).filter { ellipsized(it) }.map { it.text.toString() }
                check("sample_no_ellipsis", ellipsized.isEmpty(), "fontScale=$fontScale,ellipsized=${ellipsized.size}${ellipsized.joinToString("/")}")
            }
        }
        val pendingLayout = when (sample) {
            "home", "home_first" -> allTextViews(homeSampleRef)
            "running" -> allTextViews(runningSampleRef)
            else -> emptyList()
        }.count { it.visibility == View.VISIBLE && it.width > 0 && it.layout == null }
        if (pendingLayout > 0) window.decorView.postDelayed({ runSampleSelfChecks(sample) }, 120)
        val line = "SAMPLE_SELF_CHECK=${if (allPass) "PASS" else "FAIL"} sample=$sample palette=${ThemeManager.current.id} :: ${checks.joinToString("; ")}"
        Log.i(logTag1B, line)
        Log.i(logTag, line)
    }

    private fun findFirstRadio(root: View?): CouponRadioView? {
        if (root == null) return null
        if (root is CouponRadioView) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                findFirstRadio(root.getChildAt(i))?.let { return it }
            }
        }
        return null
    }

    private fun findByTag(root: View, tagValue: Any): View? {
        if (root.tag == tagValue) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                findByTag(root.getChildAt(i), tagValue)?.let { return it }
            }
        }
        return null
    }

    private fun findAncestorIndex(root: ViewGroup, target: View): Int {
        var cur: View? = target
        while (cur != null && cur.parent !== root) cur = cur.parent as? View
        return if (cur != null) root.indexOfChild(cur) else -1
    }

    private fun allTextViews(root: View?): List<TextView> {
        val out = mutableListOf<TextView>()
        if (root == null) return out
        fun walk(v: View) {
            if (v is TextView) out.add(v)
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root)
        return out
    }

    private fun allTextIn(root: View?): List<String> = allTextViews(root).map { it.text.toString() }

    private fun renderContent(section: String) {
        btnInstances.clear()
        smallBtnInstances.clear()
        inputInstances.clear()
        cardInstances.clear()
        headerInstances.clear()
        controlBars.clear()
        probeExtraControls.clear()
        modalShells.clear()
        infoRows.clear()
        settingsRows.clear()
        themeCards.clear()
        statusPills.clear()
        noteBlocksForFontScale.clear()
        compactPills.clear()
        defaultPillsForCompare.clear()
        capsuleBtns.clear()
        circleIcons.clear()
        pointsCards.clear()
        detailRows.clear()
        deductRows.clear()
        switches.clear()
        couponTiles.clear()
        couponRows.clear()
        couponItems.clear()
        couponSelectorShell = null
        couponSelectorEchoShell = null
        couponSectionBox = null
        d2PointsDeductRequested = false
        accentDefaultProbe = null
        d2WithPointsShell = null
        d2NullPointsShell = null
        themeCardSyncListener?.let { ThemeManager.removeOnPaletteChangedListener(it) }
        themeCardSyncListener = null

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            bindPalette { p -> setBackgroundColor(p.pageBg) }
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(root)
        }
        setContentView(scroll)
        val padX = DesignTokens.SPACING_PAGE_X
        root.setPadding(dp(padX), dp(12), dp(padX), dp(24))

        root.addView(makeLabel("Phase 1A + 1B 组件自检画廊 · 纯 Palette 换肤", 15f, bold = true), lpTop(0))
        val label = makeLabel("当前 Palette：${ThemeManager.current.displayName}（${ThemeManager.current.id}）", 12f)
        paletteLabelView = label
        root.addView(label, lpTop(4))

        val switchRow = LinearLayout(this).apply { orientation = if (resources.configuration.fontScale > 1f) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL }
        val btnWarm = UiButtons.secondary(this, "切到浅色暖石") { ThemeManager.apply(WarmStonePalette) }
        val btnInk = UiButtons.primary(this, "切到暗色墨玉") { ThemeManager.apply(InkDarkPalette) }
        btnInstances.add(btnWarm)
        btnInstances.add(btnInk)
        if (resources.configuration.fontScale > 1f) {
            switchRow.addView(btnWarm, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            switchRow.addView(btnInk, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
        } else {
            switchRow.addView(btnWarm, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(10) })
            switchRow.addView(btnInk, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        root.addView(switchRow, lpTop(12))

        if (section == "overview" || section == "all") buildOverviewSection(root)
        if (section == "buttons" || section == "all") buildButtonsSection(root)
        if (section == "inputs" || section == "all") buildInputsSection(root)
        if (section == "business" || section == "all") buildBusinessSection(root)
        if (section == "points" || section == "all") buildPointsSection(root)
        if (section == "coupon" || section == "all") buildCouponSection(root)
        if (section == "home_tile") buildHomeTileSection(root)

        scroll.postDelayed({ runSelfChecks() }, 450)
        if (section == "home_tile") {
            themeCardSyncListener?.let { ThemeManager.removeOnPaletteChangedListener(it) }
            themeCardSyncListener = ThemeManager.PaletteChangeListener {
                scroll.postDelayed({ runSelfChecks() }, 250)
            }
            themeCardSyncListener?.let { ThemeManager.addOnPaletteChangedListener(it) }
        }
    }

    private val homeTileInstances = mutableListOf<com.lite.shower.ui.components.HomeTileView>()
    private var homeTileClickedCount = 0

    private fun buildHomeTileSection(root: LinearLayout) {
        homeTileInstances.clear()
        homeTileClickedCount = 0
        root.addView(makeLabel("Comp/HomeTile 组件自检（积分 + 使用记录）", 15f, bold = true), lpTop(8))
        root.addView(SampleScreens.themeSwitchRow(this), lpTop(10))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val t1 = com.lite.shower.ui.components.HomeTiles.create(this).setContent(
            iconType = BasicIconType.STAR,
            title = "我的积分",
            numberText = "128",
            subText = "≈0.32元",
            bottom = null,
            onTileClick = { homeTileClickedCount++ }
        ).setBottomPill(StatusTone.SAGE, "今日已签到")
        val t2 = com.lite.shower.ui.components.HomeTiles.create(this).setContent(
            iconType = BasicIconType.CLOCK,
            title = "使用记录",
            numberText = "12-26",
            subText = "近一年 3 笔",
            bottom = null,
            onTileClick = { homeTileClickedCount++ }
        ).setBottomLink("查看明细 ›")
        row.addView(t1, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(DesignTokens.HOME_TILE_GAP) })
        row.addView(t2, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(row, lpTop(10))
        homeTileInstances.add(t1)
        homeTileInstances.add(t2)

        addGroupTitle(root, "降级态示例（未登录 / 暂不可用 / 长文本 HUG）")
        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val t3 = com.lite.shower.ui.components.HomeTiles.create(this).setContent(
            iconType = BasicIconType.CLOCK,
            title = "使用记录",
            numberText = "—",
            subText = "登录后查看",
            bottom = null,
            onTileClick = { homeTileClickedCount++ }
        ).setBottomLink("查看明细 ›")
        val t4 = com.lite.shower.ui.components.HomeTiles.create(this).setContent(
            iconType = BasicIconType.STAR,
            title = "我的积分",
            numberText = "—",
            subText = "积分服务即将上线",
            bottom = null,
            onTileClick = { homeTileClickedCount++ }
        ).setBottomPill(StatusTone.NEUTRAL, "暂未开通")
        row2.addView(t3, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(DesignTokens.HOME_TILE_GAP) })
        row2.addView(t4, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(row2, lpTop(10))
        homeTileInstances.add(t3)
        homeTileInstances.add(t4)
    }

    private fun buildPointsSection(root: LinearLayout) {
        val demoHint = UiCards.textCard(this, "积分组件预览（样例数据）", "所有积分数字、金额与设备信息均为 debug 样例数据，未接任何积分或签到接口。")
        root.addView(demoHint, lpTop(12))

        addGroupTitle(root, "UiSwitch（OFF / ON / CHECKING / DISABLED + 交互演示）")
        val swRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val swInteractive = UiSwitchView(this).setChecked(false, animate = false).also { switches.add(it) }
        swInteractive.contentDescription = "使用积分抵扣"
        swInteractive.onToggleRequest = { target ->
            swInteractive.setChecking()
            Log.i(logTagPoints, "SWITCH_FLOW=CHECKING target=$target")
            mainHandler.postDelayed({
                swInteractive.setChecked(target, animate = true)
                Log.i(logTagPoints, "SWITCH_FLOW=${if (target) "ON" else "OFF"}")
            }, 260L)
        }
        val swOn = UiSwitchView(this).setChecked(true, animate = false).also { switches.add(it) }
        val swChecking = UiSwitchView(this).setChecking().also { switches.add(it) }
        val swDisabled = UiSwitchView(this).setDisabled().also { switches.add(it) }
        for (sw in listOf(swInteractive, swOn, swChecking, swDisabled)) {
            swRow.addView(sw, LinearLayout.LayoutParams(dp(DesignTokens.SWITCH_TOUCH_TARGET), dp(DesignTokens.SWITCH_TOUCH_TARGET)).apply { marginEnd = dp(12) })
        }
        root.addView(swRow, lpTop(8))
        root.addView(makeLabel("从左到右：交互演示（点击 OFF→CHECKING→ON）/ ON / CHECKING / DISABLED", 12f), lpTop(4))

        addGroupTitle(root, "StatusPill compact（24/r12）对照默认（28/r14）")
        val pillRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val cpSage = StatusWidgets.compactPill(this, StatusTone.SAGE, "今日已签到").also { compactPills.add(it) }
        val cpWarn = StatusWidgets.compactPill(this, StatusTone.WARNING, "今日未签到").also { compactPills.add(it) }
        val dpSage = StatusWidgets.pill(this, StatusTone.SAGE, "默认胶囊").also { defaultPillsForCompare.add(it); statusPills.add(it) }
        pillRow.addView(cpSage, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) })
        pillRow.addView(cpWarn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) })
        pillRow.addView(dpSage, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        root.addView(pillRow, lpTop(8))

        addGroupTitle(root, "BtnCapsule（96×32 r16）与 CircleIcon（28/32）")
        val capRow = LinearLayout(this).apply {
            orientation = if (resources.configuration.fontScale > 1f) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val c1 = UiButtons.capsule(this, BtnCapsuleType.PRIMARY, "立即签到") {}.also { capsuleBtns.add(it) }
        val c2 = UiButtons.capsule(this, BtnCapsuleType.SUBTLE, "签到日历 ›") {}.also { capsuleBtns.add(it) }
        val c3 = UiButtons.capsule(this, BtnCapsuleType.SUBTLE, "查看明细 ›") {}.also { capsuleBtns.add(it) }
        for (c in listOf(c1, c2, c3)) {
            capRow.addView(c, LinearLayout.LayoutParams(
                if (resources.configuration.fontScale <= 1f) dp(DesignTokens.BTN_CAPSULE_WIDTH) else LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(10) })
        }
        root.addView(capRow, lpTop(8))
        val ciRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val ci28 = CircleIconView(this, DesignTokens.CIRCLE_ICON_SIZE_SMALL).setIcon(BasicIconType.CHECK).also { circleIcons.add(it) }
        val ci32p = CircleIconView(this, DesignTokens.CIRCLE_ICON_SIZE_LARGE).setSymbol("+").also { circleIcons.add(it) }
        val ci32m = CircleIconView(this, DesignTokens.CIRCLE_ICON_SIZE_LARGE).setSymbol("−").also { circleIcons.add(it) }
        for (ci in listOf(ci28, ci32p, ci32m)) ciRow.addView(ci, lpTop(0).apply { marginEnd = dp(10); width = ci.layoutParams.width })
        root.addView(ciRow, lpTop(8))

        addGroupTitle(root, "PointsCard（首页覆盖 / 已签到 / 未签到，HUG 最小高 165）")
        val pcHome = PointsWidgets.card(this).setContent(
            signedToday = true, pointsText = "1,280", approxAmountText = "≈ 12.80 元（样例数据）",
            statusText = "今日已签到", signSubtitle = "已连续签到 3 天（样例数据）",
            ctaText = "查看明细 ›", ctaType = BtnCapsuleType.SUBTLE,
            onCardClick = { Log.i(logTagPoints, "POINTS_CARD_CLICKED variant=home") },
            onCtaClick = { Log.i(logTagPoints, "POINTS_CTA_CLICKED label=查看明细") }
        ).also { pointsCards.add(it) }
        root.addView(pcHome, lpTop(8))
        val pcSigned = PointsWidgets.card(this).setContent(
            signedToday = true, pointsText = "1,280", approxAmountText = "≈ 12.80 元",
            statusText = "今日已签到", signSubtitle = "已连续签到 2 天",
            onCardClick = { Log.i(logTagPoints, "POINTS_CARD_CLICKED variant=signed") }
        ).also { pointsCards.add(it) }
        root.addView(pcSigned, lpTop(10))
        val pcUnsigned = PointsWidgets.card(this).setContent(
            signedToday = false, pointsText = "1,280", approxAmountText = "≈ 12.80 元",
            statusText = "今日未签到", signSubtitle = "今日签到可领积分（样例数据）",
            onCardClick = { Log.i(logTagPoints, "POINTS_CARD_CLICKED variant=unsigned") },
            onCtaClick = { Log.i(logTagPoints, "POINTS_CTA_CLICKED label=立即签到") }
        ).also { pointsCards.add(it) }
        root.addView(pcUnsigned, lpTop(10))

        addGroupTitle(root, "PointsDetailRow（318×64，分割线 x=44，末行隐藏）")
        val detailGroupCard = UiCards.card(this)
        detailGroupCard.addView(PointsWidgets.detailRow(this, true, "签到奖励", "今天 08:30（样例数据）", "+10 积分", true).also { detailRows.add(it) })
        detailGroupCard.addView(PointsWidgets.detailRow(this, false, "淋浴抵扣", "昨天 19:20（样例数据）", "−20 积分", true).also { detailRows.add(it) })
        detailGroupCard.addView(PointsWidgets.detailRow(this, true, "积分补偿", "12-20 12:00（样例数据）", "+5 积分", false).also { detailRows.add(it) })
        root.addView(detailGroupCard, lpTop(8))

        addGroupTitle(root, "PointsDeductRow 六态（隐藏 / 仅门槛 / 默认关 / 检查中 / 已开 / 拦截）")
        val deductHolder = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val modes = listOf(
            PointsDeductMode.HIDDEN to "HIDDEN（未登录/无积分/limitRule 失败，整行隐藏）",
            PointsDeductMode.GATE_ONLY to "GATE_ONLY（仅门槛，无开关）",
            PointsDeductMode.DEFAULT_OFF to "DEFAULT_OFF（默认关）",
            PointsDeductMode.CHECKING to "CHECKING（风控检查中禁点）",
            PointsDeductMode.ENABLED_ON to "ENABLED_ON（已开）",
            PointsDeductMode.BLOCKED to "BLOCKED（风控拦截自动关回）"
        )
        for ((m, label) in modes) {
            deductHolder.addView(makeLabel(label, 12f), lpTop(8))
            lateinit var row: PointsDeductRowView
            row = PointsWidgets.deductRow(this, PointsDeductSpec(
                mode = m,
                integralTotalText = "1,280",
                integralAmountText = "12.80",
                minThresholdText = "500",
                onToggleRequest = { target ->
                    Log.i(logTagPoints, "DEDUCT_ROW_TOGGLE_REQUEST mode=$m target=$target")
                    if (m == PointsDeductMode.DEFAULT_OFF) {
                        row.bindSpec(PointsDeductSpec(mode = PointsDeductMode.CHECKING, integralTotalText = "1,280", integralAmountText = "12.80"))
                        mainHandler.postDelayed({
                            row.bindSpec(PointsDeductSpec(mode = PointsDeductMode.ENABLED_ON, integralTotalText = "1,280", integralAmountText = "12.80"))
                            Log.i(logTagPoints, "DEDUCT_DEMO_FLOW=ENABLED_ON")
                        }, 260L)
                    }
                }
            )).also { deductRows.add(it) }
            deductHolder.addView(row, lpTop(4))
        }
        root.addView(deductHolder, lpTop(4))

        addGroupTitle(root, "AccentNote 默认 brand 与 borderStrong 参数化对照")
        val defaultNote = UiCards.accentNote(this, "默认 AccentNote：左侧竖条仍绑 p.brand（不受 D2 参数化影响）").also { accentDefaultProbe = it }
        root.addView(defaultNote, lpTop(8))

        addGroupTitle(root, "D2 对照（不含抵扣行 vs 含抵扣行 + 强调条 borderStrong）")
        val d2Null = AppDialogs.buildD2Shell(this, sampleD2Spec {}, {}).also {
            d2NullPointsShell = it
            modalShells.add(it)
        }
        root.addView(d2Null, lpTop(8))
        val d2PointsSpec = sampleD2Spec {}.copy(
            pointsSpec = PointsDeductSpec(
                mode = PointsDeductMode.DEFAULT_OFF,
                integralTotalText = "1,280",
                integralAmountText = "12.80"
            )
        )
        val d2With = AppDialogs.buildD2Shell(this, d2PointsSpec, {}).also {
            d2WithPointsShell = it
            modalShells.add(it)
        }
        root.addView(d2With, lpTop(12))
        d2With.findAccentNoteText()?.let { noteBlocksForFontScale.add(it) }
    }

    private fun buildCouponSection(root: LinearLayout) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        couponSectionBox = box
        root.addView(box, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val groups = FakeCouponData.sampleGroups()
        val avail = CouponPolicy.availableItems(groups)

        addGroupTitle(box, "CouponTile 6 状态（172 宽，最小高 172，整卡点击）")
        val models = listOf(
            CouponLogic.tileModel(true, true, null),
            CouponLogic.tileModel(true, false, CouponFetchResult.Success(groups)),
            CouponLogic.tileModel(true, false, CouponFetchResult.Success(emptyList())),
            CouponLogic.tileModel(false, false, null),
            CouponLogic.tileModel(true, false, CouponFetchResult.Failure("样例失败")),
            CouponLogic.tileModel(true, false, CouponFetchResult.MissingIdentity(listOf("orgId")))
        )
        models.chunked(2).forEachIndexed { rowIdx, chunk ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            chunk.forEachIndexed { i, m ->
                val tile = CouponWidgets.tile(
                    this,
                    CouponTileSpec(
                        state = m.state,
                        numberText = m.numberText,
                        subText = m.subText,
                        linkText = m.linkText,
                        onClick = when (m.action) {
                            com.lite.shower.ui.screens.CouponTileAction.NONE -> null
                            else -> ({ Log.i(logTagCoupon, "COUPON_TILE_CLICK state=${m.state}") })
                        }
                    )
                ).apply { tag = "coupon_tile_${m.state}" }
                couponTiles.add(tile)
                row.addView(tile, LinearLayout.LayoutParams(dp(DesignTokens.HOME_TILE_WIDTH), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    if (i > 0) marginStart = dp(DesignTokens.HOME_TILE_GAP)
                })
            }
            box.addView(row, lpTop(if (rowIdx == 0) 8 else 10))
        }

        addGroupTitle(box, "CouponRow 3 变体（318 宽，最小高 84）")
        val rowVariants = listOf(
            "unselected" to CouponLogic.d2RowSpec(true, avail, null, onClick = { Log.i(logTagCoupon, "COUPON_ROW_CLICK variant=unselected") }),
            "selected" to CouponLogic.d2RowSpec(true, avail, avail[0], onClick = { Log.i(logTagCoupon, "COUPON_ROW_CLICK variant=selected") }),
            "none" to CouponLogic.d2RowSpec(false, emptyList(), null, onClick = null)
        )
        rowVariants.forEach { (name, spec) ->
            val row = CouponWidgets.row(this, spec).apply { tag = "coupon_row_$name" }
            couponRows.add(row)
            box.addView(row, lpTop(8))
        }

        addGroupTitle(box, "CouponItem 变体（展示可用 / 折扣 / 不可用 + 可选未选 / 已选）")
        val itemVariants = listOf(
            "display_available" to CouponLogic.itemSpec(avail[0], mode = CouponItemMode.DISPLAY),
            "display_discount" to CouponLogic.itemSpec(avail[1], mode = CouponItemMode.DISPLAY),
            "display_unavailable" to CouponLogic.itemSpec(groups[1].items[0], mode = CouponItemMode.DISPLAY),
            "select_unselected" to CouponLogic.itemSpec(avail[0], mode = CouponItemMode.SELECTABLE, selected = false, onClick = { Log.i(logTagCoupon, "COUPON_ITEM_CLICK variant=select_unselected") }),
            "select_selected" to CouponLogic.itemSpec(avail[1], mode = CouponItemMode.SELECTABLE, selected = true, onClick = { Log.i(logTagCoupon, "COUPON_ITEM_CLICK variant=select_selected") })
        )
        itemVariants.forEach { (name, spec) ->
            val item = CouponWidgets.item(this, spec).apply { tag = "coupon_item_$name" }
            couponItems.add(item)
            box.addView(item, lpTop(8))
        }

        addGroupTitle(box, "CouponWidgets.selector（38A 选券层 ModalShell，默认不使用选中）")
        val selector = CouponWidgets.selector(
            this,
            CouponLogic.selectorSpec(avail, null),
            onCancel = { Log.i(logTagCoupon, "COUPON_SELECTOR_CANCEL") },
            onConfirm = { idx -> Log.i(logTagCoupon, "COUPON_SELECTOR_CONFIRM index=${idx ?: "none"}") }
        )
        couponSelectorShell = selector
        // 38B 回显自检用（不加入布局）：selectedIndex=1 时 opt1 圆标应 VISIBLE、none 与 opt0 应 GONE
        couponSelectorEchoShell = CouponWidgets.selector(
            this,
            CouponLogic.selectorSpec(avail, avail.getOrNull(1)),
            onCancel = {},
            onConfirm = {}
        )
        val holder = FrameLayout(this).apply { bindPalette { p -> setBackgroundColor(p.pageBg) } }
        holder.addView(selector, FrameLayout.LayoutParams(dp(DesignTokens.MODAL_WIDTH), FrameLayout.LayoutParams.WRAP_CONTENT))
        box.addView(holder, lpTop(12))
    }

    private fun buildOverviewSection(root: LinearLayout) {
        addGroupTitle(root, "PageHeaders（56dp）与基础图标")
        val home = PageHeaders.home(this, "已登录") {}.also { headerInstances.add(it); settingsButtonInstance = it.settingsButton }
        root.addView(wrapHeader(home), headerLp(0))
        val sub = PageHeaders.subPage(this, "子页面标题居中") { finish() }.also { headerInstances.add(it); backButtonInstance = it.backButton }
        root.addView(wrapHeader(sub), headerLp(8))
        val run = PageHeaders.running(this, "淋浴进行中").also { headerInstances.add(it) }
        root.addView(wrapHeader(run), headerLp(8))

        addGroupTitle(root, "BtnSmall 与基础 BrandMark / 矢量图标")
        val rowCard = UiCards.card(this).also { cardInstances.add(it) }
        val smRow1 = LinearLayout(this).apply { orientation = if (resources.configuration.fontScale > 1f) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL }
        val smSoft = UiButtons.softSmall(this, "查看详情") {}.also { smallBtnInstances.add(it) }
        val smNeutral = UiButtons.neutralSmall(this, "重试") {}.also { smallBtnInstances.add(it) }
        smSoft.minimumHeight = dp(DesignTokens.HEIGHT_BUTTON_SM)
        smNeutral.minimumHeight = dp(DesignTokens.HEIGHT_BUTTON_SM)
        smRow1.addView(smSoft, LinearLayout.LayoutParams(if (resources.configuration.fontScale > 1f) LinearLayout.LayoutParams.WRAP_CONTENT else dp(DesignTokens.WIDTH_BUTTON_SM), LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(12) })
        smRow1.addView(smNeutral, LinearLayout.LayoutParams(if (resources.configuration.fontScale > 1f) LinearLayout.LayoutParams.WRAP_CONTENT else dp(DesignTokens.WIDTH_BUTTON_SM), LinearLayout.LayoutParams.WRAP_CONTENT))
        rowCard.addView(smRow1)
        val smDisabled = UiButtons.disabledSmall(this, "58s 后重发").also { smallBtnInstances.add(it) }
        rowCard.addView(smDisabled, lpTop(10))

        val brandRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val brandBox = FrameLayout(this).apply {
            bindPalette { p ->
                background = GradientDrawable().apply {
                    cornerRadius = dp(DesignTokens.RADIUS_BRAND_MARK).toFloat()
                    setColor(p.brandMarkBg)
                }
            }
            val size = dp(DesignTokens.SIZE_BRAND_MARK)
            addView(RowIcons.brandMarkGlyph(this@ComponentPreviewActivity), FrameLayout.LayoutParams(size, size))
        }
        brandRow.addView(brandBox, LinearLayout.LayoutParams(dp(DesignTokens.SIZE_BRAND_MARK), dp(DesignTokens.SIZE_BRAND_MARK)))
        for (iconType in listOf(BasicIconType.SETTINGS, BasicIconType.BACK, BasicIconType.CLOSE)) {
            val iconView = RowIcons.create(this, iconType)
            brandRow.addView(iconView, LinearLayout.LayoutParams(dp(DesignTokens.SIZE_ROW_ICON_BOX), dp(DesignTokens.SIZE_ROW_ICON_BOX)).apply { marginStart = dp(16) })
        }
        val brandCaption = makeLabel("BrandMark 56×56 / 圆角 18（恒定石墨底）", 12f)
        brandRow.addView(brandCaption, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12) })
        rowCard.addView(brandRow, lpTop(12))
        root.addView(rowCard, lpTop(4))
    }

    private fun buildButtonsSection(root: LinearLayout) {
        addGroupTitle(root, "Btn：4 类型 × 3 状态（52dp 高 / 圆角 14dp）")
        val types = listOf(Triple(BtnType.PRIMARY, "primary", "主按钮"), Triple(BtnType.SECONDARY, "secondary", "次按钮"), Triple(BtnType.DANGER, "danger", "危险按钮"), Triple(BtnType.DANGER_SOFT, "danger-soft", "弱危险按钮"))
        val states = listOf(Pair(BtnState.DEFAULT, "default"), Pair(BtnState.LOADING, "loading"), Pair(BtnState.DISABLED, "disabled"))
        for ((type, typeName, _) in types) {
            val card = UiCards.card(this).also { cardInstances.add(it) }
            card.addView(makeLabel("Btn / $typeName", 13f, bold = true))
            states.forEachIndexed { index, (state, stateName) ->
                val btn = UiButtons.btn(this, type, state, "$typeName · $stateName") {}
                btnInstances.add(btn)
                card.addView(btn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = if (index == 0) dp(10) else dp(8) })
            }
            root.addView(card, lpTop(8))
        }
    }

    private fun buildInputsSection(root: LinearLayout) {
        addGroupTitle(root, "Input：default / focus / disabled（44dp 高 / 圆角 12dp）")
        val card = UiCards.card(this).also { cardInstances.add(it) }
        val defaultInput = UiInputs.singleLine(this, "默认态：输入手机号").also { inputInstances.add(it) }
        card.addView(defaultInput, lpInputRow(0))
        val focused = UiInputs.singleLine(this, "聚焦态：1.5dp brand 描边").apply { showSoftInputOnFocus = false; setText("13800138000") }.also { inputInstances.add(it); focusInput = it }
        card.addView(focused, lpInputRow(10))
        val disabled = UiInputs.phone(this, "禁用态：不可编辑").apply { setText("未获取手机号"); setInputEnabled(false) }.also { inputInstances.add(it) }
        card.addView(disabled, lpInputRow(10))
        val tokenInput = UiInputs.token(this, "Token 掩码（安全输入）").apply { setText("debug-preview-token-mask") }.also { inputInstances.add(it) }
        card.addView(tokenInput, lpInputRow(10))

        val inlineRow = LinearLayout(this).apply { orientation = if (resources.configuration.fontScale > 1f) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL }
        val codeInput = UiInputs.smsCode(this, "验证码").also { inputInstances.add(it) }
        val inlineBtn = UiButtons.softSmall(this, "获取验证码") {}.also { smallBtnInstances.add(it) }
        codeInput.minimumHeight = dp(DesignTokens.HEIGHT_INPUT)
        inlineBtn.minimumHeight = dp(DesignTokens.HEIGHT_BUTTON_SM)
        inlineRow.addView(codeInput, LinearLayout.LayoutParams(if (resources.configuration.fontScale > 1f) LinearLayout.LayoutParams.MATCH_PARENT else 0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        inlineRow.addView(inlineBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = if (resources.configuration.fontScale > 1f) 0 else dp(10) })
        card.addView(inlineRow, lpInputRow(10))
        root.addView(card, lpTop(4))

        addGroupTitle(root, "UiCards / SectionHeader / AccentNote / 色板提示块")
        val sec = UiCards.sectionHeader(this, "外置分组小标题（SectionHeader）")
        root.addView(sec, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, scaledH(DesignTokens.HEIGHT_SECTION_HEADER)).apply { topMargin = dp(DesignTokens.SPACING_SECTION_HEADER_TO_CARD) })
        val textCard = UiCards.textCard(this, "卡片标题 15sp Bold（Comp/Card）", "圆角 20dp、背景 p.surface、默认无描边、padding=20dp、高度 WRAP_CONTENT；正文 13sp 绑 text/body，itemSpacing=8dp。").also { cardInstances.add(it) }
        root.addView(textCard, lpTop(4))

        val accentCard = UiCards.card(this).also { cardInstances.add(it) }
        val accent = UiCards.accentNote(this, "method=15 免密扣费：确认启动、远程结束、异常处理说明使用左 3px 竖条 + text/body 多行文本，R2-1 行高已乘 fontScale 防止放大重叠。")
        noteBlocksForFontScale.add(accent.textViewForSelfCheck)
        accentCard.addView(accent)
        root.addView(accentCard, lpTop(12))

        val noticeCard = UiCards.card(this).also { cardInstances.add(it) }
        val noticeDanger = UiCards.notice(this, UiNoticeBlockView.Tone.DANGER, "危险色板块：dangerSoft + dangerText，多行说明在 2.0 倍系统字号下同样保持行高不重叠。")
        noteBlocksForFontScale.add(noticeDanger.textViewForSelfCheck)
        noticeCard.addView(noticeDanger)
        val noticeWarn = UiCards.notice(this, UiNoticeBlockView.Tone.WARNING, "警示色板块：warningSoft + textBody，长文案自适应高度不压字。")
        noteBlocksForFontScale.add(noticeWarn.textViewForSelfCheck)
        noticeCard.addView(noticeWarn, lpTop(8))
        root.addView(noticeCard, lpTop(12))
    }

    private fun buildBusinessSection(root: LinearLayout) {
        val r2Card = UiCards.card(this).also { cardInstances.add(it) }
        val r2Accent = UiCards.accentNote(this, "R2-1 说明块：左 3px 竖条多行文本在 2.0 倍系统字号下行高同步放大不重叠。")
        noteBlocksForFontScale.add(r2Accent.textViewForSelfCheck)
        r2Card.addView(r2Accent)
        val r2Notice = UiCards.notice(this, UiNoticeBlockView.Tone.DANGER, "R2-1 警示块：dangerSoft 底多行说明在 2.0 倍系统字号下保持行距。")
        noteBlocksForFontScale.add(r2Notice.textViewForSelfCheck)
        r2Card.addView(r2Notice, lpTop(8))
        root.addView(r2Card, lpTop(12))

        addGroupTitle(root, "ControlBar 三态（Idle / Transition / Running）+ 结果变体")
        val barColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val barIdle = ControlBarView(this).also { controlBars.add(it) }
        barIdle.setIdleState(true, animate = false)
        barColumn.addView(barIdle, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val barTransition = ControlBarView(this).also { controlBars.add(it) }
        barTransition.showTransition("正在检查设备与定位", animate = false)
        barColumn.addView(barTransition, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(14) })

        val barRunning = ControlBarView(this).also { controlBars.add(it) }
        barRunning.showRunning(222000L, animate = false)
        barColumn.addView(barRunning, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(14) })

        val barResult = ControlBarView(this).also { controlBars.add(it) }
        barResult.showResult("查看处理说明", "返回主页", animate = false)
        barResult.onResultLeftClick = { android.util.Log.i(logTag1B, "RESULT_LEFT_CLICKED") }
        barResult.onResultRightClick = { android.util.Log.i(logTag1B, "RESULT_RIGHT_CLICKED") }
        barColumn.addView(barResult, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(14) })

        val demoAdvanceBtn = UiButtons.secondary(this, "演示推进合并动画") {
            when (barIdle.mode) {
                ControlBarMode.IDLE -> barIdle.showTransition("正在检查设备与定位", animate = true)
                ControlBarMode.TRANSITION -> barIdle.showRunning(222000L, animate = true)
                else -> barIdle.setIdleState(true, animate = true)
            }
        }
        barColumn.addView(demoAdvanceBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(14); marginStart = dp(DesignTokens.SPACING_PAGE_X); marginEnd = dp(DesignTokens.SPACING_PAGE_X) })
        root.addView(barColumn, lpTop(4))

        addGroupTitle(root, "ModalShell（D2 / D4 构建器静态平铺 + 点击弹全屏）")
        val modalBtnRow = LinearLayout(this).apply { orientation = if (resources.configuration.fontScale > 1f) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL }
        val openD2Btn = UiButtons.secondary(this, "弹窗预览 D2") {
            val shell = AppDialogs.buildD2Shell(this, sampleD2Spec {}) {}
            ModalController(this).showDialog(shell, true, "d2_gallery")
        }
        val openD4Btn = UiButtons.dangerSoft(this, "弹窗预览 D4") {
            val shell = AppDialogs.buildD4Shell(this, sampleD4Spec {}) {}
            ModalController(this).showDialog(shell, true, "d4_gallery")
        }
        modalBtnRow.addView(openD2Btn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(10) })
        modalBtnRow.addView(openD4Btn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(modalBtnRow, lpTop(4))

        val d2Shell = AppDialogs.buildD2Shell(this, sampleD2Spec {}) {}.also { modalShells.add(it) }
        root.addView(d2Shell, lpTop(12))
        val d4Shell = AppDialogs.buildD4Shell(this, sampleD4Spec {}) {}.also { modalShells.add(it) }
        root.addView(d4Shell, lpTop(12))
        val d1Shell = ModalShellView(this).configureShell("安全滑块验证", showCloseButton = false, onCloseClick = null).also { modalShells.add(it) }
        d1Shell.addSlotView(UiCards.textCard(this, "D1 外壳语义预留", "showCloseButton=false + cancelable=false；仅取消按钮或显式回调关闭。"))
        root.addView(d1Shell, lpTop(12))

        addGroupTitle(root, "StatusWidgets（状态胶囊 / 圆点 / 3 步指示器）")
        val statusCard = UiCards.card(this).also { cardInstances.add(it) }
        val pillWrap = LinearLayout(this).apply { orientation = if (resources.configuration.fontScale > 1f) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL }
        for ((tone, label) in listOf(StatusTone.SAGE to "待机正常", StatusTone.WARNING to "非阻断警告", StatusTone.DANGER to "异常需处理")) {
            val p = StatusWidgets.pill(this, tone, label).also { statusPills.add(it) }
            pillWrap.addView(p, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) })
        }
        statusCard.addView(pillWrap)
        statusCard.addView(StatusWidgets.steps(this, listOf("检查设备", "现场定位", "确认出水"), activeIndex = 1, completedCount = 1), lpTop(16))
        root.addView(statusCard, lpTop(4))

        addGroupTitle(root, "ListRows（SettingsRow / InfoRow，文字 x=56，末行隐藏分割线）")
        val rowOuter = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            bindPalette { p -> background = GradientDrawable().apply { cornerRadius = dp(DesignTokens.RADIUS_CARD).toFloat(); setColor(p.surface) } }
        }
        rowOuter.addView(ListRows.settings(this, BasicIconType.USER, "账号登录", "短信验证码登录 / 导入 Token", "未登录", true) {}.also { settingsRows.add(it) })
        rowOuter.addView(ListRows.settings(this, BasicIconType.PALETTE, "外观主题", "浅色暖石 / 暗色墨玉", "浅色暖石", false) {}.also { settingsRows.add(it) })
        root.addView(rowOuter, lpTop(4))

        val infoOuter = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            bindPalette { p -> background = GradientDrawable().apply { cornerRadius = dp(DesignTokens.RADIUS_CARD).toFloat(); setColor(p.surface) } }
        }
        infoOuter.addView(ListRows.info(this, BasicIconType.DROPLET, "第一步：扫码或选择默认设备", "确认 15 位 SN 与 SKU_ 出水口编号，核对现场机身标签。", true).also { infoRows.add(it) })
        infoOuter.addView(ListRows.info(this, BasicIconType.SHIELD, "第二步：自动完成设备与定位检查", "启动前自动检测，无需手动点检测按钮。", true).also { infoRows.add(it) })
        infoOuter.addView(ListRows.info(this, BasicIconType.INFO, "第三步：确认免密扣费后出水", "method=15 免密自动结算，结束后以支付宝账单为准。", false).also { infoRows.add(it) })
        root.addView(infoOuter, lpTop(12))

        addGroupTitle(root, "ThemeCards（双卡固定各自主题预览）与 BrandMark")
        val themeHolder = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val tcWarm = ThemeCards.previewCard(this, WarmStonePalette, ThemeManager.current.id == WarmStonePalette.id) { ThemeManager.apply(it) }.also { themeCards.add(it) }
        val tcInk = ThemeCards.previewCard(this, InkDarkPalette, ThemeManager.current.id == InkDarkPalette.id) { ThemeManager.apply(it) }.also { themeCards.add(it) }
        themeHolder.addView(tcWarm, LinearLayout.LayoutParams(dp(DesignTokens.THEME_CARD_WIDTH), LinearLayout.LayoutParams.WRAP_CONTENT))
        themeHolder.addView(tcInk, LinearLayout.LayoutParams(dp(DesignTokens.THEME_CARD_WIDTH), LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(DesignTokens.THEME_CARD_GAP - 8) })
        root.addView(themeHolder, lpTop(4))
        val syncListener = ThemeManager.PaletteChangeListener { palette ->
            tcWarm.setSelectedState(palette.id == WarmStonePalette.id)
            tcInk.setSelectedState(palette.id == InkDarkPalette.id)
        }
        themeCardSyncListener = syncListener
        ThemeManager.addOnPaletteChangedListener(syncListener)

        val liveHolder = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        liveHolder.addView(ThemeCards.livePreview(this, WarmStonePalette), LinearLayout.LayoutParams(dp(DesignTokens.THEME_LIVE_WIDTH), dp(DesignTokens.THEME_LIVE_HEIGHT)))
        liveHolder.addView(ThemeCards.livePreview(this, InkDarkPalette), LinearLayout.LayoutParams(dp(DesignTokens.THEME_LIVE_WIDTH), dp(DesignTokens.THEME_LIVE_HEIGHT)).apply { marginStart = dp(DesignTokens.THEME_CARD_GAP - 8) })
        root.addView(liveHolder, lpTop(14))

        addGroupTitle(root, "三处样板直达（仅 debug 壳，不接网络）")
        val sampleCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        sampleCol.addView(UiButtons.secondary(this, "打开样板：首页（01 常规 / 09 首启切换）") { recreateSample("home") })
        sampleCol.addView(UiButtons.secondary(this, "打开样板：运行页（本地计时 + 换肤）") { recreateSample("running") }, lpTop(10))
        sampleCol.addView(UiButtons.dangerSoft(this, "打开样板：D2 弹窗（遮罩在轨道下）") { recreateSample("d2") }, lpTop(10))
        root.addView(sampleCol, lpTop(4))
    }

    private fun recreateSample(sample: String) {
        intent.removeExtra("section")
        intent.putExtra("sample", sample)
        renderSample(sample)
    }

    private fun sampleD2Spec(onCancel: () -> Unit): D2DialogSpec = D2DialogSpec(
        fullSn = SampleScreens.DEMO_SN,
        deviceName = "宿舍淋浴 01（样例数据）",
        outletText = "1号淋浴出水口",
        skuId = SampleScreens.DEMO_SKU,
        latitude = SampleScreens.DEMO_LAT,
        longitude = SampleScreens.DEMO_LNG,
        referencePriceText = "样例参考价 ¥1.00/次",
        onConfirm = {},
        onCancel = onCancel
    )

    private fun ModalShellView.findAccentNoteText(): AppCompatTextView? {
        fun findIn(v: View): AppCompatTextView? {
            if (v is com.lite.shower.ui.components.AccentNoteBlockView) return v.textViewForSelfCheck
            if (v is ViewGroup) for (i in 0 until v.childCount) findIn(v.getChildAt(i))?.let { return it }
            return null
        }
        return findIn(this)
    }

    private fun ModalShellView.findAccentBlock(): com.lite.shower.ui.components.AccentNoteBlockView? {
        fun findIn(v: View): com.lite.shower.ui.components.AccentNoteBlockView? {
            if (v is com.lite.shower.ui.components.AccentNoteBlockView) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) findIn(v.getChildAt(i))?.let { return it }
            return null
        }
        return findIn(this)
    }

    private fun sampleD4Spec(onCancel: () -> Unit): D4DialogSpec = D4DialogSpec(
        fullSn = SampleScreens.DEMO_SN,
        deviceName = "宿舍淋浴 01（样例数据）",
        outletText = "1号淋浴出水口",
        skuId = SampleScreens.DEMO_SKU,
        supportAppUserFinish = false,
        onConfirm = {},
        onCancel = onCancel
    )

    private fun sectionIsAllOrBusiness(): Boolean {
        val s = intent.getStringExtra("section") ?: "all"
        return s == "all" || s == "business"
    }

    override fun onResume() {
        super.onResume()
        focusInput?.post { focusInput?.requestFocus() }
    }

    private fun runSelfChecks() {
        val density = resources.displayMetrics.density
        fun pxToDp(px: Float): Int = (px / density + 0.5f).toInt()
        val checks = mutableListOf<String>()
        var allPass = true
        fun check(name: String, pass: Boolean, detail: String) {
            if (!pass) allPass = false
            checks.add("$name=${if (pass) "PASS" else "FAIL"}($detail)")
        }

        val expectedRadiusPx = dp(DesignTokens.RADIUS_BUTTON)
        val wrongBtns = btnInstances.filter { it.height.toFloat().let { pxToDp(it) } < DesignTokens.HEIGHT_BUTTON || (resources.configuration.fontScale <= 1.0f && it.height.toFloat().let { pxToDp(it) } != DesignTokens.HEIGHT_BUTTON) || it.appliedCornerRadiusPx != expectedRadiusPx }
        check("btn_count", btnInstances.isNotEmpty(), "count=${btnInstances.size}")
        check("btn_h_and_r", wrongBtns.isEmpty(), "h=${DesignTokens.HEIGHT_BUTTON}dp,r=${DesignTokens.RADIUS_BUTTON}dp,mismatch=${wrongBtns.size}")
        if (smallBtnInstances.isNotEmpty()) {
            val passSmall = smallBtnInstances.all { it.height.toFloat().let { pxToDp(it) } >= DesignTokens.HEIGHT_BUTTON_SM && it.width.toFloat().let { pxToDp(it) } >= if (resources.configuration.fontScale <= 1f) DesignTokens.WIDTH_BUTTON_SM - 1 else 80 }
            check("small_btn_size", passSmall, "count=${smallBtnInstances.size},fontScale=${resources.configuration.fontScale}")
        }
        if (inputInstances.isNotEmpty()) {
            val wrongInput = inputInstances.filter { it.height.toFloat().let { pxToDp(it) } < DesignTokens.HEIGHT_INPUT }
            check("input_h", wrongInput.isEmpty(), "count=${inputInstances.size},expected>=${DesignTokens.HEIGHT_INPUT}dp")
        }
        check("card_pad", cardInstances.all { it.paddingLeft.toFloat().let { pxToDp(it) } == DesignTokens.PADDING_CARD }, "count=${cardInstances.size}")
        if (headerInstances.isNotEmpty()) {
            val wrongHeader = headerInstances.filter { it.height.toFloat().let { pxToDp(it) } < DesignTokens.HEIGHT_HEADER }
            check("header_h", wrongHeader.isEmpty(), "count=${headerInstances.size},expected>=${DesignTokens.HEIGHT_HEADER}dp")
        }
        backButtonInstance?.let { b -> check("back_btn", b.width.toFloat().let { pxToDp(it) } == DesignTokens.SIZE_BACK_BUTTON, "${b.width.toFloat().let { pxToDp(it) }}dp") }
        settingsButtonInstance?.let { b -> check("settings_btn", b.width.toFloat().let { pxToDp(it) } == DesignTokens.SIZE_SETTINGS_BUTTON, "${b.width.toFloat().let { pxToDp(it) }}dp") }
        var loadingCallbackCount = 0
        val guardProbe = UiButtons.btn(this, BtnType.PRIMARY, BtnState.LOADING, "guard-probe") { loadingCallbackCount++ }
        guardProbe.setOnClickListener { loadingCallbackCount++ }
        guardProbe.performClick()
        check("loading_external_click_blocked", loadingCallbackCount == 0, "callbackCount=$loadingCallbackCount")
        guardProbe.setBtnState(BtnState.DEFAULT)
        guardProbe.performClick()
        check("default_external_click_works", loadingCallbackCount == 1, "callbackCount=$loadingCallbackCount")
        focusInput?.let { fi ->
            fi.setOnFocusChangeListener { _, _ -> }
            fi.clearFocus()
            fi.requestFocus()
            check("focus_border_survives_ext_listener", fi.currentVisualState() == UiInputView.InputVisualState.FOCUS, "state=${fi.currentVisualState()}")
        }


        // ---- 1B 自检项（Phase1BCheck）----
        val bChecks = mutableListOf<String>()
        var bPass = true
        fun bCheck(name: String, pass: Boolean, detail: String) {
            if (!pass) bPass = false
            bChecks.add("$name=${if (pass) "PASS" else "FAIL"}($detail)")
        }
        if (controlBars.isNotEmpty()) {
            val idle = controlBars.firstOrNull { it.mode == ControlBarMode.IDLE }
            idle?.let {
                bCheck("idle_capsule_96_250", it.leftPillView.width.toFloat().let { pxToDp(it) } == 96 && it.trackView.width.toFloat().let { pxToDp(it) } == 250, "leftW=${it.leftPillView.width.toFloat().let { pxToDp(it) }},trackW=${it.trackView.width.toFloat().let { pxToDp(it) }}")
            }
            val trans = controlBars.firstOrNull { it.mode == ControlBarMode.TRANSITION }
            trans?.let {
                bCheck("merged_track_358_and_end_144x44", it.trackView.width.toFloat().let { pxToDp(it) } == 358 && it.endButtonView.width.toFloat().let { pxToDp(it) } == 144 && it.endButtonView.height.toFloat().let { pxToDp(it) } >= 44, "trackW=${it.trackView.width.toFloat().let { pxToDp(it) }},end=${it.endButtonView.width.toFloat().let { pxToDp(it) }}x${it.endButtonView.height.toFloat().let { pxToDp(it) }}")
            }
            bCheck("end_btn_always_clickable_in_all_modes", controlBars.filter { it.mode != ControlBarMode.IDLE && it.mode != ControlBarMode.RESULT }.all { it.endButtonView.isEnabled && it.endButtonView.isClickable }, "checkedMerged=${controlBars.count { it.mode == ControlBarMode.TRANSITION || it.mode == ControlBarMode.RUNNING }}")
            bCheck("control_track_constant_dark_slot", controlBars.all { ThemeManager.current.controlTrack == WarmStonePalette.controlTrack && ThemeManager.current.controlTrack == InkDarkPalette.controlTrack }, "controlTrack恒#141615")
        }
        if (modalShells.isNotEmpty()) {
            val wrongShell = modalShells.filter { it.paddingLeft.toFloat().let { pxToDp(it) } != 20 || (it.width.toFloat().let { pxToDp(it) } != 358 && it.layoutParams.width.toFloat().let { pxToDp(it) } != 358) }
            bCheck("modal_shell_358_pad20_r20", wrongShell.isEmpty(), "count=${modalShells.size},bad=${wrongShell.size}")
            val d2Shell = modalShells.firstOrNull { it.titleView.text.toString().contains("确认启动") }
            val d2Text = d2Shell?.let { allTextIn(it).joinToString("\n") } ?: ""
            bCheck("d2_spec_fields_complete", d2Text.contains(SampleScreens.DEMO_SN) && d2Text.contains(SampleScreens.DEMO_SKU) && d2Text.contains("31.23042") && d2Text.contains("121.47370") && d2Text.contains("method=15") && d2Text.contains("非封顶价") && d2Text.contains("确认启动一次"), "D2完整SN+SKU+坐标+method=15+非封顶价+主按钮")
            val d4Shell = modalShells.firstOrNull { it.titleView.text.toString().contains("远程结束") }
            if (d4Shell != null || sectionIsAllOrBusiness()) {
                bCheck("d4_title_and_sn_sku_and_c7", d4Shell != null && d4Shell.titleView.text.toString() == "确认远程结束热水？" && allTextIn(d4Shell).joinToString("\n").let { it.contains(SampleScreens.DEMO_SN) && it.contains(SampleScreens.DEMO_SKU) && it.contains("不支持 App 远程结束确认") }, "D4标题固定+完整SN/SKU+C7文案")
            }
            val d4RightBg = d4Shell?.rightButton?.appliedBgColor
            val d2RightBg = d2Shell?.rightButton?.appliedBgColor
            if (d4Shell != null || sectionIsAllOrBusiness()) {
                bCheck("fb1_d4_confirm_danger_d2_primary", d4RightBg == ThemeManager.current.danger && d2RightBg == ThemeManager.current.brand, "d4Bg=$d4RightBg expectDanger=${ThemeManager.current.danger},d2Bg=$d2RightBg")
            }
            val d1 = modalShells.firstOrNull { it.titleView.text.toString().contains("滑块") }
            if (d1 != null || sectionIsAllOrBusiness()) {
                bCheck("d1_shell_no_close_button", d1 != null && d1.closeButton.isGone, "D1无关闭叉预留")
            }
        }
        run {
            val probeBar = ControlBarView(this).also {
                it.showResult("查看处理说明", "返回主页", animate = false)
                probeExtraControls.add(it)
            }
            var leftCount = 0
            var rightCount = 0
            var switchCount = 0
            probeBar.onResultLeftClick = { leftCount++ }
            probeBar.onResultRightClick = { rightCount++ }
            probeBar.onSwitchDevice = { switchCount++ }
            probeBar.leftPillView.performClick()
            probeBar.trackView.performClick()
            bCheck("fb2_result_left_right_clickable_and_callbacks", probeBar.leftPillView.isClickable && probeBar.trackView.isClickable && leftCount == 1 && rightCount == 1 && switchCount == 0, "leftClicks=$leftCount,rightClicks=$rightCount,switch=$switchCount,trackClickable=${probeBar.trackView.isClickable}")
        }
        if (settingsRows.isNotEmpty()) {
            bCheck("settings_row_text_x56_last_no_divider", settingsRows.all { (it.titleView.layoutParams as? ViewGroup.MarginLayoutParams)?.marginStart == dp(56) } && settingsRows.last().dividerView.visibility == View.GONE && settingsRows.dropLast(1).all { it.dividerView.visibility == View.VISIBLE }, "count=${settingsRows.size},lastDiv=${settingsRows.last().dividerView.visibility}")
        }
        if (infoRows.isNotEmpty()) {
            val sameHeightMode = infoRows.map { it.rowHeightMode }.distinct().size == 1
            bCheck("info_row_uniform_height_and_divider", sameHeightMode && infoRows.all { (it.titleView.layoutParams as? ViewGroup.MarginLayoutParams)?.marginStart == dp(56) } && infoRows.last().dividerView.visibility == View.GONE, "mode=${infoRows.first().rowHeightMode},lastDivGone=${infoRows.last().dividerView.visibility == View.GONE}")
        }
        if (themeCards.size >= 2) {
            val tcW = themeCards[0]
            val tcI = themeCards[1]
            bCheck("theme_card_167x206_and_fixed_palette", tcW.width.toFloat().let { pxToDp(it) } == 167 && tcW.height.toFloat().let { pxToDp(it) } >= 206, "card=${tcW.width.toFloat().let { pxToDp(it) }}x${tcW.height.toFloat().let { pxToDp(it) }}")
            bCheck("theme_live_preview_keeps_own_palette", tcW.livePreview.boundPalette.id == WarmStonePalette.id && tcI.livePreview.boundPalette.id == InkDarkPalette.id && tcW.livePreview.previewRootColor == WarmStonePalette.pageBg && tcI.livePreview.previewRootColor == InkDarkPalette.pageBg, "warmPreviewP=${tcW.livePreview.previewRootColor},inkPreviewP=${tcI.livePreview.previewRootColor}")
        }
        bCheck("status_pill_min_text_and_height", statusPills.isEmpty() || statusPills.all { it.labelView.textSize >= 12f * resources.displayMetrics.density - 1f && it.labelView.minimumHeight >= dp(16) }, "count=${statusPills.size},sampleMinH=${statusPills.firstOrNull()?.labelView?.minimumHeight}")

        // R2-1 行高 fontScale 校验 + 行间距无重叠检查
        val expectedLh = (DesignTokens.LINE_HEIGHT_CARD_BODY * resources.configuration.fontScale * density + 0.5f).toInt()
        bCheck("r2_1_lineheight_scaled", noteBlocksForFontScale.isNotEmpty() && noteBlocksForFontScale.all { tv ->
            val ls = tv.layout
            val spStep = if (ls != null && ls.lineCount >= 2) (ls.getLineTop(1) - ls.getLineTop(0)) else tv.lineHeight
            tv.lineHeight >= expectedLh - 1 && spStep >= expectedLh - 2
        }, "fontScale=${resources.configuration.fontScale},expectedLh=$expectedLh,actual=${noteBlocksForFontScale.map { it.lineHeight }}")

        val fontScale = resources.configuration.fontScale
        val textViews = mutableListOf<TextView>()
        sectionHeaderInstance?.let { textViews.add(it) }
        textViews.addAll(btnInstances)
        textViews.addAll(smallBtnInstances)
        textViews.addAll(inputInstances)
        textViews.addAll(noteBlocksForFontScale)
        for (h in headerInstances) {
            if (h is com.lite.shower.ui.components.SubPageHeaderView) textViews.add(h.titleView)
            if (h is com.lite.shower.ui.components.HomeTopBarView) { textViews.add(h.brandTitleView); textViews.add(h.statusPillView) }
            if (h is com.lite.shower.ui.components.RunningHeaderView) textViews.add(h.titleView)
        }
        for (bar in controlBars) { textViews.add(bar.trackMainLabel); textViews.add(bar.endButtonView); textViews.add(bar.stageTextView); textViews.add(bar.timerTextView) }
        for (s in modalShells) { textViews.add(s.titleView); textViews.addAll(allTextViews(s.slotContainer)) }
        for (r in infoRows) { textViews.add(r.titleView); textViews.add(r.subtitleView); textViews.add(r.statusView) }
        for (r in settingsRows) { textViews.add(r.titleView); textViews.add(r.subtitleView); textViews.add(r.statusView) }
        for (t in themeCards) textViews.add(t.nameView)
        for (p in statusPills) textViews.add(p.labelView)

        val ellipsized = textViews.filter { ellipsized(it) }.map { it.text.toString() }
        val all1A = checks.none { it.contains("=FAIL") }
        val lineA = "SELF_CHECK_ALL=${if (all1A) "PASS" else "FAIL"} palette=${ThemeManager.current.id} :: ${(checks + "no_text_ellipsis_fontscale=${if (ellipsized.isEmpty()) "PASS" else "FAIL"}(fontScale=$fontScale,ellipsized=${ellipsized.size}${if (ellipsized.isNotEmpty()) " -> " + ellipsized.take(4).joinToString("/") else ""})").joinToString("; ")}"
        Log.i(logTag, lineA)
        val allB = bPass && ellipsized.isEmpty() && all1A
        Log.i(logTag1B, "SELF_CHECK_1B_ALL=${if (allB) "PASS" else "FAIL"} palette=${ThemeManager.current.id} ellipsized=${ellipsized.size} :: ${bChecks.joinToString("; ")}")

        // ---- 积分专项自检（PointsCheck）----
        val pChecks = mutableListOf<String>()
        var pPass = true
        fun pCheck(name: String, pass: Boolean, detail: String) {
            if (!pass) pPass = false
            pChecks.add("$name=${if (pass) "PASS" else "FAIL"}($detail)")
        }
        if (switches.isNotEmpty() || pointsCards.isNotEmpty() || detailRows.isNotEmpty() || deductRows.isNotEmpty()) {
            val interactiveSw = switches.firstOrNull()
            val p = ThemeManager.current
            pCheck("switch_46x28_thumb24_default_off_touch48", switches.size >= 4 &&
                switches.all { pxToDp(it.minimumWidth.toFloat()) >= DesignTokens.SWITCH_TOUCH_TARGET && pxToDp(it.minimumHeight.toFloat()) >= DesignTokens.SWITCH_TOUCH_TARGET } &&
                switches.all { sw -> val w = (sw.trackWidthForSelfCheck / density + 0.5f).toInt(); val h = (sw.trackHeightForSelfCheck / density + 0.5f).toInt(); w == 46 && h == 28 } &&
                switches.all { sw -> (sw.thumbWidthForSelfCheck / density + 0.5f).toInt() == 24 && (sw.thumbHeightForSelfCheck / density + 0.5f).toInt() == 24 } &&
                UiSwitchView(this).isChecked.not() && UiSwitchView(this).switchState == SwitchState.OFF,
                "track46x28 thumb24 minTouch=${switches.firstOrNull()?.minimumWidth?.let { pxToDp(it.toFloat()) }} defaultOff=${!UiSwitchView(this).isChecked}"
            )
            // 运行时宽高用 onMeasure 验证（含未 attach 探针）
            val measureProbe = UiSwitchView(this)
            measureProbe.measure(View.MeasureSpec.makeMeasureSpec(dp(48), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(dp(48), View.MeasureSpec.EXACTLY))
            pCheck("switch_measured_and_states_guard", measureProbe.measuredWidth >= dp(48) && measureProbe.measuredHeight >= dp(48) &&
                switches.drop(1).firstOrNull()?.switchState == SwitchState.ON &&
                switches.getOrNull(2)?.let { it.switchState == SwitchState.CHECKING && !it.isClickable } == true &&
                switches.getOrNull(3)?.let { it.switchState == SwitchState.DISABLED && !it.isClickable } == true,
                "states=${switches.map { it.switchState }} clickables=${switches.map { it.isClickable }}"
            )
            interactiveSw?.let { sw ->
                sw.setChecking()
                val checkingBlocked = !sw.isClickable && sw.switchState == SwitchState.CHECKING
                sw.setChecked(false, animate = false)
                pCheck("switch_checking_blocks_click_and_restores", checkingBlocked && sw.isClickable && sw.switchState == SwitchState.OFF, "checkingBlocked=$checkingBlocked")
            }
            pCheck("compact_pill_24_r12_default_unchanged_28_r14",
                compactPills.isNotEmpty() && compactPills.all {
                    pxToDp(it.minimumHeight.toFloat()) == 24 &&
                        (resources.configuration.fontScale > 1f || pxToDp(it.height.toFloat()) >= 24) &&
                        pxToDp(it.height.toFloat()) >= 24 &&
                        it.appliedCornerRadiusPx == dp(DesignTokens.STATUS_PILL_COMPACT_RADIUS)
                } && defaultPillsForCompare.all { it.appliedCornerRadiusPx == dp(DesignTokens.STATUS_PILL_RADIUS) && it.minimumHeight == dp(28) },
                "compact=${compactPills.size},default=${defaultPillsForCompare.size}"
            )
            val capProbe = UiButtons.capsule(this, BtnCapsuleType.PRIMARY, "签到日历 ›")
            capProbe.measure(View.MeasureSpec.makeMeasureSpec(dp(DesignTokens.BTN_CAPSULE_WIDTH), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
            pCheck("btn_capsule_96x32_r16_palette", capsuleBtns.size == 3 &&
                capsuleBtns.all { it.appliedCornerRadiusPx == dp(16) } &&
                pxToDp(capProbe.measuredWidth.toFloat()) >= 96 && pxToDp(capProbe.measuredHeight.toFloat()) >= 32 &&
                capsuleBtns[0].appliedBgColor == p.brand && capsuleBtns[1].appliedBgColor == p.surfaceSubtle,
                "count=${capsuleBtns.size},probe=${pxToDp(capProbe.measuredWidth.toFloat())}x${pxToDp(capProbe.measuredHeight.toFloat())}"
            )
            pCheck("circle_icon_28_32_subtle_and_rowicon_untouched", circleIcons.size == 3 &&
                circleIcons.all { it.appliedBgColor == p.surfaceSubtle } &&
                pxToDp(circleIcons[0].layoutParams.width.toFloat()) == 28 &&
                pxToDp(circleIcons[1].layoutParams.width.toFloat()) == 32 &&
                DesignTokens.SIZE_ROW_ICON_BOX == 28,
                "sizes=${circleIcons.map { pxToDp(it.layoutParams.width.toFloat()) }}"
            )
            pCheck("points_card_min_h165_hug_and_palette", pointsCards.size == 3 && pointsCards.all { c ->
                c.minimumHeight >= dp(DesignTokens.POINTS_CARD_MIN_HEIGHT) &&
                    c.paddingLeft.let { pxToDp(it.toFloat()) } == DesignTokens.POINTS_CARD_PADDING_H &&
                    c.paddingTop.let { pxToDp(it.toFloat()) } == DesignTokens.POINTS_CARD_PADDING_V &&
                    (c.ctaButton.visibility != View.VISIBLE || pxToDp(c.ctaButton.height.toFloat()) >= DesignTokens.BTN_CAPSULE_HEIGHT)
            }, "count=${pointsCards.size},minHs=${pointsCards.map { pxToDp(it.minimumHeight.toFloat()) }},measuredHs=${pointsCards.map { pxToDp(it.height.toFloat()) }}")
            val signedCard = pointsCards.getOrNull(1)
            val homeCard = pointsCards.getOrNull(0)
            val unsignedCard = pointsCards.getOrNull(2)
            val tomorrowLabel = signedCard?.tomorrowPill?.labelView?.text?.toString().orEmpty()
            pCheck(
                "points_card_signed_tomorrow_pill_nonclickable",
                signedCard != null &&
                    signedCard.tomorrowPill.visibility == View.VISIBLE &&
                    signedCard.tomorrowPill.isClickable == false &&
                    !signedCard.tomorrowPill.hasOnClickListeners() &&
                    tomorrowLabel == "明日再来" &&
                    !tomorrowLabel.contains("›") && !tomorrowLabel.contains(">") &&
                    signedCard.ctaButton.visibility == View.GONE &&
                    homeCard?.ctaButton?.visibility == View.VISIBLE &&
                    homeCard.ctaButton.text.toString() == "查看明细 ›" &&
                    unsignedCard?.ctaButton?.visibility == View.VISIBLE &&
                    unsignedCard.ctaButton.text.toString() == "立即签到",
                "label=$tomorrowLabel,clickable=${signedCard?.tomorrowPill?.isClickable},ctaBtnGone=${signedCard?.ctaButton?.visibility == View.GONE}"
            )
            run {
                val longCard = PointsWidgets.card(this).setContent(
                    signedToday = false, pointsText = "12,345,678", approxAmountText = "约合金额自动增高验证长文本",
                    statusText = "今日未签到状态文字很长很长", signTitle = "每日签到与积分抵扣说明长标题测试文本折行",
                    signSubtitle = "多行长副标题内容用于验证 HUG 自适应增高不被固定高度压字，这一段故意写到足够长以触发至少三行折行并且必须超过卡片默认最小高度",
                    onCardClick = {}
                )
                longCard.measure(View.MeasureSpec.makeMeasureSpec(dp(358), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
                val longH = pxToDp(longCard.measuredHeight.toFloat())
                pCheck("points_card_hug_grows_beyond_165", longH >= 165, "longMeasuredH=${longH}dp")
            }
            pCheck("detail_row_64_x44_divider_and_negative_danger",
                detailRows.size == 3 && detailRows.all { it.minimumHeight >= dp(DesignTokens.POINTS_DETAIL_ROW_HEIGHT) } &&
                    detailRows.all { (it.dividerView.layoutParams as? ViewGroup.MarginLayoutParams)?.marginStart == dp(44) } &&
                    detailRows.last().dividerView.visibility == View.GONE &&
                    detailRows.dropLast(1).all { it.dividerView.visibility == View.VISIBLE } &&
                    detailRows[1].valueView.currentTextColor == p.dangerText && detailRows[0].valueView.currentTextColor == p.textPrimary,
                "minH=${detailRows.map { pxToDp(it.minimumHeight.toFloat()) }},lastDivGone=${detailRows.lastOrNull()?.dividerView?.visibility == View.GONE}"
            )
            val defaultDeduct = deductRows.firstOrNull { it.currentMode == PointsDeductMode.DEFAULT_OFF }
            pCheck("deduct_row_r12_surface_input_min_h84",
                deductRows.size == 6 && defaultDeduct != null && defaultDeduct.appliedCornerRadiusPx == dp(DesignTokens.RADIUS_INPUT) &&
                    defaultDeduct.appliedBgColor == p.surfaceInput && defaultDeduct.minimumHeight >= dp(DesignTokens.DEDUCT_ROW_MIN_HEIGHT) &&
                    defaultDeduct.currentMode == PointsDeductMode.DEFAULT_OFF && !defaultDeduct.switchView.isChecked,
                "count=${deductRows.size},mode=${defaultDeduct?.currentMode},r=${defaultDeduct?.appliedCornerRadiusPx}"
            )
            pCheck("deduct_row_six_modes_semantics", deductRows.size == 6 && run {
                val map = deductRows.associateBy { it.currentMode }
                map[PointsDeductMode.HIDDEN]?.visibility == View.GONE &&
                    map[PointsDeductMode.GATE_ONLY]?.switchView?.visibility == View.GONE &&
                    map[PointsDeductMode.CHECKING]?.switchView?.switchState == SwitchState.CHECKING &&
                    map[PointsDeductMode.ENABLED_ON]?.switchView?.isChecked == true &&
                    map[PointsDeductMode.BLOCKED]?.switchView?.isChecked == false &&
                    map[PointsDeductMode.BLOCKED]?.hintView?.text?.toString()?.contains("暂不能使用积分抵扣") == true
            }, "states=${deductRows.associate { it.currentMode to (it.switchView.switchState.name) }}")
            val d2P = d2WithPointsShell
            val d2N = d2NullPointsShell
            val textP = d2P?.let { allTextIn(it).joinToString("\n") } ?: ""
            val textN = d2N?.let { allTextIn(it).joinToString("\n") } ?: ""
            val deductInP = d2P?.let { s -> (0 until s.slotContainer.childCount).mapNotNull { i -> s.slotContainer.getChildAt(i) as? PointsDeductRowView } } ?: emptyList()
            val hasDeductInN = d2N?.let { s -> (0 until s.slotContainer.childCount).any { i -> s.slotContainer.getChildAt(i) is PointsDeductRowView } } ?: true
            val warnBeforeDeduct = run {
                val sc = d2P?.slotContainer ?: return@run false
                var lastNonDeductIndex = -1
                var deductIndex = -1
                for (i in 0 until sc.childCount) {
                    val ch = sc.getChildAt(i)
                    if (ch is PointsDeductRowView) {
                        deductIndex = i
                    } else {
                        if (ch !is com.lite.shower.ui.components.AccentNoteBlockView) lastNonDeductIndex = i
                    }
                }
                deductIndex > 0 && lastNonDeductIndex < deductIndex
            }
            pCheck("d2_points_insert_keeps_all_redlines_and_null_no_row",
                d2P != null && d2N != null && deductInP.size == 1 && !hasDeductInN && warnBeforeDeduct &&
                    textP.contains(SampleScreens.DEMO_SN) && !textP.contains("···") && textP.contains(SampleScreens.DEMO_SKU) &&
                    textP.contains("31.23042") && textP.contains("121.47370") && textP.contains("method=15") &&
                    textP.contains("非封顶价") && textP.contains("确认启动一次") && textP.contains("积分抵扣") &&
                    textP.contains("抵扣金额以结算为准") && !textP.contains("本次抵扣") ,
                "deductCount=${deductInP.size},nullHasRow=$hasDeductInN,redlinesOK=${textP.contains("method=15") && textP.contains("非封顶价")}"
            )
            pCheck("d2_points_hug_height_not_fixed_and_accent_borderstrong",
                d2P != null && d2P.findAccentBlock()?.appliedAccentColor == p.borderStrong &&
                    d2P.layoutParams.height == ViewGroup.LayoutParams.WRAP_CONTENT &&
                    d2P.minimumHeight == 0,
                "accentColor=${d2P?.findAccentBlock()?.appliedAccentColor} expect=${p.borderStrong} lpH=${d2P?.layoutParams?.height}"
            )
            pCheck("accent_note_default_still_brand", accentDefaultProbe == null || accentDefaultProbe?.appliedAccentColor == p.brand,
                "defaultAccent=${accentDefaultProbe?.appliedAccentColor} expectBrand=${p.brand}"
            )
            val ellipsizedPointsList = run {
                val pool = mutableListOf<View>()
                pool.addAll(pointsCards)
                pool.addAll(detailRows)
                pool.addAll(deductRows)
                pool.addAll(capsuleBtns)
                pool.addAll(compactPills)
                d2P?.let { pool.add(it) }
                pool.flatMap { allTextViews(it) }.filter { ellipsized(it) }.map { it.text.toString() }
            }
            val ellTv = pointsCards.flatMap { allTextViews(it) }.firstOrNull { ellipsized(it) }
            val tvInfo = ellTv?.let { "w=${it.width} lpW=${it.layoutParams?.width} textPx=${it.paint.measureText(it.text.toString())} padH=${it.paddingLeft + it.paddingRight}" } ?: ""
            pCheck("points_all_visible_texts_no_ellipsis", ellipsizedPointsList.isEmpty(), "ellipsized=${ellipsizedPointsList.size} ${ellipsizedPointsList.joinToString("/")} fontScale=${resources.configuration.fontScale} $tvInfo")
        }
        val allPoints = pPass
        if (allPoints && allB) {
            Log.i(logTagPoints, "POINTS_SELF_CHECK_ALL=PASS palette=${ThemeManager.current.id} ellipsized=0 :: ${pChecks.joinToString("; ")}")
        } else {
            Log.i(logTagPoints, "POINTS_SELF_CHECK_ALL=${if (allPoints) "PARTIAL_BASELINE_FAIL" else "FAIL"} palette=${ThemeManager.current.id} :: ${pChecks.joinToString("; ")}")
        }

        // ---- 优惠券专项自检（CouponCheck）----
        val cChecks = mutableListOf<String>()
        var cPass = true
        fun cCheck(name: String, pass: Boolean, detail: String) {
            if (!pass) cPass = false
            cChecks.add("$name=${if (pass) "PASS" else "FAIL"}($detail)")
        }
        if (couponTiles.isNotEmpty() || couponRows.isNotEmpty() || couponItems.isNotEmpty() || couponSelectorShell != null) {
            cCheck(
                "coupon_tile_geometry",
                couponTiles.size == 6 && couponTiles.all {
                    pxToDp(it.width.toFloat()) == DesignTokens.HOME_TILE_WIDTH && pxToDp(it.height.toFloat()) >= DesignTokens.HOME_TILE_MIN_HEIGHT
                },
                "count=${couponTiles.size},ws=${couponTiles.map { pxToDp(it.width.toFloat()) }},hs=${couponTiles.map { pxToDp(it.height.toFloat()) }}"
            )
            val expectedTileTexts = listOf(
                Triple("—", "加载中…", "查看明细 ›"),
                Triple("2", "张可用", "查看明细 ›"),
                Triple("0", "暂无可用优惠券", "查看明细 ›"),
                Triple("—", "登录后查看", "查看明细 ›"),
                Triple("—", "暂不可用 · 点击重试", null),
                Triple("—", "暂无可用优惠券", null)
            )
            val tileTextsOk = couponTiles.size == 6 && couponTiles.mapIndexed { i, t ->
                val exp = expectedTileTexts[i]
                val linkOk = if (exp.third == null) {
                    t.linkView.isGone && t.bottomSlot.isGone
                } else {
                    t.linkView.isVisible && t.linkView.text.toString() == exp.third
                }
                t.numberView.text.toString() == exp.first && t.subTextView.text.toString() == exp.second && linkOk
            }.all { it }
            val failedTile = couponTiles.getOrNull(4)
            val missingTile = couponTiles.getOrNull(5)
            cCheck(
                "coupon_tile_texts",
                tileTextsOk && failedTile?.isClickable == true && missingTile?.isClickable == false,
                "tileTextsOk=$tileTextsOk,failedClick=${failedTile?.isClickable},missingClick=${missingTile?.isClickable}"
            )
            cCheck(
                "coupon_row_geometry",
                couponRows.size == 3 && couponRows.all {
                    pxToDp(it.width.toFloat()) == DesignTokens.POINTS_DEDUCT_WIDTH && pxToDp(it.height.toFloat()) >= DesignTokens.DEDUCT_ROW_MIN_HEIGHT
                },
                "count=${couponRows.size},ws=${couponRows.map { pxToDp(it.width.toFloat()) }},hs=${couponRows.map { pxToDp(it.height.toFloat()) }}"
            )
            val rU = couponRows.getOrNull(0)
            val rS = couponRows.getOrNull(1)
            val rN = couponRows.getOrNull(2)
            val rowTextsOk = rU != null && rS != null && rN != null &&
                rU.subtitleView.text.toString() == "2 张可用" &&
                rU.hintView.text.toString() == "默认不使用 · 优惠金额以结算为准" &&
                rU.linkView.isVisible && rU.linkView.text.toString() == "去选择 ›" && rU.isClickable &&
                rS.subtitleView.text.toString() == "已选：-￥3（满 20 元可用）" &&
                rS.hintView.text.toString() == "优惠金额以结算为准" &&
                rS.linkView.isVisible && rS.linkView.text.toString() == "更换 ›" && rS.isClickable &&
                rN.subtitleView.text.toString() == "暂无可用优惠券" &&
                rN.hintView.text.toString() == "优惠金额以结算为准" &&
                rN.linkView.isGone && !rN.isClickable
            cCheck(
                "coupon_row_texts",
                rowTextsOk,
                "unselected=${rU?.subtitleView?.text}/${rU?.hintView?.text}/${rU?.linkView?.text};selected=${rS?.subtitleView?.text}/${rS?.hintView?.text}/${rS?.linkView?.text};none=${rN?.subtitleView?.text}/${rN?.hintView?.text}/${rN?.linkView?.visibility}/${rN?.isClickable}"
            )
            val itemUnavailable = couponItems.getOrNull(2)
            val itemSelUn = couponItems.getOrNull(3)
            val itemSelOn = couponItems.getOrNull(4)
            cCheck(
                "coupon_item_geometry",
                couponItems.size >= 5 && couponItems.all { pxToDp(it.width.toFloat()) == DesignTokens.POINTS_DEDUCT_WIDTH } &&
                    itemUnavailable != null && itemUnavailable.statusView.isVisible &&
                    itemUnavailable.statusView.text.toString() == "不可用" && !itemUnavailable.isClickable &&
                    itemSelUn != null && itemSelUn.radioView.isVisible && itemSelUn.isClickable &&
                    itemSelOn != null && itemSelOn.radioView.isVisible && itemSelOn.isClickable &&
                    itemSelOn.radioView.checkIcon.isVisible &&
                    itemSelUn.radioView.checkIcon.isGone,
                "count=${couponItems.size},ws=${couponItems.map { pxToDp(it.width.toFloat()) }},unavail=${itemUnavailable?.statusView?.text}/${itemUnavailable?.isClickable},selUn=${itemSelUn?.radioView?.checkIcon?.visibility},selOn=${itemSelOn?.radioView?.checkIcon?.visibility}"
            )
            val sel = couponSelectorShell
            if (sel != null) {
                val noneRow = findByTag(sel, "coupon_option_none")
                val noneRadio = findFirstRadio(noneRow)
                val opt0 = findByTag(sel, "coupon_option_0")
                val opt1 = findByTag(sel, "coupon_option_1")
                val opt2 = findByTag(sel, "coupon_option_2")
                val selTexts = allTextIn(sel)
                val shellW = pxToDp(sel.width.toFloat())
                val optionsOk = noneRow != null && pxToDp(noneRow.height.toFloat()) >= DesignTokens.COUPON_SELECTOR_OPTION_MIN_HEIGHT &&
                    noneRadio?.checkIcon?.isVisible == true &&
                    opt0 != null && opt1 != null && opt2 == null &&
                    pxToDp(opt0.height.toFloat()) >= DesignTokens.COUPON_SELECTOR_OPTION_MIN_HEIGHT &&
                    pxToDp(opt1.height.toFloat()) >= DesignTokens.COUPON_SELECTOR_OPTION_MIN_HEIGHT &&
                    findFirstRadio(opt0)?.checkIcon?.isGone == true &&
                    findFirstRadio(opt1)?.checkIcon?.isGone == true
                cCheck(
                    "coupon_selector_shell",
                    shellW == DesignTokens.MODAL_WIDTH && sel.titleView.text.toString() == "选择优惠券" &&
                        selTexts.contains("不使用优惠券") && selTexts.contains("默认不使用") &&
                        findByTag(sel, "coupon_selector_hint") != null &&
                        sel.leftButton?.text?.toString() == "取消" && sel.rightButton?.text?.toString() == "确定" &&
                        selTexts.none { it.contains("企鹅券") || it.contains("全额减免") } && optionsOk,
                    "w=${shellW}dp,title=${sel.titleView.text},noneSel=${noneRadio?.checkIcon?.visibility},opt0=${opt0 != null},opt1=${opt1 != null},opt2=${opt2 != null},noneH=${noneRow?.height?.let { pxToDp(it.toFloat()) }}"
                )
            }
            val echoSel = couponSelectorEchoShell
            if (echoSel != null) {
                val echoNoneRadio = findFirstRadio(findByTag(echoSel, "coupon_option_none"))
                val echoOpt0Radio = findFirstRadio(findByTag(echoSel, "coupon_option_0"))
                val echoOpt1Radio = findFirstRadio(findByTag(echoSel, "coupon_option_1"))
                cCheck(
                    "coupon_selector_echo_selected",
                    echoNoneRadio?.checkIcon?.isGone == true &&
                        echoOpt0Radio?.checkIcon?.isGone == true &&
                        echoOpt1Radio?.checkIcon?.isVisible == true,
                    "none=${echoNoneRadio?.checkIcon?.visibility},opt0=${echoOpt0Radio?.checkIcon?.visibility},opt1=${echoOpt1Radio?.checkIcon?.visibility}"
                )
            }
            val forbidden = listOf("立减", "省", "预计", "实付", "需支付", "优惠后合计", "最高抵扣", "领取", "领券", "立即使用", "去使用", "去下单", "购买", "删除")
            val boxTexts = allTextIn(couponSectionBox)
            val hits = forbidden.filter { w -> boxTexts.any { it.contains(w) } }
            val ellTargets = mutableListOf<android.view.View>()
            couponTiles.forEach { ellTargets.add(it) }
            couponRows.forEach { ellTargets.add(it) }
            couponItems.forEach { ellTargets.add(it) }
            couponSelectorShell?.let { ellTargets.add(it) }
            val ellList = ellTargets.flatMap { allTextViews(it) }.filter { ellipsized(it) }.map { it.text.toString() }
            cCheck(
                "coupon_forbidden_words",
                hits.isEmpty() && ellList.isEmpty(),
                "hits=$hits,ellipsized=${ellList.size}${if (ellList.isNotEmpty()) " -> " + ellList.take(4).joinToString("/") else ""}"
            )
            Log.i(
                logTagCoupon,
                "COUPON_SELF_CHECK_ALL=${if (cPass) "PASS" else "FAIL"} palette=${ThemeManager.current.id} :: ${cChecks.joinToString("; ")}"
            )
        }

        if (homeTileInstances.isNotEmpty()) {
            val hChecks = mutableListOf<String>()
            var hPass = true
            fun hCheck(name: String, pass: Boolean, detail: String) {
                if (!pass) hPass = false
                hChecks.add("$name=${if (pass) "PASS" else "FAIL"}($detail)")
            }
            fun containsButton(v: View): Boolean {
                if (v is android.widget.Button) return true
                if (v is ViewGroup) {
                    for (i in 0 until v.childCount) if (containsButton(v.getChildAt(i))) return true
                }
                return false
            }
            val p = ThemeManager.current
            hCheck("hometile_min_h172_pad16", homeTileInstances.all { t ->
                pxToDp(t.minimumHeight.toFloat()) >= 172 && pxToDp(t.paddingLeft.toFloat()) == 16 && pxToDp(t.paddingTop.toFloat()) == 16
            }, "minHs=${homeTileInstances.map { pxToDp(it.minimumHeight.toFloat()) }},hs=${homeTileInstances.map { pxToDp(it.height.toFloat()) }}")
            hCheck("hometile_r20_surface_no_border", homeTileInstances.all { it.appliedCornerRadiusPx == dp(DesignTokens.RADIUS_CARD) }, "r=${DesignTokens.RADIUS_CARD},expected=$p")
            hCheck("hometile_no_inner_button_and_clickable", homeTileInstances.all { !containsButton(it) && it.isClickable && it.hasOnClickListeners() }, "count=${homeTileInstances.size}")
            val beforeClick = homeTileClickedCount
            homeTileInstances.forEach { it.performClick() }
            hCheck("hometile_whole_card_click_callback", homeTileClickedCount == beforeClick + homeTileInstances.size, "callbacks=${homeTileClickedCount - beforeClick}")
            val largeFont = resources.configuration.fontScale >= 1.5f
            hCheck("hometile_hug_and_no_ellipsis", homeTileInstances.all { pxToDp(it.height.toFloat()) >= if (largeFont) 172 else 0 } &&
                homeTileInstances.flatMap { allTextViews(it) }.none { ellipsized(it) },
                "fontScale=${resources.configuration.fontScale},hs=${homeTileInstances.map { pxToDp(it.height.toFloat()) }}")
            hCheck("hometile_subtext_visible", homeTileInstances.all { t ->
                t.subTextView.text.isNotEmpty() && t.subTextView.lineCount >= 1 &&
                    t.subTextView.height > 0 && t.subTextView.visibility == View.VISIBLE
            }, "fontScale=${resources.configuration.fontScale},lines=${homeTileInstances.map { it.subTextView.lineCount }},hs=${homeTileInstances.map { it.subTextView.height }}")
            Log.i("HomeTileCheck", "HOMETILE_SELF_CHECK_ALL=${if (hPass) "PASS" else "FAIL"} palette=${p.id} fontScale=${resources.configuration.fontScale} :: ${hChecks.joinToString("; ")}")
        }
    }

    private fun makeLabel(text: CharSequence, sp: Float, bold: Boolean = false): AppCompatTextView =
        AppCompatTextView(this).apply {
            this.text = text
            textSize = sp
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            includeFontPadding = false
            TextViewCompat.setLineHeight(this, dp(((sp + 7f) * resources.configuration.fontScale).toInt()))
            bindPalette { p -> setTextColor(if (bold) p.textPrimary else p.textMuted) }
        }

    private fun addGroupTitle(root: LinearLayout, title: String) {
        val tv = UiCards.sectionHeader(this, title)
        tv.minimumHeight = dp(DesignTokens.HEIGHT_SECTION_HEADER)
        if (resources.configuration.fontScale > 1f) { tv.maxLines = 2; tv.setSingleLine(false) }
        if (sectionHeaderInstance == null) sectionHeaderInstance = tv
        root.addView(tv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(20)
            bottomMargin = dp(4)
        })
    }

    private fun lpTop(topMarginDp: Int = 8): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(topMarginDp)
        }

    private fun lpInputRow(topMarginDp: Int): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(topMarginDp)
        }

    private fun headerLp(topMarginDp: Int): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(topMarginDp)
        }

    private fun ellipsized(tv: TextView): Boolean {
        if (tv.visibility != View.VISIBLE || tv.width <= 0) return false
        val l = tv.layout ?: return false
        for (i in 0 until l.lineCount) {
            if (l.getEllipsisCount(i) > 0) return true
        }
        return false
    }

    private fun wrapHeader(h: View): View {
        if (resources.configuration.fontScale <= 1.0f) return h
        return FrameLayout(this).apply { addView(h) }
    }

    private fun scaledH(baseDp: Int): Int =
        (baseDp * resources.configuration.fontScale).let { dp(it.toInt().coerceAtLeast(baseDp)) }
}
