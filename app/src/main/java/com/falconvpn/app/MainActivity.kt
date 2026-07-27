package com.falconvpn.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.falconvpn.app.databinding.ActivityMainBinding
import com.google.zxing.integration.android.IntentIntegrator

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: AppPreferences
    private var pendingConfigJson: String? = null
    private var pendingServerName: String? = null

    // VPN permission request
    private val vpnPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                startVpnWithPending()
            } else {
                Toast.makeText(this, "إذن VPN مرفوض", Toast.LENGTH_SHORT).show()
            }
        }

    // QR scanner
    private val qrScanLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val scanResult = IntentIntegrator.parseActivityResult(result.resultCode, result.data)
            if (scanResult?.contents != null) {
                binding.etConfigLink.setText(scanResult.contents)
            }
        }

    // State broadcast receiver
    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val connected = intent.getBooleanExtra("connected", false)
            updateUiState(connected)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        prefs = AppPreferences(this)

        setupUI()
        restoreLastConfig()

        // Sync UI with current VPN state
        updateUiState(XrayController.isRunning)
    }

    override fun onResume() {
        super.onResume()
        val filter = IntentFilter(FalconVpnService.ACTION_VPN_STATE_CHANGED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(stateReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(stateReceiver, filter)
        }
        updateUiState(XrayController.isRunning)
    }

    override fun onPause() {
        super.onPause()
        unregisterReceiver(stateReceiver)
    }

    // ── UI Setup ───────────────────────────────────────────────────────────

    private fun setupUI() {
        binding.btnConnect.setOnClickListener {
            if (XrayController.isRunning) {
                disconnectVpn()
            } else {
                tryConnect()
            }
        }

        binding.btnScanQr.setOnClickListener {
            val integrator = IntentIntegrator(this)
            integrator.setPrompt("امسح رمز QR الخاص بسيرفر VPN")
            integrator.setBeepEnabled(true)
            integrator.setOrientationLocked(true)
            qrScanLauncher.launch(integrator.createScanIntent())
        }

        binding.btnHelp.setOnClickListener { showHelpDialog() }

        binding.btnPaste.setOnClickListener {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            val text = clipboard.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
            if (text.isNotEmpty()) {
                binding.etConfigLink.setText(text)
                Toast.makeText(this, "تم اللصق", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "الحافظة فارغة", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun restoreLastConfig() {
        if (prefs.lastConfigLink.isNotEmpty()) {
            binding.etConfigLink.setText(prefs.lastConfigLink)
        }
    }

    // ── Connect / Disconnect ───────────────────────────────────────────────

    private fun tryConnect() {
        val link = binding.etConfigLink.text.toString().trim()
        if (link.isEmpty()) {
            Toast.makeText(this, "أدخل رابط VPN أولاً", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            val result = ConfigParser.parse(link)
            pendingConfigJson = result.json
            pendingServerName = result.name

            prefs.lastConfigLink = link
            prefs.serverName     = result.name

            // Check VPN permission
            val permIntent = VpnService.prepare(this)
            if (permIntent != null) {
                vpnPermissionLauncher.launch(permIntent)
            } else {
                startVpnWithPending()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "خطأ: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun startVpnWithPending() {
        val config = pendingConfigJson ?: return
        val name   = pendingServerName ?: "FalconVPN"

        val intent = Intent(this, FalconVpnService::class.java).apply {
            action = FalconVpnService.ACTION_START
            putExtra(FalconVpnService.EXTRA_CONFIG_JSON, config)
            putExtra(FalconVpnService.EXTRA_SERVER_NAME, name)
        }

        updateUiState(connecting = true)
        ContextCompat.startForegroundService(this, intent)
    }

    private fun disconnectVpn() {
        val intent = Intent(this, FalconVpnService::class.java).apply {
            action = FalconVpnService.ACTION_STOP
        }
        startService(intent)
        updateUiState(connected = false)
    }

    // ── UI State ───────────────────────────────────────────────────────────

    private fun updateUiState(connected: Boolean = false, connecting: Boolean = false) {
        runOnUiThread {
            when {
                connecting -> {
                    binding.statusIndicator.setBackgroundResource(R.drawable.circle_yellow)
                    binding.tvStatus.text    = "جاري الاتصال..."
                    binding.tvServerName.text = pendingServerName ?: ""
                    binding.btnConnect.text  = "إلغاء"
                    binding.btnConnect.setBackgroundColor(
                        ContextCompat.getColor(this, android.R.color.holo_orange_dark))
                    binding.configCard.visibility = View.GONE
                }
                connected -> {
                    binding.statusIndicator.setBackgroundResource(R.drawable.circle_green)
                    binding.tvStatus.text     = "متصل ✓"
                    binding.tvServerName.text = prefs.serverName
                    binding.btnConnect.text   = "قطع الاتصال"
                    binding.btnConnect.setBackgroundColor(
                        ContextCompat.getColor(this, android.R.color.holo_red_dark))
                    binding.configCard.visibility = View.GONE
                }
                else -> {
                    binding.statusIndicator.setBackgroundResource(R.drawable.circle_red)
                    binding.tvStatus.text     = "غير متصل"
                    binding.tvServerName.text = ""
                    binding.btnConnect.text   = "اتصال"
                    binding.btnConnect.setBackgroundColor(
                        ContextCompat.getColor(this, R.color.primary))
                    binding.configCard.visibility = View.VISIBLE
                }
            }
        }
    }

    // ── Help dialog ────────────────────────────────────────────────────────

    private fun showHelpDialog() {
        AlertDialog.Builder(this)
            .setTitle("كيفية الاستخدام")
            .setMessage("""
                1. احصل على رابط VPN مجاني من أحد المصادر:
                   • https://freefq.com/v2ray/
                   • https://github.com/barry-far/V2ray-Configs
                   • تيليجرام: @v2rayng_config

                2. الصق الرابط في الخانة أو امسح رمز QR.

                3. اضغط "اتصال".

                أنواع الروابط المدعومة:
                • vmess://...
                • vless://...
                • trojan://...
            """.trimIndent())
            .setPositiveButton("حسناً", null)
            .show()
    }
}
