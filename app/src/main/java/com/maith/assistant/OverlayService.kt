package com.maith.assistant

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class OverlayService : Service(), TextToSpeech.OnInitListener {

    private lateinit var windowManager: WindowManager
        private lateinit var params: WindowManager.LayoutParams

    private var tts: TextToSpeech? = null
    private var wakeRecognizer: SpeechRecognizer? = null
    private var commandRecognizer: SpeechRecognizer? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val handler = Handler(Looper.getMainLooper())

    private var listeningForWake = true
    private var wakeRetryCount = 0

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()
        tts = TextToSpeech(this, this)
        setupOverlayPanel()
        startWakeWordLoop()
    }

    private fun startForegroundNotification() {
        val channelId = "citila_overlay_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Citila Assistant",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Citila")
            .setContentText("Citila aktif — ucapkan \"Citila, wake up\"")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .build()

        startForeground(101, notification)
    }

    private lateinit var overlayPanel: View
    private lateinit var waveView: WaveView
    private lateinit var overlayInput: android.widget.EditText

    private fun setupOverlayPanel() {
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val density = resources.displayMetrics.density
        val screenW = resources.displayMetrics.widthPixels
        val stripH = (resources.displayMetrics.heightPixels * 0.25f).toInt()

        // Accent color from theme
        val accent = androidx.core.content.ContextCompat.getColor(this, R.color.maith_accent)

        // Root: vertical LinearLayout, full width, strip height
        val root = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setBackgroundColor(android.graphics.Color.parseColor("#171310")) // dark base behind waves
        }

        // Wave background (absolute behind content) — use FrameLayout
        val frame = android.widget.FrameLayout(this).apply {
            layoutParams = android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }

        waveView = WaveView(this).apply {
            layoutParams = android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT)
            setBaseColor(accent)
        }
        frame.addView(waveView)

        // Content overlay on top of waves
        val content = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            layoutParams = android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT)
            setPadding((14 * density).toInt(), (10 * density).toInt(),
                (14 * density).toInt(), (10 * density).toInt())
        }

        // Top row: close button + title
        val topRow = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val closeBtn = TextView(this).apply {
            text = "✕"
            textSize = 16f
            setTextColor(Color.parseColor("#FFF9F4"))
            setPadding((10 * density).toInt(), (6 * density).toInt(),
                (10 * density).toInt(), (6 * density).toInt())
            setOnClickListener { stopSelf() }  // close → stop service
        }
        val title = TextView(this).apply {
            text = "Citila"
            textSize = 16f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(Color.parseColor("#FFF9F4"))
            setPadding((8 * density).toInt(), 0, 0, 0)
        }
        topRow.addView(closeBtn)
        topRow.addView(title)
        content.addView(topRow)

        // Spacer
        val spacer = View(this)
        spacer.layoutParams = android.widget.LinearLayout.LayoutParams(0, 0, 1f)
        content.addView(spacer)

        frame.addView(content)
        root.addView(frame)

        // Input row at the bottom of the strip
        val inputRow = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#221D18"))
            setPadding((8 * density).toInt(), (8 * density).toInt(),
                (8 * density).toInt(), (8 * density).toInt())
        }
        val attachBtn = TextView(this).apply {
            text = "+"; textSize = 20f; setTextColor(Color.parseColor("#9A9083"))
            setPadding((8 * density).toInt(), 0, (8 * density).toInt(), 0)
        }
        overlayInput = android.widget.EditText(this).apply {
            hint = "Message Citila…"
            setTextColor(Color.parseColor("#EFE8DD"))
            setHintTextColor(Color.parseColor("#9A9083"))
            textSize = 14f
            background = null
            layoutParams = android.widget.LinearLayout.LayoutParams(0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setPadding((4 * density).toInt(), (8 * density).toInt(), (4 * density).toInt(), (8 * density).toInt())
        }
        val voiceBtn = TextView(this).apply {
            text = "🎤"; textSize = 16f
            setPadding((8 * density).toInt(), 0, (8 * density).toInt(), 0)
            setOnClickListener { startCommandListening() }
        }
        val sendBtn = TextView(this).apply {
            text = "↑"; textSize = 16f; setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(Color.parseColor("#FFF9F4"))
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(accent) }
            setPadding((10 * density).toInt(), (10 * density).toInt(),
                (10 * density).toInt(), (10 * density).toInt())
            setOnClickListener {
                val t = overlayInput.text.toString().trim()
                if (t.isNotEmpty()) { overlayInput.text.clear(); handleUserPrompt(t) }
            }
        }
        inputRow.addView(attachBtn)
        inputRow.addView(overlayInput)
        inputRow.addView(voiceBtn)
        inputRow.addView(sendBtn)
        root.addView(inputRow)

        overlayPanel = root

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        params = WindowManager.LayoutParams(
            screenW,
            stripH,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0   // top 25% of screen, full width
        }

        windowManager.addView(overlayPanel, params)
    }

    // ── Wake word loop: continuously listen for "Citila, wake up" ──
    private fun startWakeWordLoop() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) return
        listeningForWake = true
        wakeRecognizer?.destroy()
        wakeRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(p: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(r: Float) {}
                override fun onBufferReceived(b: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(error: Int) {
                    // Restart loop after short delay (recognizer errors are common in loop mode)
                    if (listeningForWake && error != SpeechRecognizer.ERROR_CLIENT) {
                        handler.postDelayed({ if (listeningForWake) startWakeWordLoop() }, 800)
                    }
                }
                override fun onResults(results: Bundle?) {
                    val spoken = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.joinToString(" ")
                        ?.lowercase()
                        .orEmpty()
                    if (spoken.contains("citila") || spoken.contains("sitila") || spoken.contains("cитила")) {
                        // Wake word detected!
                        listeningForWake = false
                        wakeRecognizer?.destroy()
                        // listening state
                        ttsSpeak("Ada yang bisa dibantu?")
                        startCommandListening()
                    } else {
                        // Keep listening
                        if (listeningForWake) {
                            handler.postDelayed({ if (listeningForWake) startWakeWordLoop() }, 300)
                        }
                    }
                }
                override fun onPartialResults(partial: Bundle?) {
                    val spoken = partial
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.joinToString(" ")
                        ?.lowercase()
                        .orEmpty()
                    if (spoken.contains("citila") || spoken.contains("sitila")) {
                        listeningForWake = false
                        wakeRecognizer?.destroy()
                        // listening state
                        ttsSpeak("Ada yang bisa dibantu?")
                        startCommandListening()
                    }
                }
                override fun onEvent(e: Int, p: Bundle?) {}
            })
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            // Longer silence timeout so it keeps listening
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
        }
        try {
            wakeRecognizer?.startListening(intent)
        } catch (e: Exception) {
            handler.postDelayed({ if (listeningForWake) startWakeWordLoop() }, 1000)
        }
    }

    // ── Command listening (after wake word or tap) ──
    private fun startCommandListening() {
        // listening…
        commandRecognizer?.destroy()
        commandRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(p: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(r: Float) {}
                override fun onBufferReceived(b: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(error: Int) {
                    // idle
                    // Resume wake word loop
                    handler.postDelayed({ listeningForWake = true; startWakeWordLoop() }, 500)
                }
                override fun onResults(results: Bundle?) {
                    val spoken = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                    // idle
                    if (spoken.isNotBlank()) {
                        handleUserPrompt(spoken)
                    } else {
                        handler.postDelayed({ listeningForWake = true; startWakeWordLoop() }, 500)
                    }
                }
                override fun onPartialResults(p: Bundle?) {}
                override fun onEvent(e: Int, p: Bundle?) {}
            })
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
        }
        commandRecognizer?.startListening(intent)
    }

    private fun ttsSpeak(text: String) {
        if (tts?.isSpeaking == true) tts?.stop()
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "citila_tts")
    }

    private fun handleUserPrompt(prompt: String) {
        val prefs = getSharedPreferences("maith_prefs", Context.MODE_PRIVATE)
        val apiKey = prefs.getString("nvidia_api_key", "").orEmpty()
        val notifs = if (prompt.contains("notif", ignoreCase = true)) {
            MaithNotificationListener.getRecentSummary()
        } else ""

        serviceScope.launch {
            val reply = withContext(Dispatchers.IO) {
                NvidiaNimClient.ask(apiKey, prompt, notifs,
                    systemPrompt = NvidiaNimClient.loadSystemPrompt(this@OverlayService))
            }
            // idle
            executeCommands(reply.commands)
            if (reply.spokenText.isNotBlank()) {
                ttsSpeak(reply.spokenText)
            }
            // Resume wake word after reply
            handler.postDelayed({ listeningForWake = true; startWakeWordLoop() }, 1200)
        }
    }

    private fun executeCommands(commands: List<String>) {
        val acc = MaithAccessibilityService.instance ?: return
        for (cmd in commands) {
            when {
                cmd == "SCREENSHOT" -> acc.takeScreenshot()
                cmd == "BRIGHTNESS_UP" -> acc.adjustBrightness(40)
                cmd == "BRIGHTNESS_DOWN" -> acc.adjustBrightness(-40)
                cmd.startsWith("OPEN_") -> acc.openAppByName(cmd.removePrefix("OPEN_"))
                cmd.startsWith("TERMINAL:") -> {
                    val shellCmd = cmd.removePrefix("TERMINAL:")
                    serviceScope.launch {
                        val output = withContext(Dispatchers.IO) {
                            try {
                                val proc = ProcessBuilder("sh", "-c", shellCmd)
                                    .redirectErrorStream(true).start()
                                val out = proc.inputStream.bufferedReader().readText()
                                proc.waitFor()
                                out.take(1500).ifBlank { "(no output)" }
                            } catch (e: Exception) { "Error: ${e.message}" }
                        }
                        ttsSpeak("Hasil terminal: ${output.take(200)}")
                    }
                }
                cmd.startsWith("RECORD_SCREEN") -> {
                    // Trigger screen recording via MediaProjection — needs an Activity result,
                    // so we just notify via TTS and let MainActivity handle the actual capture
                    ttsSpeak("Memulai rekaman layar")
                    ScreenRecordHelper.requestRecord(this)
                }
            }
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            // Prefer Indonesian voice; fall back to default
            val result = tts?.setLanguage(Locale("id", "ID"))
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts?.language = Locale.getDefault()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        listeningForWake = false
        serviceScope.cancel()
        handler.removeCallbacksAndMessages(null)
        wakeRecognizer?.destroy()
        commandRecognizer?.destroy()
        tts?.shutdown()
        if (::overlayPanel.isInitialized) {
            windowManager.removeView(overlayPanel)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
