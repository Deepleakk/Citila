package com.maith.assistant

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.ViewFlipper
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class SetupActivity : AppCompatActivity() {

    private var currentStep = 0
    private val totalSteps = 4

    private lateinit var viewFlipper: ViewFlipper
    private lateinit var progressBar: LinearLayout
    private lateinit var segs: List<View>
    private lateinit var btnBack: Button
    private lateinit var btnNext: Button

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("current_step", currentStep)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        currentStep = savedInstanceState?.getInt("current_step") ?: 0

        val prefs = getSharedPreferences("maith_prefs", Context.MODE_PRIVATE)
        if (prefs.getBoolean("setup_done", false)) {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
            return
        }

        setContentView(R.layout.activity_setup)

        viewFlipper = findViewById(R.id.viewFlipper)
        progressBar = findViewById(R.id.progressBar)
        segs = listOf(
            findViewById(R.id.seg1),
            findViewById(R.id.seg2),
            findViewById(R.id.seg3),
            findViewById(R.id.seg4)
        )
        btnBack = findViewById(R.id.btnBack)
        btnNext = findViewById(R.id.btnNext)

        playSplashAnimation()
        setupLanguageStep(prefs)
        setupThemeStep(prefs)
        setupPermissionsStep()
        setupAddCommandButton()

        btnNext.setOnClickListener {
            if (currentStep < totalSteps) {
                viewFlipper.setInAnimation(this, R.anim.slide_in_right)
                viewFlipper.setOutAnimation(this, R.anim.slide_out_left)
                currentStep++
                renderStep()
            } else {
                val cw1 = findViewById<EditText>(R.id.etCallWord1).text.toString().trim()
                val cw2 = findViewById<EditText>(R.id.etCallWord2).text.toString().trim()
                prefs.edit()
                    .putString("call_word_screenshot", cw1)
                    .putString("call_word_assistant", cw2)
                    .putBoolean("setup_done", true)
                    .apply()
                startActivity(Intent(this, MainActivity::class.java))
                finish()
            }
        }

        btnBack.setOnClickListener {
            if (currentStep > 1) {
                viewFlipper.setInAnimation(this, R.anim.slide_in_left)
                viewFlipper.setOutAnimation(this, R.anim.slide_out_right)
                currentStep--
                renderStep()
            }
        }

        renderStep()
    }

    override fun onResume() {
        super.onResume()
        updatePermissionButtons()
    }

    private fun updatePermissionButtons() {
        val micGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val overlayGranted = Settings.canDrawOverlays(this)
        val notifGranted = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")?.contains(packageName) == true
        val accGranted = MaithAccessibilityService.instance != null

        setPermBtnState(findViewById(R.id.btnPermMic), micGranted)
        setPermBtnState(findViewById(R.id.btnPermOverlay), overlayGranted)
        setPermBtnState(findViewById(R.id.btnPermNotif), notifGranted)
        setPermBtnState(findViewById(R.id.btnPermAcc), accGranted)
    }

    private fun setPermBtnState(btn: Button, granted: Boolean) {
        btn.text = if (granted) "Allowed" else "Allow"
        btn.alpha = if (granted) 0.7f else 1.0f
    }

    private fun playSplashAnimation() {
        val tvWelcome = findViewById<TextView>(R.id.tvWelcome)
        val navBar = findViewById<LinearLayout>(R.id.navBar)

        if (currentStep == 0) {
            tvWelcome.alpha = 0f
            tvWelcome.scaleX = 0.9f
            tvWelcome.scaleY = 0.9f
            tvWelcome.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(900)
                .setInterpolator(DecelerateInterpolator())
                .withEndAction {
                    tvWelcome.animate()
                        .translationY(-140f)
                        .scaleX(1.12f)
                        .scaleY(1.12f)
                        .setDuration(800)
                        .setInterpolator(DecelerateInterpolator())
                        .start()
                }
                .start()

            navBar.translationY = 400f
            navBar.animate()
                .translationY(0f)
                .setStartDelay(900)
                .setDuration(700)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }
    }

    private fun renderStep() {
        viewFlipper.displayedChild = currentStep
        progressBar.visibility = if (currentStep > 0) View.VISIBLE else View.INVISIBLE
        segs.forEachIndexed { index, view ->
            view.setBackgroundResource(
                if (index < currentStep) R.drawable.bg_progress_seg_done else R.drawable.bg_progress_seg
            )
        }
        btnBack.visibility = if (currentStep > 1) View.VISIBLE else View.GONE
        btnNext.text = when (currentStep) {
            0 -> "Start"
            totalSteps -> "Finish"
            else -> "Next"
        }
    }

    private fun setupLanguageStep(prefs: android.content.SharedPreferences) {
        val en = findViewById<TextView>(R.id.optLangEn)
        val id = findViewById<TextView>(R.id.optLangId)
        en.setOnClickListener {
            en.setBackgroundResource(R.drawable.bg_card_active)
            id.setBackgroundResource(R.drawable.bg_card)
            prefs.edit().putString("lang", "en").apply()
        }
        id.setOnClickListener {
            id.setBackgroundResource(R.drawable.bg_card_active)
            en.setBackgroundResource(R.drawable.bg_card)
            prefs.edit().putString("lang", "id").apply()
        }
    }

    private fun setupThemeStep(prefs: android.content.SharedPreferences) {
        val sys = findViewById<TextView>(R.id.optThemeSystem)
        val dark = findViewById<TextView>(R.id.optThemeDark)
        val light = findViewById<TextView>(R.id.optThemeLight)

        fun select(active: TextView, mode: Int, key: String) {
            listOf(sys, dark, light).forEach {
                it.setBackgroundResource(if (it == active) R.drawable.bg_card_active else R.drawable.bg_card)
            }
            prefs.edit().putString("theme", key).apply()
            AppCompatDelegate.setDefaultNightMode(mode)
        }

        sys.setOnClickListener { select(sys, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM, "system") }
        dark.setOnClickListener { select(dark, AppCompatDelegate.MODE_NIGHT_YES, "dark") }
        light.setOnClickListener { select(light, AppCompatDelegate.MODE_NIGHT_NO, "light") }
    }

    private fun setupPermissionsStep() {
        findViewById<Button>(R.id.btnPermNotif).setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        findViewById<Button>(R.id.btnPermMic).setOnClickListener {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 200)
            }
        }
        findViewById<Button>(R.id.btnPermOverlay).setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                startActivity(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                )
            }
        }
        findViewById<Button>(R.id.btnPermAcc).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
    }

    private fun setupAddCommandButton() {
        val container = findViewById<LinearLayout>(R.id.callWordsContainer)
        findViewById<Button>(R.id.btnAddCommand).setOnClickListener {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_card)
                setPadding(36, 36, 36, 36)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = 24 }
            }
            val input = EditText(this).apply {
                hint = "New call word..."
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                setTextColor(ContextCompat.getColor(this@SetupActivity, R.color.maith_text))
                textSize = 16f
            }
            val actionLabel = TextView(this).apply {
                text = "Action: Custom command"
                alpha = 0.75f
                setTextColor(ContextCompat.getColor(this@SetupActivity, R.color.maith_text))
                textSize = 13f
            }
            card.addView(input)
            card.addView(actionLabel)
            container.addView(card)
        }
    }
}
