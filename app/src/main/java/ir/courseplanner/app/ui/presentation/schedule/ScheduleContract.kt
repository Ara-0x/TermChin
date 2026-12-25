package ir.courseplanner.app.ui.presentation.schedule

import ir.courseplanner.app.data.model.AttendancePolicyEntity
import ir.courseplanner.app.data.model.AttendanceRecord
import ir.courseplanner.app.data.model.AttendanceSessionOverride
import ir.courseplanner.app.data.model.AttendanceStatus
import ir.courseplanner.app.data.model.CourseWithSections
import ir.courseplanner.app.data.preferences.UserPreferences
import ir.courseplanner.app.engine.BlockedSlot
import ir.courseplanner.app.engine.OptimizationPreference
import ir.courseplanner.app.engine.PlannerConstraints
import ir.courseplanner.app.ui.AppDestination
import ir.courseplanner.app.ui.GenerationState
import ir.courseplanner.app.ui.mvi.UiEvent
import ir.courseplanner.app.ui.mvi.UiState

/** Immutable snapshot for the schedule builder and its constraints sheet. */
data class ScheduleUiState(
    val generationState: GenerationState = GenerationState(),
    val isGenerating: Boolean = false,
    val optimizationPreference: OptimizationPreference = OptimizationPreference.BALANCED,
    val plannerConstraints: PlannerConstraints = PlannerConstraints(),
    val coursesWithSections: List<CourseWithSections> = emptyList(),
    val preferences: UserPreferences = UserPreferences(),
    val attendanceRecords: List<AttendanceRecord> = emptyList(),
    val attendanceSessionOverrides: List<AttendanceSessionOverride> = emptyList(),
    val attendancePolicies: List<AttendancePolicyEntity> = emptyList(),
) : UiState

/** Every intent the schedule builder can send upward. */
sealed interface ScheduleEvent : UiEvent {
    data class Navigate(val destination: AppDestination) : ScheduleEvent
    data class SetOptimizationPreference(val preference: OptimizationPreference) : ScheduleEvent

    data object Generate : ScheduleEvent
    data object PreviousCombination : ScheduleEvent
    data object NextCombination : ScheduleEvent
    data object ApplyGeneratedSchedule : ScheduleEvent

    data class AddBlockedSlot(
        val dayOfWeek: Int,
        val startTime: String,
        val endTime: String,
    ) : ScheduleEvent

    data class RemoveBlockedSlot(val slot: BlockedSlot) : ScheduleEvent
    data class SetLockedGroup(val courseId: Long, val sectionId: Long) : ScheduleEvent
    data class ClearLockedGroup(val courseId: Long) : ScheduleEvent
    data class SetInstructorBanned(val name: String, val banned: Boolean) : ScheduleEvent
    data class SetInstructorPreferred(val name: String, val preferred: Boolean) : ScheduleEvent
    data class SetMaxDaysPerWeek(val days: Int?) : ScheduleEvent
    data object ClearPlannerConstraints : ScheduleEvent

    data class MarkAttendance(
        val sectionId: Long,
        val dateEpochDay: Long,
        val startTime: String,
        val endTime: String,
        val status: AttendanceStatus,
        val note: String = "",
    ) : ScheduleEvent

    data class ClearAttendance(
        val sectionId: Long,
        val dateEpochDay: Long,
        val startTime: String,
    ) : ScheduleEvent

    data class DeleteAttendance(val id: Long) : ScheduleEvent

    data class SetSessionCancelled(
        val sectionId: Long,
        val dateEpochDay: Long,
        val startTime: String,
        val endTime: String,
        val cancelled: Boolean,
        val note: String? = null,
    ) : ScheduleEvent
}
