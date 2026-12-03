package com.piyal.voicesender

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class SendAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: SendAccessibilityService? = null

        private val TARGET_APPS = setOf("com.facebook.orca", "com.facebook.mlite", "com.facebook.katana")

        // Send বাটনের নাম (ছোট হাতের অক্ষরে)। Messenger আপডেটে নাম বদলালে এখানে যোগ করুন।
        private val SEND_LABELS = setOf("send", "পাঠান", "পাঠাও", "সেন্ড")
    }

    private val handler = Handler(Looper.getMainLooper())

    private var overlay: MicOverlay? = null
    private var misses = 0
    private val overlayPoll = object : Runnable {
        override fun run() {
            val o = overlay ?: return
            val pkg = rootInActiveWindow?.packageName?.toString()
            if (pkg != null && pkg in TARGET_APPS) {
                misses = 0
                o.refresh()
                o.show()
            } else {
                misses++
                if (misses >= 3) o.hide()
            }
            handler.postDelayed(this, 500)
        }
    }

    override fun onServiceConnected() {
        instance = this
        overlay = MicOverlay(this)
        handler.removeCallbacks(overlayPoll)
        handler.post(overlayPoll)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        handler.removeCallbacks(overlayPoll)
        overlay?.hide()
        overlay = null
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    /** এখন Messenger সামনে খোলা আছে কি না। */
    fun isTargetInForeground(): Boolean {
        val pkg = rootInActiveWindow?.packageName?.toString()
        return pkg != null && pkg in TARGET_APPS
    }

    /** টেক্সট মেসেজ বক্সে বসায়; send = true হলে Send বাটনে ক্লিক করে। */
    fun typeAndSend(text: String, send: Boolean) {
        handler.post { attempt(text, send, 0) }
    }

    private fun attempt(text: String, send: Boolean, tries: Int) {
        val root = rootInActiveWindow
        val pkg = root?.packageName?.toString()
        val input = if (root != null && pkg in TARGET_APPS) findInput(root) else null

        if (input == null) {
            if (tries < 3) handler.postDelayed({ attempt(text, send, tries + 1) }, 400)
            return
        }

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        input.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)

        if (send && text.isNotEmpty()) {
            handler.postDelayed({ clickSend(0) }, 500)
        }
    }

    private fun findInput(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val editable = ArrayList<AccessibilityNodeInfo>()
        fun walk(n: AccessibilityNodeInfo) {
            if (n.isEditable) editable.add(n)
            for (i in 0 until n.childCount) {
                n.getChild(i)?.let { walk(it) }
            }
        }
        walk(root)
        return editable.firstOrNull { it.isFocused } ?: editable.lastOrNull()
    }

    private fun clickSend(tries: Int) {
        val root = rootInActiveWindow
        val btn = if (root != null) findSend(root) else null

        if (btn == null) {
            if (tries < 5) handler.postDelayed({ clickSend(tries + 1) }, 300)
            return
        }

        var node: AccessibilityNodeInfo? = btn
        while (node != null) {
            if (node.isClickable) {
                node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                return
            }
            node = node.parent
        }
    }

    private fun findSend(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var found: AccessibilityNodeInfo? = null
        fun walk(n: AccessibilityNodeInfo) {
            if (found != null) return
            val label = (n.contentDescription ?: n.text)?.toString()?.trim()?.lowercase()
            if (label != null && label in SEND_LABELS && n.isEnabled) {
                found = n
                return
            }
            for (i in 0 until n.childCount) {
                n.getChild(i)?.let { walk(it) }
            }
        }
        walk(root)
        return found
    }
}
