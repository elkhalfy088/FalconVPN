package com.falconvpn.app

import android.content.Context
import android.util.Log
import libv2ray.CoreCallbackHandler
import libv2ray.CoreController
import libv2ray.Libv2ray

/**
 * Controls the Xray-core engine via AndroidLibXrayLite v26.x.
 * API: Libv2ray.newCoreController(handler) → CoreController.startLoop(config, tunFd)
 */
object XrayController {

    private const val TAG = "XrayController"
    private var controller: CoreController? = null

    val isRunning: Boolean
        get() = controller?.isRunning == true

    /**
     * Initialize environment (call once, e.g. in Application.onCreate or before first start).
     */
    fun init(context: Context) {
        val envPath = context.filesDir.absolutePath
        Libv2ray.initCoreEnv(envPath, "xray")
        Log.i(TAG, "initCoreEnv done: $envPath | core=${Libv2ray.checkVersionX()}")
    }

    /**
     * Start Xray with given JSON config and TUN file descriptor.
     * [tunFd] is the integer fd from ParcelFileDescriptor.fd.
     * [handler] receives lifecycle callbacks (startup/shutdown/status).
     */
    fun start(configJson: String, tunFd: Int, handler: CoreCallbackHandler) {
        stopInternal()
        val ctrl = Libv2ray.newCoreController(handler)
        ctrl.startLoop(configJson, tunFd.toLong())
        controller = ctrl
        Log.i(TAG, "Xray startLoop called, tunFd=$tunFd")
    }

    fun stop() {
        stopInternal()
    }

    private fun stopInternal() {
        try {
            controller?.stopLoop()
        } catch (e: Exception) {
            Log.w(TAG, "stopLoop error: ${e.message}")
        }
        controller = null
    }
}
