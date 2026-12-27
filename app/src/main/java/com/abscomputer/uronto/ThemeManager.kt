package com.abscomputer.uronto

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate

/** Design v4: Style A dark + Style B light, owner chose both with switcher. */
object ThemeManager {
    const val SYSTEM = "system"
    const val DARK = "dark"
    const val LIGHT = "light"
    private const val PREFS = "uronto_ui"
    private const val KEY = "theme_mode"

    fun mode(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, SYSTEM) ?: SYSTEM

    fun apply(context: Context) {
        AppCompatDelegate.setDefaultNightMode(
            when (mode(context)) {
                DARK -> AppCompatDelegate.MODE_NIGHT_YES
                LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
                else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
        )
    }

    fun set(context: Context, mode: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, mode).apply()
        apply(context)
    }
}
