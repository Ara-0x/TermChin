package ir.courseplanner.app.notifications

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import ir.courseplanner.app.data.preferences.PreferencesManager
import ir.courseplanner.app.util.EpochTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Alarm delivery contract: every fired reminder lands in the in-app history,
 * OS permission denial and quiet hours suppress only the system banner, sound/
 * vibration preferences are respected and deep links survive on the intent.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReminderAlarmReceiverTest {

    private lateinit var app: Application
    private lateinit var preferences: PreferencesManager
    private lateinit var history: NotificationHistoryStore

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        preferences = PreferencesManager(app)
        history = NotificationHistoryStore.get(app)
        history.clear()
        ReminderDeliveryStore.clear(app)
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        setPrefs { manager ->
            manager.setNotificationsEnabled(true)
            manager.setQuietHoursEnabled(false)
            manager.setNotificationSoundEnabled(true)
            manager.setNotificationVibrationEnabled(true)
        }
    }

    private fun setPrefs(block: (PreferencesManager) -> Unit) {
        block(preferences)
        val deadline = System.currentTimeMillis() + 4_000
        while (System.currentTimeMillis() < deadline) {
            // Wait for the DataStore-backed StateFlow to reflect the writes.
            if (preferences.preferences.value.notificationsEnabled) return
            Thread.sleep(20)
        }
    }

    private fun intent(
        key: String,
        kind: ReminderKind = ReminderKind.CLASS,
        notificationId: Int,
        deepLink: String = NotificationDeepLinks.course(5)
    ) = Intent(ReminderScheduler.ACTION_REMINDER).apply {
        putExtra(ReminderScheduler.EXTRA_KIND, kind.name)
        putExtra(ReminderScheduler.EXTRA_TITLE, "کلاس شیمی")
        putExtra(ReminderScheduler.EXTRA_BODY, "تا ۱۵ دقیقه دیگر شروع می‌شود")
        putExtra(ReminderScheduler.EXTRA_NOTIFICATION_ID, notificationId)
        putExtra(ReminderScheduler.EXTRA_KEY, key)
        putExtra(ReminderScheduler.EXTRA_DEEP_LINK, deepLink)
        putExtra(ReminderScheduler.EXTRA_CATEGORY, kind.category.key)
        putExtra(ReminderScheduler.EXTRA_RELATED_COURSE_ID, 5L)
        putExtra(ReminderScheduler.EXTRA_SCHEDULED_TIME, 1_700_000_000_000L)
    }

    private fun awaitNotification(key: String): AppNotification? {
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline) {
            val found = history.notifications.value.firstOrNull { it.id == key }
            if (found != null) return found
            Thread.sleep(25)
        }
        return null
    }

    @Test
    fun `permission denied records in-app notification with in-app-only status and posts nothing`() {
        shadowOf(app).denyPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val key = "class:1:10:20001"
        ReminderAlarmReceiver().onReceive(app, intent(key, notificationId = 5011))

        val entry = awaitNotification(key)
        assertNotNull("history entry must exist even without OS permission", entry)
        assertEquals(DeliveryStatus.IN_APP_ONLY, entry!!.deliveryStatus)
        assertEquals(NotificationCategory.CLASS, entry.category)
        assertEquals(NotificationDeepLinks.course(5), entry.deepLink)
        assertEquals(5L, entry.relatedCourseId)

        val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        assertNull(shadowOf(manager).getNotification(5011))
    }

    @Test
    fun `quiet hours suppress the system banner but keep the history entry`() {
        val nowMinutes = EpochTime.clockAt(System.currentTimeMillis()).minutesOfDay
        preferences.setQuietHoursStartMinutes(nowMinutes)
        preferences.setQuietHoursEndMinutes((nowMinutes + 1) % 1440)
        preferences.setQuietHoursEnabled(true)
        val deadline = System.currentTimeMillis() + 4_000
        while (System.currentTimeMillis() < deadline) {
            val current = preferences.preferences.value
            if (current.quietHoursEnabled &&
                current.quietHoursStartMinutes == nowMinutes &&
                current.quietHoursEndMinutes == ((nowMinutes + 1) % 1440)
            ) break
            Thread.sleep(20)
        }

        val key = "class:1:10:20002"
        ReminderAlarmReceiver().onReceive(app, intent(key, notificationId = 5012))

        val entry = awaitNotification(key)
        assertNotNull(entry)
        assertEquals(DeliveryStatus.QUIET_HOURS, entry!!.deliveryStatus)
        val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        assertNull(shadowOf(manager).getNotification(5012))
    }

    @Test
    fun `delivered reminder posts on the matching channel and keeps its deep link`() {
        val key = "exam-reminder:1:7:20010"
        ReminderAlarmReceiver().onReceive(
            app,
            intent(
                key = key,
                kind = ReminderKind.EXAM,
                notificationId = 5013,
                deepLink = NotificationDeepLinks.exam(9)
            )
        )

        val entry = awaitNotification(key)
        assertNotNull(entry)
        assertEquals(DeliveryStatus.DELIVERED, entry!!.deliveryStatus)
        assertEquals(NotificationCategory.EXAM, entry.category)
        assertEquals(NotificationDeepLinks.exam(9), entry.deepLink)

        val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val posted = shadowOf(manager).getNotification(5013)
        assertNotNull("permitted reminder should be posted", posted)
        assertEquals(CHANNEL_EXAM, posted.channelId)
        val savedIntent = shadowOf(posted.contentIntent).savedIntent
        assertEquals(
            NotificationDeepLinks.exam(9),
            savedIntent.getStringExtra(NotificationDeepLinks.EXTRA_DEEP_LINK)
        )
        assertTrue(ReminderDeliveryStore.loadFiredKeys(app).contains(key))
    }

    @Test
    fun `duplicate alarm delivery never duplicates the history entry`() {
        val key = "class:1:10:20003"
        val receiver = ReminderAlarmReceiver()
        receiver.onReceive(app, intent(key, notificationId = 5014))
        assertNotNull(awaitNotification(key))
        receiver.onReceive(app, intent(key, notificationId = 5014))
        Thread.sleep(150)
        assertEquals(1, history.notifications.value.count { it.id == key })
    }
}
