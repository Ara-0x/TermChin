package ir.courseplanner.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import ir.courseplanner.app.MainActivity
import ir.courseplanner.app.R
import ir.courseplanner.app.data.local.AppDatabase
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.data.preferences.PreferencesManager
import ir.courseplanner.app.data.preferences.UserPreferences
import ir.courseplanner.app.engine.ExamWithCourse
import ir.courseplanner.app.notifications.NotificationDeepLinks
import ir.courseplanner.app.util.EpochTime
import java.util.TimeZone

/** Resolves the responsive widget size from the launcher's options bundle. */
fun resolveWidgetSize(options: Bundle?, default: WidgetSize): WidgetSize {
    val width = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) ?: 0
    val height = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0) ?: 0
    if (width <= 0 && height <= 0) return default
    return widgetSizeFromDp(width.toFloat(), height.toFloat())
}

/** Builds RemoteViews for every widget and responsive size from pure snapshots. */
object ScheduleWidgetRenderer {

    private const val REQ_NEXT_ROOT = 10
    private const val REQ_TODAY_ROOT = 20
    private const val REQ_TODAY_ROW_BASE = 100
    private const val REQ_EXAM_ROOT = 300
    private const val REQ_SEMESTER_ROOT = 400

    /** Legacy small next-class renderer preserved for existing call sites/tests. */
    fun nextClass(context: Context, snapshot: NextClassWidgetSnapshot): RemoteViews =
        nextClass(context, snapshot, WidgetSize.SMALL)

    fun nextClass(
        context: Context,
        snapshot: NextClassWidgetSnapshot,
        size: WidgetSize,
        deepLink: String = NotificationDeepLinks.SCHEDULE
    ): RemoteViews {
        val layout = when (size) {
            WidgetSize.SMALL -> R.layout.widget_next_class
            WidgetSize.MEDIUM -> R.layout.widget_next_class_medium
            WidgetSize.LARGE -> R.layout.widget_next_class_large
        }
        val views = RemoteViews(context.packageName, layout)
        views.setTextViewText(R.id.widget_next_headline, snapshot.headline)
        views.setTextViewText(R.id.widget_next_course, snapshot.courseName)
        applyOptionalText(views, R.id.widget_next_time, snapshot.timeAndDay)
        applyOptionalText(views, R.id.widget_next_location, snapshot.location)
        if (size != WidgetSize.SMALL) {
            applyOptionalText(views, R.id.widget_next_remaining, snapshot.remainingText)
            val following = if (snapshot.followingCourse.isNotBlank()) {
                "بعدی: ${snapshot.followingCourse}" +
                    if (snapshot.followingTime.isNotBlank()) " • ${snapshot.followingTime}" else ""
            } else {
                snapshot.currentStatus.takeIf { !snapshot.hasClass && it.isNotBlank() }.orEmpty()
            }
            applyOptionalText(views, R.id.widget_next_following, following)
        }
        if (size == WidgetSize.LARGE) {
            views.removeAllViews(R.id.widget_next_daily_list)
            val preview = snapshot.dailyPreview.take(4)
            for (line in preview) {
                val row = RemoteViews(context.packageName, R.layout.widget_text_row)
                row.setTextViewText(R.id.widget_text_row_text, line)
                views.addView(R.id.widget_next_daily_list, row)
            }
            val titleId = R.id.widget_next_daily_title
            if (preview.isEmpty()) views.setViewVisibility(titleId, View.GONE)
            else views.setViewVisibility(titleId, View.VISIBLE)
        }
        views.setOnClickPendingIntent(
            R.id.widget_next_root,
            deepLinkIntent(context, REQ_NEXT_ROOT, deepLink)
        )
        return views
    }

    /** Legacy large today renderer preserved for existing call sites/tests. */
    fun todayClasses(context: Context, snapshot: TodayClassesWidgetSnapshot): RemoteViews =
        todayClasses(context, snapshot, WidgetSize.LARGE)

    fun todayClasses(
        context: Context,
        snapshot: TodayClassesWidgetSnapshot,
        size: WidgetSize,
        rootDeepLink: String = NotificationDeepLinks.SCHEDULE
    ): RemoteViews {
        if (size == WidgetSize.SMALL) {
            val views = RemoteViews(context.packageName, R.layout.widget_today_classes_small)
            views.setTextViewText(R.id.widget_today_small_title, snapshot.title)
            applyOptionalText(views, R.id.widget_today_small_subtitle, snapshot.subtitle)
            val nextText = snapshot.nextClassLine.ifBlank {
                snapshot.rows.firstOrNull()?.courseName.orEmpty()
            }
            applyOptionalText(views, R.id.widget_today_small_next, nextText)
            val summary = snapshot.summaryLine.ifBlank { snapshot.emptyText.orEmpty() }
            applyOptionalText(views, R.id.widget_today_small_summary, summary)
            views.setOnClickPendingIntent(
                R.id.widget_today_small_root,
                deepLinkIntent(context, REQ_TODAY_ROOT, rootDeepLink)
            )
            return views
        }
        val layout = if (size == WidgetSize.MEDIUM) {
            R.layout.widget_today_classes_medium
        } else {
            R.layout.widget_today_classes
        }
        val views = RemoteViews(context.packageName, layout)
        views.setTextViewText(R.id.widget_today_title, snapshot.title)
        views.setTextViewText(R.id.widget_today_subtitle, snapshot.subtitle)
        views.removeAllViews(R.id.widget_today_list)
        if (snapshot.rows.isEmpty()) {
            views.setViewVisibility(R.id.widget_today_empty, View.VISIBLE)
            views.setTextViewText(R.id.widget_today_empty, snapshot.emptyText.orEmpty())
        } else {
            views.setViewVisibility(R.id.widget_today_empty, View.GONE)
            val maxRows = if (size == WidgetSize.MEDIUM) 3 else MAX_TODAY_WIDGET_ROWS
            var index = 0
            for (row in snapshot.rows.take(maxRows)) {
                val rowViews = RemoteViews(context.packageName, R.layout.widget_class_row)
                rowViews.setTextViewText(R.id.widget_row_course, row.courseName)
                applyOptionalText(rowViews, R.id.widget_row_time, row.timeText)
                applyOptionalText(rowViews, R.id.widget_row_location, row.locationText)
                val statusLabel = when (row.status) {
                    ClassTimelineStatus.CURRENT -> "در حال برگزاری"
                    ClassTimelineStatus.COMPLETED -> "برگزار شد"
                    ClassTimelineStatus.UPCOMING -> row.statusLabel
                }
                applyOptionalText(rowViews, R.id.widget_row_status, statusLabel)
                if (statusLabel.isNotBlank()) {
                    rowViews.setTextColor(
                        R.id.widget_row_status,
                        ContextCompat.getColor(
                            context,
                            if (row.status == ClassTimelineStatus.CURRENT) {
                                R.color.widget_accent
                            } else {
                                R.color.widget_on_surface_variant
                            }
                        )
                    )
                }
                // Completed rows are visually dimmed without inventing a fake state.
                if (row.status == ClassTimelineStatus.COMPLETED) {
                    rowViews.setTextColor(R.id.widget_row_course, Color.GRAY)
                }
                val rowLink = if (row.courseId > 0L) {
                    NotificationDeepLinks.course(row.courseId)
                } else {
                    rootDeepLink
                }
                rowViews.setOnClickPendingIntent(
                    R.id.widget_row_root,
                    deepLinkIntent(context, REQ_TODAY_ROW_BASE + index, rowLink)
                )
                views.addView(R.id.widget_today_list, rowViews)
                index++
            }
        }
        views.setOnClickPendingIntent(
            R.id.widget_today_root,
            deepLinkIntent(context, REQ_TODAY_ROOT, rootDeepLink)
        )
        return views
    }

    fun nextExam(
        context: Context,
        snapshot: NextExamWidgetSnapshot,
        size: WidgetSize
    ): RemoteViews {
        val layout = when (size) {
            WidgetSize.SMALL -> R.layout.widget_next_exam
            WidgetSize.MEDIUM -> R.layout.widget_next_exam_medium
            WidgetSize.LARGE -> R.layout.widget_next_exam_large
        }
        val views = RemoteViews(context.packageName, layout)
        val deepLink = snapshot.examId?.let { NotificationDeepLinks.exam(it) }
            ?: NotificationDeepLinks.EXAMS
        views.setOnClickPendingIntent(
            R.id.widget_exam_root,
            deepLinkIntent(context, REQ_EXAM_ROOT, deepLink)
        )
        if (!snapshot.hasExam) {
            views.setTextViewText(
                R.id.widget_exam_headline,
                snapshot.headline
            )
            views.setTextViewText(
                R.id.widget_exam_name,
                snapshot.emptyText ?: "هنوز امتحانی ثبت نشده است"
            )
            views.setViewVisibility(R.id.widget_exam_countdown, View.GONE)
            views.setViewVisibility(R.id.widget_exam_date, View.GONE)
            if (size != WidgetSize.SMALL) {
                hideIfPresent(views, R.id.widget_exam_meta)
                hideIfPresent(views, R.id.widget_exam_next_line)
            }
            if (size == WidgetSize.LARGE) {
                hideIfPresent(views, R.id.widget_exam_upcoming_title)
                views.removeAllViews(R.id.widget_exam_upcoming_list)
            }
            return views
        }
        views.setTextViewText(R.id.widget_exam_headline, snapshot.headline)
        views.setTextViewText(R.id.widget_exam_name, snapshot.examName)
        applyOptionalText(views, R.id.widget_exam_countdown, snapshot.countdownText)
        val dateLine = listOf(snapshot.dateText, snapshot.timeText)
            .filter { it.isNotBlank() }
            .joinToString(" • ")
        applyOptionalText(views, R.id.widget_exam_date, dateLine)
        if (size != WidgetSize.SMALL) {
            val meta = listOf(snapshot.typeText, snapshot.locationText)
                .filter { it.isNotBlank() }
                .joinToString(" • ")
            applyOptionalText(views, R.id.widget_exam_meta, meta)
            applyOptionalText(views, R.id.widget_exam_next_line, snapshot.nextExamLine)
        }
        if (size == WidgetSize.LARGE) {
            views.removeAllViews(R.id.widget_exam_upcoming_list)
            val preview = snapshot.upcomingPreview.take(4)
            for (line in preview) {
                val row = RemoteViews(context.packageName, R.layout.widget_text_row)
                row.setTextViewText(R.id.widget_text_row_text, line)
                views.addView(R.id.widget_exam_upcoming_list, row)
            }
            if (preview.isEmpty()) views.setViewVisibility(R.id.widget_exam_upcoming_title, View.GONE)
            else views.setViewVisibility(R.id.widget_exam_upcoming_title, View.VISIBLE)
        }
        return views
    }

    fun semesterProgress(
        context: Context,
        snapshot: SemesterProgressWidgetSnapshot,
        size: WidgetSize,
        deepLink: String = NotificationDeepLinks.HOME
    ): RemoteViews {
        val layout = when (size) {
            WidgetSize.SMALL -> R.layout.widget_semester_progress
            WidgetSize.MEDIUM -> R.layout.widget_semester_progress_medium
            WidgetSize.LARGE -> R.layout.widget_semester_progress_large
        }
        val views = RemoteViews(context.packageName, layout)
        views.setOnClickPendingIntent(
            R.id.widget_semester_root,
            deepLinkIntent(context, REQ_SEMESTER_ROOT, deepLink)
        )
        views.setTextViewText(R.id.widget_semester_title, snapshot.title)
        if (!snapshot.isConfigured) {
            views.setTextViewText(R.id.widget_semester_percent, "—")
            views.setViewVisibility(R.id.widget_semester_progress, View.GONE)
            views.setTextViewText(
                R.id.widget_semester_remaining,
                snapshot.emptyText ?: "اطلاعات ترم تکمیل نشده است."
            )
            if (size != WidgetSize.SMALL) {
                views.setTextViewText(R.id.widget_semester_week, snapshot.statusText)
            }
            if (size == WidgetSize.LARGE) {
                hideIfPresent(views, R.id.widget_semester_dates)
                hideIfPresent(views, R.id.widget_semester_status)
            }
            return views
        }
        views.setTextViewText(R.id.widget_semester_percent, snapshot.percentText)
        views.setViewVisibility(R.id.widget_semester_progress, View.VISIBLE)
        views.setProgressBar(R.id.widget_semester_progress, 100, snapshot.percent, false)
        applyOptionalText(views, R.id.widget_semester_remaining, snapshot.remainingText)
        if (size != WidgetSize.SMALL) {
            applyOptionalText(views, R.id.widget_semester_week, snapshot.currentWeekText)
        }
        if (size == WidgetSize.LARGE) {
            val dates = "شروع ${snapshot.startDateText} • پایان ${snapshot.endDateText}"
            applyOptionalText(views, R.id.widget_semester_dates, dates)
            applyOptionalText(views, R.id.widget_semester_status, snapshot.statusText)
        }
        return views
    }

    private fun hideIfPresent(views: RemoteViews, viewId: Int) {
        try {
            views.setViewVisibility(viewId, View.GONE)
        } catch (_: Exception) {
            // View id not present in this layout variant.
        }
    }

    private fun applyOptionalText(views: RemoteViews, viewId: Int, text: String) {
        if (text.isBlank()) {
            views.setViewVisibility(viewId, View.GONE)
        } else {
            views.setViewVisibility(viewId, View.VISIBLE)
            views.setTextViewText(viewId, text)
        }
    }

    /** PendingIntent that opens the app on a specific destination (not generic Home). */
    internal fun deepLinkIntent(context: Context, requestCode: Int, deepLink: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(NotificationDeepLinks.EXTRA_DEEP_LINK, deepLink)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

/** Complete set of stored inputs required to render every widget without polling. */
data class WidgetDataSource(
    val sections: List<SectionWithDetails>,
    val preferences: UserPreferences,
    val exams: List<ExamWithCourse>,
    val cancelledSessionKeys: Set<String>
)

/** Loads stored data and pushes fresh RemoteViews to every placed widget. */
object ScheduleWidgetUpdater {

    suspend fun loadSource(context: Context): Pair<List<SectionWithDetails>, UserPreferences> {
        val source = loadDataSource(context)
        return source.sections to source.preferences
    }

    suspend fun loadDataSource(context: Context): WidgetDataSource {
        val app = context.applicationContext
        val preferences = PreferencesManager(app).currentPreferences()
        val db = AppDatabase.getDatabase(app)
        val sections = db.sectionDao().getEnrolledSectionsOnce()
        val allCourses = db.courseDao().getAllCoursesOnce()
        val courseById = allCourses.associateBy { it.id }
        val exams = db.examDao().getAllExamsOnce().mapNotNull { exam ->
            courseById[exam.courseId]?.let { course -> ExamWithCourse(exam, course) }
        }
        val cancelled = db.attendanceSessionDao().getAllSessionStatesOnce()
            .filter { it.isCancelled }
            .map { widgetSessionKey(it.sectionId, it.dateEpochDay, it.startTime) }
            .toSet()
        return WidgetDataSource(
            sections = sections,
            preferences = preferences,
            exams = exams,
            cancelledSessionKeys = cancelled
        )
    }

    suspend fun updateAll(context: Context) {
        val app = context.applicationContext
        val source = loadDataSource(app)
        updateAllWith(
            context = app,
            sections = source.sections,
            preferences = source.preferences,
            exams = source.exams,
            cancelledSessionKeys = source.cancelledSessionKeys
        )
    }

    fun updateAllWith(
        context: Context,
        sections: List<SectionWithDetails>,
        preferences: UserPreferences,
        nowMillis: Long = System.currentTimeMillis(),
        tz: TimeZone = TimeZone.getDefault(),
        exams: List<ExamWithCourse> = emptyList(),
        cancelledSessionKeys: Set<String> = emptySet()
    ) {
        val manager = AppWidgetManager.getInstance(context) ?: return

        val nextSnapshot = buildNextClassWidgetData(
            sections, preferences, nowMillis, tz, cancelledSessionKeys
        )
        val nextIds = manager.getAppWidgetIds(
            ComponentName(context, NextClassWidgetProvider::class.java)
        )
        for (id in nextIds) {
            val size = resolveWidgetSize(manager.getAppWidgetOptions(id), WidgetSize.SMALL)
            manager.updateAppWidget(
                id,
                ScheduleWidgetRenderer.nextClass(context, nextSnapshot, size)
            )
        }

        val todaySnapshot = buildTodayClassesWidgetData(
            sections, preferences, nowMillis, tz, cancelledSessionKeys
        )
        val todayIds = manager.getAppWidgetIds(
            ComponentName(context, TodayClassesWidgetProvider::class.java)
        )
        for (id in todayIds) {
            val size = resolveWidgetSize(manager.getAppWidgetOptions(id), WidgetSize.LARGE)
            manager.updateAppWidget(
                id,
                ScheduleWidgetRenderer.todayClasses(context, todaySnapshot, size)
            )
        }

        val examSnapshot = buildNextExamWidgetSnapshot(
            exams = exams,
            todayEpochDay = EpochTime.clockAt(nowMillis, tz).epochDay
        )
        val examIds = manager.getAppWidgetIds(
            ComponentName(context, NextExamWidgetProvider::class.java)
        )
        for (id in examIds) {
            val size = resolveWidgetSize(manager.getAppWidgetOptions(id), WidgetSize.MEDIUM)
            manager.updateAppWidget(
                id,
                ScheduleWidgetRenderer.nextExam(context, examSnapshot, size)
            )
        }

        val semesterSnapshot = buildSemesterProgressWidgetSnapshot(
            preferences = preferences,
            todayEpochDay = EpochTime.clockAt(nowMillis, tz).epochDay
        )
        val semesterIds = manager.getAppWidgetIds(
            ComponentName(context, SemesterProgressWidgetProvider::class.java)
        )
        for (id in semesterIds) {
            val size = resolveWidgetSize(manager.getAppWidgetOptions(id), WidgetSize.MEDIUM)
            manager.updateAppWidget(
                id,
                ScheduleWidgetRenderer.semesterProgress(context, semesterSnapshot, size)
            )
        }
    }
}
