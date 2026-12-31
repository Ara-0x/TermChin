package ir.courseplanner.app.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import ir.courseplanner.app.data.local.AppDatabase
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.data.preferences.PreferencesManager
import ir.courseplanner.app.data.preferences.UserPreferences
import ir.courseplanner.app.engine.AttendanceEngine
import ir.courseplanner.app.engine.AttendanceOverview
import ir.courseplanner.app.engine.ExamWithCourse
import ir.courseplanner.app.util.EpochTime
import java.util.TimeZone

/** Remembers which alarm request codes this app scheduled, so stale ones are cancelled. */
internal object ReminderAlarmStore {
    private const val PREFS_NAME = "reminder_alarm_state"
    private const val KEY_CODES = "scheduled_request_codes"

    fun loadCodes(context: Context): List<Int> {
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getStringSet(KEY_CODES, emptySet())
            .orEmpty()
            .mapNotNull { it.toIntOrNull() }
            .sorted()
    }

    fun saveCodes(context: Context, codes: List<Int>) {
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putStringSet(KEY_CODES, codes.map { it.toString() }.toSet())
            .apply()
    }

    fun clear(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_CODES)
            .apply()
    }
}

/**
 * Schedules/cancels local reminder alarms from the current preferences and
 * enrolled sections. No network and no extra permissions: uses
 * `setAndAllowWhileIdle` (and exact alarms only on pre-Android-12 devices or
 * when the OS allows it), so it stays within the small permission surface.
 */
object ReminderScheduler {

    const val ACTION_REMINDER = "ir.courseplanner.app.action.REMINDER"
    const val EXTRA_KIND = "extra_kind"
    const val EXTRA_TITLE = "extra_title"
    const val EXTRA_BODY = "extra_body"
    const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    const val EXTRA_KEY = "extra_key"
    const val EXTRA_REGISTRATION_STAGE = "extra_registration_stage"
    const val EXTRA_DEEP_LINK = "extra_deep_link"
    const val EXTRA_CATEGORY = "extra_category"
    const val EXTRA_RELATED_COURSE_ID = "extra_related_course_id"
    const val EXTRA_RELATED_EXAM_ID = "extra_related_exam_id"
    const val EXTRA_SCHEDULED_TIME = "extra_scheduled_time"

    private const val BASE_REQUEST_CODE = 4100

    /** Reads current preferences + enrolled sections/exams off the main thread and resyncs. */
    suspend fun sync(context: Context) {
        val app = context.applicationContext
        val preferences = PreferencesManager(app).currentPreferences()
        var sections: List<SectionWithDetails> = emptyList()
        var exams: List<ExamWithCourse> = emptyList()
        var activeCourses: List<Course> = emptyList()
        var attendanceOverview: AttendanceOverview? = null
        var cancelledSessionKeys: Set<String> = emptySet()
        if (preferences.notificationsEnabled && preferences.isTermActive) {
            val db = AppDatabase.getDatabase(app)
            sections = db.sectionDao().getEnrolledSectionsOnce()
            val allCourses = db.courseDao().getAllCoursesOnce()
            activeCourses = allCourses.filter { !it.isArchived }
            val courseById = allCourses.associateBy { it.id }
            exams = db.examDao().getAllExamsOnce().mapNotNull { exam ->
                courseById[exam.courseId]?.let { course -> ExamWithCourse(exam, course) }
            }
            val overrides = db.attendanceSessionDao().getAllSessionStatesOnce()
            cancelledSessionKeys = overrides
                .filter { it.isCancelled }
                .map {
                    "${it.sectionId}:${it.dateEpochDay}:${ClassSession.normalizeDigits(it.startTime.trim())}"
                }
                .toSet()
            if (preferences.attendanceNotificationsEnabled) {
                val clock = EpochTime.clockAt(System.currentTimeMillis())
                attendanceOverview = AttendanceEngine.buildOverview(
                    sections = sections,
                    records = db.attendanceDao().getAllAttendanceOnce(),
                    overrides = overrides,
                    policyEntities = db.attendancePolicyDao().getAllPoliciesOnce(),
                    preferences = preferences,
                    todayEpochDay = clock.epochDay,
                    nowMinutes = clock.minutesOfDay
                )
            }
        }
        syncWith(
            app,
            sections,
            preferences,
            exams = exams,
            activeCourses = activeCourses,
            attendanceOverview = attendanceOverview,
            cancelledSessionKeys = cancelledSessionKeys
        )
    }

    /**
     * Cancels every previously scheduled reminder, then schedules the events
     * computed from [sections] and [preferences]. When notifications are off
     * (or the term is inactive) it also clears already-posted reminders.
     */
    fun syncWith(
        context: Context,
        sections: List<SectionWithDetails>,
        preferences: UserPreferences,
        nowMillis: Long = System.currentTimeMillis(),
        tz: TimeZone = TimeZone.getDefault(),
        exams: List<ExamWithCourse> = emptyList(),
        activeCourses: List<Course> = emptyList(),
        attendanceOverview: AttendanceOverview? = null,
        firedKeys: Set<String>? = null,
        cancelledSessionKeys: Set<String> = emptySet()
    ) {
        val app = context.applicationContext
        cancelScheduledAlarms(app)
        notifyTimetableChangeIfNeeded(app, sections, preferences, nowMillis)
        if (!preferences.notificationsEnabled || !preferences.isTermActive) {
            NotificationManagerCompat.from(app).cancelAll()
            return
        }
        val events = ReminderSchedule.reminderEvents(
            sections = sections,
            preferences = preferences,
            nowMillis = nowMillis,
            tz = tz,
            exams = exams,
            activeCourses = activeCourses,
            attendanceOverview = attendanceOverview,
            firedKeys = firedKeys ?: ReminderDeliveryStore.loadFiredKeys(app),
            cancelledSessionKeys = cancelledSessionKeys
        )
        val alarmManager = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        if (alarmManager == null || events.isEmpty()) {
            ReminderAlarmStore.clear(app)
            return
        }
        val codes = mutableListOf<Int>()
        events.forEachIndexed { index, event ->
            val requestCode = BASE_REQUEST_CODE + index
            val intent = Intent(app, ReminderAlarmReceiver::class.java).apply {
                action = ACTION_REMINDER
                putExtra(EXTRA_KIND, event.kind.name)
                putExtra(EXTRA_TITLE, event.title)
                putExtra(EXTRA_BODY, event.body)
                putExtra(EXTRA_NOTIFICATION_ID, event.notificationId)
                putExtra(EXTRA_KEY, event.key)
                putExtra(EXTRA_DEEP_LINK, event.deepLink)
                putExtra(EXTRA_CATEGORY, event.category.key)
                putExtra(EXTRA_SCHEDULED_TIME, event.triggerAtMillis)
                event.relatedCourseId?.let { putExtra(EXTRA_RELATED_COURSE_ID, it) }
                event.relatedExamId?.let { putExtra(EXTRA_RELATED_EXAM_ID, it) }
                if (event.kind == ReminderKind.REGISTRATION) {
                    val stage = event.key.split(":").getOrNull(1)?.toIntOrNull() ?: 1
                    putExtra(EXTRA_REGISTRATION_STAGE, stage)
                }
            }
            val pendingIntent = PendingIntent.getBroadcast(
                app,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            scheduleAlarm(alarmManager, event.triggerAtMillis, pendingIntent)
            codes.add(requestCode)
        }
        ReminderAlarmStore.saveCodes(app, codes)
    }

    /**
     * Detects a real timetable change (added/removed/moved sessions) since the
     * last sync and records a calm in-app class change notice, resyncing all
     * class alarms from the new timetable. The first sync only stores a baseline.
     */
    private fun notifyTimetableChangeIfNeeded(
        context: Context,
        sections: List<SectionWithDetails>,
        preferences: UserPreferences,
        nowMillis: Long
    ) {
        val signature = sections
            .flatMap { section ->
                section.sessions.map { session ->
                    "${section.section.id}:${session.id}:${session.dayOfWeek}:" +
                        "${session.startTime}:${session.endTime}:${session.weekType}:${session.location}"
                }
            }
            .sorted()
            .joinToString("|")
            .hashCode()
            .toString()
        val prefs = context.getSharedPreferences(TIMETABLE_PREFS, Context.MODE_PRIVATE)
        val previous = prefs.getString(KEY_TIMETABLE_SIGNATURE, null)
        if (previous != signature) {
            prefs.edit().putString(KEY_TIMETABLE_SIGNATURE, signature).apply()
            val changed = previous != null
            if (changed &&
                preferences.notificationsEnabled &&
                preferences.isTermActive &&
                preferences.classNotificationsEnabled &&
                preferences.classNotifyOnTimetableChange
            ) {
                NotificationHistoryStore.get(context).add(
                    AppNotification(
                        id = "timetable-change:$previous:$signature",
                        category = NotificationCategory.CLASS,
                        title = "برنامهٔ کلاس‌ها به‌روزرسانی شد",
                        message = "زمان‌بندی کلاس‌ها تغییر کرده است؛ یادآوری‌ها بر اساس برنامهٔ جدید تنظیم شدند.",
                        timestampMillis = nowMillis,
                        scheduledTimeMillis = null,
                        relatedCourseId = null,
                        relatedExamId = null,
                        isRead = false,
                        deliveryStatus = DeliveryStatus.IN_APP_ONLY,
                        deepLink = NotificationDeepLinks.SCHEDULE
                    )
                )
            }
        }
    }

    private const val TIMETABLE_PREFS = "reminder_timetable_state"
    private const val KEY_TIMETABLE_SIGNATURE = "timetable_signature"

    private fun scheduleAlarm(
        alarmManager: AlarmManager,
        triggerAtMillis: Long,
        pendingIntent: PendingIntent
    ) {
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            alarmManager.canScheduleExactAlarms()
        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        } else {
            // No SCHEDULE_EXACT_ALARM permission: the system may batch this
            // while idle, which is preferable to requesting a special access.
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
    }

    private fun cancelScheduledAlarms(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val codes = ReminderAlarmStore.loadCodes(context)
        if (alarmManager != null) {
            val cancelIntent = Intent(context, ReminderAlarmReceiver::class.java)
                .setAction(ACTION_REMINDER)
            for (code in codes) {
                val existing = PendingIntent.getBroadcast(
                    context,
                    code,
                    cancelIntent,
                    PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
                )
                if (existing != null) {
                    alarmManager.cancel(existing)
                    existing.cancel()
                }
            }
        }
        ReminderAlarmStore.clear(context)
    }
}
