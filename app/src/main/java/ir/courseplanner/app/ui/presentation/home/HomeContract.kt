package ir.courseplanner.app.ui.presentation.home

import ir.courseplanner.app.data.model.AttendanceRecord
import ir.courseplanner.app.data.model.AttendanceSessionOverride
import ir.courseplanner.app.data.model.AttendanceStats
import ir.courseplanner.app.data.model.AttendanceStatus
import ir.courseplanner.app.data.model.Conflict
import ir.courseplanner.app.data.model.DocumentWithCourse
import ir.courseplanner.app.data.model.PassedCourse
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.data.preferences.UserPreferences
import ir.courseplanner.app.engine.AttendanceOverview
import ir.courseplanner.app.engine.ScheduleMetrics
import ir.courseplanner.app.ui.AppDestination
import ir.courseplanner.app.ui.mvi.UiEvent
import ir.courseplanner.app.ui.mvi.UiState

/**
 * Single immutable snapshot for the Home dashboard.
 *
 * The state contains raw domain inputs only; all time-sensitive and layout
 * decisions stay pure functions in HomeDashboard.kt so they remain deterministic
 * and unit-testable. Derived shortcuts that do not depend on time live here.
 */
data class HomeUiState(
    val preferences: UserPreferences = UserPreferences(),
    val enrolledSections: List<SectionWithDetails> = emptyList(),
    val conflicts: List<Conflict> = emptyList(),
    val examWarnings: List<Conflict> = emptyList(),
    val metrics: ScheduleMetrics = ScheduleMetrics(0, 0, 0, 0f, 0),
    val documentsWithCourse: List<DocumentWithCourse> = emptyList(),
    val tick: Long = 0L,
    val attendanceRecords: List<AttendanceRecord> = emptyList(),
    val attendanceByCourse: Map<Long, AttendanceStats> = emptyMap(),
    /** Derived hybrid attendance overview (sessions, limits, pending); null until loaded. */
    val attendanceOverview: AttendanceOverview? = null,
    /** Cancelled-session marks + session notes for the attendance sheet. */
    val attendanceSessionOverrides: List<AttendanceSessionOverride> = emptyList(),
    val passedCourses: List<PassedCourse> = emptyList(),
    val currentTermCourseCount: Int = 0,
) : UiState {
    val hasEnrolled: Boolean get() = enrolledSections.isNotEmpty()

    /** Documents are only surfaced for courses that are on the applied plan. */
    val visibleDocumentCount: Int
        get() {
            val enrolledCourseIds = enrolledSections.map { it.course.id }.toSet()
            return documentsWithCourse.count { it.course.id in enrolledCourseIds }
        }

    val passedCourseCount: Int get() = passedCourses.size
    val passedCourseCredits: Int get() = passedCourses.sumOf { it.credits }
}

/** Every intent the Home screen can send upward. */
sealed interface HomeEvent : UiEvent {
    data class Navigate(val destination: AppDestination) : HomeEvent
    data object OpenAttendance : HomeEvent
    data object OpenAcademicRecords : HomeEvent
    data object OpenPassedCourses : HomeEvent
    data object RequestStartNewTerm : HomeEvent
    data object OpenEndTerm : HomeEvent

    data class MarkAttendance(
        val sectionId: Long,
        val dateEpochDay: Long,
        val startTime: String,
        val endTime: String,
        val status: AttendanceStatus,
        val note: String = "",
    ) : HomeEvent

    data class ClearAttendance(
        val sectionId: Long,
        val dateEpochDay: Long,
        val startTime: String,
    ) : HomeEvent

    data class DeleteAttendance(val id: Long) : HomeEvent

    data class SetSessionCancelled(
        val sectionId: Long,
        val dateEpochDay: Long,
        val startTime: String,
        val endTime: String,
        val cancelled: Boolean,
        val note: String? = null,
    ) : HomeEvent
}
