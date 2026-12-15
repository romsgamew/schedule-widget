package com.example.schedulewidget

import android.content.Context

object ScheduleStorage {
    private const val PREFS = "schedule_prefs"
    private const val KEY = "schedule_json"

    fun saveRaw(context: Context, json: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, json).apply()
    }

    fun loadRaw(context: Context): String {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, "{}") ?: "{}"
    }
}
