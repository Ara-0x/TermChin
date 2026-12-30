package ir.courseplanner.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.courseplanner.app.R
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.engine.ScheduleEngine
import ir.courseplanner.app.ui.AppDestination
import ir.courseplanner.app.ui.CoursePlannerViewModel
import ir.courseplanner.app.ui.components.AttendanceSheet
import ir.courseplanner.app.ui.components.PageHeader
import ir.courseplanner.app.ui.components.PlannerConstraintsSheet
import ir.courseplanner.app.ui.components.TimetableItem
import ir.courseplanner.app.ui.presentation.schedule.ScheduleEvent
import ir.courseplanner.app.ui.presentation.schedule.ScheduleUiState
import ir.courseplanner.app.ui.screens.schedule.ScheduleActiveTimetableCard
import ir.courseplanner.app.ui.screens.schedule.ScheduleApplyPreviewContent
import ir.courseplanner.app.ui.screens.schedule.ScheduleConstraintsCard
import ir.courseplanner.app.ui.screens.schedule.ScheduleExplanationContent
import ir.courseplanner.app.ui.screens.schedule.ScheduleGenerateSection
import ir.courseplanner.app.ui.screens.schedule.ScheduleResultsSection
import ir.courseplanner.app.ui.screens.schedule.ScheduleStrategyCard
import ir.courseplanner.app.ui.screens.schedule.ScheduleSummaryCard
import ir.courseplanner.app.ui.screens.schedule.ScheduleTargetsCard
import ir.courseplanner.app.ui.theme.AuroraCard
import ir.courseplanner.app.ui.theme.AuroraTone
import ir.courseplanner.app.ui.theme.TermChinDesign
import ir.courseplanner.app.util.JalaliDate

@Composable
fun ScheduleScreen(
    viewModel: CoursePlannerViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.scheduleUiState.collectAsStateWithLifecycle()
    ScheduleContent(
        state = state,
        onEvent = viewModel::onScheduleEvent,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ScheduleContent(
    state: ScheduleUiState,
    onEvent: (ScheduleEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    val generationState = state.generationState
    val isGenerating = state.isGenerating
    val optimizationPref = state.optimizationPreference
    val plannerConstraints = state.plannerConstraints
    val coursesWithSections = state.coursesWithSections
    val preferences = state.preferences
    val attendanceRecords = state.attendanceRecords
    val attendanceOverrides = state.attendanceSessionOverrides
    var attendanceTarget by remember { mutableStateOf<TimetableItem?>(null) }
    var showConstraintsSheet by remember { mutableStateOf(false) }
    var showExplanationSheet by remember { mutableStateOf(false) }
    val selectedCourses = coursesWithSections.filter {
        !it.course.isArchived &&
            it.course.isSelectedForGeneration &&
            it.course.id in state.selectedCourseIds
    }
    val validSelectedCount = selectedCourses.count { it.sections.isNotEmpty() }
    val missingSelectedCourses = selectedCourses.filter { it.sections.isEmpty() }
    val selectedCredits = selectedCourses.sumOf { it.course.credits }
    val selectionReady = selectedCourses.isNotEmpty() && missingSelectedCourses.isEmpty()
    val canGenerate = selectionReady && !isGenerating && !state.isSaving
    val scrollState = rememberScrollState()

    val resultParity = remember(
        preferences.semesterStartEpochDay,
        preferences.firstWeekIsOdd
    ) {
        ScheduleEngine.academicWeek(
            JalaliDate.todayEpochDay(),
            preferences.semesterStartEpochDay,
            preferences.firstWeekIsOdd
        )?.parity
    }

    val openConstraints: () -> Unit = { showConstraintsSheet = true }
    val generateSection: @Composable () -> Unit = {
        ScheduleGenerateSection(
            isGenerating = isGenerating,
            generationProgress = state.generationProgress,
            hasGenerated = generationState.isGenerated,
            canGenerate = canGenerate,
            constraintCount = plannerConstraints.activeConstraintCount,
            selectedCount = selectedCourses.size,
            missingGroupNames = missingSelectedCourses.map { it.course.name },
            onGenerate = { onEvent(ScheduleEvent.Generate) }
        )
    }
    val resultsSection: @Composable () -> Unit = {
        ScheduleResultsSection(
            state = state,
            onEvent = onEvent,
            onOpenConstraints = openConstraints,
            onOpenExplanation = { showExplanationSheet = true },
            onOpenAttendance = { attendanceTarget = it }
        )
    }
    val activeCard: @Composable () -> Unit = {
        ScheduleActiveTimetableCard(
            enrolledSections = state.enrolledSections,
            onOpenTimetable = { onEvent(ScheduleEvent.Navigate(AppDestination.HOME)) }
        )
    }
    val summaryCard: @Composable () -> Unit = {
        ScheduleSummaryCard(
            selectedCount = selectedCourses.size,
            selectedCredits = selectedCredits,
            validSelectedCount = validSelectedCount,
            preference = optimizationPref,
            constraintCount = plannerConstraints.activeConstraintCount
        )
    }
    val targetsCard: @Composable () -> Unit = {
        ScheduleTargetsCard(
            courses = coursesWithSections,
            selectedCourseIds = state.selectedCourseIds,
            unavailableSelectionNames = state.unavailableSelectionNames,
            onToggleCourse = { courseId, isSelected ->
                onEvent(ScheduleEvent.SetPlannerCourseSelected(courseId, isSelected))
            },
            onSelectAll = { isSelected ->
                onEvent(ScheduleEvent.SetAllPlannerCoursesSelected(isSelected))
            },
            onDismissUnavailableNotice = {
                onEvent(ScheduleEvent.DismissPlannerSelectionNotice)
            },
            onNavigateCourses = { onEvent(ScheduleEvent.Navigate(AppDestination.COURSES)) }
        )
    }
    val strategyCard: @Composable () -> Unit = {
        ScheduleStrategyCard(
            preference = optimizationPref,
            onSelect = { onEvent(ScheduleEvent.SetOptimizationPreference(it)) }
        )
    }
    val constraintsCard: @Composable () -> Unit = {
        ScheduleConstraintsCard(
            constraints = plannerConstraints,
            selectedCourses = selectedCourses,
            onOpenSheet = openConstraints,
            onEvent = onEvent
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val wideLayout = maxWidth >= 840.dp
            val horizontalPadding = if (wideLayout) 24.dp else 16.dp
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(horizontal = horizontalPadding),
                verticalArrangement = Arrangement.spacedBy(if (wideLayout) 12.dp else 14.dp)
            ) {
                PageHeader(
                    title = "برنامه‌ساز",
                    subtitle = stringResource(R.string.schedule_header_subtitle),
                    modifier = Modifier.padding(top = 8.dp)
                )

                if (state.isLoading) {
                    AuroraCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("schedule_loading"),
                        shape = TermChinDesign.CardShape,
                        tone = AuroraTone.Glass,
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = stringResource(R.string.schedule_loading),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (wideLayout) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            summaryCard()
                            targetsCard()
                            strategyCard()
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            constraintsCard()
                            generateSection()
                            if (generationState.isGenerated) {
                                resultsSection()
                            }
                            activeCard()
                        }
                    }
                } else {
                    summaryCard()
                    targetsCard()
                    strategyCard()
                    constraintsCard()
                    generateSection()
                    if (generationState.isGenerated) {
                        resultsSection()
                    }
                    activeCard()
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showConstraintsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showConstraintsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            PlannerConstraintsSheet(
                constraints = plannerConstraints,
                selectedCourses = selectedCourses,
                onAddBlockedSlot = { day, start, end ->
                    onEvent(ScheduleEvent.AddBlockedSlot(day, start, end))
                },
                onRemoveBlockedSlot = { onEvent(ScheduleEvent.RemoveBlockedSlot(it)) },
                onSetLockedGroup = { courseId, sectionId ->
                    onEvent(ScheduleEvent.SetLockedGroup(courseId, sectionId))
                },
                onClearLockedGroup = { onEvent(ScheduleEvent.ClearLockedGroup(it)) },
                onSetInstructorBanned = { name, banned ->
                    onEvent(ScheduleEvent.SetInstructorBanned(name, banned))
                },
                onSetInstructorPreferred = { name, preferred ->
                    onEvent(ScheduleEvent.SetInstructorPreferred(name, preferred))
                },
                onSetMaxDaysPerWeek = { onEvent(ScheduleEvent.SetMaxDaysPerWeek(it)) },
                onClearAll = { onEvent(ScheduleEvent.ClearPlannerConstraints) },
                onDismiss = { showConstraintsSheet = false },
                onSetEarliestStart = { onEvent(ScheduleEvent.SetEarliestStart(it)) },
                onSetLatestEnd = { onEvent(ScheduleEvent.SetLatestEnd(it)) },
                onSetUnavailableDay = { day, unavailable ->
                    onEvent(ScheduleEvent.SetUnavailableDay(day, unavailable))
                },
                onSetPreferredDay = { day, preferred ->
                    onEvent(ScheduleEvent.SetPreferredDay(day, preferred))
                },
                onSetAvoidedDay = { day, avoided ->
                    onEvent(ScheduleEvent.SetAvoidedDay(day, avoided))
                },
                onAddPreferredFreeSlot = { day, start, end ->
                    onEvent(ScheduleEvent.AddPreferredFreeSlot(day, start, end))
                },
                onRemovePreferredFreeSlot = { onEvent(ScheduleEvent.RemovePreferredFreeSlot(it)) },
                onSetMaxClassesPerDay = { onEvent(ScheduleEvent.SetMaxClassesPerDay(it)) },
                onSetPreferredClassesPerDay = { onEvent(ScheduleEvent.SetPreferredClassesPerDay(it)) },
                onSetMaxDailyCredits = { onEvent(ScheduleEvent.SetMaxDailyCredits(it)) },
                onSetBalanceDailyLoad = { onEvent(ScheduleEvent.SetBalanceDailyLoad(it)) },
                onSetMaxGapMinutes = { onEvent(ScheduleEvent.SetMaxGapMinutes(it)) },
                onSetPreferConsecutiveClasses = { onEvent(ScheduleEvent.SetPreferConsecutiveClasses(it)) },
                onSetPreferShorterWaits = { onEvent(ScheduleEvent.SetPreferShorterWaits(it)) },
                onSetMaxLongGapsPerDay = { onEvent(ScheduleEvent.SetMaxLongGapsPerDay(it)) }
            )
        }
    }

    val currentScored = generationState.combinations.getOrNull(generationState.currentIndex)
    if (showExplanationSheet && currentScored != null) {
        ModalBottomSheet(
            onDismissRequest = { showExplanationSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            ScheduleExplanationContent(
                scored = currentScored,
                preference = optimizationPref,
                all = generationState.combinations,
                onClose = { showExplanationSheet = false }
            )
        }
    }

    state.pendingApply?.let { preview ->
        ModalBottomSheet(
            onDismissRequest = {
                if (!state.isSaving) onEvent(ScheduleEvent.DismissApplyPreview)
            },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            ScheduleApplyPreviewContent(
                preview = preview,
                isSaving = state.isSaving,
                preferences = preferences,
                resultParity = resultParity,
                onConfirm = { onEvent(ScheduleEvent.ConfirmApplyGeneratedSchedule) },
                onDismiss = { onEvent(ScheduleEvent.DismissApplyPreview) }
            )
        }
    }

    attendanceTarget?.let { item ->
        val now = dashboardNow(System.currentTimeMillis())
        val weekInfo = ScheduleEngine.academicWeek(
            now.epochDay,
            preferences.semesterStartEpochDay,
            preferences.firstWeekIsOdd
        )
        val section = item.section
        val session = item.session
        val day = session.dayOfWeek
        val occurrence = if (day <= now.appDayIdx) {
            now.epochDay - (now.appDayIdx - day)
        } else {
            now.epochDay + (day - now.appDayIdx)
        }
        val occurs = ScheduleEngine.occursInWeek(session, weekInfo?.parity)
        val dateIsPast = occurrence < now.epochDay
        val startedToday = occurrence == now.epochDay && now.nowMinutes >= session.startMinutes
        val canRecord = occurs && (dateIsPast || startedToday)
        val reason = when {
            !occurs -> "این جلسه در هفتهٔ جاری (${weekInfo?.parity?.titleFa ?: "نامشخص"}) تشکیل نمی‌شود."
            occurrence > now.epochDay -> "این کلاس در روزهای آیندهٔ همین هفته برگزار می‌شود."
            occurrence == now.epochDay && !startedToday -> "کلاس هنوز شروع نشده است."
            else -> null
        }
        val existing = attendanceRecords.firstOrNull {
            it.sectionId == section.section.id &&
                it.dateEpochDay == occurrence &&
                it.startTime == session.startTime
        }
        val override = attendanceOverrides.firstOrNull {
            it.sectionId == section.section.id &&
                it.dateEpochDay == occurrence &&
                it.startTime == session.startTime
        }
        AttendanceSheet(
            section = section,
            session = session,
            occurrenceEpochDay = occurrence,
            existing = existing,
            sectionHistory = attendanceRecords
                .filter { it.sectionId == section.section.id }
                .sortedByDescending { it.dateEpochDay },
            canRecord = canRecord,
            blockedReason = reason,
            onDismiss = { attendanceTarget = null },
            onSave = { epochDay, status, note ->
                onEvent(
                    ScheduleEvent.MarkAttendance(
                        sectionId = section.section.id,
                        dateEpochDay = epochDay,
                        startTime = session.startTime,
                        endTime = session.endTime,
                        status = status,
                        note = note,
                    )
                )
                attendanceTarget = null
            },
            onClear = {
                onEvent(
                    ScheduleEvent.ClearAttendance(
                        sectionId = section.section.id,
                        dateEpochDay = occurrence,
                        startTime = session.startTime,
                    )
                )
                attendanceTarget = null
            },
            onDeleteHistory = { onEvent(ScheduleEvent.DeleteAttendance(it)) },
            isCancelled = override?.isCancelled == true,
            canManageSession = occurs,
            onSetCancelled = if (occurs) {
                { cancelled ->
                    onEvent(
                        ScheduleEvent.SetSessionCancelled(
                            sectionId = section.section.id,
                            dateEpochDay = occurrence,
                            startTime = session.startTime,
                            endTime = session.endTime,
                            cancelled = cancelled,
                        )
                    )
                    attendanceTarget = null
                }
            } else null,
            sessionNote = override?.note.orEmpty(),
        )
    }
}
