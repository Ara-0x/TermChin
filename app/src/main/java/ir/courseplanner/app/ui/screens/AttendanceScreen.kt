package ir.courseplanner.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.courseplanner.app.data.model.AttendanceRecord
import ir.courseplanner.app.data.model.AttendanceSessionState
import ir.courseplanner.app.data.model.AttendanceStatus
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.engine.AttendanceAnalytics
import ir.courseplanner.app.engine.AttendanceEngine
import ir.courseplanner.app.engine.AttendanceLimitState
import ir.courseplanner.app.engine.AttendanceOverview
import ir.courseplanner.app.engine.AttendanceSimulation
import ir.courseplanner.app.engine.AttendanceWeekPoint
import ir.courseplanner.app.engine.CourseAttendanceSummary
import ir.courseplanner.app.engine.AttendanceSession
import ir.courseplanner.app.ui.AppDestination
import ir.courseplanner.app.ui.CoursePlannerViewModel
import ir.courseplanner.app.ui.components.AttendanceSheet
import ir.courseplanner.app.ui.components.formatEpochDayFa
import ir.courseplanner.app.ui.components.formatTimestampFa
import ir.courseplanner.app.ui.components.sessionStateColor
import ir.courseplanner.app.ui.presentation.attendance.AttendanceEvent
import ir.courseplanner.app.ui.presentation.attendance.AttendanceUiState
import ir.courseplanner.app.ui.theme.AuroraCard
import ir.courseplanner.app.ui.theme.AuroraOnPrism
import ir.courseplanner.app.ui.theme.AuroraSurface
import ir.courseplanner.app.ui.theme.AuroraTone
import ir.courseplanner.app.ui.theme.CourseColorListDark
import ir.courseplanner.app.ui.theme.CourseColorListLight
import ir.courseplanner.app.ui.theme.TermChinDesign
import ir.courseplanner.app.ui.theme.isDarkTheme
import ir.courseplanner.app.util.JalaliDate
import kotlin.math.roundToInt

/**
 * Hybrid Attendance Management System.
 *
 * Sessions are derived from the weekly timetable (16-week semester window),
 * separate from attendance records. Unrecorded past sessions stay
 * «ثبت‌نشده» and are never treated as absences. Every past session can be
 * opened and recorded/edited retroactively; cancellations are session states.
 */
@Composable
fun AttendanceScreen(
    viewModel: CoursePlannerViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.attendanceUiState.collectAsStateWithLifecycle()
    AttendanceContent(
        state = state,
        onEvent = viewModel::onAttendanceEvent,
        modifier = modifier,
    )
}

@Composable
internal fun AttendanceContent(
    state: AttendanceUiState,
    onEvent: (AttendanceEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val overview = remember(
        state.enrolledSections,
        state.attendanceRecords,
        state.sessionOverrides,
        state.policyOverrides,
        state.preferences,
        state.todayEpochDay,
        state.nowMinutes,
    ) {
        AttendanceEngine.buildOverview(
            sections = state.enrolledSections,
            records = state.attendanceRecords,
            overrides = state.sessionOverrides,
            policyEntities = state.policyOverrides,
            preferences = state.preferences,
            todayEpochDay = state.todayEpochDay,
            nowMinutes = state.nowMinutes,
        )
    }
    var selectedCourseId by rememberSaveable { mutableStateOf<Long?>(null) }
    var sheetSession by remember { mutableStateOf<AttendanceSession?>(null) }
    var policyCourse by remember { mutableStateOf<CourseAttendanceSummary?>(null) }

    val sectionById = remember(state.enrolledSections) {
        state.enrolledSections.associateBy { it.section.id }
    }

    if (!state.hasLoaded) {
        LazyColumn(
            modifier = modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
                .testTag("attendance_screen")
        ) {
            item {
                TermPageHeader(
                    title = "حضور و غیاب",
                    subtitle = "در حال بارگذاری جلسه‌ها…",
                    onBack = { onEvent(AttendanceEvent.Navigate(AppDestination.HOME)) },
                    backDescription = "بازگشت به خانه"
                )
            }
            item {
                AuroraCard(modifier = Modifier.fillMaxWidth().testTag("attendance_loading")) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                        Text(
                            text = "در حال آماده‌سازی جلسه‌های ترم…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        return
    }

    val selectedCourse = selectedCourseId?.let { id -> overview.courses.firstOrNull { it.courseId == id } }

    Box(modifier = modifier.fillMaxSize()) {
        if (selectedCourse != null) {
            CourseDetailContent(
                course = selectedCourse,
                overview = overview,
                state = state,
                onBack = { selectedCourseId = null },
                onOpenSession = { sheetSession = it },
                onEditPolicy = { policyCourse = selectedCourse },
                onNavigate = onEvent,
            )
        } else {
            DashboardContent(
                state = state,
                overview = overview,
                onEvent = onEvent,
                onOpenCourse = { selectedCourseId = it.courseId },
                onOpenSession = { sheetSession = it },
            )
        }

        // One sheet instance shared by dashboard + course detail.
        sheetSession?.let { session ->
            val section = sectionById[session.sectionId]
            if (section != null) {
                val existing = state.attendanceRecords.firstOrNull {
                    it.sectionId == session.sectionId &&
                        it.dateEpochDay == session.dateEpochDay &&
                        it.startTime == session.startTime
                }
                val classSession = ClassSession(
                    id = 0L,
                    sectionId = session.sectionId,
                    dayOfWeek = session.dayOfWeek,
                    startTime = session.startTime,
                    endTime = session.endTime,
                )
                val isCancelled = session.state == AttendanceSessionState.CANCELLED
                AttendanceSheet(
                    section = section,
                    session = classSession,
                    occurrenceEpochDay = session.dateEpochDay,
                    existing = existing,
                    sectionHistory = state.attendanceRecords
                        .filter { it.sectionId == session.sectionId }
                        .sortedByDescending { it.dateEpochDay },
                    canRecord = session.isHeld && !isCancelled,
                    blockedReason = if (!session.isHeld) {
                        "این جلسه هنوز برگزار نشده است؛ پس از شروع کلاس می‌توانید وضعیت را ثبت کنید."
                    } else null,
                    onDismiss = { sheetSession = null },
                    onSave = { epochDay, status, note ->
                        onEvent(
                            AttendanceEvent.MarkAttendance(
                                sectionId = session.sectionId,
                                dateEpochDay = epochDay,
                                startTime = session.startTime,
                                endTime = session.endTime,
                                status = status,
                                note = note,
                            )
                        )
                        sheetSession = null
                    },
                    onClear = {
                        onEvent(
                            AttendanceEvent.ClearAttendance(
                                sectionId = session.sectionId,
                                dateEpochDay = session.dateEpochDay,
                                startTime = session.startTime,
                            )
                        )
                        sheetSession = null
                    },
                    onDeleteHistory = { id ->
                        onEvent(AttendanceEvent.DeleteAttendance(id))
                        if (id == existing?.id) sheetSession = null
                    },
                    isCancelled = isCancelled,
                    canManageSession = true,
                    onSetCancelled = { cancelled ->
                        onEvent(
                            AttendanceEvent.SetSessionCancelled(
                                sectionId = session.sectionId,
                                dateEpochDay = session.dateEpochDay,
                                startTime = session.startTime,
                                endTime = session.endTime,
                                cancelled = cancelled,
                            )
                        )
                        sheetSession = null
                    },
                    recordCreatedAt = session.recordCreatedAt,
                    recordUpdatedAt = session.recordUpdatedAt,
                    sessionNote = session.sessionNote,
                )
            }
        }
    }

    policyCourse?.let { course ->
        PolicyEditorSheet(
            course = course,
            globalLimit = state.preferences.absenceLimit,
            onDismiss = { policyCourse = null },
            onSave = { limit, late, excused, inherit ->
                onEvent(
                    if (inherit) {
                        AttendanceEvent.SetCoursePolicy(course.courseId, null, null, null)
                    } else {
                        AttendanceEvent.SetCoursePolicy(
                            courseId = course.courseId,
                            absenceLimit = limit,
                            lateCountsAsPresent = late,
                            excusedCountsAsAbsence = excused,
                        )
                    }
                )
                policyCourse = null
            },
        )
    }
}

// ---------------------------------------------------------------------------
// Dashboard
// ---------------------------------------------------------------------------

@Composable
private fun DashboardContent(
    state: AttendanceUiState,
    overview: AttendanceOverview,
    onEvent: (AttendanceEvent) -> Unit,
    onOpenCourse: (CourseAttendanceSummary) -> Unit,
    onOpenSession: (AttendanceSession) -> Unit,
) {
    val analytics = remember(
        overview.sessions,
        overview.courses,
        state.preferences.semesterStartEpochDay,
    ) {
        AttendanceEngine.analytics(overview, state.preferences.semesterStartEpochDay)
    }
    var analyticsExpanded by rememberSaveable { mutableStateOf(false) }
    val courseColorByCourse = rememberCourseColors(overview.courses)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("attendance_screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item {
            TermPageHeader(
                title = "حضور و غیاب",
                subtitle = "جلسه‌های ترم از برنامهٔ هفتگی ساخته می‌شوند؛ فقط وضعیت‌هایی که ثبت می‌کنی در آمار می‌آیند.",
                onBack = { onEvent(AttendanceEvent.Navigate(AppDestination.HOME)) },
                backDescription = "بازگشت به خانه",
            )
        }

        if (state.preferences.semesterStartEpochDay == null) {
            item {
                SetupSemesterBanner(onOpenSettings = { onEvent(AttendanceEvent.Navigate(AppDestination.SETTINGS)) })
            }
        }

        if (state.enrolledSections.isEmpty()) {
            item { EmptyAttendanceCard(onOpenCourses = { onEvent(AttendanceEvent.Navigate(AppDestination.COURSES)) }) }
            return@LazyColumn
        }

        item {
            AttendanceHeroCard(overview = overview)
        }

        if (overview.reminders.isNotEmpty()) {
            item { RemindersCard(overview = overview) }
        }

        item {
            QuickTodayCard(
                overview = overview,
                courses = overview.courses,
                courseColorByCourse = courseColorByCourse,
                onEvent = onEvent,
                onOpenSession = onOpenSession,
            )
        }

        item {
            PendingSessionsCard(
                overview = overview,
                courseColorByCourse = courseColorByCourse,
                onOpenSession = onOpenSession,
            )
        }

        item {
            DistributionCard(analytics = analytics, overview = overview)
        }

        item {
            SectionHeading(
                title = "دروس",
                subtitle = "برای دیدن تاریخچه، تقویم ماهانه و تنظیم حد غیبت روی درس بزن.",
            )
        }

        items(overview.courses, key = { it.courseId }) { course ->
            CourseAttendanceCard(
                course = course,
                color = courseColorByCourse[course.courseId] ?: MaterialTheme.colorScheme.primary,
                onClick = { onOpenCourse(course) },
            )
        }

        item {
            SimulatorCard(courses = overview.courses, courseColorByCourse = courseColorByCourse)
        }

        item {
            AnalyticsCard(
                analytics = analytics,
                courseColorByCourse = courseColorByCourse,
                expanded = analyticsExpanded,
                onToggle = { analyticsExpanded = !analyticsExpanded },
            )
        }

        item {
            PolicyHintCard(globalLimit = state.preferences.absenceLimit)
        }

        item {
            Text(
                text = "جلسه‌های «ثبت‌نشده» و «لغوشده» در درصد حضور و آمار غیبت حساب نمی‌شوند؛ " +
                    "جلسه‌های آینده نیز تا برگزاری در آمار نمی‌آیند.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun rememberCourseColors(courses: List<CourseAttendanceSummary>): Map<Long, Color> {
    val isDark = isDarkTheme()
    val palette = if (isDark) CourseColorListDark else CourseColorListLight
    return remember(courses.map { it.courseId }, isDark) {
        courses.mapIndexed { index, course ->
            course.courseId to palette[index % palette.size]
        }.toMap()
    }
}

@Composable
private fun SetupSemesterBanner(onOpenSettings: () -> Unit) {
    AuroraSurface(
        shape = TermChinDesign.CardShape,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                Icons.Default.CalendarMonth,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "تاریخ شروع ترم را در تنظیمات ثبت کن",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = "تا وقتی شروع ترم مشخص نباشد، جلسه‌های خودکار ساخته نمی‌شوند و فقط ثبت‌های قبلی دیده می‌شوند.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                )
            }
            TextButton(onClick = onOpenSettings) {
                Text("تنظیمات", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun AttendanceHeroCard(overview: AttendanceOverview) {
    val ink = AuroraOnPrism
    val stats = overview.overallStats
    val percent = overview.overallPercent
    AuroraCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("attendance_overview_card"),
        shape = TermChinDesign.CardShape,
        tone = AuroraTone.Prism,
        contentPadding = PaddingValues(18.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "درصد حضور کلی",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = ink
                    )
                    Text(
                        text = if (percent == null) {
                            "هنوز جلسه‌ای ثبت نشده است"
                        } else {
                            "از ${JalaliDate.toFaDigits(stats.recorded)} جلسهٔ ثبت‌شده"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = ink.copy(alpha = 0.8f),
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
                PercentRing(percent = percent, ringColor = Color(0xFF5EEAD4), trackColor = Color.White.copy(alpha = 0.2f))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HeroStatChip("کلاس برگزارشده", stats.held, Modifier.weight(1f))
                HeroStatChip("ثبت‌نشده", stats.unrecorded, Modifier.weight(1f))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HeroStatChip("حاضر", stats.present, Modifier.weight(1f))
                HeroStatChip("غایب", stats.absent, Modifier.weight(1f))
                HeroStatChip("تأخیر", stats.late, Modifier.weight(1f))
                HeroStatChip("موجه", stats.excused, Modifier.weight(1f))
            }
            if (stats.unrecorded > 0) {
                Text(
                    text = "⚠ ${JalaliDate.toFaDigits(stats.unrecorded)} جلسهٔ گذشته هنوز ثبت نشده؛ " +
                        "این جلسه‌ها غایب محسوب نمی‌شوند.",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = ink.copy(alpha = 0.92f),
                    modifier = Modifier
                        .clip(TermChinDesign.PillShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }
    }
}

@Composable
private fun PercentRing(
    percent: Double?,
    ringColor: Color,
    trackColor: Color,
    size: Int = 96,
) {
    Box(
        modifier = Modifier.size(size.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size.dp)) {
            val strokeWidth = size * 0.1f
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f),
                size = Size(this.size.width - strokeWidth, this.size.height - strokeWidth),
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            if (percent != null && percent > 0.0) {
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = (percent / 100.0 * 360.0).toFloat().coerceIn(0f, 360f),
                    useCenter = false,
                    topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f),
                    size = Size(this.size.width - strokeWidth, this.size.height - strokeWidth),
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
            }
        }
        Text(
            text = formatPercentFa(percent),
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.ExtraBold,
                fontSize = 19.sp
            ),
            color = AuroraOnPrism,
            modifier = Modifier.testTag("attendance_overall_percent")
        )
    }
}

@Composable
private fun HeroStatChip(label: String, value: Int, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(TermChinDesign.RowShape)
            .background(Color.White.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = JalaliDate.toFaDigits(value),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
            color = AuroraOnPrism
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = AuroraOnPrism.copy(alpha = 0.85f),
            maxLines = 1
        )
    }
}

@Composable
private fun RemindersCard(overview: AttendanceOverview) {
    AuroraCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("attendance_reminders_card"),
        shape = TermChinDesign.CardShape,
        tone = AuroraTone.Glass,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    Icons.Default.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(17.dp)
                )
                Text(
                    text = "یادآوری‌ها",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            overview.reminders.forEach { reminder ->
                val accent = when (reminder.kind) {
                    ir.courseplanner.app.engine.AttendanceReminderKind.UNRECORDED_PAST ->
                        MaterialTheme.colorScheme.onSurfaceVariant
                    ir.courseplanner.app.engine.AttendanceReminderKind.LIMIT_APPROACHING ->
                        MaterialTheme.colorScheme.tertiary
                    else -> MaterialTheme.colorScheme.error
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(TermChinDesign.RowShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = reminder.titleFa,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = accent
                    )
                    Text(
                        text = reminder.bodyFa,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickTodayCard(
    overview: AttendanceOverview,
    courses: List<CourseAttendanceSummary>,
    courseColorByCourse: Map<Long, Color>,
    onEvent: (AttendanceEvent) -> Unit,
    onOpenSession: (AttendanceSession) -> Unit,
) {
    val today = overview.todaySessions
    AuroraCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("attendance_today_card"),
        shape = TermChinDesign.CardShape,
        tone = AuroraTone.Glass,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.EventAvailable,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "اقدام سریع امروز",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = JalaliDate.toFaDigits(today.size) + " جلسه",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (overview.window == null) {
                Text(
                    text = "برای دیدن کلاس‌های امروز، ابتدا تاریخ شروع ترم را در تنظیمات ثبت کن.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (today.isEmpty()) {
                Text(
                    text = "امروز کلاسی در برنامه نیست.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                today.forEach { session ->
                    TodaySessionRow(
                        session = session,
                        color = courseColorByCourse[session.courseId] ?: MaterialTheme.colorScheme.primary,
                        onOpen = { onOpenSession(session) },
                        onQuickMark = { status ->
                            onEvent(
                                AttendanceEvent.MarkAttendance(
                                    sectionId = session.sectionId,
                                    dateEpochDay = session.dateEpochDay,
                                    startTime = session.startTime,
                                    endTime = session.endTime,
                                    status = status,
                                    note = session.note,
                                )
                            )
                        },
                    )
                }
            }
            if (overview.pendingSessions.isNotEmpty()) {
                Text(
                    text = "همچنین ${JalaliDate.toFaDigits(overview.pendingSessions.size)} جلسهٔ گذشته " +
                        "در بخش «جلسات ثبت‌نشده» منتظر ثبت است.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TodaySessionRow(
    session: AttendanceSession,
    color: Color,
    onOpen: () -> Unit,
    onQuickMark: (AttendanceStatus) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(TermChinDesign.RowShape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            .clickable(onClick = onOpen)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = session.courseName,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${JalaliDate.toFaDigits(session.startTime)} تا ${JalaliDate.toFaDigits(session.endTime)}" +
                        if (session.sectionCode.isNotBlank()) " • گروه ${JalaliDate.toFaDigits(session.sectionCode)}" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            StatePill(state = session.state)
        }
        if (!session.isHeld) {
            Text(
                text = "هنوز شروع نشده؛ بعد از شروع کلاس می‌توانی ثبت کنی.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AttendanceStatus.values().forEach { option ->
                    val selected = session.state == AttendanceEngine.stateOf(option)
                    val optionColor = sessionStateColor(AttendanceEngine.stateOf(option))
                    FilterChip(
                        selected = selected,
                        onClick = { onQuickMark(option) },
                        label = {
                            Text(
                                option.titleFa,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                            selectedContainerColor = optionColor.copy(alpha = 0.18f),
                            selectedLabelColor = optionColor,
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                        ),
                        modifier = Modifier.testTag("quick_attendance_${option.name}_${session.id}")
                    )
                }
            }
        }
    }
}

@Composable
private fun PendingSessionsCard(
    overview: AttendanceOverview,
    courseColorByCourse: Map<Long, Color>,
    onOpenSession: (AttendanceSession) -> Unit,
) {
    var showAllPending by rememberSaveable { mutableStateOf(false) }
    val pending = overview.pendingSessions
    val visiblePending = if (showAllPending) pending else pending.take(5)
    AuroraCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("attendance_pending_card"),
        shape = TermChinDesign.CardShape,
        tone = AuroraTone.Glass,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "جلسات ثبت‌نشده",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() }
                )
                if (overview.pendingSessions.isNotEmpty()) {
                    val pendingCourseCount = overview.pendingSessions.map { it.courseId }.distinct().size
                    Text(
                        text = "${JalaliDate.toFaDigits(overview.pendingSessions.size)} جلسه • " +
                            "${JalaliDate.toFaDigits(pendingCourseCount)} درس",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (overview.window == null) {
                Text(
                    text = "پس از ثبت تاریخ شروع ترم، جلسه‌های گذشته که ثبت نشده‌اند همین‌جا فهرست می‌شوند.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (overview.pendingSessions.isEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = sessionStateColor(AttendanceSessionState.PRESENT),
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = "همهٔ جلسه‌های گذشته ثبت شده‌اند.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Text(
                    text = "این جلسه‌ها برگزار شده‌اند ولی وضعیتی برایشان ثبت نشده؛ غایب محسوب نمی‌شوند.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                visiblePending.forEach { session ->
                    PendingSessionRow(
                        session = session,
                        color = courseColorByCourse[session.courseId] ?: MaterialTheme.colorScheme.primary,
                        onClick = { onOpenSession(session) },
                    )
                }
                if (pending.size > 5) {
                    TextButton(
                        onClick = { showAllPending = !showAllPending },
                        modifier = Modifier.testTag("attendance_pending_toggle"),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                    ) {
                        Text(
                            text = if (showAllPending) {
                                "نمایش کمتر"
                            } else {
                                "نمایش همهٔ ${JalaliDate.toFaDigits(pending.size)} جلسه"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PendingSessionRow(
    session: AttendanceSession,
    color: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(TermChinDesign.RowShape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag("attendance_pending_${session.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = session.courseName,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${formatEpochDayFa(session.dateEpochDay)} • " +
                    "${JalaliDate.toFaDigits(session.startTime)} تا ${JalaliDate.toFaDigits(session.endTime)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        TextButton(
            onClick = onClick,
            modifier = Modifier.testTag("attendance_pending_record_${session.id}"),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
        ) {
            Text("ثبت وضعیت", fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
    }
}

@Composable
private fun DistributionCard(
    analytics: AttendanceAnalytics,
    overview: AttendanceOverview,
) {
    val recorded = overview.overallStats.recorded
    AuroraCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("attendance_distribution_card"),
        shape = TermChinDesign.CardShape,
        tone = AuroraTone.Glass,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "توزیع وضعیت جلسه‌ها",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "بدون ثبت‌نشده و لغوشده",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (recorded == 0) {
                Text(
                    text = "هنوز هیچ وضعیتی ثبت نشده است؛ پس از ثبت اولین جلسه، نمودار توزیع اینجا نمایش داده می‌شود.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                        .clip(TermChinDesign.PillShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    analytics.distribution.forEach { slice ->
                        if (slice.count > 0) {
                            Box(
                                modifier = Modifier
                                    .weight(slice.count.toFloat())
                                    .fillMaxHeight()
                                    .background(sessionStateColor(slice.state))
                            )
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    analytics.distribution.forEach { slice ->
                        val color = sessionStateColor(slice.state)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(color)
                            )
                            Text(
                                text = slice.state.titleFa,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${JalaliDate.toFaDigits(slice.count)} جلسه",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = formatPercentFa(slice.percent),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = color,
                                modifier = Modifier.width(46.dp),
                                textAlign = TextAlign.End
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeading(title: String, subtitle: String? = null) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() }
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CourseAttendanceCard(
    course: CourseAttendanceSummary,
    color: Color,
    onClick: () -> Unit,
) {
    val limit = course.policy.absenceLimit
    val limitColor = when (course.limitState) {
        AttendanceLimitState.EXCEEDED, AttendanceLimitState.REACHED -> MaterialTheme.colorScheme.error
        AttendanceLimitState.NEAR -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    AuroraCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("attendance_course_${course.courseId}"),
        shape = TermChinDesign.CardShape,
        tone = AuroraTone.Glass,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(color.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(color)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = course.name,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            if (course.code.isNotBlank()) append("کد ${JalaliDate.toFaDigits(course.code)}")
                            if (course.instructor.isNotBlank()) {
                                if (isNotEmpty()) append(" • ")
                                append(course.instructor)
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = formatPercentFa(course.percent),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = color
                    )
                    Text(
                        text = "حضور",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Progress bar: recorded/held sessions vs attendance percentage.
            AttendanceProgressBar(
                percent = course.percent,
                color = when (course.limitState) {
                    AttendanceLimitState.EXCEEDED, AttendanceLimitState.REACHED -> MaterialTheme.colorScheme.error
                    AttendanceLimitState.NEAR -> MaterialTheme.colorScheme.tertiary
                    else -> color
                },
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MiniCounter("برگزارشده", course.stats.held, Modifier.weight(1f))
                MiniCounter("حاضر", course.stats.present, Modifier.weight(1f))
                MiniCounter("غایب", course.stats.absent, Modifier.weight(1f))
                MiniCounter("تأخیر", course.stats.late, Modifier.weight(1f))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LimitStatusPill(state = course.limitState)
                Text(
                    text = when {
                        limit == null -> "حد مجاز ثبت نشده"
                        course.remainingAbsences != null && course.remainingAbsences < 0 ->
                            "غیبت: ${JalaliDate.toFaDigits(course.absenceCount)} از ${JalaliDate.toFaDigits(limit)} • " +
                                "${JalaliDate.toFaDigits(-course.remainingAbsences)} بیش از حد"
                        else -> "غیبت: ${JalaliDate.toFaDigits(course.absenceCount)} از " +
                            "${JalaliDate.toFaDigits(limit)} • باقی‌مانده " +
                            "${JalaliDate.toFaDigits(course.remainingAbsences ?: 0)}"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = limitColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (course.stats.unrecorded > 0) {
                    Text(
                        text = "${JalaliDate.toFaDigits(course.stats.unrecorded)} ثبت‌نشده",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    Icons.Default.ChevronLeft,
                    contentDescription = "جزئیات درس",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun AttendanceProgressBar(percent: Double?, color: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(TermChinDesign.PillShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        if (percent != null && percent > 0.0) {
            Box(
                modifier = Modifier
                    .fillMaxWidth((percent / 100.0).toFloat().coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .clip(TermChinDesign.PillShape)
                    .background(color)
            )
        }
    }
}

@Composable
private fun MiniCounter(label: String, value: Int, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(TermChinDesign.RowShape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = JalaliDate.toFaDigits(value),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun LimitStatusPill(state: AttendanceLimitState) {
    val (text, color) = when (state) {
        AttendanceLimitState.NOT_CONFIGURED -> "حد ثبت نشده" to MaterialTheme.colorScheme.onSurfaceVariant
        AttendanceLimitState.SAFE -> "در محدوده" to sessionStateColor(AttendanceSessionState.PRESENT)
        AttendanceLimitState.NEAR -> "نزدیک به حد" to MaterialTheme.colorScheme.tertiary
        AttendanceLimitState.REACHED -> "به حد رسیده" to MaterialTheme.colorScheme.error
        AttendanceLimitState.EXCEEDED -> "بیش از حد" to MaterialTheme.colorScheme.error
    }
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
        color = color,
        modifier = Modifier
            .clip(TermChinDesign.PillShape)
            .background(color.copy(alpha = 0.13f))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    )
}

// ---------------------------------------------------------------------------
// Absence simulator
// ---------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SimulatorCard(
    courses: List<CourseAttendanceSummary>,
    courseColorByCourse: Map<Long, Color>,
) {
    val simCourses = courses
    var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
    val selected = simCourses.firstOrNull { it.courseId == selectedId } ?: simCourses.firstOrNull()
    var misses by rememberSaveable { mutableIntStateOf(1) }
    if (selected == null) return

    val maxFuture = selected.futureSessions
    val clampedMisses = misses.coerceIn(0, maxFuture)
    val simulation = remember(selected, clampedMisses) {
        AttendanceEngine.simulate(selected, clampedMisses)
    }
    val color = courseColorByCourse[selected.courseId] ?: MaterialTheme.colorScheme.primary

    AuroraCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("attendance_simulator_card"),
        shape = TermChinDesign.CardShape,
        tone = AuroraTone.Glass,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "شبیه‌ساز غیبت",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = "پیش‌بینی نتیجهٔ غیبت در جلسه‌های آینده — هیچ ثبتی تغییر نمی‌کند.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                simCourses.forEach { course ->
                    val isSelected = course.courseId == selected.courseId
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            selectedId = course.courseId
                            misses = 1
                        },
                        label = {
                            Text(
                                course.name,
                                fontSize = 10.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.testTag("simulator_course_${course.courseId}")
                    )
                }
            }
            if (maxFuture == 0) {
                Text(
                    text = "برای این درس جلسهٔ آینده‌ای در بازهٔ ترم باقی نمانده است؛ شبیه‌سازی ممکن نیست.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "اگر این تعداد جلسهٔ آینده را غیبت کنم:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { misses = (clampedMisses - 1).coerceAtLeast(0) },
                        enabled = clampedMisses > 0,
                        modifier = Modifier.size(36.dp).testTag("simulator_minus")
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "کاهش غیبت شبیه‌سازی‌شده")
                    }
                    Text(
                        text = JalaliDate.toFaDigits(clampedMisses),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = color,
                        modifier = Modifier.testTag("simulator_misses")
                    )
                    IconButton(
                        onClick = { misses = (clampedMisses + 1).coerceAtMost(maxFuture) },
                        enabled = clampedMisses < maxFuture,
                        modifier = Modifier.size(36.dp).testTag("simulator_plus")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "افزایش غیبت شبیه‌سازی‌شده")
                    }
                }
                SimulationResult(simulation = simulation, policyLimit = selected.policy.absenceLimit)
                Text(
                    text = "این اعداد فقط پیش‌بینی‌اند و در کارنامهٔ حضور و غیاب ذخیره نمی‌شوند.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SimulationResult(simulation: AttendanceSimulation, policyLimit: Int?) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(TermChinDesign.RowShape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
            .padding(10.dp)
            .testTag("simulator_result"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SimulationFact("غیبت پیش‌بینی‌شده", JalaliDate.toFaDigits(simulation.projectedAbsent))
            SimulationFact("درصد حضور پیش‌بینی‌شده", formatPercentFa(simulation.projectedPercent))
            SimulationFact(
                label = "باقی‌ماندهٔ حد مجاز",
                value = when {
                    policyLimit == null -> "—"
                    simulation.projectedRemaining == null -> "—"
                    simulation.projectedRemaining < 0 -> "بیش از حد"
                    else -> JalaliDate.toFaDigits(simulation.projectedRemaining)
                },
            )
        }
        if (policyLimit != null) {
            Text(
                text = "حد مجاز این درس: ${JalaliDate.toFaDigits(policyLimit)} غیبت",
                style = MaterialTheme.typography.labelSmall,
                color = when (simulation.projectedLimitState) {
                    AttendanceLimitState.EXCEEDED, AttendanceLimitState.REACHED ->
                        MaterialTheme.colorScheme.error
                    AttendanceLimitState.NEAR -> MaterialTheme.colorScheme.tertiary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        } else {
            Text(
                text = "حد مجاز ثبت نشده؛ فقط غیبت و درصد پیش‌بینی‌شده نمایش داده می‌شود.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SimulationFact(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

// ---------------------------------------------------------------------------
// Analytics
// ---------------------------------------------------------------------------

@Composable
private fun AnalyticsCard(
    analytics: AttendanceAnalytics,
    courseColorByCourse: Map<Long, Color>,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    AuroraCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("attendance_analytics_card"),
        shape = TermChinDesign.CardShape,
        tone = AuroraTone.Glass,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(TermChinDesign.MicroShape)
                    .clickable(onClick = onToggle)
                    .testTag("attendance_analytics_toggle"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "تحلیل و روند حضور",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = "روند هفتگی، مقایسهٔ دروس، توزیع غیبت و آمار تأخیر — همه از ثبت‌های واقعی",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "بستن تحلیل" else "نمایش تحلیل",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!expanded) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AnalyticsQuickFact("تأخیر", "${JalaliDate.toFaDigits(analytics.totalLate)} جلسه", Modifier.weight(1f))
                    AnalyticsQuickFact(
                        "نرخ تأخیر",
                        formatPercentFa(analytics.lateRatePercent),
                        Modifier.weight(1f)
                    )
                    AnalyticsQuickFact(
                        "هفته‌های دارای ثبت",
                        JalaliDate.toFaDigits(analytics.weekly.size),
                        Modifier.weight(1f)
                    )
                }
                return@Column
            }

            // Weekly trend
            Text(
                text = "روند هفتگی درصد حضور",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            if (analytics.weekly.isEmpty()) {
                AnalyticsEmpty("هنوز ثبت کافی برای رسم روند هفتگی نداری.")
            } else {
                analytics.weekly.forEach { point -> WeeklyTrendRow(point) }
            }

            // Course comparison
            Text(
                text = "مقایسهٔ دروس",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            if (analytics.comparison.isEmpty()) {
                AnalyticsEmpty("درسی با جلسهٔ برگزارشده وجود ندارد.")
            } else {
                analytics.comparison.forEach { course ->
                    val color = courseColorByCourse[course.courseId] ?: MaterialTheme.colorScheme.primary
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = course.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(0.9f)
                        )
                        Box(modifier = Modifier.weight(1.1f)) {
                            AttendanceProgressBar(percent = course.percent, color = color)
                        }
                        Text(
                            text = formatPercentFa(course.percent),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = color,
                            modifier = Modifier.width(42.dp),
                            textAlign = TextAlign.End
                        )
                    }
                }
            }

            // Absence distribution + late stats
            Text(
                text = "توزیع غیبت و تأخیر",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            val absent = analytics.distribution.firstOrNull { it.state == AttendanceSessionState.ABSENT }
            val excused = analytics.distribution.firstOrNull { it.state == AttendanceSessionState.EXCUSED }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AnalyticsQuickFact(
                    "سهم غیبت",
                    formatPercentFa(absent?.percent),
                    Modifier.weight(1f)
                )
                AnalyticsQuickFact(
                    "سهم موجه",
                    formatPercentFa(excused?.percent),
                    Modifier.weight(1f)
                )
                AnalyticsQuickFact(
                    "تأخیر",
                    "${JalaliDate.toFaDigits(analytics.totalLate)} جلسه (${formatPercentFa(analytics.lateRatePercent)})",
                    Modifier.weight(1.2f)
                )
            }
        }
    }
}

@Composable
private fun AnalyticsEmpty(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun AnalyticsQuickFact(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(TermChinDesign.RowShape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun WeeklyTrendRow(point: AttendanceWeekPoint) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = point.labelFa,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(52.dp)
        )
        Box(modifier = Modifier.weight(1f)) {
            AttendanceProgressBar(
                percent = point.percent,
                color = sessionStateColor(AttendanceSessionState.PRESENT)
            )
        }
        Text(
            text = formatPercentFa(point.percent),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(42.dp),
            textAlign = TextAlign.End
        )
        Text(
            text = "${JalaliDate.toFaDigits(point.stats.recorded)} جلسه",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(44.dp),
            textAlign = TextAlign.End
        )
    }
}

@Composable
private fun PolicyHintCard(globalLimit: Int) {
    AuroraCard(
        modifier = Modifier.fillMaxWidth(),
        shape = TermChinDesign.CardShape,
        tone = AuroraTone.Quiet,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    Icons.Default.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "سیاست غیبت",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = if (globalLimit > 0) {
                    "حد مجاز کلی از تنظیمات خوانده می‌شود: ${JalaliDate.toFaDigits(globalLimit)} غیبت. " +
                        "برای هر درس می‌توانی حد یا سیاست جداگانه تعیین کنی."
                } else {
                    "حد مجاز کلی در تنظیمات روی «ثبت نشده» است؛ تا وقتی حدی تعیین نکنی، هشدار حد غیبت نمایش داده نمی‌شود."
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Course detail (summary + history + monthly calendar)
// ---------------------------------------------------------------------------

@Composable
private fun CourseDetailContent(
    course: CourseAttendanceSummary,
    overview: AttendanceOverview,
    state: AttendanceUiState,
    onBack: () -> Unit,
    onOpenSession: (AttendanceSession) -> Unit,
    onEditPolicy: () -> Unit,
    onNavigate: (AttendanceEvent) -> Unit,
) {
    val todayYmd = remember(state.todayEpochDay) {
        JalaliDate.fromEpochDay(state.todayEpochDay)
    }
    var calYear by rememberSaveable(course.courseId) { mutableIntStateOf(todayYmd?.year ?: 1404) }
    var calMonth by rememberSaveable(course.courseId) { mutableIntStateOf(todayYmd?.month ?: 1) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("attendance_course_detail"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item {
            TermPageHeader(
                title = course.name,
                subtitle = buildString {
                    if (course.code.isNotBlank()) append("کد ${JalaliDate.toFaDigits(course.code)}")
                    if (course.instructor.isNotBlank()) {
                        if (isNotEmpty()) append(" • ")
                        append(course.instructor)
                    }
                    if (isEmpty()) append("جزئیات حضور و غیاب درس")
                },
                onBack = onBack,
                backDescription = "بازگشت به داشبورد حضور و غیاب",
            )
        }

        item {
            CourseSummaryHero(
                course = course,
                onEditPolicy = onEditPolicy,
            )
        }

        item {
            MonthlyCalendarCard(
                sessions = course.sessions,
                year = calYear,
                month = calMonth,
                todayEpochDay = state.todayEpochDay,
                onPrevMonth = {
                    if (calMonth == 1) {
                        calMonth = 12
                        calYear -= 1
                    } else calMonth -= 1
                },
                onNextMonth = {
                    if (calMonth == 12) {
                        calMonth = 1
                        calYear += 1
                    } else calMonth += 1
                },
                onOpenSession = onOpenSession,
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "تاریخچهٔ جلسه‌ها",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() }
                )
                Text(
                    text = "${JalaliDate.toFaDigits(course.sessions.size)} جلسه",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (course.sessions.isEmpty()) {
            item {
                AuroraCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "هنوز جلسه‌ای برای این درس ساخته نشده است.",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (state.preferences.semesterStartEpochDay == null) {
                                "برای ساخت خودکار جلسه‌ها از برنامهٔ هفتگی، تاریخ شروع ترم را در تنظیمات ثبت کن."
                            } else {
                                "این درس در برنامهٔ هفتگی جلسه‌ای ندارد. برای افزودن ساعت کلاس به جزئیات گروه در «دروس من» برو."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (state.preferences.semesterStartEpochDay == null) {
                            Button(
                                onClick = { onNavigate(AttendanceEvent.Navigate(AppDestination.SETTINGS)) },
                                shape = TermChinDesign.PillShape
                            ) {
                                Text("رفتن به تنظیمات", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        } else {
            items(course.sessions, key = { it.id }) { session ->
                CourseSessionHistoryRow(
                    session = session,
                    onClick = { onOpenSession(session) },
                )
            }
        }
    }
}

@Composable
private fun CourseSummaryHero(
    course: CourseAttendanceSummary,
    onEditPolicy: () -> Unit,
) {
    val ink = AuroraOnPrism
    val stats = course.stats
    val limit = course.policy.absenceLimit
    val usedPercent = if (limit != null && limit > 0) {
        (course.absenceCount * 100.0 / limit)
    } else null
    AuroraCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("attendance_course_summary"),
        shape = TermChinDesign.CardShape,
        tone = AuroraTone.Prism,
        contentPadding = PaddingValues(18.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = course.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = ink,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append("${JalaliDate.toFaDigits(stats.held)} جلسهٔ برگزارشده")
                            if (stats.cancelled > 0) {
                                append(" • ${JalaliDate.toFaDigits(stats.cancelled)} لغوشده")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = ink.copy(alpha = 0.82f)
                    )
                }
                PercentRing(
                    percent = course.percent,
                    ringColor = Color(0xFF5EEAD4),
                    trackColor = Color.White.copy(alpha = 0.2f),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HeroStatChip("حاضر", stats.present, Modifier.weight(1f))
                HeroStatChip("غایب", stats.absent, Modifier.weight(1f))
                HeroStatChip("تأخیر", stats.late, Modifier.weight(1f))
                HeroStatChip("موجه", stats.excused, Modifier.weight(1f))
                HeroStatChip("ثبت‌نشده", stats.unrecorded, Modifier.weight(1f))
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(TermChinDesign.RowShape)
                    .background(Color.White.copy(alpha = 0.14f))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (limit == null) {
                    Text(
                        text = "حد مجاز غیبت برای این درس ثبت نشده است.",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = ink
                    )
                    Text(
                        text = "غیبت فعلی: ${JalaliDate.toFaDigits(course.absenceCount)} جلسه",
                        style = MaterialTheme.typography.labelSmall,
                        color = ink.copy(alpha = 0.85f)
                    )
                } else {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "حد مجاز غیبت: ${JalaliDate.toFaDigits(limit)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = ink,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = buildString {
                                append("${JalaliDate.toFaDigits(course.absenceCount)} استفاده‌شده")
                                if (course.remainingAbsences != null) {
                                    append(" • ")
                                    if (course.remainingAbsences < 0) {
                                        append("${JalaliDate.toFaDigits(-course.remainingAbsences)} بیش از حد")
                                    } else {
                                        append("${JalaliDate.toFaDigits(course.remainingAbsences)} باقی‌مانده")
                                    }
                                }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (course.limitState == AttendanceLimitState.EXCEEDED ||
                                course.limitState == AttendanceLimitState.REACHED
                            ) Color(0xFFFECACA) else ink.copy(alpha = 0.88f)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(TermChinDesign.PillShape)
                            .background(Color.White.copy(alpha = 0.2f))
                    ) {
                        if (usedPercent != null && usedPercent > 0.0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth((usedPercent / 100.0).toFloat().coerceIn(0f, 1f))
                                    .fillMaxHeight()
                                    .clip(TermChinDesign.PillShape)
                                    .background(
                                        if (course.limitState == AttendanceLimitState.EXCEEDED ||
                                            course.limitState == AttendanceLimitState.REACHED
                                        ) Color(0xFFFCA5A5) else Color(0xFFFDE68A)
                                    )
                            )
                        }
                    }
                    Text(
                        text = buildString {
                            append("${JalaliDate.toFaDigits((usedPercent ?: 0.0).roundToInt())}٪ از حد مجاز استفاده شده")
                            when (course.limitState) {
                                AttendanceLimitState.NEAR -> append(" • نزدیک به حد مجاز")
                                AttendanceLimitState.REACHED -> append(" • به حد مجاز رسیده‌ای")
                                AttendanceLimitState.EXCEEDED -> append(" • از حد مجاز گذشته‌ای")
                                AttendanceLimitState.SAFE -> append(" • در محدودهٔ مجاز")
                                AttendanceLimitState.NOT_CONFIGURED -> Unit
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = ink.copy(alpha = 0.88f)
                    )
                }
                Text(
                    text = buildString {
                        append("تأخیر: ")
                        append(if (course.policy.lateCountsAsPresent) "به‌عنوان حضور محاسبه می‌شود" else "به‌عنوان حضور محاسبه نمی‌شود")
                        append(" • غیبت موجه: ")
                        append(if (course.policy.excusedCountsAsAbsence) "جزو حد مجاز" else "خارج از حد مجاز")
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = ink.copy(alpha = 0.78f)
                )
            }

            TextButton(
                onClick = onEditPolicy,
                modifier = Modifier.testTag("attendance_edit_policy"),
                colors = ButtonDefaults.textButtonColors(contentColor = ink)
            ) {
                Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("تنظیم حد غیبت و سیاست این درس", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun CourseSessionHistoryRow(
    session: AttendanceSession,
    onClick: () -> Unit,
) {
    val color = sessionStateColor(session.state)
    AuroraSurface(
        shape = TermChinDesign.RowShape,
        color = if (session.state == AttendanceSessionState.NOT_RECORDED) {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        } else {
            color.copy(alpha = 0.08f)
        },
        border = BorderStroke(
            1.dp,
            if (session.state == AttendanceSessionState.NOT_RECORDED) {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            } else {
                color.copy(alpha = 0.22f)
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .testTag("attendance_session_${session.id}"),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${formatEpochDayFa(session.dateEpochDay)} • " +
                            "${JalaliDate.toFaDigits(session.startTime)} تا ${JalaliDate.toFaDigits(session.endTime)}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (session.sectionCode.isNotBlank()) {
                        Text(
                            text = "گروه ${JalaliDate.toFaDigits(session.sectionCode)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                StatePill(state = session.state)
                Icon(
                    Icons.Default.ChevronLeft,
                    contentDescription = "باز کردن جزئیات جلسه",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(17.dp)
                )
            }
            if (session.primaryNote.isNotBlank()) {
                Text(
                    text = session.primaryNote,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (session.recordId != null) {
                Text(
                    text = buildString {
                        val created = session.recordCreatedAt
                        val updated = session.recordUpdatedAt
                        created?.let { append("ثبت: ${formatTimestampFa(it)}") }
                        // Only call it an edit when the record was actually modified
                        // after its first write (createdAt == updatedAt on creation).
                        if (updated != null && updated != created) {
                            if (isNotEmpty()) append(" • ")
                            append("ویرایش: ${formatTimestampFa(updated)}")
                        }
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun StatePill(state: AttendanceSessionState) {
    val color = sessionStateColor(state)
    Text(
        text = state.titleFa,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
        color = color,
        modifier = Modifier
            .clip(TermChinDesign.PillShape)
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MonthlyCalendarCard(
    sessions: List<AttendanceSession>,
    year: Int,
    month: Int,
    todayEpochDay: Long,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onOpenSession: (AttendanceSession) -> Unit,
) {
    val monthLength = remember(year, month) { JalaliDate.monthLength(year, month) }
    val firstDayEpoch = remember(year, month) { JalaliDate.toEpochDay(year, month, 1) }
    val firstWeekday = remember(firstDayEpoch) {
        firstDayEpoch?.let { JalaliDate.appDayIndexOfEpochDay(it) } ?: 0
    }
    val sessionsByDay = remember(sessions, year, month) {
        AttendanceEngine.sessionsInJalaliMonth(sessions, year, month)
    }
    val monthLabel = "${JalaliDate.monthNameFa(month)} ${JalaliDate.toFaDigits(year)}"
    val dayNames = remember { listOf("ش", "ی", "د", "س", "چ", "پ", "ج") }

    AuroraCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("attendance_calendar_card"),
        shape = TermChinDesign.CardShape,
        tone = AuroraTone.Glass,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "تقویم ماهانه",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() }
                )
                IconButton(onClick = onPrevMonth, modifier = Modifier.size(36.dp).testTag("calendar_prev")) {
                    Icon(Icons.Default.ChevronRight, contentDescription = "ماه قبل")
                }
                Text(
                    text = monthLabel,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("calendar_month_label")
                )
                IconButton(onClick = onNextMonth, modifier = Modifier.size(36.dp).testTag("calendar_next")) {
                    Icon(Icons.Default.ChevronLeft, contentDescription = "ماه بعد")
                }
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                dayNames.forEach { name ->
                    Text(
                        text = name,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            val totalCells = firstWeekday + monthLength
            val rows = (totalCells + 6) / 7
            for (row in 0 until rows) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    for (col in 0 until 7) {
                        val cellIndex = row * 7 + col
                        val day = cellIndex - firstWeekday + 1
                        Box(modifier = Modifier.weight(1f)) {
                            if (day in 1..monthLength) {
                                val dayEpoch = firstDayEpoch?.plus((day - 1).toLong())
                                val daySessions = sessionsByDay[day].orEmpty()
                                CalendarDayCell(
                                    day = day,
                                    sessions = daySessions,
                                    isToday = dayEpoch == todayEpochDay,
                                    onClick = {
                                        val target = daySessions
                                            .sortedWith(compareBy<AttendanceSession> { it.startTime }.thenBy { it.sectionId })
                                            .firstOrNull()
                                        if (target != null) onOpenSession(target)
                                    },
                                )
                            } else {
                                Spacer(modifier = Modifier.height(46.dp))
                            }
                        }
                    }
                }
            }
            // Legend — every state that can appear as a dot, so no color is unexplained.
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf(
                    AttendanceSessionState.PRESENT,
                    AttendanceSessionState.ABSENT,
                    AttendanceSessionState.LATE,
                    AttendanceSessionState.EXCUSED,
                    AttendanceSessionState.NOT_RECORDED,
                    AttendanceSessionState.CANCELLED,
                ).forEach { state ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(sessionStateColor(state))
                        )
                        Text(
                            text = state.titleFa,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            if (sessions.isEmpty()) {
                Text(
                    text = "در این درس جلسه‌ای برای نمایش در تقویم وجود ندارد.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun CalendarDayCell(
    day: Int,
    sessions: List<AttendanceSession>,
    isToday: Boolean,
    onClick: () -> Unit,
) {
    val hasSessions = sessions.isNotEmpty()
    val description = buildString {
        append(JalaliDate.toFaDigits(day))
        if (hasSessions) {
            append("، ")
            append(sessions.joinToString("، ") { it.state.titleFa })
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .padding(2.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
                when {
                    isToday -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                    hasSessions -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    else -> Color.Transparent
                }
            )
            .then(if (hasSessions) Modifier.clickable(onClick = onClick) else Modifier)
            .semantics { contentDescription = description }
            .padding(vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = JalaliDate.toFaDigits(day),
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (isToday || hasSessions) FontWeight.Bold else FontWeight.Normal
            ),
            color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            sessions.sortedBy { it.startTime }.take(3).forEach { session ->
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(sessionStateColor(session.state))
                )
            }
            if (sessions.size > 3) {
                Text(
                    text = "+",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Policy editor sheet
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun PolicyEditorSheet(
    course: CourseAttendanceSummary,
    globalLimit: Int,
    onDismiss: () -> Unit,
    onSave: (limit: Int?, late: Boolean?, excused: Boolean?, inherit: Boolean) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var inherit by remember(course.courseId) { mutableStateOf(!course.policy.hasCourseOverride) }
    var limit by remember(course.courseId) {
        mutableStateOf(course.policy.absenceLimit ?: globalLimit.coerceIn(0, 20))
    }
    var lateCounts by remember(course.courseId) { mutableStateOf(course.policy.lateCountsAsPresent) }
    var excusedAbsence by remember(course.courseId) { mutableStateOf(course.policy.excusedCountsAsAbsence) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.testTag("attendance_policy_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "سیاست حضور و غیاب «${course.name}»",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "تنظیم کلی برنامه: " + if (globalLimit > 0) {
                    "حد مجاز ${JalaliDate.toFaDigits(globalLimit)} غیبت"
                } else {
                    "حد مجاز ثبت نشده"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FilterChip(
                    selected = inherit,
                    onClick = { inherit = true },
                    label = { Text("ارث‌بری از تنظیمات کلی", fontSize = 11.sp) }
                )
                FilterChip(
                    selected = !inherit,
                    onClick = { inherit = false },
                    label = { Text("سیاست اختصاصی این درس", fontSize = 11.sp) }
                )
            }

            if (!inherit) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(TermChinDesign.RowShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "حد مجاز غیبت این درس",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = { limit = (limit - 1).coerceAtLeast(0) },
                            enabled = limit > 0,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(Icons.Default.Remove, contentDescription = "کاهش حد مجاز")
                        }
                        Text(
                            text = if (limit == 0) "ثبت نشده (بدون حد)" else "${JalaliDate.toFaDigits(limit)} غیبت",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = if (limit == 0) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("policy_limit_value"),
                            textAlign = TextAlign.Center
                        )
                        IconButton(
                            onClick = { limit = (limit + 1).coerceAtMost(20) },
                            enabled = limit < 20,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "افزایش حد مجاز")
                        }
                    }
                    Text(
                        text = "مقدار صفر یعنی برای این درس حد مجازی تعیین نشده است.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "تأخیر به‌عنوان حضور محاسبه شود",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "اگر خاموش باشد، تأخیر در درصد حضور اثر منفی دارد.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = lateCounts, onCheckedChange = { lateCounts = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "غیبت موجه جزو حد مجاز حساب شود",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "پیش‌فرض: موجه از حد مجاز کنار گذاشته می‌شود ولی در درصد حضور می‌آید.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = excusedAbsence, onCheckedChange = { excusedAbsence = it })
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp),
                    shape = TermChinDesign.RowShape
                ) {
                    Text("انصراف")
                }
                Button(
                    onClick = {
                        if (inherit) {
                            onSave(null, null, null, true)
                        } else {
                            onSave(
                                limit.coerceIn(0, 20),
                                lateCounts,
                                excusedAbsence,
                                false
                            )
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .testTag("policy_save_button"),
                    shape = TermChinDesign.RowShape
                ) {
                    Text("ذخیره", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Shared bits / empty state
// ---------------------------------------------------------------------------

@Composable
private fun EmptyAttendanceCard(onOpenCourses: () -> Unit) {
    AuroraCard(
        modifier = Modifier.fillMaxWidth(),
        shape = TermChinDesign.CardShape,
        tone = AuroraTone.Glass,
        contentPadding = PaddingValues(20.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                Icons.Default.CalendarMonth,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(34.dp)
            )
            Text(
                text = "هنوز درسی در «دروس من» نداری.",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "اول درس‌ها و گروه‌های ترم را اضافه کن؛ بعد از آن، جلسه‌های هفتگی به‌صورت خودکار ساخته می‌شوند.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onOpenCourses,
                shape = TermChinDesign.PillShape
            ) {
                Text("رفتن به دروس", fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun formatPercentFa(percent: Double?): String {
    if (percent == null) return "—"
    return "${JalaliDate.toFaDigits(percent.roundToInt())}٪"
}
