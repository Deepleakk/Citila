package com.maith.assistant

import android.content.Context
import android.content.Intent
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
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class SettingsActivity : AppCompatActivity() {

    private lateinit var prefs: android.content.SharedPreferences
    private var cur = 0
    private lateinit var pages: List<View>
    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Apply theme
        when (getSharedPreferences("maith_prefs", Context.MODE_PRIVATE).getString("theme", "system")) {
            "dark" -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
            "light" -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
            else -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        }
        setContentView(R.layout.activity_settings)
        prefs = getSharedPreferences("maith_prefs", Context.MODE_PRIVATE)

        pages = listOf(
            findViewById(R.id.sp0), findViewById(R.id.sp1),
            findViewById(R.id.sp2), findViewById(R.id.sp3),
            findViewById(R.id.sp4), findViewById(R.id.sp5)
        )
        positionPages(false)

        // Main menu navigation
        findViewById<TextView>(R.id.btnBackMain).setOnClickListener { finish() }
        findViewById<LinearLayout>(R.id.rowAi).setOnClickListener { goTo(1) }
        findViewById<LinearLayout>(R.id.rowAppearance).setOnClickListener { goTo(2) }
        findViewById<LinearLayout>(R.id.rowPersonality).setOnClickListener { goTo(3) }
        findViewById<LinearLayout>(R.id.rowPerms).setOnClickListener { goTo(4) }
        findViewById<LinearLayout>(R.id.rowData).setOnClickListener { goTo(5) }

        for (i in 1..5) {
            findViewById<TextView>(resources.getIdentifier("btnBack$i", "id", packageName))
                .setOnClickListener { goTo(0) }
        }

        setupToggles()
        setupAiPage()
        setupAppearancePage()
        setupPersonalityPage()
        setupPermsPage()
        setupDataPage()
    }

    private fun goTo(page: Int) {
        cur = page
        positionPages(true)
    }

    private fun positionPages(animate: Boolean) {
        val w = resources.displayMetrics.widthPixels.toFloat()
        pages.forEachIndexed { i, p ->
            val target = (i - cur) * w
            if (animate) {
                p.animate().translationX(target).setDuration(350)
                    .setInterpolator(DecelerateInterpolator()).start()
            } else {
                p.translationX = target
            }
        }
    }

    private fun setupToggles() {
        findViewById<Switch>(R.id.swOverlay).isChecked = prefs.getBoolean("toggle_overlay", true)
        findViewById<Switch>(R.id.swWake).isChecked = prefs.getBoolean("toggle_wake", true)
        findViewById<Switch>(R.id.swNotif).isChecked = prefs.getBoolean("toggle_notif", false)
        listOf(R.id.swOverlay to "toggle_overlay", R.id.swWake to "toggle_wake", R.id.swNotif to "toggle_notif")
            .forEach { (id, key) ->
                findViewById<Switch>(id).setOnCheckedChangeListener { _, checked ->
                    prefs.edit().putBoolean(key, checked).apply()
                }
            }
    }

    private fun setupAiPage() {
        val etApi = findViewById<EditText>(R.id.etApiKey)
        etApi.setText(prefs.getString("nvidia_api_key", ""))
        val tvDesc = findViewById<TextView>(R.id.tvModelDesc)
        val selModel = prefs.getString("selected_model", "meta/llama-3.1-70b-instruct")!!
        tvDesc.text = selModel
        findViewById<TextView>(R.id.btnModelSelect).text = "${selModel.substringAfterLast('/')} ▾"

        // Fetch models
        uiScope.launch {
            val models = withContext(Dispatchers.IO) {
                NvidiaNimClient.fetchModels(prefs.getString("nvidia_api_key", "") ?: "")
            }
            val list = if (models.isNotEmpty()) models else listOf(
                "meta/llama-3.1-70b-instruct", "meta/llama-3.1-8b-instruct",
                "mistralai/mixtral-8x22b-instruct-v0.1"
            )
            buildModelMenu(list, selModel)
        }

        findViewById<TextView>(R.id.btnModelSelect).setOnClickListener {
            val menu = findViewById<ScrollView>(R.id.modelSelectMenu)
            menu.visibility = if (menu.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }

        findViewById<Button>(R.id.btnSaveAi).setOnClickListener {
            prefs.edit().putString("nvidia_api_key", etApi.text.toString().trim()).apply()
            Toast.makeText(this, R.string.settings_saved, Toast.LENGTH_SHORT).show()
        }
    }

    private fun buildModelMenu(models: List<String>, selected: String) {
        val list = findViewById<LinearLayout>(R.id.modelSelectList)
        list.removeAllViews()
        val density = resources.displayMetrics.density
        models.forEach { m ->
            val tv = TextView(this).apply {
                text = m
                textSize = 13f
                setPadding((12 * density).toInt(), (10 * density).toInt(),
                    (12 * density).toInt(), (10 * density).toInt())
                setTextColor(ContextCompat.getColor(this@SettingsActivity,
                    if (m == selected) R.color.maith_accent else R.color.maith_text))
                setBackgroundResource(if (m == selected) R.drawable.bg_card_active else android.R.color.transparent)
                setOnClickListener {
                    prefs.edit().putString("selected_model", m).apply()
                    findViewById<TextView>(R.id.tvModelDesc).text = m
                    findViewById<TextView>(R.id.btnModelSelect).text = "${m.substringAfterLast('/')} ▾"
                    findViewById<ScrollView>(R.id.modelSelectMenu).visibility = View.GONE
                    buildModelMenu(models, m)
                }
            }
            list.addView(tv)
        }
    }

    private fun setupAppearancePage() {
        val sys = findViewById<LinearLayout>(R.id.optThemeSys2)
        val light = findViewById<LinearLayout>(R.id.optThemeLight2)
        val dark = findViewById<LinearLayout>(R.id.optThemeDark2)
        val en = findViewById<LinearLayout>(R.id.optLangEn2)
        val id = findViewById<LinearLayout>(R.id.optLangId2)

        fun refreshThemeSel() {
            val t = prefs.getString("theme", "system")
            sys.setBackgroundResource(if (t == "system") R.drawable.bg_card_active else R.drawable.bg_card)
            light.setBackgroundResource(if (t == "light") R.drawable.bg_card_active else R.drawable.bg_card)
            dark.setBackgroundResource(if (t == "dark") R.drawable.bg_card_active else R.drawable.bg_card)
        }
        fun refreshLangSel() {
            val l = prefs.getString("lang", "en")
            en.setBackgroundResource(if (l == "en") R.drawable.bg_card_active else R.drawable.bg_card)
            id.setBackgroundResource(if (l == "id") R.drawable.bg_card_active else R.drawable.bg_card)
        }
        refreshThemeSel(); refreshLangSel()

        fun pickTheme(v: String, mode: Int) {
            prefs.edit().putString("theme", v).commit()
            AppCompatDelegate.setDefaultNightMode(mode)
            refreshThemeSel()
        }
        sys.setOnClickListener { pickTheme("system", AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM) }
        light.setOnClickListener { pickTheme("light", AppCompatDelegate.MODE_NIGHT_NO) }
        dark.setOnClickListener { pickTheme("dark", AppCompatDelegate.MODE_NIGHT_YES) }

        en.setOnClickListener { prefs.edit().putString("lang", "en").commit(); refreshLangSel(); recreate() }
        id.setOnClickListener { prefs.edit().putString("lang", "id").commit(); refreshLangSel(); recreate() }
    }

    private fun setupPersonalityPage() {
        findViewById<EditText>(R.id.etSetUserName).setText(prefs.getString("user_name", ""))
        findViewById<EditText>(R.id.etSetUserBirthday).setText(prefs.getString("user_birthday", ""))

        val editor = findViewById<EditText>(R.id.etPersonaEditor)
        val active = prefs.getString("active_persona", "default")!!
        loadPersonaIntoEditor(active, editor)

        // Persona list
        val list = findViewById<LinearLayout>(R.id.personaList)
        refreshPersonaList(list, active)

        findViewById<Button>(R.id.btnNewPersona).setOnClickListener {
            val name = EditText(this)
            AlertDialog.Builder(this)
                .setTitle("New persona")
                .setView(name)
                .setPositiveButton("Create") { _, _ ->
                    val n = name.text.toString().trim().lowercase().replace(" ", "_")
                    if (n.isNotBlank()) {
                        val dir = File(filesDir, "personas")
                        dir.mkdirs()
                        File(dir, "$n.md").writeText(
                            "---\nname: $n\n---\n\n## Biodata\n\n## User Biodata\nname: ${prefs.getString("user_name", "")}\nbirthday: ${prefs.getString("user_birthday", "")}\n\n## Instruction\n\n## Tools\n"
                        )
                        prefs.edit().putString("active_persona", n).apply()
                        refreshPersonaList(list, n)
                        loadPersonaIntoEditor(n, editor)
                    }
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }

        findViewById<Button>(R.id.btnSavePersona).setOnClickListener {
            // Save user info
            prefs.edit()
                .putString("user_name", findViewById<EditText>(R.id.etSetUserName).text.toString().trim())
                .putString("user_birthday", findViewById<EditText>(R.id.etSetUserBirthday).text.toString().trim())
                .apply()
            // Save persona text
            val active2 = prefs.getString("active_persona", "default")!!
            val dir = File(filesDir, "personas")
            dir.mkdirs()
            if (active2 == "default") {
                // default can't be overwritten in assets; save as override in filesDir
                File(dir, "default_override.md").writeText(editor.text.toString())
            } else {
                File(dir, "$active2.md").writeText(editor.text.toString())
            }
            Toast.makeText(this, R.string.settings_saved, Toast.LENGTH_SHORT).show()
        }
    }

    private fun refreshPersonaList(list: LinearLayout, active: String) {
        list.removeAllViews()
        val density = resources.displayMetrics.density
        // default first
        val personas = mutableListOf("default")
        File(filesDir, "personas").listFiles()?.forEach { f ->
            if (f.name.endsWith(".md") && f.name != "default_override.md")
                personas.add(f.name.removeSuffix(".md"))
        }
        personas.forEach { p ->
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding((15 * density).toInt(), (14 * density).toInt(),
                    (15 * density).toInt(), (14 * density).toInt())
                setBackgroundResource(if (p == active) R.drawable.bg_card_active else R.drawable.bg_card)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { if (p != "default") bottomMargin = (10 * density).toInt() }
            }
            val nm = TextView(this).apply {
                text = if (p == "default") "Maith" else p
                textSize = 14.5f
                setTextColor(ContextCompat.getColor(this@SettingsActivity, R.color.maith_text))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            item.addView(nm)
            if (p == "default") {
                val badge = TextView(this).apply {
                    text = "DEFAULT"
                    textSize = 10.5f
                    setPadding((9 * density).toInt(), (3 * density).toInt(), (9 * density).toInt(), (3 * density).toInt())
                    setBackgroundResource(R.drawable.bg_pill_btn)
                    setTextColor(ContextCompat.getColor(this@SettingsActivity, R.color.maith_on_accent))
                }
                item.addView(badge)
            }
            item.setOnClickListener {
                prefs.edit().putString("active_persona", p).apply()
                refreshPersonaList(list, p)
                loadPersonaIntoEditor(p, findViewById(R.id.etPersonaEditor))
            }
            list.addView(item)
        }
    }

    private fun loadPersonaIntoEditor(name: String, editor: EditText) {
        val text = if (name == "default") {
            File(filesDir, "personas/default_override.md").takeIf { it.exists() }?.readText()
                ?: try { assets.open("persona/default.md").bufferedReader().readText() }
                catch (e: Exception) { "" }
        } else {
            File(filesDir, "personas/$name.md").takeIf { it.exists() }?.readText() ?: ""
        }
        editor.setText(text)
    }

    private fun setupPermsPage() {
        val container = findViewById<LinearLayout>(R.id.permsListSettings)
        val perms = listOf(
            Triple("Display over apps", "Allowed", Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))),
            Triple("Accessibility", "Allowed", Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)),
            Triple("Notifications", "Not allowed", Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)),
            Triple("Microphone", "Allowed", null),
            Triple("Files", "/sdcard/maith", Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName")))
        )
        val density = resources.displayMetrics.density
        perms.forEachIndexed { i, (name, desc, intent) ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding((15 * density).toInt(), (14 * density).toInt(),
                    (15 * density).toInt(), (14 * density).toInt())
                setBackgroundResource(R.drawable.bg_card)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { if (i > 0) topMargin = (10 * density).toInt() }
            }
            val txt = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            txt.addView(TextView(this).apply {
                text = name; textSize = 14.5f; setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(ContextCompat.getColor(this@SettingsActivity, R.color.maith_text))
            })
            txt.addView(TextView(this).apply {
                text = desc; textSize = 12.5f
                setTextColor(ContextCompat.getColor(this@SettingsActivity, R.color.maith_muted))
            })
            card.addView(txt)
            val openBtn = Button(this).apply {
                text = "Open"
                isAllCaps = false
                setBackgroundResource(R.drawable.bg_card)
                backgroundTintList = null
                setTextColor(ContextCompat.getColor(this@SettingsActivity, R.color.maith_text))
                setPadding((16 * density).toInt(), (8 * density).toInt(), (16 * density).toInt(), (8 * density).toInt())
                setOnClickListener { intent?.let { startActivity(it) } }
            }
            card.addView(openBtn)
            container.addView(card)
        }
    }

    private fun setupDataPage() {
        findViewById<Button>(R.id.btnReset).setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Reset everything?")
                .setMessage("This re-runs first-time setup and deletes chat history & custom personas.")
                .setPositiveButton("Reset") { _, _ ->
                    prefs.edit().clear().apply()
                    File(filesDir, "personas").deleteRecursively()
                    val intent = Intent(this, SetupActivity::class.java)
                    intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    startActivity(intent)
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        uiScope.cancel()
    }
}
