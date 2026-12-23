package ir.courseplanner.app.ui.presentation.attendance

import ir.courseplanner.app.data.model.AttendanceRecord
import ir.courseplanner.app.data.model.AttendanceStatus
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.data.preferences.UserPreferences
import ir.courseplanner.app.ui.AppDestination
import ir.courseplanner.app.ui.mvi.UiEvent
import ir.courseplanner.app.ui.mvi.UiState

/** Immutable snapshot for the attendance/absence screen. */
data class AttendanceUiState(
    val enrolledSections: List<SectionWithDetails> = emptyList(),
    val attendanceRecords: List<AttendanceRecord> = emptyList(),
    val preferences: UserPreferences = UserPreferences(),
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
}
