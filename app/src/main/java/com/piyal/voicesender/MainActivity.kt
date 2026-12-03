package com.piyal.voicesender

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var tvStatus: TextView
    private lateinit var tvHeard: TextView
    private lateinit var swAll: Switch
    private lateinit var etTrigger: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        window.statusBarColor = android.graphics.Color.parseColor("#0F172A")
        window.navigationBarColor = android.graphics.Color.parseColor("#0F172A")

        tvStatus = findViewById(R.id.tvStatus)
        tvHeard = findViewById(R.id.tvHeard)
        swAll = findViewById(R.id.swAll)
        etTrigger = findViewById(R.id.etTrigger)

        swAll.isChecked = Prefs.sendAll(this)
        etTrigger.setText(Prefs.triggerRaw(this))

        findViewById<Button>(R.id.btnMic).setOnClickListener {
            val perms = mutableListOf(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= 33) perms.add(Manifest.permission.POST_NOTIFICATIONS)
            requestPermissions(perms.toTypedArray(), 1)
        }

        findViewById<Button>(R.id.btnAppInfo).setOnClickListener {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
            )
        }

        findViewById<Button>(R.id.btnAcc).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        findViewById<Button>(R.id.btnSave).setOnClickListener {
            Prefs.setSendAll(this, swAll.isChecked)
            Prefs.setTrigger(this, etTrigger.text.toString())
            Toast.makeText(this, "সেভ হয়েছে", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btnStart).setOnClickListener {
            Prefs.setSendAll(this, swAll.isChecked)
            Prefs.setTrigger(this, etTrigger.text.toString())
            when {
                checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED ->
                    Toast.makeText(this, "আগে মাইক্রোফোন পারমিশন দিন", Toast.LENGTH_LONG).show()
                SendAccessibilityService.instance == null ->
                    Toast.makeText(this, "আগে Accessibility সার্ভিস চালু করুন", Toast.LENGTH_LONG).show()
                else -> {
                    startForegroundService(Intent(this, VoiceService::class.java))
                    Toast.makeText(this, "শোনা শুরু হয়েছে। এখন Messenger খুলুন।", Toast.LENGTH_LONG).show()
                }
            }
            refreshStatus()
        }

        findViewById<Button>(R.id.btnStop).setOnClickListener {
            startService(Intent(this, VoiceService::class.java).setAction(VoiceService.ACTION_STOP))
            refreshStatus()
        }
    }

    override fun onResume() {
        super.onResume()
        VoiceService.onHeard = { text -> runOnUiThread { tvHeard.text = "সর্বশেষ শোনা কথা: $text" } }
        refreshStatus()
    }

    override fun onPause() {
        super.onPause()
        VoiceService.onHeard = null
    }

    private fun refreshStatus() {
        val mic = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val acc = SendAccessibilityService.instance != null
        val run = VoiceService.isRunning
        tvStatus.text = "মাইক পারমিশন: ${if (mic) "✅" else "❌"}\n" +
                "Accessibility সার্ভিস: ${if (acc) "✅ চালু" else "❌ বন্ধ"}\n" +
                "ভয়েস সার্ভিস: ${if (run) "✅ চলছে" else "⏹ বন্ধ"}"
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, perms, results)
        refreshStatus()
    }
}
