package com.piyal.voicesender

import android.content.Context

object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("voicesender", Context.MODE_PRIVATE)

    fun sendAll(c: Context): Boolean = sp(c).getBoolean("sendAll", false)
    fun setSendAll(c: Context, v: Boolean) = sp(c).edit().putBoolean("sendAll", v).apply()

    fun triggerRaw(c: Context): String = sp(c).getString("trigger", "পাঠাও,সেন্ড,send") ?: ""
    fun setTrigger(c: Context, v: String) = sp(c).edit().putString("trigger", v).apply()

    fun triggers(c: Context): List<String> =
        triggerRaw(c).split(",").map { it.trim() }.filter { it.isNotEmpty() }
}
