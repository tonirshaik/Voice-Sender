package com.piyal.voicesender

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

class VoiceService : Service() {

    companion object {
        const val ACTION_STOP = "com.piyal.voicesender.STOP"
        private const val CHANNEL = "voice"
        private val CANCEL_WORDS = setOf("ডিলিট", "delete")
        private val VOICE_ON = setOf("চালু", "চালুকরো", "শুরু", "ভয়েসঅন", "ভয়েজঅন", "ভয়সঅন", "ভইসঅন", "ভয়েসon", "voiceon")
        private val VOICE_OFF = setOf("বন্ধ", "বন্ধকরো", "থামো", "চুপ", "ভয়েসঅফ", "ভয়েজঅফ", "ভয়সঅফ", "ভইসঅফ", "ভয়েসoff", "voiceoff")

        @Volatile
        var isRunning = false

        @Volatile
        var paused = false

        @Volatile
        var voiceOff = false

        @Volatile
        var instance: VoiceService? = null
        var onHeard: ((String) -> Unit)? = null
    }

    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var buffer = ""
    private var lastPartial = ""

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!isRunning) {
            isRunning = true
            paused = false
            voiceOff = false
            instance = this
            startForegroundCompat()
            acquireWake()
            createRecognizer()
            listen()
        }
        return START_NOT_STICKY
    }

    private fun startForegroundCompat() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Voice Sender", NotificationManager.IMPORTANCE_LOW)
        )
        val stopPi = PendingIntent.getService(
            this, 0,
            Intent(this, VoiceService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(this, CHANNEL)
            .setContentTitle("ভয়েস সেন্ডার চলছে")
            .setContentText("ট্যাপ করলে বন্ধ হবে")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(stopPi)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(1, n)
        }
    }

    @Suppress("DEPRECATION")
    private fun acquireWake() {
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(
            PowerManager.SCREEN_DIM_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
            "voicesender:wl"
        ).also { it.acquire() }
    }

    private fun createRecognizer() {
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this).also {
            it.setRecognitionListener(listener)
        }
    }

    private fun listen() {
        if (!isRunning || paused) return
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "bn-BD")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
        }
        try {
            recognizer?.startListening(i)
        } catch (e: Exception) {
            createRecognizer()
            restart(1000)
        }
    }

    private fun restart(delayMs: Long) {
        handler.postDelayed({ if (isRunning && !paused) listen() }, delayMs)
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
            if (!text.isNullOrBlank()) handlePartial(text)
        }
        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onResults(results: Bundle?) {
            val text = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
            if (!text.isNullOrBlank()) handleText(text)
            restart(250)
        }

        override fun onError(error: Int) {
            when (error) {
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> stopSelf()
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                    recognizer?.cancel()
                    restart(1000)
                }
                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                SpeechRecognizer.ERROR_SERVER -> restart(2000)
                else -> restart(400)
            }
        }
    }

    /** বক্সের আসল লেখার সাথে মিলিয়ে নেয়: হাতে সেন্ড/মুছলে জমানো লেখা পরিষ্কার হয়। */
    private fun syncBuffer(svc: SendAccessibilityService) {
        val cur = svc.currentInputText()?.trim() ?: return
        if (cur.isEmpty()) {
            buffer = ""
        } else if (!svc.isOurText(cur)) {
            buffer = cur
        }
    }

    private fun handlePartial(raw: String) {
        if (voiceOff || paused) return
        val svc = SendAccessibilityService.instance ?: return
        if (!svc.isTargetInForeground()) return
        syncBuffer(svc)
        var t = raw.trim().trimEnd('.', '।', '!', '?', ',', ' ')
        if (t.isEmpty()) return
        val norm = t.lowercase().replace(" ", "")
        if (norm in VOICE_ON || norm in VOICE_OFF || norm in CANCEL_WORDS) return
        val hit = Prefs.triggers(this).firstOrNull { t.endsWith(it, ignoreCase = true) }
        if (hit != null) t = t.dropLast(hit.length).trim()
        if (t.isEmpty()) return
        val shown = "$buffer $t".trim()
        if (shown == lastPartial) return
        lastPartial = shown
        svc.typeAndSend(shown, false)
    }

    fun setPausedState(p: Boolean) {
        if (!isRunning) return
        paused = p
        voiceOff = false
        if (p) {
            handler.removeCallbacksAndMessages(null)
            recognizer?.cancel()
            buffer = ""
        } else {
            createRecognizer()
            listen()
        }
    }

    private fun handleText(raw: String) {
        onHeard?.invoke(raw)
        val svc = SendAccessibilityService.instance ?: return
        if (!svc.isTargetInForeground()) {
            buffer = ""
            lastPartial = ""
            return
        }
        syncBuffer(svc)
        lastPartial = ""
        val t = raw.trim()
        val clean = t.trimEnd('.', '।', '!', '?', ',', ' ')
        val norm = clean.lowercase().replace(" ", "")
        if (norm in VOICE_ON) {
            voiceOff = false
            svc.typeAndSend(buffer, false)
            return
        }
        if (voiceOff) return
        if (norm in VOICE_OFF) {
            voiceOff = true
            buffer = ""
            svc.typeAndSend("", false)
            return
        }

        if (clean.lowercase() in CANCEL_WORDS) {
            buffer = ""
            svc.typeAndSend("", false)
            return
        }

        if (Prefs.sendAll(this)) {
            svc.typeAndSend(t, true)
            return
        }

        val hit = Prefs.triggers(this).firstOrNull { clean.endsWith(it, ignoreCase = true) }
        if (hit != null) {
            val body = clean.dropLast(hit.length).trim()
            val full = "$buffer $body".trim()
            buffer = ""
            if (full.isNotEmpty()) svc.typeAndSend(full, true)
        } else {
            buffer = "$buffer $t".trim()
            svc.typeAndSend(buffer, false)
        }
    }

    override fun onDestroy() {
        isRunning = false
        paused = false
        voiceOff = false
        instance = null
        handler.removeCallbacksAndMessages(null)
        recognizer?.destroy()
        recognizer = null
        wakeLock?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }
}
