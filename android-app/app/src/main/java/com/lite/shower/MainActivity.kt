package com.lite.shower

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.location.Location
import android.location.LocationManager
import android.os.Bundle
import android.text.InputType
import android.text.method.ScrollingMovementMethod
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.ArrayAdapter
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.lite.shower.data.ApiResult
import com.lite.shower.data.PrecheckResult
import com.lite.shower.data.QiekjClient
import com.lite.shower.data.RunPhase
import com.lite.shower.data.SkuInfo
import com.lite.shower.data.TokenStore
import com.lite.shower.ui.CaptchaDialog
import com.lite.shower.ui.ScanActivity
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    private val client = QiekjClient()
    private lateinit var tokenStore: TokenStore

    private lateinit var tvTokenState: TextView
    private lateinit var etPhone: EditText
    private lateinit var etSms: EditText
    private lateinit var etToken: EditText
    private lateinit var etSn: EditText
    private lateinit var spinnerSku: Spinner
    private lateinit var tvPrecheck: TextView
    private lateinit var tvLocation: TextView
    private lateinit var tvRunState: TextView
    private lateinit var tvLog: TextView
    private lateinit var btnStart: Button
    private lateinit var btnEnd: Button

    private var lastCaptchaParam: String = ""
    private var precheckResult: PrecheckResult? = null
    private val skuIds = mutableListOf<String>()
    private var curLat: Double? = null
    private var curLng: Double? = null

    private var phase: RunPhase = RunPhase.IDLE
    private var orderNo: String = ""
    private var goodsId: String = ""
    private var monitorJob: Job? = null
    private val uiLogs = mutableListOf<String>()

    private val scanLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == RESULT_OK) {
            val sn = res.data?.getStringExtra("sn").orEmpty()
            if (sn.isNotEmpty()) {
                etSn.setText(sn)
                runPrecheck(sn)
            }
        }
    }

    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants[Manifest.permission.ACCESS_FINE_LOCATION] == true || grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true) {
            fetchLocation()
        } else {
            tvLocation.text = "定位权限被拒绝，可手动输入经纬度"
            Toast.makeText(this, "定位权限被拒绝", Toast.LENGTH_SHORT).show()
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun makeBtn(text: String, color: Int = Color.parseColor("#1B6EF3"), onClick: () -> Unit): Button {
        return Button(this).apply {
            this.text = text
            setBackgroundColor(color)
            setTextColor(Color.WHITE)
            setOnClickListener { onClick() }
        }
    }

    private fun makeInput(hint: String, inputType: Int = InputType.TYPE_CLASS_TEXT): EditText {
        return EditText(this).apply {
            this.hint = hint
            this.inputType = inputType
            textSize = 14f
        }
    }

    @SuppressLint("SetTextI18n")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tokenStore = TokenStore(this)
        client.setToken(tokenStore.loadToken())

        val scroll = ScrollView(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(24))
        }
        scroll.addView(root)
        setContentView(scroll)

        root.addView(TextView(this).apply {
            text = "胖乖淋浴 · 轻量客户端"
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, dp(8))
        })

        // 1. 常驻红色远程结束（始终可见、随时可点）
        btnEnd = makeBtn("【远程结束淋浴】（出水异常随时点我）", Color.parseColor("#D93025")) { confirmRemoteEnd() }
        root.addView(btnEnd, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54)).apply { bottomMargin = dp(12) })

        tvRunState = TextView(this).apply {
            text = "当前状态：空闲"
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setBackgroundColor(Color.parseColor("#F1F3F4"))
        }
        root.addView(tvRunState)

        // 2. 登录与 Token
        root.addView(sectionTitle("1. 登录 / Token（仅本地加密存储）"))
        tvTokenState = TextView(this).apply { textSize = 13f }
        root.addView(tvTokenState)
        etPhone = makeInput("手机号", InputType.TYPE_CLASS_PHONE)
        root.addView(etPhone)
        val smsRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        etSms = makeInput("短信验证码", InputType.TYPE_CLASS_NUMBER).apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) }
        val btnSms = makeBtn("滑块并获取验证码") { doSmsCaptchaFlow() }
        smsRow.addView(etSms)
        smsRow.addView(btnSms)
        root.addView(smsRow)
        val loginRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val btnLogin = makeBtn("短信登录") { doSmsLogin() }
        val btnClearTk = makeBtn("清除 Token", Color.parseColor("#5F6368")) {
            client.setToken(""); tokenStore.clear(); refreshTokenLabel(); toast("已清除本地 Token")
        }
        loginRow.addView(btnLogin, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        loginRow.addView(btnClearTk, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(loginRow)
        etToken = makeInput("或粘贴已有 Token 后点右侧导入")
        root.addView(etToken)
        root.addView(makeBtn("导入 Token", Color.parseColor("#3C4043")) {
            val t = etToken.text.toString().trim()
            if (t.length < 8 || t.contains(Regex("\\s"))) { toast("Token 格式无效"); return@makeBtn }
            client.setToken(t); tokenStore.saveToken(t); etToken.setText(""); refreshTokenLabel(); toast("Token 已导入并加密保存")
        })

        // 3. 扫码与预检
        root.addView(sectionTitle("2. 扫码识别与预检"))
        val snRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        etSn = makeInput("设备 SN（扫码或手输）").apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) }
        snRow.addView(etSn)
        snRow.addView(makeBtn("扫码") { scanLauncher.launch(Intent(this, ScanActivity::class.java)) })
        root.addView(snRow)
        root.addView(makeBtn("只读预检（查设备/SKU/实名风控，不产生费用）", Color.parseColor("#188038")) {
            val sn = etSn.text.toString().trim()
            if (sn.isNotEmpty()) runPrecheck(sn) else toast("请先扫码或输入 SN")
        })
        spinnerSku = Spinner(this)
        root.addView(spinnerSku)
        tvPrecheck = TextView(this).apply { text = "尚未预检"; textSize = 13f; setPadding(0, dp(6), 0, dp(6)) }
        root.addView(tvPrecheck)

        // 4. 定位
        root.addView(sectionTitle("3. 现场定位（经纬度参与服务端风控签名）"))
        tvLocation = TextView(this).apply { text = "尚未获取定位"; textSize = 13f }
        root.addView(tvLocation)
        root.addView(makeBtn("获取当前 GPS 定位", Color.parseColor("#5F6368")) { requestLocPermission() })

        // 5. 启动
        root.addView(sectionTitle("4. 启动设备（默认支付宝免密自动扣费）"))
        btnStart = makeBtn("启动淋浴（需二次确认）", Color.parseColor("#1B6EF3")) { confirmUnlock() }
        root.addView(btnStart, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)))

        // 日志
        root.addView(sectionTitle("运行日志（已脱敏，不含 Token/密钥）"))
        tvLog = TextView(this).apply {
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setBackgroundColor(Color.parseColor("#F8F9FA"))
            setPadding(dp(8), dp(8), dp(8), dp(8))
            movementMethod = ScrollingMovementMethod()
        }
        root.addView(tvLog, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(220)))

        refreshTokenLabel()
    }

    private fun sectionTitle(t: String): TextView = TextView(this).apply {
        text = t
        textSize = 15f
        setTypeface(null, Typeface.BOLD)
        setPadding(0, dp(14), 0, dp(6))
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()

    private fun log(msg: String) {
        runOnUiThread {
            val clean = msg.replace(Regex("(?i)(token|sign|orderRiskSign)\\s*[=:]\\s*[^\\s,&]+"), "$1=<hidden>")
            uiLogs.add("${java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.CHINA).format(java.util.Date())}  $clean")
            if (uiLogs.size > 120) uiLogs.removeAt(0)
            tvLog.text = uiLogs.joinToString("\n")
        }
    }

    private fun setPhase(p: RunPhase, text: String) {
        phase = p
        runOnUiThread {
            tvRunState.text = "当前状态：${text}（$p）"
            val color = when (p) {
                RunPhase.RUNNING -> "#E6F4EA"
                RunPhase.UNLOCKING, RunPhase.CONFIRMING -> "#FEF7E0"
                RunPhase.FAILED -> "#FCE8E6"
                else -> "#F1F3F4"
            }
            tvRunState.setBackgroundColor(Color.parseColor(color))
            btnStart.isEnabled = p != RunPhase.UNLOCKING && p != RunPhase.CONFIRMING && p != RunPhase.RUNNING
        }
    }

    @SuppressLint("SetTextI18n")
    private fun refreshTokenLabel() {
        val has = client.token.isNotBlank()
        tvTokenState.text = if (has) "Token 已加载（长度 ${client.token.length}，已加密本地保存）" else "未登录（请短信登录或粘贴 Token）"
    }

    private fun doSmsCaptchaFlow() {
        val phone = etPhone.text.toString().trim()
        if (!phone.matches(Regex("^1\\d{10}$"))) { toast("请填写正确手机号"); return }
        CaptchaDialog.show(this) { param ->
            if (param.isNullOrBlank()) return@show
            lastCaptchaParam = param
            lifecycleScope.launch {
                try {
                    toast("滑块已通过，正在请求发送短信...")
                    val msg = client.sendSmsWithCaptcha(phone, param)
                    log(msg)
                    toast(msg)
                } catch (e: Exception) {
                    log("发短信失败：${e.message}")
                    toast(e.message ?: "发送失败")
                }
            }
        }
    }

    private fun doSmsLogin() {
        val phone = etPhone.text.toString().trim()
        val code = etSms.text.toString().trim()
        lifecycleScope.launch {
            try {
                client.loginBySms(phone, code)
                tokenStore.saveToken(client.token)
                etSms.setText("")
                refreshTokenLabel()
                log("短信登录成功，Token 已加密保存")
                toast("登录成功")
            } catch (e: Exception) {
                log("登录失败：${e.message}")
                toast(e.message ?: "登录失败")
            }
        }
    }

    private fun runPrecheck(sn: String) {
        if (client.token.isBlank()) { toast("请先登录或导入 Token"); return }
        setPhase(RunPhase.PRECHECKED, "正在预检...")
        lifecycleScope.launch {
            try {
                val res = client.precheck(sn) { log(it) }
                precheckResult = res
                goodsId = res.goodsId
                skuIds.clear()
                skuIds.addAll(res.skus.map { it.skuId })
                val labels = res.skus.map { "${it.feature.ifBlank { it.name }} (${it.skuId}) ￥${it.price}" }
                spinnerSku.adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, labels)
                val sb = StringBuilder()
                sb.append("goodsId=${res.goodsId}  category=${res.categoryCode}  蓝牙=${res.isBluetooth}  计费=${res.payment}\n")
                sb.append("支持App结束=${res.supportAppUserFinish}  实名要求=${res.needRealName}\n")
                if (res.warnings.isNotEmpty()) sb.append("提示：" + res.warnings.joinToString("；") + "\n")
                if (res.blockers.isNotEmpty()) sb.append("拦截：" + res.blockers.joinToString("；")) else sb.append("预检通过，可在定位后启动")
                tvPrecheck.text = sb.toString()
                log("预检完成：canUnlock=${res.canAttemptUnlock}, blockers=${res.blockers}")
                setPhase(RunPhase.PRECHECKED, if (res.canAttemptUnlock) "预检通过" else "预检存在拦截项")
            } catch (e: Exception) {
                log("预检异常：${e.message}")
                tvPrecheck.text = "预检异常：${e.message}"
                setPhase(RunPhase.IDLE, "预检失败")
            }
        }
    }

    private fun requestLocPermission() {
        permLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    @SuppressLint("MissingPermission")
    private fun fetchLocation() {
        val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        var best: Location? = null
        for (provider in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
            try {
                val loc = lm.getLastKnownLocation(provider)
                if (loc != null && (best == null || loc.time > best.time)) best = loc
            } catch (_: Exception) {}
        }
        if (best != null && best.accuracy <= 1000f) {
            curLat = best.latitude
            curLng = best.longitude
            tvLocation.text = "定位：lat=${"%.5f".format(curLat)} lng=${"%.5f".format(curLng)} (精度 ${best.accuracy.toInt()}m)"
            return
        }
        tvLocation.text = "正在实时定位中（若在室内请靠近窗户，或稍等 10 秒再点）..."
        try {
            val provider = if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) LocationManager.GPS_PROVIDER else LocationManager.NETWORK_PROVIDER
            lm.requestSingleUpdate(provider, { loc ->
                curLat = loc.latitude; curLng = loc.longitude
                tvLocation.text = "定位：lat=${"%.5f".format(curLat)} lng=${"%.5f".format(curLng)} (精度 ${loc.accuracy.toInt()}m)"
            }, null)
        } catch (e: Exception) {
            tvLocation.text = "定位失败：${e.message}（可靠近窗户后重试）"
        }
    }

    private fun confirmUnlock() {
        val pre = precheckResult ?: run { toast("请先执行只读预检"); return }
        if (!pre.canAttemptUnlock) { toast("预检未通过：${pre.blockers.joinToString("；")}"); return }
        if (phase == RunPhase.UNLOCKING || phase == RunPhase.CONFIRMING || phase == RunPhase.RUNNING) {
            toast("当前已有进行中的用水流程，为防止重复启动已拒绝")
            return
        }
        if (client.token.isBlank()) { toast("未登录"); return }
        val lat = curLat
        val lng = curLng
        if (lat == null || lng == null) { toast("请先获取现场 GPS 定位"); requestLocPermission(); return }
        val chosenIdx = spinnerSku.selectedItemPosition.coerceIn(0, (skuIds.size - 1).coerceAtLeast(0))
        val skuId = skuIds.getOrNull(chosenIdx) ?: pre.skuId

        AlertDialog.Builder(this)
            .setTitle("确认启动淋浴？")
            .setMessage("设备 SN：${pre.sn}\nSKU：$skuId\n坐标：$lat, $lng\n\n确认将：\n1. 绑定支付宝免密渠道(method=15)\n2. 发起远程解锁下单\n3. 设备出水后自动计费，结束后免密自动扣款\n\n请确认你就在该设备旁，且使用自己账号。")
            .setPositiveButton("确认启动一次") { _, _ -> doUnlock(pre, skuId, lat, lng) }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun doUnlock(pre: PrecheckResult, skuId: String, lat: Double, lng: Double) {
        if (phase == RunPhase.UNLOCKING || phase == RunPhase.CONFIRMING || phase == RunPhase.RUNNING) return
        setPhase(RunPhase.UNLOCKING, "正在解锁下单...")
        lifecycleScope.launch {
            val (ok, msg) = client.unlockOnce(pre, skuId, lat, lng) { log(it) }
            if (!ok) {
                setPhase(RunPhase.FAILED, "解锁未成功")
                AlertDialog.Builder(this@MainActivity).setTitle("解锁未成功").setMessage(msg).setPositiveButton("知道了", null).show()
                return@launch
            }
            val parts = msg.split("|")
            val msgId = parts[0]
            orderNo = parts.getOrElse(1) { "" }
            log("解锁已受理，msgId 已获取，开始 15s 启动确认轮询")
            setPhase(RunPhase.CONFIRMING, "正在确认设备出水...")
            val started = client.pollMsgSync(msgId) { attempt, success, info ->
                log("msg/sync #$attempt: $info ${if (success) "-> 成功" else ""}")
            }
            if (started) {
                setPhase(RunPhase.RUNNING, "设备已启动，正在用水")
                startShowerWatch(skuId)
            } else {
                setPhase(RunPhase.TIMEOUT, "15s 未确认启动（请留意现场设备状态）")
                toast("15 秒未收到 OK 确认，设备可能仍在启动；若不出水可远程结束")
            }
        }
    }

    private fun startShowerWatch(skuId: String) {
        monitorJob?.cancel()
        monitorJob = lifecycleScope.launch {
            while (phase == RunPhase.RUNNING) {
                try {
                    val r = client.callApi("/goods/shower/sync", mapOf("skuId" to skuId))
                    val d = r.dataObj
                    val status = d?.optInt("status", -1) ?: -1
                    val amount = d?.optString("amount", "-") ?: "-"
                    runOnUiThread { tvRunState.text = "当前状态：用水中 status=$status 金额=$amount orderNo=$orderNo" }
                    if (status == 3 || status == 5) {
                        setPhase(RunPhase.ENDED, "用水已结束（status=$status），免密将自动扣费")
                        break
                    } else if (status == 6) {
                        setPhase(RunPhase.FAILED, "设备异常（status=6），请检查设备")
                        break
                    }
                } catch (e: Exception) {
                    log("shower/sync 网络异常（继续监测）：${e.message}")
                }
                delay(1500)
            }
        }
    }

    private fun confirmRemoteEnd() {
        val gid = goodsId.ifBlank { precheckResult?.goodsId.orEmpty() }
        if (gid.isBlank()) { toast("尚未识别设备 goodsId，请先扫码预检"); return }
        AlertDialog.Builder(this)
            .setTitle("确认远程结束当前淋浴？")
            .setMessage("goodsId=$gid\norderNo=${orderNo.ifBlank { "(将不附带)" }}")
            .setPositiveButton("立即远程结束") { _, _ ->
                monitorJob?.cancel()
                lifecycleScope.launch {
                    val (ok, msg) = client.remoteEnd(gid, orderNo)
                    log(msg)
                    toast(msg)
                    setPhase(if (ok) RunPhase.ENDED else RunPhase.RUNNING, msg)
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }
}