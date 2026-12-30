package com.lite.shower.ui.screens

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.TextView
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import com.lite.shower.data.CouponDataSource
import com.lite.shower.data.DeviceStore
import com.lite.shower.data.OrdersDataSource
import com.lite.shower.data.PointsRepository
import com.lite.shower.data.QiekjClient
import com.lite.shower.data.QiekjCouponDataSource
import com.lite.shower.data.QiekjOrdersDataSource
import com.lite.shower.data.QiekjPointsDataSource
import com.lite.shower.data.SavedDevice
import com.lite.shower.session.SessionState
import com.lite.shower.ui.components.BasicIconType
import com.lite.shower.ui.components.CouponTileSpec
import com.lite.shower.ui.components.CouponTileView
import com.lite.shower.ui.components.CouponWidgets
import com.lite.shower.ui.components.HomeTileView
import com.lite.shower.ui.components.HomeTiles
import com.lite.shower.ui.components.PageHeaders
import com.lite.shower.ui.components.StatusTone
import com.lite.shower.ui.components.StatusWidgets
import com.lite.shower.ui.components.ThemeCards
import com.lite.shower.ui.components.UiButtons
import com.lite.shower.ui.components.UiCards
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.bindPalette
import com.lite.shower.ui.theme.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

data class HomeActions(
    val onOpenSettings: () -> Unit,
    val onOpenPoints: () -> Unit,
    val onOpenLogin: () -> Unit,
    val onOpenDevices: () -> Unit,
    val onAddDeviceScan: () -> Unit,
    val onOpenOrders: () -> Unit = {},
    val onOpenCoupons: () -> Unit = {}
)

/**
 * 01 常规主页 / 09 首启未添加设备态。
 * 页面只根据 DeviceStore.defaultDevice() 自动切换；不承载配置表单或扫码主入口（09 例外）。
 */
class HomeScreen(
    private val context: Context,
    private val deviceStore: DeviceStore,
    private val hasToken: () -> Boolean,
    private val actions: HomeActions,
    private val tokenProvider: () -> String = { "" },
    private val scope: CoroutineScope? = null,
    private val ordersSource: OrdersDataSource? = null,
    private val nowMsProvider: () -> Long = { System.currentTimeMillis() },
    private val pointsRepository: PointsRepository? = null,
    private val couponSource: CouponDataSource? = null
) : Screen {
    override val rootView: FrameLayout = FrameLayout(context).apply {
        tag = "home_screen"
        bindPalette { p -> setBackgroundColor(p.pageBg) }
    }

    private var lastKey: String = ""
    private var disposed: Boolean = false
    private val effectiveScope: CoroutineScope? get() = scope
    private val source: OrdersDataSource get() =
        OrdersDataSource.debugOverride() ?: ordersSource ?: QiekjOrdersDataSource(tokenProvider)

    private val ordersController by lazy {
        HomeOrdersFetchController(
            scopeProvider = { effectiveScope },
            hasDefaultDevice = { deviceStore.defaultDevice() != null },
            tokenProvider = { tokenProvider() },
            nowMsProvider = { nowMsProvider() },
            sourceProvider = { source },
            disposedProvider = { disposed },
            initialLoggedIn = hasToken(),
            onChanged = { applyHomeOrdersToViews() }
        )
    }
    private val homeOrders: HomeOrdersSnapshot get() = ordersController.homeOrders
    private val couponSourceProvider: () -> CouponDataSource = {
        CouponDataSource.debugOverride() ?: couponSource ?: QiekjCouponDataSource(tokenProvider)
    }
    private val couponIdentityClient: QiekjClient by lazy { QiekjClient() }
    private val couponController by lazy {
        HomeCouponFetchController(
            scopeProvider = { effectiveScope },
            hasDefaultDevice = { deviceStore.defaultDevice() != null },
            deviceProvider = { deviceStore.defaultDevice() },
            tokenProvider = { tokenProvider() },
            nowMsProvider = { nowMsProvider() },
            sourceProvider = { couponSourceProvider() },
            disposedProvider = { disposed },
            initialLoggedIn = hasToken(),
            onChanged = { applyHomeCouponsToViews() },
            identityResolver = { goodsId, token ->
                couponIdentityClient.couponIdentity(goodsId, tokenOverride = token)
            },
            onIdentityResolved = { sn, identity ->
                deviceStore.updateCouponIdentity(
                    sn = sn,
                    orgId = identity.orgId,
                    categoryCode = identity.categoryCode,
                    goodsId = identity.goodsId
                )
            }
        )
    }
    private var couponTileView: CouponTileView? = null
    private var lastUsedView: TextView? = null
    private var ordersTileView: HomeTileView? = null
    private var pointsTileView: HomeTileView? = null
    private var pointsNumber: String = "—"
    private var pointsSub: String = "积分服务即将上线"
    private var pointsBottom: String = "暂未开通"
    private var lastPointsToken: String? = null
    private var pointsFetchAtMs: Long = 0L
    private var pointsListenerAttached: Boolean = false
    private val effectivePointsRepo: PointsRepository by lazy {
        pointsRepository ?: PointsRepository.getInstance(context, tokenProvider)
    }
    private val pointsListener: (PointsSnapshot) -> Unit = { snap ->
        if (!disposed && hasToken()) applyHomePointsModel(homePointsTileModel(snap.copy(loggedIn = true)))
    }

    override fun onShown() {
        disposed = false
        attachPointsListener()
    }

    override fun onRefresh() {
        refreshOrders(force = true)
        refreshHomePoints(force = true)
        refreshHomeCoupons(force = true)
    }

    override fun onDispose() {
        disposed = true
        effectivePointsRepo.removeListener(pointsListener)
        pointsListenerAttached = false
    }

    override fun render(state: SessionState) {
        disposed = false
        attachPointsListener()
        val device = deviceStore.defaultDevice()
        val key = listOf(
            device?.sn.orEmpty(),
            device?.name.orEmpty(),
            device?.skuId.orEmpty(),
            device?.skuLabel.orEmpty(),
            device?.referencePrice.orEmpty(),
            device?.payment.orEmpty(),
            device?.orgId.orEmpty(),
            device?.goodsId.orEmpty(),
            device?.categoryCode.orEmpty(),
            hasToken().toString(),
            state.noticeMessage,
            context.resources.configuration.fontScale.toString()
        ).joinToString("|")
        val keyChanged = key != lastKey
        if (keyChanged) {
            lastKey = key
            rebuild(device, state.noticeMessage)
        }
        applyHomeOrdersToViews()
        refreshOrders(force = keyChanged)
        applyHomePointsModel(homePointsTileModel(effectivePointsRepo.snapshot.copy(loggedIn = hasToken())))
        refreshHomePoints(force = keyChanged)
        applyHomeCouponsToViews()
        refreshHomeCoupons(force = keyChanged)
    }

    private fun attachPointsListener() {
        if (!pointsListenerAttached) {
            pointsListenerAttached = true
            effectivePointsRepo.addListener(pointsListener)
        }
    }

    /** P1 预留积分 tile 数据刷新入口（不改首页结构）。 */
    fun updatePointsTile(
        numberText: CharSequence = pointsNumber,
        subText: CharSequence = pointsSub,
        bottomText: CharSequence = pointsBottom
    ) {
        pointsNumber = numberText.toString()
        pointsSub = subText.toString()
        pointsBottom = bottomText.toString()
        applyHomePointsModel(HomePointsTileModel(pointsNumber, pointsSub, PointsTileBottomKind.PILL_NEUTRAL, pointsBottom))
    }

    private fun applyHomePointsModel(model: HomePointsTileModel) {
        pointsNumber = model.numberText
        pointsSub = model.subText
        pointsBottom = model.bottomText
        val tile = pointsTileView ?: return
        tile.setContent(
            iconType = BasicIconType.STAR,
            title = "我的积分",
            numberText = pointsNumber,
            subText = pointsSub,
            bottom = null,
            onTileClick = actions.onOpenPoints
        )
        when (model.bottomKind) {
            PointsTileBottomKind.PILL_SAGE -> tile.setBottomPill(StatusTone.SAGE, model.bottomText)
            PointsTileBottomKind.PILL_WARNING -> tile.setBottomPill(StatusTone.WARNING, model.bottomText)
            PointsTileBottomKind.PILL_NEUTRAL -> tile.setBottomPill(StatusTone.NEUTRAL, model.bottomText)
            PointsTileBottomKind.LINK -> tile.setBottomLink(model.bottomText)
        }
        tile.tag = "home_points_tile"
    }

    private fun refreshHomePoints(force: Boolean = false) {
        val activeScope = effectiveScope ?: return
        val token = tokenProvider().trim()
        if (token.isEmpty()) {
            lastPointsToken = null
            effectivePointsRepo.invalidateForLogout()
            applyHomePointsModel(homePointsTileModel(PointsSnapshot(loggedIn = false)))
            return
        }
        val now = nowMsProvider()
        if (!force && token == lastPointsToken && now - pointsFetchAtMs < 1500L) return
        lastPointsToken = token
        pointsFetchAtMs = now
        activeScope.launch {
            try {
                val snap = effectivePointsRepo.refresh(includeDailyStats = false)
                if (!disposed && hasToken()) applyHomePointsModel(homePointsTileModel(snap))
            } catch (_: Exception) {
                // repository 内部已做 fail-safe 降级
            }
        }
    }

    private fun refreshOrders(force: Boolean = false) {
        ordersController.refreshOrders(force)
    }

    private fun refreshHomeCoupons(force: Boolean = false) {
        couponController.refreshCoupons(force)
    }

    private fun homeCouponSpec(snap: HomeCouponSnapshot): CouponTileSpec {
        val m = CouponLogic.tileModel(snap.loggedIn, snap.loading, snap.result)
        val onClick: (() -> Unit)? = when (m.action) {
            CouponTileAction.OPEN_CENTER -> ({ actions.onOpenCoupons() })
            CouponTileAction.RETRY -> ({ refreshHomeCoupons(force = true) })
            CouponTileAction.NONE -> null
        }
        return CouponTileSpec(m.state, m.numberText, m.subText, m.linkText, onClick)
    }

    private fun applyHomeCouponsToViews() {
        couponTileView?.bindSpec(homeCouponSpec(couponController.homeCoupon))
    }

    private fun applyHomeOrdersToViews() {
        lastUsedView?.text = OrdersLogic.lastUsedLine(homeOrders)
        val tile = ordersTileView ?: return
        tile.setContent(
            iconType = BasicIconType.CLOCK,
            title = "使用记录",
            numberText = OrdersLogic.ordersTileNumber(homeOrders),
            subText = OrdersLogic.ordersTileSubText(homeOrders),
            bottom = null,
            onTileClick = actions.onOpenOrders
        ).setBottomLink("查看明细 ›")
        tile.tag = "home_orders_tile"
    }

    private fun rebuild(device: SavedDevice?, noticeMessage: String) {
        couponTileView = null
        rootView.removeAllViews()
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            bindPalette { p -> setBackgroundColor(p.pageBg) }
        }
        val statusText = if (hasToken()) "已登录" else "未登录"
        column.addView(
            PageHeaders.home(context, statusText, actions.onOpenSettings, actions.onOpenLogin),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, context.dp(DesignTokens.HEIGHT_HEADER))
        )
        val scroll = ScrollView(context).apply {
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        }
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            if (device == null) gravity = Gravity.CENTER_HORIZONTAL
            val px = context.dp(DesignTokens.SPACING_PAGE_X)
            if (device == null) {
                setPadding(px, context.dp(96), px, context.dp(32))
            } else {
                setPadding(px, context.dp(16), px, context.dp(120))
            }
        }
        if (device == null) {
            buildFirstLaunch(content, noticeMessage)
        } else {
            buildHome(content, device, noticeMessage)
        }
        scroll.addView(
            content,
            FrameLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        )
        column.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        rootView.addView(
            column,
            FrameLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
        )
    }

    private fun buildHome(content: LinearLayout, device: SavedDevice, noticeMessage: String) {
        val card = UiCards.card(context)
        card.tag = "home_device_card"
        val topLine = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topLine.addView(
            context.uiText(
                "当前默认设备",
                DesignTokens.TEXT_SIZE_CAPTION,
                lineHeightDp = 20f,
                colorSlot = { it.textBody }
            ),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        topLine.addView(StatusWidgets.pill(context, StatusTone.SAGE, "待机 · 可启动"))
        card.addView(topLine)
        card.addView(
            context.uiText(
                device.name,
                DesignTokens.TEXT_SIZE_DEVICE_NAME,
                bold = true,
                lineHeightDp = 34f,
                colorSlot = { it.textPrimary }
            ),
            context.uiVlp(12)
        )
        val outlet = device.skuLabel.ifBlank { "默认出水口" }
        val payment = device.payment.ifBlank { "支付宝免密" }
        card.addView(
            context.uiText(
                "$outlet · $payment",
                DesignTokens.TEXT_SIZE_BODY + 1f,
                lineHeightDp = 21f,
                colorSlot = { it.textBody }
            ),
            context.uiVlp(8)
        )
        card.addView(
            context.uiDivider(),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, context.dp(1)).apply {
                topMargin = context.dp(14)
            }
        )
        lastUsedView = context.uiText(
            OrdersLogic.lastUsedLine(homeOrders),
            DesignTokens.TEXT_SIZE_CAPTION,
            lineHeightDp = 20f,
            colorSlot = { it.textMuted }
        ).apply {
            tag = "home_last_used_line"
        }
        card.addView(lastUsedView, context.uiVlp(12))
        content.addView(card, context.uiVlp(0))

        val tileRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val pTile = HomeTiles.create(context).setContent(
            iconType = BasicIconType.STAR,
            title = "我的积分",
            numberText = pointsNumber,
            subText = pointsSub,
            bottom = null,
            onTileClick = actions.onOpenPoints
        ).setBottomPill(StatusTone.NEUTRAL, pointsBottom).apply {
            tag = "home_points_tile"
        }
        pointsTileView = pTile
        applyHomePointsModel(homePointsTileModel(effectivePointsRepo.snapshot.copy(loggedIn = hasToken())))
        val oTile = HomeTiles.create(context)
        ordersTileView = oTile
        tileRow.addView(pTile, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = context.dp(DesignTokens.HOME_TILE_GAP)
        })
        tileRow.addView(oTile, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        tileRow.tag = "home_tile_row"
        content.addView(tileRow, context.uiVlp(14))
        applyHomeOrdersToViews()

        val couponRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            tag = "home_coupon_row"
        }
        val cTile = CouponWidgets.tile(context, homeCouponSpec(couponController.homeCoupon))
        cTile.tag = "home_coupon_tile"
        couponTileView = cTile
        couponRow.addView(
            cTile,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = context.dp(DesignTokens.HOME_TILE_GAP)
            }
        )
        couponRow.addView(View(context), LinearLayout.LayoutParams(0, 0, 1f))
        content.addView(couponRow, context.uiVlp(DesignTokens.HOME_TILE_GAP))
        applyHomeCouponsToViews()

        if (noticeMessage.isNotBlank()) {
            context.addNoticeBlock(content, UiNoticeTone.NEUTRAL, noticeMessage, 14)
        }
    }

    private fun buildFirstLaunch(content: LinearLayout, noticeMessage: String) {
        content.addView(
            ThemeCards.brandMark(context, DesignTokens.SIZE_BRAND_MARK_FIRST_LAUNCH),
            context.centerVlp(0)
        )
        content.addView(
            context.uiText(
                "先绑定一台淋浴设备",
                DesignTokens.TEXT_SIZE_DEVICE_NAME,
                bold = true,
                lineHeightDp = 34f,
                gravity = Gravity.CENTER,
                colorSlot = { it.textPrimary }
            ),
            context.uiVlp(16)
        )
        content.addView(
            context.uiText(
                "扫码识别机身设备后保存为默认设备\n以后打开 App 即可直接开启热水",
                DesignTokens.TEXT_SIZE_BODY + 1f,
                lineHeightDp = 24f,
                gravity = Gravity.CENTER,
                colorSlot = { it.textBody }
            ),
            context.uiVlp(14)
        )
        val scanBtn = UiButtons.primary(context, "扫码添加设备") { actions.onAddDeviceScan() }
        scanBtn.tag = "first_launch_scan_btn"
        content.addView(scanBtn, context.uiVlp(44))
        content.addView(
            context.uiText(
                "也可在「设置 → 设备管理」手动输入编号添加",
                DesignTokens.TEXT_SIZE_CAPTION,
                gravity = Gravity.CENTER,
                colorSlot = { it.textMuted }
            ),
            context.uiVlp(14)
        )
        if (noticeMessage.isNotBlank()) {
            context.addNoticeBlock(content, UiNoticeTone.NEUTRAL, noticeMessage, 16)
        }
    }
}
