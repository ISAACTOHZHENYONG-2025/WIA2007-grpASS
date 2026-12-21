package my.edu.um.rainready.ai

import android.content.Context

class AiCheckSettings(context: Context) {
    private val prefs = context.getSharedPreferences("ai_check", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = prefs.getBoolean("enabled", false)
        set(value) { prefs.edit().putBoolean("enabled", value).apply() }
}