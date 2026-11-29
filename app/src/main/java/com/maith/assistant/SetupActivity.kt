package com.maith.assistant

import android.Manifest
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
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
    private var selectedLang = "en"

    // Pages
    private lateinit var pages: List<View>
    private lateinit var progressBar: LinearLayout
    private lateinit var segs: List<View>
    private lateinit var btnBack: Button
    private lateinit var btnNext: Button
    private lateinit var navBar: LinearLayout

    // Strings for both languages
    private val strings = mapOf(
        "en" to mapOf(
            "step1_title" to "Choose Your Language",
            "step2_title" to "Pick Your Theme Color",
            "step3_title" to "Allow Permissions",
            "step4_title" to "Set Your Call Words",
            "step1_sub" to "You can change this later in settings",
            "step2_sub" to "Pick how the app looks",
            "step3_sub" to "Maith needs these to work properly",
            "step4_sub" to "Say these anytime to trigger an action",
            "btn_start" to "Start",
            "btn_next" to "Next",
            "btn_finish" to "Finish",
            "btn_back" to "Back"
        ),
        "id" to mapOf(
            "step1_title" to "Pilih Bahasa",
            "step2_title" to "Pilih Tema",
            "step3_title" to "Izinkan Akses",
            "step4_title" to "Atur Kata Panggilan",
            "step1_sub" to "Bisa diubah lagi di pengaturan",
            "step2_sub" to "Pilih tampilan aplikasi",
            "step3_sub" to "Maith membutuhkan izin ini",
            "step4_sub" to "Ucapkan ini kapan saja untuk memicu aksi",
            "btn_start" to "Mulai",
            "btn_next" to "Lanjut",
            "btn_finish" to "Selesai",
            "btn_back" to "Kembali"
        )
    )

    private fun str(key: String) = strings[selectedLang]?.get(key) ?: strings["en"]!![key]!!

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("step", currentStep)
        outState.putString("lang", selectedLang)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        prefs = getSharedPreferences("maith_prefs", Context.MODE_PRIVATE)
        if (prefs.getBoolean("setup_done", false)) {
            startActivity(Intent(this, MainActivity::class.java))
            finish(); return
        }

        // Apply saved theme without recreating
        applyThemeMode(prefs.getString("theme", "system") ?: "system")
        setContentView(R.layout.activity_setup)

        currentStep = savedInstanceState?.getInt("step") ?: 0
        selectedLang = savedInstanceState?.getString("lang") ?: "en"

        pages = listOf(
            findViewById(R.id.page0), findViewById(R.id.page1),
            findViewById(R.id.page2), findViewById(R.id.page3), findViewById(R.id.page4)
        )
        progressBar = findViewById(R.id.progressBar)
        segs = listOf(
            findViewById(R.id.seg1), findViewById(R.id.seg2),
            findViewById(R.id.seg3), findViewById(R.id.seg4)
        )
        btnBack = findViewById(R.id.btnBack)
        btnNext = findViewById(R.id.btnNext)
        navBar = findViewById(R.id.navBar)

        positionPages(animate = false)
        renderStep(animate = false)
        updateTexts()

        if (currentStep == 0) {
            navBar.translationY = resources.displayMetrics.heightPixels * 1.2f
            navBar.animate().translationY(0f)
                .setStartDelay(2800).setDuration(800)
                .setInterpolator(DecelerateInterpolator()).start()
            // Start WelcomeView animation
            val wv = findViewById<WelcomeView>(R.id.welcomeView)
            wv.post { wv.startAnimation() }
        }

        btnNext.setOnClickListener {
            if (currentStep < totalSteps) {
                currentStep++
                positionPages(animate = true)
                renderStep(animate = true)
            } else {
                val cw1 = findViewById<EditText>(R.id.etCallWord1).text.toString().trim()
                val cw2 = findViewById<EditText>(R.id.etCallWord2).text.toString().trim()
                // Create Maith workspace folder
                val workspace = java.io.File(
                    Environment.getExternalStorageDirectory(), "maith")
                if (!workspace.exists()) workspace.mkdirs()

                prefs.edit()
                    .putString("call_word_screenshot", cw1)
                    .putString("call_word_assistant", cw2)
                    .putString("lang", selectedLang)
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

    // ── Page slide (HTML: translateX = (i - cur) * 100vw) ──────────
    private fun positionPages(animate: Boolean) {
        val w = resources.displayMetrics.widthPixels.toFloat()
        pages.forEachIndexed { i, page ->
            val target = (i - currentStep) * w
            if (animate) {
                page.animate().translationX(target).setDuration(400)
                    .setInterpolator(DecelerateInterpolator()).start()
            } else {
                page.translationX = target
            }
        }
    }

    // ── Render step state ───────────────────────────────────────────
    private fun renderStep(animate: Boolean) {
        // Progress bar slide
        val progressTarget = if (currentStep > 0) 0f else
            (-150 * resources.displayMetrics.density)
        if (animate) {
            progressBar.animate().translationY(progressTarget).setDuration(500)
                .setInterpolator(DecelerateInterpolator()).start()
        } else {
            progressBar.translationY = progressTarget
        }

        // Segments
        segs.forEachIndexed { i, v ->
            v.setBackgroundResource(
                if (i < currentStep) R.drawable.bg_progress_seg_done
                else R.drawable.bg_progress_seg
            )
        }

        // Back button width animate
        animateBackBtn(currentStep > 1, animate)

        // Button labels
        btnNext.text = when (currentStep) {
            0 -> str("btn_start")
            totalSteps -> str("btn_finish")
            else -> str("btn_next")
        }
        btnBack.text = str("btn_back")
    }

    private fun animateBackBtn(show: Boolean, animate: Boolean) {
        val targetW = if (show) (120 * resources.displayMetrics.density).toInt() else 0
        if (!animate) {
            btnBack.visibility = if (show) View.VISIBLE else View.GONE
            if (show) {
                val p = btnBack.layoutParams as LinearLayout.LayoutParams
                p.width = targetW; btnBack.layoutParams = p
            }
            return
        }
        if (show && btnBack.visibility != View.VISIBLE) {
            btnBack.visibility = View.VISIBLE
            val p = btnBack.layoutParams as LinearLayout.LayoutParams
            p.width = 0; btnBack.layoutParams = p
        }
        val startW = if (btnBack.visibility == View.VISIBLE) btnBack.width else 0
        val anim = ValueAnimator.ofInt(startW, targetW)
        anim.duration = if (show) 400L else 300L
        anim.interpolator = DecelerateInterpolator()
        anim.addUpdateListener {
            val p = btnBack.layoutParams as LinearLayout.LayoutParams
            p.width = it.animatedValue as Int; btnBack.layoutParams = p
        }
        if (!show) {
            anim.addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: Animator) {
                    btnBack.visibility = View.GONE
                }
            })
        }
        anim.start()
    }

    // ── Update all text to current language ─────────────────────────
    private fun updateTexts() {
        // Step titles & subs
        setTextSafe(R.id.tvStepTitle1, str("step1_title"))
        setTextSafe(R.id.tvStepTitle2, str("step2_title"))
        setTextSafe(R.id.tvStepTitle3, str("step3_title"))
        setTextSafe(R.id.tvStepTitle4, str("step4_title"))
        btnNext.text = when (currentStep) {
            0 -> str("btn_start"); totalSteps -> str("btn_finish"); else -> str("btn_next")
        }
        btnBack.text = str("btn_back")
    }

    private fun setTextSafe(id: Int, text: String) {
        try { findViewById<TextView>(id)?.text = text } catch (_: Exception) {}
    }

    // ── Language options ────────────────────────────────────────────
    private fun setupLanguageOptions() {
        val enOpt = findViewById<LinearLayout>(R.id.optLangEn)
        val idOpt = findViewById<LinearLayout>(R.id.optLangId)

        fun pick(lang: String) {
            selectedLang = lang
            prefs.edit().putString("lang", lang).apply()
            enOpt.setBackgroundResource(if (lang == "en") R.drawable.bg_card_active else R.drawable.bg_card)
            idOpt.setBackgroundResource(if (lang == "id") R.drawable.bg_card_active else R.drawable.bg_card)
            updateTexts()
        }

        enOpt.setOnClickListener { pick("en") }
        idOpt.setOnClickListener { pick("id") }
    }

    // ── Theme options (smooth color transition via window background) ─
    private fun setupThemeOptions() {
        val sys = findViewById<LinearLayout>(R.id.optThemeSystem)
        val dark = findViewById<LinearLayout>(R.id.optThemeDark)
        val light = findViewById<LinearLayout>(R.id.optThemeLight)
        val all = listOf(sys, dark, light)

        fun pick(active: LinearLayout, modeKey: String) {
            all.forEach {
                it.setBackgroundResource(
                    if (it == active) R.drawable.bg_card_active else R.drawable.bg_card
                )
            }
            prefs.edit().putString("theme", modeKey).apply()
            applyThemeMode(modeKey)
        }

        sys.setOnClickListener { pick(sys, "system") }
        dark.setOnClickListener { pick(dark, "dark") }
        light.setOnClickListener { pick(light, "light") }

        // Set initial active state from prefs
        when (prefs.getString("theme", "system")) {
            "dark" -> dark.setBackgroundResource(R.drawable.bg_card_active)
            "light" -> light.setBackgroundResource(R.drawable.bg_card_active)
            else -> sys.setBackgroundResource(R.drawable.bg_card_active)
        }
    }

    private fun applyThemeMode(key: String) {
        val mode = when (key) {
            "dark" -> AppCompatDelegate.MODE_NIGHT_YES
            "light" -> AppCompatDelegate.MODE_NIGHT_NO
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        AppCompatDelegate.setDefaultNightMode(mode)
    }

    // ── Permission cards ─────────────────────────────────────────────
    private data class PermCard(
        val cardId: Int,
        val name: String,
        val nameId: String,
        val desc: String,
        val descId: String,
        val onClick: () -> Unit,
        val isGranted: () -> Boolean
    )

    private lateinit var permCards: List<PermCard>

    private fun setupPermCards() {
        permCards = listOf(
            PermCard(
                R.id.cardPermNotif,
                "Notifications", "Notifikasi",
                "Show replies and reminders from Maith",
                "Tampilkan balasan dan pengingat dari Maith",
                onClick = { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
                isGranted = {
                    Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
                        ?.contains(packageName) == true
                }
            ),
            PermCard(
                R.id.cardPermMic,
                "Microphone", "Mikrofon",
                "So Maith can hear your call words",
                "Agar Maith dapat mendengar kata panggilan Anda",
                onClick = {
                    if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                        != PackageManager.PERMISSION_GRANTED
                    ) ActivityCompat.requestPermissions(
                        this, arrayOf(Manifest.permission.RECORD_AUDIO), 200
                    )
                },
                isGranted = {
                    ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
                        PackageManager.PERMISSION_GRANTED
                }
            ),
            PermCard(
                R.id.cardPermOverlay,
                "Display Over Apps", "Tampil di Atas App",
                "Float Maith over other apps",
                "Tampilkan Maith mengambang di atas aplikasi lain",
                onClick = {
                    if (!Settings.canDrawOverlays(this)) {
                        startActivity(
                            Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:$packageName")
                            )
                        )
                    }
                },
                isGranted = { Settings.canDrawOverlays(this) }
            ),
            PermCard(
                R.id.cardPermAcc,
                "Accessibility", "Aksesibilitas",
                "Screenshot, type, and open apps",
                "Screenshot, mengetik, dan membuka aplikasi",
                onClick = { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                isGranted = { MaithAccessibilityService.instance != null }
            ),
            PermCard(
                R.id.cardPermFile,
                "File Access", "Akses File",
                "Workspace at /sdcard/maith for Maith's files",
                "Workspace di /sdcard/maith untuk file Maith",
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        if (!Environment.isExternalStorageManager()) {
                            startActivity(
                                Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                    Uri.parse("package:$packageName"))
                            )
                        }
                    } else {
                        ActivityCompat.requestPermissions(
                            this,
                            arrayOf(
                                Manifest.permission.READ_EXTERNAL_STORAGE,
                                Manifest.permission.WRITE_EXTERNAL_STORAGE
                            ),
                            201
                        )
                    }
                },
                isGranted = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
                        Environment.isExternalStorageManager()
                    else
                        ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
                            PackageManager.PERMISSION_GRANTED
                }
            )
        )

        for (card in permCards) {
            val cardView = findViewById<LinearLayout>(card.cardId)
            val tvName = cardView.findViewById<TextView>(R.id.tvPermName)
            val tvDesc = cardView.findViewById<TextView>(R.id.tvPermDesc)
            val btn = cardView.findViewById<Button>(R.id.btnAllow)

            tvName.text = if (selectedLang == "id") card.nameId else card.name
            tvDesc.text = if (selectedLang == "id") card.descId else card.desc
            btn.setOnClickListener { card.onClick() }
            updatePermBtn(btn, card.isGranted())
        }
    }

    override fun onResume() {
        super.onResume()
        if (!::permCards.isInitialized) return
        for (card in permCards) {
            val cardView = try { findViewById<LinearLayout>(card.cardId) } catch (_: Exception) { null } ?: continue
            val tvName = cardView.findViewById<TextView>(R.id.tvPermName)
            val tvDesc = cardView.findViewById<TextView>(R.id.tvPermDesc)
            val btn = cardView.findViewById<Button>(R.id.btnAllow)
            tvName.text = if (selectedLang == "id") card.nameId else card.name
            tvDesc.text = if (selectedLang == "id") card.descId else card.desc
            updatePermBtn(btn, card.isGranted())
        }
    }

    private fun updatePermBtn(btn: Button, granted: Boolean) {
        btn.text = if (granted) {
            if (selectedLang == "id") "Diizinkan" else "Allowed"
        } else {
            if (selectedLang == "id") "Izinkan" else "Allow"
        }
        btn.setBackgroundResource(
            if (granted) R.drawable.bg_pill_btn_granted else R.drawable.bg_pill_btn
        )
        btn.setTextColor(
            ContextCompat.getColor(this,
                if (granted) R.color.maith_text else R.color.maith_btn_text)
        )
    }

    // ── Call word dropdowns ─────────────────────────────────────────
    private fun setupCallWordDropdowns() {
        setupDropdown(
            rowId = R.id.rowAction1, chevId = R.id.chevAction1,
            panelId = R.id.panelAction1,
            opt1Id = R.id.optAction1Screenshot, opt1Label = "Take a screenshot",
            opt2Id = R.id.optAction1Assistant, opt2Label = "Open AI assistant",
            defaultLabel = "Take a screenshot"
        )
        setupDropdown(
            rowId = R.id.rowAction2, chevId = R.id.chevAction2,
            panelId = R.id.panelAction2,
            opt1Id = R.id.optAction2Screenshot, opt1Label = "Take a screenshot",
            opt2Id = R.id.optAction2Assistant, opt2Label = "Open AI assistant",
            defaultLabel = "Open AI assistant"
        )
    }

    private fun setupDropdown(
        rowId: Int, chevId: Int, panelId: Int,
        opt1Id: Int, opt1Label: String,
        opt2Id: Int, opt2Label: String,
        defaultLabel: String
    ) {
        val row   = findViewById<LinearLayout>(rowId)
        val lblTv = row.getChildAt(0) as TextView
        val chev  = findViewById<TextView>(chevId)
        val panel = findViewById<LinearLayout>(panelId)
        val opt1  = findViewById<TextView>(opt1Id)
        val opt2  = findViewById<TextView>(opt2Id)

        var open = false
        row.setOnClickListener {
            open = !open
            panel.visibility = if (open) View.VISIBLE else View.GONE
            chev.text = if (open) "▴" else "▾"
        }

        fun selectOpt(selected: TextView, label: String) {
            lblTv.text = label
            selected.setBackgroundResource(R.drawable.bg_action_opt_selected)
            selected.setTextColor(ContextCompat.getColor(this, R.color.maith_btn_text))
            val other = if (selected == opt1) opt2 else opt1
            other.setBackgroundResource(R.drawable.bg_action_opt)
            other.setTextColor(ContextCompat.getColor(this, R.color.maith_text))
            open = false; panel.visibility = View.GONE; chev.text = "▾"
        }

        opt1.setOnClickListener { selectOpt(opt1, opt1Label) }
        opt2.setOnClickListener { selectOpt(opt2, opt2Label) }
        if (defaultLabel == opt1Label) selectOpt(opt1, opt1Label)
        else selectOpt(opt2, opt2Label)
    }

    // ── Add New Command ─────────────────────────────────────────────
    private fun setupAddCommand() {
        val container = findViewById<LinearLayout>(R.id.callWordsContainer)
        val btnAdd = findViewById<LinearLayout>(R.id.btnAddCommand)
        btnAdd.setOnClickListener {
            val density = resources.displayMetrics.density
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_card)
                setPadding(28, 28, 28, 28)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (12 * density).toInt() }
            }
            val input = EditText(this).apply {
                hint = if (selectedLang == "id") "Kata panggilan baru..." else "New call word..."
                setBackgroundResource(R.drawable.bg_phrase_input)
                setPadding(24, 24, 24, 24)
                setTextColor(ContextCompat.getColor(this@SetupActivity, R.color.maith_text))
                textSize = 16f
            }
            card.addView(input)
            container.addView(card)
        }
    }
}
