package ir.courseplanner.app.notifications

import android.content.Context
import ir.courseplanner.app.util.EpochTime
import ir.courseplanner.app.util.JalaliDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.WeakHashMap
import java.util.concurrent.Executors

/** Categories shown as filters in the in-app Notification Center. */
enum class NotificationCategory(val key: String, val titleFa: String) {
    CLASS("class", "کلاس‌ها"),
    EXAM("exam", "امتحان‌ها"),
    ATTENDANCE("attendance", "حضور و غیاب"),
    SEMESTER("semester", "ترم");

    companion object {
        fun fromKey(key: String?): NotificationCategory =
            values().firstOrNull { it.key == key } ?: CLASS
    }
}

/** What happened when a reminder fired, kept on every history record. */
enum class DeliveryStatus(val key: String) {
    DELIVERED("delivered"),
    IN_APP_ONLY("in_app_only"),
    QUIET_HOURS("quiet_hours"),
    SILENCED("silenced");

    companion object {
        fun fromKey(key: String?): DeliveryStatus =
            values().firstOrNull { it.key == key } ?: DELIVERED
    }
}

/** One persisted notification-center entry. */
data class AppNotification(
    val id: String,
    val category: NotificationCategory,
    val title: String,
    val message: String,
    val timestampMillis: Long,
    val scheduledTimeMillis: Long? = null,
    val relatedCourseId: Long? = null,
    val relatedExamId: Long? = null,
    val isRead: Boolean = false,
    val deliveryStatus: DeliveryStatus = DeliveryStatus.DELIVERED,
    val deepLink: String = NotificationDeepLinks.HOME
)

/** Stable deep-link targets understood by [ir.courseplanner.app.MainActivity]. */
object NotificationDeepLinks {
    const val EXTRA_DEEP_LINK = "extra_notification_deep_link"

    const val HOME = "home"
    const val SCHEDULE = "schedule"
    const val EXAMS = "exams"
    const val EXAM_ADD = "exams_add"
    const val ATTENDANCE = "attendance"
    const val NOTIFICATIONS = "notifications"
    const val COURSES = "courses"

    private const val PREFIX_COURSE = "course:"
    private const val PREFIX_EXAM = "exam:"

    fun course(courseId: Long): String = "$PREFIX_COURSE$courseId"
    fun exam(examId: Long): String = "$PREFIX_EXAM$examId"

    fun courseId(deepLink: String): Long? =
        if (deepLink.startsWith(PREFIX_COURSE)) deepLink.removePrefix(PREFIX_COURSE).toLongOrNull()
        else null

    fun examId(deepLink: String): Long? =
        if (deepLink.startsWith(PREFIX_EXAM)) deepLink.removePrefix(PREFIX_EXAM).toLongOrNull()
        else null

    /** Default destination for each reminder kind when the event carries no explicit link. */
    fun forKind(kind: ReminderKind): String = when (kind) {
        ReminderKind.CLASS -> SCHEDULE
        ReminderKind.EXAM -> EXAMS
        ReminderKind.REGISTRATION -> EXAM_ADD
        ReminderKind.ATTENDANCE -> ATTENDANCE
        ReminderKind.SEMESTER -> HOME
    }

    fun forCategory(category: NotificationCategory): String = when (category) {
        NotificationCategory.CLASS -> SCHEDULE
        NotificationCategory.EXAM -> EXAMS
        NotificationCategory.ATTENDANCE -> ATTENDANCE
        NotificationCategory.SEMESTER -> HOME
    }
}

/**
 * Local, file-backed notification history shared by the alarm receiver and the
 * in-app Notification Center. Newest entries come first; ids are unique, so a
 * repeated delivery of the same event never duplicates a row.
 */
class NotificationHistoryStore private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val file = File(appContext.filesDir, FILE_NAME)
    private val writer = Executors.newSingleThreadExecutor()
    private val _notifications = MutableStateFlow(loadFromDisk())
    val notifications: StateFlow<List<AppNotification>> = _notifications.asStateFlow()

    val unreadCount: Int get() = _notifications.value.count { !it.isRead }

    /**
     * Adds [notification] unless an entry with the same id already exists, so
     * alarm retries/resyncs stay duplicate-free. Returns true when inserted.
     */
    @Synchronized
    fun add(notification: AppNotification): Boolean {
        val current = _notifications.value
        if (current.any { it.id == notification.id }) return false
        val next = (listOf(notification) + current)
            .sortedByDescending { it.timestampMillis }
            .take(MAX_ENTRIES)
        _notifications.value = next
        persist(next)
        return true
    }

    @Synchronized
    fun markRead(id: String) {
        val next = _notifications.value.map { if (it.id == id) it.copy(isRead = true) else it }
        if (next == _notifications.value) return
        _notifications.value = next
        persist(next)
    }

    @Synchronized
    fun markUnread(id: String) {
        val next = _notifications.value.map { if (it.id == id) it.copy(isRead = false) else it }
        if (next == _notifications.value) return
        _notifications.value = next
        persist(next)
    }

    @Synchronized
    fun markAllRead() {
        val next = _notifications.value.map { it.copy(isRead = true) }
        if (next == _notifications.value) return
        _notifications.value = next
        persist(next)
    }

    @Synchronized
    fun clear() {
        if (_notifications.value.isEmpty()) return
        _notifications.value = emptyList()
        persist(emptyList())
    }

    private fun persist(list: List<AppNotification>) {
        val payload = serialize(list)
        writer.execute {
            try {
                val tmp = File(appContext.filesDir, "$FILE_NAME.tmp")
                tmp.writeText(payload, Charsets.UTF_8)
                if (!tmp.renameTo(file)) {
                    file.writeText(payload, Charsets.UTF_8)
                    tmp.delete()
                }
            } catch (_: Exception) {
                // History is best-effort; a failed write must never crash a broadcast.
            }
        }
    }

    private fun loadFromDisk(): List<AppNotification> {
        if (!file.exists()) return emptyList()
        return try {
            parse(file.readText(Charsets.UTF_8))
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        private const val FILE_NAME = "notification_history.json"
        private const val MAX_ENTRIES = 100
        private val cache = WeakHashMap<Context, NotificationHistoryStore>()

        fun get(context: Context): NotificationHistoryStore {
            val key = context.applicationContext ?: context
            return synchronized(cache) {
                cache.getOrPut(key) { NotificationHistoryStore(key) }
            }
        }

        internal fun serialize(list: List<AppNotification>): String {
            val arr = JSONArray()
            for (n in list) {
                arr.put(
                    JSONObject().apply {
                        put("id", n.id)
                        put("category", n.category.key)
                        put("title", n.title)
                        put("message", n.message)
                        put("timestampMillis", n.timestampMillis)
                        n.scheduledTimeMillis?.let { put("scheduledTimeMillis", it) }
                        n.relatedCourseId?.let { put("relatedCourseId", it) }
                        n.relatedExamId?.let { put("relatedExamId", it) }
                        put("isRead", n.isRead)
                        put("deliveryStatus", n.deliveryStatus.key)
                        put("deepLink", n.deepLink)
                    }
                )
            }
            return arr.toString()
        }

        internal fun parse(raw: String): List<AppNotification> {
            val arr = JSONArray(raw)
            val out = ArrayList<AppNotification>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id")
                if (id.isBlank()) continue
                out.add(
                    AppNotification(
                        id = id,
                        category = NotificationCategory.fromKey(o.optString("category")),
                        title = o.optString("title"),
                        message = o.optString("message"),
                        timestampMillis = o.optLong("timestampMillis", 0L),
                        scheduledTimeMillis = if (o.has("scheduledTimeMillis")) {
                            o.optLong("scheduledTimeMillis")
                        } else null,
                        relatedCourseId = if (o.has("relatedCourseId")) {
                            o.optLong("relatedCourseId")
                        } else null,
                        relatedExamId = if (o.has("relatedExamId")) {
                            o.optLong("relatedExamId")
                        } else null,
                        isRead = o.optBoolean("isRead", false),
                        deliveryStatus = DeliveryStatus.fromKey(o.optString("deliveryStatus")),
                        deepLink = o.optString("deepLink").ifBlank { NotificationDeepLinks.HOME }
                    )
                )
            }
            return out.sortedByDescending { it.timestampMillis }
        }
    }
}

/** Remembers event keys that already fired, so a resync never re-notifies the same condition. */
object ReminderDeliveryStore {
    private const val PREFS_NAME = "reminder_delivery_state"
    private const val KEY_FIRED = "fired_event_keys"
    private const val MAX_KEYS = 600

    fun loadFiredKeys(context: Context): Set<String> {
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getStringSet(KEY_FIRED, emptySet())
            .orEmpty()
            .toSet()
    }

    fun markFired(context: Context, key: String) {
        if (key.isBlank()) return
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val current = prefs.getStringSet(KEY_FIRED, emptySet()).orEmpty().toMutableSet()
        if (!current.add(key)) return
        // Keep the store bounded: drop oldest-looking keys when it grows too large.
        while (current.size > MAX_KEYS) current.remove(current.first())
        prefs.edit().putStringSet(KEY_FIRED, current).apply()
    }

    fun clear(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_FIRED)
            .apply()
    }
}

/** Small formatting helpers shared by widget/notification UI (pure, testable). */
object NotificationTimeFormat {
    fun relativeFa(timestampMillis: Long, nowMillis: Long): String {
        val diff = (nowMillis - timestampMillis).coerceAtLeast(0L)
        val minutes = diff / 60_000L
        return when {
            minutes < 1 -> "هم‌اکنون"
            minutes < 60 -> "${JalaliDate.toFaDigits(minutes.toInt())} دقیقه پیش"
            minutes < 24 * 60 -> "${JalaliDate.toFaDigits((minutes / 60).toInt())} ساعت پیش"
            minutes < 48 * 60 -> "دیروز"
            else -> {
                val day = EpochTime.clockAt(timestampMillis).epochDay
                val ymd = JalaliDate.fromEpochDay(day)
                if (ymd == null) "${JalaliDate.toFaDigits((minutes / (24 * 60)).toInt())} روز پیش"
                else "${JalaliDate.toFaDigits(ymd.day)} ${JalaliDate.monthNameFa(ymd.month)}"
            }
        }
    }

    /** Groups history into «امروز», «دیروز» and «پیش‌تر» by the local epoch day. */
    fun groupFa(timestampMillis: Long, nowMillis: Long): String {
        val day = EpochTime.clockAt(timestampMillis).epochDay
        val today = EpochTime.clockAt(nowMillis).epochDay
        return when (today - day) {
            0L -> "امروز"
            1L -> "دیروز"
            else -> "پیش‌تر"
        }
    }
}
