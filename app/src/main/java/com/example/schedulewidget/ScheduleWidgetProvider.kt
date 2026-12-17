package com.example.schedulewidget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class ScheduleWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) updateWidget(context, mgr, id)
        WidgetUpdateReceiver.scheduleNext(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        mgr: AppWidgetManager,
        widgetId: Int,
        newOptions: Bundle
    ) {
        updateWidget(context, mgr, widgetId)
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetUpdateReceiver.scheduleNext(context)
    }

    companion object {
        private val DAYS = listOf("Понедельник","Вторник","Среда","Четверг","Пятница","Суббота")
        private val DAYS_SHORT = listOf("ПН","ВТ","СР","ЧТ","ПТ","СБ","ВС")
        private const val MAX_LESSONS = 8
        private val ROW_IDS = intArrayOf(
            R.id.wLes1, R.id.wLes2, R.id.wLes3, R.id.wLes4,
            R.id.wLes5, R.id.wLes6, R.id.wLes7, R.id.wLes8
        )

        fun updateAll(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, ScheduleWidgetProvider::class.java))
            for (id in ids) updateWidget(context, mgr, id)
        }

        fun updateWidget(context: Context, mgr: AppWidgetManager, widgetId: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_layout)
            val data = try { JSONObject(ScheduleStorage.loadRaw(context)) } catch (e: Exception) { JSONObject() }

            // ---- Фон ----
            val bgType = ScheduleStorage.getBgType(context)
            val bgVal = ScheduleStorage.getBgValue(context)
            if (bgType == "custom") {
                try {
                    val file = File(bgVal)
                    if (file.exists()) {
                        val bmp = BitmapFactory.decodeFile(file.absolutePath)
                        if (bmp != null) views.setImageViewBitmap(R.id.wBgImage, bmp)
                        else views.setImageViewResource(R.id.wBgImage, R.drawable.bg_preset_0)
                    } else {
                        views.setImageViewResource(R.id.wBgImage, R.drawable.bg_preset_0)
                    }
                } catch (e: Exception) {
                    views.setImageViewResource(R.id.wBgImage, R.drawable.bg_preset_0)
                }
            } else {
                val idx = bgVal.toIntOrNull() ?: 0
                val resId = when (idx) {
                    1 -> R.drawable.bg_preset_1
                    2 -> R.drawable.bg_preset_2
                    3 -> R.drawable.bg_preset_3
                    4 -> R.drawable.bg_preset_4
                    5 -> R.drawable.bg_preset_5
                    else -> R.drawable.bg_preset_0
                }
                views.setImageViewResource(R.id.wBgImage, resId)
            }

            // ---- Размеры ----
            val options = mgr.getAppWidgetOptions(widgetId)
            val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 110)
            val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110)
            val compact = minW < 180 || minH < 150

            val now = Calendar.getInstance()
            val dow = now.get(Calendar.DAY_OF_WEEK)
            val nowMin = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)

            views.setTextViewText(R.id.wClock, SimpleDateFormat("HH:mm", Locale.getDefault()).format(now.time))

            val dateStr = SimpleDateFormat("dd.MM", Locale.getDefault()).format(now.time)
            val dowShort = DAYS_SHORT[(dow - 1).coerceIn(0, 6)]
            views.setTextViewText(R.id.wLeftDateTop, "$dowShort $dateStr")

            views.setTextViewText(R.id.wLeftHoliday, holidayText(context, data, now))

            if (dow == Calendar.SUNDAY) {
                views.setTextViewText(R.id.wLeftStatus, "Выходной день 🎉")
                views.setTextViewText(R.id.wLeftInfo, "")
                for (id in ROW_IDS) views.setViewVisibility(id, View.GONE)
                mgr.updateAppWidget(widgetId, views)
                return
            }

            val dayName = DAYS[dow - 2]
            val lessonsArr = data.optJSONObject("lessons")?.optJSONArray(dayName)
            val timesObj = data.optJSONObject("lessonTimes")

            data class L(val num: Int, val name: String, val start: Int, val end: Int, var br: Int = 0)
            val schedule = mutableListOf<L>()

            for (i in 1..MAX_LESSONS) {
                val name = lessonsArr?.optString(i - 1)?.trim() ?: ""
                if (name.isEmpty()) continue
                val t = timesObj?.optJSONObject(i.toString()) ?: continue
                val s = parse(t.optString("start")) ?: continue
                val e = parse(t.optString("end")) ?: continue
                schedule.add(L(i, name, s, e))
            }
            for (j in 0 until schedule.size - 1) {
                val d = schedule[j + 1].start - schedule[j].end
                schedule[j].br = if (d > 0) d else 0
            }

            var curIdx = -1
            var curType: String? = null
            var nextIdx = -1
            for (i in schedule.indices) {
                val s = schedule[i]
                if (nowMin in s.start until s.end) {
                    curIdx = i; curType = "lesson"; nextIdx = if (i + 1 < schedule.size) i + 1 else -1; break
                }
                if (nowMin in s.end until (s.end + s.br)) {
                    curIdx = i; curType = "break"; nextIdx = if (i + 1 < schedule.size) i + 1 else -1; break
                }
            }

            val status: String
            val info: String
            when {
                schedule.isEmpty() -> { status = "Нет уроков"; info = "" }
                curType == "lesson" -> {
                    val l = schedule[curIdx]
                    status = "Урок ${l.num}: ${l.name}"
                    info = "До конца урока: ${fmtDur(l.end - nowMin)}"
                }
                curType == "break" -> {
                    val b = schedule[curIdx]
                    val bLeft = (b.end + b.br) - nowMin
                    val nextName = if (nextIdx >= 0) schedule[nextIdx].name else "—"
                    status = "Перемена"
                    info = "До конца: ${fmtDur(bLeft)} · Далее: $nextName"
                }
                nowMin < schedule[0].start -> {
                    status = "Скоро начало: ${schedule[0].name}"
                    info = "До начала: ${fmtDur(schedule[0].start - nowMin)}"
                }
                else -> {
                    val last = schedule.last()
                    status = "Уроки закончились 🎉"
                    info = "Последний: ${last.name} до ${fmtHHMM(last.end)}"
                }
            }
            views.setTextViewText(R.id.wLeftStatus, status)
            views.setTextViewText(R.id.wLeftInfo, info)
            views.setTextViewText(R.id.wRightTitle, if (compact) "УРОКИ" else "СЕГОДНЯ")

            val maxVisible = when {
                minH < 130 -> 4
                minH < 200 -> 6
                else -> 8
            }

            for (i in 0 until MAX_LESSONS) {
                val rowId = ROW_IDS[i]
                if (i < schedule.size && i < maxVisible) {
                    val l = schedule[i]
                    views.setViewVisibility(rowId, View.VISIBLE)
                    val prefix = when {
                        i == curIdx && curType == "lesson" -> "▶ "
                        i == nextIdx || (i == curIdx && curType == "break") -> "→ "
                        else -> ""
                    }
                    views.setTextViewText(rowId, "${l.num}. $prefix${l.name}")
                    when {
                        i == curIdx && curType == "lesson" -> {
                            views.setInt(rowId, "setBackgroundColor", Color.parseColor("#66FFFFFF"))
                            views.setTextColor(rowId, Color.WHITE)
                        }
                        i == nextIdx || (i == curIdx && curType == "break") -> {
                            views.setInt(rowId, "setBackgroundColor", Color.parseColor("#33FFFFFF"))
                            views.setTextColor(rowId, Color.WHITE)
                        }
                        nowMin >= l.end -> {
                            views.setInt(rowId, "setBackgroundColor", Color.TRANSPARENT)
                            views.setTextColor(rowId, Color.parseColor("#90FFFFFF"))
                        }
                        else -> {
                            views.setInt(rowId, "setBackgroundColor", Color.TRANSPARENT)
                            views.setTextColor(rowId, Color.WHITE)
                        }
                    }
                } else {
                    views.setViewVisibility(rowId, View.GONE)
                }
            }

            mgr.updateAppWidget(widgetId, views)
        }

        private fun holidayText(context: Context, data: JSONObject, now: Calendar): String {
            var dateStr = data.optString("holidayDate", "").trim()
            if (dateStr.isEmpty()) dateStr = ScheduleStorage.getHoliday(context) ?: ""
            if (dateStr.isEmpty() && !ScheduleStorage.wasHolidayTried(context)) {
                HolidayFetcher.fetchOnce(context)
            }
            if (dateStr.isEmpty()) return "Каникулы: укажите дату"

            val parts = dateStr.split("-")
            if (parts.size != 3) return "До каникул: $dateStr"
            return try {
                val y = parts[0].toInt(); val m = parts[1].toInt(); val d = parts[2].toInt()
                val target = Calendar.getInstance()
                target.set(y, m - 1, d, 0, 0, 0)
                val diffMs = target.timeInMillis - now.timeInMillis
                val days = Math.ceil(diffMs / 86400000.0).toInt()
                when {
                    days < 0 -> "Каникулы: $dateStr"
                    days == 0 -> "Каникулы сегодня! 🎉"
                    else -> "До каникул: $days дн."
                }
            } catch (e: Exception) {
                "До каникул: $dateStr"
            }
        }

        private fun parse(s: String): Int? {
            val p = s.split(":")
            if (p.size != 2) return null
            val h = p[0].toIntOrNull() ?: return null
            val m = p[1].toIntOrNull() ?: return null
            return h * 60 + m
        }

        private fun fmtHHMM(min: Int): String {
            val h = min / 60; val m = min % 60
            return "%02d:%02d".format(h, m)
        }

        private fun fmtDur(min: Int): String {
            val m = if (min < 0) 0 else min
            val h = m / 60; val mm = m % 60
            return if (h > 0) "${h}ч ${mm}м" else "${mm}м"
        }
    }
}
