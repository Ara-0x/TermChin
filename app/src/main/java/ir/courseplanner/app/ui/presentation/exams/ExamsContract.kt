package ir.courseplanner.app.ui.presentation.exams

import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.Exam
import ir.courseplanner.app.data.model.ExamType
import ir.courseplanner.app.data.preferences.DEFAULT_EXAM_VIEW_MODE
import ir.courseplanner.app.data.preferences.UserPreferences
import ir.courseplanner.app.engine.ExamCenterEngine
import ir.courseplanner.app.engine.ExamSemesterStatus
import ir.courseplanner.app.engine.ExamWithCourse
import ir.courseplanner.app.engine.RegistrationReminderDecision
import ir.courseplanner.app.engine.SemesterProgress
import ir.courseplanner.app.ui.AppDestination
import ir.courseplanner.app.ui.mvi.UiEvent
import ir.courseplanner.app.ui.mvi.UiState

/** Validated form draft for adding/editing one exam (survives failed validation). */
data class ExamFormState(
    val examId: Long? = null,
    val courseId: Long? = null,
    val examType: ExamType = ExamType.FINAL,
    /** Jalali date text as typed by the student, e.g. `1404/07/05`. */
    val examDate: String = "",
    /** Optional local wall-clock time `HH:mm`. */
    val examTime: String = "",
    val location: String = "",
    val notes: String = "",
    val remind7Days: Boolean = true,
    val remind3Days: Boolean = true,
    val remind1Day: Boolean = true,
    val courseError: String? = null,
    val dateError: String? = null,
    val timeError: String? = null,
    val generalError: String? = null,
    val isSaving: Boolean = false
) {
    val isEdit: Boolean get() = examId != null

    fun reminderEnabled(daysBefore: Int): Boolean = when (daysBefore) {
        7 -> remind7Days
        3 -> remind3Days
        1 -> remind1Day
        else -> false
    }

    fun withReminder(daysBefore: Int, enabled: Boolean): ExamFormState = when (daysBefore) {
        7 -> copy(remind7Days = enabled)
        3 -> copy(remind3Days = enabled)
        1 -> copy(remind1Day = enabled)
        else -> this
    }
}

/** Immutable snapshot for the exam management center. */
data class ExamsUiState(
    val exams: List<ExamWithCourse> = emptyList(),
    val activeCourses: List<Course> = emptyList(),
    val preferences: UserPreferences = UserPreferences(),
    val todayEpochDay: Long = 0L,
    val viewMode: String = DEFAULT_EXAM_VIEW_MODE,
    val calendarYear: Int = 0,
    val calendarMonth: Int = 0,
    val selectedDateEpochDay: Long? = null,
    val form: ExamFormState? = null,
    val detailsExamId: Long? = null,
    val deleteConfirmExamId: Long? = null,
    val showReminderSettings: Boolean = false
) : UiState {

    val examEntities: List<Exam> get() = exams.map { it.exam }

    val upcoming: List<ExamWithCourse>
        get() = exams.filter { it.exam.examDateEpochDay >= todayEpochDay }
            .sortedWith(
                compareBy<ExamWithCourse> { it.exam.examDateEpochDay }
                    .thenBy { if (it.exam.examTime.isBlank()) 1 else 0 }
                    .thenBy { it.exam.examTime }
                    .thenBy { it.exam.id }
            )

    /** Past exams are history: excluded from upcoming counts, never auto-deleted. */
    val past: List<ExamWithCourse>
        get() = exams.filter { it.exam.examDateEpochDay < todayEpochDay }
            .sortedWith(
                compareByDescending<ExamWithCourse> { it.exam.examDateEpochDay }
                    .thenByDescending { it.exam.examTime }
                    .thenBy { it.exam.id }
            )

    val nearestUpcoming: ExamWithCourse? get() = upcoming.firstOrNull()

    val hasAnyExams: Boolean get() = exams.isNotEmpty()

    val detailsExam: ExamWithCourse?
        get() = detailsExamId?.let { id -> exams.firstOrNull { it.exam.id == id } }

    val deleteConfirmExam: ExamWithCourse?
        get() = deleteConfirmExamId?.let { id -> exams.firstOrNull { it.exam.id == id } }

    val selectedDayExams: List<ExamWithCourse>
        get() {
            val day = selectedDateEpochDay ?: return emptyList()
            return exams.filter { it.exam.examDateEpochDay == day }
                .sortedWith(
                    compareBy<ExamWithCourse> { if (it.exam.examTime.isBlank()) 1 else 0 }
                        .thenBy { it.exam.examTime }
                        .thenBy { it.exam.id }
                )
        }

    val missingExamCourses: List<Course>
        get() = ExamCenterEngine.missingExamCourses(activeCourses, examEntities)

    val semesterProgress: SemesterProgress
        get() = ExamCenterEngine.semesterProgress(
            preferences.semesterStartEpochDay,
            preferences.semesterWeeks,
            todayEpochDay
        )

    val registrationReminder: RegistrationReminderDecision?
        get() = ExamCenterEngine.registrationReminderDecision(
            activeCourses = activeCourses,
            exams = examEntities,
            preferences = preferences,
            todayEpochDay = todayEpochDay
        )

    /** True when semester dates are present but cannot yield a usable window. */
    val semesterDatesInvalid: Boolean
        get() = preferences.semesterStartEpochDay == null ||
            semesterProgress.status == ExamSemesterStatus.NOT_CONFIGURED

    fun examsOnDay(epochDay: Long): List<ExamWithCourse> =
        exams.filter { it.exam.examDateEpochDay == epochDay }
            .sortedWith(
                compareBy<ExamWithCourse> { if (it.exam.examTime.isBlank()) 1 else 0 }
                    .thenBy { it.exam.examTime }
                    .thenBy { it.exam.id }
            )
}

/** Every intent the exams screen can send upward. */
sealed interface ExamsEvent : UiEvent {
    data class Navigate(val destination: AppDestination) : ExamsEvent
    data class SelectViewMode(val mode: String) : ExamsEvent
    data object PreviousMonth : ExamsEvent
    data object NextMonth : ExamsEvent
    data object GoToToday : ExamsEvent
    data class SelectDate(val epochDay: Long?) : ExamsEvent

    data object OpenAddExam : ExamsEvent
    data class OpenAddExamForCourse(val courseId: Long) : ExamsEvent
    data class OpenEditExam(val examId: Long) : ExamsEvent
    data object CloseExamForm : ExamsEvent

    data class UpdateFormCourse(val courseId: Long?) : ExamsEvent
    data class UpdateFormType(val examType: ExamType) : ExamsEvent
    data class UpdateFormDate(val examDate: String) : ExamsEvent
    data class UpdateFormTime(val examTime: String) : ExamsEvent
    data class UpdateFormLocation(val location: String) : ExamsEvent
    data class UpdateFormNotes(val notes: String) : ExamsEvent
    data class ToggleFormReminder(val daysBefore: Int) : ExamsEvent
    data object SubmitExamForm : ExamsEvent

    data class OpenExamDetails(val examId: Long) : ExamsEvent
    data object CloseExamDetails : ExamsEvent
    data class RequestDeleteExam(val examId: Long) : ExamsEvent
    data object CancelDeleteExam : ExamsEvent
    data object ConfirmDeleteExam : ExamsEvent

    data class SetExamReminder(
        val examId: Long,
        val daysBefore: Int,
        val enabled: Boolean
    ) : ExamsEvent

    data class DisableAllExamReminders(val examId: Long) : ExamsEvent

    data class DismissRegistrationReminder(val stage: Int) : ExamsEvent
    data object OpenReminderSettings : ExamsEvent
    data object CloseReminderSettings : ExamsEvent
    data class SetNotificationsEnabled(val enabled: Boolean) : ExamsEvent
    data class SetExamReminder7Days(val enabled: Boolean) : ExamsEvent
    data class SetExamReminder3Days(val enabled: Boolean) : ExamsEvent
    data class SetExamReminder1Day(val enabled: Boolean) : ExamsEvent
    data class SetExamRegistrationReminderEnabled(val enabled: Boolean) : ExamsEvent
}
