package com.lite.shower

import com.lite.shower.data.SkuInfo
import com.lite.shower.session.FlowMode
import com.lite.shower.session.SessionStage
import com.lite.shower.session.SessionState
import com.lite.shower.ui.ScanMode
import com.lite.shower.ui.nav.AppRoute
import com.lite.shower.ui.nav.StageRouteMapper
import com.lite.shower.ui.screens.DisplayFormat
import com.lite.shower.ui.shell.ControlBarState
import com.lite.shower.ui.shell.ShellBarMode
import org.junit.Assert.assertEquals
import org.junit.Test

class Phase3UiLogicTest {
    @Test
    fun stageRouteMapperCoversMainChainAndSpecialBranches() {
        assertEquals(AppRoute.HOME, route(SessionStage.HOME))
        assertEquals(AppRoute.CHECKING, route(SessionStage.PRECHECKING))
        assertEquals(AppRoute.PRECHECK_PASS, route(SessionStage.PRECHECK_PASSED))
        assertEquals(
            AppRoute.ADD_PASS,
            route(SessionStage.PRECHECK_PASSED, mode = FlowMode.ADD_DEVICE)
        )
        assertEquals(AppRoute.PRECHECK_WARNING, route(SessionStage.PRECHECK_WARNING))
        assertEquals(
            AppRoute.ADD_PASS,
            route(SessionStage.PRECHECK_WARNING, mode = FlowMode.ADD_DEVICE)
        )
        assertEquals(AppRoute.PRECHECK_BLOCKED, route(SessionStage.PRECHECK_BLOCKED))
        assertEquals(AppRoute.LOCATION_DENIED, route(SessionStage.LOCATION_DENIED))
        assertEquals(AppRoute.LOCATION_TIMEOUT, route(SessionStage.LOCATION_TIMEOUT))
        assertEquals(AppRoute.CHECKING, route(SessionStage.D2_PENDING))
        assertEquals(AppRoute.CONFIRMING, route(SessionStage.UNLOCKING))
        assertEquals(AppRoute.CONFIRMING, route(SessionStage.CONFIRMING))
        assertEquals(AppRoute.CONFIRMING, route(SessionStage.UNLOCK_FAILED))
        assertEquals(AppRoute.RUNNING, route(SessionStage.RUNNING))
        assertEquals(AppRoute.SYNC_LOST, route(SessionStage.SYNC_LOST))
        assertEquals(AppRoute.DEVICE_ERROR, route(SessionStage.DEVICE_ERROR))
        assertEquals(AppRoute.TIMEOUT, route(SessionStage.TIMEOUT))
        assertEquals(AppRoute.ENDED, route(SessionStage.ENDED))
        assertEquals(
            AppRoute.REMOTE_END_ACCEPTED,
            route(SessionStage.ENDED, remoteEndAccepted = true)
        )
        assertEquals(AppRoute.END_FAILED, route(SessionStage.END_FAILED))
        assertEquals(AppRoute.STOP_CONFIRM, route(SessionStage.STOP_CONFIRM))
        assertEquals(AppRoute.RECOVERY_VERIFYING, route(SessionStage.RECOVERY_VERIFYING))
        assertEquals(AppRoute.RECOVERY_UNCONFIRMED, route(SessionStage.RECOVERY_UNCONFIRMED))
    }

    @Test
    fun controlBarOnlyAppearsOnStartAndRunningChain() {
        val home = SessionState(stage = SessionStage.HOME)
        assertEquals(ShellBarMode.IDLE, bar(home, AppRoute.HOME, hasDevice = true).mode)
        assertEquals(ShellBarMode.HIDDEN, bar(home, AppRoute.HOME, hasDevice = false).mode)

        val checking = SessionState(stage = SessionStage.PRECHECKING, mode = FlowMode.NORMAL_START)
        assertEquals(ShellBarMode.TRANSITION, bar(checking, AppRoute.CHECKING, hasDevice = true).mode)
        assertEquals(
            ShellBarMode.HIDDEN,
            bar(
                checking.copy(mode = FlowMode.ADD_DEVICE),
                AppRoute.CHECKING,
                hasDevice = true
            ).mode
        )
        assertEquals(
            ShellBarMode.HIDDEN,
            bar(
                checking.copy(mode = FlowMode.STOP_ONLY),
                AppRoute.CHECKING,
                hasDevice = true
            ).mode
        )
        assertEquals(
            "检查已通过 · 待确认出水口",
            bar(
                SessionState(stage = SessionStage.D2_PENDING, d2Visible = true),
                AppRoute.CHECKING,
                hasDevice = true
            ).stageText
        )
    }

    @Test
    fun controlBarMapsTransitionRunningAndResultStates() {
        val unlocking = SessionState(stage = SessionStage.UNLOCKING)
        assertEquals(
            "正在提交启动指令",
            bar(unlocking, AppRoute.CONFIRMING, hasDevice = true).stageText
        )

        val confirming = SessionState(stage = SessionStage.CONFIRMING, confirmAttempt = 7)
        val confirmingBar = bar(confirming, AppRoute.CONFIRMING, hasDevice = true)
        assertEquals(ShellBarMode.TRANSITION, confirmingBar.mode)
        assertEquals("等待出水确认 7/15", confirmingBar.stageText)

        val unlockFailed = SessionState(stage = SessionStage.UNLOCK_FAILED)
        assertEquals(
            "启动未成功",
            bar(unlockFailed, AppRoute.CONFIRMING, hasDevice = true).stageText
        )

        listOf(
            SessionStage.RUNNING to AppRoute.RUNNING,
            SessionStage.SYNC_LOST to AppRoute.SYNC_LOST,
            SessionStage.DEVICE_ERROR to AppRoute.DEVICE_ERROR,
            SessionStage.END_FAILED to AppRoute.END_FAILED
        ).forEach { (stage, route) ->
            assertEquals(
                ShellBarMode.RUNNING,
                bar(SessionState(stage = stage), route, hasDevice = true).mode
            )
        }

        val ended = bar(SessionState(stage = SessionStage.ENDED), AppRoute.ENDED, hasDevice = true)
        assertEquals(ShellBarMode.RESULT, ended.mode)
        assertEquals("返回主页", ended.leftText)
        assertEquals("再次启动", ended.rightText)

        val accepted = bar(
            SessionState(stage = SessionStage.ENDED, remoteEndAccepted = true),
            AppRoute.REMOTE_END_ACCEPTED,
            hasDevice = true
        )
        assertEquals(ShellBarMode.RESULT, accepted.mode)
        assertEquals("查看处理说明", accepted.leftText)
        assertEquals("返回主页", accepted.rightText)
    }

    @Test
    fun controlBarHidesOnSecondaryAndNonStartPages() {
        val state = SessionState(stage = SessionStage.RUNNING)
        assertEquals(
            ShellBarMode.HIDDEN,
            bar(state, AppRoute.RUNNING, hasDevice = true, secondary = true).mode
        )

        val hiddenRoutes = listOf(
            AppRoute.PRECHECK_PASS,
            AppRoute.PRECHECK_WARNING,
            AppRoute.PRECHECK_BLOCKED,
            AppRoute.LOCATION_TIMEOUT,
            AppRoute.LOCATION_DENIED,
            AppRoute.STOP_CONFIRM,
            AppRoute.RECOVERY_VERIFYING,
            AppRoute.RECOVERY_UNCONFIRMED,
            AppRoute.ADD_PASS
        )
        hiddenRoutes.forEach { route ->
            assertEquals(
                route.name,
                ShellBarMode.HIDDEN,
                bar(state, route, hasDevice = true).mode
            )
        }
    }

    @Test
    fun displayFormatKeepsDurationCoordinatesAndPriceDeterministic() {
        assertEquals("00:00", DisplayFormat.formatElapsed(-1L))
        assertEquals("01:01", DisplayFormat.formatElapsed(61_999L))
        assertEquals("1:01:01", DisplayFormat.formatElapsed(3_661_000L))
        assertEquals("31.23042, 121.47370", DisplayFormat.formatCoordinate(31.230416, 121.473701))
        assertEquals("ABC", DisplayFormat.maskSn("ABC"))
        assertEquals("…15442", DisplayFormat.maskSn("SN123456789015442"))

        val sku = SkuInfo(
            skuId = "SKU_10023",
            name = "淋浴",
            feature = "1号出水口",
            price = "1.50",
            stockState = 1,
            scanAvailable = true
        )
        assertEquals("1号出水口", DisplayFormat.outletText(sku))
        assertEquals("默认出水口", DisplayFormat.outletText(null))
        assertEquals("¥1.50", DisplayFormat.formatPrice("1.50"))
        assertEquals("￥1.50", DisplayFormat.formatPrice("￥1.50"))
        assertEquals("未提供", DisplayFormat.formatPrice(" "))
    }

    @Test
    fun scanModeDefaultsUnknownValuesToStart() {
        assertEquals(ScanMode.START, ScanMode.fromWire(null))
        assertEquals(ScanMode.START, ScanMode.fromWire(""))
        assertEquals(ScanMode.START, ScanMode.fromWire("unknown"))
        assertEquals(ScanMode.START, ScanMode.fromWire("start"))
        assertEquals(ScanMode.ADD, ScanMode.fromWire(" ADD "))
        assertEquals(ScanMode.STOP, ScanMode.fromWire("STOP"))
    }

    private fun route(
        stage: SessionStage,
        mode: FlowMode = FlowMode.NORMAL_START,
        remoteEndAccepted: Boolean = false
    ): AppRoute = StageRouteMapper.map(
        SessionState(
            stage = stage,
            mode = mode,
            remoteEndAccepted = remoteEndAccepted
        )
    )

    private fun bar(
        state: SessionState,
        route: AppRoute,
        hasDevice: Boolean,
        secondary: Boolean = false
    ) = ControlBarState.forState(state, route, hasDevice, secondary)
}
