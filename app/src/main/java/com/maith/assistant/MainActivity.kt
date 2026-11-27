package com.maith.assistant

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("maith_prefs", Context.MODE_PRIVATE)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
        }

        val apiKeyInput = EditText(this).apply {
            hint = "NVIDIA NIM API Key (nvapi-...)"
            setText(prefs.getString("nvidia_api_key", ""))
        }

        val saveBtn = Button(this).apply {
            text = "Simpan API Key"
            setOnClickListener {
                prefs.edit().putString("nvidia_api_key", apiKeyInput.text.toString().trim()).apply()
                Toast.makeText(this@MainActivity, "API Key disimpan", Toast.LENGTH_SHORT).show()
            }
        }

        val overlayPermBtn = Button(this).apply {
            text = "1. Izin Overlay (Display Over Apps)"
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:$packageName")
                        )
                    )
                } else {
                    Toast.makeText(this@MainActivity, "Overlay sudah aktif", Toast.LENGTH_SHORT).show()
                }
            }
        }

        val micPermBtn = Button(this).apply {
            text = "2. Izin Microphone"
            setOnClickListener {
                if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO)
                    != PackageManager.PERMISSION_GRANTED
                ) {
                    ActivityCompat.requestPermissions(
                        this@MainActivity,
                        arrayOf(Manifest.permission.RECORD_AUDIO),
                        200
                    )
                } else {
                    Toast.makeText(this@MainActivity, "Microphone sudah aktif", Toast.LENGTH_SHORT).show()
                }
            }
        }

        val accPermBtn = Button(this).apply {
            text = "3. Izin Accessibility (Screenshot & Open App)"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }

        val notifPermBtn = Button(this).apply {
            text = "4. Izin Notification Listener"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
        }

        val startOverlayBtn = Button(this).apply {
            text = "Jalankan Maith Overlay"
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    Toast.makeText(this@MainActivity, "Aktifkan izin Overlay dulu", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val intent = Intent(this@MainActivity, OverlayService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(intent)
                } else {
                    startService(intent)
                }
            }
        }

        val stopOverlayBtn = Button(this).apply {
            text = "Matikan Maith Overlay"
            setOnClickListener {
                stopService(Intent(this@MainActivity, OverlayService::class.java))
            }
        }

        listOf(
            apiKeyInput,
            saveBtn,
            overlayPermBtn,
            micPermBtn,
            accPermBtn,
            notifPermBtn,
            startOverlayBtn,
            stopOverlayBtn
        ).forEach { layout.addView(it) }

        setContentView(layout)
    }
}
