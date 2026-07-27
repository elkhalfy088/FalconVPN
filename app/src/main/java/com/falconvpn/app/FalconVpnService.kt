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
import libv2ray.CoreCallbackHandler

class FalconVpnService : VpnService(), CoreCallbackHandler {

    companion object {
        const val ACTION_START       = "com.falconvpn.app.START_VPN"
        const val ACTION_STOP        = "com.falconvpn.app.STOP_VPN"
        const val EXTRA_CONFIG_JSON  = "config_json"
        const val EXTRA_SERVER_NAME  = "server_name"
        const val ACTION_STATE       = "com.falconvpn.app.VPN_STATE_CHANGED"

        private const val CHANNEL_ID      = "falcon_vpn"
        private const val NOTIFICATION_ID = 1
        private const val TAG             = "FalconVpnService"

        var instance: FalconVpnService? = null
            private set
    }

    private var tunInterface: ParcelFileDescriptor? = null
    private var currentServerName = "FalconVPN"

    // ── Lifecycle ─────────────────────────────────────────────────────────

    override fun onCreate() {
        super.onCreate()
        instance = this
        createNotificationChannel()
        XrayController.init(this)
        Log.i(TAG, "Service created")
    }

    override fun onDestroy() {
        doDisconnect()
        instance = null
        super.onDestroy()
    }

    override fun onRevoke() {
        Log.w(TAG, "VPN revoked")
        doDisconnect()
        super.onRevoke()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = buildNotification("جاري الاتصال…")
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification, 1073741824)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        return when (intent?.action) {
            ACTION_START -> {
                val cfg  = intent.getStringExtra(EXTRA_CONFIG_JSON)
                val name = intent.getStringExtra(EXTRA_SERVER_NAME) ?: "FalconVPN"
                if (!cfg.isNullOrEmpty()) {
                    currentServerName = name
                    Thread { doConnect(cfg) }.start()
                    START_STICKY
                } else {
                    Log.e(TAG, "Missing config")
                    stopSelf(); START_NOT_STICKY
                }
            }
            ACTION_STOP -> { doDisconnect(); START_NOT_STICKY }
            else        -> { stopSelf();    START_NOT_STICKY }
        }
    }

    // ── Connect / Disconnect ──────────────────────────────────────────────

    private fun doConnect(configJson: String) {
        try {
            val fd = createTun()
            if (fd < 0) {
                Log.e(TAG, "TUN creation failed")
                broadcast(false); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
                return
            }
            XrayController.start(configJson, fd, this)
            updateNotification("متصل • $currentServerName")
            broadcast(true)
        } catch (e: Exception) {
            Log.e(TAG, "doConnect error: ${e.message}", e)
            broadcast(false)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun doDisconnect() {
        XrayController.stop()
        tunInterface?.close()
        tunInterface = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        broadcast(false)
    }

    // ── TUN setup ────────────────────────────────────────────────────────

    private fun createTun(): Int {
        return try {
            val builder = Builder()
            builder.setSession("FalconVPN")
            builder.setMtu(1500)
            builder.addAddress("10.0.0.2", 24)
            builder.addDnsServer("1.1.1.1")
            builder.addDnsServer("8.8.8.8")
            builder.addRoute("0.0.0.0", 0)      // all IPv4 through VPN
            try { builder.addDisallowedApplication(packageName) } catch (_: Exception) {}

            tunInterface?.close()
            val pfd = builder.establish() ?: return -1
            tunInterface = pfd
            val fd = pfd.fd
            Log.i(TAG, "TUN fd=$fd")
            fd
        } catch (e: Exception) {
            Log.e(TAG, "createTun error: ${e.message}", e)
            -1
        }
    }

    // ── CoreCallbackHandler ───────────────────────────────────────────────

    override fun startup(): Long {
        Log.i(TAG, "Xray core: startup")
        return 0
    }

    override fun shutdown(): Long {
        Log.i(TAG, "Xray core: shutdown")
        return 0
    }

    override fun onEmitStatus(level: Long, message: String): Long {
        Log.i(TAG, "Xray [$level]: $message")
        return 0
    }

    // ── Notification helpers ─────────────────────────────────────────────

    private fun createNotificationChannel() {
        val ch = NotificationChannel(CHANNEL_ID, "FalconVPN", NotificationManager.IMPORTANCE_LOW)
        ch.setShowBadge(false)
        getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    private fun buildNotification(text: String): Notification {
        val ci = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP },
            PendingIntent.FLAG_IMMUTABLE
        )
        val stopPi = PendingIntent.getService(
            this, 1,
            Intent(this, FalconVpnService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("FalconVPN")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentIntent(ci)
            .addAction(Notification.Action.Builder(null, "قطع الاتصال", stopPi).build())
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(text: String) {
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, buildNotification(text))
    }

    private fun broadcast(connected: Boolean) {
        sendBroadcast(Intent(ACTION_STATE).putExtra("connected", connected))
    }
}
