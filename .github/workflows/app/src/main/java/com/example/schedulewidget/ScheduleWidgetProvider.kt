package com.example.schedulewidget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.graphics.Color
import android.view.View
import android.widget.RemoteViews
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class ScheduleWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) updateWidget(context, mgr, id)
        WidgetUpdateReceiver.scheduleNext(context)
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetUpdateReceiver.scheduleNext(context)
    }

    companion object {
        private val DAYS = listOf("Понедельник","Вторник","Среда","Четверг","Пятница","Суббота")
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

            val now = Calendar.getInstance()
            val dow = now.get(Calendar.DAY_OF_WEEK)
            val nowMin = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)

            views.setTextViewText(R.id.wClock, SimpleDateFormat("HH:mm", Locale.getDefault()).format(now.time))

            val dowNames = listOf("Воскресенье","Понедельник","Вторник","Среда","Четверг","Пятница","Суббота")
            views.setTextViewText(R.id.wLeftDow, dowNames[dow - 1])
            views.setTextViewText(R.id.wLeftDate, SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(now.time))

            if (dow == Calendar.SUNDAY) {
                views.setTextViewText(R.id.wLeftTop, "ВЫХОДНОЙ")
                views.setTextViewText(R.id.wLeftLesson, "Отдыхай! 🎉")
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

            val statusText: String
            val mainName: String
            when {
                curType == "lesson" -> {
                    val l = schedule[curIdx]
                    statusText = "СЕЙЧАС УРОК ${l.num}"
                    mainName = l.name
                }
                curType == "break" -> {
                    statusText = "☕ ПЕРЕМЕНА"
                    mainName = if (nextIdx >= 0) schedule[nextIdx].name else schedule[curIdx].name
                }
                schedule.isEmpty() -> {
                    statusText = dayName.uppercase()
                    mainName = "Нет уроков"
                }
                nowMin < schedule[0].start -> {
                    statusText = "СКОРО НАЧАЛО"
                    mainName = schedule[0].name
                    nextIdx = 0
                }
                else -> {
                    statusText = "УРОКИ ЗАКОНЧИЛИСЬ"
                    mainName = "Отдыхай! 🎉"
                }
            }
            views.setTextViewText(R.id.wLeftTop, statusText)
            views.setTextViewText(R.id.wLeftLesson, mainName)

            val sz = when {
                mainName.length <= 10 -> 18f
                mainName.length <= 14 -> 15f
                mainName.length <= 18 -> 13f
                else -> 11f
            }
            views.setFloat(R.id.wLeftLesson, "setTextSize", sz)

            for (i in 0 until MAX_LESSONS) {
                val rowId = ROW_IDS[i]
                if (i < schedule.size) {
                    val l = schedule[i]
                    views.setViewVisibility(rowId, View.VISIBLE)

                    val prefix = when {
                        i == curIdx && curType == "lesson" -> "▶ "
                        i == nextIdx && curType != "lesson" -> "→ "
                        else -> ""
                    }
                    views.setTextViewText(rowId, "${l.num}. $prefix${l.name}")

                    when {
                        i == curIdx && curType == "lesson" -> {
                            views.setInt(rowId, "setBackgroundColor", Color.parseColor("#48FFFFFF"))
                            views.setTextColor(rowId, Color.WHITE)
                        }
                        i == nextIdx || (i == curIdx && curType == "break") -> {
                            views.setInt(rowId, "setBackgroundColor", Color.parseColor("#28FFFFFF"))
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

        private fun parse(s: String): Int? {
            val p = s.split(":")
            if (p.size != 2) return null
            val h = p[0].toIntOrNull() ?: return null
            val m = p[1].toIntOrNull() ?: return null
            return h * 60 + m
        }
    }
}
