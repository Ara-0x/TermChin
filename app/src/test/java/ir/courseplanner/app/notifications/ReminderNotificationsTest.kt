package ir.courseplanner.app.notifications

import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.CourseSection
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.data.model.WeekType
import ir.courseplanner.app.data.preferences.UserPreferences
import ir.courseplanner.app.util.EpochTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.TimeZone

/** Wiring contract: two channels exist and reminder alarms schedule/cancel. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReminderNotificationsTest {

    private val context: Application = ApplicationProvider.getApplicationContext()
    private val tehran = TimeZone.getTimeZone("Asia/Tehran")

    @Test
    fun `ensureChannels creates separate class and exam channels`() {
        ReminderNotifications.ensureChannels(context)
        // Idempotent: Application already ensures them on create.
        ReminderNotifications.ensureChannels(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        assertTrue(manager.getNotificationChannel(CHANNEL_CLASS) != null)
        assertTrue(manager.getNotificationChannel(CHANNEL_EXAM) != null)
        assertEquals(ReminderKind.CLASS.channelId, CHANNEL_CLASS)
        assertEquals(ReminderKind.EXAM.channelId, CHANNEL_EXAM)
    }

    @Test
    fun `showReminder is a no-op without POST_NOTIFICATIONS permission`() {
        shadowOf(context).denyPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowManager = shadowOf(manager)

        ReminderNotifications.showReminder(
            context = context,
            kind = ReminderKind.CLASS,
            notificationId = 4242,
            title = "کلاس شیمی",
            body = "تا ۱۰ دقیقه دیگر شروع می‌شود"
        )

        assertEquals(0, shadowManager.size())
        assertTrue(!ReminderNotifications.hasNotificationPermission(context))
    }

    @Test
    fun `showReminder posts on the matching channel when permitted`() {
        shadowOf(context).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowManager = shadowOf(manager)
        assertTrue(ReminderNotifications.hasNotificationPermission(context))

        ReminderNotifications.showReminder(
            context = context,
            kind = ReminderKind.CLASS,
            notificationId = 4243,
            title = "کلاس شیمی",
            body = "تا ۱۰ دقیقه دیگر شروع می‌شود"
        )
        ReminderNotifications.showReminder(
            context = context,
            kind = ReminderKind.EXAM,
            notificationId = 4244,
            title = "امتحان ریاضی",
            body = "فردا ساعت ۰۹:۰۰"
        )

        val classNotification = shadowManager.getNotification(4243)
        assertTrue(classNotification != null)
        assertEquals(CHANNEL_CLASS, classNotification.channelId)
        assertEquals("کلاس شیمی", classNotification.extras.getCharSequence(android.app.Notification.EXTRA_TITLE).toString())
        assertEquals(
            "تا ۱۰ دقیقه دیگر شروع می‌شود",
            classNotification.extras.getCharSequence(android.app.Notification.EXTRA_TEXT).toString()
        )
        val examNotification = shadowManager.getNotification(4244)
        assertTrue(examNotification != null)
        assertEquals(CHANNEL_EXAM, examNotification.channelId)
    }

    @Test
    fun `showReminder respects system-level disabled notifications`() {
        shadowOf(context).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowManager = shadowOf(manager)
        shadowManager.setNotificationsEnabled(false)

        ReminderNotifications.showReminder(
            context = context,
            kind = ReminderKind.EXAM,
            notificationId = 4245,
            title = "امتحان ریاضی",
            body = "فردا ساعت ۰۹:۰۰"
        )

        assertEquals(0, shadowManager.size())
        assertTrue(!ReminderNotifications.hasNotificationPermission(context))
    }

    @Test
    fun `syncWith schedules upcoming reminders then cancels when disabled`() = runBlocking {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarm = shadowOf(alarmManager)
        val day = 20001L
        val start = EpochTime.localDateTimeMillis(day, 10 * 60, tehran)
        val preferences = UserPreferences(
            isTermActive = true,
            semesterStartEpochDay = day,
            notificationsEnabled = true,
            reminderLeadMinutes = 10
        )
        val sections = listOf(
            SectionWithDetails(
                section = CourseSection(id = 1, courseId = 1, sectionCode = "01", isEnrolled = true),
                course = Course(id = 1, code = "C1", name = "شیمی"),
                sessions = listOf(
                    ClassSession(
                        id = 10,
                        sectionId = 1,
                        dayOfWeek = 0,
                        startTime = "10:00",
                        endTime = "12:00",
                        location = "اتاق ۲",
                        weekType = WeekType.EVERY_WEEK
                    )
                )
            )
        )
        val events = ReminderSchedule.reminderEvents(
            sections = sections,
            preferences = preferences,
            nowMillis = EpochTime.localDateTimeMillis(day, 6 * 60, tehran),
            tz = tehran
        )

        ReminderScheduler.syncWith(
            context = context,
            sections = sections,
            preferences = preferences,
            nowMillis = EpochTime.localDateTimeMillis(day, 6 * 60, tehran),
            tz = tehran
        )
        assertEquals(events.size, shadowAlarm.scheduledAlarms.size)
        assertEquals(
            events.map { it.triggerAtMillis }.toSet(),
            shadowAlarm.scheduledAlarms.map { it.triggerAtTime }.toSet()
        )
        assertEquals(events.size, ReminderAlarmStore.loadCodes(context).size)

        ReminderScheduler.syncWith(
            context = context,
            sections = sections,
            preferences = preferences.copy(notificationsEnabled = false),
            nowMillis = EpochTime.localDateTimeMillis(day, 6 * 60, tehran),
            tz = tehran
        )
        assertTrue(shadowAlarm.scheduledAlarms.isEmpty())
        assertTrue(ReminderAlarmStore.loadCodes(context).isEmpty())
    }
}
