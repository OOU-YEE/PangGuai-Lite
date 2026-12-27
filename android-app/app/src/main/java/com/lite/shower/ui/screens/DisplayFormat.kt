package com.lite.shower.ui.screens

import com.lite.shower.data.SkuInfo
import java.util.Locale

object DisplayFormat {
    fun formatElapsed(elapsedMs: Long): String {
        val totalSec = elapsedMs.coerceAtLeast(0L) / 1000L
        val hours = totalSec / 3600L
        val minutes = (totalSec % 3600L) / 60L
        val seconds = totalSec % 60L
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatCoordinate(lat: Double, lng: Double): String =
        String.format(Locale.US, "%.5f, %.5f", lat, lng)

    fun maskSn(sn: String): String {
        val cleaned = sn.trim()
        return if (cleaned.length <= 5) cleaned else "…" + cleaned.takeLast(5)
    }

    /** P2 订单详情 Pixso 样式：**********12345（仅尾 5 位明文；长度 <=5 全掩码）。 */
    fun maskSnStars(sn: String): String {
        val cleaned = sn.trim()
        if (cleaned.isEmpty()) return ""
        return if (cleaned.length <= 5) "*".repeat(cleaned.length)
        else "*".repeat(cleaned.length - 5) + cleaned.takeLast(5)
    }

    fun outletText(sku: SkuInfo?): String {
        if (sku == null) return "默认出水口"
        return sku.feature.ifBlank { sku.name }.ifBlank { "默认出水口" }
    }

    fun formatPrice(price: String): String {
        val cleaned = price.trim()
        if (cleaned.isEmpty()) return "未提供"
        return if (cleaned.startsWith("¥") || cleaned.startsWith("￥")) cleaned else "¥$cleaned"
    }
}
