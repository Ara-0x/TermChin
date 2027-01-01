package ir.courseplanner.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ir.courseplanner.app.BuildConfig
import ir.courseplanner.app.data.backup.BackupArchive
import ir.courseplanner.app.data.backup.BackupAttachmentStore
import ir.courseplanner.app.data.backup.BackupCodec
import ir.courseplanner.app.data.backup.BackupCounts
import ir.courseplanner.app.data.backup.BackupReadResult
import ir.courseplanner.app.data.importer.CourseImporter
import ir.courseplanner.app.data.importer.ImportResult
import ir.courseplanner.app.data.importer.MhtHtmlExtractor
import ir.courseplanner.app.data.importer.PooyaHtmlParser
import ir.courseplanner.app.data.local.APP_DATABASE_VERSION
import ir.courseplanner.app.data.model.AcademicTermWithCourses
import ir.courseplanner.app.data.model.AttendancePolicyEntity
import ir.courseplanner.app.data.model.AttendanceRecord
import ir.courseplanner.app.data.model.AttendanceSessionOverride
import ir.courseplanner.app.data.model.AttendanceStats
import ir.courseplanner.app.data.model.AttendanceStatus
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.Conflict
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.CourseDocument
import ir.courseplanner.app.data.model.CourseSection
import ir.courseplanner.app.data.model.CourseWithSections
import ir.courseplanner.app.data.model.DataCounts
import ir.courseplanner.app.data.model.DataDeletionSelection
import ir.courseplanner.app.data.model.DocumentCategory
import ir.courseplanner.app.data.model.DocumentWithCourse
import ir.courseplanner.app.data.model.Exam
import ir.courseplanner.app.data.model.ExamType
import ir.courseplanner.app.data.model.PassedCourse
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.data.model.TermCourseStatus
import ir.courseplanner.app.data.model.WeekType
import ir.courseplanner.app.data.model.normalizeCode
import ir.courseplanner.app.data.preferences.AppColorTheme
import ir.courseplanner.app.data.preferences.DEFAULT_EXAM_VIEW_MODE
import ir.courseplanner.app.data.preferences.EXAM_VIEW_MODE_CALENDAR
import ir.courseplanner.app.data.preferences.EXAM_VIEW_MODE_LIST
import ir.courseplanner.app.data.preferences.PreferencesManager
import ir.courseplanner.app.data.preferences.ThemeMode
import ir.courseplanner.app.data.preferences.TimetableDensity
import ir.courseplanner.app.data.preferences.UserPreferences
import ir.courseplanner.app.data.repository.CourseRepository
import ir.courseplanner.app.engine.AttendanceEngine
import ir.courseplanner.app.engine.AttendanceOverview
import ir.courseplanner.app.engine.BlockedSlot
import ir.courseplanner.app.engine.CourseConstraintRemoval
import ir.courseplanner.app.engine.CourseSuggestionRanker
import ir.courseplanner.app.engine.ExamCenterEngine
import ir.courseplanner.app.engine.ExamWithCourse
import ir.courseplanner.app.engine.OptimizationPreference
import ir.courseplanner.app.engine.PlannerConstraints
import ir.courseplanner.app.engine.ScheduleDiagnosis
import ir.courseplanner.app.engine.ScheduleEngine
import ir.courseplanner.app.engine.ScheduleMetrics
import ir.courseplanner.app.engine.ScoredSchedule
import ir.courseplanner.app.engine.normalizeInstructorName
import ir.courseplanner.app.notifications.AppNotification
import ir.courseplanner.app.notifications.NotificationDeepLinks
import ir.courseplanner.app.notifications.NotificationHistoryStore
import ir.courseplanner.app.notifications.ReminderScheduler
import ir.courseplanner.app.ui.presentation.addcourse.AddCourseEvent
import ir.courseplanner.app.ui.presentation.addcourse.AddCourseUiState
import ir.courseplanner.app.ui.presentation.app.AppEvent
import ir.courseplanner.app.ui.presentation.app.AppUiState
import ir.courseplanner.app.ui.presentation.attendance.AttendanceEvent
import ir.courseplanner.app.ui.presentation.attendance.AttendanceUiState
import ir.courseplanner.app.ui.presentation.courses.CourseFormFeedback
import ir.courseplanner.app.ui.presentation.courses.CourseFormKind
import ir.courseplanner.app.ui.presentation.courses.CoursesEvent
import ir.courseplanner.app.ui.presentation.courses.CoursesUiState
import ir.courseplanner.app.ui.presentation.documents.DocumentsEvent
import ir.courseplanner.app.ui.presentation.documents.DocumentsUiState
import ir.courseplanner.app.ui.presentation.endterm.EndTermEvent
import ir.courseplanner.app.ui.presentation.endterm.EndTermScreenUiState
import ir.courseplanner.app.ui.presentation.exams.ExamFormState
import ir.courseplanner.app.ui.presentation.exams.ExamsEvent
import ir.courseplanner.app.ui.presentation.exams.ExamsUiState
import ir.courseplanner.app.ui.presentation.home.HomeEvent
import ir.courseplanner.app.ui.presentation.home.HomeUiState
import ir.courseplanner.app.ui.presentation.passedcourses.PassedCoursesEvent
import ir.courseplanner.app.ui.presentation.passedcourses.PassedCoursesUiState
import ir.courseplanner.app.ui.presentation.records.AcademicRecordsEvent
import ir.courseplanner.app.ui.presentation.records.AcademicRecordsUiState
import ir.courseplanner.app.ui.presentation.schedule.ScheduleApplyPreview
import ir.courseplanner.app.ui.presentation.schedule.ScheduleEvent
import ir.courseplanner.app.ui.presentation.schedule.ScheduleUiState
import ir.courseplanner.app.ui.presentation.settings.SettingsEvent
import ir.courseplanner.app.ui.presentation.settings.SettingsUiState
import ir.courseplanner.app.update.ApkDownloader
import ir.courseplanner.app.update.ApkInspector
import ir.courseplanner.app.update.ApkVerifier
import ir.courseplanner.app.update.AvailableUpdate
import ir.courseplanner.app.update.DownloadException
import ir.courseplanner.app.update.UpdateChecker
import ir.courseplanner.app.update.UpdateDownloadState
import ir.courseplanner.app.update.UpdateFailure
import ir.courseplanner.app.update.UpdatePromptGate
import ir.courseplanner.app.util.EpochTime
import ir.courseplanner.app.util.JalaliDate
import ir.courseplanner.app.util.JalaliYmd
import ir.courseplanner.app.widget.ScheduleWidgetUpdater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject

enum class AppDestination {
    HOME,
    COURSES,
    SCHEDULE,
    /** Bottom-nav tab: exam management center (dates, countdowns, calendar, reminders). */
    EXAMS,
    /** Sub-screen opened from course details: the documents/syllabus library. */
    DOCUMENTS,
    SETTINGS,
    /** Sub-screen of Courses: smart discovery + add course (not a bottom-nav tab). */
    ADD_COURSE,
    /** Sub-screen of Courses: the student's academic record (passed courses). */
    PASSED_COURSES,
    /** Full page: choose the final status of every course and archive the term. */
    END_TERM,
    /** Full page: archived terms (name, courses, statuses, grades, credits). */
    ACADEMIC_RECORDS,
    /** Full page: recorded absences per course, editable in place. */
    ATTENDANCE,
    /** Full page: in-app notification center (history, filters, read state). */
    NOTIFICATIONS
}

data class ManualSessionInput(
    val dayOfWeek: Int = 0,
    val startTime: String = "08:00",
    val endTime: String = "10:00",
    val location: String = "",
    val weekType: WeekType = WeekType.EVERY_WEEK
)

private data class ReminderSyncInputs(
    val sections: List<SectionWithDetails>,
    val exams: List<ExamWithCourse>,
    val activeCourses: List<Course>,
    val preferences: UserPreferences,
    val attendanceRecords: List<AttendanceRecord>,
    val attendanceOverrides: List<AttendanceSessionOverride>,
    val attendancePolicies: List<AttendancePolicyEntity>
)

/**
 * Dialog/form input → persistable session. [sectionId] is a placeholder (0) for
 * new groups: the repository assigns the real id inside its transaction.
 *
 * Single definition shared by the manual dialogs and the ViewModel, so the
 * sessions that get validated are byte-for-byte the sessions that get stored.
 */
fun ManualSessionInput.toClassSession(sectionId: Long = 0L): ClassSession = ClassSession(
    sectionId = sectionId,
    dayOfWeek = dayOfWeek,
    startTime = startTime.trim(),
    endTime = endTime.trim(),
    location = location.trim(),
    weekType = weekType
)

data class GenerationState(
    val isGenerated: Boolean = false,
    val combinations: List<ScoredSchedule> = emptyList(),
    val rawCombinations: List<List<SectionWithDetails>> = emptyList(),
    val currentIndex: Int = 0,
    val message: String? = null,
    /** Selected courses with zero usable sections (reported, never silently dropped). */
    val skippedCourses: List<String> = emptyList(),
    /** Per-course explanation of which hard constraints removed all groups. */
    val constraintRemovals: List<CourseConstraintRemoval> = emptyList(),
    /** True when the search hit its safety cap (best-so-far is still shown). */
    val truncated: Boolean = false,
    /** Structured explanation populated when zero valid schedules were found. */
    val diagnosis: ScheduleDiagnosis? = null,
    /** Total valid combinations found before the top-K cut (0 when none). */
    val totalValid: Int = 0
) {
    /**
     * True only when the generated result covers EVERY course selected for the
     * generator. An incomplete result stays visible (with the names in
     * [skippedCourses]) but must not be applied over the current program, which
     * is why the Apply button is disabled and `applyCurrentGeneratedSchedule()`
     * refuses the operation.
     */
    val isComplete: Boolean get() = skippedCourses.isEmpty()

    /** The current candidate may replace the user's program. */
    val canApplyCurrent: Boolean get() = isGenerated && combinations.isNotEmpty() && isComplete
}

/** Form state for one course on the end-term screen (survives rotation). */
data class TermCourseDraft(
    val status: TermCourseStatus? = null,
    val grade: String = ""
)

/** One current-term row shown in the end-term form and the final summary. */
data class EndTermCourseItem(
    val courseId: Long,
    val code: String,
    val name: String,
    val credits: Int,
    val sectionCode: String,
    val instructor: String,
    val attendance: AttendanceStats,
    val status: TermCourseStatus?,
    val grade: String
)

data class EndTermUiState(
    val courses: List<EndTermCourseItem> = emptyList(),
    val isSubmitting: Boolean = false,
    val showSummary: Boolean = false,
    val archivedTermId: Long? = null,
    val archivedTermName: String = "",
    val archivedCourseCount: Int = 0,
    val archivedPassedCount: Int = 0,
    val archivedPassedCredits: Int = 0,
    val error: String? = null
) {
    /** Every course has an explicit choice; [TermCourseStatus.INCOMPLETE] counts. */
    val isComplete: Boolean get() = courses.isNotEmpty() && courses.all { it.status != null }

    val passedCount: Int get() = courses.count { it.status == TermCourseStatus.PASSED }
    val failedCount: Int get() = courses.count { it.status == TermCourseStatus.FAILED }
    val withdrawnCount: Int get() = courses.count { it.status == TermCourseStatus.WITHDRAWN }
    val incompleteCount: Int get() = courses.count { it.status == TermCourseStatus.INCOMPLETE }

    val passedCredits: Int
        get() = courses.filter { it.status == TermCourseStatus.PASSED }.sumOf { it.credits }

    val totalCredits: Int get() = courses.sumOf { it.credits }

    fun countOf(status: TermCourseStatus): Int = courses.count { it.status == status }
}

data class AcademicRecordsSummary(
    val termCount: Int = 0,
    val courseCount: Int = 0,
    /** Distinct passed courses, so a re-take never double-counts its credits. */
    val passedCredits: Int = 0
)

enum class CourseSortOrder(val titleFa: String) {
    NAME("نام درس"),
    CREDITS_DESC("بیشترین واحد"),
    CODE("کد درس")
}

@HiltViewModel
class CoursePlannerViewModel @Inject constructor(
    application: Application,
    private val repository: CourseRepository,
    private val preferencesManager: PreferencesManager,
    // Defaults to the real updater because most unit tests construct the
    // ViewModel by hand; Hilt resolves the binding in production.
    private val updateChecker: UpdateChecker = UpdateChecker(),
    private val apkDownloader: ApkDownloader = ApkDownloader(),
    // Tests override this to return canned metadata; production inspects the
    // archive with the platform PackageManager (ApkVerifier.read).
    private val apkInspector: ApkInspector = ApkInspector()
) : AndroidViewModel(application) {

    /** Test hook to pin "now" for deterministic exam countdowns; null = real clock. */
    internal var examNowMillisOverride: Long? = null

    private fun nowMillis(): Long = examNowMillisOverride ?: System.currentTimeMillis()

    val userPreferences: StateFlow<UserPreferences> = preferencesManager.preferences

    // User-defined planner constraints (persisted in Room, normalized).
    private val _plannerConstraints = MutableStateFlow(PlannerConstraints.EMPTY)
    val plannerConstraints: StateFlow<PlannerConstraints> = _plannerConstraints.asStateFlow()

    /** True until the first snapshot of courses arrives from Room. */
    private val _isScheduleLoading = MutableStateFlow(true)

    /** True while a confirmed schedule is being written to the timetable. */
    private val _isSavingSchedule = MutableStateFlow(false)

    /** Search nodes visited by the running generator (live progress feedback). */
    private val _generationProgress = MutableStateFlow(0)

    /** Preview awaiting explicit confirmation; null when no save is pending. */
    private val _pendingApply = MutableStateFlow<ScheduleApplyPreview?>(null)

    /**
     * Runtime builder selection exclusions. Eligibility itself stays persisted
     * on [Course.isSelectedForGeneration] («در برنامه‌ساز» on the Courses tab);
     * by default every active eligible course is selected, and this set only
     * remembers courses the student explicitly unchecked in the builder picker.
     */
    private val _excludedPlannerCourseIds = MutableStateFlow<Set<Long>>(emptySet())

    /** Names of selected courses that became unavailable, keyed by course id. */
    private val _unavailablePlannerSelection = MutableStateFlow<Map<Long, String>>(emptyMap())

    /** Course ids used for the latest generator run (for apply completeness). */
    private var lastGeneratedCourseIds: Set<Long> = emptySet()

    /** Rerun requested while a search was already in flight. */
    private var rerunGenerationAfterCurrent = false

    /**
     * Keeps local reminders and home-screen widgets in sync with the enrolled
     * sections and preferences. Runs on every Flow emission (initial load,
     * course/enrollment edits, settings changes, backup restore, term reset)
     * off the main thread; failures are logged and never crash the UI.
     */
    init {
        viewModelScope.launch {
            try {
                repository.coursesWithSections.first()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The schedule screen still renders its empty state safely.
            } finally {
                _isScheduleLoading.value = false
            }
        }
        viewModelScope.launch {
            try {
                _plannerConstraints.value = repository.getPlannerConstraintsOnce()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("CoursePlannerVM", "Loading planner constraints failed", e)
            }
        }
        viewModelScope.launch {
            val attendanceFlow = combine(
                repository.attendanceRecords,
                repository.attendanceSessionStates,
                repository.attendancePolicies
            ) { records, overrides, policies ->
                Triple(records, overrides, policies)
            }
            combine(
                repository.enrolledSections,
                repository.exams,
                repository.allCourses,
                preferencesManager.preferences,
                attendanceFlow
            ) { sections, exams, courses, preferences, attendance ->
                val courseById = courses.associateBy { it.id }
                val examItems = exams.mapNotNull { exam ->
                    courseById[exam.courseId]?.let { course -> ExamWithCourse(exam, course) }
                }
                ReminderSyncInputs(
                    sections = sections,
                    exams = examItems,
                    activeCourses = courses.filter { !it.isArchived },
                    preferences = preferences,
                    attendanceRecords = attendance.first,
                    attendanceOverrides = attendance.second,
                    attendancePolicies = attendance.third
                )
            }
                .distinctUntilChanged()
                .collect { inputs ->
                    syncRemindersAndWidgets(
                        inputs.sections,
                        inputs.exams,
                        inputs.activeCourses,
                        inputs.preferences,
                        inputs.attendanceRecords,
                        inputs.attendanceOverrides,
                        inputs.attendancePolicies
                    )
                }
        }
        viewModelScope.launch {
            try {
                repository.coursesWithSections.first()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("CoursePlannerVM", "Initial courses load failed", e)
            } finally {
                _coursesDataLoaded.value = true
            }
        }
        // Keeps the runtime builder selection safe when a selected course is
        // archived, deleted or switched off in «در برنامه‌ساز» on Courses. The
        // first snapshot only initializes the baseline (no false notice).
        viewModelScope.launch {
            var previousEligible: Map<Long, String> = emptyMap()
            var initialized = false
            repository.coursesWithSections.collect { active ->
                val eligible = active
                    .filter { !it.course.isArchived && it.course.isSelectedForGeneration }
                    .associate { it.course.id to it.course.name }
                val excludedNow = _excludedPlannerCourseIds.value
                val previousSelectedIds = previousEligible.keys - excludedNow
                val droppedSelected = previousEligible.filterKeys { id ->
                    id !in eligible.keys && id !in excludedNow
                }
                if (droppedSelected.isNotEmpty()) {
                    _unavailablePlannerSelection.update { it + droppedSelected }
                    _excludedPlannerCourseIds.update { it - droppedSelected.keys }
                }
                if (eligible.isNotEmpty()) {
                    _unavailablePlannerSelection.update { it - eligible.keys }
                }
                val currentSelectedIds = eligible.keys - _excludedPlannerCourseIds.value
                if (initialized && previousSelectedIds != currentSelectedIds) {
                    rerunScheduleGeneratorIfGenerated()
                }
                previousEligible = eligible
                initialized = true
            }
        }
    }

    private suspend fun syncRemindersAndWidgets(
        sections: List<SectionWithDetails>,
        exams: List<ExamWithCourse>,
        activeCourses: List<Course>,
        preferences: UserPreferences,
        attendanceRecords: List<AttendanceRecord>,
        attendanceOverrides: List<AttendanceSessionOverride>,
        attendancePolicies: List<AttendancePolicyEntity>
    ) {
        val app = getApplication<Application>()
        withContext(Dispatchers.IO) {
            try {
                val attendanceOverview = if (preferences.attendanceNotificationsEnabled) {
                    val clock = EpochTime.clockAt(System.currentTimeMillis())
                    AttendanceEngine.buildOverview(
                        sections = sections,
                        records = attendanceRecords,
                        overrides = attendanceOverrides,
                        policyEntities = attendancePolicies,
                        preferences = preferences,
                        todayEpochDay = clock.epochDay,
                        nowMinutes = clock.minutesOfDay
                    )
                } else null
                val cancelledKeys = attendanceOverrides
                    .filter { it.isCancelled }
                    .map { "${it.sectionId}:${it.dateEpochDay}:${ClassSession.normalizeDigits(it.startTime.trim())}" }
                    .toSet()
                ReminderScheduler.syncWith(
                    app,
                    sections,
                    preferences,
                    exams = exams,
                    activeCourses = activeCourses,
                    attendanceOverview = attendanceOverview,
                    cancelledSessionKeys = cancelledKeys
                )
                ScheduleWidgetUpdater.updateAllWith(
                    context = app,
                    sections = sections,
                    preferences = preferences,
                    exams = exams,
                    cancelledSessionKeys = cancelledKeys
                )
            } catch (e: Exception) {
                android.util.Log.e("CoursePlannerVM", "Background sync failed", e)
            }
        }
    }

    /** Re-reads wall-clock-sensitive inputs when the app returns to foreground. */
    fun refreshScheduleSurfaces() {
        viewModelScope.launch {
            val app = getApplication<Application>()
            withContext(Dispatchers.IO) {
                try {
                    val preferences = preferencesManager.currentPreferences()
                    val sections = repository.getEnrolledSectionsOnce()
                    val allCourses = repository.getAllCoursesOnce()
                    val courseById = allCourses.associateBy { it.id }
                    val exams = repository.getExamsOnce().mapNotNull { exam ->
                        courseById[exam.courseId]?.let { course -> ExamWithCourse(exam, course) }
                    }
                    val attendanceRecords = repository.attendanceRecords.first()
                    val attendanceOverrides = repository.attendanceSessionStates.first()
                    val attendancePolicies = repository.attendancePolicies.first()
                    val attendanceOverview = if (preferences.attendanceNotificationsEnabled) {
                        val clock = EpochTime.clockAt(System.currentTimeMillis())
                        AttendanceEngine.buildOverview(
                            sections = sections,
                            records = attendanceRecords,
                            overrides = attendanceOverrides,
                            policyEntities = attendancePolicies,
                            preferences = preferences,
                            todayEpochDay = clock.epochDay,
                            nowMinutes = clock.minutesOfDay
                        )
                    } else null
                    val cancelledKeys = attendanceOverrides
                        .filter { it.isCancelled }
                        .map { "${it.sectionId}:${it.dateEpochDay}:${ClassSession.normalizeDigits(it.startTime.trim())}" }
                        .toSet()
                    ReminderScheduler.syncWith(
                        app,
                        sections,
                        preferences,
                        exams = exams,
                        activeCourses = allCourses.filter { !it.isArchived },
                        attendanceOverview = attendanceOverview,
                        cancelledSessionKeys = cancelledKeys
                    )
                    ScheduleWidgetUpdater.updateAllWith(
                        context = app,
                        sections = sections,
                        preferences = preferences,
                        exams = exams,
                        cancelledSessionKeys = cancelledKeys
                    )
                } catch (e: Exception) {
                    android.util.Log.e("CoursePlannerVM", "Schedule refresh failed", e)
                }
            }
        }
    }

    // NOTE: there is deliberately NO startup "cleanup" here. Until v2.5.0 this
    // class ran `repository.clearAllData()` whenever a DataStore marker
    // ("release clean done") was missing — i.e. one lost/never-written flag was
    // enough to erase an existing student's courses, groups, sessions,
    // enrollments and documents on the next launch. The marker existed only to
    // drop sample/demo courses that an early development build shipped; the
    // sample catalog is now loaded explicitly by the user ("بارگذاری نمونه" in
    // Settings), so no automatic deletion may ever run on startup again.

    private val _currentDestination = MutableStateFlow(AppDestination.HOME)
    val currentDestination: StateFlow<AppDestination> = _currentDestination.asStateFlow()

    // ---- Centralized in-app notification center state ----
    private val notificationHistoryStore: NotificationHistoryStore
        get() = NotificationHistoryStore.get(getApplication())
    val notifications: StateFlow<List<AppNotification>>
        get() = notificationHistoryStore.notifications

    fun openNotificationCenter() {
        _currentDestination.value = AppDestination.NOTIFICATIONS
    }

    fun markNotificationRead(id: String) {
        notificationHistoryStore.markRead(id)
    }

    fun markAllNotificationsRead() {
        notificationHistoryStore.markAllRead()
    }

    fun clearNotificationHistory() {
        notificationHistoryStore.clear()
    }

    fun openNotification(notification: AppNotification) {
        notificationHistoryStore.markRead(notification.id)
        navigateByDeepLink(notification.deepLink)
    }

    /** Handles cold-start / onNewIntent deep links from system notifications and widgets. */
    fun handleNotificationDeepLink(deepLink: String?) {
        if (deepLink.isNullOrBlank()) return
        navigateByDeepLink(deepLink)
    }

    private fun navigateByDeepLink(deepLink: String) {
        when {
            deepLink == NotificationDeepLinks.SCHEDULE ->
                _currentDestination.value = AppDestination.SCHEDULE
            deepLink == NotificationDeepLinks.EXAMS ->
                _currentDestination.value = AppDestination.EXAMS
            deepLink == NotificationDeepLinks.EXAM_ADD -> {
                _currentDestination.value = AppDestination.EXAMS
                openExamForm(examId = null, courseId = null)
            }
            deepLink == NotificationDeepLinks.ATTENDANCE ->
                _currentDestination.value = AppDestination.ATTENDANCE
            deepLink == NotificationDeepLinks.NOTIFICATIONS ->
                _currentDestination.value = AppDestination.NOTIFICATIONS
            deepLink == NotificationDeepLinks.COURSES ->
                _currentDestination.value = AppDestination.COURSES
            NotificationDeepLinks.examId(deepLink) != null -> {
                _currentDestination.value = AppDestination.EXAMS
                _examDetailsId.value = NotificationDeepLinks.examId(deepLink)
            }
            NotificationDeepLinks.courseId(deepLink)?.let { courseId ->
                navigateToCourseDocuments(courseId)
            } != null -> Unit
            else -> _currentDestination.value = AppDestination.HOME
        }
    }

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedDepartment = MutableStateFlow<String?>(null)
    val selectedDepartment: StateFlow<String?> = _selectedDepartment.asStateFlow()

    // Default is "my courses": the portal catalog stays hidden until the user
    // adds courses by code, instead of flooding the list with 200+ rows.
    private val _statusFilter = MutableStateFlow(CourseStatusFilter.MY_COURSES)
    val statusFilter: StateFlow<CourseStatusFilter> = _statusFilter.asStateFlow()

    private val _sortOrder = MutableStateFlow(CourseSortOrder.NAME)
    val sortOrder: StateFlow<CourseSortOrder> = _sortOrder.asStateFlow()

    // Extra catalog filters (all default to "no filtering").
    private val _unitsFilter = MutableStateFlow(CourseUnitsFilter.ALL)
    val unitsFilter: StateFlow<CourseUnitsFilter> = _unitsFilter.asStateFlow()

    private val _degreeFilter = MutableStateFlow(CourseDegreeFilter.ALL)
    val degreeFilter: StateFlow<CourseDegreeFilter> = _degreeFilter.asStateFlow()

    /** Day of week 0..5 (Sat..Thu), or null for "any day". */
    private val _dayFilter = MutableStateFlow<Int?>(null)
    val dayFilter: StateFlow<Int?> = _dayFilter.asStateFlow()

    private val _onlyWithSessions = MutableStateFlow(false)
    val onlyWithSessions: StateFlow<Boolean> = _onlyWithSessions.asStateFlow()

    private val _groupFilter = MutableStateFlow(CourseGroupFilter.ALL)
    val groupFilter: StateFlow<CourseGroupFilter> = _groupFilter.asStateFlow()

    private val _materialFilter = MutableStateFlow(CourseMaterialFilter.ALL)
    val materialFilter: StateFlow<CourseMaterialFilter> = _materialFilter.asStateFlow()

    private val _detailsCourseId = MutableStateFlow<Long?>(null)
    val detailsCourseId: StateFlow<Long?> = _detailsCourseId.asStateFlow()

    private val _courseFormFeedback = MutableStateFlow<CourseFormFeedback?>(null)
    val courseFormFeedback: StateFlow<CourseFormFeedback?> = _courseFormFeedback.asStateFlow()
    private var nextCourseFormFeedbackId = 1L

    /** False only until Room delivers the first courses snapshot (loading UI). */
    private val _coursesDataLoaded = MutableStateFlow(false)

    private val _optimizationPreference = MutableStateFlow(OptimizationPreference.BALANCED)
    val optimizationPreference: StateFlow<OptimizationPreference> = _optimizationPreference.asStateFlow()

    val enrolledSections: StateFlow<List<SectionWithDetails>> = repository.enrolledSections
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allSections: StateFlow<List<SectionWithDetails>> = repository.allSectionsWithDetails
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val coursesWithSections: StateFlow<List<CourseWithSections>> = repository.coursesWithSections
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val archivedCoursesWithSections: StateFlow<List<CourseWithSections>> =
        repository.archivedCoursesWithSections
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allCourses: StateFlow<List<Course>> = repository.allCourses
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allDocuments: StateFlow<List<CourseDocument>> = repository.allDocuments
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // All documents paired with their Course entity
    val documentsWithCourse: StateFlow<List<DocumentWithCourse>> = combine(
        allDocuments,
        allCourses
    ) { docs, courses ->
        val courseMap = courses.associateBy { it.id }
        docs.mapNotNull { doc ->
            val course = courseMap[doc.courseId]
            if (course != null) {
                DocumentWithCourse(document = doc, course = course)
            } else {
                null
            }
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Precomputed Courses-screen lookups: the Lazy list renders dozens of rows,
    // so per-row full-list scans (filter/count over ALL sections or documents)
    // are replaced by these O(1) maps derived once per data change.
    val sectionsByCourse: StateFlow<Map<Long, List<SectionWithDetails>>> = allSections
        .map { sections -> sections.groupBy { it.course.id } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val documentCountByCourse: StateFlow<Map<Long, Int>> = documentsWithCourse
        .map { docs -> docs.groupingBy { it.course.id }.eachCount() }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val documentsByCourse: StateFlow<Map<Long, List<CourseDocument>>> = allDocuments
        .map { docs -> docs.groupBy { it.courseId } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val departmentNames: StateFlow<List<String>> = coursesWithSections
        .map { courses ->
            listOf("همه") + courses.map { it.course.department }.filter { it.isNotBlank() }.distinct()
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), listOf("همه"))

    /** Portal-catalog courses not yet added to \"my courses\" (empty-state hint). */
    val catalogOnlyCourseCount: StateFlow<Int> = coursesWithSections
        .map { courses ->
            courses.count { cws ->
                !cws.course.isSelectedForGeneration && cws.sections.none { it.section.isEnrolled }
            }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    // Document Filters
    private val _selectedDocCourseId = MutableStateFlow<Long?>(null)
    val selectedDocCourseId: StateFlow<Long?> = _selectedDocCourseId.asStateFlow()

    private val _selectedDocCategory = MutableStateFlow<DocumentCategory?>(null)
    val selectedDocCategory: StateFlow<DocumentCategory?> = _selectedDocCategory.asStateFlow()

    private val _docSearchQuery = MutableStateFlow("")
    val docSearchQuery: StateFlow<String> = _docSearchQuery.asStateFlow()

    private val _onlyBookmarkedDocs = MutableStateFlow(false)
    val onlyBookmarkedDocs: StateFlow<Boolean> = _onlyBookmarkedDocs.asStateFlow()

    val filteredDocuments: StateFlow<List<DocumentWithCourse>> = combine(
        documentsWithCourse,
        _selectedDocCourseId,
        _selectedDocCategory,
        _docSearchQuery,
        _onlyBookmarkedDocs
    ) { list, courseId, category, query, onlyBookmarked ->
        list.filter { dwc ->
            val matchesCourse = courseId == null || dwc.course.id == courseId
            val matchesCategory = category == null || dwc.document.category == category
            val matchesBookmarked = !onlyBookmarked || dwc.document.isBookmarked
            val matchesQuery = query.isBlank() ||
                dwc.document.title.contains(query, ignoreCase = true) ||
                dwc.document.contentNotes.contains(query, ignoreCase = true) ||
                (dwc.document.fileName?.contains(query, ignoreCase = true) == true) ||
                dwc.course.name.contains(query, ignoreCase = true) ||
                dwc.course.code.contains(query, ignoreCase = true)

            matchesCourse && matchesCategory && matchesBookmarked && matchesQuery
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Filtered courses: scope + text/department/sort first, then units, degree,
    // day, has-sessions, groups and syllabus filters. Each stage is a pure
    // predicate over the stored entities so the results stay unit-testable.
    private val courseScopeSlice = combine(
        coursesWithSections,
        archivedCoursesWithSections,
        _searchQuery,
    ) { active, archived, query -> Triple(active, archived, query) }

    private val baseFilteredCourses: StateFlow<List<CourseWithSections>> = combine(
        courseScopeSlice,
        _selectedDepartment,
        _statusFilter,
        _sortOrder,
    ) { (active, archived, query), dept, status, sort ->
        val source = if (status == CourseStatusFilter.ARCHIVED) archived else active
        val filtered = source.filter { cws ->
            val matchQuery = courseMatchesSearch(cws, query)
            val matchDept = dept == null ||
                cws.course.department.equals(dept, ignoreCase = true)
            status.matches(cws) && matchQuery && matchDept
        }
        when (sort) {
            CourseSortOrder.NAME -> filtered.sortedBy { it.course.name }
            CourseSortOrder.CREDITS_DESC -> filtered.sortedByDescending { it.course.credits }
            CourseSortOrder.CODE -> filtered.sortedBy { it.course.code }
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val preFilteredCourses: StateFlow<List<CourseWithSections>> = combine(
        baseFilteredCourses,
        _unitsFilter,
        _degreeFilter,
        _dayFilter,
        _onlyWithSessions,
    ) { courses, units, degree, day, withSessions ->
        courses.filter { cws ->
            units.matches(cws.course.credits) &&
                degree.matches(cws.course.degree) &&
                (day == null || courseHasSessionOnDay(cws, day)) &&
                (!withSessions || courseHasAnySession(cws))
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredCourses: StateFlow<List<CourseWithSections>> = combine(
        preFilteredCourses,
        _groupFilter,
        _materialFilter,
        documentCountByCourse,
    ) { courses, groupFilter, materialFilter, docCounts ->
        courses.filter { cws ->
            groupFilter.matches(cws) &&
                materialFilter.matches(docCounts[cws.course.id] ?: 0)
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Enrolled sections conflicts (definite only — exam same-day unknowns are warnings).
    val enrolledConflicts: StateFlow<List<Conflict>> = enrolledSections
        .map { ScheduleEngine.findAllConflicts(it) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Same exam day with incomplete times — shown as warnings, never blocking. */
    val enrolledExamWarnings: StateFlow<List<Conflict>> = enrolledSections
        .map { ScheduleEngine.findExamWarnings(it) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Enrolled metrics
    val enrolledMetrics: StateFlow<ScheduleMetrics> = enrolledSections
        .map { ScheduleEngine.computeMetrics(it) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ScheduleMetrics(0, 0, 0, 0f, 0))

    // ---------------------------------------------------------------------
    // Passed courses (academic record)
    // ---------------------------------------------------------------------

    val passedCourses: StateFlow<List<PassedCourse>> = repository.passedCourses
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Normalized codes, used for the non-blocking «قبلاً پاس شده» badge. */
    val passedCourseCodes: StateFlow<Set<String>> = passedCourses
        .map { list -> list.map { normalizeCode(it.code) }.toSet() }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val passedCourseCount: StateFlow<Int> = passedCourses
        .map { it.size }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val passedCourseCredits: StateFlow<Int> = passedCourses
        .map { list -> list.sumOf { it.credits } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    // ---------------------------------------------------------------------
    // Attendance
    // ---------------------------------------------------------------------

    val attendanceRecords: StateFlow<List<AttendanceRecord>> = repository.attendanceRecords
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Cancelled-session marks and session notes; sessions themselves stay virtual. */
    val attendanceSessionStates: StateFlow<List<AttendanceSessionOverride>> =
        repository.attendanceSessionStates
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Optional per-course attendance policy overrides (null fields inherit settings). */
    val attendancePolicies: StateFlow<List<AttendancePolicyEntity>> =
        repository.attendancePolicies
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Per-group aggregate for the attendance sheet/summary. */
    val attendanceBySection: StateFlow<Map<Long, AttendanceStats>> = attendanceRecords
        .map { records -> records.groupBy { it.sectionId }.mapValues { AttendanceStats.from(it.value) } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    /**
     * Per-course aggregate: a group's records are rolled up to its course so
     * the dashboard can warn about the limit at the level the student thinks
     * in (the course), while the sheet still writes against the group.
     */
    val attendanceByCourse: StateFlow<Map<Long, AttendanceStats>> = combine(
        attendanceRecords,
        allSections
    ) { records, sections ->
        val courseBySection = sections.associate { it.section.id to it.course.id }
        val grouped = mutableMapOf<Long, AttendanceStats>()
        for (record in records) {
            val courseId = courseBySection[record.sectionId] ?: continue
            grouped[courseId] = (grouped[courseId] ?: AttendanceStats()) + statsOf(record)
        }
        grouped
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    /** Live counts for the advanced-deletion dialog. */
    val dataCounts: StateFlow<DataCounts> = repository.dataCounts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DataCounts())

    // ---------------------------------------------------------------------
    // End of term / academic records
    // ---------------------------------------------------------------------

    /** Number of courses in the current term (selected for the generator OR enrolled). */
    val currentTermCourseCount: StateFlow<Int> = coursesWithSections
        .map { courses ->
            courses.count { cws ->
                cws.course.isSelectedForGeneration || cws.sections.any { it.section.isEnrolled }
            }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val academicTerms: StateFlow<List<AcademicTermWithCourses>> = repository.academicTerms
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Latest archived-term label per course id (for archived-course history rows). */
    val lastArchivedTermByCourse: StateFlow<Map<Long, String>> = academicTerms
        .map { terms ->
            val result = mutableMapOf<Long, String>()
            terms.sortedBy { it.term.endedAt }.forEach { termWithCourses ->
                termWithCourses.courses.forEach { archived ->
                    if (archived.course.courseId > 0L) {
                        result[archived.course.courseId] = termWithCourses.term.name
                    }
                }
            }
            result
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    /**
     * Overall record facts. Credits are summed over DISTINCT normalized codes,
     * so passing the same course again in a later term never inflates the total.
     */
    val academicRecordsSummary: StateFlow<AcademicRecordsSummary> = academicTerms
        .map { terms ->
            val archivedCourses = terms.flatMap { it.courses }.map { it.course }
            val distinctPassed = archivedCourses
                .filter { it.status == TermCourseStatus.PASSED }
                .distinctBy { normalizeCode(it.code) }
            AcademicRecordsSummary(
                termCount = terms.size,
                courseCount = archivedCourses.size,
                passedCredits = distinctPassed.sumOf { it.credits }
            )
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            AcademicRecordsSummary()
        )

    private val _endTermDrafts = MutableStateFlow<Map<Long, TermCourseDraft>>(emptyMap())

    private data class EndTermFlags(
        val isSubmitting: Boolean = false,
        val showSummary: Boolean = false,
        val archivedTermId: Long? = null,
        val archivedTermName: String = "",
        val archivedCourseCount: Int = 0,
        val archivedPassedCount: Int = 0,
        val archivedPassedCredits: Int = 0,
        val error: String? = null
    )

    private val _endTermFlags = MutableStateFlow(EndTermFlags())

    private val _showStartNewTermDialog = MutableStateFlow(false)
    val showStartNewTermDialog: StateFlow<Boolean> = _showStartNewTermDialog.asStateFlow()

    /**
     * The end-term form: live current-term rows + the user's draft choices.
     * Draft state lives in the ViewModel so rotating the screen (or a data
     * refresh from another tab) cannot silently discard the student's work.
     */
    val endTermState: StateFlow<EndTermUiState> = combine(
        coursesWithSections,
        attendanceByCourse,
        _endTermDrafts,
        _endTermFlags
    ) { courses, attendance, drafts, flags ->
        val items = courses.filter { cws ->
            cws.course.isSelectedForGeneration || cws.sections.any { it.section.isEnrolled }
        }.map { cws ->
            val enrolled = cws.sections.firstOrNull { it.section.isEnrolled }
            val draft = drafts[cws.course.id] ?: TermCourseDraft()
            EndTermCourseItem(
                courseId = cws.course.id,
                code = cws.course.code,
                name = cws.course.name,
                credits = cws.course.credits,
                sectionCode = enrolled?.section?.sectionCode.orEmpty(),
                instructor = enrolled?.section?.instructor.orEmpty(),
                attendance = attendance[cws.course.id] ?: AttendanceStats(),
                status = draft.status,
                grade = draft.grade
            )
        }.sortedBy { it.name }
        EndTermUiState(
            courses = items,
            isSubmitting = flags.isSubmitting,
            showSummary = flags.showSummary,
            archivedTermId = flags.archivedTermId,
            archivedTermName = flags.archivedTermName,
            archivedCourseCount = flags.archivedCourseCount,
            archivedPassedCount = flags.archivedPassedCount,
            archivedPassedCredits = flags.archivedPassedCredits,
            error = flags.error
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), EndTermUiState())

    private fun statsOf(record: AttendanceRecord): AttendanceStats = when (record.status) {
        AttendanceStatus.PRESENT -> AttendanceStats(present = 1)
        AttendanceStatus.ABSENT -> AttendanceStats(absent = 1)
        AttendanceStatus.LATE -> AttendanceStats(late = 1)
        AttendanceStatus.EXCUSED -> AttendanceStats(excused = 1)
    }

    /**
     * Wall-clock tick driving the Home dashboard's time-sensitive UI
     * (ongoing/upcoming status, countdowns, day rollover). Emits the current
     * epoch millis every [DASHBOARD_TICK_MS]; minute-granular display derived
     * from it changes at most once a minute, so recomposition stays cheap.
     * WhileSubscribed: no collectors (background) → the loop stops, no leaked
     * jobs, no competing timers; Foreground return restarts it with fresh time.
     */
    val dashboardTick: StateFlow<Long> = kotlinx.coroutines.flow.flow {
        while (true) {
            emit(System.currentTimeMillis())
            kotlinx.coroutines.delay(DASHBOARD_TICK_MS)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), System.currentTimeMillis())

    // Schedule Generator State
    private val _generationState = MutableStateFlow(GenerationState())
    val generationState: StateFlow<GenerationState> = _generationState.asStateFlow()

    // Status Messages
    private val _userMessage = MutableStateFlow<String?>(null)
    val userMessage: StateFlow<String?> = _userMessage.asStateFlow()

    private val _isErrorMessage = MutableStateFlow(false)
    val isErrorMessage: StateFlow<Boolean> = _isErrorMessage.asStateFlow()

    /**
     * Parsed ZIP backup waiting for explicit confirmation. Null when no restore
     * dialog is open; the database is untouched until [confirmBackupRestore].
     */
    private val _pendingBackupRestore = MutableStateFlow<BackupArchive?>(null)
    val pendingBackupRestore: StateFlow<BackupArchive?> = _pendingBackupRestore.asStateFlow()

    /**
     * True while the schedule generator is searching. The search walks a large
     * combination space on slower devices, so the screen has to say "working"
     * (and refuse a second tap) instead of looking frozen.
     */
    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private fun showInfo(message: String) {
        _isErrorMessage.value = false
        _userMessage.value = message
    }

    private fun showError(message: String) {
        _isErrorMessage.value = true
        _userMessage.value = message
    }

    /**
     * Runs a repository write inside a structured, user-visible error boundary:
     * - thrown exceptions (disk full, IO, constraint races) become a visible
     *   error snackbar instead of a silently swallowed coroutine failure;
     * - CancellationException is never caught (structured concurrency stays intact).
     */
    private inline fun launchDbWrite(
        crossinline onErrorMessage: () -> String = { "خطا در ذخیره اطلاعات؛ لطفاً دوباره تلاش کنید." },
        crossinline block: suspend () -> Unit
    ) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("CoursePlannerVM", "DB write failed", e)
                showError(onErrorMessage())
            }
        }
    }

    fun navigateTo(destination: AppDestination) {
        // Re-selecting the current tab is a no-op so page composition/state is
        // never torn down by an accidental double tap.
        if (_currentDestination.value == destination) return
        _currentDestination.value = destination
    }

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    fun onDepartmentSelected(dept: String?) {
        _selectedDepartment.value = dept
    }

    fun setStatusFilter(filter: CourseStatusFilter) {
        _statusFilter.value = filter
    }

    fun setSortOrder(order: CourseSortOrder) {
        _sortOrder.value = order
    }

    fun setUnitsFilter(filter: CourseUnitsFilter) {
        _unitsFilter.value = filter
    }

    fun setDegreeFilter(filter: CourseDegreeFilter) {
        _degreeFilter.value = filter
    }

    fun setDayFilter(dayOfWeek: Int?) {
        _dayFilter.value = dayOfWeek?.takeIf { it in 0..5 }
    }

    fun setOnlyWithSessions(only: Boolean) {
        _onlyWithSessions.value = only
    }

    fun setGroupFilter(filter: CourseGroupFilter) {
        _groupFilter.value = filter
    }

    fun setMaterialFilter(filter: CourseMaterialFilter) {
        _materialFilter.value = filter
    }

    fun openCourseDetails(courseId: Long) {
        _detailsCourseId.value = courseId
    }

    fun closeCourseDetails() {
        _detailsCourseId.value = null
    }

    fun clearCourseFormFeedback() {
        _courseFormFeedback.value = null
    }

    private fun publishCourseFormFeedback(
        form: CourseFormKind,
        success: Boolean,
        message: String,
    ) {
        _courseFormFeedback.value = CourseFormFeedback(
            id = nextCourseFormFeedbackId++,
            form = form,
            success = success,
            message = message,
        )
    }

    // Add-course discovery screen state: its own local search keeps the
    // Courses tab search untouched, but both read the same Room sources.
    private val _addCourseQuery = MutableStateFlow("")
    val addCourseQuery: StateFlow<String> = _addCourseQuery.asStateFlow()

    fun onAddCourseQueryChange(query: String) {
        _addCourseQuery.value = query
    }

    /** Courses → smart discovery sub-screen; back returns to «دروس من». */
    fun openAddCourse() {
        _addCourseQuery.value = ""
        _currentDestination.value = AppDestination.ADD_COURSE
    }

    /**
     * Ranked catalog for the discovery screen, computed off the main thread:
     * real groups + enrolled program + optimization preference. Query
     * filtering is applied on top so the full result stays reachable.
     */
    private val rankedCatalogSuggestions: StateFlow<List<CourseSuggestionRanker.CourseSuggestion>> =
        combine(
            coursesWithSections,
            sectionsByCourse,
            enrolledSections,
            _optimizationPreference
        ) { courses, byCourse, enrolled, preference ->
            CourseSuggestionRanker.rank(courses, byCourse, enrolled, preference)
        }.flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Ranked catalog filtered by the discovery search (blank = everything). */
    val addCourseSuggestions: StateFlow<List<CourseSuggestionRanker.CourseSuggestion>> =
        combine(rankedCatalogSuggestions, _addCourseQuery) { ranked, query ->
            if (query.isBlank()) ranked
            else ranked.filter { suggestion ->
                coursesWithSections.value.firstOrNull { it.course.id == suggestion.course.id }
                    ?.let { CourseSuggestionRanker.matchesQuery(it, query) } == true
            }
        }.flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Courses the student can still add (header count), excluding «دروس من». */
    val addableCourseCount: StateFlow<Int> = rankedCatalogSuggestions
        .map { ranked -> ranked.count { !it.alreadyAdded } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    /** Number of non-default catalog filters (for the filter-panel badge). */
    fun activeFilterCount(): Int {
        var count = 0
        if (_selectedDepartment.value != null) count++
        if (_statusFilter.value != CourseStatusFilter.MY_COURSES) count++
        if (_unitsFilter.value != CourseUnitsFilter.ALL) count++
        if (_degreeFilter.value != CourseDegreeFilter.ALL) count++
        if (_dayFilter.value != null) count++
        if (_onlyWithSessions.value) count++
        if (_groupFilter.value != CourseGroupFilter.ALL) count++
        if (_materialFilter.value != CourseMaterialFilter.ALL) count++
        return count
    }

    /** Resets every course-list filter (including search) to its default. */
    fun clearCourseFilters() {
        _searchQuery.value = ""
        _selectedDepartment.value = null
        _statusFilter.value = CourseStatusFilter.MY_COURSES
        _unitsFilter.value = CourseUnitsFilter.ALL
        _degreeFilter.value = CourseDegreeFilter.ALL
        _dayFilter.value = null
        _onlyWithSessions.value = false
        _groupFilter.value = CourseGroupFilter.ALL
        _materialFilter.value = CourseMaterialFilter.ALL
    }

    fun setColorTheme(theme: AppColorTheme) {
        preferencesManager.setColorTheme(theme)
    }

    fun setThemeMode(mode: ThemeMode) {
        preferencesManager.setThemeMode(mode)
    }

    fun setStudentProfile(name: String, major: String, semester: String) {
        preferencesManager.setStudentProfile(name, major, semester)
    }

    fun setCreditTarget(target: Int) {
        preferencesManager.setCreditTarget(target)
    }

    fun setShowThursday(show: Boolean) {
        preferencesManager.setShowThursday(show)
    }

    fun setTimetableDensity(density: TimetableDensity) {
        preferencesManager.setTimetableDensity(density)
    }

    fun setSemesterStartEpochDay(epochDay: Long?) {
        preferencesManager.setSemesterStartEpochDay(epochDay)
    }

    fun setFirstWeekIsOdd(firstWeekIsOdd: Boolean) {
        preferencesManager.setFirstWeekIsOdd(firstWeekIsOdd)
    }

    fun setSemesterWeeks(weeks: Int) {
        preferencesManager.setSemesterWeeks(weeks)
    }

    fun setAbsenceLimit(limit: Int) {
        preferencesManager.setAbsenceLimit(limit)
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        preferencesManager.setNotificationsEnabled(enabled)
    }

    fun setReminderLeadMinutes(minutes: Int) {
        preferencesManager.setReminderLeadMinutes(minutes)
    }

    /** Courses → academic record sub-screen; back returns to «دروس من». */
    fun openPassedCourses() {
        _currentDestination.value = AppDestination.PASSED_COURSES
    }

    // ---------------------------------------------------------------------
    // End of term / start of a new term
    // ---------------------------------------------------------------------

    /** Opens the form from a fresh draft; nothing is written until final confirm. */
    fun openEndTerm() {
        _endTermDrafts.value = emptyMap()
        _endTermFlags.value = EndTermFlags()
        _currentDestination.value = AppDestination.END_TERM
    }

    fun openAcademicRecords() {
        _currentDestination.value = AppDestination.ACADEMIC_RECORDS
    }

    /** Home attendance card → the editable absence page. */
    fun openAttendance() {
        _currentDestination.value = AppDestination.ATTENDANCE
    }

    fun setEndTermStatus(courseId: Long, status: TermCourseStatus) {
        _endTermDrafts.value = _endTermDrafts.value.toMutableMap().apply {
            val current = this[courseId] ?: TermCourseDraft()
            this[courseId] = current.copy(status = status)
        }
        if (_endTermFlags.value.error != null) {
            _endTermFlags.value = _endTermFlags.value.copy(error = null)
        }
    }

    fun setEndTermGrade(courseId: Long, grade: String) {
        _endTermDrafts.value = _endTermDrafts.value.toMutableMap().apply {
            val current = this[courseId] ?: TermCourseDraft()
            this[courseId] = current.copy(grade = grade)
        }
    }

    /** Shows the review step; refuses while any course is still unanswered. */
    fun reviewEndTerm() {
        val state = endTermState.value
        when {
            !userPreferences.value.isTermActive ->
                showError("ترم فعلی از قبل بسته شده است.")
            state.courses.isEmpty() ->
                showError("درسی برای ثبت پایان ترم وجود ندارد.")
            !state.isComplete ->
                showError("برای همهٔ درس‌ها یک وضعیت نهایی انتخاب کنید.")
            else -> _endTermFlags.value = _endTermFlags.value.copy(
                showSummary = true,
                error = null
            )
        }
    }

    fun editEndTerm() {
        _endTermFlags.value = _endTermFlags.value.copy(showSummary = false, error = null)
    }

    /**
     * Final confirmation. The repository archives everything in ONE database
     * transaction; the DataStore "active term" flag is flipped only AFTER that
     * succeeds. Cancelling before this point writes nothing at all.
     *
     * [termName] is the label the student confirms for the archive, so the
     * academic record is never named behind their back.
     */
    fun confirmEndTerm(termName: String) {
        val safeTermName = termName.trim()
        if (safeTermName.isBlank()) {
            showError("نام ترم نمی‌تواند خالی باشد.")
            return
        }
        val state = endTermState.value
        if (_endTermFlags.value.isSubmitting) return
        if (state.courses.isEmpty()) {
            showError("درسی برای ثبت پایان ترم وجود ندارد.")
            return
        }
        if (!state.isComplete) {
            showError("برای همهٔ درس‌ها یک وضعیت نهایی انتخاب کنید.")
            return
        }
        val preferences = userPreferences.value
        if (!preferences.isTermActive) {
            showError("ترم فعلی از قبل بسته شده است.")
            return
        }
        val entries = state.courses.associate { course ->
            course.courseId to CourseRepository.EndTermCourseEntry(
                status = course.status!!,
                grade = course.grade
            )
        }
        _endTermFlags.value = _endTermFlags.value.copy(isSubmitting = true, error = null)
        viewModelScope.launch {
            try {
                when (
                    val result = repository.endCurrentTerm(
                        termName = safeTermName,
                        startEpochDay = preferences.semesterStartEpochDay,
                        endEpochDay = JalaliDate.todayEpochDay(),
                        entries = entries
                    )
                ) {
                    is CourseRepository.EndTermResult.Success -> {
                        // Durable write first, then the UI may say "finished".
                        // A DataStore failure must NOT be reported as a failed
                        // archive: the database snapshot is already committed.
                        val activeFlagSaved = try {
                            preferencesManager.endActiveTerm(safeTermName)
                            true
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            android.util.Log.e("CoursePlannerVM", "Term active flag write failed", e)
                            false
                        }
                        _generationState.value = GenerationState()
                        _endTermFlags.value = EndTermFlags(
                            archivedTermId = result.termId,
                            archivedTermName = safeTermName,
                            archivedCourseCount = state.courses.size,
                            archivedPassedCount = state.passedCount,
                            archivedPassedCredits = state.passedCredits
                        )
                        val archiveMessage =
                            "ترم «$safeTermName» آرشیو شد؛ " +
                                "${JalaliDate.toFaDigits(result.archivedCourses)} درس در سوابق تحصیلی ثبت شد."
                        if (activeFlagSaved) {
                            showInfo(archiveMessage)
                        } else {
                            showError(
                                archiveMessage +
                                    " اما وضعیت «ترم فعال» ذخیره نشد؛ با «شروع ترم جدید» ادامه دهید."
                            )
                        }
                    }
                    is CourseRepository.EndTermResult.MissingStatuses -> {
                        val message = "وضعیت این درس‌ها مشخص نشده است: " +
                            result.courseNames.joinToString("، ")
                        _endTermFlags.value = _endTermFlags.value.copy(
                            isSubmitting = false,
                            showSummary = false,
                            error = message
                        )
                        showError(message)
                    }
                    CourseRepository.EndTermResult.NoCourses -> {
                        _endTermFlags.value = _endTermFlags.value.copy(
                            isSubmitting = false,
                            showSummary = false,
                            error = "درسی برای ثبت پایان ترم وجود ندارد."
                        )
                        showError("درسی برای ثبت پایان ترم وجود ندارد.")
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("CoursePlannerVM", "End-term archive failed", e)
                _endTermFlags.value = _endTermFlags.value.copy(
                    isSubmitting = false,
                    error = "آرشیو ترم ناموفق بود؛ هیچ تغییری ذخیره نشد. لطفاً دوباره تلاش کنید."
                )
                showError("آرشیو ترم ناموفق بود؛ هیچ تغییری ذخیره نشد. لطفاً دوباره تلاش کنید.")
            }
        }
    }

    fun requestStartNewTerm() {
        _showStartNewTermDialog.value = true
    }

    fun dismissStartNewTerm() {
        _showStartNewTermDialog.value = false
    }

    /**
     * Creates the next term: just a name + start date and the active flag.
     * Choosing courses is deliberately optional and can happen later.
     */
    fun startNewTerm(name: String, startEpochDay: Long?) {
        if (name.isBlank()) {
            showError("نام ترم جدید نمی‌تواند خالی باشد.")
            return
        }
        val alreadyArchived = _endTermFlags.value.archivedTermId != null
        if (userPreferences.value.isTermActive && !alreadyArchived) {
            showError("ابتدا ترم فعلی را با «ثبت پایان ترم» ببندید.")
            return
        }
        viewModelScope.launch {
            try {
                preferencesManager.startNewTerm(name.trim(), startEpochDay)
                _generationState.value = GenerationState()
                _endTermDrafts.value = emptyMap()
                _endTermFlags.value = EndTermFlags()
                _showStartNewTermDialog.value = false
                _currentDestination.value = AppDestination.HOME
                showInfo(
                    "ترم «${name.trim()}» آغاز شد؛ از «دروس» می‌توانید درس‌های این ترم را انتخاب کنید."
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("CoursePlannerVM", "Starting a new term failed", e)
                showError("شروع ترم جدید ناموفق بود؛ لطفاً دوباره تلاش کنید.")
            }
        }
    }

    // ---------------------------------------------------------------------
    // Passed course actions
    // ---------------------------------------------------------------------

    fun addPassedCourse(
        code: String,
        name: String,
        credits: Int,
        grade: String?,
        termLabel: String?,
        note: String
    ) {
        savePassedCourse(
            PassedCourse(
                code = code,
                name = name,
                credits = credits,
                grade = grade,
                termLabel = termLabel,
                note = note
            )
        )
    }

    fun updatePassedCourse(
        id: Long,
        code: String,
        name: String,
        credits: Int,
        grade: String?,
        termLabel: String?,
        note: String
    ) {
        savePassedCourse(
            PassedCourse(
                id = id,
                code = code,
                name = name,
                credits = credits,
                grade = grade,
                termLabel = termLabel,
                note = note
            )
        )
    }

    private fun savePassedCourse(course: PassedCourse) {
        launchDbWrite(onErrorMessage = { "ذخیرهٔ درس پاس‌شده ناموفق بود." }) {
            when (repository.savePassedCourse(course)) {
                is CourseRepository.PassedCourseResult.Success -> showInfo(
                    if (course.id == 0L) "درس پاس‌شده «${course.name.trim()}» ثبت شد."
                    else "درس پاس‌شده «${course.name.trim()}» ویرایش شد."
                )
                CourseRepository.PassedCourseResult.BlankCode ->
                    showError("کد درس نمی‌تواند خالی باشد.")
                CourseRepository.PassedCourseResult.BlankName ->
                    showError("نام درس نمی‌تواند خالی باشد.")
                CourseRepository.PassedCourseResult.InvalidCredits ->
                    showError("تعداد واحد باید بین ۰ تا ۳۰ باشد.")
                CourseRepository.PassedCourseResult.DuplicateCode ->
                    showError("این کد قبلاً در دروس پاس‌شده ثبت شده است.")
                CourseRepository.PassedCourseResult.NotFound ->
                    showError("درس پاس‌شده پیدا نشد؛ ممکن است قبلاً حذف شده باشد.")
            }
        }
    }

    fun deletePassedCourse(id: Long, name: String) {
        launchDbWrite(onErrorMessage = { "حذف درس پاس‌شده ناموفق بود." }) {
            repository.deletePassedCourse(id)
            showInfo("درس پاس‌شده «$name» حذف شد.")
        }
    }

    // ---------------------------------------------------------------------
    // Attendance actions
    // ---------------------------------------------------------------------

    fun markAttendance(
        sectionId: Long,
        dateEpochDay: Long,
        startTime: String,
        endTime: String,
        status: AttendanceStatus,
        note: String = ""
    ) {
        launchDbWrite(onErrorMessage = { "ثبت حضور ناموفق بود." }) {
            val saved = repository.markAttendance(
                sectionId = sectionId,
                dateEpochDay = dateEpochDay,
                startTime = startTime,
                endTime = endTime,
                status = status,
                note = note
            )
            if (saved) {
                showInfo("وضعیت «${status.titleFa}» برای این جلسه ثبت شد.")
            } else {
                showError("گروه این جلسه پیدا نشد؛ ممکن است حذف شده باشد.")
            }
        }
    }

    fun clearAttendance(sectionId: Long, dateEpochDay: Long, startTime: String) {
        launchDbWrite(onErrorMessage = { "حذف ثبت حضور ناموفق بود." }) {
            repository.clearAttendance(sectionId, dateEpochDay, startTime)
            showInfo("ثبت حضور این جلسه حذف شد.")
        }
    }

    fun deleteAttendance(id: Long) {
        launchDbWrite(onErrorMessage = { "حذف سابقهٔ حضور ناموفق بود." }) {
            repository.deleteAttendance(id)
            showInfo("سابقهٔ حضور حذف شد.")
        }
    }

    /**
     * Cancels / re-activates one generated session. Cancelling removes any
     * attendance record for that occurrence so a cancelled class can never be
     * counted as an absence; the confirmation is a single quiet snackbar.
     */
    fun setSessionCancelled(
        sectionId: Long,
        dateEpochDay: Long,
        startTime: String,
        endTime: String,
        cancelled: Boolean,
        note: String? = null
    ) {
        launchDbWrite(onErrorMessage = { "تغییر وضعیت جلسه ناموفق بود." }) {
            val saved = repository.setSessionCancelled(
                sectionId = sectionId,
                dateEpochDay = dateEpochDay,
                startTime = startTime,
                endTime = endTime,
                cancelled = cancelled,
                note = note
            )
            if (saved) {
                if (cancelled) showInfo("جلسه لغو شد و از آمار حضور و غیاب کنار گذاشته شد.")
                else showInfo("جلسه دوباره فعال شد.")
            } else {
                showError("گروه این جلسه پیدا نشد؛ ممکن است حذف شده باشد.")
            }
        }
    }

    fun setCourseAttendancePolicy(
        courseId: Long,
        absenceLimit: Int?,
        lateCountsAsPresent: Boolean?,
        excusedCountsAsAbsence: Boolean?
    ) {
        launchDbWrite(onErrorMessage = { "ذخیرهٔ سیاست حضور و غیاب ناموفق بود." }) {
            repository.setCourseAttendancePolicy(
                courseId = courseId,
                absenceLimit = absenceLimit,
                lateCountsAsPresent = lateCountsAsPresent,
                excusedCountsAsAbsence = excusedCountsAsAbsence
            )
            showInfo("سیاست حضور و غیاب این درس ذخیره شد.")
        }
    }

    // ---------------------------------------------------------------------
    // Selective data deletion
    // ---------------------------------------------------------------------

    /**
     * Deletes only the selected domains. Nothing is implicit: `preferences`
     * resets DataStore separately, and an empty selection is a no-op.
     */
    fun deleteSelectedData(selection: DataDeletionSelection) {
        if (selection.isEmpty) {
            showInfo("هیچ داده‌ای برای حذف انتخاب نشده است.")
            return
        }
        launchDbWrite(onErrorMessage = { "حذف داده‌های انتخاب‌شده ناموفق بود." }) {
            repository.clearData(selection)
            if (selection.preferences) {
                preferencesManager.resetToDefaults()
            }
            if (selection.myCourses || selection.catalog || selection.schedule) {
                _generationState.value = GenerationState()
            }
            showInfo("داده‌های انتخاب‌شده با موفقیت حذف شدند.")
        }
    }

    fun setOptimizationPreference(preference: OptimizationPreference) {
        if (_optimizationPreference.value == preference) return
        _optimizationPreference.value = preference
        // Only the previous Top-K (cut with the OLD weights) is retained, so a
        // mere re-rank of those few survivors could not recover combinations the
        // old cut already discarded. Re-run the search over the full candidate
        // space so the new preference judges every valid schedule.
        rerunScheduleGeneratorIfGenerated()
    }

    // ---------------------------------------------------------------------
    // User-defined planner constraints
    // ---------------------------------------------------------------------

    /**
     * Replaces the active planner constraints, persists them, and re-runs the
     * generator when a result is currently displayed. Local state updates
     * immediately so the UI/search never lag behind the user's tap; a failed
     * disk write rolls the state back and shows a visible error.
     */
    fun setPlannerConstraints(constraints: PlannerConstraints) {
        val normalized = constraints.normalized()
        val previous = _plannerConstraints.value
        if (normalized == previous) return
        _plannerConstraints.value = normalized
        // Any open save preview was built under the old rules and is stale.
        _pendingApply.value = null
        rerunScheduleGeneratorIfGenerated()
        viewModelScope.launch {
            try {
                repository.savePlannerConstraints(normalized)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("CoursePlannerVM", "Saving planner constraints failed", e)
                if (_plannerConstraints.value == normalized) {
                    _plannerConstraints.value = previous
                    rerunScheduleGeneratorIfGenerated()
                }
                showError("ذخیرهٔ محدودیت‌های برنامه‌ساز ناموفق بود؛ لطفاً دوباره تلاش کنید.")
            }
        }
    }

    fun updatePlannerConstraints(transform: (PlannerConstraints) -> PlannerConstraints) {
        setPlannerConstraints(transform(_plannerConstraints.value))
    }

    fun addBlockedSlot(dayOfWeek: Int, startTime: String, endTime: String) {
        val slot = BlockedSlot(
            dayOfWeek = dayOfWeek,
            startTime = startTime.trim(),
            endTime = endTime.trim()
        )
        if (dayOfWeek !in 0..6 || !slot.isValid) {
            showError("بازهٔ زمانی نامعتبر است؛ ساعت پایان باید بعد از ساعت شروع باشد.")
            return
        }
        updatePlannerConstraints { current ->
            val updated = (current.blockedSlots.filterNot { it == slot } + slot)
                .distinct()
                .sortedWith(compareBy({ it.dayOfWeek }, { it.startTime }, { it.endTime }))
            current.copy(blockedSlots = updated)
        }
    }

    fun removeBlockedSlot(slot: BlockedSlot) {
        val normalized = slot.copy(startTime = slot.startTime.trim(), endTime = slot.endTime.trim())
        updatePlannerConstraints { current ->
            current.copy(blockedSlots = current.blockedSlots.filterNot { it == normalized })
        }
    }

    fun setLockedGroup(courseId: Long, sectionId: Long) {
        if (courseId <= 0L || sectionId <= 0L) return
        updatePlannerConstraints { current ->
            current.copy(lockedGroups = current.lockedGroups + (courseId to sectionId))
        }
    }

    fun clearLockedGroup(courseId: Long) {
        updatePlannerConstraints { current ->
            current.copy(lockedGroups = current.lockedGroups - courseId)
        }
    }

    fun setInstructorBanned(name: String, banned: Boolean) {
        val normalized = normalizeInstructorName(name)
        if (normalized.isBlank()) return
        updatePlannerConstraints { current ->
            if (banned) {
                current.copy(
                    bannedInstructors = current.bannedInstructors + normalized,
                    preferredInstructors = current.preferredInstructors - normalized
                )
            } else {
                current.copy(bannedInstructors = current.bannedInstructors - normalized)
            }
        }
    }

    fun setInstructorPreferred(name: String, preferred: Boolean) {
        val normalized = normalizeInstructorName(name)
        if (normalized.isBlank()) return
        updatePlannerConstraints { current ->
            if (preferred) {
                current.copy(
                    preferredInstructors = current.preferredInstructors + normalized,
                    bannedInstructors = current.bannedInstructors - normalized
                )
            } else {
                current.copy(preferredInstructors = current.preferredInstructors - normalized)
            }
        }
    }

    fun setMaxDaysPerWeek(days: Int?) {
        if (days != null && days !in 1..7) {
            showError("تعداد روزهای حضور باید بین ۱ تا ۷ باشد.")
            return
        }
        updatePlannerConstraints { current -> current.copy(maxDaysPerWeek = days) }
    }

    fun setEarliestStart(time: String?) {
        val trimmed = time?.trim()?.takeIf { it.isNotEmpty() }
        val canonical = if (trimmed == null) {
            null
        } else {
            val minutes = ClassSession.parseTimeMinutesOrNull(trimmed)
            if (minutes == null) {
                showError("ساعت شروع نامعتبر است؛ آن را به شکل ۰۸:۰۰ وارد کنید.")
                return
            }
            val latest = _plannerConstraints.value.latestEndMinutes
            if (latest != null && minutes >= latest) {
                showError("ساعت شروع باید پیش از ساعت پایان مجاز باشد.")
                return
            }
            ScheduleEngine.formatTime(minutes)
        }
        updatePlannerConstraints { current -> current.copy(earliestStartTime = canonical) }
    }

    fun setLatestEnd(time: String?) {
        val trimmed = time?.trim()?.takeIf { it.isNotEmpty() }
        val canonical = if (trimmed == null) {
            null
        } else {
            val minutes = ClassSession.parseTimeMinutesOrNull(trimmed)
            if (minutes == null) {
                showError("ساعت پایان نامعتبر است؛ آن را به شکل ۲۲:۰۰ وارد کنید.")
                return
            }
            val earliest = _plannerConstraints.value.earliestStartMinutes
            if (earliest != null && earliest >= minutes) {
                showError("ساعت پایان باید بعد از ساعت شروع مجاز باشد.")
                return
            }
            ScheduleEngine.formatTime(minutes)
        }
        updatePlannerConstraints { current -> current.copy(latestEndTime = canonical) }
    }

    fun setUnavailableDay(dayOfWeek: Int, unavailable: Boolean) {
        if (dayOfWeek !in 0..6) return
        updatePlannerConstraints { current ->
            if (unavailable) {
                current.copy(
                    unavailableDays = current.unavailableDays + dayOfWeek,
                    preferredDays = current.preferredDays - dayOfWeek,
                    avoidedDays = current.avoidedDays - dayOfWeek
                )
            } else {
                current.copy(unavailableDays = current.unavailableDays - dayOfWeek)
            }
        }
    }

    fun setPreferredDay(dayOfWeek: Int, preferred: Boolean) {
        if (dayOfWeek !in 0..6) return
        if (preferred && dayOfWeek in _plannerConstraints.value.unavailableDays) {
            showError("این روز به‌عنوان روز غیرقابل حضور انتخاب شده است؛ ابتدا آن را از روزهای غیرقابل حضور بردارید.")
            return
        }
        updatePlannerConstraints { current ->
            if (preferred) {
                current.copy(preferredDays = current.preferredDays + dayOfWeek, avoidedDays = current.avoidedDays - dayOfWeek)
            } else {
                current.copy(preferredDays = current.preferredDays - dayOfWeek)
            }
        }
    }

    fun setAvoidedDay(dayOfWeek: Int, avoided: Boolean) {
        if (dayOfWeek !in 0..6) return
        updatePlannerConstraints { current ->
            if (avoided) {
                current.copy(avoidedDays = current.avoidedDays + dayOfWeek, preferredDays = current.preferredDays - dayOfWeek)
            } else {
                current.copy(avoidedDays = current.avoidedDays - dayOfWeek)
            }
        }
    }

    fun addPreferredFreeSlot(dayOfWeek: Int, startTime: String, endTime: String) {
        val slot = BlockedSlot(dayOfWeek, startTime.trim(), endTime.trim())
        if (dayOfWeek !in 0..6 || !slot.isValid) {
            showError("بازهٔ زمانی نامعتبر است؛ ساعت پایان باید بعد از ساعت شروع باشد.")
            return
        }
        updatePlannerConstraints { current ->
            val updated = (current.preferredFreeSlots.filterNot { it == slot } + slot)
                .distinct()
                .sortedWith(compareBy({ it.dayOfWeek }, { it.startTime }, { it.endTime }))
            current.copy(preferredFreeSlots = updated)
        }
    }

    fun removePreferredFreeSlot(slot: BlockedSlot) {
        val normalized = slot.copy(startTime = slot.startTime.trim(), endTime = slot.endTime.trim())
        updatePlannerConstraints { current ->
            current.copy(preferredFreeSlots = current.preferredFreeSlots.filterNot { it == normalized })
        }
    }

    fun setMaxClassesPerDay(count: Int?) {
        if (count != null && count !in 1..20) {
            showError("حداکثر تعداد کلاس در روز باید بین ۱ تا ۲۰ باشد.")
            return
        }
        updatePlannerConstraints { current -> current.copy(maxClassesPerDay = count) }
    }

    fun setPreferredClassesPerDay(count: Int?) {
        if (count != null && count !in 1..20) {
            showError("تعداد ترجیحی کلاس در روز باید بین ۱ تا ۲۰ باشد.")
            return
        }
        updatePlannerConstraints { current -> current.copy(preferredClassesPerDay = count) }
    }

    fun setMaxDailyCredits(credits: Int?) {
        if (credits != null && credits !in 1..40) {
            showError("حداکثر واحد روزانه باید بین ۱ تا ۴۰ باشد.")
            return
        }
        updatePlannerConstraints { current -> current.copy(maxDailyCredits = credits) }
    }

    fun setBalanceDailyLoad(enabled: Boolean) {
        updatePlannerConstraints { current -> current.copy(balanceDailyLoad = enabled) }
    }

    fun setMaxGapMinutes(minutes: Int?) {
        if (minutes != null && minutes !in 0..600) {
            showError("سقف گپ دلخواه باید بین ۰ تا ۶۰۰ دقیقه باشد.")
            return
        }
        updatePlannerConstraints { current -> current.copy(maxGapMinutes = minutes) }
    }

    fun setPreferConsecutiveClasses(enabled: Boolean) {
        updatePlannerConstraints { current -> current.copy(preferConsecutiveClasses = enabled) }
    }

    fun setPreferShorterWaits(enabled: Boolean) {
        updatePlannerConstraints { current -> current.copy(preferShorterWaits = enabled) }
    }

    fun setMaxLongGapsPerDay(count: Int?) {
        if (count != null && count !in 0..10) {
            showError("سهم گپ بلند روزانه باید بین ۰ تا ۱۰ باشد.")
            return
        }
        updatePlannerConstraints { current -> current.copy(maxLongGapsPerDay = count) }
    }

    fun clearPlannerConstraints() {
        setPlannerConstraints(PlannerConstraints.EMPTY)
    }

    private fun rerunScheduleGeneratorIfGenerated() {
        if (!_generationState.value.isGenerated) return
        if (_isGenerating.value) {
            rerunGenerationAfterCurrent = true
            return
        }
        runScheduleGenerator()
    }

    private fun constraintRemovalNote(removals: List<CourseConstraintRemoval>): String {
        if (removals.isEmpty()) return ""
        val details = removals.joinToString("؛ ") { removal ->
            val reasons = removal.constraints.joinToString("، ") { it.titleFa }
            "«${removal.courseName}» ($reasons)"
        }
        return " محدودیت‌ها گروه‌های این دروس را حذف کردند: $details."
    }

    /**
     * Toggles a course's "generator target" flag. Routed through [launchDbWrite]
     * because a failed write leaves the checkbox visually changed while the row
     * never changed — exactly the silent lie the shared error boundary prevents.
     */
    fun toggleCourseSelectedForGeneration(courseId: Long, isSelected: Boolean) {
        launchDbWrite(onErrorMessage = { "تغییر وضعیت انتخاب درس برای برنامه‌ساز ناموفق بود." }) {
            repository.toggleCourseSelectedForGeneration(courseId, isSelected)
        }
    }

    fun setAllCoursesSelectedForGeneration(isSelected: Boolean) {
        launchDbWrite(onErrorMessage = { "تغییر وضعیت انتخاب دروس برای برنامه‌ساز ناموفق بود." }) {
            repository.setAllActiveCoursesSelectedForGeneration(isSelected)
        }
    }

    /** Picker checkbox: toggles the runtime planner selection, not eligibility. */
    fun setPlannerCourseSelected(courseId: Long, isSelected: Boolean) {
        val course = coursesWithSections.value.firstOrNull { it.course.id == courseId } ?: return
        if (course.course.isArchived || !course.course.isSelectedForGeneration) return
        _excludedPlannerCourseIds.update { excluded ->
            if (isSelected) excluded - courseId else excluded + courseId
        }
        rerunScheduleGeneratorIfGenerated()
    }

    /** Picker bulk action across every active, eligible course. */
    fun setAllPlannerCoursesSelected(isSelected: Boolean) {
        val eligibleIds = coursesWithSections.value
            .filter { !it.course.isArchived && it.course.isSelectedForGeneration }
            .map { it.course.id }
            .toSet()
        _excludedPlannerCourseIds.update { excluded ->
            if (isSelected) emptySet() else excluded + eligibleIds
        }
        rerunScheduleGeneratorIfGenerated()
    }

    fun dismissPlannerSelectionNotice() {
        _unavailablePlannerSelection.value = emptyMap()
    }

    fun toggleSectionEnrolled(section: SectionWithDetails, isEnrolled: Boolean) {
        launchDbWrite(
            onErrorMessage = {
                if (isEnrolled) "ثبت‌نام در گروه «${section.section.sectionCode}» ناموفق بود."
                else "حذف گروه «${section.section.sectionCode}» از برنامه هفتگی ناموفق بود."
            }
        ) {
            repository.setSectionEnrolled(section, isEnrolled)
        }
    }

    fun checkConflictForCandidate(candidate: SectionWithDetails): Conflict? {
        return ScheduleEngine.findConflictWithCurrent(candidate, enrolledSections.value)
    }

    fun runScheduleGenerator() {
        // A second tap while a search is already running must not queue another
        // one; the busy flag is surfaced to the screen so it never looks frozen.
        if (_isGenerating.value) return
        _isGenerating.value = true
        _generationProgress.value = 0
        _pendingApply.value = null
        viewModelScope.launch {
            val searchContext = coroutineContext
            val activeCourses = try {
                repository.getActiveCoursesWithSectionsOnce()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _isGenerating.value = false
                showError("خواندن اطلاعات دروس برای ساخت برنامه ناموفق بود.")
                return@launch
            }
            val activeOnly = activeCourses.filter { !it.course.isArchived }
            val selectedIds = activeOnly
                .filter {
                    it.course.isSelectedForGeneration &&
                        it.course.id !in _excludedPlannerCourseIds.value
                }
                .map { it.course.id }
                .toSet()
            lastGeneratedCourseIds = selectedIds
            val courses = activeOnly.filter { it.course.id in selectedIds }
            if (courses.isEmpty()) {
                _generationState.value = GenerationState(
                    isGenerated = true,
                    combinations = emptyList(),
                    rawCombinations = emptyList(),
                    message = "هیچ درسی برای ساخت برنامه انتخاب نشده است. از «انتخاب درس‌ها» دست‌کم یک درس را انتخاب کنید."
                )
                return@launch
            }
            // Revalidate before running: every selected course must still be
            // eligible (already filtered) and have at least one group.
            val missingGroups = courses.filter { it.sections.isEmpty() }
            if (missingGroups.isNotEmpty()) {
                _generationState.value = GenerationState(
                    isGenerated = true,
                    combinations = emptyList(),
                    rawCombinations = emptyList(),
                    message = "برای ساخت برنامه این درس‌ها گروهی برای زمان‌بندی ندارند: " +
                        missingGroups.joinToString("، ") { it.course.name } +
                        ". برای هر درس دست‌کم یک گروه تعریف کن یا آن را از انتخاب خارج کن."
                )
                return@launch
            }

            // Group sections with details for each selected course (names kept
            // so courses without any usable section can be reported by name).
            val allSectionsSnapshot = try {
                repository.getAllSectionsWithDetailsOnce()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                allSections.value
            }
            val sectionsGrouped = allSectionsSnapshot.groupBy { it.course.id }
            val generatorCourses = courses.map { cws ->
                ir.courseplanner.app.engine.GeneratorCourse(
                    courseName = cws.course.name,
                    sections = sectionsGrouped[cws.course.id].orEmpty(),
                    courseId = cws.course.id
                )
            }
            val constraints = _plannerConstraints.value

            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                ScheduleEngine.generateTopSchedules(
                    courses = generatorCourses,
                    preference = _optimizationPreference.value,
                    constraints = constraints,
                    onProgress = { nodes, _ -> _generationProgress.value = nodes },
                    shouldCancel = { !searchContext.isActive }
                )
            }
            if (result.cancelled) return@launch

            if (result.ranked.isEmpty()) {
                val skippedNote = if (result.skippedCourses.isNotEmpty()) {
                    " برای این دروس هیچ گروه قابل‌استفاده‌ای وجود ندارد: ${result.skippedCourses.joinToString("، ")}."
                } else ""
                val constraintNote = constraintRemovalNote(result.constraintRemovals)
                val diagnosisNote = result.diagnosis?.let { diagnosis ->
                    val pairNote = diagnosis.impossiblePairs.joinToString(" ") { pair ->
                        "همهٔ گروه‌های «${pair.courseA}» و «${pair.courseB}» تداخل دارند."
                    }
                    val limitNote = if (diagnosis.activeHardLimits.isNotEmpty()) {
                        " محدودیت‌های سخت فعال: ${diagnosis.activeHardLimits.joinToString("، ")}."
                    } else ""
                    val suggestionNote = if (diagnosis.suggestions.isNotEmpty()) {
                        " پیشنهاد: ${diagnosis.suggestions.joinToString(" ")}"
                    } else ""
                    (if (pairNote.isNotEmpty()) " $pairNote" else "") + limitNote + suggestionNote
                }.orEmpty()
                val detail = if (skippedNote.isNotEmpty() || constraintNote.isNotEmpty()) {
                    skippedNote + constraintNote + diagnosisNote
                } else {
                    " هم‌زمانی ساعات کلاس‌ها یا تداخل روز امتحانات مانع ساخت برنامه است." + diagnosisNote
                }
                _generationState.value = GenerationState(
                    isGenerated = true,
                    combinations = emptyList(),
                    rawCombinations = emptyList(),
                    message = "هیچ ترکیب بدون تداخلی برای دروس انتخاب شده یافت نشد." + detail,
                    skippedCourses = result.skippedCourses,
                    constraintRemovals = result.constraintRemovals,
                    diagnosis = result.diagnosis,
                    totalValid = result.totalValid
                )
            } else {
                val skippedNote = if (result.skippedCourses.isNotEmpty()) {
                    " این دروس گروه قابل‌استفاده‌ای نداشتند و لحاظ نشدند: ${result.skippedCourses.joinToString("، ")}."
                } else ""
                val constraintNote = constraintRemovalNote(result.constraintRemovals)
                val truncatedNote = if (result.truncated) {
                    " جست‌وجو به سقف امن رسید؛ بهترین‌های یافت‌شده نمایش داده می‌شود."
                } else ""
                _generationState.value = GenerationState(
                    isGenerated = true,
                    combinations = result.ranked,
                    rawCombinations = result.ranked.map { it.schedule },
                    currentIndex = 0,
                    message = "${result.totalValid} ترکیب بدون تداخل بررسی شد؛ ${result.ranked.size} پیشنهاد برتر نمایش داده می‌شود." +
                        skippedNote + constraintNote + truncatedNote,
                    skippedCourses = result.skippedCourses,
                    constraintRemovals = result.constraintRemovals,
                    truncated = result.truncated,
                    totalValid = result.totalValid
                )
            }
        }.invokeOnCompletion {
            _isGenerating.value = false
            _generationProgress.value = 0
            if (rerunGenerationAfterCurrent) {
                rerunGenerationAfterCurrent = false
                runScheduleGenerator()
            }
        }
    }

    /**
     * Manual group change inside the currently previewed option. The change
     * must satisfy every hard constraint and cannot overlap any other session;
     * the conflict message names the actual conflicting course/time.
     */
    fun adjustCurrentGroup(courseId: Long, sectionId: Long) {
        val state = _generationState.value
        val current = state.combinations.getOrNull(state.currentIndex)
        if (current == null) {
            showError("برنامه‌ای برای ویرایش وجود ندارد.")
            return
        }
        if (!state.isComplete) {
            showError("این برنامه کامل نیست و ویرایش دستی روی آن مجاز نیست.")
            return
        }
        if (current.schedule.none { it.course.id == courseId }) {
            showError("این درس در برنامهٔ انتخاب‌شده وجود ندارد.")
            return
        }
        viewModelScope.launch {
            val snapshot = try {
                repository.getAllSectionsWithDetailsOnce()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("CoursePlannerVM", "Loading sections for manual adjust failed", e)
                showError("خواندن گروه‌های درس برای تغییر دستی ناموفق بود.")
                return@launch
            }
            // A regeneration or option switch while loading makes this edit stale.
            if (_generationState.value !== state) return@launch
            val target = snapshot.firstOrNull {
                it.course.id == courseId && it.section.id == sectionId
            }
            if (target == null) {
                showError("گروه انتخاب‌شده برای این درس یافت نشد.")
                return@launch
            }
            if (current.schedule.any { it.course.id == courseId && it.section.id == sectionId }) {
                showInfo("این گروه از قبل برای درس «${target.course.name}» انتخاب شده است.")
                return@launch
            }
            val constraints = _plannerConstraints.value
            val newSchedule = current.schedule.map {
                if (it.course.id == courseId) target else it
            }
            val violations = ScheduleEngine.validateSchedule(newSchedule, constraints)
            if (violations.isNotEmpty()) {
                showError("تغییر گروه ممکن نیست: " + violations.joinToString(" "))
                return@launch
            }
            val evaluated = ScheduleEngine.evaluateSchedule(
                newSchedule,
                _optimizationPreference.value,
                constraints
            )
            val leadingTags = current.tags.takeWhile { it == "پیشنهاد برتر هوشمند" }
            val newScored = evaluated.copy(
                tags = leadingTags + evaluated.tags + "ویرایش دستی",
                highlights = emptyList()
            )
            val latest = _generationState.value
            if (latest !== state) return@launch
            val newCombinations = state.combinations.toMutableList().also {
                it[state.currentIndex] = newScored
            }
            val newRaw = state.rawCombinations.toMutableList().also {
                if (state.currentIndex in it.indices) it[state.currentIndex] = newSchedule
            }
            _generationState.value = state.copy(
                combinations = newCombinations,
                rawCombinations = newRaw,
                message = "برنامه به‌صورت دستی ویرایش شد و امتیاز آن دوباره محاسبه شد."
            )
            _pendingApply.value = null
            showInfo("گروه درس «${target.course.name}» تغییر کرد و امتیاز برنامه بازمحاسبه شد.")
        }
    }

    /** Selects an option from the comparison list; configuration is untouched. */
    fun selectCombination(index: Int) {
        val state = _generationState.value
        if (index !in state.combinations.indices) return
        if (state.currentIndex == index) return
        _generationState.value = state.copy(currentIndex = index)
        _pendingApply.value = null
    }

    fun nextCombination() {
        val state = _generationState.value
        if (state.combinations.isNotEmpty()) {
            val next = (state.currentIndex + 1) % state.combinations.size
            _generationState.value = state.copy(currentIndex = next)
            _pendingApply.value = null
        }
    }

    fun previousCombination() {
        val state = _generationState.value
        if (state.combinations.isNotEmpty()) {
            val prev = if (state.currentIndex - 1 < 0) state.combinations.size - 1 else state.currentIndex - 1
            _generationState.value = state.copy(currentIndex = prev)
            _pendingApply.value = null
        }
    }

    /** Opens the explicit save preview for the currently shown option. */
    fun requestApplyCurrentGeneratedSchedule() {
        val state = _generationState.value
        val scored = state.combinations.getOrNull(state.currentIndex)
        if (scored == null || scored.schedule.isEmpty()) return
        if (!state.isComplete) {
            showError(
                "این برنامه کامل نیست و قابل ذخیره نیست؛ برای این دروس گروه قابل‌استفاده‌ای وجود ندارد: " +
                    state.skippedCourses.joinToString("، ") +
                    ". ابتدا برای آن‌ها گروه تعریف کنید (یا آن‌ها را از برنامه‌ساز خارج کنید)."
            )
            return
        }
        val existing = enrolledSections.value
        _pendingApply.value = ScheduleApplyPreview(
            optionIndex = state.currentIndex,
            schedule = scored.schedule,
            replacesExisting = existing.isNotEmpty(),
            existingCourseNames = existing.map { it.course.name }.distinct(),
            newCourseNames = scored.schedule.map { it.course.name }.distinct(),
            requiredCourseIds = lastGeneratedCourseIds
        )
    }

    fun dismissApplyPreview() {
        if (_isSavingSchedule.value) return
        _pendingApply.value = null
    }

    /**
     * Persists the exact previewed schedule after explicit confirmation. Saving
     * state is surfaced to the UI; failures keep the preview open and explain.
     */
    fun confirmApplyPendingSchedule() {
        val preview = _pendingApply.value ?: return
        if (_isSavingSchedule.value) return
        _isSavingSchedule.value = true
        viewModelScope.launch {
            try {
                when (
                    val applied = repository.applySchedule(
                        preview.schedule,
                        preview.requiredCourseIds.takeIf { it.isNotEmpty() }
                    )
                ) {
                    CourseRepository.ApplyScheduleResult.Success -> {
                        showInfo("برنامه با موفقیت ذخیره شد و به‌عنوان برنامهٔ هفتگی فعال شد.")
                        _pendingApply.value = null
                        _currentDestination.value = AppDestination.HOME
                    }
                    is CourseRepository.ApplyScheduleResult.Incomplete -> {
                        showError(
                            "ذخیره نشد؛ این برنامه دروس زیر را پوشش نمی‌دهد: " +
                                applied.missingCourseNames.joinToString("، ") +
                                ". برنامه‌ساز را دوباره اجرا کنید."
                        )
                    }
                    CourseRepository.ApplyScheduleResult.Empty -> {
                        showError("برنامه‌ای برای ذخیره وجود ندارد.")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("CoursePlannerVM", "Saving generated schedule failed", e)
                showError("ذخیرهٔ برنامه ناموفق بود؛ برنامهٔ فعلی تغییری نکرد. لطفاً دوباره تلاش کنید.")
            } finally {
                _isSavingSchedule.value = false
            }
        }
    }

    /**
     * Applies the currently shown candidate to the weekly program.
     *
     * Guard: an INCOMPLETE result (some selected course had no usable group) is
     * never applied — that would silently drop those courses from the student's
     * program. The repository re-checks the same invariant before writing.
     */
    fun applyCurrentGeneratedSchedule() {
        val state = _generationState.value
        val scheduleToApply = state.combinations.getOrNull(state.currentIndex)?.schedule
        if (scheduleToApply.isNullOrEmpty()) return
        if (!state.isComplete) {
            showError(
                "این برنامه کامل نیست و اعمال نمی‌شود؛ برای این دروس گروه قابل‌استفاده‌ای وجود ندارد: " +
                    state.skippedCourses.joinToString("، ") +
                    ". ابتدا برای آن‌ها گروه تعریف کنید (یا آن‌ها را از برنامه‌ساز خارج کنید)."
            )
            return
        }
        launchDbWrite(onErrorMessage = { "اعمال برنامه ناموفق بود؛ لطفاً دوباره تلاش کنید." }) {
            when (
                val applied = repository.applySchedule(
                    scheduleToApply,
                    lastGeneratedCourseIds.takeIf { it.isNotEmpty() }
                )
            ) {
                CourseRepository.ApplyScheduleResult.Success -> {
                    showInfo("برنامه بهینه رتبه ${state.currentIndex + 1} با موفقیت به عنوان برنامه هفتگی اعمال شد.")
                    _currentDestination.value = AppDestination.HOME
                }
                is CourseRepository.ApplyScheduleResult.Incomplete -> {
                    // Defensive: the data changed between generation and apply.
                    showError(
                        "اعمال نشد؛ این برنامه دروس زیر را پوشش نمی‌دهد: " +
                            applied.missingCourseNames.joinToString("، ") +
                            ". برنامه‌ساز را دوباره اجرا کنید."
                    )
                }
                CourseRepository.ApplyScheduleResult.Empty -> {
                    showError("برنامه‌ای برای اعمال وجود ندارد.")
                }
            }
        }
    }

    /**
     * Creates a course manually (name, code, first group, sessions).
     *
     * The code is REQUIRED: a course code is domain data, so it is never
     * synthesized (`CRS-1234` fallback was removed — it produced courses the
     * student could never match against the portal). The repository enforces
     * uniqueness of the normalized code and rejects self-conflicting sessions.
     */
    fun addManualCourse(
        name: String,
        code: String,
        department: String,
        credits: Int,
        sectionCode: String,
        instructor: String,
        examDate: String,
        examStartTime: String,
        examEndTime: String,
        sessions: List<ManualSessionInput>
    ) {
        val fail: (String) -> Unit = { message ->
            showError(message)
            publishCourseFormFeedback(CourseFormKind.ADD_COURSE, success = false, message = message)
        }
        if (name.isBlank()) {
            fail("نام درس نمی‌تواند خالی باشد.")
            return
        }
        if (code.isBlank()) {
            fail("کد درس الزامی است؛ لطفاً کد واقعی درس را وارد کنید.")
            return
        }
        if (sectionCode.isBlank()) {
            fail("کد گروه نمی‌تواند خالی باشد.")
            return
        }
        viewModelScope.launch {
            try {
                val course = Course(
                    code = code.trim(),
                    name = name.trim(),
                    department = department.trim(),
                    credits = credits.coerceIn(1, 20),
                    isSelectedForGeneration = true
                )
                val section = CourseSection(
                    courseId = 0,
                    sectionCode = sectionCode.trim(),
                    instructor = instructor.trim(),
                    capacity = 30,
                    examDate = examDate.trim(),
                    examStartTime = examStartTime.trim(),
                    examEndTime = examEndTime.trim(),
                    isEnrolled = false
                )
                val sessionEntities = sessions.toSessionEntities(sectionId = 0)
                // Every branch reports through courseFormFeedback as well so the
                // dialog can keep the student's inputs and show the reason inline.
                when (val result = repository.addManualCourse(course, section, sessionEntities)) {
                    is CourseRepository.AddCourseResult.Success -> {
                        val message = if (passedCourseCodes.value.contains(normalizeCode(code))) {
                            "درس «${name.trim()}» اضافه شد؛ هشدار: این درس قبلاً در سوابق پاس‌شده ثبت شده است."
                        } else {
                            "درس «${name.trim()}» با موفقیت اضافه شد."
                        }
                        showInfo(message)
                        publishCourseFormFeedback(CourseFormKind.ADD_COURSE, success = true, message = message)
                    }
                    CourseRepository.AddCourseResult.DuplicateCode ->
                        fail("کد «${code.trim()}» قبلاً برای درس دیگری ثبت شده است.")
                    CourseRepository.AddCourseResult.BlankCode ->
                        fail("کد درس نمی‌تواند خالی باشد.")
                    CourseRepository.AddCourseResult.BlankSectionCode ->
                        fail("کد گروه نمی‌تواند خالی باشد.")
                    CourseRepository.AddCourseResult.ConflictingSessions ->
                        fail("جلسات این گروه با هم تداخل دارند؛ بازه‌های ساعتی را اصلاح کنید.")
                    CourseRepository.AddCourseResult.InvalidSessions ->
                        fail("ساعت یکی از جلسات نامعتبر است؛ فرمت درست 08:00 و شروع قبل از پایان باشد.")
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("CoursePlannerVM", "DB write failed", e)
                fail("افزودن درس ناموفق بود؛ لطفاً دوباره تلاش کنید.")
            }
        }
    }

    fun addSectionToCourse(
        courseId: Long,
        sectionCode: String,
        instructor: String,
        examDate: String,
        examStartTime: String,
        examEndTime: String,
        sessions: List<ManualSessionInput>
    ) {
        val fail: (String) -> Unit = { message ->
            showError(message)
            publishCourseFormFeedback(CourseFormKind.ADD_SECTION, success = false, message = message)
        }
        if (sectionCode.isBlank()) {
            fail("کد گروه نمی‌تواند خالی باشد.")
            return
        }
        viewModelScope.launch {
            try {
                val section = CourseSection(
                    courseId = courseId,
                    sectionCode = sectionCode.trim(),
                    instructor = instructor.trim(),
                    capacity = 30,
                    examDate = examDate.trim(),
                    examStartTime = examStartTime.trim(),
                    examEndTime = examEndTime.trim(),
                    isEnrolled = false
                )
                when (
                    repository.addSectionToCourse(courseId, section, sessions.toSessionEntities(sectionId = 0))
                ) {
                    is CourseRepository.AddSectionResult.Success -> {
                        val message = "گروه ${sectionCode.trim()} با موفقیت به درس افزوده شد."
                        showInfo(message)
                        publishCourseFormFeedback(CourseFormKind.ADD_SECTION, success = true, message = message)
                    }
                    CourseRepository.AddSectionResult.DuplicateCode ->
                        fail("کد گروه «${sectionCode.trim()}» قبلاً برای همین درس ثبت شده است.")
                    CourseRepository.AddSectionResult.BlankCode ->
                        fail("کد گروه نمی‌تواند خالی باشد.")
                    CourseRepository.AddSectionResult.CourseNotFound ->
                        fail("درس موردنظر یافت نشد؛ ممکن است حذف شده باشد.")
                    CourseRepository.AddSectionResult.CourseArchived ->
                        fail("این درس آرشیو شده است؛ برای تغییر گروه‌ها ابتدا آن را بازیابی کنید.")
                    CourseRepository.AddSectionResult.ConflictingSessions ->
                        fail("جلسات این گروه با هم تداخل دارند؛ بازه‌های ساعتی را اصلاح کنید.")
                    CourseRepository.AddSectionResult.InvalidSessions ->
                        fail("ساعت یکی از جلسات نامعتبر است؛ فرمت درست 08:00 و شروع قبل از پایان باشد.")
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("CoursePlannerVM", "DB write failed", e)
                fail("افزودن گروه ناموفق بود؛ لطفاً دوباره تلاش کنید.")
            }
        }
    }

    /** Manual dialog input → persistable sessions (sectionId is filled by the repository). */
    private fun List<ManualSessionInput>.toSessionEntities(sectionId: Long): List<ClassSession> =
        map { input -> input.toClassSession(sectionId) }

    fun deleteCourse(courseId: Long, courseName: String) {
        launchDbWrite(onErrorMessage = { "حذف درس ناموفق بود؛ لطفاً دوباره تلاش کنید." }) {
            repository.deleteCourse(courseId)
            if (_detailsCourseId.value == courseId) _detailsCourseId.value = null
            showInfo("درس «$courseName» حذف شد.")
        }
    }

    /**
     * Soft-archives a course: it leaves the timetable/planner and active list
     * but keeps its groups, sessions, documents and attendance history.
     */
    fun archiveCourse(courseId: Long, courseName: String) {
        launchDbWrite(onErrorMessage = { "آرشیو درس ناموفق بود؛ لطفاً دوباره تلاش کنید." }) {
            if (repository.archiveCourse(courseId)) {
                if (_detailsCourseId.value == courseId) _detailsCourseId.value = null
                showInfo("درس «$courseName» به آرشیو منتقل شد؛ تاریخچه و جزوه‌های آن حفظ شد.")
            } else {
                showError("درس موردنظر یافت نشد؛ ممکن است حذف شده باشد.")
            }
        }
    }

    fun restoreCourse(courseId: Long, courseName: String) {
        launchDbWrite(onErrorMessage = { "بازیابی درس ناموفق بود؛ لطفاً دوباره تلاش کنید." }) {
            if (repository.restoreCourse(courseId)) {
                showInfo("درس «$courseName» بازیابی شد و دوباره در دروس فعال قرار گرفت.")
            } else {
                showError("درس موردنظر یافت نشد؛ ممکن است حذف شده باشد.")
            }
        }
    }

    /**
     * Card-level timetable toggle. Adding enrolls one group (the already
     * enrolled one if any, otherwise the first group); the repository clears
     * any other enrolled group of the same course so duplicates are impossible.
     */
    fun toggleCourseInTimetable(courseId: Long, inTimetable: Boolean) {
        launchDbWrite(onErrorMessage = { "تغییر وضعیت برنامه هفتگی ناموفق بود." }) {
            val course = coursesWithSections.value.firstOrNull { it.course.id == courseId }
            if (course == null) {
                showError("درس موردنظر یافت نشد؛ ممکن است حذف شده باشد.")
                return@launchDbWrite
            }
            val courseSections = sectionsByCourse.value[courseId].orEmpty()
            if (inTimetable) {
                val target = courseSections.firstOrNull { it.section.isEnrolled }
                    ?: courseSections.firstOrNull()
                if (target == null) {
                    showError("درس «${course.course.name}» هنوز گروهی ندارد؛ ابتدا یک گروه تعریف کنید.")
                    return@launchDbWrite
                }
                repository.setSectionEnrolled(target, true)
                showInfo("گروه ${target.section.sectionCode} از «${course.course.name}» به برنامه هفتگی اضافه شد.")
            } else {
                val enrolled = courseSections.firstOrNull { it.section.isEnrolled }
                if (enrolled != null) {
                    repository.setSectionEnrolled(enrolled, false)
                    showInfo("درس «${course.course.name}» از برنامه هفتگی خارج شد.")
                }
            }
        }
    }

    fun updateCourse(courseId: Long, name: String, code: String, department: String, credits: Int) {
        val fail: (String) -> Unit = { message ->
            showError(message)
            publishCourseFormFeedback(CourseFormKind.EDIT_COURSE, success = false, message = message)
        }
        if (name.isBlank()) {
            fail("نام درس نمی‌تواند خالی باشد.")
            return
        }
        if (code.isBlank()) {
            fail("کد درس نمی‌تواند خالی باشد.")
            return
        }
        viewModelScope.launch {
            try {
                when (
                    repository.updateCourseDetails(
                        courseId = courseId,
                        name = name.trim(),
                        code = code.trim(),
                        department = department.trim(),
                        credits = credits.coerceIn(1, 20)
                    )
                ) {
                    CourseRepository.UpdateCourseResult.Success -> {
                        val message = "تغییرات درس «${name.trim()}» ذخیره شد."
                        showInfo(message)
                        publishCourseFormFeedback(CourseFormKind.EDIT_COURSE, success = true, message = message)
                    }
                    CourseRepository.UpdateCourseResult.DuplicateCode ->
                        fail("کد «${code.trim()}» قبلاً برای درس دیگری ثبت شده است.")
                    CourseRepository.UpdateCourseResult.BlankCode ->
                        fail("کد درس نمی‌تواند خالی باشد.")
                    CourseRepository.UpdateCourseResult.NotFound ->
                        fail("درس موردنظر یافت نشد؛ ممکن است حذف شده باشد.")
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("CoursePlannerVM", "DB write failed", e)
                fail("ذخیره تغییرات درس ناموفق بود.")
            }
        }
    }

    fun deleteSection(sectionId: Long, sectionCode: String) {
        launchDbWrite(onErrorMessage = { "حذف گروه ناموفق بود؛ لطفاً دوباره تلاش کنید." }) {
            repository.deleteSection(sectionId)
            showInfo("گروه $sectionCode حذف شد.")
        }
    }

    /**
     * Edits a section/group in place (code, instructor, exam, sessions).
     * Enrollment is preserved by the repository, so editing an enrolled group
     * never drops it from the weekly program.
     */
    fun updateSection(
        sectionId: Long,
        sectionCode: String,
        instructor: String,
        examDate: String,
        examStartTime: String,
        examEndTime: String,
        sessions: List<ManualSessionInput>
    ) {
        val fail: (String) -> Unit = { message ->
            showError(message)
            publishCourseFormFeedback(CourseFormKind.EDIT_SECTION, success = false, message = message)
        }
        if (sectionCode.isBlank()) {
            fail("کد گروه نمی‌تواند خالی باشد.")
            return
        }
        viewModelScope.launch {
            try {
                val sessionEntities = sessions.map { input ->
                    ClassSession(
                        sectionId = sectionId,
                        dayOfWeek = input.dayOfWeek,
                        startTime = input.startTime.trim(),
                        endTime = input.endTime.trim(),
                        location = input.location.trim(),
                        weekType = input.weekType
                    )
                }
                when (
                    repository.updateSectionDetails(
                        sectionId = sectionId,
                        sectionCode = sectionCode,
                        instructor = instructor,
                        examDate = examDate,
                        examStartTime = examStartTime,
                        examEndTime = examEndTime,
                        sessions = sessionEntities
                    )
                ) {
                    CourseRepository.UpdateSectionResult.Success -> {
                        val message = "تغییرات گروه «${sectionCode.trim()}» ذخیره شد."
                        showInfo(message)
                        publishCourseFormFeedback(CourseFormKind.EDIT_SECTION, success = true, message = message)
                    }
                    CourseRepository.UpdateSectionResult.DuplicateCode ->
                        fail("کد گروه «${sectionCode.trim()}» قبلاً برای همین درس ثبت شده است.")
                    CourseRepository.UpdateSectionResult.BlankCode ->
                        fail("کد گروه نمی‌تواند خالی باشد.")
                    CourseRepository.UpdateSectionResult.ConflictingSessions ->
                        fail("جلسات این گروه با هم تداخل دارند؛ بازه‌های ساعتی را اصلاح کنید.")
                    CourseRepository.UpdateSectionResult.InvalidSessions ->
                        fail("ساعت یکی از جلسات نامعتبر است؛ فرمت درست 08:00 و شروع قبل از پایان باشد.")
                    CourseRepository.UpdateSectionResult.NotFound ->
                        fail("گروه موردنظر یافت نشد؛ ممکن است حذف شده باشد.")
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("CoursePlannerVM", "DB write failed", e)
                fail("ذخیره تغییرات گروه ناموفق بود.")
            }
        }
    }

    // ---------------------------------------------------------------------
    // Full ZIP backup / restore
    // ---------------------------------------------------------------------

    private fun formatBackupSummary(counts: BackupCounts): String {
        fun fa(value: Int): String = JalaliDate.toFaDigits(value.toString())
        val attachments = if (counts.attachments > 0) {
            " (${fa(counts.attachments)} پیوست)"
        } else {
            ""
        }
        return "${fa(counts.courses)} درس، ${fa(counts.documents)} جزوه$attachments، " +
            "${fa(counts.academicTerms)} ترم پایان‌یافته"
    }

    /**
     * Writes the complete backup ZIP (all tables + preferences + readable
     * attachments) to the user-picked SAF [uri]. The output stream is closed
     * here via `use`; the archive is built off the main thread.
     */
    fun exportBackupZip(uri: Uri) {
        viewModelScope.launch {
            try {
                val app = getApplication<Application>()
                val attachmentStore = BackupAttachmentStore(app)
                val snapshot = repository.snapshotBackupData()
                val preferences = preferencesManager.preferences.value
                val manifest = withContext(Dispatchers.IO) {
                    val output = app.contentResolver.openOutputStream(uri)
                        ?: throw java.io.IOException("output stream unavailable for $uri")
                    output.use { stream ->
                        BackupCodec.write(
                            output = stream,
                            data = snapshot,
                            preferences = preferences,
                            appVersion = BuildConfig.VERSION_NAME,
                            databaseVersion = APP_DATABASE_VERSION,
                            readAttachment = { doc -> attachmentStore.readAttachment(doc.fileUri) }
                        )
                    }
                }
                showInfo("پشتیبان کامل ZIP ذخیره شد (${formatBackupSummary(manifest.counts)}).")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("CoursePlannerVM", "Backup export failed", e)
                showError("ساخت فایل پشتیبان ZIP ناموفق بود؛ لطفاً مقصد دیگری انتخاب کنید و دوباره تلاش کنید.")
            }
        }
    }

    /**
     * Reads and validates a picked ZIP backup without touching the database.
     * On success the parsed archive is exposed through [pendingBackupRestore]
     * so the UI can ask for explicit confirmation before replacing all data.
     */
    fun prepareBackupRestore(uri: Uri) {
        viewModelScope.launch {
            try {
                val app = getApplication<Application>()
                val result = withContext(Dispatchers.IO) {
                    val input = app.contentResolver.openInputStream(uri)
                    if (input == null) {
                        BackupReadResult.Failure("خواندن فایل انتخاب‌شده ممکن نیست؛ دسترسی به فایل را بررسی کنید.")
                    } else {
                        input.use { BackupCodec.read(it) }
                    }
                }
                when (result) {
                    is BackupReadResult.Success -> {
                        _pendingBackupRestore.value = result.archive
                    }
                    is BackupReadResult.Failure -> {
                        showError(result.message)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("CoursePlannerVM", "Backup read failed", e)
                showError("خواندن فایل پشتیبان ناموفق بود.")
            }
        }
    }

    fun cancelBackupRestore() {
        _pendingBackupRestore.value = null
    }

    /**
     * Replaces every table with the confirmed archive, remapping old ids to
     * newly inserted rows inside one Room transaction. Restored attachments
     * are copied into app-private storage before the transaction and exposed
     * through the app's FileProvider; unused copies are pruned afterwards
     * (including when the restore rolls back). Preferences are applied only
     * after the database transaction succeeds.
     */
    fun confirmBackupRestore() {
        val archive = _pendingBackupRestore.value ?: return
        _pendingBackupRestore.value = null
        viewModelScope.launch {
            val app = getApplication<Application>()
            val attachmentStore = BackupAttachmentStore(app)
            try {
                val restoredAttachmentUris = withContext(Dispatchers.IO) {
                    val docsById = archive.data.documents.associateBy { it.id }
                    val uris = mutableMapOf<Long, String>()
                    for ((oldDocumentId, bytes) in archive.attachments) {
                        val document = docsById[oldDocumentId] ?: continue
                        val uri = attachmentStore.restoreAttachment(
                            documentId = oldDocumentId,
                            fileName = document.fileName,
                            bytes = bytes
                        )
                        if (uri != null) uris[oldDocumentId] = uri
                    }
                    uris
                }
                repository.restoreBackup(archive.data, restoredAttachmentUris)
                _plannerConstraints.value = try {
                    repository.getPlannerConstraintsOnce()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    android.util.Log.e("CoursePlannerVM", "Reloading restored constraints failed", e)
                    archive.data.plannerConstraints
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("CoursePlannerVM", "Backup restore failed", e)
                showError("بازیابی فایل پشتیبان ناموفق بود؛ داده‌های فعلی دست‌نخورده باقی ماندند.")
                return@launch
            } finally {
                withContext(NonCancellable + Dispatchers.IO) {
                    try {
                        val usedUris = repository.getAllDocumentsOnce()
                            .mapNotNull { it.fileUri }
                            .toSet()
                        attachmentStore.pruneUnused(usedUris)
                    } catch (_: Exception) {
                        // Cleanup is best effort; the restore outcome is already decided.
                    }
                }
            }
            try {
                preferencesManager.restorePreferences(archive.preferences)
                _generationState.value = GenerationState()
                showInfo("بازیابی کامل انجام شد (${formatBackupSummary(archive.manifest.counts)}).")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("CoursePlannerVM", "Preferences restore failed", e)
                showError("داده‌ها بازیابی شدند، اما اعمال تنظیمات از فایل پشتیبان ناموفق بود.")
            }
        }
    }

    fun importData(content: String, isJson: Boolean, clearExisting: Boolean) {
        val result = if (isJson) {
            CourseImporter.parseJson(content)
        } else {
            CourseImporter.parseCsv(content)
        }

        when (result) {
            is ImportResult.Success -> {
                launchDbWrite(onErrorMessage = { "درون‌ریزی در پایگاه داده ناموفق بود." }) {
                    repository.importItems(result.items, clearExisting = clearExisting)
                    showInfo(result.message)
                }
            }
            is ImportResult.Failure -> {
                showError(result.errorMessage)
            }
        }
    }

    /**
     * Import stage 1 — the picked file could not be READ (deleted file, revoked
     * permission, unsupported encoding). This must never be turned into an empty
     * HTML string: the parser would then report "the HTML file is empty" and the
     * real I/O failure would be invisible.
     */
    fun reportImportFileReadFailed(detail: String, displayName: String? = null) {
        val name = displayName?.takeIf { it.isNotBlank() } ?: "انتخاب‌شده"
        android.util.Log.e("CoursePlannerVM", "Import file read failed: $name -> $detail")
        showError("خواندن فایل «$name» ناموفق بود؛ فایل حذف/جابه‌جا شده یا دسترسی به آن ممکن نیست.")
    }

    /**
     * Import stage 2 — the file WAS read but contains nothing. Told apart from a
     * read failure so the user knows what to redo (save the page as HTML again).
     */
    fun reportImportFileEmpty(displayName: String? = null) {
        val name = displayName?.takeIf { it.isNotBlank() } ?: "انتخاب‌شده"
        showError("فایل «$name» خالی است؛ لطفاً صفحهٔ «دروس ارائه‌شده» را دوباره به‌صورت HTML یا تک‌فایل (.mht) ذخیره کنید.")
    }

    /** MHTML (.mht) archives never reach the parser: report the archive state. */
    fun reportMhtExtractionFailed(
        reason: MhtHtmlExtractor.Reason,
        displayName: String? = null,
    ) {
        val name = displayName?.takeIf { it.isNotBlank() } ?: "انتخاب‌شده"
        when (reason) {
            MhtHtmlExtractor.Reason.NO_HTML_PART ->
                showError("در فایل «$name» هیچ سند HTML پیدا نشد؛ فایل تک‌فایل (.mht) سالم را دوباره ذخیره کنید.")
            MhtHtmlExtractor.Reason.NO_COURSE_CONTENT ->
                showError("فایل «$name» جدول «دروس ارائه‌شده» را ندارد؛ مطمئن شوید صفحهٔ دروس را (نه صفحهٔ ورود) ذخیره کرده‌اید.")
            MhtHtmlExtractor.Reason.NOT_MHTML ->
                reportImportFileEmpty(displayName)
        }
    }

    /**
     * Byte entry point for the portal picker: sniffs MHTML vs plain HTML,
     * decodes accordingly, then follows the same stage-3/4 reporting as
     * [importPortalHtml]. The String path stays untouched for paste flows.
     */
    fun importPortalBytes(bytes: ByteArray, displayName: String?, clearExisting: Boolean) {
        if (bytes.isEmpty()) {
            reportImportFileEmpty(displayName)
            return
        }
        viewModelScope.launch {
            // Sniff on the head only: decoding the whole archive as text here
            // would defeat the byte path (binary parts must stay raw until
            // their own transfer-decoding step).
            val head = decodeHeadForSniff(bytes)
            val html = if (MhtHtmlExtractor.looksLikeMhtml(head, displayName)) {
                when (val extraction = MhtHtmlExtractor.extractFromBytes(bytes)) {
                    is MhtHtmlExtractor.Extraction.Html -> extraction.html
                    is MhtHtmlExtractor.Extraction.Missing -> {
                        reportMhtExtractionFailed(extraction.reason, displayName)
                        return@launch
                    }
                }
            } else {
                decodePortalText(bytes)
            }
            if (html.isBlank()) {
                reportImportFileEmpty(displayName)
                return@launch
            }
            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                PooyaHtmlParser.parsePortalHtml(html)
            }
            when (result) {
                is ImportResult.Success -> {
                    try {
                        repository.importPortalItems(result.items, clearExisting = clearExisting)
                        showInfo(
                            result.message +
                                " از تب «دروس» با وارد کردن کد درس، به دروس خود اضافه کنید."
                        )
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        android.util.Log.e("CoursePlannerVM", "Portal import failed", e)
                        showError("درون‌ریزی کاتالوگ پرتال ناموفق بود؛ لطفاً دوباره تلاش کنید.")
                    }
                }
                is ImportResult.Failure -> {
                    showError(result.errorMessage)
                }
            }
        }
    }

    /**
     * Decodes a plain (non-MHTML) portal file the way the old text path did:
     * strict UTF-8 first, Windows-1256 fallback. MHTML archives never reach
     * this: [MhtHtmlExtractor] decodes each part with its own charset.
     */
    internal fun decodePortalText(bytes: ByteArray): String {
        return try {
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
            decoder.decode(java.nio.ByteBuffer.wrap(bytes)).toString()
        } catch (_: Exception) {
            try {
                bytes.toString(charset("windows-1256"))
            } catch (_: Exception) {
                bytes.toString(Charsets.ISO_8859_1)
            }
        }
    }

    /** First bytes as text for MHTML sniffing only (never for parsing). */
    private fun decodeHeadForSniff(bytes: ByteArray): String {
        val head = bytes.take(4096).toByteArray()
        return try {
            head.toString(Charsets.UTF_8)
        } catch (_: Exception) {
            head.toString(Charsets.ISO_8859_1)
        }
    }

    /**
     * Imports a saved university-portal HTML file (Pooya/Golestan/…) into the
     * hidden course catalog. Same-code courses are replaced, never duplicated.
     * Parsing runs off the main thread; the file can hold 200+ rows.
     *
     * Stages 3 and 4 (read OK → parser outcome) are reported by the parser:
     * "no courses found" and "import succeeded" stay distinguishable.
     */
    fun importPortalHtml(html: String, clearExisting: Boolean) {
        if (html.isBlank()) {
            // Defensive: callers distinguish read-failure/empty before this, but a
            // blank payload must never look like a successful import.
            reportImportFileEmpty()
            return
        }
        viewModelScope.launch {
            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                PooyaHtmlParser.parsePortalHtml(html)
            }
            when (result) {
                is ImportResult.Success -> {
                    try {
                        repository.importPortalItems(result.items, clearExisting = clearExisting)
                        showInfo(
                            result.message +
                                " از تب «دروس» با وارد کردن کد درس، به دروس خود اضافه کنید."
                        )
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        android.util.Log.e("CoursePlannerVM", "Portal import failed", e)
                        showError("درون‌ریزی کاتالوگ پرتال ناموفق بود؛ لطفاً دوباره تلاش کنید.")
                    }
                }
                is ImportResult.Failure -> {
                    showError(result.errorMessage)
                }
            }
        }
    }

    /**
     * Quick-add: moves a catalog course into "my courses" so it shows up in
     * the generator and the default list. Called from the code-search card.
     */
    fun addCatalogCourseToMine(courseId: Long) {
        launchDbWrite(onErrorMessage = { "افزودن درس به دروس من ناموفق بود." }) {
            val target = coursesWithSections.value.firstOrNull { it.course.id == courseId }
            repository.toggleCourseSelectedForGeneration(courseId, true)
            val alreadyPassed = target?.let {
                passedCourseCodes.value.contains(normalizeCode(it.course.code))
            } == true
            showInfo(
                when {
                    target == null -> "درس به دروس من اضافه شد."
                    alreadyPassed ->
                        "درس «${target.course.name}» اضافه شد؛ هشدار: این درس قبلاً در سوابق پاس‌شده ثبت شده است."
                    else -> "درس «${target.course.name}» به دروس من اضافه شد."
                }
            )
        }
    }

    fun loadSampleData(clearExisting: Boolean = true) {
        launchDbWrite(onErrorMessage = { "بارگذاری نمونه اطلاعات ناموفق بود." }) {
            repository.importItems(CourseImporter.getSampleCatalog(), clearExisting = clearExisting)
            showInfo("نمونه اطلاعات دروس دانشگاهی با موفقیت بارگذاری شد.")
        }
    }

    fun clearAllData() {
        // Kept as a thin alias for existing callers/tests; the advanced dialog
        // uses deleteSelectedData with an explicit selection.
        deleteSelectedData(DataDeletionSelection.ALL)
    }

    fun clearScheduleOnly() {
        launchDbWrite(onErrorMessage = { "خالی کردن برنامه هفتگی ناموفق بود." }) {
            repository.clearEnrollments()
            showInfo("برنامه هفتگی خالی شد.")
        }
    }

    /**
     * Explicit confirmation-gated reset of user preferences to defaults. Only
     * DataStore preferences and the in-memory planner preference are affected;
     * courses, schedule, documents and attendance records stay untouched.
     */
    fun resetPreferencesToDefaults() {
        viewModelScope.launch {
            try {
                preferencesManager.resetToDefaults()
                if (_optimizationPreference.value != OptimizationPreference.BALANCED) {
                    _optimizationPreference.value = OptimizationPreference.BALANCED
                    rerunScheduleGeneratorIfGenerated()
                }
                showInfo("تنظیمات به حالت پیش‌فرض بازگردانده شد.")
            } catch (e: Exception) {
                showError("بازگرداندن تنظیمات به حالت پیش‌فرض ناموفق بود.")
            }
        }
    }

    fun onDocSearchQueryChange(query: String) {
        _docSearchQuery.value = query
    }

    fun onDocCourseFilterSelected(courseId: Long?) {
        _selectedDocCourseId.value = courseId
    }

    fun onDocCategoryFilterSelected(category: DocumentCategory?) {
        _selectedDocCategory.value = category
    }

    fun toggleOnlyBookmarkedDocs() {
        _onlyBookmarkedDocs.value = !_onlyBookmarkedDocs.value
    }

    fun navigateToCourseDocuments(courseId: Long) {
        _selectedDocCourseId.value = courseId
        _selectedDocCategory.value = null
        _docSearchQuery.value = ""
        _currentDestination.value = AppDestination.DOCUMENTS
    }

    fun addDocument(
        courseId: Long,
        title: String,
        category: DocumentCategory,
        notes: String,
        fileUri: String?,
        fileName: String?,
        fileSizeBytes: Long,
        isBookmarked: Boolean
    ) {
        launchDbWrite(onErrorMessage = { "ذخیره جزوه / سند ناموفق بود." }) {
            val doc = CourseDocument(
                courseId = courseId,
                title = title.trim(),
                category = category,
                contentNotes = notes.trim(),
                fileUri = fileUri,
                fileName = fileName,
                fileSizeBytes = fileSizeBytes,
                isBookmarked = isBookmarked
            )
            repository.insertDocument(doc)
            showInfo("جزوه / سند با موفقیت ذخیره شد.")
        }
    }

    fun updateDocument(doc: CourseDocument) {
        launchDbWrite(onErrorMessage = { "به‌روزرسانی جزوه ناموفق بود." }) {
            repository.updateDocument(doc)
            showInfo("اطلاعات جزوه به‌روزرسانی شد.")
        }
    }

    fun deleteDocument(id: Long) {
        launchDbWrite(onErrorMessage = { "حذف جزوه / سند ناموفق بود." }) {
            repository.deleteDocument(id)
            showInfo("جزوه / سند حذف گردید.")
        }
    }

    fun toggleDocumentBookmark(id: Long, current: Boolean) {
        launchDbWrite(onErrorMessage = { "تغییر وضعیت نشان‌گذاری جزوه ناموفق بود." }) {
            repository.toggleDocumentBookmark(id, !current)
        }
    }

    fun setDocumentBookmark(id: Long, isBookmarked: Boolean) {
        launchDbWrite(onErrorMessage = { "تغییر وضعیت نشان‌گذاری جزوه ناموفق بود." }) {
            repository.toggleDocumentBookmark(id, isBookmarked)
        }
    }

    /**
     * The newer release to offer, or null when there is nothing to show.
     *
     * Only ever set by [checkForUpdateOnce]; every other path leaves it null so a
     * network failure can never surface as an error dialog or a snackbar.
     */
    private val _availableUpdate = MutableStateFlow<AvailableUpdate?>(null)
    val availableUpdate: StateFlow<AvailableUpdate?> = _availableUpdate.asStateFlow()

    /**
     * In-app download progress for the offered update.
     *
     * Lives in the ViewModel (not the dialog) so the transfer survives
     * recomposition and rotation: closing the dialog is the only thing that
     * cancels it, and it is cancelled explicitly via [cancelUpdateDownload] /
     * [dismissUpdatePrompt].
     */
    private val _updateDownload = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
    val updateDownload: StateFlow<UpdateDownloadState> = _updateDownload.asStateFlow()

    // The single in-flight transfer. Kept so a second tap cannot start a parallel
    // download, and so cancelling actually stops the network read.
    private var updateDownloadJob: Job? = null

    // Guards against a second check in the same process. The prompt is a
    // once-per-cold-start, one-shot operation — recomposition must never re-run it.
    private var updateCheckStarted = false

    /**
     * Asks GitHub whether a newer TermChin exists. Called once from MainActivity.
     *
     * The check is a cancellable background request, so it never blocks startup
     * and never delays the first frame.
     */
    fun checkForUpdateOnce() {
        if (updateCheckStarted) return
        updateCheckStarted = true
        viewModelScope.launch {
            // Cancellation must stay cancellable: a cancelled check dies here
            // instead of being converted into a silent "no update".
            val update = try {
                updateChecker.checkForUpdate()
            } catch (cancellation: kotlinx.coroutines.CancellationException) {
                throw cancellation
            } catch (failure: Exception) {
                null
            }
            if (update == null) return@launch
            // One prompt per published version: if this exact version was already
            // offered (and dismissed with "بعداً"), stay quiet until a newer one.
            val lastSeen = preferencesManager.lastPromptedUpdateVersion.first()
            if (UpdatePromptGate.shouldPrompt(update, lastSeen)) {
                _availableUpdate.value = update
            }
        }
    }

    /**
     * Dismisses the prompt without installing.
     *
     * The version is recorded as prompted, so "بعداً" really does mean "not again
     * for this release" and the dialog cannot become a startup annoyance. Any
     * in-flight download is cancelled and its partial file deleted, and a
     * finished archive is discarded too: the cache is not an install queue.
     */
    fun dismissUpdatePrompt() {
        cancelUpdateDownload()
        val update = _availableUpdate.value
        _availableUpdate.value = null
        if (update != null) markPromptSeen(update)
    }

    /**
     * Starts the in-app download of the offered release.
     *
     * The prompt stays on screen and turns into the progress view instead of
     * closing. The version is recorded as prompted immediately: a download that
     * outlives the process must not re-prompt the user on the next start.
     */
    fun startUpdateDownload() {
        val update = _availableUpdate.value ?: return
        if (updateDownloadJob?.isActive == true) return
        markPromptSeen(update)

        val target = updateApkFile(update)
        _updateDownload.value = UpdateDownloadState.Downloading(bytes = 0L, total = null)
        updateDownloadJob = viewModelScope.launch {
            try {
                val apk = apkDownloader.download(
                    url = update.downloadUrl,
                    expectedSha256 = update.sha256,
                    target = target
                ) { progress ->
                    _updateDownload.value =
                        UpdateDownloadState.Downloading(progress.bytes, progress.total)
                }
                val app = getApplication<Application>()
                val info = withContext(Dispatchers.IO) {
                    apkInspector.read(app, apk)
                }
                val failure = ApkVerifier.validate(
                    info = info,
                    expectedPackage = app.packageName,
                    currentVersionCode = BuildConfig.VERSION_CODE.toLong()
                )
                if (failure != null) {
                    apk.delete()
                    _updateDownload.value = UpdateDownloadState.Failed(failure)
                    return@launch
                }
                _updateDownload.value = UpdateDownloadState.Ready(apk)
            } catch (cancellation: CancellationException) {
                // cancelUpdateDownload() owns the state transition.
                throw cancellation
            } catch (failure: DownloadException) {
                _updateDownload.value = UpdateDownloadState.Failed(failure.failure)
            } catch (failure: Exception) {
                _updateDownload.value = UpdateDownloadState.Failed(UpdateFailure.UNKNOWN)
            }
        }
    }

    /** Cancels an in-flight transfer and returns the dialog to its idle state. */
    fun cancelUpdateDownload() {
        updateDownloadJob?.cancel()
        updateDownloadJob = null
        discardDownloadedUpdate()
        _updateDownload.value = UpdateDownloadState.Idle
    }

    /**
     * Called after the system installer has been opened: the prompt has served
     * its purpose, so it closes.
     *
     * The verified APK is deliberately NOT deleted here. The installer reads the
     * `content://` URI asynchronously, so deleting the file right after
     * `startActivity` can make Android report a broken package. The cache entry
     * is replaced or dropped by the next download instead, and the OS may evict
     * it at any time.
     */
    fun onUpdateInstallerLaunched() {
        val update = _availableUpdate.value
        updateDownloadJob = null
        _updateDownload.value = UpdateDownloadState.Idle
        _availableUpdate.value = null
        if (update != null) markPromptSeen(update)
    }

    private fun discardDownloadedUpdate() {
        (_updateDownload.value as? UpdateDownloadState.Ready)?.apk?.delete()
    }

    /** Cache slot for the offered release; the FileProvider exposes this folder. */
    private fun updateApkFile(update: AvailableUpdate): File {
        val directory = File(getApplication<Application>().cacheDir, UPDATE_CACHE_DIR)
        val name = "TermChin-${update.version.versionName}.apk"
        // Drop archives from other versions/attempts, but keep this version's
        // `.part` file: a retry after a dropped connection resumes from it
        // instead of downloading the whole APK again.
        directory.listFiles()?.forEach { file ->
            if (!file.name.startsWith(name)) file.delete()
        }
        return File(directory, name)
    }

    private fun markPromptSeen(update: AvailableUpdate) {
        viewModelScope.launch {
            preferencesManager.setLastPromptedUpdateVersionSync(update.version.versionName)
        }
    }

    /**
     * Reports a message the user must actually see (an installer that could not
     * be opened). Same snackbar path as internal results, so the existing
     * flag-then-text ordering guarantee still applies.
     */
    fun showUserFacingMessage(message: String, isError: Boolean = false) {
        if (isError) showError(message) else showInfo(message)
    }

    fun dismissUserMessage() {
        _userMessage.value = null
    }

    // ---------------------------------------------------------------------
    // UDF / MVI presentation layer
    // ---------------------------------------------------------------------

    private data class AttendanceDataSource(
        val sections: List<SectionWithDetails>,
        val records: List<AttendanceRecord>,
        val overrides: List<AttendanceSessionOverride>,
        val policies: List<AttendancePolicyEntity>,
        val preferences: UserPreferences,
    )

    private val attendanceDataSource = combine(
        enrolledSections,
        attendanceRecords,
        attendanceSessionStates,
        attendancePolicies,
        userPreferences,
    ) { sections, records, overrides, policies, preferences ->
        AttendanceDataSource(sections, records, overrides, policies, preferences)
    }

    private val attendanceClock = dashboardTick.map { millis ->
        val clock = EpochTime.clockAt(millis)
        clock.epochDay to clock.minutesOfDay
    }

    /** Shared derived hybrid-attendance overview used by Home and the Attendance screen. */
    val attendanceOverview: StateFlow<AttendanceOverview?> = combine(
        attendanceDataSource,
        attendanceClock,
    ) { data, (todayEpochDay, nowMinutes) ->
        AttendanceEngine.buildOverview(
            sections = data.sections,
            records = data.records,
            overrides = data.overrides,
            policyEntities = data.policies,
            preferences = data.preferences,
            todayEpochDay = todayEpochDay,
            nowMinutes = nowMinutes,
        )
    }.flowOn(Dispatchers.Default).stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        null,
    )

    val attendanceUiState: StateFlow<AttendanceUiState> = combine(
        attendanceDataSource,
        attendanceClock,
    ) { data, (todayEpochDay, nowMinutes) ->
        AttendanceUiState(
            enrolledSections = data.sections,
            attendanceRecords = data.records,
            sessionOverrides = data.overrides,
            policyOverrides = data.policies,
            preferences = data.preferences,
            todayEpochDay = todayEpochDay,
            nowMinutes = nowMinutes,
            hasLoaded = true,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        AttendanceUiState(),
    )

    private data class HomeCoreSlice(
        val preferences: UserPreferences,
        val enrolledSections: List<SectionWithDetails>,
        val conflicts: List<Conflict>,
        val examWarnings: List<Conflict>,
        val metrics: ScheduleMetrics,
    )

    private data class HomeActivitySlice(
        val documents: List<DocumentWithCourse>,
        val tick: Long,
        val attendanceRecords: List<AttendanceRecord>,
        val attendanceByCourse: Map<Long, AttendanceStats>,
        val sessionOverrides: List<AttendanceSessionOverride>,
    )

    private data class HomeRecordSlice(
        val passedCourses: List<PassedCourse>,
        val currentTermCourseCount: Int,
    )

    private val homeCoreFlow = combine(
        userPreferences,
        enrolledSections,
        enrolledConflicts,
        enrolledExamWarnings,
        enrolledMetrics,
    ) { preferences, sections, conflicts, warnings, metrics ->
        HomeCoreSlice(preferences, sections, conflicts, warnings, metrics)
    }

    private val homeActivityFlow = combine(
        documentsWithCourse,
        dashboardTick,
        attendanceRecords,
        attendanceByCourse,
        attendanceSessionStates,
    ) { documents, tick, records, byCourse, overrides ->
        HomeActivitySlice(documents, tick, records, byCourse, overrides)
    }

    private val homeRecordFlow = combine(
        passedCourses,
        currentTermCourseCount,
    ) { passed, count -> HomeRecordSlice(passed, count) }

    /**
     * Immutable snapshot consumed by the Home screen. The UI never collects
     * domain flows or mutates them directly; it renders this state and sends
     * [HomeEvent]s back through [onHomeEvent].
     */
    val homeUiState: StateFlow<HomeUiState> = combine(
        homeCoreFlow,
        homeActivityFlow,
        homeRecordFlow,
        attendanceOverview,
    ) { core, activity, records, overview ->
        HomeUiState(
            preferences = core.preferences,
            enrolledSections = core.enrolledSections,
            conflicts = core.conflicts,
            examWarnings = core.examWarnings,
            metrics = core.metrics,
            documentsWithCourse = activity.documents,
            tick = activity.tick,
            attendanceRecords = activity.attendanceRecords,
            attendanceByCourse = activity.attendanceByCourse,
            attendanceOverview = overview,
            attendanceSessionOverrides = activity.sessionOverrides,
            passedCourses = records.passedCourses,
            currentTermCourseCount = records.currentTermCourseCount,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeUiState())

    /** The single event entry point for the Home feature. */
    fun onHomeEvent(event: HomeEvent) {
        when (event) {
            is HomeEvent.Navigate -> navigateTo(event.destination)
            HomeEvent.OpenAttendance -> openAttendance()
            HomeEvent.OpenAcademicRecords -> openAcademicRecords()
            HomeEvent.OpenPassedCourses -> openPassedCourses()
            HomeEvent.RequestStartNewTerm -> requestStartNewTerm()
            HomeEvent.OpenEndTerm -> openEndTerm()
            is HomeEvent.MarkAttendance -> markAttendance(
                sectionId = event.sectionId,
                dateEpochDay = event.dateEpochDay,
                startTime = event.startTime,
                endTime = event.endTime,
                status = event.status,
                note = event.note,
            )
            is HomeEvent.ClearAttendance -> clearAttendance(
                sectionId = event.sectionId,
                dateEpochDay = event.dateEpochDay,
                startTime = event.startTime,
            )
            is HomeEvent.DeleteAttendance -> deleteAttendance(event.id)
            is HomeEvent.SetSessionCancelled -> setSessionCancelled(
                sectionId = event.sectionId,
                dateEpochDay = event.dateEpochDay,
                startTime = event.startTime,
                endTime = event.endTime,
                cancelled = event.cancelled,
                note = event.note,
            )
        }
    }

    private data class AppShellSlice(
        val destination: AppDestination,
        val availableUpdate: AvailableUpdate?,
        val showStartNewTermDialog: Boolean,
    )

    private data class AppMessageSlice(
        val userMessage: String?,
        val isErrorMessage: Boolean,
        val updateDownload: UpdateDownloadState,
    )

    private val appShellFlow = combine(
        currentDestination,
        availableUpdate,
        showStartNewTermDialog,
    ) { destination, update, showDialog ->
        AppShellSlice(destination, update, showDialog)
    }

    private val appMessageFlow = combine(
        userMessage,
        isErrorMessage,
        updateDownload,
    ) { message, isError, download -> AppMessageSlice(message, isError, download) }

    /** Immutable snapshot for the root shell (navigation, dialogs, snackbars). */
    val appUiState: StateFlow<AppUiState> = combine(
        appShellFlow,
        appMessageFlow,
    ) { shell, messages ->
        AppUiState(
            destination = shell.destination,
            availableUpdate = shell.availableUpdate,
            showStartNewTermDialog = shell.showStartNewTermDialog,
            userMessage = messages.userMessage,
            isErrorMessage = messages.isErrorMessage,
            updateDownload = messages.updateDownload,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppUiState())

    /** The single event entry point for the root shell. */
    fun onAppEvent(event: AppEvent) {
        when (event) {
            is AppEvent.Navigate -> navigateTo(event.destination)
            AppEvent.DismissUserMessage -> dismissUserMessage()
            AppEvent.DismissStartNewTerm -> dismissStartNewTerm()
            is AppEvent.StartNewTerm -> startNewTerm(event.name, event.startEpochDay)
            AppEvent.CheckForUpdateOnce -> checkForUpdateOnce()
            AppEvent.RefreshScheduleSurfaces -> refreshScheduleSurfaces()
            AppEvent.StartUpdateDownload -> startUpdateDownload()
            AppEvent.CancelUpdateDownload -> cancelUpdateDownload()
            AppEvent.DismissUpdatePrompt -> dismissUpdatePrompt()
            AppEvent.OnUpdateInstallerLaunched -> onUpdateInstallerLaunched()
            is AppEvent.ShowMessage -> showUserFacingMessage(event.message, event.isError)
        }
    }

    // ---------------------------------------------------------------------
    // Feature contracts (UDF/MVI): state in, events out
    // ---------------------------------------------------------------------

    val academicRecordsUiState: StateFlow<AcademicRecordsUiState> = combine(
        academicTerms,
        academicRecordsSummary,
    ) { terms, summary ->
        AcademicRecordsUiState(terms = terms, summary = summary)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        AcademicRecordsUiState(),
    )

    fun onAcademicRecordsEvent(event: AcademicRecordsEvent) {
        when (event) {
            is AcademicRecordsEvent.Navigate -> navigateTo(event.destination)
        }
    }

    val passedCoursesUiState: StateFlow<PassedCoursesUiState> = combine(
        passedCourses,
        passedCourseCredits,
    ) { courses, credits ->
        PassedCoursesUiState(passedCourses = courses, totalCredits = credits)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        PassedCoursesUiState(),
    )

    fun onPassedCoursesEvent(event: PassedCoursesEvent) {
        when (event) {
            is PassedCoursesEvent.Navigate -> navigateTo(event.destination)
            is PassedCoursesEvent.AddPassedCourse -> addPassedCourse(
                code = event.code,
                name = event.name,
                credits = event.credits,
                grade = event.grade,
                termLabel = event.termLabel,
                note = event.note,
            )
            is PassedCoursesEvent.UpdatePassedCourse -> updatePassedCourse(
                id = event.id,
                code = event.code,
                name = event.name,
                credits = event.credits,
                grade = event.grade,
                termLabel = event.termLabel,
                note = event.note,
            )
            is PassedCoursesEvent.DeletePassedCourse -> deletePassedCourse(event.id, event.name)
        }
    }

    fun onAttendanceEvent(event: AttendanceEvent) {
        when (event) {
            is AttendanceEvent.Navigate -> navigateTo(event.destination)
            is AttendanceEvent.MarkAttendance -> markAttendance(
                sectionId = event.sectionId,
                dateEpochDay = event.dateEpochDay,
                startTime = event.startTime,
                endTime = event.endTime,
                status = event.status,
                note = event.note,
            )
            is AttendanceEvent.ClearAttendance -> clearAttendance(
                sectionId = event.sectionId,
                dateEpochDay = event.dateEpochDay,
                startTime = event.startTime,
            )
            is AttendanceEvent.DeleteAttendance -> deleteAttendance(event.id)
            is AttendanceEvent.SetSessionCancelled -> setSessionCancelled(
                sectionId = event.sectionId,
                dateEpochDay = event.dateEpochDay,
                startTime = event.startTime,
                endTime = event.endTime,
                cancelled = event.cancelled,
                note = event.note,
            )
            is AttendanceEvent.SetCoursePolicy -> setCourseAttendancePolicy(
                courseId = event.courseId,
                absenceLimit = event.absenceLimit,
                lateCountsAsPresent = event.lateCountsAsPresent,
                excusedCountsAsAbsence = event.excusedCountsAsAbsence,
            )
        }
    }

    val endTermScreenUiState: StateFlow<EndTermScreenUiState> = combine(
        endTermState,
        userPreferences,
    ) { endTerm, preferences ->
        EndTermScreenUiState(endTerm = endTerm, preferences = preferences)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        EndTermScreenUiState(),
    )

    fun onEndTermEvent(event: EndTermEvent) {
        when (event) {
            is EndTermEvent.Navigate -> navigateTo(event.destination)
            EndTermEvent.Edit -> editEndTerm()
            EndTermEvent.Review -> reviewEndTerm()
            is EndTermEvent.SetStatus -> setEndTermStatus(event.courseId, event.status)
            is EndTermEvent.SetGrade -> setEndTermGrade(event.courseId, event.grade)
            is EndTermEvent.Confirm -> confirmEndTerm(event.termName)
            EndTermEvent.RequestStartNewTerm -> requestStartNewTerm()
            EndTermEvent.OpenAcademicRecords -> openAcademicRecords()
        }
    }

    val addCourseUiState: StateFlow<AddCourseUiState> = combine(
        addCourseQuery,
        addCourseSuggestions,
        addableCourseCount,
        enrolledSections,
    ) { query, suggestions, addableCount, sections ->
        AddCourseUiState(
            query = query,
            suggestions = suggestions,
            addableCount = addableCount,
            enrolledSections = sections,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        AddCourseUiState(),
    )

    fun onAddCourseEvent(event: AddCourseEvent) {
        when (event) {
            is AddCourseEvent.QueryChange -> onAddCourseQueryChange(event.query)
            is AddCourseEvent.Navigate -> navigateTo(event.destination)
            is AddCourseEvent.AddCatalogCourse -> addCatalogCourseToMine(event.courseId)
            is AddCourseEvent.EnrollSection -> toggleSectionEnrolled(event.section, true)
            is AddCourseEvent.AddManualCourse -> addManualCourse(
                name = event.name,
                code = event.code,
                department = event.department,
                credits = event.credits,
                sectionCode = event.sectionCode,
                instructor = event.instructor,
                examDate = event.examDate,
                examStartTime = event.examStartTime,
                examEndTime = event.examEndTime,
                sessions = event.sessions,
            )
        }
    }

    private data class ScheduleCoreSlice(
        val generationState: GenerationState,
        val isGenerating: Boolean,
        val optimizationPreference: OptimizationPreference,
        val plannerConstraints: PlannerConstraints,
        val coursesWithSections: List<CourseWithSections>,
    )

    private data class ScheduleStatusSlice(
        val isLoading: Boolean,
        val isSaving: Boolean,
        val progress: Int,
        val pendingApply: ScheduleApplyPreview?,
        val enrolledSections: List<SectionWithDetails>,
    )

    private data class ScheduleContextSlice(
        val preferences: UserPreferences,
        val attendanceRecords: List<AttendanceRecord>,
        val sessionOverrides: List<AttendanceSessionOverride>,
        val policies: List<AttendancePolicyEntity>,
    )

    private val scheduleCoreFlow = combine(
        generationState,
        isGenerating,
        optimizationPreference,
        plannerConstraints,
        coursesWithSections,
    ) { generation, generating, pref, constraints, courses ->
        ScheduleCoreSlice(generation, generating, pref, constraints, courses)
    }

    private val scheduleStatusFlow = combine(
        _isScheduleLoading,
        _isSavingSchedule,
        _generationProgress,
        _pendingApply,
        enrolledSections,
    ) { loading, saving, progress, pending, enrolled ->
        ScheduleStatusSlice(loading, saving, progress, pending, enrolled)
    }

    private val scheduleContextFlow = combine(
        userPreferences,
        attendanceRecords,
        attendanceSessionStates,
        attendancePolicies,
    ) { preferences, records, overrides, policies ->
        ScheduleContextSlice(preferences, records, overrides, policies)
    }

    private val scheduleContextWithStatusFlow = combine(
        scheduleContextFlow,
        scheduleStatusFlow,
    ) { context, status -> context to status }

    private data class ScheduleSelectionSlice(
        val excludedCourseIds: Set<Long>,
        val unavailableSelectionNames: List<String>,
    )

    private val scheduleSelectionFlow = combine(
        _excludedPlannerCourseIds,
        _unavailablePlannerSelection,
    ) { excluded, unavailable ->
        ScheduleSelectionSlice(excluded, unavailable.values.toList())
    }

    val scheduleUiState: StateFlow<ScheduleUiState> = combine(
        scheduleCoreFlow,
        scheduleContextWithStatusFlow,
        scheduleSelectionFlow,
    ) { core, (context, status), selection ->
        val selectedIds = core.coursesWithSections
            .filter {
                !it.course.isArchived &&
                    it.course.isSelectedForGeneration &&
                    it.course.id !in selection.excludedCourseIds
            }
            .map { it.course.id }
            .toSet()
        ScheduleUiState(
            generationState = core.generationState,
            isGenerating = core.isGenerating,
            isLoading = status.isLoading,
            isSaving = status.isSaving,
            generationProgress = status.progress,
            pendingApply = status.pendingApply,
            optimizationPreference = core.optimizationPreference,
            plannerConstraints = core.plannerConstraints,
            coursesWithSections = core.coursesWithSections,
            selectedCourseIds = selectedIds,
            unavailableSelectionNames = selection.unavailableSelectionNames,
            enrolledSections = status.enrolledSections,
            preferences = context.preferences,
            attendanceRecords = context.attendanceRecords,
            attendanceSessionOverrides = context.sessionOverrides,
            attendancePolicies = context.policies,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        ScheduleUiState(),
    )

    fun onScheduleEvent(event: ScheduleEvent) {
        when (event) {
            is ScheduleEvent.Navigate -> navigateTo(event.destination)
            is ScheduleEvent.SetOptimizationPreference -> setOptimizationPreference(event.preference)
            ScheduleEvent.Generate -> runScheduleGenerator()
            ScheduleEvent.PreviousCombination -> previousCombination()
            ScheduleEvent.NextCombination -> nextCombination()
            is ScheduleEvent.SelectCombination -> selectCombination(event.index)
            ScheduleEvent.ApplyGeneratedSchedule -> applyCurrentGeneratedSchedule()
            ScheduleEvent.RequestApplyGeneratedSchedule -> requestApplyCurrentGeneratedSchedule()
            ScheduleEvent.ConfirmApplyGeneratedSchedule -> confirmApplyPendingSchedule()
            ScheduleEvent.DismissApplyPreview -> dismissApplyPreview()
            is ScheduleEvent.SetPlannerCourseSelected ->
                setPlannerCourseSelected(event.courseId, event.isSelected)
            is ScheduleEvent.SetAllPlannerCoursesSelected ->
                setAllPlannerCoursesSelected(event.isSelected)
            ScheduleEvent.DismissPlannerSelectionNotice -> dismissPlannerSelectionNotice()
            is ScheduleEvent.AdjustCurrentGroup -> adjustCurrentGroup(event.courseId, event.sectionId)
            is ScheduleEvent.AddBlockedSlot ->
                addBlockedSlot(event.dayOfWeek, event.startTime, event.endTime)
            is ScheduleEvent.RemoveBlockedSlot -> removeBlockedSlot(event.slot)
            is ScheduleEvent.SetLockedGroup -> setLockedGroup(event.courseId, event.sectionId)
            is ScheduleEvent.ClearLockedGroup -> clearLockedGroup(event.courseId)
            is ScheduleEvent.SetInstructorBanned ->
                setInstructorBanned(event.name, event.banned)
            is ScheduleEvent.SetInstructorPreferred ->
                setInstructorPreferred(event.name, event.preferred)
            is ScheduleEvent.SetMaxDaysPerWeek -> setMaxDaysPerWeek(event.days)
            is ScheduleEvent.SetEarliestStart -> setEarliestStart(event.time)
            is ScheduleEvent.SetLatestEnd -> setLatestEnd(event.time)
            is ScheduleEvent.SetUnavailableDay -> setUnavailableDay(event.dayOfWeek, event.unavailable)
            is ScheduleEvent.SetMaxClassesPerDay -> setMaxClassesPerDay(event.count)
            is ScheduleEvent.SetMaxDailyCredits -> setMaxDailyCredits(event.credits)
            is ScheduleEvent.SetPreferredDay -> setPreferredDay(event.dayOfWeek, event.preferred)
            is ScheduleEvent.SetAvoidedDay -> setAvoidedDay(event.dayOfWeek, event.avoided)
            is ScheduleEvent.AddPreferredFreeSlot ->
                addPreferredFreeSlot(event.dayOfWeek, event.startTime, event.endTime)
            is ScheduleEvent.RemovePreferredFreeSlot -> removePreferredFreeSlot(event.slot)
            is ScheduleEvent.SetPreferredClassesPerDay -> setPreferredClassesPerDay(event.count)
            is ScheduleEvent.SetBalanceDailyLoad -> setBalanceDailyLoad(event.enabled)
            is ScheduleEvent.SetMaxGapMinutes -> setMaxGapMinutes(event.minutes)
            is ScheduleEvent.SetPreferConsecutiveClasses -> setPreferConsecutiveClasses(event.enabled)
            is ScheduleEvent.SetPreferShorterWaits -> setPreferShorterWaits(event.enabled)
            is ScheduleEvent.SetMaxLongGapsPerDay -> setMaxLongGapsPerDay(event.count)
            is ScheduleEvent.UpdatePlannerConstraints -> setPlannerConstraints(event.constraints)
            ScheduleEvent.ClearPlannerConstraints -> clearPlannerConstraints()
            is ScheduleEvent.MarkAttendance -> markAttendance(
                sectionId = event.sectionId,
                dateEpochDay = event.dateEpochDay,
                startTime = event.startTime,
                endTime = event.endTime,
                status = event.status,
                note = event.note,
            )
            is ScheduleEvent.ClearAttendance -> clearAttendance(
                sectionId = event.sectionId,
                dateEpochDay = event.dateEpochDay,
                startTime = event.startTime,
            )
            is ScheduleEvent.DeleteAttendance -> deleteAttendance(event.id)
            is ScheduleEvent.SetSessionCancelled -> setSessionCancelled(
                sectionId = event.sectionId,
                dateEpochDay = event.dateEpochDay,
                startTime = event.startTime,
                endTime = event.endTime,
                cancelled = event.cancelled,
                note = event.note,
            )
        }
    }

    private data class DocumentsLibrarySlice(
        val allCourses: List<Course>,
        val enrolledSections: List<SectionWithDetails>,
        val documentsWithCourse: List<DocumentWithCourse>,
        val filteredDocuments: List<DocumentWithCourse>,
    )

    private data class DocumentsFilterSlice(
        val selectedCourseId: Long?,
        val selectedCategory: DocumentCategory?,
        val searchQuery: String,
        val onlyBookmarked: Boolean,
    )

    private val documentsLibraryFlow = combine(
        allCourses,
        enrolledSections,
        documentsWithCourse,
        filteredDocuments,
    ) { courses, sections, documents, filtered ->
        DocumentsLibrarySlice(courses, sections, documents, filtered)
    }

    private val documentsFilterFlow = combine(
        selectedDocCourseId,
        selectedDocCategory,
        docSearchQuery,
        onlyBookmarkedDocs,
    ) { courseId, category, query, onlyBookmarked ->
        DocumentsFilterSlice(courseId, category, query, onlyBookmarked)
    }

    val documentsUiState: StateFlow<DocumentsUiState> = combine(
        documentsLibraryFlow,
        documentsFilterFlow,
    ) { library, filters ->
        DocumentsUiState(
            allCourses = library.allCourses,
            enrolledSections = library.enrolledSections,
            documentsWithCourse = library.documentsWithCourse,
            filteredDocuments = library.filteredDocuments,
            selectedCourseId = filters.selectedCourseId,
            selectedCategory = filters.selectedCategory,
            searchQuery = filters.searchQuery,
            onlyBookmarked = filters.onlyBookmarked,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        DocumentsUiState(),
    )

    fun onDocumentsEvent(event: DocumentsEvent) {
        when (event) {
            is DocumentsEvent.Navigate -> navigateTo(event.destination)
            is DocumentsEvent.SelectCourseFilter -> onDocCourseFilterSelected(event.courseId)
            is DocumentsEvent.SelectCategoryFilter -> onDocCategoryFilterSelected(event.category)
            is DocumentsEvent.SearchQueryChange -> onDocSearchQueryChange(event.query)
            DocumentsEvent.ToggleOnlyBookmarked -> toggleOnlyBookmarkedDocs()
            DocumentsEvent.ClearFilters -> {
                onDocSearchQueryChange("")
                onDocCourseFilterSelected(null)
                onDocCategoryFilterSelected(null)
            }
            is DocumentsEvent.ToggleBookmark -> toggleDocumentBookmark(event.id, event.current)
            is DocumentsEvent.AddDocument -> addDocument(
                courseId = event.courseId,
                title = event.title,
                category = event.category,
                notes = event.notes,
                fileUri = event.fileUri,
                fileName = event.fileName,
                fileSizeBytes = event.fileSizeBytes,
                isBookmarked = event.isBookmarked,
            )
            is DocumentsEvent.UpdateDocument -> updateDocument(event.doc)
            is DocumentsEvent.DeleteDocument -> deleteDocument(event.id)
        }
    }

    private data class CoursesFilterCore(
        val query: String,
        val dept: String?,
        val sort: CourseSortOrder,
    )

    private data class CoursesFilterExtra(
        val units: CourseUnitsFilter,
        val degree: CourseDegreeFilter,
        val status: CourseStatusFilter,
        val group: CourseGroupFilter,
        val material: CourseMaterialFilter,
    )

    private data class CoursesFilterSlice(
        val searchQuery: String,
        val selectedDept: String?,
        val sortOrder: CourseSortOrder,
        val unitsFilter: CourseUnitsFilter,
        val degreeFilter: CourseDegreeFilter,
        val statusFilter: CourseStatusFilter,
        val groupFilter: CourseGroupFilter,
        val materialFilter: CourseMaterialFilter,
        val detailsCourseId: Long?,
    )

    private data class CoursesExtraFilterSlice(
        val dayFilter: Int?,
        val onlyWithSessions: Boolean,
    )

    private data class CoursesCatalogCore(
        val filtered: List<CourseWithSections>,
        val active: List<CourseWithSections>,
        val archived: List<CourseWithSections>,
    )

    private data class CoursesCatalogDetails(
        val sectionsByCourse: Map<Long, List<SectionWithDetails>>,
        val documentCountByCourse: Map<Long, Int>,
        val documentsByCourse: Map<Long, List<CourseDocument>>,
        val departmentNames: List<String>,
    )

    private data class CoursesCatalogSlice(
        val filteredCourses: List<CourseWithSections>,
        val coursesWithSections: List<CourseWithSections>,
        val archivedCoursesWithSections: List<CourseWithSections>,
        val sectionsByCourse: Map<Long, List<SectionWithDetails>>,
        val documentCountByCourse: Map<Long, Int>,
        val documentsByCourse: Map<Long, List<CourseDocument>>,
        val departmentNames: List<String>,
    )

    private data class CoursesMetaCore(
        val catalogOnly: Int,
        val enrolled: List<SectionWithDetails>,
        val passed: List<PassedCourse>,
    )

    private data class CoursesMetaSlice(
        val catalogOnlyCourseCount: Int,
        val enrolledSections: List<SectionWithDetails>,
        val passedCourses: List<PassedCourse>,
        val passedCourseCodes: Set<String>,
        val attendanceByCourse: Map<Long, AttendanceStats>,
        val lastArchivedTermByCourse: Map<Long, String>,
    )

    private val coursesFilterFlow = combine(
        combine(searchQuery, selectedDepartment, sortOrder) { query, department, order ->
            CoursesFilterCore(query, department, order)
        },
        combine(unitsFilter, degreeFilter, statusFilter, groupFilter, materialFilter) {
                units, degree, status, group, material ->
            CoursesFilterExtra(units, degree, status, group, material)
        },
        detailsCourseId,
    ) { core, extra, detailsCourseIdValue ->
        CoursesFilterSlice(
            searchQuery = core.query,
            selectedDept = core.dept,
            sortOrder = core.sort,
            unitsFilter = extra.units,
            degreeFilter = extra.degree,
            statusFilter = extra.status,
            groupFilter = extra.group,
            materialFilter = extra.material,
            detailsCourseId = detailsCourseIdValue,
        )
    }

    private val coursesExtraFilterFlow = combine(
        dayFilter,
        onlyWithSessions,
    ) { day, only ->
        CoursesExtraFilterSlice(day, only)
    }

    private val coursesCatalogFlow = combine(
        combine(filteredCourses, coursesWithSections, archivedCoursesWithSections) { filtered, active, archived ->
            CoursesCatalogCore(filtered, active, archived)
        },
        combine(sectionsByCourse, documentCountByCourse, documentsByCourse, departmentNames) {
                sections, docCounts, docsByCourse, departments ->
            CoursesCatalogDetails(sections, docCounts, docsByCourse, departments)
        },
    ) { core, details ->
        CoursesCatalogSlice(
            filteredCourses = core.filtered,
            coursesWithSections = core.active,
            archivedCoursesWithSections = core.archived,
            sectionsByCourse = details.sectionsByCourse,
            documentCountByCourse = details.documentCountByCourse,
            documentsByCourse = details.documentsByCourse,
            departmentNames = details.departmentNames,
        )
    }

    private val coursesMetaFlow = combine(
        combine(catalogOnlyCourseCount, enrolledSections, passedCourses) { catalogOnly, sections, passed ->
            CoursesMetaCore(catalogOnly, sections, passed)
        },
        passedCourseCodes,
        combine(attendanceByCourse, lastArchivedTermByCourse) { attendance, lastTerms ->
            attendance to lastTerms
        },
    ) { core, passedCodes, attendanceAndTerms ->
        CoursesMetaSlice(
            catalogOnlyCourseCount = core.catalogOnly,
            enrolledSections = core.enrolled,
            passedCourses = core.passed,
            passedCourseCodes = passedCodes,
            attendanceByCourse = attendanceAndTerms.first,
            lastArchivedTermByCourse = attendanceAndTerms.second,
        )
    }

    val coursesUiState: StateFlow<CoursesUiState> = combine(
        coursesFilterFlow,
        coursesExtraFilterFlow,
        coursesCatalogFlow,
        coursesMetaFlow,
        _coursesDataLoaded,
    ) { filters, extra, catalog, meta, loaded ->
        CoursesUiState(
            searchQuery = filters.searchQuery,
            selectedDept = filters.selectedDept,
            statusFilter = filters.statusFilter,
            groupFilter = filters.groupFilter,
            materialFilter = filters.materialFilter,
            sortOrder = filters.sortOrder,
            unitsFilter = filters.unitsFilter,
            degreeFilter = filters.degreeFilter,
            dayFilter = extra.dayFilter,
            onlyWithSessions = extra.onlyWithSessions,
            filteredCourses = catalog.filteredCourses,
            coursesWithSections = catalog.coursesWithSections,
            archivedCoursesWithSections = catalog.archivedCoursesWithSections,
            sectionsByCourse = catalog.sectionsByCourse,
            documentsByCourse = catalog.documentsByCourse,
            documentCountByCourse = catalog.documentCountByCourse,
            departmentNames = catalog.departmentNames,
            catalogOnlyCourseCount = meta.catalogOnlyCourseCount,
            enrolledSections = meta.enrolledSections,
            passedCourses = meta.passedCourses,
            passedCourseCodes = meta.passedCourseCodes,
            attendanceByCourse = meta.attendanceByCourse,
            lastArchivedTermByCourse = meta.lastArchivedTermByCourse,
            detailsCourseId = filters.detailsCourseId,
            isLoading = !loaded,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        CoursesUiState(isLoading = true),
    )

    fun onCoursesEvent(event: CoursesEvent) {
        when (event) {
            is CoursesEvent.Navigate -> navigateTo(event.destination)
            CoursesEvent.OpenAddCourse -> openAddCourse()
            CoursesEvent.OpenPassedCourses -> openPassedCourses()
            is CoursesEvent.OpenCourseDocuments -> navigateToCourseDocuments(event.courseId)
            is CoursesEvent.SearchQueryChange -> onSearchQueryChange(event.query)
            is CoursesEvent.SetSortOrder -> setSortOrder(event.order)
            is CoursesEvent.SelectDepartment -> onDepartmentSelected(event.department)
            is CoursesEvent.SetStatusFilter -> setStatusFilter(event.filter)
            is CoursesEvent.SetGroupFilter -> setGroupFilter(event.filter)
            is CoursesEvent.SetMaterialFilter -> setMaterialFilter(event.filter)
            is CoursesEvent.SetUnitsFilter -> setUnitsFilter(event.filter)
            is CoursesEvent.SetDegreeFilter -> setDegreeFilter(event.filter)
            is CoursesEvent.SetDayFilter -> setDayFilter(event.dayOfWeek)
            is CoursesEvent.SetOnlyWithSessions -> setOnlyWithSessions(event.only)
            CoursesEvent.ClearCourseFilters -> clearCourseFilters()
            is CoursesEvent.AddCatalogCourse -> addCatalogCourseToMine(event.courseId)
            is CoursesEvent.ToggleCourseSelectedForGeneration ->
                toggleCourseSelectedForGeneration(event.courseId, event.isSelected)
            is CoursesEvent.ToggleSectionEnrolled ->
                toggleSectionEnrolled(event.section, event.isEnrolled)
            is CoursesEvent.ToggleCourseTimetable ->
                toggleCourseInTimetable(event.courseId, event.inTimetable)
            is CoursesEvent.DeleteSection -> deleteSection(event.sectionId, event.sectionCode)
            is CoursesEvent.AddManualCourse -> addManualCourse(
                name = event.name,
                code = event.code,
                department = event.department,
                credits = event.credits,
                sectionCode = event.sectionCode,
                instructor = event.instructor,
                examDate = event.examDate,
                examStartTime = event.examStartTime,
                examEndTime = event.examEndTime,
                sessions = event.sessions,
            )
            is CoursesEvent.AddSectionToCourse -> addSectionToCourse(
                courseId = event.courseId,
                sectionCode = event.sectionCode,
                instructor = event.instructor,
                examDate = event.examDate,
                examStartTime = event.examStartTime,
                examEndTime = event.examEndTime,
                sessions = event.sessions,
            )
            is CoursesEvent.UpdateSection -> updateSection(
                sectionId = event.sectionId,
                sectionCode = event.sectionCode,
                instructor = event.instructor,
                examDate = event.examDate,
                examStartTime = event.examStartTime,
                examEndTime = event.examEndTime,
                sessions = event.sessions,
            )
            is CoursesEvent.UpdateCourse -> updateCourse(
                courseId = event.courseId,
                name = event.name,
                code = event.code,
                department = event.department,
                credits = event.credits,
            )
            is CoursesEvent.DeleteCourse -> deleteCourse(event.courseId, event.courseName)
            is CoursesEvent.ArchiveCourse -> archiveCourse(event.courseId, event.courseName)
            is CoursesEvent.RestoreCourse -> restoreCourse(event.courseId, event.courseName)
            is CoursesEvent.OpenCourseDetails -> openCourseDetails(event.courseId)
            CoursesEvent.CloseCourseDetails -> closeCourseDetails()
            CoursesEvent.ClearCourseFormFeedback -> clearCourseFormFeedback()
            is CoursesEvent.AddDocument -> addDocument(
                courseId = event.courseId,
                title = event.title,
                category = event.category,
                notes = event.notes,
                fileUri = event.fileUri,
                fileName = event.fileName,
                fileSizeBytes = event.fileSizeBytes,
                isBookmarked = event.isBookmarked,
            )
            is CoursesEvent.UpdateDocument -> updateDocument(event.document)
            is CoursesEvent.DeleteDocument -> deleteDocument(event.documentId)
            is CoursesEvent.ToggleDocumentBookmark ->
                setDocumentBookmark(event.documentId, event.isBookmarked)
        }
    }

    private data class SettingsDataSlice(
        val coursesWithSections: List<CourseWithSections>,
        val enrolledSections: List<SectionWithDetails>,
        val preferences: UserPreferences,
        val dataCounts: DataCounts,
        val optimizationPreference: OptimizationPreference,
    )

    private data class SettingsMessageSlice(
        val userMessage: String?,
        val isErrorMessage: Boolean,
        val pendingBackupRestore: BackupArchive?,
    )

    private val settingsDataFlow = combine(
        coursesWithSections,
        enrolledSections,
        userPreferences,
        dataCounts,
        optimizationPreference,
    ) { courses, sections, preferences, counts, optimization ->
        SettingsDataSlice(courses, sections, preferences, counts, optimization)
    }

    private val settingsMessageFlow = combine(
        userMessage,
        isErrorMessage,
        pendingBackupRestore,
    ) { message, isError, restore ->
        SettingsMessageSlice(message, isError, restore)
    }

    val settingsUiState: StateFlow<SettingsUiState> = combine(
        settingsDataFlow,
        settingsMessageFlow,
    ) { data, messages ->
        SettingsUiState(
            coursesWithSections = data.coursesWithSections,
            enrolledSections = data.enrolledSections,
            preferences = data.preferences,
            dataCounts = data.dataCounts,
            userMessage = messages.userMessage,
            isErrorMessage = messages.isErrorMessage,
            pendingBackupRestore = messages.pendingBackupRestore,
            optimizationPreference = data.optimizationPreference,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        SettingsUiState(),
    )

    fun onSettingsEvent(event: SettingsEvent) {
        when (event) {
            is SettingsEvent.SetThemeMode -> setThemeMode(event.mode)
            is SettingsEvent.SetColorTheme -> setColorTheme(event.theme)
            is SettingsEvent.SetShowThursday -> setShowThursday(event.show)
            is SettingsEvent.SetTimetableDensity -> setTimetableDensity(event.density)
            is SettingsEvent.SetSemesterStartEpochDay -> setSemesterStartEpochDay(event.epochDay)
            is SettingsEvent.SetFirstWeekIsOdd -> setFirstWeekIsOdd(event.firstWeekIsOdd)
            is SettingsEvent.SetSemesterWeeks -> setSemesterWeeks(event.weeks)
            is SettingsEvent.SetOptimizationPreference ->
                setOptimizationPreference(event.preference)
            is SettingsEvent.SetAbsenceLimit -> setAbsenceLimit(event.limit)
            is SettingsEvent.SetNotificationsEnabled -> setNotificationsEnabled(event.enabled)
            is SettingsEvent.SetReminderLeadMinutes -> setReminderLeadMinutes(event.minutes)
            is SettingsEvent.SetExamReminder7Days ->
                preferencesManager.setExamReminder7DaysEnabled(event.enabled)
            is SettingsEvent.SetExamReminder3Days ->
                preferencesManager.setExamReminder3DaysEnabled(event.enabled)
            is SettingsEvent.SetExamReminder1Day ->
                preferencesManager.setExamReminder1DayEnabled(event.enabled)
            is SettingsEvent.SetExamRegistrationReminderEnabled ->
                preferencesManager.setExamRegistrationReminderEnabled(event.enabled)
            is SettingsEvent.SetQuietHoursEnabled ->
                preferencesManager.setQuietHoursEnabled(event.enabled)
            is SettingsEvent.SetQuietHoursStartMinutes ->
                preferencesManager.setQuietHoursStartMinutes(event.minutes)
            is SettingsEvent.SetQuietHoursEndMinutes ->
                preferencesManager.setQuietHoursEndMinutes(event.minutes)
            is SettingsEvent.SetNotificationSoundEnabled ->
                preferencesManager.setNotificationSoundEnabled(event.enabled)
            is SettingsEvent.SetNotificationVibrationEnabled ->
                preferencesManager.setNotificationVibrationEnabled(event.enabled)
            is SettingsEvent.SetClassNotificationsEnabled ->
                preferencesManager.setClassNotificationsEnabled(event.enabled)
            is SettingsEvent.SetClassNotifyOnTimetableChange ->
                preferencesManager.setClassNotifyOnTimetableChange(event.enabled)
            is SettingsEvent.SetExamNotificationsEnabled ->
                preferencesManager.setExamNotificationsEnabled(event.enabled)
            is SettingsEvent.SetAttendanceNotificationsEnabled ->
                preferencesManager.setAttendanceNotificationsEnabled(event.enabled)
            is SettingsEvent.SetAttendanceMissingRecordReminderEnabled ->
                preferencesManager.setAttendanceMissingRecordReminderEnabled(event.enabled)
            is SettingsEvent.SetAttendanceAbsenceLimitReminderEnabled ->
                preferencesManager.setAttendanceAbsenceLimitReminderEnabled(event.enabled)
            is SettingsEvent.SetSemesterNotificationsEnabled ->
                preferencesManager.setSemesterNotificationsEnabled(event.enabled)
            is SettingsEvent.SetSemesterMilestoneReminderEnabled ->
                preferencesManager.setSemesterMilestoneReminderEnabled(event.enabled)
            is SettingsEvent.SetSemesterMissingExamReminderEnabled ->
                preferencesManager.setSemesterMissingExamReminderEnabled(event.enabled)
            is SettingsEvent.SetStudentProfile ->
                setStudentProfile(event.name, event.major, event.semester)
            is SettingsEvent.SetCreditTarget -> setCreditTarget(event.target)
            is SettingsEvent.ReportImportFileReadFailed ->
                reportImportFileReadFailed(event.detail, event.displayName)
            is SettingsEvent.ReportImportFileEmpty -> reportImportFileEmpty(event.displayName)
            is SettingsEvent.ImportPortalBytes ->
                importPortalBytes(event.bytes, event.displayName, event.clearExisting)
            is SettingsEvent.ImportData ->
                importData(event.content, event.isJson, event.clearExisting)
            is SettingsEvent.ExportBackupZip -> exportBackupZip(event.uri)
            is SettingsEvent.PrepareBackupRestore -> prepareBackupRestore(event.uri)
            SettingsEvent.CancelBackupRestore -> cancelBackupRestore()
            SettingsEvent.ConfirmBackupRestore -> confirmBackupRestore()
            SettingsEvent.ClearScheduleOnly -> clearScheduleOnly()
            SettingsEvent.ResetPreferences -> resetPreferencesToDefaults()
            is SettingsEvent.DeleteSelectedData -> deleteSelectedData(event.selection)
            SettingsEvent.DismissUserMessage -> dismissUserMessage()
        }
    }

    // ---------------------------------------------------------------------
    // Exam management center
    // ---------------------------------------------------------------------

    private val _examForm = MutableStateFlow<ExamFormState?>(null)
    private val _examDetailsId = MutableStateFlow<Long?>(null)
    private val _examDeleteConfirmId = MutableStateFlow<Long?>(null)
    private val _examCalendarMonth = MutableStateFlow<JalaliYmd?>(null)
    private val _examSelectedDate = MutableStateFlow<Long?>(null)
    private val _showExamReminderSettings = MutableStateFlow(false)

    private data class ExamDataSlice(
        val exams: List<ExamWithCourse>,
        val activeCourses: List<Course>,
        val preferences: UserPreferences,
        val todayEpochDay: Long
    )

    private data class ExamUiBase(
        val form: ExamFormState?,
        val detailsExamId: Long?,
        val deleteConfirmExamId: Long?
    )

    private data class ExamUiSlice(
        val form: ExamFormState?,
        val detailsExamId: Long?,
        val deleteConfirmExamId: Long?,
        val calendarMonth: JalaliYmd?,
        val selectedDate: Long?,
        val showReminderSettings: Boolean
    )

    private val examDataSlice = combine(
        repository.exams,
        allCourses,
        userPreferences,
        dashboardTick
    ) { exams, courses, preferences, _ ->
        val today = EpochTime.clockAt(nowMillis()).epochDay
        val courseById = courses.associateBy { it.id }
        val items = exams.mapNotNull { exam ->
            courseById[exam.courseId]?.let { course -> ExamWithCourse(exam, course) }
        }
        ExamDataSlice(
            exams = items,
            activeCourses = courses.filter { !it.isArchived }.sortedBy { it.code },
            preferences = preferences,
            todayEpochDay = today
        )
    }

    private val examUiBase = combine(
        _examForm,
        _examDetailsId,
        _examDeleteConfirmId
    ) { form, detailsId, deleteId ->
        ExamUiBase(form, detailsId, deleteId)
    }

    private val examUiSlice = combine(
        examUiBase,
        _examCalendarMonth,
        _examSelectedDate,
        _showExamReminderSettings
    ) { base, calendarMonth, selectedDate, showSettings ->
        ExamUiSlice(
            form = base.form,
            detailsExamId = base.detailsExamId,
            deleteConfirmExamId = base.deleteConfirmExamId,
            calendarMonth = calendarMonth,
            selectedDate = selectedDate,
            showReminderSettings = showSettings
        )
    }

    val examsUiState: StateFlow<ExamsUiState> = combine(
        examDataSlice,
        examUiSlice
    ) { data, ui ->
        val todayYm = ExamCenterEngine.currentYearMonth(data.todayEpochDay)
        val ym = ui.calendarMonth ?: todayYm
        ExamsUiState(
            exams = data.exams,
            activeCourses = data.activeCourses,
            preferences = data.preferences,
            todayEpochDay = data.todayEpochDay,
            viewMode = data.preferences.examViewMode,
            calendarYear = ym.year,
            calendarMonth = ym.month,
            selectedDateEpochDay = ui.selectedDate,
            form = ui.form,
            detailsExamId = ui.detailsExamId,
            deleteConfirmExamId = ui.deleteConfirmExamId,
            showReminderSettings = ui.showReminderSettings
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        initialExamsUiState()
    )

    private fun initialExamsUiState(): ExamsUiState {
        val today = EpochTime.clockAt(nowMillis()).epochDay
        val ym = ExamCenterEngine.currentYearMonth(today)
        val prefs = userPreferences.value
        return ExamsUiState(
            preferences = prefs,
            todayEpochDay = today,
            viewMode = prefs.examViewMode,
            calendarYear = ym.year,
            calendarMonth = ym.month
        )
    }

    fun onExamsEvent(event: ExamsEvent) {
        when (event) {
            is ExamsEvent.Navigate -> navigateTo(event.destination)
            is ExamsEvent.SelectViewMode -> {
                val mode = if (event.mode == EXAM_VIEW_MODE_LIST) {
                    EXAM_VIEW_MODE_LIST
                } else {
                    EXAM_VIEW_MODE_CALENDAR
                }
                preferencesManager.setExamViewMode(mode)
            }
            ExamsEvent.PreviousMonth -> shiftExamCalendarMonth(-1)
            ExamsEvent.NextMonth -> shiftExamCalendarMonth(1)
            ExamsEvent.GoToToday -> {
                _examCalendarMonth.value = null
                _examSelectedDate.value = EpochTime.clockAt(nowMillis()).epochDay
            }
            is ExamsEvent.SelectDate -> _examSelectedDate.value = event.epochDay
            ExamsEvent.OpenAddExam -> openExamForm(examId = null, courseId = null)
            is ExamsEvent.OpenAddExamForCourse ->
                openExamForm(examId = null, courseId = event.courseId)
            is ExamsEvent.OpenEditExam -> {
                val exam = examsUiState.value.exams
                    .firstOrNull { it.exam.id == event.examId }?.exam
                if (exam != null) openExamForm(examId = exam.id, courseId = exam.courseId)
            }
            ExamsEvent.CloseExamForm -> {
                if (_examForm.value?.isSaving != true) _examForm.value = null
            }
            is ExamsEvent.UpdateFormCourse -> updateExamForm {
                it.copy(courseId = event.courseId, courseError = null, generalError = null)
            }
            is ExamsEvent.UpdateFormType -> updateExamForm {
                it.copy(examType = event.examType, generalError = null)
            }
            is ExamsEvent.UpdateFormDate -> updateExamForm {
                it.copy(examDate = event.examDate, dateError = null, generalError = null)
            }
            is ExamsEvent.UpdateFormTime -> updateExamForm {
                it.copy(examTime = event.examTime, timeError = null)
            }
            is ExamsEvent.UpdateFormLocation -> updateExamForm {
                it.copy(location = event.location)
            }
            is ExamsEvent.UpdateFormNotes -> updateExamForm {
                it.copy(notes = event.notes)
            }
            is ExamsEvent.ToggleFormReminder -> updateExamForm {
                it.withReminder(event.daysBefore, !it.reminderEnabled(event.daysBefore))
            }
            ExamsEvent.SubmitExamForm -> submitExamForm()
            is ExamsEvent.OpenExamDetails -> {
                _examForm.value = null
                _examDetailsId.value = event.examId
            }
            ExamsEvent.CloseExamDetails -> _examDetailsId.value = null
            is ExamsEvent.RequestDeleteExam -> _examDeleteConfirmId.value = event.examId
            ExamsEvent.CancelDeleteExam -> _examDeleteConfirmId.value = null
            ExamsEvent.ConfirmDeleteExam -> confirmDeleteExam()
            is ExamsEvent.SetExamReminder -> setExamReminder(
                examId = event.examId,
                daysBefore = event.daysBefore,
                enabled = event.enabled
            )
            is ExamsEvent.DisableAllExamReminders ->
                disableAllExamReminders(event.examId)
            is ExamsEvent.DismissRegistrationReminder -> {
                if (event.stage == 2) {
                    preferencesManager.dismissExamRegistrationReminder(2)
                } else {
                    preferencesManager.dismissExamRegistrationReminder(1)
                }
            }
            ExamsEvent.OpenReminderSettings -> _showExamReminderSettings.value = true
            ExamsEvent.CloseReminderSettings -> _showExamReminderSettings.value = false
            is ExamsEvent.SetNotificationsEnabled -> setNotificationsEnabled(event.enabled)
            is ExamsEvent.SetExamReminder7Days ->
                preferencesManager.setExamReminder7DaysEnabled(event.enabled)
            is ExamsEvent.SetExamReminder3Days ->
                preferencesManager.setExamReminder3DaysEnabled(event.enabled)
            is ExamsEvent.SetExamReminder1Day ->
                preferencesManager.setExamReminder1DayEnabled(event.enabled)
            is ExamsEvent.SetExamRegistrationReminderEnabled ->
                preferencesManager.setExamRegistrationReminderEnabled(event.enabled)
        }
    }

    private fun updateExamForm(transform: (ExamFormState) -> ExamFormState) {
        val current = _examForm.value ?: return
        _examForm.value = transform(current)
    }

    private fun shiftExamCalendarMonth(delta: Int) {
        val state = examsUiState.value
        val shifted = ExamCenterEngine.shiftMonth(
            state.calendarYear,
            state.calendarMonth,
            delta
        )
        _examCalendarMonth.value = shifted
        _examSelectedDate.value = null
    }

    private fun openExamForm(examId: Long?, courseId: Long?) {
        _examDetailsId.value = null
        _examDeleteConfirmId.value = null
        if (examId == null) {
            _examForm.value = ExamFormState(courseId = courseId)
            return
        }
        val exam = examsUiState.value.exams.firstOrNull { it.exam.id == examId }?.exam ?: return
        _examForm.value = ExamFormState(
            examId = exam.id,
            courseId = exam.courseId,
            examType = exam.examType,
            examDate = JalaliDate.fromEpochDay(exam.examDateEpochDay)?.let {
                JalaliDate.toFaDigits(JalaliDate.format(it.year, it.month, it.day))
            }.orEmpty(),
            examTime = exam.examTime,
            location = exam.location,
            notes = exam.notes,
            remind7Days = exam.remind7Days,
            remind3Days = exam.remind3Days,
            remind1Day = exam.remind1Day
        )
    }

    private fun submitExamForm() {
        val form = _examForm.value ?: return
        if (form.isSaving) return

        val courseError = if (form.courseId == null) {
            "لطفاً درس امتحان را انتخاب کنید."
        } else {
            null
        }
        val parsedDate = JalaliDate.parse(form.examDate)
        val examDateEpochDay = parsedDate?.let {
            JalaliDate.toEpochDay(it.year, it.month, it.day)
        }
        val dateError = if (examDateEpochDay == null) {
            "تاریخ امتحان را به‌صورت صحیح (مثلاً ۱۴۰۴/۰۷/۰۵) وارد کنید."
        } else {
            null
        }
        val normalizedTime = ExamCenterEngine.normalizeTime(form.examTime)
        val timeError = if (form.examTime.isNotBlank() && normalizedTime.isEmpty()) {
            "ساعت امتحان باید به‌صورت ۲۴ ساعته باشد (مثلاً ۰۹:۳۰)."
        } else {
            null
        }
        if (courseError != null || dateError != null || timeError != null) {
            _examForm.value = form.copy(
                courseError = courseError,
                dateError = dateError,
                timeError = timeError,
                generalError = null
            )
            return
        }

        val courseId = form.courseId!!
        val examDay = examDateEpochDay!!
        _examForm.value = form.copy(
            courseError = null,
            dateError = null,
            timeError = null,
            generalError = null,
            isSaving = true
        )
        viewModelScope.launch {
            try {
                val existing = repository.getExamsOnce()
                if (ExamCenterEngine.isDuplicate(
                        exams = existing,
                        courseId = courseId,
                        examType = form.examType,
                        examDateEpochDay = examDay,
                        excludingId = form.examId ?: 0L
                    )
                ) {
                    _examForm.value = form.copy(
                        generalError = "این امتحان قبلاً ثبت شده است؛ نوع یا تاریخ را تغییر دهید."
                    )
                    return@launch
                }
                if (form.examId == null) {
                    repository.addExam(
                        courseId = courseId,
                        examType = form.examType,
                        examDateEpochDay = examDay,
                        examTime = normalizedTime,
                        location = form.location,
                        notes = form.notes,
                        remind7Days = form.remind7Days,
                        remind3Days = form.remind3Days,
                        remind1Day = form.remind1Day
                    )
                    showInfo("امتحان با موفقیت ثبت شد.")
                } else {
                    repository.updateExam(
                        examId = form.examId,
                        courseId = courseId,
                        examType = form.examType,
                        examDateEpochDay = examDay,
                        examTime = normalizedTime,
                        location = form.location,
                        notes = form.notes,
                        remind7Days = form.remind7Days,
                        remind3Days = form.remind3Days,
                        remind1Day = form.remind1Day
                    )
                    showInfo("تغییرات امتحان ذخیره شد.")
                }
                _examForm.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalArgumentException) {
                _examForm.value = form.copy(
                    generalError = e.message ?: "اطلاعات امتحان معتبر نیست."
                )
            } catch (e: Exception) {
                android.util.Log.e("CoursePlannerVM", "Saving exam failed", e)
                _examForm.value = form.copy(
                    generalError = "ذخیرهٔ امتحان ناموفق بود؛ لطفاً دوباره تلاش کنید."
                )
            }
        }
    }

    private fun confirmDeleteExam() {
        val examId = _examDeleteConfirmId.value ?: return
        _examDeleteConfirmId.value = null
        viewModelScope.launch {
            try {
                repository.deleteExam(examId)
                if (_examDetailsId.value == examId) _examDetailsId.value = null
                showInfo("امتحان حذف شد.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("CoursePlannerVM", "Deleting exam failed", e)
                showError("حذف امتحان ناموفق بود؛ لطفاً دوباره تلاش کنید.")
            }
        }
    }

    private fun setExamReminder(examId: Long, daysBefore: Int, enabled: Boolean) {
        viewModelScope.launch {
            try {
                val exam = repository.getExamsOnce().firstOrNull { it.id == examId } ?: return@launch
                val remind7 = if (daysBefore == 7) enabled else exam.remind7Days
                val remind3 = if (daysBefore == 3) enabled else exam.remind3Days
                val remind1 = if (daysBefore == 1) enabled else exam.remind1Day
                repository.updateExamReminderFlags(
                    examId = exam.id,
                    remind7Days = remind7,
                    remind3Days = remind3,
                    remind1Day = remind1
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("CoursePlannerVM", "Updating exam reminder failed", e)
                showError("تغییر یادآوری امتحان ناموفق بود؛ لطفاً دوباره تلاش کنید.")
            }
        }
    }

    private fun disableAllExamReminders(examId: Long) {
        viewModelScope.launch {
            try {
                repository.updateExamReminderFlags(
                    examId = examId,
                    remind7Days = false,
                    remind3Days = false,
                    remind1Day = false
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("CoursePlannerVM", "Disabling exam reminders failed", e)
                showError("غیرفعال‌سازی یادآوری‌های امتحان ناموفق بود.")
            }
        }
    }

    companion object {
        /** Home dashboard clock cadence: countdowns stay minute-accurate. */
        const val DASHBOARD_TICK_MS = 30_000L

        /**
         * Cache folder holding the downloaded APK. Must stay in sync with
         * `res/xml/update_file_paths.xml`, the only path the FileProvider serves.
         */
        const val UPDATE_CACHE_DIR = "updates"
    }
}
