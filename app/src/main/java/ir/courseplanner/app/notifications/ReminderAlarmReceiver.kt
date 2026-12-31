package ir.courseplanner.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import ir.courseplanner.app.data.preferences.PreferencesManager
import ir.courseplanner.app.data.preferences.UserPreferences
import ir.courseplanner.app.util.EpochTime
import ir.courseplanner.app.widget.ScheduleWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Receives a scheduled reminder, applies the centralized delivery policy
 * (permission, quiet hours, sound/vibration), records it in the shared history,
 * posts the system notification when allowed and rolls the schedule forward
 * (which also refreshes every home-screen widget).
 */
class ReminderAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ReminderScheduler.ACTION_REMINDER) return
        val kind = ReminderKind.values().firstOrNull {
            it.name == intent.getStringExtra(ReminderScheduler.EXTRA_KIND)
        } ?: return
        val title = intent.getStringExtra(ReminderScheduler.EXTRA_TITLE) ?: return
        val body = intent.getStringExtra(ReminderScheduler.EXTRA_BODY).orEmpty()
        val notificationId = intent.getIntExtra(ReminderScheduler.EXTRA_NOTIFICATION_ID, 0)
        val registrationStage =
            intent.getIntExtra(ReminderScheduler.EXTRA_REGISTRATION_STAGE, 0)
        val key = intent.getStringExtra(ReminderScheduler.EXTRA_KEY).orEmpty()
        val deepLink = intent.getStringExtra(ReminderScheduler.EXTRA_DEEP_LINK)
            ?.takeIf { it.isNotBlank() }
            ?: NotificationDeepLinks.forKind(kind)
        val category = NotificationCategory.fromKey(
            intent.getStringExtra(ReminderScheduler.EXTRA_CATEGORY)
        ).takeIf { intent.hasExtra(ReminderScheduler.EXTRA_CATEGORY) } ?: kind.category
        val courseId = if (intent.hasExtra(ReminderScheduler.EXTRA_RELATED_COURSE_ID)) {
            intent.getLongExtra(ReminderScheduler.EXTRA_RELATED_COURSE_ID, 0L).takeIf { it > 0L }
        } else null
        val examId = if (intent.hasExtra(ReminderScheduler.EXTRA_RELATED_EXAM_ID)) {
            intent.getLongExtra(ReminderScheduler.EXTRA_RELATED_EXAM_ID, 0L).takeIf { it > 0L }
        } else null
        val scheduledTime = intent.getLongExtra(ReminderScheduler.EXTRA_SCHEDULED_TIME, 0L)
            .takeIf { it > 0L }
        val app = context.applicationContext

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val prefManager = PreferencesManager(app)
                val preferences = prefManager.currentPreferences()
                if (preferences.notificationsEnabled &&
                    preferences.isTermActive &&
                    categoryEnabled(preferences, kind)
                ) {
                    val nowMillis = System.currentTimeMillis()
                    val clock = EpochTime.clockAt(nowMillis)
                    val hasPermission = ReminderNotifications.hasNotificationPermission(app)
                    val decision = NotificationDeliveryPolicy.decide(
                        preferences = preferences,
                        minutesOfDay = clock.minutesOfDay,
                        hasSystemPermission = hasPermission
                    )
                    if (decision.postSystem) {
                        ReminderNotifications.showReminder(
                            context = app,
                            kind = kind,
                            notificationId = notificationId,
                            title = title,
                            body = body,
                            deepLink = deepLink,
                            silent = decision.silent
                        )
                    }
                    NotificationHistoryStore.get(app).add(
                        AppNotification(
                            id = key.ifBlank { "reminder:$notificationId" },
                            category = category,
                            title = title,
                            message = body,
                            timestampMillis = nowMillis,
                            scheduledTimeMillis = scheduledTime,
                            relatedCourseId = courseId,
                            relatedExamId = examId,
                            isRead = false,
                            deliveryStatus = decision.status,
                            deepLink = deepLink
                        )
                    )
                    ReminderDeliveryStore.markFired(app, key)
                    if (kind == ReminderKind.REGISTRATION && registrationStage > 0) {
                        prefManager.markExamRegistrationReminderNotified(registrationStage)
                    }
                }
                ReminderScheduler.sync(app)
                ScheduleWidgetUpdater.updateAll(app)
            } catch (e: Exception) {
                Log.e("ReminderAlarmReceiver", "Failed to handle reminder", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun categoryEnabled(preferences: UserPreferences, kind: ReminderKind): Boolean =
        when (kind) {
            ReminderKind.CLASS -> preferences.classNotificationsEnabled
            ReminderKind.EXAM -> preferences.examNotificationsEnabled
            ReminderKind.REGISTRATION ->
                preferences.semesterNotificationsEnabled &&
                    preferences.semesterMissingExamReminderEnabled &&
                    preferences.examRegistrationReminderEnabled
            ReminderKind.ATTENDANCE -> preferences.attendanceNotificationsEnabled
            ReminderKind.SEMESTER -> preferences.semesterNotificationsEnabled
        }
}
