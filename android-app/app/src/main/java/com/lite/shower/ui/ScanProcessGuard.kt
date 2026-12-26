package com.lite.shower.ui

/**
 * 将 MLKit process 的同步异常与 ImageProxy 释放收口到一处：
 * 扫描器在分析线程读取后被主线程关闭时，process 可能同步抛出 IllegalStateException，
 * 此时必须立刻关闭当前帧，避免分析线程崩溃或帧泄漏。
 */
internal object ScanProcessGuard {
    fun submitOrClose(process: () -> Unit, closeFrame: () -> Unit): Boolean {
        return try {
            process()
            true
        } catch (_: IllegalStateException) {
            closeFrame()
            false
        }
    }
}
