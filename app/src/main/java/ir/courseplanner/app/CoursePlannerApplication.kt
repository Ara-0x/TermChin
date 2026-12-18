package ir.courseplanner.app

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import ir.courseplanner.app.notifications.ReminderNotifications

@HiltAndroidApp
class CoursePlannerApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        // Channels are created at process start so reminders can be posted
        // even when only a receiver/widget woke the process (never a dialog).
        ReminderNotifications.ensureChannels(this)
    }
}
