package ir.courseplanner.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.courseplanner.app.data.model.AttendanceRecord
import ir.courseplanner.app.data.model.AttendanceStatus
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.ConflictType
import ir.courseplanner.app.engine.ScheduleEngine
import ir.courseplanner.app.ui.AppDestination
import ir.courseplanner.app.ui.CoursePlannerViewModel
import ir.courseplanner.app.ui.components.AttendanceSheet
import ir.courseplanner.app.ui.components.AttendanceSummaryCard
import ir.courseplanner.app.ui.components.EndTermConfirmDialog
import ir.courseplanner.app.ui.components.TimetableItem
import ir.courseplanner.app.ui.components.WeeklyTimetable
import ir.courseplanner.app.ui.presentation.home.HomeEvent
import ir.courseplanner.app.ui.presentation.home.HomeUiState
import ir.courseplanner.app.ui.theme.AuroraCard
import ir.courseplanner.app.ui.theme.AuroraIconBadge
import ir.courseplanner.app.ui.theme.AuroraTone
import ir.courseplanner.app.ui.theme.TermChinDesign
import ir.courseplanner.app.ui.theme.isDarkTheme
import ir.courseplanner.app.ui.theme.lumenCanvas
import ir.courseplanner.app.ui.theme.tinted
import ir.courseplanner.app.util.JalaliDate
import ir.courseplanner.app.util.TimetableExporter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Academic dashboard: one clock sample per frame drives the header date, the
 * now/next hero, parity filtering and the timetable highlight together, so
 * time-sensitive rows can never disagree. Pure decisions (states, attention
 * list, progress safety) live in HomeDashboard.kt on explicit inputs.
 */
@Composable
fun HomeScreen(
    viewModel: CoursePlannerViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.homeUiState.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    HomeContent(
        state = state,
        onEvent = viewModel::onHomeEvent,
        unreadNotifications = notifications.count { !it.isRead },
        onOpenNotifications = viewModel::openNotificationCenter,
        modifier = modifier,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HomeContent(
    state: HomeUiState,
    onEvent: (HomeEvent) -> Unit,
    modifier: Modifier = Modifier,
    unreadNotifications: Int = 0,
    onOpenNotifications: () -> Unit = {},
) {
    val context = LocalContext.current
    val enrolledSections = state.enrolledSections
    val conflicts = state.conflicts
    val examWarnings = state.examWarnings
    val metrics = state.metrics
    val preferences = state.preferences
    val attendanceRecords = state.attendanceRecords
    val attendanceByCourse = state.attendanceByCourse
    val attendanceOverview = state.attendanceOverview
    val attendanceOverrides = state.attendanceSessionOverrides
    val passedCourses = state.passedCourses
    val currentTermCourseCount = state.currentTermCourseCount
    // Lifecycle-aware clock: ticks only while this screen is collected, so the
    // countdown and day rollover stay correct without leaking background jobs.
    val tick = state.tick
    // The Documents screen intentionally exposes material only for finalized
    // courses, so the dashboard must use that same scope for its badge.
    val visibleDocumentCount = state.visibleDocumentCount
    val scrollState = rememberScrollState()

    // The timetable button in the hero scrolls to the real weekly timetable
    // further down this screen instead of opening the builder; exam actions
    // scroll to the exam section the same way.
    val weeklyTimetableRequester = remember { BringIntoViewRequester() }
    val examSectionRequester = remember { BringIntoViewRequester() }
    val homeScope = rememberCoroutineScope()
    var showExamSchedule by remember { mutableStateOf(false) }
    var showEndTermConfirm by remember { mutableStateOf(false) }
    var attendanceTarget by remember { mutableStateOf<ScheduleEngine.UpcomingSession?>(null) }
    var attendanceTimetableTarget by remember { mutableStateOf<TimetableItem?>(null) }

    val scrollToTimetable: () -> Unit = {
        homeScope.launch { weeklyTimetableRequester.bringIntoView() }
    }
    val scrollToExams: () -> Unit = {
        showExamSchedule = true
        homeScope.launch { examSectionRequester.bringIntoView() }
    }

    // One clock sample per frame: day index, minutes and epoch day always move
    // together, so midnight and week boundaries resolve consistently.
    val now = remember(tick) { dashboardNow(tick) }
    val weekInfo = remember(
        now.epochDay,
        preferences.semesterStartEpochDay,
        preferences.firstWeekIsOdd
    ) {
        ScheduleEngine.academicWeek(
            now.epochDay,
            preferences.semesterStartEpochDay,
            preferences.firstWeekIsOdd
        )
    }
    val hasEnrolled = enrolledSections.isNotEmpty()
    // Parity-aware lookups (engine rules): a biweekly session never counts for
    // a day/week it does not meet in; unknown parity keeps everything visible.
    val todaysClasses = remember(enrolledSections, weekInfo, now.appDayIdx) {
        if (!hasEnrolled) emptyList()
        else ScheduleEngine.sessionsOnDay(enrolledSections, now.appDayIdx, weekInfo?.parity)
    }
    val nextClass = remember(enrolledSections, weekInfo, now, preferences) {
        if (!hasEnrolled) {
            null
        } else {
            ScheduleEngine.nextUpcomingSession(
                sections = enrolledSections,
                dayOfWeek = now.appDayIdx,
                nowMinutes = now.nowMinutes,
                todayParity = weekInfo?.parity,
                parityForOffset = if (weekInfo == null) null else { offsetDays: Int ->
                    val startEpoch = preferences.semesterStartEpochDay
                    if (startEpoch == null) null else {
                        val futureWeekNumber =
                            ((now.epochDay - startEpoch + offsetDays) / 7 + 1).toInt()
                        val isEven = if (preferences.firstWeekIsOdd) futureWeekNumber % 2 == 0
                        else futureWeekNumber % 2 == 1
                        if (isEven) ScheduleEngine.WeekParity.EVEN
                        else ScheduleEngine.WeekParity.ODD
                    }
                }
            )
        }
    }
    val nowNextState = remember(nextClass, now) {
        resolveNowNext(nextClass, now.appDayIdx, now.nowMinutes)
    }
    val attentionItems = remember(conflicts, examWarnings, weekInfo, hasEnrolled) {
        buildAttentionItems(
            classConflicts = conflicts.count { it.type == ConflictType.CLASS_TIME_OVERLAP },
            examConflicts = conflicts.count { it.type == ConflictType.EXAM_OVERLAP },
            examWarnings = examWarnings.size,
            parityKnown = weekInfo != null,
            hasEnrolled = hasEnrolled
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .lumenCanvas()
            .verticalScroll(scrollState)
            .padding(horizontal = TermChinDesign.ScreenMargin, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // A. Personal context, then the time facts, then the one decision that
        // matters now — three calm surfaces, one consistent card scale.
        DashboardHeader(
            studentName = preferences.studentName,
            semesterName = preferences.semesterName,
            major = preferences.major,
            credits = metrics.totalCredits,
            creditTarget = preferences.creditTarget,
            weekInfo = weekInfo,
            now = now,
            isTermActive = preferences.isTermActive,
            hasCurrentTermCourses = currentTermCourseCount > 0,
            onEndTerm = { showEndTermConfirm = true },
            onAcademicRecords = { onEvent(HomeEvent.OpenAcademicRecords) },
            onStartNewTerm = { onEvent(HomeEvent.RequestStartNewTerm) },
            unreadNotifications = unreadNotifications,
            onOpenNotifications = onOpenNotifications,
            modifier = Modifier.dashboardEntrance(0)
        )

        // Semester hero: the one gradient focal card on the dashboard. It
        // answers "how full is my term?" immediately below the greeting.
        if (hasEnrolled) {
            OverviewCard(
                credits = metrics.totalCredits,
                target = preferences.creditTarget,
                activeDays = metrics.activeDaysCount,
                gapMinutes = metrics.totalGapMinutes,
                courseCount = metrics.totalCourses,
                onOptimize = { onEvent(HomeEvent.Navigate(AppDestination.SCHEDULE)) },
                semesterStartEpochDay = preferences.semesterStartEpochDay,
                semesterWeeks = preferences.semesterWeeks,
                nowEpochDay = now.epochDay,
                onConfigureSemester = { onEvent(HomeEvent.Navigate(AppDestination.SETTINGS)) },
                modifier = Modifier.dashboardEntrance(1)
            )
        }

        if (!preferences.isTermActive) {
            InactiveTermCard(
                archivedRecordsAvailable = true,
                onStartNewTerm = { onEvent(HomeEvent.RequestStartNewTerm) },
                onOpenRecords = { onEvent(HomeEvent.OpenAcademicRecords) },
                modifier = Modifier.dashboardEntrance(1)
            )
        }

        // B. Primary hero: now and next, with a live countdown.
        if (hasEnrolled) {
            NowNextCard(
                todayIdx = now.appDayIdx,
                todayClasses = todaysClasses,
                state = nowNextState,
                nowMinutes = now.nowMinutes,
                onManageCourses = { onEvent(HomeEvent.Navigate(AppDestination.COURSES)) },
                modifier = Modifier.dashboardEntrance(2)
            )
        }

        // Today's attendance: only classes that belong to today (parity-aware
        // via todaysClasses). A class can be marked once it has started.
        if (todaysClasses.isNotEmpty()) {
            TodayAttendanceCard(
                classes = todaysClasses,
                recordsToday = attendanceRecords.filter { it.dateEpochDay == now.epochDay },
                nowMinutes = now.nowMinutes,
                onMark = { attendanceTarget = it },
                modifier = Modifier.dashboardEntrance(3)
            )
        }

        // Cumulative absences sit next to today's marking rows: recording and
        // reviewing live in the same context instead of being separated by the
        // timetable. Presence is never shown — only the number that can hurt.
        if (hasEnrolled) {
            AttendanceSummaryCard(
                enrolledSections = enrolledSections,
                statsByCourse = attendanceByCourse,
                absenceLimit = preferences.absenceLimit,
                attendanceOverview = attendanceOverview,
                onOpenAttendance = { onEvent(HomeEvent.OpenAttendance) },
                modifier = Modifier.dashboardEntrance(4)
            )
        }

        // D. Needs attention — rendered only when something is actionable.
        if (attentionItems.isNotEmpty()) {
            AttentionCard(
                items = attentionItems,
                onAction = { kind ->
                    when (kind) {
                        AttentionKind.CLASS_CONFLICT -> scrollToTimetable()
                        AttentionKind.EXAM_CONFLICT,
                        AttentionKind.EXAM_WARNING -> scrollToExams()
                        AttentionKind.MISSING_SEMESTER_START ->
                            onEvent(HomeEvent.Navigate(AppDestination.SETTINGS))
                    }
                },
                modifier = Modifier.dashboardEntrance(3)
            )
        }

        // E. Contextual next step: only when the semester setup is genuinely
        // unfinished (courses still unfinalized). Never duplicates the bottom
        // navigation destinations (Courses / Schedule Builder live there).
        if (hasEnrolled && enrolledSections.any { it.sessions.isEmpty() }) {
            ContextualSetupCard(
                onOpenCourses = { onEvent(HomeEvent.Navigate(AppDestination.COURSES)) },
                onOpenSchedule = { onEvent(HomeEvent.Navigate(AppDestination.SCHEDULE)) },
                modifier = Modifier.dashboardEntrance(5)
            )
        }

        // First-run guided sequence: import → pick courses → build. Each step
        // exists in the app; nothing here is decorative.
        if (!hasEnrolled && preferences.isTermActive) {
            GuidedEmptyState(
                onOpenSettings = { onEvent(HomeEvent.Navigate(AppDestination.SETTINGS)) },
                onOpenCourses = { onEvent(HomeEvent.Navigate(AppDestination.COURSES)) },
                modifier = Modifier.dashboardEntrance(5)
            )
        } else {
            // Exam Schedule Section (expandable, conflict-aware as before).
            val examList = enrolledSections.filter { it.section.examDate.isNotBlank() }
                .sortedBy { it.section.examDate }

            if (examList.isNotEmpty()) {
                val hasExamConflict = conflicts.any { it.type == ConflictType.EXAM_OVERLAP }

                AuroraCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .dashboardEntrance(6)
                        .bringIntoViewRequester(examSectionRequester),
                    tone = if (hasExamConflict) AuroraTone.Danger else AuroraTone.Glass,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showExamSchedule = !showExamSchedule },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "برنامه زمانی امتحانات پایان‌ترم",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.semantics { heading() }
                                )
                                Text(
                                    text = buildString {
                                        append("${JalaliDate.toFaDigits(examList.size)} آزمون ثبت شده")
                                        if (hasExamConflict) {
                                            append(" (همراه با تداخل آزمون!)")
                                        } else if (examWarnings.isNotEmpty()) {
                                            append(" (${JalaliDate.toFaDigits(examWarnings.size)} هشدار ساعت نامشخص)")
                                        }
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (hasExamConflict) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Icon(
                                if (showExamSchedule) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        AnimatedVisibility(
                            visible = showExamSchedule,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Column(
                                modifier = Modifier.padding(top = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                examList.forEach { sec ->
                                    Surface(
                                        shape = TermChinDesign.ControlShape,
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .semantics(mergeDescendants = true) {}
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = sec.course.name,
                                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "گروه ${JalaliDate.toFaDigits(sec.section.sectionCode)} • استاد: ${sec.section.instructor.ifBlank { "نامشخص" }}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }

                                            Spacer(modifier = Modifier.width(8.dp))

                                            Surface(
                                                shape = TermChinDesign.ChipShape,
                                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                    horizontalAlignment = Alignment.End
                                                ) {
                                                    Text(
                                                        text = sec.section.examDate,
                                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    if (sec.section.examStartTime.isNotBlank()) {
                                                        Text(
                                                            text = "${JalaliDate.toFaDigits(sec.section.examStartTime)} تا ${JalaliDate.toFaDigits(sec.section.examEndTime)}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // F. Weekly timetable preview: the real component, headed and
        // parity-labelled, shown only when there is a program to preview.
        if (hasEnrolled) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .dashboardEntrance(7),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // The section title now sits OUTSIDE the card (the component's
                // own in-card title is off via showHeader = false), so the
                // section is named only once instead of twice.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "تقویم برنامه هفتگی",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .weight(1f)
                            .semantics { heading() }
                    )
                    // Export lives as quiet circle buttons right beside the
                    // timetable they act on, never as a separate card.
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        IconButton(
                            onClick = { TimetableExporter.copyToClipboard(context, enrolledSections) },
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("home_export_copy_button")
                        ) {
                            Icon(
                                Icons.Default.ContentCopy,
                                contentDescription = "کپی متن برنامه",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        IconButton(
                            onClick = { TimetableExporter.shareSchedule(context, enrolledSections) },
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("home_export_share_button")
                        ) {
                            Icon(
                                Icons.Default.Share,
                                contentDescription = "اشتراک‌گذاری برنامه",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewRequester(weeklyTimetableRequester)
                        .testTag("home_weekly_timetable_section")
                ) {
                    WeeklyTimetable(
                        sections = enrolledSections,
                        initialDay = now.appDayIdx,
                        highlightedDay = now.appDayIdx,
                        todayEpochDay = now.epochDay,
                        showThursday = preferences.showThursday,
                        density = preferences.timetableDensity,
                        currentParity = weekInfo?.parity,
                        showHeader = false,
                        onOpenAttendance = { item -> attendanceTimetableTarget = item },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Documents are useful context, but never outrank today's class,
        // planning warnings, or the timetable itself.
        if (hasEnrolled && visibleDocumentCount > 0) {
            SecondaryDocumentsLine(
                count = visibleDocumentCount,
                onOpen = { onEvent(HomeEvent.Navigate(AppDestination.DOCUMENTS)) },
                modifier = Modifier.dashboardEntrance(8)
            )
        }

        PassedCoursesShortcutCard(
            courseCount = passedCourses.size,
            totalCredits = passedCourses.sumOf { it.credits },
            onOpen = { onEvent(HomeEvent.OpenPassedCourses) },
            modifier = Modifier.dashboardEntrance(9)
        )


        Spacer(modifier = Modifier.height(12.dp))
    }

    // Attendance sheet for today's class rows.
    attendanceTarget?.let { target ->
        val section = target.section
        val session = target.session
        val occurrence = now.epochDay
        val existing = attendanceRecords.firstOrNull {
            it.sectionId == section.section.id &&
                it.dateEpochDay == occurrence &&
                it.startTime == session.startTime
        }
        val started = now.nowMinutes >= session.startMinutes
        val override = attendanceOverrides.firstOrNull {
            it.sectionId == section.section.id &&
                it.dateEpochDay == occurrence &&
                it.startTime == session.startTime
        }
        val isCancelled = override?.isCancelled == true
        AttendanceSheet(
            section = section,
            session = session,
            occurrenceEpochDay = occurrence,
            existing = existing,
            sectionHistory = attendanceRecords
                .filter { it.sectionId == section.section.id }
                .sortedByDescending { it.dateEpochDay },
            canRecord = started,
            blockedReason = if (!started) {
                "کلاس هنوز شروع نشده است؛ پس از شروع می‌توانید حضور را ثبت کنید."
            } else null,
            onDismiss = { attendanceTarget = null },
            onSave = { epochDay, status, note ->
                onEvent(
                    HomeEvent.MarkAttendance(
                        sectionId = section.section.id,
                        dateEpochDay = epochDay,
                        startTime = session.startTime,
                        endTime = session.endTime,
                        status = status,
                        note = note
                    )
                )
                attendanceTarget = null
            },
            onClear = {
                onEvent(
                    HomeEvent.ClearAttendance(
                        sectionId = section.section.id,
                        dateEpochDay = occurrence,
                        startTime = session.startTime
                    )
                )
                attendanceTarget = null
            },
            onDeleteHistory = { onEvent(HomeEvent.DeleteAttendance(it)) },
            isCancelled = isCancelled,
            canManageSession = true,
            onSetCancelled = { cancelled ->
                onEvent(
                    HomeEvent.SetSessionCancelled(
                        sectionId = section.section.id,
                        dateEpochDay = occurrence,
                        startTime = session.startTime,
                        endTime = session.endTime,
                        cancelled = cancelled
                    )
                )
                attendanceTarget = null
            },
            sessionNote = override?.note.orEmpty(),
        )
    }

    // Attendance sheet opened from the weekly timetable detail dialog. The
    // occurrence is resolved inside the current week only: past days can be
    // marked, future days show a reason instead of writing a record.
    attendanceTimetableTarget?.let { item ->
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
            onDismiss = { attendanceTimetableTarget = null },
            onSave = { epochDay, status, note ->
                onEvent(
                    HomeEvent.MarkAttendance(
                        sectionId = section.section.id,
                        dateEpochDay = epochDay,
                        startTime = session.startTime,
                        endTime = session.endTime,
                        status = status,
                        note = note
                    )
                )
                attendanceTimetableTarget = null
            },
            onClear = {
                onEvent(
                    HomeEvent.ClearAttendance(
                        sectionId = section.section.id,
                        dateEpochDay = occurrence,
                        startTime = session.startTime
                    )
                )
                attendanceTimetableTarget = null
            },
            onDeleteHistory = { onEvent(HomeEvent.DeleteAttendance(it)) },
            isCancelled = override?.isCancelled == true,
            canManageSession = occurs,
            onSetCancelled = if (occurs) {
                { cancelled ->
                    onEvent(
                        HomeEvent.SetSessionCancelled(
                            sectionId = section.section.id,
                            dateEpochDay = occurrence,
                            startTime = session.startTime,
                            endTime = session.endTime,
                            cancelled = cancelled
                        )
                    )
                    attendanceTimetableTarget = null
                }
            } else null,
            sessionNote = override?.note.orEmpty(),
        )
    }

    if (showEndTermConfirm) {
        EndTermConfirmDialog(
            courseCount = currentTermCourseCount,
            onDismiss = { showEndTermConfirm = false },
            onConfirm = {
                showEndTermConfirm = false
                onEvent(HomeEvent.OpenEndTerm)
            }
        )
    }
}

/**
 * Today's classes as attendance rows. Only classes whose start time has
 * passed are actionable; earlier records show their saved status instead.
 */
@Composable
private fun TodayAttendanceCard(
    classes: List<ScheduleEngine.UpcomingSession>,
    recordsToday: List<AttendanceRecord>,
    nowMinutes: Int,
    onMark: (ScheduleEngine.UpcomingSession) -> Unit,
    modifier: Modifier = Modifier
) {
    val byKey = remember(recordsToday) {
        recordsToday.associateBy { "${it.sectionId}|${it.startTime}" }
    }
    val scheme = MaterialTheme.colorScheme
    AuroraCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_today_attendance"),
        tone = AuroraTone.Glass,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(18.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "حضور امروز",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = scheme.onSurface,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = "برای ثبت وضعیت، روی هر کلاس بزنید",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            classes.forEachIndexed { index, item ->
                val record = byKey["${item.section.section.id}|${item.session.startTime}"]
                val started = nowMinutes >= item.session.startMinutes
                if (index > 0) {
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))
                }
                val badgeBg = when {
                    record?.status == AttendanceStatus.ABSENT -> scheme.errorContainer
                    record != null -> scheme.primaryContainer
                    else -> scheme.surfaceVariant
                }
                val badgeTint = when {
                    record?.status == AttendanceStatus.ABSENT -> scheme.error
                    record != null -> scheme.primary
                    else -> scheme.onSurfaceVariant
                }
                val actionText = when {
                    record != null -> record.status.titleFa
                    !started -> "شروع نشده"
                    else -> "ثبت حضور"
                }
                val actionBg = when {
                    record?.status == AttendanceStatus.ABSENT -> scheme.errorContainer
                    record != null -> scheme.primaryContainer
                    !started -> scheme.surfaceVariant
                    else -> scheme.primary
                }
                val actionFg = when {
                    record?.status == AttendanceStatus.ABSENT -> scheme.error
                    record != null -> scheme.primary
                    !started -> scheme.onSurfaceVariant
                    else -> scheme.onPrimary
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(TermChinDesign.ControlShape)
                        .clickable(enabled = started) { onMark(item) }
                        .padding(vertical = 8.dp, horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(badgeBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            when {
                                record?.status == AttendanceStatus.ABSENT -> Icons.Default.WarningAmber
                                record != null -> Icons.Default.Check
                                else -> Icons.Default.Schedule
                            },
                            contentDescription = null,
                            tint = badgeTint,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.section.courseName,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${JalaliDate.toFaDigits(item.session.startTime)} تا ${JalaliDate.toFaDigits(item.session.endTime)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(TermChinDesign.PillShape)
                            .background(actionBg)
                            .padding(horizontal = 11.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = actionText,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = actionFg,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/** Compact entry point to the academic record, always available. */
@Composable
private fun PassedCoursesShortcutCard(
    courseCount: Int,
    totalCredits: Int,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    AuroraCard(
        modifier = modifier
            .fillMaxWidth()
            .clip(TermChinDesign.CardShape)
            .clickable(onClick = onOpen)
            .testTag("home_passed_courses"),
        tone = AuroraTone.Quiet,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(scheme.surface),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.School,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(modifier = Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "دروس پاس‌شده",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = scheme.onSurface
                )
                Text(
                    text = if (courseCount == 0) {
                        "سابقهٔ دروس گذرانده‌شده را ثبت کنید"
                    } else {
                        "${JalaliDate.toFaDigits(courseCount)} درس • ${JalaliDate.toFaDigits(totalCredits)} واحد"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant
                )
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(scheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "باز کردن دروس پاس‌شده",
                    tint = scheme.onPrimary,
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}

/**
 * Shown only while no term is active. It states the fact plainly and offers
 * exactly the two useful next steps: open the new term, or read the archive.
 */
@Composable
private fun InactiveTermCard(
    archivedRecordsAvailable: Boolean,
    onStartNewTerm: () -> Unit,
    onOpenRecords: () -> Unit,
    modifier: Modifier = Modifier
) {
    AuroraCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_inactive_term"),
        tone = AuroraTone.Accent,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Flag,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Spacer(modifier = Modifier.width(11.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ترم فعالی ندارید",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "ترم قبلی آرشیو شده و اطلاعاتش در سوابق تحصیلی محفوظ است.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onStartNewTerm,
                    modifier = Modifier
                        .weight(1f)
                        .height(TermChinDesign.PrimaryButtonHeight)
                        .testTag("home_start_new_term_button"),
                    shape = TermChinDesign.ControlShape
                ) {
                    Icon(
                        Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(TermChinDesign.IconSm)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("شروع ترم جدید", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                if (archivedRecordsAvailable) {
                    OutlinedButton(
                        onClick = onOpenRecords,
                        modifier = Modifier
                            .weight(1f)
                            .height(TermChinDesign.PrimaryButtonHeight),
                        shape = TermChinDesign.ControlShape
                    ) { Text("سوابق تحصیلی", fontSize = 13.sp) }
                }
            }
        }
    }
}

/**
 * Staggered entrance for the dashboard blocks: each section fades in and
 * lifts a few pixels, offset by [index], so Home assembles itself instead of
 * snapping into place.
 *
 * The stagger is capped hard (max 150 ms, 220 ms of motion): a long cascade
 * hides real content behind animation and makes the first tap feel slow.
 * Previews and screenshot tests render the settled state, and the transform
 * only ever touches alpha/translation — layout and semantics stay put.
 */
@Composable
private fun Modifier.dashboardEntrance(index: Int): Modifier {
    if (LocalInspectionMode.current) return this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        val delayMs = minOf(index * 30L, 150L)
        if (delayMs > 0) delay(delayMs)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
        )
    }
    return this.graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * 16.dp.toPx()
    }
}

/**
 * A. Personal context and time facts in a single block: the greeting, the
 * Jalali date and the academic week all answer "where am I right now", so
 * they share one card instead of stacking two near-identical surfaces.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DashboardHeader(
    studentName: String,
    semesterName: String,
    major: String,
    credits: Int,
    creditTarget: Int,
    weekInfo: ScheduleEngine.AcademicWeek?,
    now: DashboardNow,
    isTermActive: Boolean = true,
    hasCurrentTermCourses: Boolean = false,
    onEndTerm: () -> Unit = {},
    onAcademicRecords: () -> Unit = {},
    onStartNewTerm: () -> Unit = {},
    unreadNotifications: Int = 0,
    onOpenNotifications: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showTermMenu by remember { mutableStateOf(false) }
    val todayJalali = remember(now.epochDay) { JalaliDate.fromEpochDay(now.epochDay) }
    val dateLabel = buildString {
        append(ClassSession.getDayName(now.appDayIdx))
        if (todayJalali != null) {
            append(" ")
            append(JalaliDate.toFaDigits(todayJalali.day))
            append(" ")
            append(JalaliDate.monthNameFa(todayJalali.month))
        }
    }
    val weekLabel = if (weekInfo != null) {
        "هفته ${JalaliDate.toFaDigits(weekInfo.number)}، ${weekInfo.parity.titleFa}"
    } else {
        "هفته نامشخص"
    }
    val metaLine = buildString {
        append(semesterName)
        if (major.isNotBlank()) {
            append(" • ")
            append(major)
        }
    }
    val creditsLabel = if (creditTarget > 0) {
        "${JalaliDate.toFaDigits(credits)} از ${JalaliDate.toFaDigits(creditTarget)} واحد"
    } else {
        "${JalaliDate.toFaDigits(credits)} واحد"
    }
    // Lumen masthead: set directly on the ambient canvas, never inside a
    // coloured slab. The date rides a soft primary capsule, the greeting
    // carries the page in ExtraBold ink, and the menu is a quiet glass circle.
    val scheme = MaterialTheme.colorScheme
    val primary = scheme.primary
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_header_card"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(TermChinDesign.PillShape)
                        .background(scheme.primaryContainer)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Event,
                        contentDescription = null,
                        tint = primary,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = dateLabel,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = scheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = greetingFa(now.nowMinutes, studentName),
                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = scheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() }
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = metaLine,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
            Box {
                IconButton(
                    onClick = onOpenNotifications,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(scheme.surface)
                        .border(
                            1.dp,
                            scheme.outlineVariant.copy(alpha = 0.8f),
                            CircleShape
                        )
                        .testTag("home_notifications_button")
                ) {
                    Icon(
                        Icons.Default.Notifications,
                        contentDescription = "اعلان‌ها",
                        tint = scheme.onSurfaceVariant
                    )
                }
                if (unreadNotifications > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(17.dp)
                            .clip(CircleShape)
                            .background(scheme.error)
                            .testTag("home_notifications_badge"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (unreadNotifications > 99) "۹۹+" else
                                JalaliDate.toFaDigits(unreadNotifications),
                            color = scheme.onError,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
            Box {
                IconButton(
                    onClick = { showTermMenu = true },
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(scheme.surface)
                        .border(
                            1.dp,
                            scheme.outlineVariant.copy(alpha = 0.8f),
                            CircleShape
                        )
                        .testTag("home_term_menu_button")
                ) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = "مدیریت ترم",
                        tint = scheme.onSurfaceVariant
                    )
                }
                DropdownMenu(
                    expanded = showTermMenu,
                    onDismissRequest = { showTermMenu = false }
                ) {
                    if (isTermActive) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (hasCurrentTermCourses) "ثبت پایان ترم"
                                    else "ثبت پایان ترم (بدون درس)"
                                )
                            },
                            leadingIcon = { Icon(Icons.Default.Flag, contentDescription = null) },
                            enabled = hasCurrentTermCourses,
                            onClick = {
                                showTermMenu = false
                                onEndTerm()
                            }
                        )
                    } else {
                        DropdownMenuItem(
                            text = { Text("شروع ترم جدید") },
                            leadingIcon = { Icon(Icons.Default.PlayArrow, contentDescription = null) },
                            onClick = {
                                showTermMenu = false
                                onStartNewTerm()
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("سوابق تحصیلی") },
                        leadingIcon = { Icon(Icons.Default.History, contentDescription = null) },
                        onClick = {
                            showTermMenu = false
                            onAcademicRecords()
                        }
                    )
                }
            }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // The two time facts that qualify the greeting: academic week (only
        // while a term runs — an archived week would be stale) and the credit
        // load. The label sits beside the chip, aligned to the rail below.
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("home_header_date_row"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (isTermActive) {
                HeaderChip(
                    text = weekLabel,
                    icon = Icons.Default.Event,
                    emphasized = true
                )
            }
            HeaderChip(
                text = creditsLabel,
                icon = Icons.Default.School
            )
        }
    }
}

/** Quiet glass capsule chip on the canvas masthead. */
@Composable
private fun HeaderChip(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    emphasized: Boolean = false
) {
    val scheme = MaterialTheme.colorScheme
    val container = if (emphasized) scheme.primaryContainer else scheme.surface
    val ink = if (emphasized) scheme.onPrimaryContainer else scheme.onSurface
    Row(
        modifier = Modifier
            .clip(TermChinDesign.PillShape)
            .background(container)
            .then(
                if (emphasized) Modifier else Modifier.border(
                    1.dp,
                    scheme.outlineVariant.copy(alpha = 0.8f),
                    TermChinDesign.PillShape
                )
            )
            .padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                tint = scheme.primary,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * First-run guided sequence. Every step maps to a real destination; the third
 * step is guidance text (no dead button) until courses exist.
 */
@Composable
internal fun GuidedEmptyState(
    onOpenSettings: () -> Unit,
    onOpenCourses: () -> Unit,
    modifier: Modifier = Modifier
) {
    AuroraCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_empty_state"),
        tone = AuroraTone.Glass,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.School,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(27.dp)
                )
            }

            Text(
                text = "برنامه کلاسی شما خالی است",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() }
            )

            GuidedStepRow(
                number = "۱",
                title = "ورود اطلاعات درسی",
                subtitle = "فایل پرتال، JSON یا CSV را وارد کنید",
                actionLabel = "تنظیمات و ورود داده",
                onAction = onOpenSettings
            )
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            )
            GuidedStepRow(
                number = "۲",
                title = "انتخاب درس‌ها",
                subtitle = "درس‌ها را به برنامه اضافه کنید",
                actionLabel = "مدیریت درس‌ها",
                onAction = onOpenCourses
            )
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            )
            GuidedStepRow(
                number = "۳",
                title = "ساخت برنامه هوشمند",
                subtitle = "بعد از انتخاب درس، برنامه هفتگی‌تان را می‌سازید",
                actionLabel = null,
                onAction = null
            )
        }
    }
}

@Composable
private fun GuidedStepRow(
    number: String,
    title: String,
    subtitle: String,
    actionLabel: String?,
    onAction: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(30.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = number,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = onAction,
                    shape = TermChinDesign.ControlShape,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        horizontal = 14.dp,
                        vertical = 6.dp
                    ),
                    modifier = Modifier.height(TermChinDesign.MinTouchHeight)
                ) {
                    Text(actionLabel, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
        }
    }
}

/**
 * Contextual next step shown only while the semester setup is unfinished
 * (enrolled courses exist but none is finalized yet). Points at the two real
 * destinations that finish the job — Courses and Schedule Builder — without
 * duplicating the bottom navigation as a permanent shortcut row.
 */
@Composable
internal fun ContextualSetupCard(
    onOpenCourses: () -> Unit,
    onOpenSchedule: () -> Unit,
    modifier: Modifier = Modifier
) {
    AuroraCard(
        modifier = modifier.fillMaxWidth(),
        tone = AuroraTone.Accent,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "\u0627\u062a\u0645\u0627\u0645 \u062a\u0646\u0638\u06cc\u0645\u0627\u062a \u0646\u06cc\u0645\u200c\u0633\u0627\u0644",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 2
                )
                Text(
                    text = "\u062f\u0631\u0633\u200c\u0647\u0627 \u0627\u0646\u062a\u062e\u0627\u0628 \u0648 \u0628\u0631\u0646\u0627\u0645\u0647 \u0631\u0627 \u0646\u0647\u0627\u06cc\u06cc \u06a9\u0646\u06cc\u062f",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                    maxLines = 2
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onOpenCourses,
                    shape = TermChinDesign.ControlShape,
                    modifier = Modifier.height(TermChinDesign.MinTouchHeight)
                ) {
                    Text("\u062f\u0631\u0648\u0633", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onOpenSchedule,
                    shape = TermChinDesign.ControlShape,
                    modifier = Modifier.height(TermChinDesign.MinTouchHeight)
                ) {
                    Text("\u0628\u0631\u0646\u0627\u0645\u0647\u200c\u0633\u0627\u0632", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
        }
    }
}

/**
 * Quiet one-line documents summary. The Documents destination owns browsing;
 * Home only notes the real count with a single text action.
 */
@Composable
internal fun SecondaryDocumentsLine(
    count: Int,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    AuroraCard(
        modifier = modifier.fillMaxWidth(),
        tone = AuroraTone.Quiet,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            horizontal = 12.dp,
            vertical = 4.dp,
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    Icons.Default.Description,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(TermChinDesign.IconSm)
                )
                Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = JalaliDate.toFaDigits(count) + " \u062c\u0632\u0648\u0647 \u062b\u0628\u062a \u0634\u062f\u0647",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        TextButton(onClick = onOpen) {
            Text("\u0645\u0634\u0627\u0647\u062f\u0647 \u062c\u0632\u0648\u0627\u062a", style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
    }
}


