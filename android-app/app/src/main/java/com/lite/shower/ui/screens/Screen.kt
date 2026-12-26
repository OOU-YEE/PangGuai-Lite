package com.lite.shower.ui.screens

import android.view.View
import com.lite.shower.session.SessionState

/**
 * 纯 View 页面接口：只负责渲染与订阅状态，不持有会话、网络或业务协程。
 */
interface Screen {
    val rootView: View
    fun render(state: SessionState) {}
    fun onShown() {}
    fun onBack(): Boolean = false
    fun onDispose() {}
}
