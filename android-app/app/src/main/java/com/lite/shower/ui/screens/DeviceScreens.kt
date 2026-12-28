package com.lite.shower.ui.screens

import android.content.Context
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.lite.shower.data.DeviceStore
import com.lite.shower.data.PrecheckResult
import com.lite.shower.data.QiekjClient
import com.lite.shower.data.SavedDevice
import com.lite.shower.data.TokenReadCache
import com.lite.shower.data.TokenStore
import com.lite.shower.session.SessionState
import com.lite.shower.ui.components.BasicIconType
import com.lite.shower.ui.components.BtnType
import com.lite.shower.ui.components.ListRows
import com.lite.shower.ui.components.ModalController
import com.lite.shower.ui.components.ModalShellView
import com.lite.shower.ui.components.PageHeaders
import com.lite.shower.ui.components.StatusTone
import com.lite.shower.ui.components.UiButtons
import com.lite.shower.ui.components.UiCards
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.bindPalette
import com.lite.shower.ui.theme.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DevicesManageScreen(
    private val context: Context,
    private val deviceStore: DeviceStore,
    private val onBack: () -> Unit,
    private val onScanAdd: () -> Unit,
    private val onManualAdd: () -> Unit,
    private val onOpenDetail: (String) -> Unit,
    private val onToast: (String) -> Unit
) : Screen {
    override val rootView: FrameLayout = FrameLayout(context).apply {
        tag = "devices_manage_screen"
        bindPalette { p -> setBackgroundColor(p.pageBg) }
    }

    private var lastKey: String = ""
    private var latestState: SessionState? = null

    override fun onShown() {
        lastKey = ""
    }

    override fun render(state: SessionState) {
        latestState = state
        val devices = deviceStore.listDevices()
        val defSn = deviceStore.defaultSn().orEmpty()
        val key = listOf(defSn, devices.joinToString(";") { "${it.sn}:${it.name}:${it.skuLabel}" }).joinToString("|")
        if (key == lastKey) return
        lastKey = key
        rebuild(devices, defSn)
    }

    private fun rebuild(devices: List<SavedDevice>, defaultSn: String) {
        rootView.removeAllViews()
        val scaffold = context.buildPageScaffold(PageHeaders.subPage(context, "设备管理", onBack))
        val content = scaffold.content

        if (devices.isEmpty()) {
            context.addNoticeBlock(content, UiNoticeTone.NEUTRAL, "尚未添加设备，可通过下方扫码或手动输入 SN 添加。", 8)
        } else {
            val defaultDev = devices.firstOrNull { it.sn == defaultSn }
            if (defaultDev != null) {
                content.addView(UiCards.sectionHeader(context, "默认设备"), context.uiVlp(4))
                val defCard = UiCards.card(context)
                defCard.addView(
                    context.uiText(defaultDev.name, DesignTokens.TEXT_SIZE_CARD_TITLE, bold = true, lineHeightDp = 22f, colorSlot = { it.textPrimary }),
                    context.uiVlp(0)
                )
                defCard.addView(
                    context.uiText("SN：${defaultDev.sn}", DesignTokens.TEXT_SIZE_BODY, colorSlot = { it.textBody }),
                    context.uiVlp(6)
                )
                defCard.addView(
                    context.uiText(
                        "默认出水口：${defaultDev.skuLabel.ifBlank { defaultDev.skuId.ifBlank { "未设置" } }}",
                        DesignTokens.TEXT_SIZE_BODY,
                        colorSlot = { it.textBody }
                    ),
                    context.uiVlp(4)
                )
                context.addNoticeBlock(defCard as LinearLayout, UiNoticeTone.NEUTRAL, "当前默认 · 点击行进详情", 10)
                defCard.isClickable = true
                defCard.isFocusable = true
                defCard.setOnClickListener { onOpenDetail(defaultDev.sn) }
                content.addView(defCard, context.uiVlp(12))
            }

            content.addView(UiCards.sectionHeader(context, "已添加设备（共 ${devices.size} 台）"), context.uiVlp(24))
            val group = UiCards.group(context)
            devices.forEachIndexed { index, dev ->
                val isDef = dev.sn == defaultSn
                val row = com.lite.shower.ui.components.SettingsRowView(context)
                row.setContent(
                    BasicIconType.DEVICE,
                    dev.name,
                    "尾号 ${dev.sn.takeLast(5)} · ${dev.skuLabel.ifBlank { "默认出水口" }}",
                    if (isDef) "当前默认" else null,
                    showDivider = index < devices.size - 1,
                    singleLine = false
                )
                if (!isDef) {
                    row.setActionView(
                        UiButtons.softSmall(context, "设为默认") {
                            if (deviceStore.setDefaultDevice(dev.sn)) {
                                onToast("已切换默认设备")
                                lastKey = ""
                                latestState?.let { render(it) }
                            } else {
                                onToast("设置默认设备失败")
                            }
                        }.apply { tag = "set_default_${dev.sn}" }
                    )
                }
                row.setOnClickListener { onOpenDetail(dev.sn) }
                group.addView(row)
            }
            content.addView(group, context.uiVlp(12))
        }

        content.addView(
            UiButtons.primary(context, "扫码添加设备", onScanAdd).apply { tag = "devices_scan_add" },
            context.uiVlp(24)
        )
        content.addView(
            UiButtons.secondary(context, "手动输入 SN 添加", onManualAdd).apply { tag = "devices_manual_add" },
            context.uiVlp(10)
        )

        rootView.addView(
            scaffold.root,
            FrameLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
        )
    }
}

/**
 * 34 设备详情与状态检测：SKU 原地切换保存、独立 Btn secondary 手动只读检测原地出 34B 结果、移除二次确认后 finishFlowTo(33)。
 * 只读检测直接调用只读预检接口，绝不进入 SessionController.startPrecheck，绝不触发 08/11A/D2。
 */
class DeviceDetailScreen(
    private val context: Context,
    private val deviceStore: DeviceStore,
    private val tokenStore: TokenStore,
    private val sn: String,
    private val scope: CoroutineScope,
    private val onBackToManage: () -> Unit,
    private val onRemoved: () -> Unit,
    private val onToast: (String) -> Unit
) : Screen {
    override val rootView: FrameLayout = FrameLayout(context).apply {
        tag = "device_detail_screen"
        bindPalette { p -> setBackgroundColor(p.pageBg) }
    }

    private var checkJob: Job? = null
    private var checkInFlight = false
    private var checkResultText: String? = null
    private var checkIsWarning = false
    private var knownSkus: List<Triple<String, String, String>> = emptyList()
    private var lastRenderKey = ""
    private var latestState: SessionState? = null
    private val modal = ModalController(context)

    override fun onDispose() {
        checkJob?.cancel()
        modal.dismissAll(notifyCallback = false)
    }

    override fun onBack(): Boolean {
        onBackToManage()
        return true
    }

    override fun render(state: SessionState) {
        latestState = state
        val dev = deviceStore.getDevice(sn)
        val key = "${dev?.skuId}|${dev?.skuLabel}|${checkInFlight}|${checkResultText.orEmpty()}|${knownSkus.size}"
        if (key == lastRenderKey) return
        lastRenderKey = key
        rebuild(dev)
    }

    private fun rebuild(dev: SavedDevice?) {
        rootView.removeAllViews()
        val scaffold = context.buildPageScaffold(PageHeaders.subPage(context, "设备详情") { onBackToManage() })
        val content = scaffold.content

        if (dev == null) {
            context.addNoticeBlock(content, UiNoticeTone.NEUTRAL, "该设备记录已不存在。", 8)
            rootView.addView(scaffold.root, FrameLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT))
            return
        }

        content.addView(UiCards.sectionHeader(context, "设备信息"), context.uiVlp(4))
        val infoCard = UiCards.card(context)
        infoCard.addView(
            context.uiText(dev.name, DesignTokens.TEXT_SIZE_CARD_TITLE, bold = true, lineHeightDp = 22f, colorSlot = { it.textPrimary })
        )
        infoCard.addView(
            context.uiText("设备 SN：${dev.sn}", DesignTokens.TEXT_SIZE_BODY, colorSlot = { it.textBody }),
            context.uiVlp(6)
        )
        content.addView(infoCard, context.uiVlp(12))

        content.addView(UiCards.sectionHeader(context, "默认出水口（点击切换）"), context.uiVlp(24))
        val skuGroup = UiCards.group(context)
        val skusToShow: List<Triple<String, String, String>> = if (knownSkus.isNotEmpty()) {
            knownSkus
        } else if (dev.skuId.isNotBlank()) {
            listOf(Triple(dev.skuId, dev.skuLabel, dev.referencePrice))
        } else {
            emptyList()
        }
        if (skusToShow.isNotEmpty()) {
            skusToShow.forEachIndexed { idx, item ->
                val skuId = item.first
                val label = item.second
                val price = item.third
                val selected = dev.skuId == skuId
                val row = com.lite.shower.ui.components.SettingsRowView(context)
                row.setContent(
                    BasicIconType.DROPLET,
                    label.ifBlank { "出水口" } + if (price.isNotBlank()) " · 参考 ¥$price" else "",
                    skuId,
                    if (selected) "当前默认" else "设为默认",
                    showDivider = idx < skusToShow.size - 1
                )
                row.setOnClickListener {
                    deviceStore.updateSku(sn, skuId, label, price)
                    onToast("默认出水口已保存")
                    lastRenderKey = ""
                    latestState?.let { render(it) }
                }
                skuGroup.addView(row)
            }
        } else {
            val row = com.lite.shower.ui.components.SettingsRowView(context)
            row.setContent(
                BasicIconType.DROPLET,
                dev.skuLabel.ifBlank { "默认出水口" },
                dev.skuId.ifBlank { "未记录 SKU 编号，可点下方只读检测获取列表" },
                "当前默认",
                showDivider = false
            )
            skuGroup.addView(row)
        }
        content.addView(skuGroup, context.uiVlp(12))

        content.addView(UiCards.sectionHeader(context, "状态检测（测试）"), context.uiVlp(24))
        val detectBtn = UiButtons.secondary(context, if (checkInFlight) "正在只读检测…" else "手动检测一次设备状态（只读）") {
            runReadOnlyCheck(dev)
        }.apply {
            tag = "device_manual_check_btn"
            isClickable = !checkInFlight
        }
        content.addView(detectBtn, context.uiVlp(12))

        val resultText = checkResultText
        if (resultText != null) {
            context.addNoticeBlock(
                content,
                if (checkIsWarning) UiNoticeTone.WARNING else UiNoticeTone.NEUTRAL,
                resultText,
                14
            ).tag = "device_34b_result"
        } else {
            content.addView(
                context.uiText(
                    "只读检测只查询设备资料、出水口列表与风控状态，不会发起出水或解锁，结果也不会自动跳转启动确认。",
                    DesignTokens.TEXT_SIZE_CAPTION,
                    lineHeightDp = DesignTokens.LINE_HEIGHT_CAPTION,
                    colorSlot = { it.textMuted }
                ),
                context.uiVlp(12)
            )
        }

        content.addView(
            UiButtons.dangerSoft(context, "移除该设备") { confirmRemove(dev) }.apply {
                tag = "device_remove_btn"
            },
            context.uiVlp(24)
        )

        rootView.addView(
            scaffold.root,
            FrameLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
        )
    }

    private fun runReadOnlyCheck(dev: SavedDevice) {
        if (checkInFlight) return
        val token = TokenReadCache.load(context, tokenStore).trim()
        if (token.isBlank()) {
            onToast("尚未登录或 Token 为空，请先在登录页完成登录")
            return
        }
        checkInFlight = true
        checkResultText = null
        lastRenderKey = ""
        latestState?.let { render(it) }
        checkJob = scope.launch {
            val outcome = runCatching {
                withContext(Dispatchers.Default) {
                    val client = QiekjClient()
                    client.setToken(token)
                    client.precheck(dev.sn) { }
                }
            }
            withContext(Dispatchers.Main) {
                checkInFlight = false
                outcome.onSuccess { pre ->
                    knownSkus = pre.skus.map { Triple(it.skuId, it.feature.ifBlank { it.name }, it.price) }
                    checkIsWarning = pre.warnings.isNotEmpty() || pre.blockers.isNotEmpty()
                    checkResultText = buildCheckSummary(pre)
                }.onFailure { err ->
                    checkIsWarning = true
                    checkResultText = "只读检测未完成：${err.message ?: "网络异常"}\n本次仅只读查询 · 未发起启动"
                }
                lastRenderKey = ""
                latestState?.let { render(it) }
            }
        }
    }

    private fun buildCheckSummary(pre: PrecheckResult): String {
        val sb = StringBuilder()
        if (pre.blockers.isEmpty()) {
            sb.append("设备信息正常\n")
            val usable = pre.skus.count { Phase4Logic.isSkuAvailable(it) }
            if (pre.skus.isNotEmpty() && usable > 0) {
                sb.append("出水口状态可用（以现场为准）\n")
            } else {
                sb.append("未查询到可用出水口，请以现场为准\n")
            }
        } else {
            sb.append("设备预检存在拦截项：\n").append(pre.blockers.joinToString("\n")).append("\n")
        }
        sb.append("定位与风控检查完成（现场坐标以启动前实时定位为准）\n")
        if (pre.warnings.isNotEmpty()) {
            sb.append("提示：").append(pre.warnings.joinToString("；")).append("\n")
        }
        sb.append("本次仅只读查询 · 未发起启动")
        return sb.toString()
    }

    private fun confirmRemove(dev: SavedDevice) {
        val shell = ModalShellView(context).configureShell("移除该设备？", showCloseButton = false)
        shell.addSlotView(
            ModalShellView.paramCard(
                context,
                listOf("设备：${dev.name}", "SN：${dev.sn}")
            )
        )
        shell.addSlotView(
            UiCards.accentNote(
                context,
                "仅从本机设备列表删除记录，不会向设备发送结束或解锁指令；若移除的是当前默认设备，将自动改指剩余首台设备。"
            )
        )
        shell.setButtons(
            leftText = "取消",
            rightText = "确认移除",
            onLeft = { modal.dismissAll(notifyCallback = false) },
            onRight = {
                modal.dismissAll(notifyCallback = false)
                checkJob?.cancel()
                deviceStore.removeDevice(dev.sn)
                onToast("已移除该设备")
                onRemoved()
            },
            rightType = BtnType.DANGER
        )
        modal.showDialog(shell, cancelable = true, kind = "remove_device", onCancel = { modal.dismissAll(notifyCallback = false) })
    }
}
