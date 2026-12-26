package com.lite.shower.ui.theme

/**
 * 主题颜色配置表：组件只读槽位，不自行解析颜色。
 * 字段与 Pixso 变量集合 8:1286 的颜色变量（32 个）+ Comp 规范中的 onControlTrack / brandMark 槽位一一对应。
 * 浅色暖石（8:1285）与暗色墨玉（9:1348）通过整体替换本表实现换肤。
 */
data class ThemePalette(
    val id: String,
    val displayName: String,
    // bg/*
    val pageBg: Int,
    val surface: Int,
    val surfaceSubtle: Int,
    val surfaceInput: Int,
    // border/*
    val border: Int,
    val borderStrong: Int,
    val brandBorder: Int,
    // text/*
    val textPrimary: Int,
    val textSecondary: Int,
    val textBody: Int,
    val textMuted: Int,
    val textDisabled: Int,
    val onBrand: Int,
    val onDanger: Int,
    // brand/*
    val brand: Int,
    val brandPressed: Int,
    val brandSoft: Int,
    // danger/*
    val danger: Int,
    val dangerText: Int,
    val dangerSoft: Int,
    // warning & accent
    val warningSoft: Int,
    val warningDot: Int,
    val sage: Int,
    val sageSoft: Int,
    // 恒定深色与遮罩槽位（两 Mode 同值）
    val controlTrack: Int,
    val onControlTrack: Int,
    val darkBg: Int,
    val darkSurface: Int,
    val darkBorder: Int,
    val darkSurfaceMuted: Int,
    val onDarkPrimary: Int,
    val onDarkSecondary: Int,
    val scrim: Int,
    // 品牌标识恒定槽位（Pixso Comp/BrandMark 固定石墨底 + 单色偏心切圆）
    val brandMarkBg: Int,
    val brandMarkFg: Int
)

val WarmStonePalette: ThemePalette = ThemePalette(
    id = "warm_stone",
    displayName = "浅色暖石",
    pageBg = PaletteHex.of("#F3F1EC"),
    surface = PaletteHex.of("#FFFFFF"),
    surfaceSubtle = PaletteHex.of("#EAE7E0"),
    surfaceInput = PaletteHex.of("#F5F3EE"),
    border = PaletteHex.of("#E8E5DD"),
    borderStrong = PaletteHex.of("#D5D1C8"),
    brandBorder = PaletteHex.of("#D5D1C8"),
    textPrimary = PaletteHex.of("#1C1B18"),
    textSecondary = PaletteHex.of("#3E3C37"),
    textBody = PaletteHex.of("#5E5B55"),
    textMuted = PaletteHex.of("#6B6760"),
    textDisabled = PaletteHex.of("#78736B"),
    onBrand = PaletteHex.of("#FFFFFF"),
    onDanger = PaletteHex.of("#FFFFFF"),
    brand = PaletteHex.of("#22201D"),
    brandPressed = PaletteHex.of("#3B3833"),
    brandSoft = PaletteHex.of("#EAE7E0"),
    danger = PaletteHex.of("#B55446"),
    dangerText = PaletteHex.of("#A8473A"),
    dangerSoft = PaletteHex.of("#F8EEEB"),
    warningSoft = PaletteHex.of("#F6EFE2"),
    warningDot = PaletteHex.of("#C4832A"),
    sage = PaletteHex.of("#5B8C72"),
    sageSoft = PaletteHex.of("#E4EFE8"),
    controlTrack = PaletteHex.of("#141615"),
    onControlTrack = PaletteHex.of("#F2F1ED"),
    darkBg = PaletteHex.of("#141615"),
    darkSurface = PaletteHex.of("#1D201E"),
    darkBorder = PaletteHex.of("#2E322F"),
    darkSurfaceMuted = PaletteHex.of("#2A2E2B"),
    onDarkPrimary = PaletteHex.of("#F2F1ED"),
    onDarkSecondary = PaletteHex.of("#B8B5AD"),
    scrim = PaletteHex.withAlpha("#141615", 0.45f),
    brandMarkBg = PaletteHex.of("#22201D"),
    brandMarkFg = PaletteHex.of("#F3F1EC")
)

val InkDarkPalette: ThemePalette = ThemePalette(
    id = "ink_dark",
    displayName = "暗色墨玉",
    pageBg = PaletteHex.of("#000000"),
    surface = PaletteHex.of("#1C1C1C"),
    surfaceSubtle = PaletteHex.of("#2A2A2A"),
    surfaceInput = PaletteHex.of("#242424"),
    border = PaletteHex.of("#2E2E2E"),
    borderStrong = PaletteHex.of("#3D3D3D"),
    brandBorder = PaletteHex.of("#3D3D3D"),
    textPrimary = PaletteHex.of("#F2F1ED"),
    textSecondary = PaletteHex.of("#D4D2CC"),
    textBody = PaletteHex.of("#C8C5BE"),
    textMuted = PaletteHex.of("#97948D"),
    textDisabled = PaletteHex.of("#8E8C86"),
    onBrand = PaletteHex.of("#141414"),
    onDanger = PaletteHex.of("#FFFFFF"),
    brand = PaletteHex.of("#F0EFEA"),
    brandPressed = PaletteHex.of("#D8D6CF"),
    brandSoft = PaletteHex.of("#2A2A2A"),
    danger = PaletteHex.of("#BD4D40"),
    dangerText = PaletteHex.of("#E07A6C"),
    dangerSoft = PaletteHex.of("#2B1916"),
    warningSoft = PaletteHex.of("#2A2318"),
    warningDot = PaletteHex.of("#D69A45"),
    sage = PaletteHex.of("#6FA889"),
    sageSoft = PaletteHex.of("#1C2B23"),
    controlTrack = PaletteHex.of("#141615"),
    onControlTrack = PaletteHex.of("#F2F1ED"),
    darkBg = PaletteHex.of("#141615"),
    darkSurface = PaletteHex.of("#1D201E"),
    darkBorder = PaletteHex.of("#2E322F"),
    darkSurfaceMuted = PaletteHex.of("#2A2E2B"),
    onDarkPrimary = PaletteHex.of("#F2F1ED"),
    onDarkSecondary = PaletteHex.of("#B8B5AD"),
    scrim = PaletteHex.withAlpha("#141615", 0.45f),
    brandMarkBg = PaletteHex.of("#22201D"),
    brandMarkFg = PaletteHex.of("#F3F1EC")
)

internal object PaletteHex {
    fun of(hex: String): Int = android.graphics.Color.parseColor(hex)

    fun withAlpha(hex: String, alpha: Float): Int {
        val base = android.graphics.Color.parseColor(hex)
        return android.graphics.Color.argb(
            (alpha * 255f).toInt().coerceIn(0, 255),
            android.graphics.Color.red(base),
            android.graphics.Color.green(base),
            android.graphics.Color.blue(base)
        )
    }
}
