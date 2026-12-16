package com.example.schedulewidget

import android.content.Context

object ScheduleStorage {
    private const val PREFS = "schedule_prefs"
    private const val KEY = "schedule_json"
    private const val KEY_HOLIDAY = "holiday_date"
    private const val KEY_HOLIDAY_TRIED = "holiday_tried"
    private const val KEY_BG_TYPE = "widget_bg_type"
    private const val KEY_BG_VALUE = "widget_bg_value"

    fun saveRaw(context: Context, json: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, json).apply()
    }

    fun loadRaw(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "{}") ?: "{}"

    fun getHoliday(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_HOLIDAY, null)

    fun setHoliday(context: Context, date: String?) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_HOLIDAY, date).apply()
    }

    fun wasHolidayTried(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_HOLIDAY_TRIED, false)

    fun setHolidayTried(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_HOLIDAY_TRIED, true).apply()
    }

    fun setBgPreset(context: Context, index: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_BG_TYPE, "preset").putString(KEY_BG_VALUE, index.toString()).apply()
    }

    fun setBgCustom(context: Context, path: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_BG_TYPE, "custom").putString(KEY_BG_VALUE, path).apply()
    }

    fun getBgType(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_BG_TYPE, "preset") ?: "preset"

    fun getBgValue(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_BG_VALUE, "0") ?: "0"
}
