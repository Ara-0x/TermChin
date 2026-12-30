package ir.courseplanner.app.ui.presentation.schedule

import ir.courseplanner.app.data.model.AttendancePolicyEntity
import ir.courseplanner.app.data.model.AttendanceRecord
import ir.courseplanner.app.data.model.AttendanceSessionOverride
import ir.courseplanner.app.data.model.AttendanceStatus
import ir.courseplanner.app.data.model.CourseWithSections
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.data.preferences.UserPreferences
import ir.courseplanner.app.engine.BlockedSlot
import ir.courseplanner.app.engine.OptimizationPreference
import ir.courseplanner.app.engine.PlannerConstraints
import ir.courseplanner.app.ui.AppDestination
import ir.courseplanner.app.ui.GenerationState
import ir.courseplanner.app.ui.mvi.UiEvent
import ir.courseplanner.app.ui.mvi.UiState

/**
 * Preview shown before a generated option is written to the weekly timetable.
 * Saving NEVER happens from the generate/compare flow until the student
 * explicitly confirms this exact schedule.
 */
data class ScheduleApplyPreview(
    val optionIndex: Int,
    val schedule: List<SectionWithDetails>,
    /** True when the student already has an enrolled weekly program. */
    val replacesExisting: Boolean,
    val existingCourseNames: List<String>,
    val newCourseNames: List<String>,
    /** Courses selected in the builder when this option was generated. */
    val requiredCourseIds: Set<Long> = emptySet(),
)

/** Immutable snapshot for the schedule builder and its constraints sheet. */
data class ScheduleUiState(
    val generationState: GenerationState = GenerationState(),
    val isGenerating: Boolean = false,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val generationProgress: Int = 0,
    val pendingApply: ScheduleApplyPreview? = null,
    val optimizationPreference: OptimizationPreference = OptimizationPreference.BALANCED,
    val plannerConstraints: PlannerConstraints = PlannerConstraints(),
    val coursesWithSections: List<CourseWithSections> = emptyList(),
    /**
     * Runtime builder selection: active, eligible courses currently picked for
     * planning. Kept separate from the persisted «در برنامه‌ساز» eligibility
     * flag and from weekly-timetable enrollment.
     */
    val selectedCourseIds: Set<Long> = emptySet(),
    /**
     * Names of previously selected courses that became unavailable (disabled,
     * archived or deleted) and were safely removed from the selection.
     */
    val unavailableSelectionNames: List<String> = emptyList(),
    /** Sections currently enrolled in the active weekly timetable. */
    val enrolledSections: List<SectionWithDetails> = emptyList(),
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
    data class SelectCombination(val index: Int) : ScheduleEvent
    /** Legacy direct apply (kept for compatibility; UI uses the confirm flow). */
    data object ApplyGeneratedSchedule : ScheduleEvent
    /** Opens the save preview/confirmation sheet without writing anything. */
    data object RequestApplyGeneratedSchedule : ScheduleEvent
    /** Writes the previewed schedule after explicit confirmation. */
    data object ConfirmApplyGeneratedSchedule : ScheduleEvent
    data object DismissApplyPreview : ScheduleEvent

    /**
     * Picker selection inside the builder. This never flips the persisted
     * «در برنامه‌ساز» eligibility flag and never enrolls a group in the weekly
     * timetable.
     */
    data class SetPlannerCourseSelected(
        val courseId: Long,
        val isSelected: Boolean,
    ) : ScheduleEvent
    data class SetAllPlannerCoursesSelected(val isSelected: Boolean) : ScheduleEvent
    data object DismissPlannerSelectionNotice : ScheduleEvent
    data class AdjustCurrentGroup(val courseId: Long, val sectionId: Long) : ScheduleEvent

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

    // ---- Extended hard constraints ----
    data class SetEarliestStart(val time: String?) : ScheduleEvent
    data class SetLatestEnd(val time: String?) : ScheduleEvent
    data class SetUnavailableDay(val dayOfWeek: Int, val unavailable: Boolean) : ScheduleEvent
    data class SetMaxClassesPerDay(val count: Int?) : ScheduleEvent
    data class SetMaxDailyCredits(val credits: Int?) : ScheduleEvent

    // ---- Extended soft preferences ----
    data class SetPreferredDay(val dayOfWeek: Int, val preferred: Boolean) : ScheduleEvent
    data class SetAvoidedDay(val dayOfWeek: Int, val avoided: Boolean) : ScheduleEvent
    data class AddPreferredFreeSlot(
        val dayOfWeek: Int,
        val startTime: String,
        val endTime: String,
    ) : ScheduleEvent
    data class RemovePreferredFreeSlot(val slot: BlockedSlot) : ScheduleEvent
    data class SetPreferredClassesPerDay(val count: Int?) : ScheduleEvent
    data class SetBalanceDailyLoad(val enabled: Boolean) : ScheduleEvent
    data class SetMaxGapMinutes(val minutes: Int?) : ScheduleEvent
    data class SetPreferConsecutiveClasses(val enabled: Boolean) : ScheduleEvent
    data class SetPreferShorterWaits(val enabled: Boolean) : ScheduleEvent
    data class SetMaxLongGapsPerDay(val count: Int?) : ScheduleEvent

    /** Replaces all planner constraints at once (used by bulk edits). */
    data class UpdatePlannerConstraints(val constraints: PlannerConstraints) : ScheduleEvent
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
