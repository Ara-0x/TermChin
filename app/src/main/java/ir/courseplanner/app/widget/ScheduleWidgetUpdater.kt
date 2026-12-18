package ir.courseplanner.app.widget

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import ir.courseplanner.app.MainActivity
import ir.courseplanner.app.R
import ir.courseplanner.app.data.local.AppDatabase
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.data.preferences.PreferencesManager
import ir.courseplanner.app.data.preferences.UserPreferences
import java.util.TimeZone

/** Builds the RemoteViews for both widget sizes from pure snapshots. */
object ScheduleWidgetRenderer {

    fun nextClass(context: Context, snapshot: NextClassWidgetSnapshot): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_next_class)
        views.setTextViewText(R.id.widget_next_headline, snapshot.headline)
        views.setTextViewText(R.id.widget_next_course, snapshot.courseName)
        applyOptionalText(views, R.id.widget_next_time, snapshot.timeAndDay)
        applyOptionalText(views, R.id.widget_next_location, snapshot.location)
        views.setOnClickPendingIntent(R.id.widget_next_root, openAppIntent(context, requestCode = 0))
        return views
    }

    fun todayClasses(context: Context, snapshot: TodayClassesWidgetSnapshot): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_today_classes)
        views.setTextViewText(R.id.widget_today_title, snapshot.title)
        views.setTextViewText(R.id.widget_today_subtitle, snapshot.subtitle)
        views.removeAllViews(R.id.widget_today_list)
        if (snapshot.rows.isEmpty()) {
            views.setViewVisibility(R.id.widget_today_empty, View.VISIBLE)
            views.setTextViewText(R.id.widget_today_empty, snapshot.emptyText.orEmpty())
        } else {
            views.setViewVisibility(R.id.widget_today_empty, View.GONE)
            for (row in snapshot.rows) {
                val rowViews = RemoteViews(context.packageName, R.layout.widget_class_row)
                rowViews.setTextViewText(R.id.widget_row_course, row.courseName)
                applyOptionalText(rowViews, R.id.widget_row_time, row.timeText)
                applyOptionalText(rowViews, R.id.widget_row_location, row.locationText)
                views.addView(R.id.widget_today_list, rowViews)
            }
        }
        views.setOnClickPendingIntent(R.id.widget_today_root, openAppIntent(context, requestCode = 1))
        return views
    }

    private fun applyOptionalText(views: RemoteViews, viewId: Int, text: String) {
        if (text.isBlank()) {
            views.setViewVisibility(viewId, View.GONE)
        } else {
            views.setViewVisibility(viewId, View.VISIBLE)
            views.setTextViewText(viewId, text)
        }
    }

    private fun openAppIntent(context: Context, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

/** Loads stored sections/preferences and pushes fresh RemoteViews to every placed widget. */
object ScheduleWidgetUpdater {

    suspend fun loadSource(context: Context): Pair<List<SectionWithDetails>, UserPreferences> {
        val app = context.applicationContext
        val preferences = PreferencesManager(app).currentPreferences()
        val sections = AppDatabase.getDatabase(app).sectionDao().getEnrolledSectionsOnce()
        return sections to preferences
    }

    suspend fun updateAll(context: Context) {
        val app = context.applicationContext
        val (sections, preferences) = loadSource(app)
        updateAllWith(app, sections, preferences)
    }

    fun updateAllWith(
        context: Context,
        sections: List<SectionWithDetails>,
        preferences: UserPreferences,
        nowMillis: Long = System.currentTimeMillis(),
        tz: TimeZone = TimeZone.getDefault()
    ) {
        val manager = android.appwidget.AppWidgetManager.getInstance(context) ?: return
        val nextIds = manager.getAppWidgetIds(
            ComponentName(context, NextClassWidgetProvider::class.java)
        )
        if (nextIds.isNotEmpty()) {
            val snapshot = buildNextClassWidgetSnapshot(sections, preferences, nowMillis, tz)
            val views = ScheduleWidgetRenderer.nextClass(context, snapshot)
            for (id in nextIds) manager.updateAppWidget(id, views)
        }
        val todayIds = manager.getAppWidgetIds(
            ComponentName(context, TodayClassesWidgetProvider::class.java)
        )
        if (todayIds.isNotEmpty()) {
            val snapshot = buildTodayClassesWidgetSnapshot(sections, preferences, nowMillis, tz)
            val views = ScheduleWidgetRenderer.todayClasses(context, snapshot)
            for (id in todayIds) manager.updateAppWidget(id, views)
        }
    }
}
