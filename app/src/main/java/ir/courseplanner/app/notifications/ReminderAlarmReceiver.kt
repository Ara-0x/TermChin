package ir.courseplanner.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import ir.courseplanner.app.data.preferences.PreferencesManager
import ir.courseplanner.app.widget.ScheduleWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Receives a scheduled class/exam reminder, posts the matching notification
 * and rolls the schedule forward (which also refreshes the home-screen widgets).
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
        val app = context.applicationContext

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val prefManager = PreferencesManager(app)
                val preferences = prefManager.currentPreferences()
                if (preferences.notificationsEnabled && preferences.isTermActive) {
                    ReminderNotifications.showReminder(
                        context = app,
                        kind = kind,
                        notificationId = notificationId,
                        title = title,
                        body = body
                    )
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
}
