package com.example.schedulewidget

import android.content.Context
import android.net.ConnectivityManager
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

object HolidayFetcher {
    private const val URL_STR = "" // свой JSON: {"holidayDate":"2026-01-10"}
    private val executor = Executors.newSingleThreadExecutor()

    fun fetchOnce(context: Context) {
        if (URL_STR.isBlank()) {
            ScheduleStorage.setHolidayTried(context)
            return
        }
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        @Suppress("DEPRECATION")
        val hasNet = cm?.activeNetworkInfo?.isConnected == true
        if (!hasNet) return

        executor.execute {
            try {
                val conn = URL(URL_STR).openConnection() as HttpURLConnection
                conn.connectTimeout = 5000
                conn.readTimeout = 5000
                if (conn.responseCode == 200) {
                    val body = conn.inputStream.bufferedReader().readText()
                    val date = JSONObject(body).optString("holidayDate", "").trim()
                    if (date.isNotEmpty()) ScheduleStorage.setHoliday(context, date)
                }
            } catch (_: Exception) {
            } finally {
                ScheduleStorage.setHolidayTried(context)
                Handler(Looper.getMainLooper()).post { ScheduleWidgetProvider.updateAll(context) }
            }
        }
    }
}
