package com.lite.shower.ui.components

/**
 * 设计规格宽度为上限、窄屏随父可用宽收缩的纯逻辑。
 * desiredDp 为 Pixso 母版宽度；availablePx 为父容器传入的可用宽度（<=0 表示未指定）。
 */
object AdaptiveWidthLogic {
    fun targetWidthPx(desiredDp: Int, availablePx: Int, density: Float): Int {
        val desiredPx = (desiredDp * density + 0.5f).toInt()
        if (availablePx <= 0) return desiredPx
        return minOf(desiredPx, availablePx)
    }
}
