package com.lite.shower.ui.theme

import android.app.Activity
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.View
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.WindowCompat

/**
 * 当前 Palette 管理与换肤通知中心。
 * 换肤 = 整体替换 Palette 配置表并通知所有订阅者；组件不读取 isDark 分支。
 * 持久化由调用方（未来 DeviceStore）保存 palette.id，启动时用 restoreById() 恢复。
 */
object ThemeManager {
    @JvmField
    val WARM_STONE_ID: String = "warm_stone"

    @JvmField
    val INK_DARK_ID: String = "ink_dark"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val lock = Any()
    private val listeners = LinkedHashSet<PaletteChangeListener>()

    @Volatile
    var current: ThemePalette = WarmStonePalette
        private set

    fun interface PaletteChangeListener {
        fun onPaletteChanged(palette: ThemePalette)
    }

    fun apply(palette: ThemePalette) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { apply(palette) }
            return
        }
        val snapshot: List<PaletteChangeListener>
        synchronized(lock) {
            if (current == palette) return
            current = palette
            snapshot = listeners.toList()
        }
        snapshot.forEach { it.onPaletteChanged(palette) }
    }

    /** 强制按当前 Palette 重新广播（用于验证 DesignTokens 修改后全局实例同步重绘）。 */
    fun refresh() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { refresh() }
            return
        }
        val palette = current
        val snapshot = synchronized(lock) { listeners.toList() }
        snapshot.forEach { it.onPaletteChanged(palette) }
    }

    fun restoreById(id: String?): Boolean {
        val target = paletteForId(id) ?: return false
        apply(target)
        return true
    }

    fun paletteForId(id: String?): ThemePalette? = when (id) {
        WARM_STONE_ID -> WarmStonePalette
        INK_DARK_ID -> InkDarkPalette
        else -> null
    }

    fun addOnPaletteChangedListener(listener: PaletteChangeListener) {
        synchronized(lock) { listeners.add(listener) }
    }

    fun removeOnPaletteChangedListener(listener: PaletteChangeListener) {
        synchronized(lock) { listeners.remove(listener) }
    }

    /** 同步系统状态栏、导航栏底色与图标明暗（按底色亮度判断，不用 isDark 布尔分支）。 */
    fun applySystemBars(activity: Activity, palette: ThemePalette = current) {
        val window = activity.window
        WindowCompat.setDecorFitsSystemWindows(window, true)
        window.statusBarColor = palette.pageBg
        window.navigationBarColor = palette.pageBg
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        val r = Color.red(palette.pageBg) / 255.0
        val g = Color.green(palette.pageBg) / 255.0
        val b = Color.blue(palette.pageBg) / 255.0
        val luminance = 0.2126 * r + 0.7152 * g + 0.0722 * b
        val isLightSurface = luminance > 0.5
        controller.isAppearanceLightStatusBars = isLightSurface
        controller.isAppearanceLightNavigationBars = isLightSurface
    }
}

/**
 * View 级订阅生命周期自动绑定：attach 时注册 Palette 监听，detach 时自动注销，杜绝泄漏。
 */
internal fun View.bindPalette(onBind: (ThemePalette) -> Unit) {
    val listener = ThemeManager.PaletteChangeListener { palette -> onBind(palette) }
    val attachWatcher = object : View.OnAttachStateChangeListener {
        private var registered = false

        fun registerIfNeeded() {
            if (!registered) {
                ThemeManager.addOnPaletteChangedListener(listener)
                registered = true
            }
        }

        override fun onViewAttachedToWindow(v: View) {
            registerIfNeeded()
            onBind(ThemeManager.current)
        }

        override fun onViewDetachedFromWindow(v: View) {
            if (registered) {
                ThemeManager.removeOnPaletteChangedListener(listener)
                registered = false
            }
        }
    }
    addOnAttachStateChangeListener(attachWatcher)
    if (isAttachedToWindow) {
        attachWatcher.registerIfNeeded()
    }
    onBind(ThemeManager.current)
}
