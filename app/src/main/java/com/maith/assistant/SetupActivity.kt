package com.maith.assistant

import android.Manifest
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class SetupActivity : AppCompatActivity() {

    private var currentStep = 0
    private val totalSteps = 4
    private lateinit var prefs: SharedPreferences

    // Pages (we slide them manually with translationX)
    private lateinit var pages: List<View>
    private lateinit var progressBar: LinearLayout
    private lateinit var segs: List<View>
    private lateinit var btnBack: Button
    private lateinit var btnNext: Button
    private lateinit var navBar: LinearLayout

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("step", currentStep)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        prefs = getSharedPreferences("maith_prefs", Context.MODE_PRIVATE)
        if (prefs.getBoolean("setup_done", false)) {
            startActivity(Intent(this, MainActivity::class.java))
            finish(); return
        }

        // Apply saved theme before setContentView
        when (prefs.getString("theme", "system")) {
            "dark"  -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
            "light" -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
            else    -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        }

        setContentView(R.layout.activity_setup)

        currentStep = savedInstanceState?.getInt("step") ?: 0

        pages = listOf(
            findViewById(R.id.page0),
            findViewById(R.id.page1),
            findViewById(R.id.page2),
            findViewById(R.id.page3),
            findViewById(R.id.page4)
        )
        progressBar = findViewById(R.id.progressBar)
        segs = listOf(
            findViewById(R.id.seg1), findViewById(R.id.seg2),
            findViewById(R.id.seg3), findViewById(R.id.seg4)
        )
        btnBack = findViewById(R.id.btnBack)
        btnNext = findViewById(R.id.btnNext)
        navBar  = findViewById(R.id.navBar)

        // Position all pages (no animation on first layout)
        positionPages(animate = false)
        renderStep(animate = false)

        if (currentStep == 0) playSplashAnimation()

        btnNext.setOnClickListener {
            if (currentStep < totalSteps) {
                currentStep++
                positionPages(animate = true)
                renderStep(animate = true)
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
                currentStep--
                positionPages(animate = true)
                renderStep(animate = true)
            }
        }

        setupLanguageOptions()
        setupThemeOptions()
        setupPermCards()
        setupCallWordDropdowns()
        setupAddCommand()
    }

    // ── Slide pages like HTML translateX(calc(--i * 100vw - --cur * 100vw)) ──
    private fun positionPages(animate: Boolean) {
        val w = resources.displayMetrics.widthPixels.toFloat()
        pages.forEachIndexed { i, page ->
            val target = (i - currentStep) * w
            if (animate) {
                page.animate()
                    .translationX(target)
                    .setDuration(400)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            } else {
                page.translationX = target
            }
        }
    }

    private fun renderStep(animate: Boolean) {
        // Progress bar: slide down from -150dp when step > 0
        val progressTarget = if (currentStep > 0) 0f else
            (-150 * resources.displayMetrics.density)
        if (animate) {
            progressBar.animate().translationY(progressTarget)
                .setDuration(500).setInterpolator(DecelerateInterpolator()).start()
        } else {
            progressBar.translationY = progressTarget
        }

        // Segments filled = done
        segs.forEachIndexed { i, v ->
            v.setBackgroundResource(
                if (i < currentStep) R.drawable.bg_progress_seg_done
                else R.drawable.bg_progress_seg
            )
        }

        // Back button: width 0 → 120dp with animation
        if (currentStep > 1) {
            if (btnBack.visibility != View.VISIBLE) {
                btnBack.visibility = View.VISIBLE
                val params = btnBack.layoutParams as LinearLayout.LayoutParams
                params.width = 0
                btnBack.layoutParams = params
            }
            val targetW = (120 * resources.displayMetrics.density).toInt()
            if (animate) {
                val start = btnBack.width
                val anim = ValueAnimator.ofInt(start, targetW)
                anim.duration = 400
                anim.interpolator = DecelerateInterpolator()
                anim.addUpdateListener {
                    val params = btnBack.layoutParams as LinearLayout.LayoutParams
                    params.width = it.animatedValue as Int
                    btnBack.layoutParams = params
                }
                anim.start()
            } else {
                val params = btnBack.layoutParams as LinearLayout.LayoutParams
                params.width = targetW
                btnBack.layoutParams = params
            }
        } else {
            if (animate && btnBack.visibility == View.VISIBLE) {
                val anim = ValueAnimator.ofInt(btnBack.width, 0)
                anim.duration = 300
                anim.interpolator = DecelerateInterpolator()
                anim.addUpdateListener {
                    val params = btnBack.layoutParams as LinearLayout.LayoutParams
                    params.width = it.animatedValue as Int
                    btnBack.layoutParams = params
                }
                anim.addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(a: Animator) {
                        btnBack.visibility = View.GONE
                    }
                })
                anim.start()
            } else {
                btnBack.visibility = View.GONE
            }
        }

        // Next label: "Start" on splash, "Finish" on last, "Next" otherwise
        btnNext.text = when (currentStep) {
            0            -> "Start"
            totalSteps   -> "Finish"
            else         -> "Next"
        }
    }

    // ── Splash: Welcome! fade in, then move up (like HTML moveUp keyframe) ──
    private fun playSplashAnimation() {
        val tv = findViewById<TextView>(R.id.tvWelcome)
        val density = resources.displayMetrics.density

        // Fade + slight scale in (like fillIn + write)
        tv.alpha = 0f
        tv.scaleX = 0.92f; tv.scaleY = 0.92f
        tv.animate().alpha(1f).scaleX(1f).scaleY(1f)
            .setStartDelay(100).setDuration(1800)
            .setInterpolator(DecelerateInterpolator())
            .withEndAction {
                // Then move up (-40vh + 110px ≈ -height*0.4 + 110dp)
                val moveUpY = -(resources.displayMetrics.heightPixels * 0.4f) + 110 * density
                tv.animate().translationY(moveUpY)
                    .scaleX(1.1667f).scaleY(1.1667f)
                    .setStartDelay(500).setDuration(1000)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            }.start()

        // Nav bar slides up from below (navIn: starts at 120vh → 0)
        navBar.translationY = resources.displayMetrics.heightPixels * 1.2f
        navBar.animate().translationY(0f)
            .setStartDelay(2800).setDuration(800)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    // ── Language options ──
    private fun setupLanguageOptions() {
        val enOpt = findViewById<LinearLayout>(R.id.optLangEn)
        val idOpt = findViewById<LinearLayout>(R.id.optLangId)
        enOpt.setOnClickListener {
            enOpt.setBackgroundResource(R.drawable.bg_card_active)
            idOpt.setBackgroundResource(R.drawable.bg_card)
            prefs.edit().putString("lang", "en").apply()
        }
        idOpt.setOnClickListener {
            idOpt.setBackgroundResource(R.drawable.bg_card_active)
            enOpt.setBackgroundResource(R.drawable.bg_card)
            prefs.edit().putString("lang", "id").apply()
        }
    }

    // ── Theme options ──
    private fun setupThemeOptions() {
        val sys   = findViewById<LinearLayout>(R.id.optThemeSystem)
        val dark  = findViewById<LinearLayout>(R.id.optThemeDark)
        val light = findViewById<LinearLayout>(R.id.optThemeLight)
        val all   = listOf(sys, dark, light)

        fun pick(active: LinearLayout, mode: Int, key: String) {
            all.forEach { it.setBackgroundResource(
                if (it == active) R.drawable.bg_card_active else R.drawable.bg_card) }
            prefs.edit().putString("theme", key).apply()
            AppCompatDelegate.setDefaultNightMode(mode)
        }

        sys.setOnClickListener   { pick(sys,   AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM, "system") }
        dark.setOnClickListener  { pick(dark,  AppCompatDelegate.MODE_NIGHT_YES, "dark") }
        light.setOnClickListener { pick(light, AppCompatDelegate.MODE_NIGHT_NO,  "light") }
    }

    // ── Permission cards (only Notifications + Microphone as per HTML) ──
    private fun setupPermCards() {
        val btnNotif = findViewById<Button>(R.id.btnPermNotif)
        val btnMic   = findViewById<Button>(R.id.btnPermMic)

        btnNotif.setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        btnMic.setOnClickListener {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 200)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Update Allow → Allowed state
        val notifGranted = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
            ?.contains(packageName) == true
        val micGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        setPermBtn(findViewById(R.id.btnPermNotif), notifGranted)
        setPermBtn(findViewById(R.id.btnPermMic),   micGranted)
    }

    private fun setPermBtn(btn: Button, granted: Boolean) {
        btn.text = if (granted) "Allowed" else "Allow"
        // granted → background card_border, text = maith_text
        // not granted → background btn_bg (pill), text = btn_text
        btn.setBackgroundResource(
            if (granted) R.drawable.bg_pill_btn_granted else R.drawable.bg_pill_btn)
        btn.setTextColor(ContextCompat.getColor(this,
            if (granted) R.color.maith_text else R.color.maith_btn_text))
    }

    // ── Call word dropdown toggles ──
    private fun setupCallWordDropdowns() {
        setupDropdown(
            rowId   = R.id.lblAction1,
            chevId  = R.id.chevAction1,
            panelId = R.id.panelAction1,
            opt1Id  = R.id.optAction1Screenshot, opt1Label = "Take a screenshot",
            opt2Id  = R.id.optAction1Assistant,  opt2Label = "Open AI assistant",
            defaultLabel = "Take a screenshot"
        )
        setupDropdown(
            rowId   = R.id.lblAction2,
            chevId  = R.id.chevAction2,
            panelId = R.id.panelAction2,
            opt1Id  = R.id.optAction2Screenshot, opt1Label = "Take a screenshot",
            opt2Id  = R.id.optAction2Assistant,  opt2Label = "Open AI assistant",
            defaultLabel = "Open AI assistant"
        )
    }

    private fun setupDropdown(
        rowId: Int, chevId: Int, panelId: Int,
        opt1Id: Int, opt1Label: String,
        opt2Id: Int, opt2Label: String,
        defaultLabel: String
    ) {
        val lbl   = findViewById<TextView>(rowId)
        val chev  = findViewById<TextView>(chevId)
        val panel = findViewById<LinearLayout>(panelId)
        val opt1  = findViewById<TextView>(opt1Id)
        val opt2  = findViewById<TextView>(opt2Id)

        var open = false
        val rowParent = chev.parent as View
        rowParent.setOnClickListener {
            open = !open
            panel.visibility = if (open) View.VISIBLE else View.GONE
            chev.text = if (open) "▴" else "▾"
        }

        fun selectOpt(selected: TextView, label: String) {
            lbl.text = label
            selected.setBackgroundResource(R.drawable.bg_action_opt_selected)
            selected.setTextColor(ContextCompat.getColor(this, R.color.maith_btn_text))
            val other = if (selected == opt1) opt2 else opt1
            other.setBackgroundResource(R.drawable.bg_action_opt)
            other.setTextColor(ContextCompat.getColor(this, R.color.maith_text))
            open = false
            panel.visibility = View.GONE
            chev.text = "▾"
        }

        opt1.setOnClickListener { selectOpt(opt1, opt1Label) }
        opt2.setOnClickListener { selectOpt(opt2, opt2Label) }

        // Set initial selected
        if (defaultLabel == opt1Label) selectOpt(opt1, opt1Label)
        else selectOpt(opt2, opt2Label)
    }

    // ── Add New Command button ──
    private fun setupAddCommand() {
        val container = findViewById<LinearLayout>(R.id.callWordsContainer)
        val btnAdd    = findViewById<LinearLayout>(R.id.btnAddCommand)

        btnAdd.setOnClickListener {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_card)
                setPadding(28, 28, 28, 28)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (12 * resources.displayMetrics.density).toInt() }
            }
            val input = EditText(this).apply {
                hint = "New call word..."
                setBackgroundResource(R.drawable.bg_phrase_input)
                setPadding(24, 24, 24, 24)
                setTextColor(ContextCompat.getColor(this@SetupActivity, R.color.maith_text))
                textSize = 16f
            }
            card.addView(input)
            // Insert before the Add button (which is a direct child of callWordsContainer's parent ScrollView's inner LL)
            // btnAddCommand is in page4's inner LL, not callWordsContainer — add to end of container
            container.addView(card)
        }
    }
}
