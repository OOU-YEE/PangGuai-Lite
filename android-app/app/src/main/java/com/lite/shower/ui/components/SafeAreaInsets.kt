package com.lite.shower.ui.components

import android.os.Build
import androidx.core.view.WindowInsetsCompat

/**
 * T9 安全区纯逻辑（JVM 单测同源，惯例同 FixLogic）。
 * 口径：顶部取 statusBars 与 displayCutout 的较大值（displayCutout 项仅 API ≥ 30 纳入，
 * API<30 androidx 回退 root window cutout 会双垫）；底部取 navigationBars。
 */
object SafeAreaLogic {
    fun topInsetPx(statusBarsTop: Int, displayCutoutTop: Int): Int =
        maxOf(0, statusBarsTop, displayCutoutTop)

    fun bottomInsetPx(navigationBarsBottom: Int): Int = maxOf(0, navigationBarsBottom)

    /**
     * T9 修正：API < 30 上 androidx 的 getInsets(displayCutout()) 会回退读未消费的 root window cutout
     * （Impl20.getInsetsForType(128) 读 mRootWindowInsets），decorFits 下子 View 派发值为 0 时仍返回
     * 挖孔安全区 → 双垫。故 cutout 项仅 API ≥ 30 纳入；statusBars / navigationBars 不受影响。
     */
    fun cutoutTopForApi(api: Int, displayCutoutTop: Int): Int =
        if (api >= 30) displayCutoutTop else 0

    /**
     * T9-2：无底部主按钮页（bottomButton == null）滚动内容的底部留白 = 页面自有底 padding + 导航栏 inset。
     * 约束：nav=0（API 26–34 子 View 收不到 insets）时对非负 base 严格等于 base → 旧系统零变化；
     * base 与 nav 各自先钳制非负（负 nav 视作 0、负 base 视作 0），避免减法导致留白缩水。
     */
    fun contentBottomPaddingPx(basePx: Int, navBottomPx: Int): Int =
        maxOf(0, basePx) + bottomInsetPx(navBottomPx)
}

/**
 * 全工程唯一 insets 读取口径。
 * displayCutout 项仅 API ≥ 30 纳入（API<30 androidx 回退 root window cutout）；statusBars/navigationBars 自门控不变。
 * 监听器置 padding 后必须原样 return insets，不得返回 CONSUMED，
 * 否则同层兄弟（NavSwipeContainer 的 systemGestures / dockLayer 的 navigationBars）收不到派发。
 */
object SafeAreaInsets {
    fun topPx(insets: WindowInsetsCompat): Int = SafeAreaLogic.topInsetPx(
        statusBarsTop = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top,
        displayCutoutTop = SafeAreaLogic.cutoutTopForApi(
            Build.VERSION.SDK_INT,
            insets.getInsets(WindowInsetsCompat.Type.displayCutout()).top
        )
    )

    fun navBottomPx(insets: WindowInsetsCompat): Int = SafeAreaLogic.bottomInsetPx(
        insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
    )
}
