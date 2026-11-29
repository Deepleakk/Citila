package com.maith.assistant

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.HorizontalScrollView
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
    private lateinit var tvModelName: TextView
    private lateinit var modelChev: TextView
    private lateinit var modelMenu: LinearLayout
    private lateinit var chipsScroll: HorizontalScrollView

    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val handler = Handler(Looper.getMainLooper())
    private var overlayRunning = false
    private var panelOpen = false
    private var modelMenuOpen = false
    private var selectedModel = "meta/llama-3.1-70b-instruct"

    private val models = listOf(
        "meta/llama-3.1-70b-instruct" to "General chat",
        "meta/llama-3.1-8b-instruct" to "Fast, lightweight",
        "mistralai/mixtral-8x22b-instruct-v0.1" to "Long context"
    )

    // Working indicator state
    private var workingView: LinearLayout? = null
    private var workingTextView: TextView? = null
    private var workingStartMs = 0L
    private var workingRunnable: Runnable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        chatContainer = findViewById(R.id.chatContainer)
        chatScroll    = findViewById(R.id.chatScroll)
        etMessage     = findViewById(R.id.etMessage)
        sidePanel     = findViewById(R.id.sidePanel)
        tvModelName   = findViewById(R.id.tvModelName)
        modelChev     = findViewById(R.id.modelChev)
        modelMenu     = findViewById(R.id.modelMenu)
        chipsScroll   = findViewById(R.id.chipsScroll)

        // Initial greeting bubble (like HTML demo)
        addBubble("Hi! I'm Maith. What can I do for you?", isUser = false)

        // Send
        findViewById<TextView>(R.id.btnSend).setOnClickListener { sendFromInput() }

        // Chips — fill input, don't send immediately (matches HTML behaviour)
        findViewById<TextView>(R.id.chipScreenshot).setOnClickListener {
            etMessage.setText("Take a screenshot")
            etMessage.setSelection(etMessage.text.length)
        }
        findViewById<TextView>(R.id.chipSchedule).setOnClickListener {
            etMessage.setText("What's on my schedule?")
            etMessage.setSelection(etMessage.text.length)
        }
        findViewById<TextView>(R.id.chipSummarize).setOnClickListener {
            etMessage.setText("Summarize this page")
            etMessage.setSelection(etMessage.text.length)
        }

        // Model selector dropdown
        val modelBtn = findViewById<LinearLayout>(R.id.modelBtn)
        modelBtn.setOnClickListener {
            modelMenuOpen = !modelMenuOpen
            modelMenu.visibility = if (modelMenuOpen) View.VISIBLE else View.GONE
            modelChev.text = if (modelMenuOpen) "▴" else "▾"
        }
        setupModelOptions()

        // ☰ Menu button
        findViewById<TextView>(R.id.btnMenu).setOnClickListener { openPanel() }

        // Close panel
        findViewById<TextView>(R.id.btnClosePanel).setOnClickListener { closePanel() }

        // New chat
        findViewById<LinearLayout>(R.id.btnNewChat).setOnClickListener {
            clearChat()
            closePanel()
        }

        // Settings from panel
        findViewById<LinearLayout>(R.id.btnPanelSettings).setOnClickListener {
            closePanel()
            showSettingsDialog()
        }
    }

    // ── Model dropdown ──────────────────────────────────────────────
    private fun setupModelOptions() {
        val opts = listOf(
            findViewById<TextView>(R.id.modelOpt1),
            findViewById<TextView>(R.id.modelOpt2),
            findViewById<TextView>(R.id.modelOpt3)
        )
        opts.forEachIndexed { i, tv ->
            tv.setOnClickListener {
                selectedModel = models[i].first
                tvModelName.text = models[i].first
                // Update selection style
                opts.forEachIndexed { j, o ->
                    if (j == i) {
                        o.setBackgroundResource(R.drawable.bg_action_opt_selected)
                        o.setTextColor(ContextCompat.getColor(this, R.color.maith_btn_text))
                    } else {
                        o.setBackgroundResource(android.R.color.transparent)
                        o.setTextColor(ContextCompat.getColor(this, R.color.maith_text))
                    }
                }
                modelMenuOpen = false
                modelMenu.visibility = View.GONE
                modelChev.text = "▾"
            }
        }
    }

    // ── Side panel: slide translateX(-100%) ↔ 0 ────────────────────
    private fun openPanel() {
        panelOpen = true
        sidePanel.visibility = View.VISIBLE
        sidePanel.animate()
            .translationX(0f)
            .setDuration(300)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    private fun closePanel() {
        panelOpen = false
        val offscreen = -resources.displayMetrics.widthPixels.toFloat()
        sidePanel.animate()
            .translationX(offscreen)
            .setDuration(250)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    // ── Send ────────────────────────────────────────────────────────
    private fun sendFromInput() {
        val text = etMessage.text.toString().trim()
        if (text.isEmpty()) return
        etMessage.text.clear()
        sendMessage(text)
        // Hide chips after first send
        chipsScroll.visibility = View.GONE
    }

    private fun sendMessage(userText: String) {
        addBubble(userText, isUser = true)
        startWorking()

        val prefs = getSharedPreferences("maith_prefs", Context.MODE_PRIVATE)
        val apiKey = prefs.getString("nvidia_api_key", "").orEmpty()
        val notifs = if (userText.contains("notif", ignoreCase = true))
            MaithNotificationListener.getRecentSummary() else ""

        uiScope.launch {
            val reply = withContext(Dispatchers.IO) {
                NvidiaNimClient.ask(apiKey, userText, notifs)
            }
            stopWorking()
            addBubble(reply.spokenText.ifBlank { "..." }, isUser = false)
            executeCommands(reply.commands)
        }
    }

    // ── Bubble (max-width 78%, asymmetric corner, timestamp) ────────
    private fun addBubble(text: String, isUser: Boolean) {
        val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        val density = resources.displayMetrics.density

        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = if (isUser) Gravity.END else Gravity.START
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (12 * density).toInt() }
        }

        val maxBubbleWidth = (resources.displayMetrics.widthPixels * 0.78).toInt()

        val bubble = TextView(this).apply {
            this.text = text
            textSize = 15f
            setPadding(
                (15 * density).toInt(), (12 * density).toInt(),
                (15 * density).toInt(), (12 * density).toInt()
            )
            setBackgroundResource(
                if (isUser) R.drawable.bg_bubble_user else R.drawable.bg_bubble_ai
            )
            setTextColor(ContextCompat.getColor(this@MainActivity,
                if (isUser) R.color.maith_btn_text else R.color.maith_text))
            maxWidth = maxBubbleWidth
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val timeTv = TextView(this).apply {
            this.text = time
            textSize = 11f
            alpha = 0.65f
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.maith_text))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (4 * density).toInt() }
        }

        wrap.addView(bubble)
        wrap.addView(timeTv)
        chatContainer.addView(wrap)
        chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
    }

    // ── Working indicator with pulse dot + elapsed timer ────────────
    private fun startWorking() {
        stopWorking()
        val density = resources.displayMetrics.density
        workingStartMs = System.currentTimeMillis()

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_working)
            setPadding(
                (12 * density).toInt(), (8 * density).toInt(),
                (12 * density).toInt(), (8 * density).toInt()
            )
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (12 * density).toInt() }
        }

        // Pulse dot
        val dot = View(this).apply {
            setBackgroundResource(R.drawable.bg_progress_seg_done)
            layoutParams = LinearLayout.LayoutParams(
                (8 * density).toInt(), (8 * density).toInt()
            ).apply { marginEnd = (8 * density).toInt() }
            // Animate pulse: alpha 1 → 0.3 → 1
            val pulse = android.view.animation.AlphaAnimation(1f, 0.3f).apply {
                duration = 600; repeatMode = android.view.animation.Animation.REVERSE
                repeatCount = android.view.animation.Animation.INFINITE
            }
            startAnimation(pulse)
        }

        workingTextView = TextView(this).apply {
            text = "Working..."
            textSize = 13f
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.maith_text))
        }

        container.addView(dot)
        container.addView(workingTextView!!)
        workingView = container

        // Wrap in LinearLayout for alignment (left-aligned like AI bubble)
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.START
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (12 * density).toInt() }
        }
        wrap.addView(container)
        chatContainer.addView(wrap)
        chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }

        // Tick every second: "Working For Xs"
        workingRunnable = object : Runnable {
            override fun run() {
                val sec = ((System.currentTimeMillis() - workingStartMs) / 1000).toInt()
                workingTextView?.text = formatElapsed(sec)
                handler.postDelayed(this, 1000)
            }
        }
        handler.postDelayed(workingRunnable!!, 1000)
    }

    private fun stopWorking() {
        workingRunnable?.let { handler.removeCallbacks(it) }
        workingRunnable = null
        workingView?.let { v ->
            val parent = v.parent as? LinearLayout ?: (v.parent?.parent as? LinearLayout)
            parent?.let { (it.parent as? LinearLayout)?.removeView(it) }
                ?: (v.parent as? LinearLayout)?.removeView(v)
        }
        workingView = null
        workingTextView = null
    }

    private fun formatElapsed(sec: Int): String {
        val units = listOf("Months" to 30 * 86400, "Days" to 86400,
            "Hours" to 3600, "Minutes" to 60, "Seconds" to 1)
        val parts = mutableListOf<String>()
        var rest = sec
        for ((name, size) in units) {
            val n = rest / size; rest %= size
            if (n > 0 || parts.isNotEmpty() || name == "Seconds") parts += "$n$name"
        }
        return "Working For ${parts.joinToString(" ")}"
    }

    // ── Clear chat ──────────────────────────────────────────────────
    private fun clearChat() {
        stopWorking()
        chatContainer.removeAllViews()
        // Re-add day label
        val density = resources.displayMetrics.density
        val dayLabel = TextView(this).apply {
            text = "Today"; textSize = 12f; alpha = 0.7f
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.maith_text))
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (8 * density).toInt(); topMargin = (4 * density).toInt() }
        }
        chatContainer.addView(dayLabel)
        addBubble("Hi! I'm Maith. What can I do for you?", isUser = false)
        chipsScroll.visibility = View.VISIBLE
    }

    // ── Execute [CMD:...] tags ──────────────────────────────────────
    private fun executeCommands(commands: List<String>) {
        val acc = MaithAccessibilityService.instance ?: return
        for (cmd in commands) when {
            cmd == "SCREENSHOT"      -> acc.takeScreenshot()
            cmd == "BRIGHTNESS_UP"   -> acc.adjustBrightness(40)
            cmd == "BRIGHTNESS_DOWN" -> acc.adjustBrightness(-40)
            cmd.startsWith("OPEN_")  -> acc.openAppByName(cmd.removePrefix("OPEN_"))
        }
    }

    // ── Settings dialog (API Key + Overlay toggle) ──────────────────
    private fun showSettingsDialog() {
        val prefs = getSharedPreferences("maith_prefs", Context.MODE_PRIVATE)
        val density = resources.displayMetrics.density
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                (24 * density).toInt(), (16 * density).toInt(),
                (24 * density).toInt(), (8 * density).toInt()
            )
        }
        val input = EditText(this).apply {
            hint = "NVIDIA NIM API Key (nvapi-...)"
            setText(prefs.getString("nvidia_api_key", ""))
        }
        val btnOverlay = Button(this).apply {
            text = if (overlayRunning) "Stop Overlay" else "Start Overlay"
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    Toast.makeText(this@MainActivity,
                        "Enable 'Display Over Other Apps' permission first",
                        Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val svc = Intent(this@MainActivity, OverlayService::class.java)
                if (!overlayRunning) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                        startForegroundService(svc) else startService(svc)
                    overlayRunning = true; text = "Stop Overlay"
                } else {
                    stopService(svc)
                    overlayRunning = false; text = "Start Overlay"
                }
            }
        }
        layout.addView(input)
        layout.addView(btnOverlay)

        AlertDialog.Builder(this)
            .setTitle("Settings")
            .setView(layout)
            .setPositiveButton("Save") { _, _ ->
                prefs.edit()
                    .putString("nvidia_api_key", input.text.toString().trim())
                    .apply()
                Toast.makeText(this, "API key saved", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onDestroy() {
        super.onDestroy()
        uiScope.cancel()
        workingRunnable?.let { handler.removeCallbacks(it) }
    }
}
