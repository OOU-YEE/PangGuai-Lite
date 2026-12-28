package com.lite.shower.ui.screens

import android.view.View
import com.lite.shower.session.SessionState

/**
 * 纯 View 页面接口：只负责渲染与订阅状态，不持有会话、网络或业务协程。
 */
interface Screen {
    val rootView: View
    fun render(state: SessionState) {}
    /** 轻量恢复：仅复位 disposed、挂 listener/ticker 等，不做网络、解密或重建。 */
    fun onShown() {}
    /** 重活刷新：网络/解密/重建；普通展示立即执行，滑动返回后延后到首帧之后。 */
    fun onRefresh() {}
    fun onBack(): Boolean = false
    fun onDispose() {}
}
