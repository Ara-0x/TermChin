package ir.courseplanner.app.ui.presentation.attendance

import ir.courseplanner.app.data.model.AttendancePolicyEntity
import ir.courseplanner.app.data.model.AttendanceRecord
import ir.courseplanner.app.data.model.AttendanceSessionOverride
import ir.courseplanner.app.data.model.AttendanceStatus
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.data.preferences.UserPreferences
import ir.courseplanner.app.ui.AppDestination
import ir.courseplanner.app.ui.mvi.UiEvent
import ir.courseplanner.app.ui.mvi.UiState

/**
 * Immutable snapshot for the hybrid attendance dashboard.
 *
 * Sessions are NOT stored here: they are derived purely from timetables +
 * records + overrides by `AttendanceEngine` using [todayEpochDay]/[nowMinutes].
 */
data class AttendanceUiState(
    val enrolledSections: List<SectionWithDetails> = emptyList(),
    val attendanceRecords: List<AttendanceRecord> = emptyList(),
    val sessionOverrides: List<AttendanceSessionOverride> = emptyList(),
    val policyOverrides: List<AttendancePolicyEntity> = emptyList(),
    val preferences: UserPreferences = UserPreferences(),
    val todayEpochDay: Long = 0L,
    val nowMinutes: Int = 0,
    val hasLoaded: Boolean = false,
) : UiState

/** Every intent the attendance screen can send upward. */
sealed interface AttendanceEvent : UiEvent {
    data class Navigate(val destination: AppDestination) : AttendanceEvent

    data class MarkAttendance(
        val sectionId: Long,
        val dateEpochDay: Long,
        val startTime: String,
        val endTime: String,
        val status: AttendanceStatus,
        val note: String = "",
    ) : AttendanceEvent

    data class ClearAttendance(
        val sectionId: Long,
        val dateEpochDay: Long,
        val startTime: String,
    ) : AttendanceEvent

    data class DeleteAttendance(val id: Long) : AttendanceEvent

    data class SetSessionCancelled(
        val sectionId: Long,
        val dateEpochDay: Long,
        val startTime: String,
        val endTime: String,
        val cancelled: Boolean,
        val note: String? = null,
    ) : AttendanceEvent

    /** Null limit/flag keeps inheriting the app-wide settings. */
    data class SetCoursePolicy(
        val courseId: Long,
        val absenceLimit: Int?,
        val lateCountsAsPresent: Boolean?,
        val excusedCountsAsAbsence: Boolean?,
    ) : AttendanceEvent
}
