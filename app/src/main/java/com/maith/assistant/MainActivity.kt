package com.maith.assistant

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var chatContainer: LinearLayout
    private lateinit var chatScroll: ScrollView
    private lateinit var etMessage: EditText
    private lateinit var sidePanel: LinearLayout
    private lateinit var tvModelSelector: TextView

    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var overlayRunning = false

    private val models = arrayOf(
        "meta/llama-3.1-70b-instruct",
        "meta/llama-3.1-8b-instruct",
        "mistralai/mixtral-8x22b-instruct-v0.1"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        chatContainer = findViewById(R.id.chatContainer)
        chatScroll = findViewById(R.id.chatScroll)
        etMessage = findViewById(R.id.etMessage)
        sidePanel = findViewById(R.id.sidePanel)
        tvModelSelector = findViewById(R.id.tvModelSelector)

        // Initial greeting bubble
        addBubble("Hi! I'm Maith. What can I do for you?", isUser = false)

        // Send button
        findViewById<Button>(R.id.btnSend).setOnClickListener {
            val text = etMessage.text.toString().trim()
            if (text.isNotEmpty()) {
                etMessage.text.clear()
                sendMessage(text)
            }
        }

        // Quick chips
        findViewById<TextView>(R.id.chipScreenshot).setOnClickListener { sendMessage("Take a screenshot") }
        findViewById<TextView>(R.id.chipSchedule).setOnClickListener { sendMessage("What's on my schedule?") }
        findViewById<TextView>(R.id.chipSummarize).setOnClickListener { sendMessage("Check my notifications") }

        // Model selector
        tvModelSelector.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Select Model")
                .setItems(models) { _, which ->
                    tvModelSelector.text = "${models[which]} ▾"
                }
                .show()
        }

        // Side panel open/close with slide animation
        findViewById<Button>(R.id.btnMenu).setOnClickListener {
            sidePanel.visibility = View.VISIBLE
            sidePanel.translationX = -sidePanel.width.toFloat().coerceAtLeast(800f)
            sidePanel.animate()
                .translationX(0f)
                .setDuration(300)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }

        findViewById<Button>(R.id.btnClosePanel).setOnClickListener {
            closeSidePanel()
        }

        findViewById<TextView>(R.id.btnNewChat).setOnClickListener {
            chatContainer.removeAllViews()
            addBubble("Hi! I'm Maith. What can I do for you?", isUser = false)
            closeSidePanel()
        }

        findViewById<Button>(R.id.btnPanelSettings).setOnClickListener {
            closeSidePanel()
            showSettingsDialog()
        }
    }

    private fun closeSidePanel() {
        sidePanel.animate()
            .translationX(-sidePanel.width.toFloat().coerceAtLeast(800f))
            .setDuration(250)
            .withEndAction { sidePanel.visibility = View.GONE }
            .start()
    }

    private fun sendMessage(userText: String) {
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
        val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = if (isUser) Gravity.END else Gravity.START
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 20 }
        }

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
        }

        val timeView = TextView(this).apply {
            this.text = time
            textSize = 11f
            alpha = 0.65f
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.maith_text))
            setPadding(4, 6, 4, 0)
        }

        wrap.addView(bubble)
        wrap.addView(timeView)
        chatContainer.addView(wrap)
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
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 12)
        }
        val input = EditText(this).apply {
            hint = "NVIDIA NIM API Key (nvapi-...)"
            setText(prefs.getString("nvidia_api_key", ""))
        }
        val btnOverlay = Button(this).apply {
            text = if (overlayRunning) "Matikan Floating Overlay" else "Nyalakan Floating Overlay"
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    Toast.makeText(this@MainActivity, "Aktifkan izin Display Over Apps dulu", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val intent = Intent(this@MainActivity, OverlayService::class.java)
                if (!overlayRunning) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent) else startService(intent)
                    overlayRunning = true
                    text = "Matikan Floating Overlay"
                } else {
                    stopService(intent)
                    overlayRunning = false
                    text = "Nyalakan Floating Overlay"
                }
            }
        }
        layout.addView(input)
        layout.addView(btnOverlay)

        AlertDialog.Builder(this)
            .setTitle("Settings")
            .setView(layout)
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
