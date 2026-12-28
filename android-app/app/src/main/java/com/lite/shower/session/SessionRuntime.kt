package com.lite.shower.session

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.SystemClock
import android.provider.Settings
import com.lite.shower.data.DeviceStore
import com.lite.shower.data.DeviceStoreThemeBridge
import com.lite.shower.data.QiekjClient
import com.lite.shower.data.TokenReadCache
import com.lite.shower.data.TokenStore
import kotlinx.coroutines.Dispatchers

object SessionRuntime {
    private val initLock = Any()

    @Volatile
    private var deviceStoreInstance: DeviceStore? = null

    @Volatile
    private var themeBridgeInstance: DeviceStoreThemeBridge? = null

    @Volatile
    private var controllerInstance: ShowerSessionController? = null

    private var sharedClient: QiekjClient? = null
    private var sharedTokenStore: TokenStore? = null

    @Volatile
    private var appContext: Context? = null

    fun deviceStore(context: Context): DeviceStore {
        deviceStoreInstance?.let { return it }
        synchronized(initLock) {
            deviceStoreInstance?.let { return it }
            val store = DeviceStore.create(context.applicationContext)
            deviceStoreInstance = store
            val bridge = DeviceStoreThemeBridge(store)
            bridge.restoreOnColdStart()
            themeBridgeInstance = bridge
            return store
        }
    }

    fun themeBridge(context: Context): DeviceStoreThemeBridge {
        deviceStore(context)
        return themeBridgeInstance!!
    }

    fun controller(context: Context): ShowerSessionController {
        controllerInstance?.let { existing ->
            syncTokenFromStore()
            return existing
        }
        synchronized(initLock) {
            controllerInstance?.let { existing ->
                syncTokenFromStore()
                return existing
            }
            val app = context.applicationContext
            appContext = app
            val store = deviceStore(app)
            val tokenStore = TokenStore(app)
            val client = QiekjClient()
            val savedToken = TokenReadCache.load(app, tokenStore)
            if (savedToken.isNotBlank()) client.setToken(savedToken)
            sharedClient = client
            sharedTokenStore = tokenStore
            val controller = ShowerSessionController(
                network = QiekjNetworkGateway(client),
                deviceStore = store,
                locationTracker = LocationTracker(AndroidLocationGateway(app), elapsedRealtimeProvider = { SystemClock.elapsedRealtime() }),
                hasTokenProvider = { client.token.isNotBlank() || TokenReadCache.load(app, tokenStore).isNotBlank() },
                elapsedRealtimeProvider = { SystemClock.elapsedRealtime() },
                wallClockProvider = { System.currentTimeMillis() },
                bootCountProvider = { readBootCount(app) },
                bootWallMsProvider = { System.currentTimeMillis() - SystemClock.elapsedRealtime() },
                dispatcher = Dispatchers.Default
            )
            controllerInstance = controller
            registerNetworkCallback(app, controller)
            return controller
        }
    }

    fun syncTokenFromStore() {
        val tokenStore = sharedTokenStore ?: return
        val client = sharedClient ?: return
        val app = appContext ?: return
        applyStoredToken(TokenReadCache.load(app, tokenStore), client.token, client::setToken)
    }

    private fun readBootCount(context: Context): Long {
        return try {
            Settings.Global.getLong(context.contentResolver, Settings.Global.BOOT_COUNT, -1L)
        } catch (_: Exception) {
            -1L
        }
    }

    private fun registerNetworkCallback(app: Context, controller: ShowerSessionController) {
        try {
            val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    controller.onNetworkAvailable()
                }

                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                    if (networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                        controller.onNetworkAvailable()
                    }
                }
            }
            cm.registerNetworkCallback(NetworkRequest.Builder().build(), callback)
        } catch (_: Exception) {
        }
    }
}
