package ir.courseplanner.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataMigration
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

enum class AppColorTheme(
    val id: String,
    val titleFa: String
) {
    INDIGO(
        id = "indigo",
        titleFa = "لاجوردی",
    ),
    EMERALD(
        id = "emerald",
        titleFa = "زمردی",
    ),
    VIOLET(
        id = "violet",
        titleFa = "ارغوانی",
    ),
    AMBER(
        id = "amber",
        titleFa = "کهربایی",
    ),
    OCEAN(
        id = "ocean",
        titleFa = "فیروزه‌ای",
    ),
    ROSE(
        id = "rose",
        titleFa = "گل‌بهی",
    ),
    SLATE(
        id = "slate",
        titleFa = "خاکستری",
    ),
    MIDNIGHT(
        id = "midnight",
        titleFa = "نیمه‌شب",
    );

    companion object {
        fun fromId(id: String?): AppColorTheme {
            return values().find { it.id == id } ?: INDIGO
        }
    }
}

enum class ThemeMode(val id: String, val titleFa: String) {
    // Short labels: the three chips share one row, and a long label used to
    // wrap onto a second line and make the selected chip taller than its peers.
    SYSTEM("system", "خودکار"),
    LIGHT("light", "روشن"),
    DARK("dark", "تاریک");

    companion object {
        fun fromId(id: String?): ThemeMode {
            return values().find { it.id == id } ?: SYSTEM
        }
    }
}

enum class TimetableDensity(val id: String, val titleFa: String, val slotHeightDp: Int) {
    COMPACT("compact", "فشرده", 46),
    STANDARD("standard", "استاندارد", 58),
    SPACIOUS("spacious", "گسترده", 70);

    companion object {
        fun fromId(id: String?): TimetableDensity {
            return values().find { it.id == id } ?: STANDARD
        }
    }
}

data class UserPreferences(
    val theme: AppColorTheme = AppColorTheme.INDIGO,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val studentName: String = "",
    val major: String = "",
    val semesterName: String = "نیم‌سال اول ۱۴۰۳-۱۴۰۴",
    val creditTarget: Int = 20,
    val showThursday: Boolean = true,
    val timetableDensity: TimetableDensity = TimetableDensity.STANDARD,
    /**
     * First day of university classes as epoch day (days since 1970-01-01).
     * Academic even/odd weeks are counted from here. Null = not set yet, so
     * the app must not guess the current week parity.
     */
    val semesterStartEpochDay: Long? = null,
    /** University convention: is week 1 (first 7 days) an odd week? Default true. */
    val firstWeekIsOdd: Boolean = true,
    /**
     * Length of the academic term in weeks. Drives both the Home semester
     * timeline and the attendance session horizon, so it is never hardcoded.
     */
    val semesterWeeks: Int = DEFAULT_SEMESTER_WEEKS,
    /**
     * How many absences are tolerated before the app warns. A single global
     * value (not per course) keeps the rule simple and editable in Settings.
     */
    val absenceLimit: Int = 3,
    /**
     * Whether the current term is still running. Ending a term archives it and
     * sets this to false; the Home screen then offers «شروع ترم جدید».
     * Defaults to true so existing installs stay exactly as they were.
     */
    val isTermActive: Boolean = true,
    /** Per-device opt-in for local class/exam reminder notifications. */
    val notificationsEnabled: Boolean = false,
    /** Minutes before class start to remind; one of [REMINDER_LEAD_OPTIONS_MINUTES]. */
    val reminderLeadMinutes: Int = 15,
    // ---- Exam center reminders ----
    /** Global default for the 7-days-before exam reminder. */
    val examReminder7DaysEnabled: Boolean = true,
    /** Global default for the 3-days-before exam reminder. */
    val examReminder3DaysEnabled: Boolean = true,
    /** Global default for the 1-day-before exam reminder. */
    val examReminder1DayEnabled: Boolean = true,
    /** Local time (minutes since midnight) of exam day reminders (default 12:00). */
    val examReminderTimeMinutes: Int = DEFAULT_EXAM_REMINDER_TIME_MINUTES,
    /** Whether the smart end-of-semester exam-date registration reminder is on. */
    val examRegistrationReminderEnabled: Boolean = true,
    /** Semester progress percent for the first registration reminder (default 70). */
    val examRegistrationFirstThresholdPercent: Int = DEFAULT_EXAM_REGISTRATION_FIRST_THRESHOLD_PERCENT,
    /** Semester progress percent for the single follow-up reminder (default 80). */
    val examRegistrationFollowUpThresholdPercent: Int = DEFAULT_EXAM_REGISTRATION_FOLLOW_UP_THRESHOLD_PERCENT,
    /** User dismissed the first registration reminder. */
    val examRegistrationFirstDismissed: Boolean = false,
    /** Local notification for the first registration reminder was posted. */
    val examRegistrationFirstNotified: Boolean = false,
    /** User dismissed the follow-up registration reminder. */
    val examRegistrationFollowUpDismissed: Boolean = false,
    /** Local notification for the follow-up registration reminder was posted. */
    val examRegistrationFollowUpNotified: Boolean = false,
    /** Last selected Exams page view: [EXAM_VIEW_MODE_CALENDAR] or [EXAM_VIEW_MODE_LIST]. */
    val examViewMode: String = DEFAULT_EXAM_VIEW_MODE,
    // ---- Centralized notification preferences (v2.26) ----
    /** Suppress system notifications during the configured quiet window (in-app history still records them). */
    val quietHoursEnabled: Boolean = false,
    /** Quiet-hours start, minutes since local midnight (default 22:00). */
    val quietHoursStartMinutes: Int = DEFAULT_QUIET_HOURS_START_MINUTES,
    /** Quiet-hours end, minutes since local midnight (default 07:00). */
    val quietHoursEndMinutes: Int = DEFAULT_QUIET_HOURS_END_MINUTES,
    /** Play notification sound for reminders. */
    val notificationSoundEnabled: Boolean = true,
    /** Vibrate for reminders. */
    val notificationVibrationEnabled: Boolean = true,
    /** Enable class reminders. */
    val classNotificationsEnabled: Boolean = true,
    /** Remind when the timetable changes a class time/date. */
    val classNotifyOnTimetableChange: Boolean = true,
    /** Enable exam reminders (exam center 7/3/1 + night-before/day-of). */
    val examNotificationsEnabled: Boolean = true,
    /** Enable attendance reminders. */
    val attendanceNotificationsEnabled: Boolean = true,
    /** Remind about completed sessions that still have no attendance decision. */
    val attendanceMissingRecordReminderEnabled: Boolean = true,
    /** Warn when the configured absence limit is approached/reached/exceeded. */
    val attendanceAbsenceLimitReminderEnabled: Boolean = true,
    /** Enable semester reminders. */
    val semesterNotificationsEnabled: Boolean = true,
    /** Milestone reminders during the term (halfway / near end). */
    val semesterMilestoneReminderEnabled: Boolean = true,
    /** Missing-exam-date registration reminders at ~70% and one follow-up at ~80%. */
    val semesterMissingExamReminderEnabled: Boolean = true
)

const val DEFAULT_QUIET_HOURS_START_MINUTES = 22 * 60
const val DEFAULT_QUIET_HOURS_END_MINUTES = 7 * 60

/** A quiet-hours window may wrap midnight (22:00–07:00). Start == end means always quiet. */
fun isWithinQuietHours(minutesOfDay: Int, startMinutes: Int, endMinutes: Int): Boolean {
    val m = minutesOfDay.coerceIn(0, 1439)
    val s = startMinutes.coerceIn(0, 1439)
    val e = endMinutes.coerceIn(0, 1439)
    return when {
        s == e -> true
        s < e -> m in s until e
        else -> m >= s || m < e
    }
}

const val DEFAULT_EXAM_REMINDER_TIME_MINUTES = 12 * 60
const val DEFAULT_EXAM_REGISTRATION_FIRST_THRESHOLD_PERCENT = 70
const val DEFAULT_EXAM_REGISTRATION_FOLLOW_UP_THRESHOLD_PERCENT = 80
const val MIN_EXAM_REGISTRATION_THRESHOLD_PERCENT = 1
const val MAX_EXAM_REGISTRATION_THRESHOLD_PERCENT = 99
const val EXAM_VIEW_MODE_CALENDAR = "calendar"
const val EXAM_VIEW_MODE_LIST = "list"
const val DEFAULT_EXAM_VIEW_MODE = EXAM_VIEW_MODE_CALENDAR

fun normalizeMinutesOfDay(minutes: Int, default: Int): Int =
    if (minutes in 0..1439) minutes else default

fun normalizeExamRegistrationThreshold(percent: Int, default: Int): Int =
    if (percent in MIN_EXAM_REGISTRATION_THRESHOLD_PERCENT..MAX_EXAM_REGISTRATION_THRESHOLD_PERCENT) {
        percent
    } else {
        default
    }

fun normalizeExamViewMode(mode: String?): String =
    if (mode == EXAM_VIEW_MODE_LIST) EXAM_VIEW_MODE_LIST else EXAM_VIEW_MODE_CALENDAR

/** The only selectable lead times for class and day-of exam reminders. */
val REMINDER_LEAD_OPTIONS_MINUTES: List<Int> = listOf(10, 15, 30)

/** Any stored/imported value outside the allowed options falls back to 15 minutes. */
fun normalizeReminderLeadMinutes(minutes: Int): Int {
    return if (minutes in REMINDER_LEAD_OPTIONS_MINUTES) minutes else 15
}

/** Default academic term length (weeks) for fresh installs and older backups. */
const val DEFAULT_SEMESTER_WEEKS = 16
const val MIN_SEMESTER_WEEKS = 1
const val MAX_SEMESTER_WEEKS = 30

/** Keeps a stored/imported term length inside the meaningful 1..30 week range. */
fun normalizeSemesterWeeks(weeks: Int): Int {
    return weeks.coerceIn(MIN_SEMESTER_WEEKS, MAX_SEMESTER_WEEKS)
}

private const val DATASTORE_NAME = "planner_user_prefs"

/**
 * One DataStore per application context.
 *
 * This used to be the `preferencesDataStore` delegate, which caches a single
 * DataStore for the whole JVM. That is fine in the app (one application, one
 * manager) but wrong under Robolectric: every test method gets a fresh
 * Application with a fresh data directory while the delegate kept returning a
 * DataStore bound to the first method's now-stale directory — writes then hung
 * forever. Keying by context keeps the one-instance-per-file promise for a real
 * app and gives every test a DataStore it actually owns.
 */
private val dataStoreCache = java.util.WeakHashMap<Context, DataStore<Preferences>>()

private fun Context.plannerDataStore(): DataStore<Preferences> = synchronized(dataStoreCache) {
    val key = applicationContext ?: this
    dataStoreCache.getOrPut(key) {
        PreferenceDataStoreFactory.create(
            migrations = listOf<DataMigration<Preferences>>(
                // One-time upgrade path: existing installs keep their SharedPreferences values.
                SharedPreferencesMigration(key, DATASTORE_NAME)
            ),
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
            produceFile = { key.preferencesDataStoreFile(DATASTORE_NAME) }
        )
    }
}

@Singleton
class PreferencesManager @Inject constructor(
    @ApplicationContext context: Context
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val dataStore = context.plannerDataStore()

    val preferences: StateFlow<UserPreferences> = dataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { it.toUserPreferences() }
        .stateIn(scope, SharingStarted.Eagerly, UserPreferences())

    private fun update(block: suspend (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        scope.launch { dataStore.edit(block) }
    }

    fun setColorTheme(theme: AppColorTheme) {
        update { it[KEY_THEME] = theme.id }
    }

    fun setThemeMode(mode: ThemeMode) {
        update { it[KEY_THEME_MODE] = mode.id }
    }

    fun setStudentProfile(name: String, major: String, semester: String) {
        update {
            it[KEY_STUDENT_NAME] = name.trim()
            it[KEY_MAJOR] = major.trim()
            it[KEY_SEMESTER_NAME] = semester.trim().ifBlank { DEFAULT_SEMESTER }
        }
    }

    fun setCreditTarget(target: Int) {
        update { it[KEY_CREDIT_TARGET] = target.coerceIn(10, 30) }
    }

    fun setShowThursday(show: Boolean) {
        update { it[KEY_SHOW_THURSDAY] = show }
    }

    fun setTimetableDensity(density: TimetableDensity) {
        update { it[KEY_DENSITY] = density.id }
    }

    /** Null clears the stored start date (parity becomes unknown again). */
    fun setSemesterStartEpochDay(epochDay: Long?) {
        update {
            if (epochDay == null) it.remove(KEY_SEMESTER_START_EPOCH_DAY)
            else it[KEY_SEMESTER_START_EPOCH_DAY] = epochDay
        }
    }

    fun setFirstWeekIsOdd(firstWeekIsOdd: Boolean) {
        update { it[KEY_FIRST_WEEK_IS_ODD] = firstWeekIsOdd }
    }

    /** Configurable term length in weeks, clamped to [MIN_SEMESTER_WEEKS]..[MAX_SEMESTER_WEEKS]. */
    fun setSemesterWeeks(weeks: Int) {
        update { it[KEY_SEMESTER_WEEKS] = normalizeSemesterWeeks(weeks) }
    }

    /** Global absence limit; [Int] range is clamped so the warning stays meaningful. */
    fun setAbsenceLimit(limit: Int) {
        update { it[KEY_ABSENCE_LIMIT] = limit.coerceIn(0, 20) }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        update { it[KEY_NOTIFICATIONS_ENABLED] = enabled }
    }

    /** Accepts only 10, 15 or 30 minutes; anything else normalizes to 15. */
    fun setReminderLeadMinutes(minutes: Int) {
        update { it[KEY_REMINDER_LEAD_MINUTES] = normalizeReminderLeadMinutes(minutes) }
    }

    fun setQuietHoursEnabled(enabled: Boolean) {
        update { it[KEY_QUIET_HOURS_ENABLED] = enabled }
    }

    fun setQuietHoursStartMinutes(minutes: Int) {
        update {
            it[KEY_QUIET_HOURS_START] = normalizeMinutesOfDay(
                minutes,
                DEFAULT_QUIET_HOURS_START_MINUTES
            )
        }
    }

    fun setQuietHoursEndMinutes(minutes: Int) {
        update {
            it[KEY_QUIET_HOURS_END] = normalizeMinutesOfDay(
                minutes,
                DEFAULT_QUIET_HOURS_END_MINUTES
            )
        }
    }

    fun setNotificationSoundEnabled(enabled: Boolean) {
        update { it[KEY_NOTIFICATION_SOUND] = enabled }
    }

    fun setNotificationVibrationEnabled(enabled: Boolean) {
        update { it[KEY_NOTIFICATION_VIBRATION] = enabled }
    }

    fun setClassNotificationsEnabled(enabled: Boolean) {
        update { it[KEY_CLASS_NOTIFICATIONS] = enabled }
    }

    fun setClassNotifyOnTimetableChange(enabled: Boolean) {
        update { it[KEY_CLASS_TIMETABLE_CHANGE] = enabled }
    }

    fun setExamNotificationsEnabled(enabled: Boolean) {
        update { it[KEY_EXAM_NOTIFICATIONS] = enabled }
    }

    fun setAttendanceNotificationsEnabled(enabled: Boolean) {
        update { it[KEY_ATTENDANCE_NOTIFICATIONS] = enabled }
    }

    fun setAttendanceMissingRecordReminderEnabled(enabled: Boolean) {
        update { it[KEY_ATTENDANCE_MISSING_RECORD] = enabled }
    }

    fun setAttendanceAbsenceLimitReminderEnabled(enabled: Boolean) {
        update { it[KEY_ATTENDANCE_ABSENCE_LIMIT] = enabled }
    }

    fun setSemesterNotificationsEnabled(enabled: Boolean) {
        update { it[KEY_SEMESTER_NOTIFICATIONS] = enabled }
    }

    fun setSemesterMilestoneReminderEnabled(enabled: Boolean) {
        update { it[KEY_SEMESTER_MILESTONE] = enabled }
    }

    fun setSemesterMissingExamReminderEnabled(enabled: Boolean) {
        update { it[KEY_SEMESTER_MISSING_EXAM] = enabled }
    }

    fun setExamReminder7DaysEnabled(enabled: Boolean) {
        update { it[KEY_EXAM_REMINDER_7_DAYS] = enabled }
    }

    fun setExamReminder3DaysEnabled(enabled: Boolean) {
        update { it[KEY_EXAM_REMINDER_3_DAYS] = enabled }
    }

    fun setExamReminder1DayEnabled(enabled: Boolean) {
        update { it[KEY_EXAM_REMINDER_1_DAY] = enabled }
    }

    fun setExamReminderTimeMinutes(minutes: Int) {
        update {
            it[KEY_EXAM_REMINDER_TIME] = normalizeMinutesOfDay(
                minutes,
                DEFAULT_EXAM_REMINDER_TIME_MINUTES
            )
        }
    }

    fun setExamRegistrationReminderEnabled(enabled: Boolean) {
        update { it[KEY_EXAM_REGISTRATION_ENABLED] = enabled }
    }

    fun setExamRegistrationFirstThresholdPercent(percent: Int) {
        update {
            it[KEY_EXAM_REGISTRATION_FIRST_THRESHOLD] = normalizeExamRegistrationThreshold(
                percent,
                DEFAULT_EXAM_REGISTRATION_FIRST_THRESHOLD_PERCENT
            )
        }
    }

    fun setExamRegistrationFollowUpThresholdPercent(percent: Int) {
        update {
            it[KEY_EXAM_REGISTRATION_FOLLOW_UP_THRESHOLD] = normalizeExamRegistrationThreshold(
                percent,
                DEFAULT_EXAM_REGISTRATION_FOLLOW_UP_THRESHOLD_PERCENT
            )
        }
    }

    fun setExamViewMode(mode: String) {
        update { it[KEY_EXAM_VIEW_MODE] = normalizeExamViewMode(mode) }
    }

    /** Dismisses the registration reminder for [stage] (1 = initial, 2 = follow-up). */
    fun dismissExamRegistrationReminder(stage: Int) {
        update { prefs ->
            if (stage == 2) prefs[KEY_EXAM_REGISTRATION_FOLLOW_UP_DISMISSED] = true
            else prefs[KEY_EXAM_REGISTRATION_FIRST_DISMISSED] = true
        }
    }

    /**
     * Durable marker written when the local registration reminder alarm fires,
     * so the same threshold is never scheduled/notified again.
     */
    suspend fun markExamRegistrationReminderNotified(stage: Int) {
        dataStore.edit { prefs ->
            if (stage == 2) prefs[KEY_EXAM_REGISTRATION_FOLLOW_UP_NOTIFIED] = true
            else prefs[KEY_EXAM_REGISTRATION_FIRST_NOTIFIED] = true
        }
    }

    /**
     * One durable snapshot read for non-UI callers (AlarmManager receivers and
     * widgets), instead of racing a StateFlow's initial default value.
     */
    suspend fun currentPreferences(): UserPreferences {
        return dataStore.data
            .catch { e ->
                if (e is IOException) emit(emptyPreferences()) else throw e
            }
            .first()
            .toUserPreferences()
    }

    /**
     * Marks the current term as finished. Suspends until the flag is durable so
     * the caller can do it only after the archive transaction succeeded.
     * [termName] records the label the student confirmed for the archive.
     */
    suspend fun endActiveTerm(termName: String? = null) {
        dataStore.edit { prefs ->
            prefs[KEY_TERM_ACTIVE] = false
            termName?.trim()?.takeIf { it.isNotBlank() }?.let {
                prefs[KEY_SEMESTER_NAME] = it
            }
        }
    }

    /**
     * Starts a fresh term: a new name + start date and the active flag again.
     * The previous term stays untouched in the archive; only the "current term"
     * label moves on. Course selection is intentionally NOT forced here.
     */
    suspend fun startNewTerm(name: String, startEpochDay: Long?) {
        dataStore.edit { prefs ->
            prefs[KEY_SEMESTER_NAME] = name.trim().ifBlank { DEFAULT_SEMESTER }
            if (startEpochDay == null) prefs.remove(KEY_SEMESTER_START_EPOCH_DAY)
            else prefs[KEY_SEMESTER_START_EPOCH_DAY] = startEpochDay
            prefs[KEY_TERM_ACTIVE] = true
        }
    }

    /**
     * Applies a full backup's preferences atomically. Every user-editable key
     * is overwritten with the same normalization the individual setters use;
     * [KEY_LAST_PROMPTED_UPDATE_VERSION] is deliberately left untouched so a
     * restore never re-arms the update prompt on this device.
     */
    suspend fun restorePreferences(preferences: UserPreferences) {
        dataStore.edit { prefs ->
            prefs[KEY_THEME] = preferences.theme.id
            prefs[KEY_THEME_MODE] = preferences.themeMode.id
            prefs[KEY_STUDENT_NAME] = preferences.studentName.trim()
            prefs[KEY_MAJOR] = preferences.major.trim()
            prefs[KEY_SEMESTER_NAME] =
                preferences.semesterName.trim().ifBlank { DEFAULT_SEMESTER }
            prefs[KEY_CREDIT_TARGET] = preferences.creditTarget.coerceIn(10, 30)
            prefs[KEY_SHOW_THURSDAY] = preferences.showThursday
            prefs[KEY_DENSITY] = preferences.timetableDensity.id
            val start = preferences.semesterStartEpochDay
            if (start == null) prefs.remove(KEY_SEMESTER_START_EPOCH_DAY)
            else prefs[KEY_SEMESTER_START_EPOCH_DAY] = start
            prefs[KEY_FIRST_WEEK_IS_ODD] = preferences.firstWeekIsOdd
            prefs[KEY_SEMESTER_WEEKS] = normalizeSemesterWeeks(preferences.semesterWeeks)
            prefs[KEY_ABSENCE_LIMIT] = preferences.absenceLimit.coerceIn(0, 20)
            prefs[KEY_TERM_ACTIVE] = preferences.isTermActive
            prefs[KEY_NOTIFICATIONS_ENABLED] = preferences.notificationsEnabled
            prefs[KEY_REMINDER_LEAD_MINUTES] =
                normalizeReminderLeadMinutes(preferences.reminderLeadMinutes)
            prefs[KEY_EXAM_REMINDER_7_DAYS] = preferences.examReminder7DaysEnabled
            prefs[KEY_EXAM_REMINDER_3_DAYS] = preferences.examReminder3DaysEnabled
            prefs[KEY_EXAM_REMINDER_1_DAY] = preferences.examReminder1DayEnabled
            prefs[KEY_EXAM_REMINDER_TIME] = normalizeMinutesOfDay(
                preferences.examReminderTimeMinutes,
                DEFAULT_EXAM_REMINDER_TIME_MINUTES
            )
            prefs[KEY_EXAM_REGISTRATION_ENABLED] = preferences.examRegistrationReminderEnabled
            prefs[KEY_EXAM_REGISTRATION_FIRST_THRESHOLD] = normalizeExamRegistrationThreshold(
                preferences.examRegistrationFirstThresholdPercent,
                DEFAULT_EXAM_REGISTRATION_FIRST_THRESHOLD_PERCENT
            )
            prefs[KEY_EXAM_REGISTRATION_FOLLOW_UP_THRESHOLD] = normalizeExamRegistrationThreshold(
                preferences.examRegistrationFollowUpThresholdPercent,
                DEFAULT_EXAM_REGISTRATION_FOLLOW_UP_THRESHOLD_PERCENT
            )
            prefs[KEY_EXAM_REGISTRATION_FIRST_DISMISSED] =
                preferences.examRegistrationFirstDismissed
            prefs[KEY_EXAM_REGISTRATION_FIRST_NOTIFIED] =
                preferences.examRegistrationFirstNotified
            prefs[KEY_EXAM_REGISTRATION_FOLLOW_UP_DISMISSED] =
                preferences.examRegistrationFollowUpDismissed
            prefs[KEY_EXAM_REGISTRATION_FOLLOW_UP_NOTIFIED] =
                preferences.examRegistrationFollowUpNotified
            prefs[KEY_EXAM_VIEW_MODE] = normalizeExamViewMode(preferences.examViewMode)
            prefs[KEY_QUIET_HOURS_ENABLED] = preferences.quietHoursEnabled
            prefs[KEY_QUIET_HOURS_START] = normalizeMinutesOfDay(
                preferences.quietHoursStartMinutes,
                DEFAULT_QUIET_HOURS_START_MINUTES
            )
            prefs[KEY_QUIET_HOURS_END] = normalizeMinutesOfDay(
                preferences.quietHoursEndMinutes,
                DEFAULT_QUIET_HOURS_END_MINUTES
            )
            prefs[KEY_NOTIFICATION_SOUND] = preferences.notificationSoundEnabled
            prefs[KEY_NOTIFICATION_VIBRATION] = preferences.notificationVibrationEnabled
            prefs[KEY_CLASS_NOTIFICATIONS] = preferences.classNotificationsEnabled
            prefs[KEY_CLASS_TIMETABLE_CHANGE] = preferences.classNotifyOnTimetableChange
            prefs[KEY_EXAM_NOTIFICATIONS] = preferences.examNotificationsEnabled
            prefs[KEY_ATTENDANCE_NOTIFICATIONS] = preferences.attendanceNotificationsEnabled
            prefs[KEY_ATTENDANCE_MISSING_RECORD] =
                preferences.attendanceMissingRecordReminderEnabled
            prefs[KEY_ATTENDANCE_ABSENCE_LIMIT] =
                preferences.attendanceAbsenceLimitReminderEnabled
            prefs[KEY_SEMESTER_NOTIFICATIONS] = preferences.semesterNotificationsEnabled
            prefs[KEY_SEMESTER_MILESTONE] = preferences.semesterMilestoneReminderEnabled
            prefs[KEY_SEMESTER_MISSING_EXAM] = preferences.semesterMissingExamReminderEnabled
        }
    }

    /**
     * Restores every preference to its default. Only the "update prompt was
     * already shown" marker is kept, so resetting the profile does not show
     * the same release notification again.
     */
    suspend fun resetToDefaults() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_THEME)
            prefs.remove(KEY_THEME_MODE)
            prefs.remove(KEY_STUDENT_NAME)
            prefs.remove(KEY_MAJOR)
            prefs.remove(KEY_SEMESTER_NAME)
            prefs.remove(KEY_CREDIT_TARGET)
            prefs.remove(KEY_SHOW_THURSDAY)
            prefs.remove(KEY_DENSITY)
            prefs.remove(KEY_SEMESTER_START_EPOCH_DAY)
            prefs.remove(KEY_FIRST_WEEK_IS_ODD)
            prefs.remove(KEY_SEMESTER_WEEKS)
            prefs.remove(KEY_ABSENCE_LIMIT)
            prefs.remove(KEY_TERM_ACTIVE)
            prefs.remove(KEY_NOTIFICATIONS_ENABLED)
            prefs.remove(KEY_REMINDER_LEAD_MINUTES)
            prefs.remove(KEY_EXAM_REMINDER_7_DAYS)
            prefs.remove(KEY_EXAM_REMINDER_3_DAYS)
            prefs.remove(KEY_EXAM_REMINDER_1_DAY)
            prefs.remove(KEY_EXAM_REMINDER_TIME)
            prefs.remove(KEY_EXAM_REGISTRATION_ENABLED)
            prefs.remove(KEY_EXAM_REGISTRATION_FIRST_THRESHOLD)
            prefs.remove(KEY_EXAM_REGISTRATION_FOLLOW_UP_THRESHOLD)
            prefs.remove(KEY_EXAM_REGISTRATION_FIRST_DISMISSED)
            prefs.remove(KEY_EXAM_REGISTRATION_FIRST_NOTIFIED)
            prefs.remove(KEY_EXAM_REGISTRATION_FOLLOW_UP_DISMISSED)
            prefs.remove(KEY_EXAM_REGISTRATION_FOLLOW_UP_NOTIFIED)
            prefs.remove(KEY_EXAM_VIEW_MODE)
            prefs.remove(KEY_QUIET_HOURS_ENABLED)
            prefs.remove(KEY_QUIET_HOURS_START)
            prefs.remove(KEY_QUIET_HOURS_END)
            prefs.remove(KEY_NOTIFICATION_SOUND)
            prefs.remove(KEY_NOTIFICATION_VIBRATION)
            prefs.remove(KEY_CLASS_NOTIFICATIONS)
            prefs.remove(KEY_CLASS_TIMETABLE_CHANGE)
            prefs.remove(KEY_EXAM_NOTIFICATIONS)
            prefs.remove(KEY_ATTENDANCE_NOTIFICATIONS)
            prefs.remove(KEY_ATTENDANCE_MISSING_RECORD)
            prefs.remove(KEY_ATTENDANCE_ABSENCE_LIMIT)
            prefs.remove(KEY_SEMESTER_NOTIFICATIONS)
            prefs.remove(KEY_SEMESTER_MILESTONE)
            prefs.remove(KEY_SEMESTER_MISSING_EXAM)
            // Legacy study-planner keys from unreleased builds are cleaned too.
            prefs.remove(stringPreferencesKey("exam_reminder_days_before"))
            prefs.remove(intPreferencesKey("exam_day_reminder_time_minutes"))
            prefs.remove(intPreferencesKey("date_registration_reminder_time_minutes"))
            prefs.remove(intPreferencesKey("date_registration_escalation_start_percent"))
            prefs.remove(intPreferencesKey("study_session_minutes"))
            prefs.remove(intPreferencesKey("study_break_minutes"))
            prefs.remove(intPreferencesKey("daily_study_cap_minutes"))
            prefs.remove(intPreferencesKey("study_window_start_minutes"))
            prefs.remove(intPreferencesKey("study_window_end_minutes"))
            prefs.remove(intPreferencesKey("study_session_reminder_lead_minutes"))
            prefs.remove(booleanPreferencesKey("study_session_reminder_at_start"))
        }
    }

    /**
     * Version whose update prompt was already shown to this user.
     *
     * Persisting it is what makes the prompt appear exactly once per released
     * version: a null value means "never shown", so a fresh install sees the
     * prompt for a newer release, and choosing "بعداً" (Later) writes the version
     * here so it is never shown again for that same release. Only a genuinely
     * newer version (a different string) re-arms the prompt.
     */
    val lastPromptedUpdateVersion: Flow<String?> = dataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { it[KEY_LAST_PROMPTED_UPDATE_VERSION] }

    fun setLastPromptedUpdateVersion(versionName: String) {
        // Fire-and-forget on purpose: prompt dismissal is not data the user
        // edits, and DataStore applies edits in order. Callers that need the
        // write to be durable before reading it back use the suspend overload.
        update { it[KEY_LAST_PROMPTED_UPDATE_VERSION] = versionName }
    }

    /**
     * Suspends until the version is durably recorded. Prefer this from
     * coroutine callers (e.g. the update-prompt handlers) so a kill-and-relaunch
     * immediately after tapping «بعداً» cannot re-show the same prompt.
     */
    suspend fun setLastPromptedUpdateVersionSync(versionName: String) {
        dataStore.edit { it[KEY_LAST_PROMPTED_UPDATE_VERSION] = versionName }
    }

    private fun Preferences.toUserPreferences(): UserPreferences {
        return UserPreferences(
            theme = AppColorTheme.fromId(this[KEY_THEME]),
            themeMode = ThemeMode.fromId(this[KEY_THEME_MODE]),
            studentName = this[KEY_STUDENT_NAME] ?: "",
            major = this[KEY_MAJOR] ?: "",
            semesterName = this[KEY_SEMESTER_NAME] ?: DEFAULT_SEMESTER,
            creditTarget = this[KEY_CREDIT_TARGET] ?: 20,
            showThursday = this[KEY_SHOW_THURSDAY] ?: true,
            timetableDensity = TimetableDensity.fromId(this[KEY_DENSITY]),
            semesterStartEpochDay = this[KEY_SEMESTER_START_EPOCH_DAY],
            firstWeekIsOdd = this[KEY_FIRST_WEEK_IS_ODD] ?: true,
            semesterWeeks = normalizeSemesterWeeks(
                this[KEY_SEMESTER_WEEKS] ?: DEFAULT_SEMESTER_WEEKS
            ),
            absenceLimit = this[KEY_ABSENCE_LIMIT] ?: 3,
            isTermActive = this[KEY_TERM_ACTIVE] ?: true,
            notificationsEnabled = this[KEY_NOTIFICATIONS_ENABLED] ?: false,
            reminderLeadMinutes = normalizeReminderLeadMinutes(
                this[KEY_REMINDER_LEAD_MINUTES] ?: 15
            ),
            examReminder7DaysEnabled = this[KEY_EXAM_REMINDER_7_DAYS] ?: true,
            examReminder3DaysEnabled = this[KEY_EXAM_REMINDER_3_DAYS] ?: true,
            examReminder1DayEnabled = this[KEY_EXAM_REMINDER_1_DAY] ?: true,
            examReminderTimeMinutes = normalizeMinutesOfDay(
                this[KEY_EXAM_REMINDER_TIME] ?: DEFAULT_EXAM_REMINDER_TIME_MINUTES,
                DEFAULT_EXAM_REMINDER_TIME_MINUTES
            ),
            examRegistrationReminderEnabled = this[KEY_EXAM_REGISTRATION_ENABLED] ?: true,
            examRegistrationFirstThresholdPercent = normalizeExamRegistrationThreshold(
                this[KEY_EXAM_REGISTRATION_FIRST_THRESHOLD]
                    ?: DEFAULT_EXAM_REGISTRATION_FIRST_THRESHOLD_PERCENT,
                DEFAULT_EXAM_REGISTRATION_FIRST_THRESHOLD_PERCENT
            ),
            examRegistrationFollowUpThresholdPercent = normalizeExamRegistrationThreshold(
                this[KEY_EXAM_REGISTRATION_FOLLOW_UP_THRESHOLD]
                    ?: DEFAULT_EXAM_REGISTRATION_FOLLOW_UP_THRESHOLD_PERCENT,
                DEFAULT_EXAM_REGISTRATION_FOLLOW_UP_THRESHOLD_PERCENT
            ),
            examRegistrationFirstDismissed = this[KEY_EXAM_REGISTRATION_FIRST_DISMISSED] ?: false,
            examRegistrationFirstNotified = this[KEY_EXAM_REGISTRATION_FIRST_NOTIFIED] ?: false,
            examRegistrationFollowUpDismissed =
                this[KEY_EXAM_REGISTRATION_FOLLOW_UP_DISMISSED] ?: false,
            examRegistrationFollowUpNotified =
                this[KEY_EXAM_REGISTRATION_FOLLOW_UP_NOTIFIED] ?: false,
            examViewMode = normalizeExamViewMode(this[KEY_EXAM_VIEW_MODE]),
            quietHoursEnabled = this[KEY_QUIET_HOURS_ENABLED] ?: false,
            quietHoursStartMinutes = normalizeMinutesOfDay(
                this[KEY_QUIET_HOURS_START] ?: DEFAULT_QUIET_HOURS_START_MINUTES,
                DEFAULT_QUIET_HOURS_START_MINUTES
            ),
            quietHoursEndMinutes = normalizeMinutesOfDay(
                this[KEY_QUIET_HOURS_END] ?: DEFAULT_QUIET_HOURS_END_MINUTES,
                DEFAULT_QUIET_HOURS_END_MINUTES
            ),
            notificationSoundEnabled = this[KEY_NOTIFICATION_SOUND] ?: true,
            notificationVibrationEnabled = this[KEY_NOTIFICATION_VIBRATION] ?: true,
            classNotificationsEnabled = this[KEY_CLASS_NOTIFICATIONS] ?: true,
            classNotifyOnTimetableChange = this[KEY_CLASS_TIMETABLE_CHANGE] ?: true,
            examNotificationsEnabled = this[KEY_EXAM_NOTIFICATIONS] ?: true,
            attendanceNotificationsEnabled = this[KEY_ATTENDANCE_NOTIFICATIONS] ?: true,
            attendanceMissingRecordReminderEnabled =
                this[KEY_ATTENDANCE_MISSING_RECORD] ?: true,
            attendanceAbsenceLimitReminderEnabled =
                this[KEY_ATTENDANCE_ABSENCE_LIMIT] ?: true,
            semesterNotificationsEnabled = this[KEY_SEMESTER_NOTIFICATIONS] ?: true,
            semesterMilestoneReminderEnabled = this[KEY_SEMESTER_MILESTONE] ?: true,
            semesterMissingExamReminderEnabled = this[KEY_SEMESTER_MISSING_EXAM] ?: true
        )
    }

    companion object {
        private const val DEFAULT_SEMESTER = "نیم‌سال اول ۱۴۰۳-۱۴۰۴"
        private val KEY_THEME = stringPreferencesKey("app_theme")
        private val KEY_THEME_MODE = stringPreferencesKey("app_theme_mode")
        private val KEY_STUDENT_NAME = stringPreferencesKey("student_name")
        private val KEY_MAJOR = stringPreferencesKey("student_major")
        private val KEY_SEMESTER_NAME = stringPreferencesKey("semester_name")
        private val KEY_CREDIT_TARGET = intPreferencesKey("credit_target")
        private val KEY_SHOW_THURSDAY = booleanPreferencesKey("show_thursday")
        private val KEY_DENSITY = stringPreferencesKey("timetable_density")
        private val KEY_SEMESTER_START_EPOCH_DAY = longPreferencesKey("semester_start_epoch_day")
        private val KEY_FIRST_WEEK_IS_ODD = booleanPreferencesKey("first_week_is_odd")
        private val KEY_SEMESTER_WEEKS = intPreferencesKey("semester_weeks")
        private val KEY_ABSENCE_LIMIT = intPreferencesKey("absence_limit")
        private val KEY_TERM_ACTIVE = booleanPreferencesKey("term_active")
        private val KEY_NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        private val KEY_REMINDER_LEAD_MINUTES = intPreferencesKey("reminder_lead_minutes")
        private val KEY_EXAM_REMINDER_7_DAYS =
            booleanPreferencesKey("exam_reminder_7_days_enabled")
        private val KEY_EXAM_REMINDER_3_DAYS =
            booleanPreferencesKey("exam_reminder_3_days_enabled")
        private val KEY_EXAM_REMINDER_1_DAY =
            booleanPreferencesKey("exam_reminder_1_day_enabled")
        private val KEY_EXAM_REMINDER_TIME = intPreferencesKey("exam_reminder_time_minutes")
        private val KEY_EXAM_REGISTRATION_ENABLED =
            booleanPreferencesKey("exam_registration_reminder_enabled")
        private val KEY_EXAM_REGISTRATION_FIRST_THRESHOLD =
            intPreferencesKey("exam_registration_first_threshold_percent")
        private val KEY_EXAM_REGISTRATION_FOLLOW_UP_THRESHOLD =
            intPreferencesKey("exam_registration_follow_up_threshold_percent")
        private val KEY_EXAM_REGISTRATION_FIRST_DISMISSED =
            booleanPreferencesKey("exam_registration_first_dismissed")
        private val KEY_EXAM_REGISTRATION_FIRST_NOTIFIED =
            booleanPreferencesKey("exam_registration_first_notified")
        private val KEY_EXAM_REGISTRATION_FOLLOW_UP_DISMISSED =
            booleanPreferencesKey("exam_registration_follow_up_dismissed")
        private val KEY_EXAM_REGISTRATION_FOLLOW_UP_NOTIFIED =
            booleanPreferencesKey("exam_registration_follow_up_notified")
        private val KEY_EXAM_VIEW_MODE = stringPreferencesKey("exam_view_mode")
        private val KEY_QUIET_HOURS_ENABLED = booleanPreferencesKey("quiet_hours_enabled")
        private val KEY_QUIET_HOURS_START = intPreferencesKey("quiet_hours_start_minutes")
        private val KEY_QUIET_HOURS_END = intPreferencesKey("quiet_hours_end_minutes")
        private val KEY_NOTIFICATION_SOUND = booleanPreferencesKey("notification_sound_enabled")
        private val KEY_NOTIFICATION_VIBRATION =
            booleanPreferencesKey("notification_vibration_enabled")
        private val KEY_CLASS_NOTIFICATIONS = booleanPreferencesKey("class_notifications_enabled")
        private val KEY_CLASS_TIMETABLE_CHANGE =
            booleanPreferencesKey("class_timetable_change_notifications_enabled")
        private val KEY_EXAM_NOTIFICATIONS = booleanPreferencesKey("exam_notifications_enabled")
        private val KEY_ATTENDANCE_NOTIFICATIONS =
            booleanPreferencesKey("attendance_notifications_enabled")
        private val KEY_ATTENDANCE_MISSING_RECORD =
            booleanPreferencesKey("attendance_missing_record_reminder_enabled")
        private val KEY_ATTENDANCE_ABSENCE_LIMIT =
            booleanPreferencesKey("attendance_absence_limit_reminder_enabled")
        private val KEY_SEMESTER_NOTIFICATIONS =
            booleanPreferencesKey("semester_notifications_enabled")
        private val KEY_SEMESTER_MILESTONE =
            booleanPreferencesKey("semester_milestone_reminder_enabled")
        private val KEY_SEMESTER_MISSING_EXAM =
            booleanPreferencesKey("semester_missing_exam_reminder_enabled")
        private val KEY_LAST_PROMPTED_UPDATE_VERSION =
            stringPreferencesKey("last_prompted_update_version")
        // NOTE: the old "release_clean_courses_v1" marker was removed in v2.5.0.
        // It gated an automatic `clearAllData()` on startup ("marker missing →
        // wipe the database"), which could erase a real student's data whenever
        // the flag was absent. There is no replacement flag: nothing may delete
        // user data automatically. A stale value in an old DataStore file is
        // simply ignored.
    }
}
