package ir.courseplanner.app.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import ir.courseplanner.app.data.local.AppDatabase
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.data.preferences.PreferencesManager
import ir.courseplanner.app.data.preferences.UserPreferences
import ir.courseplanner.app.engine.ExamWithCourse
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

    private const val BASE_REQUEST_CODE = 4100

    /** Reads current preferences + enrolled sections/exams off the main thread and resyncs. */
    suspend fun sync(context: Context) {
        val app = context.applicationContext
        val preferences = PreferencesManager(app).currentPreferences()
        var sections: List<SectionWithDetails> = emptyList()
        var exams: List<ExamWithCourse> = emptyList()
        var activeCourses: List<Course> = emptyList()
        if (preferences.notificationsEnabled && preferences.isTermActive) {
            val db = AppDatabase.getDatabase(app)
            sections = db.sectionDao().getEnrolledSectionsOnce()
            val allCourses = db.courseDao().getAllCoursesOnce()
            activeCourses = allCourses.filter { !it.isArchived }
            val courseById = allCourses.associateBy { it.id }
            exams = db.examDao().getAllExamsOnce().mapNotNull { exam ->
                courseById[exam.courseId]?.let { course -> ExamWithCourse(exam, course) }
            }
        }
        syncWith(app, sections, preferences, exams = exams, activeCourses = activeCourses)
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
        activeCourses: List<Course> = emptyList()
    ) {
        val app = context.applicationContext
        cancelScheduledAlarms(app)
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
            activeCourses = activeCourses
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
