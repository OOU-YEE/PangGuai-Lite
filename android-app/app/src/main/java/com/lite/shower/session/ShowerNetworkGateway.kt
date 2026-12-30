package com.lite.shower.session

import com.lite.shower.data.CouponSelection
import com.lite.shower.data.PrecheckResult
import com.lite.shower.data.QiekjClient

data class ShowerSyncReading(
    val status: Int,
    val transportError: String? = null,
    val code: Int? = null,
    val msg: String = ""
)

interface ShowerNetworkGateway {
    suspend fun precheck(sn: String, onLog: (String) -> Unit): PrecheckResult
    suspend fun unlockOnce(
        pre: PrecheckResult,
        skuId: String,
        lat: Double,
        lng: Double,
        onLog: (String) -> Unit,
        useIntegral: Boolean = false,
        selectedCoupon: CouponSelection? = null
    ): Pair<Boolean, String>

    suspend fun pollMsgSync(msgId: String, onAttempt: (Int, Boolean, String) -> Unit): Boolean
    suspend fun showerSync(skuId: String): ShowerSyncReading
    suspend fun remoteEnd(goodsId: String, orderNo: String): Pair<Boolean, String>
    suspend fun sendSmsWithCaptcha(phone: String, captchaVerifyParam: String): String
}

internal fun applyStoredToken(storedToken: String, currentClientToken: String, setToken: (String) -> Unit) {
    val normalized = storedToken.trim()
    if (normalized != currentClientToken) {
        setToken(normalized)
    }
}

class QiekjNetworkGateway(private val client: QiekjClient) : ShowerNetworkGateway {
    override suspend fun precheck(sn: String, onLog: (String) -> Unit): PrecheckResult {
        return client.precheck(sn, onLog)
    }

    override suspend fun unlockOnce(
        pre: PrecheckResult,
        skuId: String,
        lat: Double,
        lng: Double,
        onLog: (String) -> Unit,
        useIntegral: Boolean,
        selectedCoupon: CouponSelection?
    ): Pair<Boolean, String> {
        return client.unlockOnce(pre, skuId, lat, lng, onLog, useIntegral, selectedCoupon)
    }

    override suspend fun pollMsgSync(msgId: String, onAttempt: (Int, Boolean, String) -> Unit): Boolean {
        return client.pollMsgSync(msgId, onAttempt)
    }

    override suspend fun showerSync(skuId: String): ShowerSyncReading {
        val r = client.callApi("/goods/shower/sync", mapOf("skuId" to skuId))
        val status = r.dataObj?.optInt("status", -1) ?: -1
        return ShowerSyncReading(
            status = status,
            transportError = r.transportError,
            code = r.code,
            msg = r.msg
        )
    }

    override suspend fun remoteEnd(goodsId: String, orderNo: String): Pair<Boolean, String> {
        return client.remoteEnd(goodsId, orderNo)
    }

    override suspend fun sendSmsWithCaptcha(phone: String, captchaVerifyParam: String): String {
        return client.sendSmsWithCaptcha(phone, captchaVerifyParam)
    }
}
