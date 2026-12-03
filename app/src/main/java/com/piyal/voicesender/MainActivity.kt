package com.piyal.voicesender

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var tvLive: TextView
    private lateinit var vDot: View
    private lateinit var tvHeroTitle: TextView
    private lateinit var tvHeroSub: TextView
    private lateinit var llWave: LinearLayout
    private lateinit var tvChipMic: TextView
    private lateinit var tvChipAcc: TextView
    private lateinit var tvHeard: TextView
    private lateinit var ivStep1: ImageView
    private lateinit var ivStep3: ImageView
    private lateinit var swAll: Switch
    private lateinit var etTrigger: EditText

    private val handler = Handler(Looper.getMainLooper())
    private var ticks = 0
    private val waveTick = object : Runnable {
        override fun run() {
            val on = VoiceService.isRunning && !VoiceService.paused && !VoiceService.voiceOff
            for (i in 0 until llWave.childCount) {
                val s = if (on) 0.3f + Math.random().toFloat() * 0.9f else 1f
                llWave.getChildAt(i).animate().scaleY(s).setDuration(140).start()
            }
            ticks++
            if (ticks % 6 == 0) refreshStatus()
            handler.postDelayed(this, 160)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        window.statusBarColor = Color.parseColor("#070B14")
        window.navigationBarColor = Color.parseColor("#070B14")

        tvLive = findViewById(R.id.tvLive)
        vDot = findViewById(R.id.vDot)
        tvHeroTitle = findViewById(R.id.tvHeroTitle)
        tvHeroSub = findViewById(R.id.tvHeroSub)
        llWave = findViewById(R.id.llWave)
        tvChipMic = findViewById(R.id.tvChipMic)
        tvChipAcc = findViewById(R.id.tvChipAcc)
        tvHeard = findViewById(R.id.tvHeard)
        ivStep1 = findViewById(R.id.ivStep1)
        ivStep3 = findViewById(R.id.ivStep3)
        swAll = findViewById(R.id.swAll)
        etTrigger = findViewById(R.id.etTrigger)

        swAll.isChecked = Prefs.sendAll(this)
        etTrigger.setText(Prefs.triggerRaw(this))

        findViewById<View>(R.id.btnMic).setOnClickListener {
            val perms = mutableListOf(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= 33) perms.add(Manifest.permission.POST_NOTIFICATIONS)
            requestPermissions(perms.toTypedArray(), 1)
        }

        findViewById<View>(R.id.btnAppInfo).setOnClickListener {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
            )
        }

        findViewById<View>(R.id.btnAcc).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        findViewById<Button>(R.id.btnSave).setOnClickListener {
            Prefs.setSendAll(this, swAll.isChecked)
            Prefs.setTrigger(this, etTrigger.text.toString())
            Toast.makeText(this, "সেভ হয়েছে", Toast.LENGTH_SHORT).show()
        }

        findViewById<View>(R.id.flHero).setOnClickListener {
            if (VoiceService.isRunning) {
                startService(Intent(this, VoiceService::class.java).setAction(VoiceService.ACTION_STOP))
            } else {
                startListening()
            }
            refreshStatus()
        }
    }

    private fun startListening() {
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
    }

    override fun onResume() {
        super.onResume()
        VoiceService.onHeard = { text -> runOnUiThread { tvHeard.text = text } }
        refreshStatus()
        handler.removeCallbacks(waveTick)
        handler.post(waveTick)
    }

    override fun onPause() {
        super.onPause()
        VoiceService.onHeard = null
        handler.removeCallbacks(waveTick)
    }

    private fun refreshStatus() {
        val mic = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val acc = SendAccessibilityService.instance != null
        val run = VoiceService.isRunning

        tvChipMic.text = if (mic) "মাইক চালু" else "মাইক পারমিশন নেই"
        tvChipMic.setBackgroundResource(if (mic) R.drawable.bg_chip_ok else R.drawable.bg_chip_bad)
        tvChipMic.setTextColor(Color.parseColor(if (mic) "#4ADE80" else "#FCA5A5"))

        tvChipAcc.text = if (acc) "Accessibility চালু" else "Accessibility বন্ধ"
        tvChipAcc.setBackgroundResource(if (acc) R.drawable.bg_chip_ok else R.drawable.bg_chip_bad)
        tvChipAcc.setTextColor(Color.parseColor(if (acc) "#4ADE80" else "#FCA5A5"))

        tvLive.text = if (run) "লাইভ" else "অফলাইন"
        tvLive.setTextColor(Color.parseColor(if (run) "#4ADE80" else "#94A3B8"))
        vDot.backgroundTintList = ColorStateList.valueOf(Color.parseColor(if (run) "#4ADE80" else "#64748B"))

        tvHeroTitle.text = if (run) "শুনছি… বন্ধ করতে চাপুন" else "শুরু করতে চাপুন"
        tvHeroSub.text = if (run) "ট্যাপ করলে বন্ধ হবে" else "ট্যাপ করলে শোনা শুরু হবে"

        ivStep1.setImageResource(if (mic) R.drawable.ic_check else R.drawable.ic_circle)
        ivStep3.setImageResource(if (acc) R.drawable.ic_check else R.drawable.ic_circle)
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, perms, results)
        refreshStatus()
    }
}
