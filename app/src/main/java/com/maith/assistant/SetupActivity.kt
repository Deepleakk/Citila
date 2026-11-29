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
import android.widget.FrameLayout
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

    private fun applyLocale(lang: String) {
        val locale = if (lang == "id") java.util.Locale("id", "ID") else java.util.Locale.ENGLISH
        androidx.appcompat.app.AppCompatDelegate.setApplicationLocales(
            androidx.core.os.LocaleListCompat.forLanguageTags(locale.toLanguageTag())
        )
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
        applyLocale(selectedLang)

        if (prefs.getBoolean("setup_done", false)) {
            startActivity(Intent(this, MainActivity::class.java))
            finish(); return
        }

        // Apply saved theme without recreating
        applyThemeMode(prefs.getString("theme", "system") ?: "system")
        setContentView(R.layout.activity_setup)

        currentStep = savedInstanceState?.getInt("step") ?: 0
        // selectedLang already set above from savedInstanceState or prefs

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
        // commit() synchronous so recreate (if any) reads correct value
        prefs.edit().putString("theme", key).commit()
        AppCompatDelegate.setDefaultNightMode(mode)
        // With configChanges="uiMode", activity is NOT recreated,
        // so manually refresh all colors to match new theme
        findViewById<View>(R.id.setupRoot).post { refreshAllColors() }
    }

    private fun refreshAllColors() {
        val bgColor = ContextCompat.getColor(this, R.color.maith_bg)
        val textColor = ContextCompat.getColor(this, R.color.maith_text)
        val btnBg = ContextCompat.getColor(this, R.color.maith_btn_bg)
        val btnText = ContextCompat.getColor(this, R.color.maith_btn_text)

        findViewById<View>(R.id.setupRoot).setBackgroundColor(bgColor)

        fun walk(v: View) {
            if (v is TextView) v.setTextColor(textColor)
            if (v is Button) {
                v.setTextColor(btnText)
                // only reset primary buttons
            }
            if (v is LinearLayout || v is FrameLayout) {
                for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
        }
        // Walk pages + nav + progress
        findViewById<View>(R.id.pagesContainer).let { walk(it) }
        walk(navBar)
        walk(progressBar)

        // Re-apply card backgrounds based on active state
        listOf(
            findViewById<LinearLayout>(R.id.optLangEn),
            findViewById<LinearLayout>(R.id.optLangId),
            findViewById<LinearLayout>(R.id.optThemeSystem),
            findViewById<LinearLayout>(R.id.optThemeDark),
            findViewById<LinearLayout>(R.id.optThemeLight)
        ).forEach { opt ->
            val bg = opt.background
            // re-apply drawable resource so it resolves with new theme
        }

        // Force redraw of all drawables by re-setting them
        reapplyDrawableResources()

        // Update permission button states (colors)
        if (::permCards.isInitialized) {
            for (card in permCards) {
                val cv = try { findViewById<LinearLayout>(card.cardId) } catch (_: Exception) { null } ?: continue
                val btn = cv.findViewById<Button>(R.id.btnAllow)
                updatePermBtn(btn, card.isGranted())
            }
        }
    }

    private fun reapplyDrawableResources() {
        // Re-set backgrounds on known option cards so they pick up night colors
        val sys = findViewById<LinearLayout>(R.id.optThemeSystem)
        val dark = findViewById<LinearLayout>(R.id.optThemeDark)
        val light = findViewById<LinearLayout>(R.id.optThemeLight)
        val key = prefs.getString("theme", "system")
        val activeRes = R.drawable.bg_card_active
        val normalRes = R.drawable.bg_card
        sys.setBackgroundResource(if (key == "system") activeRes else normalRes)
        dark.setBackgroundResource(if (key == "dark") activeRes else normalRes)
        light.setBackgroundResource(if (key == "light") activeRes else normalRes)

        val en = findViewById<LinearLayout>(R.id.optLangEn)
        val id = findViewById<LinearLayout>(R.id.optLangId)
        val lang = prefs.getString("lang", "en")
        en.setBackgroundResource(if (lang == "en") activeRes else normalRes)
        id.setBackgroundResource(if (lang == "id") activeRes else normalRes)

        // Progress segments
        segs.forEachIndexed { i, v ->
            v.setBackgroundResource(
                if (i < currentStep) R.drawable.bg_progress_seg_done else R.drawable.bg_progress_seg
            )
        }
        // Nav buttons
        btnNext.setBackgroundResource(R.drawable.bg_btn_primary)
        btnBack.setBackgroundResource(R.drawable.bg_btn_back)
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
        val opt1  = findViewById<TextView>(opt1Id)
        val opt2  = findViewById<TextView>(opt2Id)

        opt1.setText(opt1Res)
        opt2.setText(opt2Res)

        var open = false
        row.setOnClickListener {
            open = !open
            panel.visibility = if (open) View.VISIBLE else View.GONE
            chev.text = if (open) "▴" else "▾"
        }

        fun selectOpt(selected: TextView, resId: Int) {
            lblTv.setText(resId)
            selected.setBackgroundResource(R.drawable.bg_action_opt_selected)
            selected.setTextColor(ContextCompat.getColor(this, R.color.maith_btn_text))
            val other = if (selected == opt1) opt2 else opt1
            other.setBackgroundResource(R.drawable.bg_action_opt)
            other.setTextColor(ContextCompat.getColor(this, R.color.maith_text))
            open = false; panel.visibility = View.GONE; chev.text = "▾"
        }

        opt1.setOnClickListener { selectOpt(opt1, opt1Res) }
        opt2.setOnClickListener { selectOpt(opt2, opt2Res) }
        if (defaultRes == opt1Res) selectOpt(opt1, opt1Res)
        else selectOpt(opt2, opt2Res)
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
