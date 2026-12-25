package ir.courseplanner.app.ui.screens

import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.courseplanner.app.data.model.AttendanceRecord
import ir.courseplanner.app.data.model.AttendanceStatus
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.ui.AppDestination
import ir.courseplanner.app.ui.CoursePlannerViewModel
import ir.courseplanner.app.ui.components.AttendanceSheet
import ir.courseplanner.app.ui.components.formatEpochDayFa
import ir.courseplanner.app.ui.components.statusColor
import ir.courseplanner.app.ui.presentation.attendance.AttendanceEvent
import ir.courseplanner.app.ui.presentation.attendance.AttendanceUiState
import ir.courseplanner.app.ui.theme.AuroraCard
import ir.courseplanner.app.ui.theme.AuroraOnPrism
import ir.courseplanner.app.ui.theme.AuroraSurface
import ir.courseplanner.app.ui.theme.AuroraTone
import ir.courseplanner.app.ui.theme.TermChinDesign
import ir.courseplanner.app.util.JalaliDate

/** One course row on the attendance page; only absences are counted. */
private data class CourseAbsenceUi(
    val courseId: Long,
    val name: String,
    val code: String,
    /** Saved absences of the course, newest first. */
    val absences: List<AttendanceRecord>,
    val absenceCount: Int
)

/**
 * Editable absence page, opened from the Home attendance card.
 *
 * Deliberately absence-first: the only number aggregated here is the number of
 * recorded absences per course, next to the configured limit. There is no
 * "how many sessions should have happened" calculation — the student edits the
 * records that actually exist, and presence is never shown as a score.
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
    modifier: Modifier = Modifier
) {
    val enrolledSections = state.enrolledSections
    val attendanceRecords = state.attendanceRecords
    val preferences = state.preferences

    val sectionById = remember(enrolledSections) {
        enrolledSections.associateBy { it.section.id }
    }
    val courses = remember(enrolledSections, attendanceRecords) {
        buildCourseAbsenceUi(enrolledSections, attendanceRecords)
    }
    val totalAbsences = courses.sumOf { it.absenceCount }
    val coursesAtLimit = if (preferences.absenceLimit > 0) {
        courses.count { it.absenceCount > 0 && it.absenceCount >= preferences.absenceLimit }
    } else {
        courses.count { it.absenceCount > 0 }
    }

    var expandedCourseId by remember { mutableStateOf<Long?>(null) }
    var editTarget by remember { mutableStateOf<AttendanceRecord?>(null) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("attendance_screen"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            TermPageHeader(
                title = "حضور و غیاب",
                subtitle = "فقط غیبت‌ها، بدون شمارش حضور؛ هر غیبت را می‌توانی ویرایش کنی.",
                onBack = { onEvent(AttendanceEvent.Navigate(AppDestination.HOME)) },
                backDescription = "بازگشت به خانه"
            )
        }

        item {
            AbsenceOverviewCard(
                totalAbsences = totalAbsences,
                absenceLimit = preferences.absenceLimit,
                coursesAtLimit = coursesAtLimit
            )
        }

        if (courses.isEmpty()) {
            item {
                EmptyAttendanceCard(
                    onOpenCourses = { onEvent(AttendanceEvent.Navigate(AppDestination.COURSES)) }
                )
            }
        } else {
            items(courses, key = { it.courseId }) { course ->
                val expanded = expandedCourseId == course.courseId
                CourseAbsenceCard(
                    course = course,
                    absenceLimit = preferences.absenceLimit,
                    expanded = expanded,
                    onToggle = {
                        expandedCourseId = if (expanded) null else course.courseId
                    },
                    onEdit = { record -> editTarget = record }
                )
            }
        }

        item {
            Text(
                text = "برای ثبت یا تغییر وضعیت جلسه‌هایی که اینجا نیستند (حاضر/تأخیر)، " +
                    "روی همان جلسه در جدول هفتگی یا کارت «حضور امروز» بزن.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 6.dp)
            )
            Spacer(modifier = Modifier.height(18.dp))
        }
    }

    editTarget?.let { record ->
        val section = sectionById[record.sectionId]
        if (section != null) {
            val session = section.sessions.firstOrNull { it.startTime == record.startTime }
                ?: ClassSession(
                    sectionId = record.sectionId,
                    dayOfWeek = JalaliDate.appDayIndexOfEpochDay(record.dateEpochDay),
                    startTime = record.startTime,
                    endTime = record.endTime
                )
            AttendanceSheet(
                section = section,
                session = session,
                occurrenceEpochDay = record.dateEpochDay,
                existing = record,
                sectionHistory = attendanceRecords
                    .filter { it.sectionId == section.section.id }
                    .sortedByDescending { it.dateEpochDay },
                canRecord = true,
                blockedReason = null,
                onDismiss = { editTarget = null },
                onSave = { epochDay, status, note ->
                    onEvent(
                        AttendanceEvent.MarkAttendance(
                            sectionId = section.section.id,
                            dateEpochDay = epochDay,
                            startTime = record.startTime,
                            endTime = record.endTime,
                            status = status,
                            note = note,
                        )
                    )
                    editTarget = null
                },
                onClear = {
                    onEvent(
                        AttendanceEvent.ClearAttendance(
                            sectionId = section.section.id,
                            dateEpochDay = record.dateEpochDay,
                            startTime = record.startTime,
                        )
                    )
                    editTarget = null
                },
                onDeleteHistory = { id ->
                    onEvent(AttendanceEvent.DeleteAttendance(id))
                    if (id == record.id) editTarget = null
                }
            )
        }
    }
}

private fun buildCourseAbsenceUi(
    sections: List<SectionWithDetails>,
    records: List<AttendanceRecord>
): List<CourseAbsenceUi> {
    return sections.groupBy { it.course.id }.map { (courseId, courseSections) ->
        val ids = courseSections.map { it.section.id }.toSet()
        val absences = records
            .filter { it.sectionId in ids && it.status == AttendanceStatus.ABSENT }
            .sortedWith(compareByDescending<AttendanceRecord> { it.dateEpochDay }.thenByDescending { it.startTime })
        CourseAbsenceUi(
            courseId = courseId,
            name = courseSections.first().courseName,
            code = courseSections.first().courseCode,
            absences = absences,
            absenceCount = absences.size
        )
    }.sortedBy { it.name }
}

@Composable
private fun AbsenceOverviewCard(
    totalAbsences: Int,
    absenceLimit: Int,
    coursesAtLimit: Int
) {
    // A Prism hero: absence totals always read as the screen's primary fact.
    val ink = AuroraOnPrism
    val hasAbsences = totalAbsences > 0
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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = if (hasAbsences) 0.24f else 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.EventAvailable,
                        contentDescription = null,
                        tint = ink,
                        modifier = Modifier.size(TermChinDesign.IconMd)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "غیبت‌های ثبت‌شده",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = ink,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = JalaliDate.toFaDigits(totalAbsences),
                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = ink
                )
            }
            Text(
                text = buildString {
                    append("حد مجاز غیبت هر درس: ")
                    append(JalaliDate.toFaDigits(absenceLimit))
                    if (coursesAtLimit > 0) {
                        append(" • ")
                        append(JalaliDate.toFaDigits(coursesAtLimit))
                        append(" درس به حد رسیده")
                    }
                },
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = ink.copy(alpha = 0.88f),
                modifier = Modifier
                    .clip(TermChinDesign.PillShape)
                    .background(Color.White.copy(alpha = if (coursesAtLimit > 0) 0.26f else 0.14f))
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            )
        }
    }
}

@Composable
private fun CourseAbsenceCard(
    course: CourseAbsenceUi,
    absenceLimit: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
    onEdit: (AttendanceRecord) -> Unit
) {
    val atLimit = course.absenceCount > 0 && course.absenceCount >= absenceLimit
    // Any recorded absence earns the error accent; reaching the limit also
    // thickens the card border, so the escalation is visible at a glance.
    val accent = if (course.absenceCount > 0) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    AuroraCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("attendance_course_${course.courseId}"),
        shape = TermChinDesign.CardShape,
        tone = AuroraTone.Glass,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(TermChinDesign.MicroShape)
                    .clickable(onClick = onToggle)
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            if (course.absenceCount > 0) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = JalaliDate.toFaDigits(course.absenceCount),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = if (course.absenceCount > 0) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        }
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = course.name,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append("غیبت")
                            if (course.code.isNotBlank()) {
                                append(" • کد ")
                                append(JalaliDate.toFaDigits(course.code))
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = accent
                    )
                }
                if (atLimit) {
                    Icon(
                        Icons.Default.WarningAmber,
                        contentDescription = "رسیدن به حد غیبت",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .size(16.dp)
                    )
                }
                Icon(
                    if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "بستن جلسات" else "نمایش جلسات",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (course.absences.isEmpty()) {
                        Text(
                            text = "غیبتی برای این درس ثبت نشده است.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        course.absences.forEach { record ->
                            AttendanceRecordRow(record = record, onClick = { onEdit(record) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AttendanceRecordRow(
    record: AttendanceRecord,
    onClick: () -> Unit
) {
    val color = statusColor(record.status)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(TermChinDesign.RowShape)
            .clickable(onClick = onClick)
            .background(
                if (record.status == AttendanceStatus.ABSENT) {
                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                }
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${formatEpochDayFa(record.dateEpochDay)} • " +
                    "${JalaliDate.toFaDigits(record.startTime)} تا ${JalaliDate.toFaDigits(record.endTime)}",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (record.note.isNotBlank()) {
                Text(
                    text = record.note,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Text(
            text = record.status.titleFa,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
        Icon(
            Icons.Default.ChevronLeft,
            contentDescription = "ویرایش این ثبت",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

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
            Text(
                text = "هنوز درسی در «دروس من» نداری.",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "اول درس‌های ترم را اضافه کن؛ بعد از ثبت حضور، غیبت‌ها همین‌جا برای ویرایش می‌آیند.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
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
