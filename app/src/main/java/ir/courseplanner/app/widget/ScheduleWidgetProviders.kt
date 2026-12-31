package ir.courseplanner.app.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import ir.courseplanner.app.util.EpochTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Small/medium/large home-screen widget: next class with dynamic states. */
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
                val source = ScheduleWidgetUpdater.loadDataSource(app)
                val now = System.currentTimeMillis()
                val snapshot = buildNextClassWidgetData(
                    sections = source.sections,
                    preferences = source.preferences,
                    nowMillis = now,
                    cancelledSessionKeys = source.cancelledSessionKeys
                )
                for (id in appWidgetIds) {
                    val size = resolveWidgetSize(
                        appWidgetManager.getAppWidgetOptions(id),
                        WidgetSize.SMALL
                    )
                    appWidgetManager.updateAppWidget(
                        id,
                        ScheduleWidgetRenderer.nextClass(app, snapshot, size)
                    )
                }
            } catch (e: Exception) {
                Log.e("NextClassWidget", "Failed to update widget", e)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

/** Small/medium/large home-screen widget: today's timeline with live statuses. */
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
                val source = ScheduleWidgetUpdater.loadDataSource(app)
                val snapshot = buildTodayClassesWidgetData(
                    sections = source.sections,
                    preferences = source.preferences,
                    nowMillis = System.currentTimeMillis(),
                    cancelledSessionKeys = source.cancelledSessionKeys
                )
                for (id in appWidgetIds) {
                    val size = resolveWidgetSize(
                        appWidgetManager.getAppWidgetOptions(id),
                        WidgetSize.LARGE
                    )
                    appWidgetManager.updateAppWidget(
                        id,
                        ScheduleWidgetRenderer.todayClasses(app, snapshot, size)
                    )
                }
            } catch (e: Exception) {
                Log.e("TodayClassesWidget", "Failed to update widget", e)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

/** Small/medium/large home-screen widget: next exam with true day countdown. */
class NextExamWidgetProvider : AppWidgetProvider() {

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
                val source = ScheduleWidgetUpdater.loadDataSource(app)
                val today = EpochTime.clockAt(System.currentTimeMillis()).epochDay
                val snapshot = buildNextExamWidgetSnapshot(source.exams, today)
                for (id in appWidgetIds) {
                    val size = resolveWidgetSize(
                        appWidgetManager.getAppWidgetOptions(id),
                        WidgetSize.MEDIUM
                    )
                    appWidgetManager.updateAppWidget(
                        id,
                        ScheduleWidgetRenderer.nextExam(app, snapshot, size)
                    )
                }
            } catch (e: Exception) {
                Log.e("NextExamWidget", "Failed to update widget", e)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

/** Small/medium/large home-screen widget: real configured semester progress. */
class SemesterProgressWidgetProvider : AppWidgetProvider() {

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
                val source = ScheduleWidgetUpdater.loadDataSource(app)
                val today = EpochTime.clockAt(System.currentTimeMillis()).epochDay
                val snapshot = buildSemesterProgressWidgetSnapshot(source.preferences, today)
                for (id in appWidgetIds) {
                    val size = resolveWidgetSize(
                        appWidgetManager.getAppWidgetOptions(id),
                        WidgetSize.MEDIUM
                    )
                    appWidgetManager.updateAppWidget(
                        id,
                        ScheduleWidgetRenderer.semesterProgress(app, snapshot, size)
                    )
                }
            } catch (e: Exception) {
                Log.e("SemesterWidget", "Failed to update widget", e)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
