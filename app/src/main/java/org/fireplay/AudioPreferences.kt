package org.fireplay

import android.content.Context

object AudioPreferences {
    private const val PREFS = "powercast_audio"
    val labels = arrayOf("Balanced", "Low latency", "Resilient")
    fun profile(context: Context): Int = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getInt("profile", 0).coerceIn(0, labels.size - 1)

    fun setProfile(context: Context, profile: Int) {
        val choice = profile.coerceIn(0, labels.size - 1)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("profile", choice).apply()
        MainActivity.nativeSetAudioProfile(choice)
    }
}
