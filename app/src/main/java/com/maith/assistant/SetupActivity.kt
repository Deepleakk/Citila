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

    // Apply saved language at the base-context level so ALL resources
    // (XML @string + getString) resolve in the chosen language, no recreate needed.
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

    private var currentStep = 0
    private val totalSteps = 5
    private lateinit var prefs: SharedPreferences
    private var selectedLang = "en"

    // Pages
    private lateinit var pages: List<View>
    private lateinit var progressBar: LinearLayout
    private lateinit var segs: List<View>
    private lateinit var btnBack: Button
    private lateinit var btnNext: Button
    private lateinit var navBar: LinearLayout

    private var lastAppliedLang = ""
    private fun applyLocale(lang: String) {
        // Only recreate if the language actually changed (prevents recreate loop)
        if (lang == lastAppliedLang) return
        lastAppliedLang = lang
        val locale = if (lang == "id") java.util.Locale("id", "ID") else java.util.Locale.ENGLISH
        java.util.Locale.setDefault(locale)
        recreate()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("step", currentStep)
        outState.putString("lang", selectedLang)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        prefs = getSharedPreferences("maith_prefs", Context.MODE_PRIVATE)

        // Apply saved language locale BEFORE anything else
        selectedLang = savedInstanceState?.getString("lang")
            ?: prefs.getString("lang", "en") ?: "en"
        // NOTE: do NOT call applyLocale() here — attachBaseContext already applied
        // the locale, and applyLocale() calls recreate() which causes an infinite loop.
        java.util.Locale.setDefault(
            if (selectedLang == "id") java.util.Locale("id", "ID") else java.util.Locale.ENGLISH)
        lastAppliedLang = selectedLang  // mark as applied so applyLocale won't recreate

        if (prefs.getBoolean("setup_done", false)) {
            startActivity(Intent(this, MainActivity::class.java))
            finish(); return
        }

        // Apply saved theme — setContentView dulu supaya findViewById aman
        setContentView(R.layout.activity_setup)
        applyThemeMode(prefs.getString("theme", "system") ?: "system")

        currentStep = savedInstanceState?.getInt("step") ?: 0
        // selectedLang already set above from savedInstanceState or prefs

        pages = listOf(
            findViewById(R.id.page0), findViewById(R.id.page1),
            findViewById(R.id.page2), findViewById(R.id.page3), findViewById(R.id.page5),
            findViewById(R.id.page6)
        )
        progressBar = findViewById(R.id.progressBar)
        segs = listOf(
            findViewById(R.id.seg1), findViewById(R.id.seg2),
            findViewById(R.id.seg3), findViewById(R.id.seg4), findViewById(R.id.seg5)
        )
        btnBack = findViewById(R.id.btnBack)
        btnNext = findViewById(R.id.btnNext)
        navBar = findViewById(R.id.navBar)

        positionPages(animate = false)
        renderStep(animate = false)
        updateTexts()

        if (currentStep == 0) {
            // Nav slides up after splash
            navBar.translationY = resources.displayMetrics.heightPixels * 1.2f
            navBar.animate().translationY(0f)
                .setStartDelay(900).setDuration(600)
                .setInterpolator(DecelerateInterpolator()).start()
            // Wordmark pop (spring-like overshoot) + tagline fade-up
            val wm = findViewById<TextView>(R.id.tvWordmark)
            val tl = findViewById<TextView>(R.id.tvTagline)
            wm.scaleX = 0.7f; wm.scaleY = 0.7f
            wm.animate().alpha(1f).scaleX(1f).scaleY(1f)
                .setDuration(700)
                .setInterpolator(android.view.animation.OvershootInterpolator(1.6f))
                .start()
            tl.animate().alpha(1f).translationY(0f)
                .setStartDelay(400).setDuration(500)
                .setInterpolator(DecelerateInterpolator()).start()
            tl.translationY = 12f
        }

        btnNext.setOnClickListener {
            if (currentStep < totalSteps) {
                currentStep++
                positionPages(animate = true)
                renderStep(animate = true)
            } else {
                val userName = findViewById<EditText>(R.id.etUserName).text.toString().trim()
                val userBirthday = findViewById<EditText>(R.id.etUserBirthday).text.toString().trim()
                val cw1 = findViewById<EditText>(R.id.etCallWord1).text.toString().trim()
                val cw2 = findViewById<EditText>(R.id.etCallWord2).text.toString().trim()
                // Create Maith workspace folder
                val workspace = java.io.File(
                    Environment.getExternalStorageDirectory(), "maith")
                if (!workspace.exists()) workspace.mkdirs()

                prefs.edit()
                    .putString("user_name", userName)
                    .putString("user_birthday", userBirthday)
                    .putString("call_word_screenshot", cw1)
                    .putString("call_word_assistant", cw2)
                    .putString("lang", selectedLang)
                    .putBoolean("setup_done", true)
                    .commit()  // synchronous — prevents setup loop if MainActivity crashes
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

        // Pre-fill user biodata if exists
        findViewById<EditText>(R.id.etUserName).setText(prefs.getString("user_name", ""))
        findViewById<EditText>(R.id.etUserBirthday).setText(prefs.getString("user_birthday", ""))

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
            (-60 * resources.displayMetrics.density)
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
            0 -> getString(R.string.btn_start)
            totalSteps -> getString(R.string.btn_finish)
            else -> getString(R.string.btn_next)
        }
        btnBack.text = getString(R.string.btn_back)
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
        // Button labels (step titles in XML already use @string, but re-set for safety)
        btnNext.text = when (currentStep) {
            0 -> getString(R.string.btn_start)
            totalSteps -> getString(R.string.btn_finish)
            else -> getString(R.string.btn_next)
        }
        btnBack.text = getString(R.string.btn_back)
    }

    private fun refreshPermTexts() {
        if (!::permCards.isInitialized) return
        for (card in permCards) {
            val cv = try { findViewById<LinearLayout>(card.cardId) } catch (_: Exception) { null } ?: continue
            cv.findViewById<TextView>(R.id.tvPermName).setText(card.nameRes)
            cv.findViewById<TextView>(R.id.tvPermDesc).setText(card.descRes)
            updatePermBtn(cv.findViewById(R.id.btnAllow), card.isGranted())
        }
    }

    private fun refreshDropdownTexts() {
        findViewById<TextView>(R.id.optAction1Screenshot).setText(R.string.action_screenshot)
        findViewById<TextView>(R.id.optAction1Assistant).setText(R.string.action_assistant)
        findViewById<TextView>(R.id.optAction2Screenshot).setText(R.string.action_screenshot)
        findViewById<TextView>(R.id.optAction2Assistant).setText(R.string.action_assistant)
        findViewById<TextView>(R.id.lblAction1).setText(R.string.action_screenshot)
        findViewById<TextView>(R.id.lblAction2).setText(R.string.action_assistant)
    }


    // ── Language options ────────────────────────────────────────────
    private fun setupLanguageOptions() {
        val enOpt = findViewById<LinearLayout>(R.id.optLangEn)
        val idOpt = findViewById<LinearLayout>(R.id.optLangId)

        fun pick(lang: String) {
            selectedLang = lang
            prefs.edit().putString("lang", lang).commit()
            applyLocale(lang)
            enOpt.setBackgroundResource(if (lang == "en") R.drawable.bg_card_active else R.drawable.bg_card)
            idOpt.setBackgroundResource(if (lang == "id") R.drawable.bg_card_active else R.drawable.bg_card)
            // Refresh all texts immediately (no recreate thanks to configChanges)
            updateTexts()
            refreshPermTexts()
            refreshDropdownTexts()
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
        // commit() synchronous so the recreate reads the correct value
        prefs.edit().putString("theme", key).commit()
        AppCompatDelegate.setDefaultNightMode(mode)
        // uiMode is NOT in configChanges → activity recreates → values-night auto-applies
    }

    // ── Permission cards ─────────────────────────────────────────────
    private data class PermCard(
        val cardId: Int,
        val nameRes: Int,
        val descRes: Int,
        val onClick: () -> Unit,
        val isGranted: () -> Boolean
    )

    private lateinit var permCards: List<PermCard>

    private fun setupPermCards() {
        permCards = listOf(
            PermCard(
                R.id.cardPermNotif,
                R.string.perm_notif_name, R.string.perm_notif_desc,
                onClick = { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
                isGranted = {
                    Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
                        ?.contains(packageName) == true
                }
            ),
            PermCard(
                R.id.cardPermMic,
                R.string.perm_mic_name, R.string.perm_mic_desc,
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
                R.string.perm_overlay_name, R.string.perm_overlay_desc,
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
                R.string.perm_acc_name, R.string.perm_acc_desc,
                onClick = { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                isGranted = { MaithAccessibilityService.instance != null }
            ),
            PermCard(
                R.id.cardPermFile,
                R.string.perm_file_name, R.string.perm_file_desc,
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

            tvName.setText(card.nameRes)
            tvDesc.setText(card.descRes)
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
            tvName.setText(card.nameRes)
            tvDesc.setText(card.descRes)
            updatePermBtn(btn, card.isGranted())
        }
    }

    private fun updatePermBtn(btn: Button, granted: Boolean) {
        btn.setText(if (granted) R.string.btn_allowed else R.string.btn_allow)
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
            opt1Id = R.id.optAction1Screenshot, opt1Res = R.string.action_screenshot,
            opt2Id = R.id.optAction1Assistant,  opt2Res = R.string.action_assistant,
            defaultRes = R.string.action_screenshot
        )
        setupDropdown(
            rowId = R.id.rowAction2, chevId = R.id.chevAction2,
            panelId = R.id.panelAction2,
            opt1Id = R.id.optAction2Screenshot, opt1Res = R.string.action_screenshot,
            opt2Id = R.id.optAction2Assistant,  opt2Res = R.string.action_assistant,
            defaultRes = R.string.action_assistant
        )
    }

    private fun setupDropdown(
        rowId: Int, chevId: Int, panelId: Int,
        opt1Id: Int, opt1Res: Int,
        opt2Id: Int, opt2Res: Int,
        defaultRes: Int
    ) {
        val row   = findViewById<LinearLayout>(rowId)
        val lblTv = row.getChildAt(0) as TextView
        val chev  = findViewById<TextView>(chevId)
        val panel = findViewById<LinearLayout>(panelId)
        val opts  = (0 until panel.childCount).map { panel.getChildAt(it) as TextView }

        var open = false
        row.setOnClickListener {
            open = !open
            panel.visibility = if (open) View.VISIBLE else View.GONE
            chev.text = if (open) "▴" else "▾"
        }

        fun selectOpt(selected: TextView) {
            lblTv.text = selected.text
            opts.forEach { o ->
                val isSel = o === selected
                o.setBackgroundResource(if (isSel) R.drawable.bg_action_opt_selected else R.drawable.bg_action_opt)
                o.setTextColor(ContextCompat.getColor(this,
                    if (isSel) R.color.maith_on_accent else R.color.maith_text))
            }
            open = false; panel.visibility = View.GONE; chev.text = "▾"
        }

        opts.forEach { o -> o.setOnClickListener { selectOpt(o) } }
        // Select default
        val def = opts.find { it.text == getString(defaultRes) } ?: opts.first()
        selectOpt(def)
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
                setHint(R.string.new_call_word_hint)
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
