package com.falconvpn.app

import android.content.Context
import android.util.Log
import libv2ray.Libv2ray
import libv2ray.V2RayPoint
import libv2ray.V2RayVPNServiceSupportsSet

/**
 * Controls the Xray-core engine via AndroidLibXrayLite.
 * The VPN service passes itself as the [V2RayVPNServiceSupportsSet] implementor.
 */
object XrayController {

    private const val TAG = "XrayController"
    private var v2rayPoint: V2RayPoint? = null

    val isRunning: Boolean
        get() = v2rayPoint?.isRunning == true

    /**
     * Start Xray with the given JSON config.
     * [support] is the VPN service that handles TUN setup and socket protection.
     */
    fun start(
        context: Context,
        configJson: String,
        support: V2RayVPNServiceSupportsSet
    ) {
        stopInternal()
        val point = Libv2ray.newV2RayPoint(support, false)
        point.configureFileContent = configJson
        point.domainName = "" // optional: set to "FalconVPN" for logging
        point.runLoop(false)
        v2rayPoint = point
        Log.i(TAG, "Xray started")
    }

    /** Stop Xray engine */
    fun stop() {
        stopInternal()
        Log.i(TAG, "Xray stopped")
    }

    private fun stopInternal() {
        try {
            v2rayPoint?.stopLoop()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping Xray: ${e.message}")
        }
        v2rayPoint = null
    }
}
