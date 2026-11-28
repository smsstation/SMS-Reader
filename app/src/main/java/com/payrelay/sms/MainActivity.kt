package com.payrelay.sms

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.textfield.TextInputEditText
import org.json.JSONObject
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: PrefsManager
    private val ioExecutor = Executors.newSingleThreadExecutor()

    private lateinit var panelSetup: View
    private lateinit var panelPermissions: View
    private lateinit var panelLogs: View

    private lateinit var btnTabSetup: MaterialButton
    private lateinit var btnTabPermissions: MaterialButton
    private lateinit var btnTabLogs: MaterialButton
    private lateinit var tvActiveLabelBadge: TextView

    private lateinit var etWebhookUrl: TextInputEditText
    private lateinit var etWebhookSecret: TextInputEditText
    private lateinit var etDeviceLabel: TextInputEditText
    private lateinit var etPersonalBkash: TextInputEditText
    private lateinit var etPersonalNagad: TextInputEditText
    private lateinit var tvTestResult: TextView

    private lateinit var tvPermissionStatus: TextView
    private lateinit var switchKeepAlive: MaterialSwitch
    private lateinit var switchBkash: MaterialSwitch
    private lateinit var switchNagad: MaterialSwitch
    private lateinit var switchUnknown: MaterialSwitch

    private lateinit var tvLogSummary: TextView
    private lateinit var containerLogItems: LinearLayout

    private val smsPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        updatePermissionStatusUi()
    }

    private val queueUpdateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refreshLogUi()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = PrefsManager(this)

        bindViews()
        loadPrefsToUi()
        setupListeners()
        updatePermissionStatusUi()
        refreshLogUi()
        syncKeepAliveService()
    }

    override fun onStart() {
        super.onStart()
        val filter = IntentFilter(SmsQueueManager.ACTION_QUEUE_UPDATED)
        ContextCompat.registerReceiver(
            this,
            queueUpdateReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        updatePermissionStatusUi()
        refreshLogUi()
    }

    override fun onStop() {
        super.onStop()
        unregisterReceiver(queueUpdateReceiver)
    }

    private fun bindViews() {
        panelSetup = findViewById(R.id.panelSetup)
        panelPermissions = findViewById(R.id.panelPermissions)
        panelLogs = findViewById(R.id.panelLogs)

        btnTabSetup = findViewById(R.id.btnTabSetup)
        btnTabPermissions = findViewById(R.id.btnTabPermissions)
        btnTabLogs = findViewById(R.id.btnTabLogs)
        tvActiveLabelBadge = findViewById(R.id.tvActiveLabelBadge)

        etWebhookUrl = findViewById(R.id.etWebhookUrl)
        etWebhookSecret = findViewById(R.id.etWebhookSecret)
        etDeviceLabel = findViewById(R.id.etDeviceLabel)
        etPersonalBkash = findViewById(R.id.etPersonalBkash)
        etPersonalNagad = findViewById(R.id.etPersonalNagad)
        tvTestResult = findViewById(R.id.tvTestResult)

        tvPermissionStatus = findViewById(R.id.tvPermissionStatus)
        switchKeepAlive = findViewById(R.id.switchKeepAlive)
        switchBkash = findViewById(R.id.switchBkash)
        switchNagad = findViewById(R.id.switchNagad)
        switchUnknown = findViewById(R.id.switchUnknown)

        tvLogSummary = findViewById(R.id.tvLogSummary)
        containerLogItems = findViewById(R.id.containerLogItems)
    }

    private fun loadPrefsToUi() {
        etWebhookUrl.setText(prefs.webhookBaseUrl)
        etWebhookSecret.setText(prefs.webhookSecret)
        etDeviceLabel.setText(prefs.deviceLabel)
        etPersonalBkash.setText(prefs.personalBkash)
        etPersonalNagad.setText(prefs.personalNagad)
        tvActiveLabelBadge.text = prefs.deviceLabel.ifBlank { "Phone Ready" }

        switchKeepAlive.isChecked = prefs.keepAliveEnabled
        switchBkash.isChecked = prefs.enableBkashFilter
        switchNagad.isChecked = prefs.enableNagadFilter
        switchUnknown.isChecked = prefs.forwardUnknownSenders
    }

    private fun saveFormToPrefs() {
        prefs.webhookBaseUrl = etWebhookUrl.text?.toString().orEmpty()
        prefs.webhookSecret = etWebhookSecret.text?.toString().orEmpty()
        prefs.deviceLabel = etDeviceLabel.text?.toString().orEmpty().ifBlank { "Android Phone" }
        prefs.personalBkash = etPersonalBkash.text?.toString().orEmpty()
        prefs.personalNagad = etPersonalNagad.text?.toString().orEmpty()
        tvActiveLabelBadge.text = prefs.deviceLabel
    }

    private fun setupListeners() {
        btnTabSetup.setOnClickListener { switchTab(0) }
        btnTabPermissions.setOnClickListener { switchTab(1) }
        btnTabLogs.setOnClickListener { switchTab(2) }

        findViewById<MaterialButton>(R.id.btnSaveSettings).setOnClickListener {
            saveFormToPrefs()
            syncKeepAliveService()
            Toast.makeText(this, "Settings saved for ${prefs.deviceLabel}", Toast.LENGTH_SHORT).show()
        }

        findViewById<MaterialButton>(R.id.btnImportJson).setOnClickListener {
            showImportConfigDialog()
        }

        findViewById<MaterialButton>(R.id.btnTestConnection).setOnClickListener {
            saveFormToPrefs()
            val endpoint = prefs.normalizedEndpoint()
            if (endpoint.isBlank()) {
                tvTestResult.text = "Please enter your Webhook Base URL first."
                return@setOnClickListener
            }

            tvTestResult.text = "Sending sample payload to $endpoint..."
            val sampleText =
                "You have received Tk 500.00 from 01712345678. Fee Tk 0.00. Balance Tk 1,500.00. TrxID TEST9988AA at 27/11/2026 12:00"

            ioExecutor.execute {
                val res = WebhookClient.postPaymentSms(
                    endpointUrl = endpoint,
                    webhookSecret = prefs.webhookSecret,
                    sender = "bKash",
                    text = sampleText,
                    deviceLabel = prefs.deviceLabel
                )
                runOnUiThread {
                    tvTestResult.text = if (res.success) {
                        "SUCCESS (HTTP ${res.httpStatus})\nEndpoint: $endpoint\nResponse: ${res.body}"
                    } else {
                        "FAILED (HTTP ${res.httpStatus})\nEndpoint: $endpoint\nError: ${res.error}"
                    }
                }
            }
        }

        findViewById<MaterialButton>(R.id.btnGrantSms).setOnClickListener {
            val needed = mutableListOf(
                Manifest.permission.RECEIVE_SMS,
                Manifest.permission.READ_SMS
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                needed.add(Manifest.permission.POST_NOTIFICATIONS)
            }
            smsPermissionLauncher.launch(needed.toTypedArray())
        }

        findViewById<MaterialButton>(R.id.btnBatteryExemption).setOnClickListener {
            try {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:$packageName")
                }
                startActivity(intent)
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        }

        switchKeepAlive.setOnCheckedChangeListener { _, isChecked ->
            prefs.keepAliveEnabled = isChecked
            syncKeepAliveService()
        }
        switchBkash.setOnCheckedChangeListener { _, isChecked ->
            prefs.enableBkashFilter = isChecked
        }
        switchNagad.setOnCheckedChangeListener { _, isChecked ->
            prefs.enableNagadFilter = isChecked
        }
        switchUnknown.setOnCheckedChangeListener { _, isChecked ->
            prefs.forwardUnknownSenders = isChecked
        }

        findViewById<MaterialButton>(R.id.btnSimulateLocalSms).setOnClickListener {
            saveFormToPrefs()
            val sampleSender = if (prefs.deviceLabel.contains("nagad", true)) "NAGAD" else "bKash"
            val sampleText = if (sampleSender == "NAGAD") {
                "Money Received. Amount: Tk 500.00 Sender: 01811223344 TxnID: SIM71A9K2 Balance: Tk 1,500.00"
            } else {
                "You have received Tk 500.00 from 01712345678. TrxID SIM9X22P1 at 27/11/2026 14:30"
            }
            val match = PaymentSmsFilter.evaluate(sampleSender, sampleText, prefs)
            if (match.matched) {
                SmsQueueManager.enqueueAndSend(this, sampleSender, sampleText, match)
                switchTab(2)
            } else {
                Toast.makeText(this, match.reason, Toast.LENGTH_LONG).show()
            }
        }

        findViewById<MaterialButton>(R.id.btnRetryPending).setOnClickListener {
            SmsQueueManager.scheduleRetryWorker(this)
            Toast.makeText(this, "Retry worker triggered for pending messages", Toast.LENGTH_SHORT).show()
        }

        findViewById<MaterialButton>(R.id.btnClearLogs).setOnClickListener {
            prefs.clearLogs()
            refreshLogUi()
        }
    }

    private fun showImportConfigDialog() {
        val input = EditText(this).apply {
            hint = "Paste JSON config exported from PayRelay Web Console"
            minLines = 4
        }
        AlertDialog.Builder(this)
            .setTitle("Paste Phone Config JSON")
            .setView(input)
            .setPositiveButton("Import") { _, _ ->
                try {
                    val obj = JSONObject(input.text.toString().trim())
                    prefs.webhookBaseUrl = obj.optString("webhookBaseUrl", prefs.webhookBaseUrl)
                    prefs.webhookSecret = obj.optString("webhookSecret", prefs.webhookSecret)
                    prefs.deviceLabel = obj.optString("deviceLabel", prefs.deviceLabel)
                    prefs.personalBkash = obj.optString("personalBkash", prefs.personalBkash)
                    prefs.personalNagad = obj.optString("personalNagad", prefs.personalNagad)
                    loadPrefsToUi()
                    Toast.makeText(this, "Imported config for ${prefs.deviceLabel}", Toast.LENGTH_SHORT).show()
                } catch (_: Exception) {
                    Toast.makeText(this, "Invalid config JSON format", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun switchTab(index: Int) {
        panelSetup.visibility = if (index == 0) View.VISIBLE else View.GONE
        panelPermissions.visibility = if (index == 1) View.VISIBLE else View.GONE
        panelLogs.visibility = if (index == 2) View.VISIBLE else View.GONE
    }

    private fun updatePermissionStatusUi() {
        val receiveGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECEIVE_SMS
        ) == PackageManager.PERMISSION_GRANTED
        val readGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.READ_SMS
        ) == PackageManager.PERMISSION_GRANTED
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val ignoringBattery = pm.isIgnoringBatteryOptimizations(packageName)

        tvPermissionStatus.text = buildString {
            append("RECEIVE_SMS: ").append(if (receiveGranted) "Granted" else "Not Granted").append("\n")
            append("READ_SMS: ").append(if (readGranted) "Granted" else "Not Granted").append("\n")
            append("Battery Unrestricted: ").append(if (ignoringBattery) "Yes" else "Recommended to allow")
        }
    }

    private fun syncKeepAliveService() {
        val intent = Intent(this, SmsKeepAliveService::class.java)
        if (prefs.keepAliveEnabled) {
            ContextCompat.startForegroundService(this, intent)
        } else {
            stopService(intent)
        }
    }

    private fun refreshLogUi() {
        val logs = prefs.getLogs()
        val sentCount = logs.count { it.status == "sent" }
        val pendingCount = logs.count { it.status == "pending_retry" }
        val failedCount = logs.count { it.status == "failed" }

        btnTabLogs.text = "Log (${logs.size})"
        tvLogSummary.text = "Sent: $sentCount · Pending Retry: $pendingCount · Failed: $failedCount"

        containerLogItems.removeAllViews()
        if (logs.isEmpty()) {
            val empty = TextView(this).apply {
                text = "No payment SMS forwarded yet. Incoming bKash and Nagad alerts will appear here."
                setTextColor(Color.parseColor("#475569"))
                textSize = 13f
                setPadding(8, 24, 8, 24)
            }
            containerLogItems.addView(empty)
            return
        }

        for (entry in logs) {
            val card = MaterialCardView(this).apply {
                radius = 24f
                cardElevation = 0f
                strokeWidth = 2
                strokeColor = Color.parseColor("#E2E8F0")
                setCardBackgroundColor(Color.WHITE)
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.bottomMargin = 20
                layoutParams = lp
            }

            val inner = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(32, 28, 32, 28)
            }

            val statusLabel = when (entry.status) {
                "sent" -> "SENT"
                "pending_retry" -> "PENDING RETRY"
                else -> "FAILED"
            }
            val header = TextView(this).apply {
                text = "$statusLabel · ${entry.sender} · ${entry.trxId ?: "No TrxID"} · ${entry.amount ?: ""}"
                textSize = 13f
                setTextColor(
                    when (entry.status) {
                        "sent" -> Color.parseColor("#15803D")
                        "pending_retry" -> Color.parseColor("#B45309")
                        else -> Color.parseColor("#B91C1C")
                    }
                )
            }
            val body = TextView(this).apply {
                text = entry.text
                textSize = 13f
                setTextColor(Color.parseColor("#0F172A"))
                setPadding(0, 10, 0, 8)
            }
            val meta = TextView(this).apply {
                val errPart = if (entry.lastError.isNotBlank()) " · ${entry.lastError}" else ""
                text = "${entry.deviceLabel} · Attempts: ${entry.attempts} · ${entry.createdAt}$errPart"
                textSize = 11f
                setTextColor(Color.parseColor("#64748B"))
            }

            inner.addView(header)
            inner.addView(body)
            inner.addView(meta)
            card.addView(inner)
            containerLogItems.addView(card)
        }
    }
}
