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
import ir.courseplanner.app.data.preferences.UserPreferences
import ir.courseplanner.app.data.preferences.isWithinQuietHours

/** Independent local notification channels for every reminder category. */
enum class ReminderKind(val channelId: String, val category: NotificationCategory) {
    CLASS(CHANNEL_CLASS, NotificationCategory.CLASS),
    EXAM(CHANNEL_EXAM, NotificationCategory.EXAM),
    REGISTRATION(CHANNEL_EXAM_REGISTRATION, NotificationCategory.SEMESTER),
    ATTENDANCE(CHANNEL_ATTENDANCE, NotificationCategory.ATTENDANCE),
    SEMESTER(CHANNEL_SEMESTER, NotificationCategory.SEMESTER)
}

const val CHANNEL_CLASS = "class_reminders"
const val CHANNEL_EXAM = "exam_reminders"
const val CHANNEL_EXAM_REGISTRATION = "exam_date_registration"
const val CHANNEL_ATTENDANCE = "attendance_reminders"
const val CHANNEL_SEMESTER = "semester_reminders"

/** Pure delivery decision: whether to post a system notification and its delivery status. */
data class DeliveryDecision(
    val postSystem: Boolean,
    val silent: Boolean,
    val status: DeliveryStatus
)

object NotificationDeliveryPolicy {
    fun decide(
        preferences: UserPreferences,
        minutesOfDay: Int,
        hasSystemPermission: Boolean,
        systemNotificationsEnabled: Boolean = true
    ): DeliveryDecision {
        if (!preferences.notificationsEnabled) {
            return DeliveryDecision(postSystem = false, silent = true, status = DeliveryStatus.IN_APP_ONLY)
        }
        if (!hasSystemPermission || !systemNotificationsEnabled) {
            return DeliveryDecision(postSystem = false, silent = true, status = DeliveryStatus.IN_APP_ONLY)
        }
        if (preferences.quietHoursEnabled && isWithinQuietHours(
                minutesOfDay,
                preferences.quietHoursStartMinutes,
                preferences.quietHoursEndMinutes
            )
        ) {
            return DeliveryDecision(postSystem = false, silent = true, status = DeliveryStatus.QUIET_HOURS)
        }
        val silent = !preferences.notificationSoundEnabled && !preferences.notificationVibrationEnabled
        return DeliveryDecision(
            postSystem = true,
            silent = silent,
            status = if (silent) DeliveryStatus.SILENCED else DeliveryStatus.DELIVERED
        )
    }
}

object ReminderNotifications {

    private const val CHANNEL_CLASS_NAME = "یادآوری کلاس‌ها"
    private const val CHANNEL_CLASS_DESCRIPTION = "یادآوری پیش از شروع کلاس‌های هفتگی"
    private const val CHANNEL_EXAM_NAME = "یادآوری امتحان‌ها"
    private const val CHANNEL_EXAM_DESCRIPTION = "یادآوری ۷، ۳ و ۱ روز مانده به امتحان و پیش از شروع آن"
    private const val CHANNEL_REGISTRATION_NAME = "ثبت تاریخ امتحانات"
    private const val CHANNEL_REGISTRATION_DESCRIPTION = "یادآوری نزدیک شدن به پایان ترم برای ثبت تاریخ امتحان‌ها"
    private const val CHANNEL_ATTENDANCE_NAME = "یادآوری حضور و غیاب"
    private const val CHANNEL_ATTENDANCE_DESCRIPTION = "یادآوری جلسات ثبت‌نشده و هشدار سقف غیبت"
    private const val CHANNEL_SEMESTER_NAME = "یادآوری‌های ترم"
    private const val CHANNEL_SEMESTER_DESCRIPTION = "نقاط عطف ترم و ثبت تاریخ امتحانات"

    /** Creates all channels idempotently; called from Application and receivers. */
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
        val registrationChannel = NotificationChannel(
            CHANNEL_EXAM_REGISTRATION,
            CHANNEL_REGISTRATION_NAME,
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = CHANNEL_REGISTRATION_DESCRIPTION
            enableVibration(true)
        }
        val attendanceChannel = NotificationChannel(
            CHANNEL_ATTENDANCE,
            CHANNEL_ATTENDANCE_NAME,
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = CHANNEL_ATTENDANCE_DESCRIPTION
            enableVibration(true)
        }
        val semesterChannel = NotificationChannel(
            CHANNEL_SEMESTER,
            CHANNEL_SEMESTER_NAME,
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = CHANNEL_SEMESTER_DESCRIPTION
            enableVibration(true)
        }
        manager.createNotificationChannel(classChannel)
        manager.createNotificationChannel(examChannel)
        manager.createNotificationChannel(registrationChannel)
        manager.createNotificationChannel(attendanceChannel)
        manager.createNotificationChannel(semesterChannel)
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
        body: String,
        deepLink: String = NotificationDeepLinks.forKind(kind),
        silent: Boolean = false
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
            putExtra(NotificationDeepLinks.EXTRA_DEEP_LINK, deepLink)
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
            .setSilent(silent)
            .build()
        try {
            manager.notify(notificationId, notification)
        } catch (_: SecurityException) {
            // Permission revoked between the check and notify: nothing to show.
        }
    }
}
