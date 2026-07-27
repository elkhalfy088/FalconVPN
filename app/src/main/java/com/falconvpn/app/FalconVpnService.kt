package com.falconvpn.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import libv2ray.V2RayVPNServiceSupportsSet

class FalconVpnService : VpnService(), V2RayVPNServiceSupportsSet {

    companion object {
        const val ACTION_START            = "com.falconvpn.app.START_VPN"
        const val ACTION_STOP             = "com.falconvpn.app.STOP_VPN"
        const val EXTRA_CONFIG_JSON       = "config_json"
        const val EXTRA_SERVER_NAME       = "server_name"

        private const val CHANNEL_ID      = "falcon_vpn_channel"
        private const val NOTIFICATION_ID = 1
        private const val TAG             = "FalconVpnService"

        var instance: FalconVpnService? = null
            private set
    }

    private var tunInterface: ParcelFileDescriptor? = null

    // ── Android Service lifecycle ──────────────────────────────────────────

    override fun onCreate() {
        super.onCreate()
        instance = this
        createNotificationChannel()
        Log.i(TAG, "Service created")
    }

    override fun onDestroy() {
        disconnectInternal()
        instance = null
        super.onDestroy()
        Log.i(TAG, "Service destroyed")
    }

    override fun onRevoke() {
        Log.w(TAG, "VPN revoked by system")
        disconnectInternal()
        super.onRevoke()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, buildNotification("جاري الاتصال..."), 1073741824)
        } else {
            startForeground(NOTIFICATION_ID, buildNotification("جاري الاتصال..."))
        }

        return when (intent?.action) {
            ACTION_START -> {
                val configJson  = intent.getStringExtra(EXTRA_CONFIG_JSON)
                val serverName  = intent.getStringExtra(EXTRA_SERVER_NAME) ?: "FalconVPN"
                if (!configJson.isNullOrEmpty()) {
                    Thread { connectInternal(configJson, serverName) }.start()
                    START_STICKY
                } else {
                    Log.e(TAG, "Missing config JSON")
                    stopSelf()
                    START_NOT_STICKY
                }
            }
            ACTION_STOP -> {
                disconnectInternal()
                START_NOT_STICKY
            }
            else -> {
                Log.w(TAG, "Unknown action: ${intent?.action}")
                stopSelf()
                START_NOT_STICKY
            }
        }
    }

    // ── Connect / Disconnect ───────────────────────────────────────────────

    private fun connectInternal(configJson: String, serverName: String) {
        try {
            XrayController.start(this, configJson, this)
            updateNotification("متصل • $serverName")
            sendBroadcast(Intent(ACTION_VPN_STATE_CHANGED).putExtra("connected", true))
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start Xray: ${e.message}", e)
            sendBroadcast(Intent(ACTION_VPN_STATE_CHANGED).putExtra("connected", false))
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun disconnectInternal() {
        XrayController.stop()
        tunInterface?.close()
        tunInterface = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        sendBroadcast(Intent(ACTION_VPN_STATE_CHANGED).putExtra("connected", false))
    }

    // ── V2RayVPNServiceSupportsSet implementation ──────────────────────────

    /**
     * Called by Xray core to create the TUN interface and return its fd.
     * The [conf] parameter carries JSON with "VpnService" settings.
     */
    override fun setup(conf: String): Long {
        Log.i(TAG, "setup() called: $conf")
        try {
            val builder = Builder()
            builder.setSession("FalconVPN")
            builder.setMtu(1500)
            builder.addAddress("10.0.0.1", 24)
            builder.addDnsServer("1.1.1.1")
            builder.addDnsServer("8.8.8.8")
            builder.addRoute("0.0.0.0", 0)   // route all IPv4 traffic through VPN
            builder.addDisallowedApplication(packageName) // don't tunnel own traffic

            tunInterface?.close()
            val pfd = builder.establish() ?: return -1
            tunInterface = pfd
            return pfd.fd.toLong()
        } catch (e: Exception) {
            Log.e(TAG, "setup() error: ${e.message}", e)
            return -1
        }
    }

    override fun shutdown(): Long {
        Log.i(TAG, "shutdown() called")
        tunInterface?.close()
        tunInterface = null
        return 0
    }

    override fun protect(l: Long): Boolean {
        return protect(l.toInt())
    }

    override fun onEmitStatus(level: Long, message: String): Long {
        Log.i(TAG, "Xray [$level]: $message")
        return 0
    }

    // ── Notification helpers ───────────────────────────────────────────────

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "FalconVPN Status",
            NotificationManager.IMPORTANCE_LOW
        )
        channel.description = "حالة اتصال FalconVPN"
        channel.setShowBadge(false)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun buildNotification(text: String): Notification {
        val intent        = Intent(this, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP }
        val contentIntent = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)

        val stopIntent   = Intent(this, FalconVpnService::class.java).apply { action = ACTION_STOP }
        val stopPending  = PendingIntent.getService(this, 1, stopIntent, PendingIntent.FLAG_IMMUTABLE)

        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("FalconVPN")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentIntent(contentIntent)
            .addAction(Notification.Action.Builder(null, "قطع الاتصال", stopPending).build())
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(text: String) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(text))
    }

    companion object {
        const val ACTION_VPN_STATE_CHANGED = "com.falconvpn.app.VPN_STATE_CHANGED"
    }
}
