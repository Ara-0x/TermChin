package ir.courseplanner.app.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import ir.courseplanner.app.MainActivity
import ir.courseplanner.app.R

/** The two independent notification channels required for class and exam reminders. */
enum class ReminderKind(val channelId: String) {
    CLASS(CHANNEL_CLASS),
    EXAM(CHANNEL_EXAM)
}

const val CHANNEL_CLASS = "class_reminders"
const val CHANNEL_EXAM = "exam_reminders"

object ReminderNotifications {

    private const val CHANNEL_CLASS_NAME = "یادآوری کلاس‌ها"
    private const val CHANNEL_CLASS_DESCRIPTION = "یادآوری پیش از شروع کلاس‌های هفتگی"
    private const val CHANNEL_EXAM_NAME = "یادآوری امتحان‌ها"
    private const val CHANNEL_EXAM_DESCRIPTION = "یادآوری شب قبل و پیش از شروع امتحان"

    /** Creates both channels idempotently; called from Application and receivers. */
    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        val classChannel = NotificationChannel(
            CHANNEL_CLASS,
            CHANNEL_CLASS_NAME,
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = CHANNEL_CLASS_DESCRIPTION
            enableVibration(true)
        }
        val examChannel = NotificationChannel(
            CHANNEL_EXAM,
            CHANNEL_EXAM_NAME,
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = CHANNEL_EXAM_DESCRIPTION
            enableVibration(true)
        }
        manager.createNotificationChannel(classChannel)
        manager.createNotificationChannel(examChannel)
    }

    /**
     * True only when the app may actually show notifications: runtime
     * POST_NOTIFICATIONS on Android 13+, and notifications not disabled for
     * the app in system settings.
     */
    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    /**
     * Posts one reminder notification on the channel that matches [kind].
     * Silently does nothing when notification permission is missing.
     */
    fun showReminder(
        context: Context,
        kind: ReminderKind,
        notificationId: Int,
        title: String,
        body: String
    ) {
        ensureChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return

        val openApp = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openApp,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, kind.channelId)
            .setSmallIcon(R.drawable.ic_stat_termchin)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        try {
            manager.notify(notificationId, notification)
        } catch (_: SecurityException) {
            // Permission revoked between the check and notify: nothing to show.
        }
    }
}
