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
    val spatialLabels = arrayOf("Stereo", "Pro Logic Surround", "Pro Logic Party")
    val spatialStrengths = intArrayOf(50, 100, 150)
    // Existing enhanced modes migrate to Surround. Keep the original stereo
    // default; Party and Bass Boost always require an explicit selection.
    private val nativeSpatialModes = intArrayOf(0, 2, 5)
    fun spatialMode(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.contains("matrix_profile")) {
            val migrated = if (prefs.getInt("spatial_mode", 0) in 1..4) 1 else 0
            prefs.edit().putInt("matrix_profile", migrated).apply()
        }
        return prefs.getInt("matrix_profile", 0).coerceIn(0, spatialLabels.lastIndex)
    }

    fun spatialStrength(context: Context): Int = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getInt("spatial_strength", 100).let { if (it in spatialStrengths) it else 100 }

    val bassLabels = arrayOf("Flat", "Bass Boost", "Bass Reduction")
    fun bassMode(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.contains("bass_mode")) {
            val migrated = if (prefs.getBoolean("bass_boost", false)) 1 else 0
            prefs.edit().putInt("bass_mode", migrated).apply()
        }
        return prefs.getInt("bass_mode", 0).coerceIn(0, bassLabels.lastIndex)
    }

    fun applySpatial(context: Context) =
        MainActivity.nativeSetSpatial(nativeSpatialModes[spatialMode(context)], spatialStrength(context), bassMode(context))

    fun setSpatial(context: Context, mode: Int, strength: Int) {
        val m = mode.coerceIn(0, spatialLabels.lastIndex)
        val s = if (strength in spatialStrengths) strength else 100
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt("matrix_profile", m).putInt("spatial_strength", s).apply()
        applySpatial(context)
    }

    fun setBassMode(context: Context, mode: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt("bass_mode", mode.coerceIn(0, bassLabels.lastIndex)).apply()
        applySpatial(context)
    }
}
