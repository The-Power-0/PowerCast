package org.fireplay

import android.content.Context

object AudioPreferences {
    private const val PREFS = "powercast_audio"
    val labels = arrayOf("Balanced", "Low latency", "Resilient")
    fun profile(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        // One-time upgrade to playback-first defaults, including existing TVs.
        if (!prefs.getBoolean("stability_defaults_v2", false)) {
            prefs.edit().putInt("profile", 2).putBoolean("stability_defaults_v2", true).apply()
        }
        return prefs.getInt("profile", 2).coerceIn(0, labels.size - 1)
    }

    fun setProfile(context: Context, profile: Int) {
        val choice = profile.coerceIn(0, labels.size - 1)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("profile", choice).putBoolean("stability_defaults_v2", true).apply()
        MainActivity.nativeSetAudioProfile(choice)
    }
    val spatialLabels = arrayOf("Original stereo", "Natural", "Music", "Concert", "Cinema")
    val spatialStrengths = intArrayOf(50, 100, 150)
    fun spatialMode(context: Context): Int = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getInt("spatial_mode", 0).coerceIn(0, spatialLabels.lastIndex)

    fun spatialStrength(context: Context): Int = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getInt("spatial_strength", 100).let { if (it in spatialStrengths) it else 100 }

    fun applySpatial(context: Context) =
        MainActivity.nativeSetSpatial(spatialMode(context), spatialStrength(context))

    fun setSpatial(context: Context, mode: Int, strength: Int) {
        val m = mode.coerceIn(0, spatialLabels.lastIndex)
        val s = if (strength in spatialStrengths) strength else 100
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt("spatial_mode", m).putInt("spatial_strength", s).apply()
        MainActivity.nativeSetSpatial(m, s)
    }
}

