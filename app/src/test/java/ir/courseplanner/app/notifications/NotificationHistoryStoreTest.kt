package ir.courseplanner.app.notifications

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import ir.courseplanner.app.util.EpochTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.TimeZone

/** Persisted in-app notification history: unique ids, read state, clear and grouping helpers. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NotificationHistoryStoreTest {

    private lateinit var app: Application
    private lateinit var store: NotificationHistoryStore

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        store = NotificationHistoryStore.get(app)
        store.clear()
    }

    private fun notification(
        id: String,
        timestamp: Long,
        category: NotificationCategory = NotificationCategory.CLASS,
        read: Boolean = false,
        deepLink: String = NotificationDeepLinks.SCHEDULE
    ) = AppNotification(
        id = id,
        category = category,
        title = "عنوان $id",
        message = "پیام $id",
        timestampMillis = timestamp,
        scheduledTimeMillis = timestamp - 1000,
        relatedCourseId = 3L,
        relatedExamId = 4L,
        isRead = read,
        deliveryStatus = DeliveryStatus.DELIVERED,
        deepLink = deepLink
    )

    @Test
    fun `add dedupes by id keeps newest first and tracks unread count`() {
        assertTrue(store.add(notification("a", 1000L)))
        assertTrue(store.add(notification("b", 2000L)))
        assertTrue(store.add(notification("c", 1500L)))
        assertFalse("same event id must not duplicate", store.add(notification("a", 3000L)))

        assertEquals(listOf("b", "c", "a"), store.notifications.value.map { it.id })
        assertEquals(3, store.notifications.value.size)
        assertEquals(3, store.unreadCount)
    }

    @Test
    fun `mark read mark all read and clear update state`() {
        store.add(notification("a", 1000L))
        store.add(notification("b", 2000L))

        store.markRead("a")
        assertTrue(store.notifications.value.first { it.id == "a" }.isRead)
        assertFalse(store.notifications.value.first { it.id == "b" }.isRead)
        assertEquals(1, store.unreadCount)

        store.markAllRead()
        assertTrue(store.notifications.value.all { it.isRead })
        assertEquals(0, store.unreadCount)

        store.clear()
        assertTrue(store.notifications.value.isEmpty())
        assertEquals(0, store.unreadCount)
    }

    @Test
    fun `history entries survive json round trip with every field`() {
        val original = listOf(
            notification(
                id = "exam-reminder:7:1:20010",
                timestamp = 1_700_000_000_000L,
                category = NotificationCategory.EXAM,
                read = true,
                deepLink = NotificationDeepLinks.exam(9L)
            ).copy(deliveryStatus = DeliveryStatus.QUIET_HOURS)
        )
        val parsed = NotificationHistoryStore.parse(NotificationHistoryStore.serialize(original))
        assertEquals(original, parsed)
    }

    @Test
    fun `relative time and day grouping follow local clock`() {
        val tehran = TimeZone.getTimeZone("Asia/Tehran")
        val noon = EpochTime.localDateTimeMillis(20_001L, 12 * 60, tehran)
        assertEquals("هم‌اکنون", NotificationTimeFormat.relativeFa(noon - 10_000L, noon))
        assertEquals("۵ دقیقه پیش", NotificationTimeFormat.relativeFa(noon - 5 * 60_000L, noon))
        assertEquals("۳ ساعت پیش", NotificationTimeFormat.relativeFa(noon - 3 * 3_600_000L, noon))
        assertEquals("دیروز", NotificationTimeFormat.relativeFa(noon - 25 * 3_600_000L, noon))

        assertEquals("امروز", NotificationTimeFormat.groupFa(noon, noon))
        assertEquals(
            "دیروز",
            NotificationTimeFormat.groupFa(
                EpochTime.localDateTimeMillis(20_000L, 12 * 60, tehran),
                noon
            )
        )
        assertEquals(
            "پیش‌تر",
            NotificationTimeFormat.groupFa(
                EpochTime.localDateTimeMillis(19_990L, 12 * 60, tehran),
                noon
            )
        )
    }

    @Test
    fun `delivery store remembers fired keys without duplicates and can clear`() {
        ReminderDeliveryStore.clear(app)
        assertTrue(ReminderDeliveryStore.loadFiredKeys(app).isEmpty())
        ReminderDeliveryStore.markFired(app, "attendance:unrecorded:1")
        ReminderDeliveryStore.markFired(app, "attendance:unrecorded:1")
        ReminderDeliveryStore.markFired(app, "semester:milestone:1:20001:20071")
        assertEquals(
            setOf("attendance:unrecorded:1", "semester:milestone:1:20001:20071"),
            ReminderDeliveryStore.loadFiredKeys(app)
        )
        ReminderDeliveryStore.clear(app)
        assertTrue(ReminderDeliveryStore.loadFiredKeys(app).isEmpty())
    }
}
