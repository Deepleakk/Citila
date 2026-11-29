package com.maith.assistant

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {

    private lateinit var chatContainer: LinearLayout
    private lateinit var chatScroll: ScrollView
    private lateinit var tvEmptyState: TextView
    private lateinit var etMessage: EditText

    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var overlayRunning = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        chatContainer = findViewById(R.id.chatContainer)
        chatScroll = findViewById(R.id.chatScroll)
        tvEmptyState = findViewById(R.id.tvEmptyState)
        etMessage = findViewById(R.id.etMessage)

        findViewById<Button>(R.id.btnSend).setOnClickListener {
            val text = etMessage.text.toString().trim()
            if (text.isNotEmpty()) {
                etMessage.text.clear()
                sendMessage(text)
            }
        }

        findViewById<Button>(R.id.btnSettings).setOnClickListener {
            showSettingsDialog()
        }

        val btnOverlay = findViewById<Button>(R.id.btnOverlayToggle)
        btnOverlay.setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Aktifkan izin Display Over Apps dulu", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val intent = Intent(this, OverlayService::class.java)
            if (!overlayRunning) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(intent)
                } else {
                    startService(intent)
                }
                overlayRunning = true
                btnOverlay.text = "Stop"
            } else {
                stopService(intent)
                overlayRunning = false
                btnOverlay.text = "Overlay"
            }
        }
    }

    private fun sendMessage(userText: String) {
        tvEmptyState.visibility = View.GONE
        addBubble(userText, isUser = true)

        val prefs = getSharedPreferences("maith_prefs", Context.MODE_PRIVATE)
        val apiKey = prefs.getString("nvidia_api_key", "").orEmpty()
        val notifs = if (userText.contains("notif", ignoreCase = true)) {
            MaithNotificationListener.getRecentSummary()
        } else ""

        uiScope.launch {
            val reply = withContext(Dispatchers.IO) {
                NvidiaNimClient.ask(apiKey, userText, notifs)
            }
            addBubble(reply.spokenText.ifBlank { "..." }, isUser = false)
            executeCommands(reply.commands)
        }
    }

    private fun addBubble(text: String, isUser: Boolean) {
        val bubble = TextView(this).apply {
            this.text = text
            textSize = 15f
            setPadding(36, 24, 36, 24)
            if (isUser) {
                setBackgroundResource(R.drawable.bg_btn_primary)
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.maith_btn_text))
            } else {
                setBackgroundResource(R.drawable.bg_card)
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.maith_text))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = if (isUser) Gravity.END else Gravity.START
                bottomMargin = 20
            }
        }
        chatContainer.addView(bubble)
        chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun executeCommands(commands: List<String>) {
        val acc = MaithAccessibilityService.instance ?: return
        for (cmd in commands) {
            when {
                cmd == "SCREENSHOT" -> acc.takeScreenshot()
                cmd == "BRIGHTNESS_UP" -> acc.adjustBrightness(40)
                cmd == "BRIGHTNESS_DOWN" -> acc.adjustBrightness(-40)
                cmd.startsWith("OPEN_") -> acc.openAppByName(cmd.removePrefix("OPEN_"))
            }
        }
    }

    private fun showSettingsDialog() {
        val prefs = getSharedPreferences("maith_prefs", Context.MODE_PRIVATE)
        val input = EditText(this).apply {
            hint = "NVIDIA NIM API Key (nvapi-...)"
            setText(prefs.getString("nvidia_api_key", ""))
        }
        AlertDialog.Builder(this)
            .setTitle("Pengaturan Maith")
            .setView(input)
            .setPositiveButton("Simpan") { _, _ ->
                prefs.edit().putString("nvidia_api_key", input.text.toString().trim()).apply()
                Toast.makeText(this, "API Key disimpan", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    override fun onDestroy() {
        super.onDestroy()
        uiScope.cancel()
    }
}
