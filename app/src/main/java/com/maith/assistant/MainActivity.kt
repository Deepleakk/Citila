package com.maith.assistant

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    override fun attachBaseContext(newBase: Context) {
        val lang = newBase.getSharedPreferences("maith_prefs", Context.MODE_PRIVATE)
            .getString("lang", "en") ?: "en"
        val locale = if (lang == "id") java.util.Locale("id", "ID") else java.util.Locale.ENGLISH
        java.util.Locale.setDefault(locale)
        val config = newBase.resources.configuration
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    private lateinit var chatContainer: LinearLayout
    private lateinit var chatScroll: ScrollView
    private lateinit var etMessage: EditText
    private lateinit var sidePanel: LinearLayout
    private lateinit var tvModelName: TextView
    private lateinit var modelChev: TextView
    private lateinit var modelMenu: ScrollView
    private lateinit var modelMenuList: LinearLayout
    private lateinit var chipsScroll: HorizontalScrollView

    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val handler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var overlayRunning = false
    private var modelMenuOpen = false
    private var selectedModel = "meta/llama-3.1-70b-instruct"

    // Working indicator
    private var workingWrap: LinearLayout? = null
    private var workingTextView: TextView? = null
    private var workingStartMs = 0L
    private var workingRunnable: Runnable? = null

    // Request codes
    private val REQ_PICK_FILE = 300
    private val REQ_CAMERA = 301
    private val REQ_PICK_IMAGE = 302

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Language already applied in attachBaseContext
        setContentView(R.layout.activity_main)

        chatContainer = findViewById(R.id.chatContainer)
        chatScroll    = findViewById(R.id.chatScroll)
        etMessage     = findViewById(R.id.etMessage)
        sidePanel     = findViewById(R.id.sidePanel)
        tvModelName   = findViewById(R.id.tvModelName)
        modelChev     = findViewById(R.id.modelChev)
        modelMenu     = findViewById(R.id.modelMenu)
        modelMenuList = findViewById(R.id.modelMenuList)
        chipsScroll   = findViewById(R.id.chipsScroll)

        // Initial greeting
        addBubble(getString(R.string.chat_greeting), isUser = false)

        // Send
        findViewById<TextView>(R.id.btnSend).setOnClickListener { sendFromInput() }

        // Chips — fill input (matches HTML)
        findViewById<TextView>(R.id.chipScreenshot).setOnClickListener {
            etMessage.setText(getString(R.string.chip_screenshot)); etMessage.setSelection(etMessage.text.length)
        }
        findViewById<TextView>(R.id.chipSchedule).setOnClickListener {
            etMessage.setText(getString(R.string.chip_schedule)); etMessage.setSelection(etMessage.text.length)
        }
        findViewById<TextView>(R.id.chipSummarize).setOnClickListener {
            etMessage.setText(getString(R.string.chip_summarize)); etMessage.setSelection(etMessage.text.length)
        }

        // Attach button — bottom sheet
        findViewById<TextView>(R.id.btnAttach).setOnClickListener { showAttachSheet() }

        // Voice input button
        findViewById<TextView>(R.id.btnVoice).setOnClickListener { startVoiceInput() }

        // Model selector
        findViewById<LinearLayout>(R.id.modelBtn).setOnClickListener {
            modelMenuOpen = !modelMenuOpen
            modelMenu.visibility = if (modelMenuOpen) View.VISIBLE else View.GONE
            modelChev.text = if (modelMenuOpen) "▴" else "▾"
        }
        setupModelOptions()

        // Side panel
        findViewById<TextView>(R.id.btnMenu).setOnClickListener { openPanel() }
        findViewById<TextView>(R.id.btnClosePanel).setOnClickListener { closePanel() }
        findViewById<LinearLayout>(R.id.btnNewChat).setOnClickListener { clearChat(); closePanel() }
        findViewById<LinearLayout>(R.id.btnPanelSettings).setOnClickListener {
            closePanel()
            startActivity(Intent(this, SettingsActivity::class.java))
        }
    }

    // ── Model dropdown (dynamic, fetched from API) ──────────────────
    private var availableModels = mutableListOf<String>()

    private fun setupModelOptions() {
        // Default options exist in XML (modelOpt1..3) as fallback;
        // we rebuild the menu dynamically when models are fetched.
        loadModelsFromApi()
    }

    private fun loadModelsFromApi() {
        val prefs = getSharedPreferences("maith_prefs", Context.MODE_PRIVATE)
        val apiKey = prefs.getString("nvidia_api_key", "").orEmpty()

        // Show fallback immediately
        rebuildModelMenu(listOf(
            "meta/llama-3.1-70b-instruct",
            "meta/llama-3.1-8b-instruct",
            "mistralai/mixtral-8x22b-instruct-v0.1"
        ))

        uiScope.launch {
            val fetched = withContext(Dispatchers.IO) { NvidiaNimClient.fetchModels(apiKey) }
            if (fetched.isNotEmpty()) rebuildModelMenu(fetched)
        }
    }

    private fun rebuildModelMenu(modelList: List<String>) {
        availableModels.clear()
        availableModels.addAll(modelList)
        if (selectedModel !in modelList) selectedModel = modelList.first()

        modelMenuList.removeAllViews()
        val density = resources.displayMetrics.density
        modelList.forEachIndexed { i, model ->
            val tv = TextView(this).apply {
                text = model
                textSize = 13f   // smaller so long names fit
                setTextColor(ContextCompat.getColor(this@MainActivity,
                    if (model == selectedModel) R.color.maith_btn_text else R.color.maith_text))
                setBackgroundResource(
                    if (model == selectedModel) R.drawable.bg_action_opt_selected
                    else android.R.color.transparent
                )
                setPadding((12 * density).toInt(), (10 * density).toInt(),
                    (12 * density).toInt(), (10 * density).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { if (i > 0) topMargin = (4 * density).toInt() }
                setOnClickListener {
                    selectedModel = model
                    tvModelName.text = model
                    rebuildModelMenu(modelList) // refresh selection highlight
                    modelMenuOpen = false
                    modelMenu.visibility = View.GONE
                    modelChev.text = "▾"
                }
            }
            modelMenuList.addView(tv)
        }
        tvModelName.text = selectedModel
    }

    // ── Side panel ──────────────────────────────────────────────────
    private fun openPanel() {
        sidePanel.translationX = -resources.displayMetrics.widthPixels.toFloat()
        sidePanel.visibility = View.VISIBLE
        sidePanel.animate().translationX(0f)
            .setDuration(300).setInterpolator(DecelerateInterpolator()).start()
    }

    private fun closePanel() {
        sidePanel.animate()
            .translationX(-resources.displayMetrics.widthPixels.toFloat())
            .setDuration(250).setInterpolator(DecelerateInterpolator())
            .withEndAction { sidePanel.visibility = View.GONE }
            .start()
    }

    // ── Voice input via SpeechRecognizer ─────────────────────────────
    private fun startVoiceInput() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "Voice recognition tidak tersedia", Toast.LENGTH_SHORT).show()
            return
        }
        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(p: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(r: Float) {}
                override fun onBufferReceived(b: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(error: Int) {
                    Toast.makeText(this@MainActivity, "Dengerin ulang…", Toast.LENGTH_SHORT).show()
                }
                override fun onResults(results: Bundle?) {
                    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull().orEmpty()
                    if (spoken.isNotBlank()) {
                        etMessage.setText(spoken)
                        etMessage.setSelection(etMessage.text.length)
                    }
                }
                override fun onPartialResults(p: Bundle?) {
                    val partial = p?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (partial.isNotBlank()) etMessage.setText(partial)
                }
                override fun onEvent(e: Int, p: Bundle?) {}
            })
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        speechRecognizer?.startListening(intent)
        Toast.makeText(this, "Dengerin…", Toast.LENGTH_SHORT).show()
    }

    // ── Attachment bottom sheet ──────────────────────────────────────
    private fun showAttachSheet() {
        val items = arrayOf(
            "📁  " + getString(R.string.attach_file),
            "📷  " + getString(R.string.attach_camera),
            "🖼️  " + getString(R.string.attach_photo)
        )

        AlertDialog.Builder(this)
            .setItems(items) { _, which ->
                when (which) {
                    0 -> { // File picker
                        val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                            type = "*/*"; addCategory(Intent.CATEGORY_OPENABLE)
                        }
                        startActivityForResult(Intent.createChooser(intent, "Pick file"), REQ_PICK_FILE)
                    }
                    1 -> { // Camera
                        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                            != PackageManager.PERMISSION_GRANTED) {
                            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), 210)
                        } else {
                            startActivityForResult(Intent(MediaStore.ACTION_IMAGE_CAPTURE), REQ_CAMERA)
                        }
                    }
                    2 -> { // Gallery
                        val intent = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
                        startActivityForResult(intent, REQ_PICK_IMAGE)
                    }
                }
            }.show()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != Activity.RESULT_OK) return
        when (requestCode) {
            REQ_PICK_FILE -> {
                val uri = data?.data ?: return
                val name = uri.lastPathSegment ?: "file"
                addBubble("[Attached file: $name]", isUser = true)
            }
            REQ_CAMERA, REQ_PICK_IMAGE -> {
                addBubble("[Attached image]", isUser = true)
            }
        }
    }

    // ── Send ─────────────────────────────────────────────────────────
    private fun sendFromInput() {
        val text = etMessage.text.toString().trim()
        if (text.isEmpty()) return
        etMessage.text.clear()
        sendMessage(text)
        chipsScroll.visibility = View.GONE
        // Close model menu if open
        if (modelMenuOpen) {
            modelMenuOpen = false
            modelMenu.visibility = View.GONE
            modelChev.text = "▾"
        }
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
                NvidiaNimClient.ask(apiKey, userText, notifs, selectedModel,
                    NvidiaNimClient.loadSystemPrompt(this@MainActivity))
            }
            stopWorking()
            // Show thinking step card if AI produced [THINK:...]
            if (reply.thinking.isNotBlank()) {
                addStepCard("❊", "Thinking", reply.thinking, open = false)
            }
            // Show a tool step card per command
            for (cmd in reply.commands) {
                val label = when {
                    cmd == "SCREENSHOT" -> "Screenshot"
                    cmd == "BRIGHTNESS_UP" -> "Brightness +"
                    cmd == "BRIGHTNESS_DOWN" -> "Brightness −"
                    cmd.startsWith("OPEN_") -> "Open ${cmd.removePrefix("OPEN_")}"
                    cmd.startsWith("TERMINAL:") -> "Terminal"
                    else -> cmd
                }
                val detail = "CMD:$cmd"
                addStepCard("◈", label, detail, open = true)
            }
            addBubble(reply.spokenText.ifBlank { "..." }, isUser = false)
            executeCommands(reply.commands)
        }
    }

    // ── Expandable step card (thinking / tool) ──────────────────────
    private fun addStepCard(icon: String, title: String, detail: String, open: Boolean) {
        val density = resources.displayMetrics.density
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_working)
            layoutParams = LinearLayout.LayoutParams(
                (resources.displayMetrics.widthPixels * 0.82).toInt(),
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.START
                bottomMargin = (10 * density).toInt()
            }
        }

        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((14 * density).toInt(), (10 * density).toInt(),
                (14 * density).toInt(), (10 * density).toInt())
        }
        val ico = TextView(this).apply { text = icon; textSize = 14f
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.maith_accent)) }
        val name = TextView(this).apply { text = title; textSize = 13f; setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.maith_text))
            setPadding((8 * density).toInt(), 0, 0, 0) }
        val chev = TextView(this).apply { text = "▾"; textSize = 11f
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.maith_muted)) }
        head.addView(ico); head.addView(name)
        head.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        // re-add: we need icon+name left, chev right → use a wrapper
        val headRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((14 * density).toInt(), (10 * density).toInt(),
                (14 * density).toInt(), (10 * density).toInt())
            addView(ico); addView(name)
            val spacer = View(this@MainActivity)
            spacer.layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
            addView(spacer); addView(chev)
        }

        val body = TextView(this).apply {
            text = detail
            textSize = 12.5f
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.maith_muted))
            setPadding((14 * density).toInt(), 0, (14 * density).toInt(), (10 * density).toInt())
            visibility = if (open) View.VISIBLE else View.GONE
        }

        card.addView(headRow)
        card.addView(body)
        headRow.setOnClickListener {
            val nowVisible = body.visibility != View.VISIBLE
            body.visibility = if (nowVisible) View.VISIBLE else View.GONE
            chev.text = if (nowVisible) "▴" else "▾"
        }

        chatContainer.addView(card)
        chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
    }

    // ── Bubble ──────────────────────────────────────────────────────
    private fun addBubble(text: String, isUser: Boolean) {
        val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        val density = resources.displayMetrics.density
        val maxBubbleWidth = (resources.displayMetrics.widthPixels * 0.78).toInt()

        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = if (isUser) Gravity.END else Gravity.START
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (12 * density).toInt() }
        }

        val bubble = TextView(this).apply {
            this.text = text
            textSize = 15f
            setPadding((15 * density).toInt(), (12 * density).toInt(),
                (15 * density).toInt(), (12 * density).toInt())
            setBackgroundResource(if (isUser) R.drawable.bg_bubble_user else R.drawable.bg_bubble_ai)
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
            textSize = 11f; alpha = 0.65f
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.maith_text))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (4 * density).toInt() }
        }

        wrap.addView(bubble); wrap.addView(timeTv)
        chatContainer.addView(wrap)
        chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
    }

    // ── Working indicator (pulse dot + elapsed) ──────────────────────
    private fun startWorking() {
        stopWorking()
        val density = resources.displayMetrics.density
        workingStartMs = System.currentTimeMillis()

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_working)
            setPadding((12 * density).toInt(), (8 * density).toInt(),
                (12 * density).toInt(), (8 * density).toInt())
        }

        val dot = View(this).apply {
            setBackgroundResource(R.drawable.bg_progress_seg_done)
            layoutParams = LinearLayout.LayoutParams(
                (8 * density).toInt(), (8 * density).toInt()
            ).apply { marginEnd = (8 * density).toInt() }
            val pulse = android.view.animation.AlphaAnimation(1f, 0.3f).apply {
                duration = 600
                repeatMode = android.view.animation.Animation.REVERSE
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

        // Wrap for alignment (START like AI bubble)
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.START
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (12 * density).toInt() }
        }
        wrap.addView(container)
        workingWrap = wrap   // ← track the WRAP, not the inner container

        chatContainer.addView(wrap)
        chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }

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
        workingWrap?.let { w ->
            (w.parent as? LinearLayout)?.removeView(w)
        }
        workingWrap = null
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
        val density = resources.displayMetrics.density
        val dayLabel = TextView(this).apply {
            setText(R.string.chat_day); textSize = 12f; alpha = 0.7f
            gravity = Gravity.CENTER_HORIZONTAL
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.maith_text))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (8 * density).toInt(); topMargin = (4 * density).toInt() }
        }
        chatContainer.addView(dayLabel)
        addBubble(getString(R.string.chat_greeting), isUser = false)
        chipsScroll.visibility = View.VISIBLE
    }

    // ── Execute [CMD:...] tags ───────────────────────────────────────
    private fun executeCommands(commands: List<String>) {
        val acc = MaithAccessibilityService.instance
        for (cmd in commands) when {
            cmd == "SCREENSHOT" -> acc?.takeScreenshot()
            cmd == "BRIGHTNESS_UP" -> acc?.adjustBrightness(40)
            cmd == "BRIGHTNESS_DOWN" -> acc?.adjustBrightness(-40)
            cmd.startsWith("OPEN_") -> acc?.openAppByName(cmd.removePrefix("OPEN_"))
            cmd.startsWith("TERMINAL:") -> {
                val shellCmd = cmd.removePrefix("TERMINAL:")
                uiScope.launch {
                    val output = withContext(Dispatchers.IO) { runShell(shellCmd) }
                    addBubble("[Terminal]\n$output", isUser = false)
                }
            }
        }
    }

    private fun runShell(cmd: String): String {
        return try {
            val proc = ProcessBuilder("sh", "-c", cmd)
                .redirectErrorStream(true)
                .start()
            val out = proc.inputStream.bufferedReader().readText()
            proc.waitFor()
            out.take(2000).ifBlank { "(no output)" }
        } catch (e: Exception) {
            "Error: ${e.message}"
        }
    }

    // ── Settings dialog ──────────────────────────────────────────────
    private fun showSettingsDialog() {
        val prefs = getSharedPreferences("maith_prefs", Context.MODE_PRIVATE)
        val density = resources.displayMetrics.density
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((24 * density).toInt(), (16 * density).toInt(),
                (24 * density).toInt(), (8 * density).toInt())
        }
        val input = EditText(this).apply {
            setHint(R.string.settings_api_hint)
            setText(prefs.getString("nvidia_api_key", ""))
        }
        val btnOverlay = Button(this).apply {
            text = if (overlayRunning) "Stop Overlay" else "Start Overlay"
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    Toast.makeText(this@MainActivity,
                        "Enable 'Display Over Other Apps' permission first", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val svc = Intent(this@MainActivity, OverlayService::class.java)
                if (!overlayRunning) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                        startForegroundService(svc) else startService(svc)
                    overlayRunning = true; text = "Stop Overlay"
                } else {
                    stopService(svc); overlayRunning = false; text = "Start Overlay"
                }
            }
        }
        layout.addView(input)
        layout.addView(btnOverlay)

        AlertDialog.Builder(this)
            .setTitle(R.string.settings_title)
            .setView(layout)
            .setPositiveButton(R.string.settings_save) { _, _ ->
                prefs.edit().putString("nvidia_api_key", input.text.toString().trim()).apply()
                Toast.makeText(this, "API key saved", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.settings_cancel, null)
            .show()
    }

    override fun onDestroy() {
        super.onDestroy()
        uiScope.cancel()
        workingRunnable?.let { handler.removeCallbacks(it) }
        speechRecognizer?.destroy()
    }
}
