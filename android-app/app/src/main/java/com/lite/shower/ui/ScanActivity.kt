package com.lite.shower.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.lite.shower.data.QiekjClient
import com.lite.shower.ui.components.BasicIconType
import com.lite.shower.ui.components.SafeAreaInsets
import com.lite.shower.ui.components.TintedVectorImageView
import com.lite.shower.ui.components.UiButtons
import com.lite.shower.ui.components.UiCards
import com.lite.shower.ui.components.UiDarkButtonView
import com.lite.shower.ui.components.UiInputs
import com.lite.shower.ui.screens.uiText
import com.lite.shower.ui.screens.uiVlp
import com.lite.shower.ui.theme.DesignTokens
import com.lite.shower.ui.theme.ThemeManager
import com.lite.shower.ui.theme.bindPalette
import com.lite.shower.ui.theme.dp
import java.util.concurrent.Executors

/**
 * 05/05A 暗色扫码取景页（两主题恒深底浅字，不随 Palette 反色）。
 * mode: start / add / stop；返回结果同时携带 sn 与 mode。
 */
class ScanActivity : AppCompatActivity() {
    companion object {
        const val EXTRA_MODE = "mode"
        const val RESULT_SN = "sn"
        const val RESULT_MODE = "mode"
        const val RESULT_MANUAL = "manual_input"
    }

    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var root: FrameLayout
    private lateinit var previewView: PreviewView
    private lateinit var contentHost: FrameLayout
    private lateinit var cameraOverlay: View
    private lateinit var bottomBar: LinearLayout
    private var torchButton: UiDarkButtonView? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    @Volatile
    private var scanner: BarcodeScanner? = null
    private var torchOn: Boolean = false
    private var cameraStarted: Boolean = false
    private var permissionDeniedShown: Boolean = false
    private var manualStateShown: Boolean = false
    @Volatile
    private var found: Boolean = false

    private val mode: ScanMode
        get() = ScanMode.fromWire(intent.getStringExtra(EXTRA_MODE))

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                showCamera()
            } else {
                showPermissionDenied()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyDarkSystemBars()
        buildRoot()
        setContentView(root)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (manualStateShown) {
                    if (hasCameraPermission()) showCamera() else showPermissionDenied()
                } else {
                    finish()
                }
            }
        })
        if (hasCameraPermission()) {
            showCamera()
        } else {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    override fun onResume() {
        super.onResume()
        if (hasCameraPermission() && !manualStateShown && (permissionDeniedShown || !cameraStarted)) {
            showCamera()
        }
    }

    override fun onDestroy() {
        releaseCamera()
        executor.shutdownNow()
        super.onDestroy()
    }

    private fun applyDarkSystemBars() {
        val palette = ThemeManager.current
        window.statusBarColor = palette.darkBg
        window.navigationBarColor = palette.darkBg
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
    }

    private fun buildRoot() {
        root = FrameLayout(this).apply {
            tag = "scan_root"
            bindPalette { p -> setBackgroundColor(p.darkBg) }
        }
        // T9：顶部与底部安全区统一由 root 消费（旧系统 insets=0，cutout 项仅 API≥30 纳入 → 零变化）；必须原样返回 insets。
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            v.setPadding(0, SafeAreaInsets.topPx(insets), 0, SafeAreaInsets.navBottomPx(insets))
            insets
        }
        previewView = PreviewView(this).apply {
            tag = "scan_preview"
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            bindPalette { p -> setBackgroundColor(p.darkBg) }
        }
        root.addView(
            previewView,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )

        contentHost = FrameLayout(this).apply {
            tag = "scan_content_host"
            setPadding(
                0,
                dp(DesignTokens.HEIGHT_HEADER),
                0,
                dp(DesignTokens.SCAN_CONTENT_BOTTOM_PADDING)
            )
        }
        cameraOverlay = buildCameraOverlay()
        contentHost.addView(
            cameraOverlay,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        root.addView(
            contentHost,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )

        root.addView(buildTopBar(), FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            dp(DesignTokens.HEIGHT_HEADER),
            Gravity.TOP
        ))
        bottomBar = buildBottomBar()
        root.addView(bottomBar, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM
        ))
    }

    private fun buildTopBar(): FrameLayout {
        val bar = FrameLayout(this).apply {
            tag = "scan_top_bar"
            bindPalette { p -> setBackgroundColor(p.darkBg) }
        }
        val backButton = FrameLayout(this).apply {
            contentDescription = "返回"
            isClickable = true
            isFocusable = true
            setOnClickListener { finish() }
            val size = dp(DesignTokens.SIZE_BACK_BUTTON)
            layoutParams = FrameLayout.LayoutParams(size, size).apply {
                leftMargin = dp(DesignTokens.X_BACK_BUTTON)
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
            }
        }
        val backIcon = TintedVectorImageView(this, BasicIconType.BACK).apply {
            setTintOverride(ThemeManager.current.onDarkPrimary)
        }
        val iconSize = dp(DesignTokens.SIZE_HEADER_ICON)
        backButton.addView(backIcon, FrameLayout.LayoutParams(iconSize, iconSize, Gravity.CENTER))
        bar.addView(backButton)

        val title = uiText(
            "扫码识别设备",
            DesignTokens.TEXT_SIZE_HEADER_TITLE,
            bold = true,
            lineHeightDp = DesignTokens.LINE_HEIGHT_HEADER_TITLE,
            gravity = Gravity.CENTER_VERTICAL,
            colorSlot = { it.onDarkPrimary }
        )
        bar.addView(title, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ).apply {
            leftMargin = dp(DesignTokens.X_BACK_BUTTON + DesignTokens.SIZE_BACK_BUTTON + DesignTokens.SPACING_CARD_INNER)
        })

        val subtitle = uiText(
            when (mode) {
                ScanMode.ADD -> "添加设备"
                ScanMode.STOP -> "紧急停水"
                ScanMode.START -> "启动识别"
            },
            DesignTokens.TEXT_SIZE_CAPTION,
            lineHeightDp = DesignTokens.LINE_HEIGHT_CAPTION,
            gravity = Gravity.CENTER_VERTICAL or Gravity.END,
            colorSlot = { it.onDarkSecondary }
        )
        bar.addView(subtitle, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ).apply {
            rightMargin = dp(DesignTokens.SPACING_PAGE_X)
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
        })
        return bar
    }

    private fun buildCameraOverlay(): View {
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val frameSize = dp(DesignTokens.SCAN_VIEWFINDER_SIZE)
        val viewfinder = UiCards.darkViewfinder(this).apply {
            tag = "scan_viewfinder"
        }
        column.addView(viewfinder, LinearLayout.LayoutParams(frameSize, frameSize))
        column.addView(
            uiText(
                "将机身二维码置于框内",
                DesignTokens.TEXT_SIZE_BODY,
                lineHeightDp = DesignTokens.LINE_HEIGHT_BODY,
                gravity = Gravity.CENTER,
                colorSlot = { it.onDarkPrimary }
            ),
            uiVlp(DesignTokens.SPACING_SCAN_14)
        )
        return column
    }

    private fun buildBottomBar(): LinearLayout {
        val bar = LinearLayout(this).apply {
            tag = "scan_bottom_bar"
            orientation = LinearLayout.VERTICAL
            val px = dp(DesignTokens.SPACING_PAGE_X)
            val py = dp(DesignTokens.SCAN_BOTTOM_BAR_PADDING_V)
            setPadding(px, py, px, py + dp(DesignTokens.SCAN_BOTTOM_BAR_EXTRA_BOTTOM))
            bindPalette { p -> setBackgroundColor(p.darkSurface) }
        }
        bar.addView(
            uiText(
                "手电筒为客户端增强",
                DesignTokens.TEXT_SIZE_CAPTION,
                lineHeightDp = DesignTokens.LINE_HEIGHT_CAPTION,
                gravity = Gravity.CENTER,
                colorSlot = { it.onDarkSecondary }
            ),
            uiVlp(0)
        )
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val torch = UiButtons.dark(this, "手电筒") { toggleTorch() }
        torchButton = torch
        val manual = UiButtons.dark(this, "手输 SN") { showManualInput() }
        row.addView(torch, LinearLayout.LayoutParams(0, dp(DesignTokens.HEIGHT_BUTTON), 1f).apply {
            marginEnd = dp(DesignTokens.SPACING_SCAN_10)
        })
        row.addView(manual, LinearLayout.LayoutParams(0, dp(DesignTokens.HEIGHT_BUTTON), 1f))
        bar.addView(row, uiVlp(DesignTokens.SPACING_SCAN_10))
        return bar
    }

    private fun showPermissionDenied() {
        releaseCamera()
        permissionDeniedShown = true
        manualStateShown = false
        previewView.visibility = View.INVISIBLE
        bottomBar.visibility = View.GONE
        contentHost.removeAllViews()
        val card = UiCards.dark(this).apply { tag = "scan_permission_card" }
        card.addView(
            uiText(
                "需要相机权限才能扫码",
                DesignTokens.TEXT_SIZE_HERO,
                bold = true,
                lineHeightDp = DesignTokens.LINE_HEIGHT_HERO,
                colorSlot = { it.onDarkPrimary }
            )
        )
        card.addView(
            uiText(
                "你可以前往系统设置开启相机权限，或手动输入设备 SN 继续。",
                DesignTokens.TEXT_SIZE_BODY,
                lineHeightDp = DesignTokens.LINE_HEIGHT_BODY,
                colorSlot = { it.onDarkSecondary }
            ),
            uiVlp(DesignTokens.SPACING_SCAN_10)
        )
        card.addView(
            UiButtons.dark(this, "去系统设置") { openAppSettings() },
            uiVlp(DesignTokens.SPACING_SCAN_20)
        )
        card.addView(
            UiButtons.dark(this, "手输 SN") { showManualInput() },
            uiVlp(DesignTokens.SPACING_SCAN_10)
        )
        contentHost.addView(
            card,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            ).apply {
                leftMargin = dp(DesignTokens.SCAN_CARD_MARGIN_H)
                rightMargin = dp(DesignTokens.SCAN_CARD_MARGIN_H)
            }
        )
    }

    private fun showManualInput() {
        releaseCamera()
        manualStateShown = true
        permissionDeniedShown = false
        previewView.visibility = View.INVISIBLE
        bottomBar.visibility = View.GONE
        contentHost.removeAllViews()
        val card = UiCards.dark(this).apply { tag = "scan_manual_card" }
        card.addView(
            uiText(
                "手动输入设备 SN",
                DesignTokens.TEXT_SIZE_HERO,
                bold = true,
                lineHeightDp = DesignTokens.LINE_HEIGHT_HERO,
                colorSlot = { it.onDarkPrimary }
            )
        )
        card.addView(
            uiText(
                "输入机身标签上的设备编号",
                DesignTokens.TEXT_SIZE_BODY,
                lineHeightDp = DesignTokens.LINE_HEIGHT_BODY,
                colorSlot = { it.onDarkSecondary }
            ),
            uiVlp(DesignTokens.SPACING_SCAN_8)
        )
        val input = UiInputs.dark(this, "设备 SN").apply { tag = "scan_manual_input" }
        card.addView(input, uiVlp(DesignTokens.SPACING_SCAN_16))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val cancel = UiButtons.dark(this, "取消") {
            if (hasCameraPermission()) showCamera() else showPermissionDenied()
        }
        val confirm = UiButtons.dark(this, "确认") {
            val sn = input.text?.toString()?.trim().orEmpty()
            if (sn.isEmpty()) toast("请输入设备 SN") else returnResult(sn, manual = true)
        }
        row.addView(cancel, LinearLayout.LayoutParams(0, dp(DesignTokens.HEIGHT_BUTTON), 1f).apply {
            marginEnd = dp(DesignTokens.SPACING_SCAN_10)
        })
        row.addView(confirm, LinearLayout.LayoutParams(0, dp(DesignTokens.HEIGHT_BUTTON), 1f))
        card.addView(row, uiVlp(DesignTokens.SPACING_SCAN_16))
        contentHost.addView(
            card,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            ).apply {
                leftMargin = dp(DesignTokens.SCAN_CARD_MARGIN_H)
                rightMargin = dp(DesignTokens.SCAN_CARD_MARGIN_H)
            }
        )
    }

    private fun showCamera() {
        if (!hasCameraPermission()) {
            showPermissionDenied()
            return
        }
        permissionDeniedShown = false
        manualStateShown = false
        previewView.visibility = View.VISIBLE
        bottomBar.visibility = View.VISIBLE
        contentHost.removeAllViews()
        contentHost.addView(
            cameraOverlay,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        startCamera()
    }

    private fun startCamera() {
        if (cameraStarted || !hasCameraPermission()) return
        cameraStarted = true
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            if (isFinishing || isDestroyed) return@addListener
            try {
                val provider = future.get()
                cameraProvider = provider
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                scanner = BarcodeScanning.getClient()
                analysis.setAnalyzer(executor) { imageProxy -> analyzeImage(imageProxy) }
                provider.unbindAll()
                camera = provider.bindToLifecycle(
                    this,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis
                )
                updateTorchButton()
            } catch (e: Exception) {
                cameraStarted = false
                toast("相机启动失败：${e.message ?: "未知错误"}")
            }
        }, ContextCompat.getMainExecutor(this))
    }

    @androidx.annotation.OptIn(ExperimentalGetImage::class)
    private fun analyzeImage(imageProxy: ImageProxy) {
        if (found) {
            imageProxy.close()
            return
        }
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }
        val activeScanner = scanner
        if (activeScanner == null) {
            imageProxy.close()
            return
        }
        val input = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
        ScanProcessGuard.submitOrClose(
            process = {
                activeScanner.process(input)
                    .addOnSuccessListener { codes ->
                        if (found) return@addOnSuccessListener
                        for (code in codes) {
                            val raw = code.rawValue ?: continue
                            val sn = QiekjClient.extractSnFromQr(raw)
                            if (!sn.isNullOrEmpty() && !found) {
                                found = true
                                runOnUiThread { returnResult(sn) }
                                break
                            }
                        }
                    }
                    .addOnCompleteListener { imageProxy.close() }
            },
            closeFrame = { imageProxy.close() }
        )
    }

    private fun toggleTorch() {
        val cam = camera
        if (cam == null) {
            toast("相机尚未就绪")
            return
        }
        if (!cam.cameraInfo.hasFlashUnit()) {
            toast("当前设备没有闪光灯")
            return
        }
        torchOn = !torchOn
        cam.cameraControl.enableTorch(torchOn)
        updateTorchButton()
    }

    private fun updateTorchButton() {
        val btn = torchButton ?: return
        btn.text = if (torchOn) "手电筒 · 开" else "手电筒"
        btn.setActive(torchOn)
    }

    private fun returnResult(sn: String, manual: Boolean = false) {
        if (isFinishing || isDestroyed) return
        releaseCamera()
        setResult(
            RESULT_OK,
            Intent()
                .putExtra(RESULT_SN, sn)
                .putExtra(RESULT_MODE, mode.wire)
                .putExtra(RESULT_MANUAL, manual)
        )
        finish()
    }

    private fun releaseCamera() {
        cameraStarted = false
        camera = null
        torchOn = false
        updateTorchButton()
        cameraProvider?.unbindAll()
        cameraProvider = null
        scanner?.close()
        scanner = null
    }

    private fun openAppSettings() {
        startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:$packageName")
            )
        )
    }

    private fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }
}
