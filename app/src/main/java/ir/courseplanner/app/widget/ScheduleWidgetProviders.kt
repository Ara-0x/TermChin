package ir.courseplanner.app.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Small home-screen widget: next class with time and course name. */
class NextClassWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        render(context, appWidgetManager, appWidgetIds)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        render(context, appWidgetManager, intArrayOf(appWidgetId))
    }

    private fun render(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (appWidgetIds.isEmpty()) return
        val app = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val (sections, preferences) = ScheduleWidgetUpdater.loadSource(app)
                val snapshot = buildNextClassWidgetSnapshot(
                    sections,
                    preferences,
                    System.currentTimeMillis()
                )
                val views = ScheduleWidgetRenderer.nextClass(app, snapshot)
                for (id in appWidgetIds) appWidgetManager.updateAppWidget(id, views)
            } catch (e: Exception) {
                Log.e("NextClassWidget", "Failed to update widget", e)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

/** Large home-screen widget: today's class list. */
class TodayClassesWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        render(context, appWidgetManager, appWidgetIds)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        render(context, appWidgetManager, intArrayOf(appWidgetId))
    }

    private fun render(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (appWidgetIds.isEmpty()) return
        val app = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val (sections, preferences) = ScheduleWidgetUpdater.loadSource(app)
                val snapshot = buildTodayClassesWidgetSnapshot(
                    sections,
                    preferences,
                    System.currentTimeMillis()
                )
                val views = ScheduleWidgetRenderer.todayClasses(app, snapshot)
                for (id in appWidgetIds) appWidgetManager.updateAppWidget(id, views)
            } catch (e: Exception) {
                Log.e("TodayClassesWidget", "Failed to update widget", e)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
