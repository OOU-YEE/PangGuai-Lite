package com.lite.shower.ui.components

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.view.ViewCompat
import androidx.core.widget.TextViewCompat
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.ThemeManager
import com.lite.shower.ui.theme.ThemePalette
import com.lite.shower.ui.theme.bindPalette
import com.lite.shower.ui.theme.dp
import com.lite.shower.ui.screens.FixLogic

/**
 * ModalShell 公共弹窗外壳（Comp/ModalShell 14:1078）：
 * 宽 358dp、圆角 20dp、p.surface 底、padding 20dp、子项间距 14dp、高度 WRAP_CONTENT（不固定高度压字）。
 * D1 场景通过 showCloseButton=false + cancelable=false 预留（无关闭叉、不可点遮罩关闭）。
 */
class ModalShellView(context: Context) : LinearLayout(context) {
    val headerRow: FrameLayout = FrameLayout(context)
    val titleView: AppCompatTextView = AppCompatTextView(context)
    private val closeIcon: TintedVectorImageView = TintedVectorImageView(context, BasicIconType.CLOSE)
    val closeButton: FrameLayout = FrameLayout(context)
    val slotContainer: LinearLayout = LinearLayout(context)
    private val buttonsRow: LinearLayout = LinearLayout(context)
    var leftButton: UiBtnView? = null
        private set
    var rightButton: UiBtnView? = null
        private set

    init {
        orientation = VERTICAL
        val pad = context.dp(DesignTokens.MODAL_PADDING)
        setPadding(pad, pad, pad, pad)
        layoutParams = ViewGroup.MarginLayoutParams(
            context.dp(DesignTokens.MODAL_WIDTH),
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        minimumWidth = 0
        clipToOutline = true

        titleView.apply {
            textSize = DesignTokens.TEXT_SIZE_HEADER_TITLE
            setTypeface(Typeface.DEFAULT_BOLD)
            includeFontPadding = false
            maxLines = 2
            TextViewCompat.setLineHeight(this, context.dp(DesignTokens.MODAL_TITLE_LINE_HEIGHT * resources.configuration.fontScale))
        }
        headerRow.addView(titleView, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.START or Gravity.CENTER_VERTICAL
        ).apply { marginEnd = context.dp(DesignTokens.MODAL_CLOSE_SIZE + DesignTokens.SPACING_CARD_INNER) })
        val closeSize = context.dp(DesignTokens.MODAL_CLOSE_SIZE)
        closeIcon.setTintOverride(null)
        closeButton.isClickable = true
        closeButton.isFocusable = true
        closeButton.contentDescription = "关闭"
        val iconInner = context.dp(DesignTokens.MODAL_CLOSE_ICON_SIZE)
        closeButton.addView(closeIcon, FrameLayout.LayoutParams(iconInner, iconInner, Gravity.CENTER))
        headerRow.addView(closeButton, FrameLayout.LayoutParams(closeSize, closeSize, Gravity.END or Gravity.CENTER_VERTICAL))
        headerRow.minimumHeight = closeSize
        addView(headerRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        slotContainer.orientation = VERTICAL
        val slotLp = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.dp(DesignTokens.MODAL_ITEM_SPACING)
        }
        addView(slotContainer, slotLp)

        buttonsRow.orientation = HORIZONTAL
        val btnRowLp = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.dp(DesignTokens.MODAL_ITEM_SPACING)
        }
        addView(buttonsRow, btnRowLp)

        bindPalette { p -> applyPalette(p) }
    }

    fun configureShell(
        titleText: CharSequence,
        showCloseButton: Boolean = true,
        onCloseClick: (() -> Unit)? = null
    ): ModalShellView {
        titleView.text = titleText
        closeButton.visibility = if (showCloseButton) View.VISIBLE else View.GONE
        closeButton.setOnClickListener { onCloseClick?.invoke() }
        (titleView.layoutParams as FrameLayout.LayoutParams).marginEnd =
            if (showCloseButton) context.dp(DesignTokens.MODAL_CLOSE_SIZE + DesignTokens.SPACING_CARD_INNER) else 0
        return this
    }

    fun addSlotView(view: View, topSpacingDp: Int = DesignTokens.MODAL_CONTENT_ITEM_GAP): View {
        val lp = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = if (slotContainer.childCount == 0) 0 else context.dp(topSpacingDp)
        }
        slotContainer.addView(view, lp)
        return view
    }

    fun setButtons(
        leftText: CharSequence,
        rightText: CharSequence,
        onLeft: (() -> Unit)?,
        onRight: (() -> Unit)?,
        rightType: BtnType = BtnType.PRIMARY
    ): Pair<UiBtnView, UiBtnView> {
        buttonsRow.removeAllViews()
        buttonsRow.visibility = View.VISIBLE
        val left = UiButtons.secondary(context, leftText) { onLeft?.invoke() }
        val right = UiButtons.btn(context, rightType, BtnState.DEFAULT, rightText) { onRight?.invoke() }
        leftButton = left
        rightButton = right
        if (resources.configuration.fontScale > 1.3f) {
            buttonsRow.orientation = VERTICAL
            buttonsRow.addView(left, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            buttonsRow.addView(right, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = context.dp(DesignTokens.MODAL_BUTTON_GAP)
            })
        } else {
            buttonsRow.orientation = HORIZONTAL
            buttonsRow.addView(left, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
            buttonsRow.addView(right, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = context.dp(DesignTokens.MODAL_BUTTON_GAP)
            })
        }
        left.textSize = DesignTokens.TEXT_SIZE_CARD_BODY + 1f // 14sp，对齐 Pixso ModalContent 按钮 override fontSize=14
        right.textSize = DesignTokens.TEXT_SIZE_CARD_BODY + 1f
        val btnPadH = context.dp(DesignTokens.PADDING_BUTTON_SM_X)
        left.setPadding(btnPadH, 0, btnPadH, 0)
        right.setPadding(btnPadH, 0, btnPadH, 0)
        left.minimumHeight = context.dp(DesignTokens.HEIGHT_BUTTON)
        right.minimumHeight = context.dp(DesignTokens.HEIGHT_BUTTON)
        return Pair(left, right)
    }

    fun clearButtons() {
        buttonsRow.removeAllViews()
        buttonsRow.visibility = View.GONE
        leftButton = null
        rightButton = null
    }

    fun applyPalette(p: ThemePalette) {
        val pad = context.dp(DesignTokens.MODAL_PADDING)
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = context.dp(DesignTokens.RADIUS_MODAL).toFloat()
            setColor(p.surface)
        }
        setPadding(pad, pad, pad, pad)
        titleView.setTextColor(p.textPrimary)
        closeIcon.setTintOverride(p.textMuted)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desiredW = context.dp(DesignTokens.MODAL_WIDTH)
        val specMode = View.MeasureSpec.getMode(widthMeasureSpec)
        val specSize = View.MeasureSpec.getSize(widthMeasureSpec)
        val targetW = if (specMode == View.MeasureSpec.UNSPECIFIED || specSize <= 0) {
            desiredW
        } else {
            FixLogic.modalTargetWidthPx(specSize, desiredW)
        }
        super.onMeasure(
            View.MeasureSpec.makeMeasureSpec(targetW, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
    }

    companion object {
        fun paramCard(context: Context, lines: List<String>, usePageBg: Boolean = false): View {
            val box = LinearLayout(context).apply {
                orientation = VERTICAL
                val ph = context.dp(DesignTokens.MODAL_PARAM_PADDING_H)
                val pv = context.dp(DesignTokens.MODAL_PARAM_PADDING_V)
                setPadding(ph, pv, ph, pv)
                tag = if (usePageBg) "modal_param_page" else "modal_param_input"
            }
            lines.forEachIndexed { idx, line ->
                val tv = AppCompatTextView(context).apply {
                    text = line
                    textSize = DesignTokens.MODAL_PARAM_TEXT_SIZE
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    includeFontPadding = false
                    TextViewCompat.setLineHeight(this, context.dp(DesignTokens.MODAL_PARAM_LINE_HEIGHT * resources.configuration.fontScale))
                    tag = "modal_param_text"
                }
                box.addView(tv, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    if (idx > 0) topMargin = context.dp(DesignTokens.MODAL_PARAM_GAP)
                })
            }
            box.bindPalette { p ->
                val isPageBg = box.tag == "modal_param_page"
                box.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = context.dp(DesignTokens.MODAL_RADIUS_PARAM).toFloat()
                    setColor(if (isPageBg) p.pageBg else p.surfaceInput)
                }
                for (i in 0 until box.childCount) {
                    (box.getChildAt(i) as? AppCompatTextView)?.setTextColor(p.textPrimary)
                }
            }
            return box
        }

        /** 按公共 tag 取 paramCard 的文本行，避免页面依赖子 View 下标。 */
        fun paramCardTextViews(card: View): List<TextView> {
            val out = ArrayList<TextView>()
            fun collect(view: View) {
                if (view is TextView && view.tag == "modal_param_text") out.add(view)
                if (view is ViewGroup) {
                    for (i in 0 until view.childCount) collect(view.getChildAt(i))
                }
            }
            collect(card)
            return out
        }

        fun warningBox(context: Context, text: CharSequence): View {
            val box = LinearLayout(context).apply {
                orientation = VERTICAL
                val ph = context.dp(DesignTokens.MODAL_PARAM_PADDING_H)
                val pv = context.dp(DesignTokens.MODAL_PARAM_PADDING_V)
                setPadding(ph, pv, ph, pv)
            }
            val tv = AppCompatTextView(context).apply {
                this.text = text
                textSize = DesignTokens.MODAL_WARNING_TEXT_SIZE
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                includeFontPadding = false
                TextViewCompat.setLineHeight(this, context.dp(DesignTokens.MODAL_WARNING_LINE_HEIGHT * resources.configuration.fontScale))
            }
            box.addView(tv)
            box.bindPalette { p ->
                val strokeColor = Color.argb(
                    (DesignTokens.MODAL_WARNING_ALPHA * 255f).toInt(),
                    Color.red(p.danger), Color.green(p.danger), Color.blue(p.danger)
                )
                box.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = context.dp(DesignTokens.MODAL_RADIUS_WARNING).toFloat()
                    setColor(p.dangerSoft)
                    setStroke(context.dp(DesignTokens.MODAL_WARNING_STROKE), strokeColor)
                }
                tv.setTextColor(p.dangerText)
            }
            return box
        }
    }
}

data class D2DialogSpec(
    val title: String = "确认启动淋浴？",
    val fullSn: String,
    val deviceName: String,
    val outletText: String,
    val skuId: String,
    val latitude: Double,
    val longitude: Double,
    val referencePriceText: String,
    val methodText: String = "method=15",
    val confirmText: String = "确认启动一次",
    val cancelText: String = "取消",
    val pointsSpec: PointsDeductSpec? = null,
    val onConfirm: () -> Unit,
    val onCancel: () -> Unit
)

data class D4DialogSpec(
    val fullSn: String,
    val deviceName: String,
    val outletText: String,
    val skuId: String,
    val supportAppUserFinish: Boolean = true,
    val confirmText: String = "确认远程结束",
    val cancelText: String = "取消",
    val onConfirm: () -> Unit,
    val onCancel: () -> Unit
)

/**
 * 统一弹窗控制器：支持 OverlayHost 内嵌模式（遮罩位于底部轨道图层下方）与全屏 Dialog 模式（D1 预留）。
 * 两者均随当前 ThemeManager Palette 原地换肤。
 */
class ModalController(private val context: Context) {
    private data class OverlayEntry(
        val view: FrameLayout,
        val shell: ModalShellView,
        val kind: String,
        val onCancelCallback: (() -> Unit)?,
        val updateScrimBounds: () -> Unit
    )

    private val overlayStack: ArrayDeque<OverlayEntry> = ArrayDeque()
    private var dialogShell: ModalShellView? = null
    private var dialogKind: String? = null
    private var dialogCancel: (() -> Unit)? = null

    var overlayView: FrameLayout? = null
        private set
    var shellView: ModalShellView? = null
        private set
    var dialog: Dialog? = null
        private set
    var activeKind: String? = null
        private set

    private var onCancelCallback: (() -> Unit)? = null

    private fun syncPublicFields() {
        val top = overlayStack.lastOrNull()
        if (top != null) {
            overlayView = top.view
            shellView = top.shell
            activeKind = top.kind
            onCancelCallback = top.onCancelCallback
        } else {
            overlayView = null
            shellView = dialogShell
            activeKind = dialogKind
            onCancelCallback = dialogCancel
        }
    }

    fun isShowing(): Boolean = overlayStack.isNotEmpty() || dialog?.isShowing == true

    /** 栈内任一层（含被隐藏的下层）是否存在指定 kind。 */
    fun hasOverlayKind(kind: String): Boolean = overlayStack.any { it.kind == kind }

    fun showInOverlay(
        parent: ViewGroup,
        insertIndex: Int,
        shell: ModalShellView,
        cancelableOutside: Boolean,
        kind: String,
        onCancel: (() -> Unit)?
    ) {
        dismissAll(notifyCallback = false)
        val entry = buildOverlayEntry(parent, insertIndex, shell, cancelableOutside, kind, onCancel)
        overlayStack.addLast(entry)
        syncPublicFields()
    }

    /**
     * 在现有 overlay 之上叠加一层（38A 选券层叠在 D2 之上）：
     * 旧栈顶 INVISIBLE 保留状态，新层插入旧栈顶之后且在 dock_layer 之前（底部轨道保持可点）。
     */
    fun pushOverlay(
        parent: ViewGroup,
        shell: ModalShellView,
        cancelableOutside: Boolean,
        kind: String,
        onCancel: (() -> Unit)?
    ): Boolean {
        val top = overlayStack.lastOrNull() ?: return false
        val topIndex = parent.indexOfChild(top.view)
        if (topIndex < 0) return false
        var insertIndex = topIndex + 1
        val dockIndex = (0 until parent.childCount).firstOrNull { parent.getChildAt(it).tag == "dock_layer" } ?: parent.childCount
        if (insertIndex > dockIndex) insertIndex = dockIndex
        val entry = buildOverlayEntry(parent, insertIndex, shell, cancelableOutside, kind, onCancel)
        top.view.visibility = View.INVISIBLE
        overlayStack.addLast(entry)
        syncPublicFields()
        return true
    }

    /** 移除栈顶 overlay（不触发任何 onCancel 回调）；若仍有下层则恢复可见与公开字段。 */
    fun popOverlay(): Boolean {
        val top = overlayStack.removeLastOrNull() ?: return false
        (top.view.parent as? ViewGroup)?.removeView(top.view)
        val restored = overlayStack.lastOrNull()
        if (restored != null) {
            restored.view.visibility = View.VISIBLE
            syncPublicFields()
            restored.updateScrimBounds()
            restored.view.post(restored.updateScrimBounds)
        } else {
            syncPublicFields()
        }
        return true
    }

    private fun buildOverlayEntry(
        parent: ViewGroup,
        insertIndex: Int,
        shell: ModalShellView,
        cancelableOutside: Boolean,
        kind: String,
        onCancel: (() -> Unit)?
    ): OverlayEntry {
        val ov = FrameLayout(context).apply {
            tag = "modal_overlay"
            isClickable = true
            isFocusable = true
        }
        val lp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        parent.addView(ov, insertIndex.coerceIn(0, parent.childCount), lp)

        val centerBox = FrameLayout(context).apply {
            tag = "modal_scrim_box"
            isClickable = true
            bindPalette { p -> background = ColorDrawable(p.scrim) }
        }
        ov.addView(centerBox, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, Gravity.TOP))
        val modalScroll = android.widget.ScrollView(context).apply {
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        }
        modalScroll.addView(shell, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        ))
        centerBox.addView(modalScroll, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ))
        centerBox.isClickable = true
        centerBox.setOnClickListener {
            if (cancelableOutside) triggerCancel()
        }
        ov.setOnClickListener {
            if (cancelableOutside) triggerCancel()
        }
        val updateScrimBounds = {
            val fullH = ov.height
            if (FixLogic.shouldUpdateScrimBounds(overlayView === ov, fullH, fullH)) {
                // 精确对齐父容器中 dock_layer（底部轨道宿主）的顶缘；找不到时退回 778/844 比例
                var dockTop = (fullH * (DesignTokens.OVERLAY_DESIGN_HEIGHT.toFloat() / DesignTokens.PHONE_DESIGN_HEIGHT)).toInt()
                findTrackTopInOverlay(parent, ov)?.let { trackTopInOv -> if (trackTopInOv > 0) dockTop = trackTopInOv }
                (centerBox.layoutParams as FrameLayout.LayoutParams).height = dockTop.coerceIn(1, fullH)
                centerBox.layoutParams = centerBox.layoutParams
                val availW = if (ov.width > 0) ov.width else context.resources.displayMetrics.widthPixels
                modalScroll.measure(
                    View.MeasureSpec.makeMeasureSpec(availW, View.MeasureSpec.AT_MOST),
                    View.MeasureSpec.makeMeasureSpec(dockTop, View.MeasureSpec.AT_MOST)
                )
                if (shell.measuredHeight > dockTop - context.dp(8)) {
                    val lpS = shell.layoutParams as FrameLayout.LayoutParams
                    lpS.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    lpS.topMargin = context.dp(4)
                    shell.layoutParams = lpS
                }
            }
        }
        ov.post(updateScrimBounds)
        parent.post(updateScrimBounds)
        shell.post(updateScrimBounds)
        return OverlayEntry(ov, shell, kind, onCancel, updateScrimBounds)
    }

    /**
     * 返回底部轨道顶缘相对 overlay 自身窗口坐标的 y 值。
     * T9：rootFrame 加 top padding 后 overlay 不再与 parent 同起点，基准必须取 overlay 自身
     * getLocationInWindow，否则 centerBox 高度会多出 topSafe；旧系统 padding=0 时与旧口径等价。
     */
    private fun findTrackTopInOverlay(parent: ViewGroup, overlay: View): Int? {
        val ovLoc = IntArray(2)
        overlay.getLocationInWindow(ovLoc)
        for (i in 0 until parent.childCount) {
            val child = parent.getChildAt(i)
            if (child is com.lite.shower.ui.components.ControlBarView) {
                val loc = IntArray(2)
                child.getLocationInWindow(loc)
                return (loc[1] - ovLoc[1]) + child.trackView.top
            }
            if (child.tag == "dock_layer" && child is ViewGroup) {
                for (j in 0 until child.childCount) {
                    val sub = child.getChildAt(j)
                    if (sub is com.lite.shower.ui.components.ControlBarView) {
                        val loc = IntArray(2)
                        sub.getLocationInWindow(loc)
                        return (loc[1] - ovLoc[1]) + sub.trackView.top
                    }
                }
            }
        }
        return null
    }

    fun triggerCancel() {
        val cb = overlayStack.lastOrNull()?.onCancelCallback ?: onCancelCallback
        dismissOverlay(notifyCallback = false)
        cb?.invoke()
    }

    fun dismissOverlay(notifyCallback: Boolean = false) {
        val topCancel = overlayStack.lastOrNull()?.onCancelCallback
        while (overlayStack.isNotEmpty()) {
            val entry = overlayStack.removeLast()
            (entry.view.parent as? ViewGroup)?.removeView(entry.view)
        }
        if (dialog == null) {
            overlayView = null
            shellView = null
            activeKind = null
            onCancelCallback = null
        } else {
            syncPublicFields()
        }
        if (notifyCallback) topCancel?.invoke()
    }

    /**
     * 全屏 Dialog 模式：D1 预留 cancelable=false + showCloseButton=false；遮罩铺满可视区。
     * 系统返回：cancelable=true 时关闭并回调 onBackCancel；cancelable=false 时由 onNonCancelableBack 显式决定（D1 取消按钮语义）。
     */
    fun showDialog(
        shell: ModalShellView,
        cancelable: Boolean,
        kind: String,
        onCancel: (() -> Unit)? = null,
        onNonCancelableBack: (() -> Unit)? = null
    ): Dialog {
        dismissAll(notifyCallback = false)
        dialogShell = shell
        dialogKind = kind
        dialogCancel = onCancel
        syncPublicFields()

        val screenW = context.resources.displayMetrics.widthPixels
        val padH = FixLogic.modalDialogHorizontalPaddingPx(
            screenWidthPx = screenW,
            basePadPx = context.dp(DesignTokens.SPACING_PAGE_X),
            density = context.resources.displayMetrics.density
        )
        val fullScreenContainer = FrameLayout(context).apply {
            setPadding(padH, 0, padH, 0)
            bindPalette { p -> background = ColorDrawable(p.scrim) }
        }
        // T9：Dialog 独立 Window 同样按系统实际下发 insets 避让；insets=0 时与原布局一致。
        ViewCompat.setOnApplyWindowInsetsListener(fullScreenContainer) { v, insets ->
            v.setPadding(padH, SafeAreaInsets.topPx(insets), padH, SafeAreaInsets.navBottomPx(insets))
            insets
        }
        val dialogScroll = android.widget.ScrollView(context).apply {
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        }
        dialogScroll.addView(shell, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        ))
        fullScreenContainer.addView(
            dialogScroll,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        fullScreenContainer.setOnClickListener {
            if (cancelable) {
                dialog?.dismiss()
                onCancel?.invoke()
            }
        }
        shell.isClickable = true
        shell.setOnClickListener { }

        val d = Dialog(context)
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        d.setContentView(fullScreenContainer)
        d.setCancelable(cancelable)
        d.setOnKeyListener { _, keyCode, event ->
            if (keyCode == android.view.KeyEvent.KEYCODE_BACK && event.action == android.view.KeyEvent.ACTION_UP) {
                if (cancelable) {
                    d.dismiss()
                    onCancel?.invoke()
                } else {
                    onNonCancelableBack?.invoke()
                }
                true
            } else false
        }
        d.setOnDismissListener {
            if (dialog === d) {
                dialog = null
                dialogShell = null
                dialogKind = null
                dialogCancel = null
                syncPublicFields()
            }
        }
        dialog = d
        d.show()
        d.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setDimAmount(0f)
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        return d
    }

    fun dismissAll(notifyCallback: Boolean = false) {
        dismissOverlay(notifyCallback = false)
        dialog?.setOnDismissListener(null)
        dialog?.dismiss()
        dialog = null
        dialogShell = null
        dialogKind = null
        dialogCancel = null
        overlayView = null
        shellView = null
        activeKind = null
        onCancelCallback = null
    }
}

object AppDialogs {
    fun buildD2Shell(ctx: Context, spec: D2DialogSpec, closeAction: () -> Unit): ModalShellView {
        val shell = ModalShellView(ctx).configureShell(spec.title, showCloseButton = true, onCloseClick = closeAction)
        val coord = String.format(java.util.Locale.US, "%.5f, %.5f", spec.latitude, spec.longitude)
        shell.addSlotView(
            ModalShellView.paramCard(
                ctx,
                listOf(
                    "设备 SN：${spec.fullSn}（${spec.deviceName}）",
                    "出水口：${spec.outletText}（${spec.skuId}）",
                    "现场坐标：$coord"
                )
            )
        )
        shell.addSlotView(
            UiCards.accentNote(
                ctx,
                "确认后将执行\n1. 绑定支付宝免密渠道（${spec.methodText}）\n2. 发起远程解锁下单，向所选出水口发送指令\n3. 设备出水后自动计费，结束后免密自动扣款",
                accentColorSlot = { p -> p.borderStrong }
            )
        )
        val warningView = shell.addSlotView(
            ModalShellView.warningBox(
                ctx,
                "请确认你就在该设备旁，且使用本人账号操作。参考价（${spec.referencePriceText}）非封顶价，实际以支付宝账单为准。"
            )
        )
        val pointsSpec = spec.pointsSpec
        if (pointsSpec != null && pointsSpec.mode != PointsDeductMode.HIDDEN) {
            val deductRow = PointsWidgets.deductRow(ctx, pointsSpec)
            val insertPos = (shell.slotContainer.indexOfChild(warningView) + 1).coerceAtLeast(0)
            shell.slotContainer.addView(deductRow, insertPos, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = ctx.dp(DesignTokens.MODAL_ITEM_SPACING) })
        }
        shell.setButtons(spec.cancelText, spec.confirmText, spec.onCancel, spec.onConfirm, rightType = BtnType.PRIMARY)
        return shell
    }

    fun buildD4Shell(ctx: Context, spec: D4DialogSpec, closeAction: () -> Unit): ModalShellView {
        val shell = ModalShellView(ctx).configureShell("确认远程结束热水？", showCloseButton = true, onCloseClick = closeAction)
        shell.addSlotView(
            ModalShellView.paramCard(
                ctx,
                listOf(
                    "设备 SN：${spec.fullSn}（${spec.deviceName}）",
                    "出水口：${spec.outletText}（${spec.skuId}）"
                )
            )
        )
        shell.addSlotView(
            UiCards.accentNote(
                ctx,
                "结束后的扣费与生效说明\n1. 立即向当前设备发送停止出水指令\n2. 结束后按实际用水由支付宝免密结算\n3. 指令受理后仍需你现场确认已停止出水"
            )
        )
        val baseWarn = "提示：若该设备不支持 App 远程停止或指令失败，请直接长按机身物理结束键。"
        val extraWarn = if (!spec.supportAppUserFinish) "当前设备/渠道不支持 App 远程结束确认，请务必现场确认水流。" else ""
        shell.addSlotView(ModalShellView.warningBox(ctx, baseWarn + extraWarn))
        shell.setButtons(spec.cancelText, spec.confirmText, spec.onCancel, spec.onConfirm, rightType = BtnType.DANGER)
        return shell
    }
}
