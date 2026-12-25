package ir.courseplanner.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.courseplanner.app.data.model.AttendanceStats
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.engine.AttendanceLimitState
import ir.courseplanner.app.engine.AttendanceOverview
import ir.courseplanner.app.ui.theme.AuroraCard
import ir.courseplanner.app.ui.theme.AuroraTone
import ir.courseplanner.app.ui.theme.TermChinDesign
import ir.courseplanner.app.ui.theme.pressScale
import ir.courseplanner.app.util.JalaliDate
import kotlin.math.roundToInt

/**
 * Compact per-course attendance summary for the Home dashboard.
 *
 * Only the absence signal that can hurt the student is counted here (absences
 * vs. the configured limit); presence/late/excused counters are never shown in
 * this compact card. When [attendanceOverview] is supplied (the hybrid engine
 * snapshot) it adds the real attendance percentage, pending-unrecorded count
 * and per-course limits without changing the legacy snapshot-only behaviour.
 */
@Composable
fun AttendanceSummaryCard(
    enrolledSections: List<SectionWithDetails>,
    statsByCourse: Map<Long, AttendanceStats>,
    absenceLimit: Int,
    onOpenAttendance: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    attendanceOverview: AttendanceOverview? = null,
) {
    val courses = enrolledSections
        .distinctBy { it.course.id }
        .sortedBy { it.course.name }
    if (courses.isEmpty()) return

    val overviewByCourse = remember(attendanceOverview) {
        attendanceOverview?.courses?.associateBy { it.courseId }.orEmpty()
    }
    val pressInteraction = remember { MutableInteractionSource() }
    AuroraCard(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onOpenAttendance != null) {
                    Modifier
                        .clickable(
                            interactionSource = pressInteraction,
                            indication = null,
                            onClick = onOpenAttendance
                        )
                        .pressScale(pressInteraction)
                } else {
                    Modifier
                }
            )
            .testTag("attendance_summary_card"),
        tone = AuroraTone.Glass,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "حضور و غیاب",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = if (attendanceOverview != null) {
                        "حضور کلی: ${overviewPercentFa(attendanceOverview.overallPercent)}"
                    } else {
                        "حد غیبت: ${JalaliDate.toFaDigits(absenceLimit)}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (onOpenAttendance != null) {
                    Icon(
                        Icons.Default.ChevronLeft,
                        contentDescription = "باز کردن حضور و غیاب",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(start = 2.dp)
                            .size(18.dp)
                    )
                }
            }

            if (attendanceOverview != null && attendanceOverview.overallStats.unrecorded > 0) {
                Text(
                    text = "${JalaliDate.toFaDigits(attendanceOverview.overallStats.unrecorded)} جلسهٔ گذشته ثبت نشده؛ " +
                        "غایب محسوب نمی‌شوند.",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.tertiary
                )
            }

            courses.forEach { section ->
                val stats = statsByCourse[section.course.id] ?: AttendanceStats()
                val summary = overviewByCourse[section.course.id]
                if (summary != null) {
                    CourseAbsenceRow(
                        name = section.courseName,
                        absenceCount = summary.absenceCount,
                        absenceLimit = summary.policy.absenceLimit,
                        percentText = summary.percent?.let { "${JalaliDate.toFaDigits(it.roundToInt())}٪ حضور" },
                        pendingCount = summary.stats.unrecorded,
                        limitState = summary.limitState,
                    )
                } else {
                    CourseAbsenceRow(
                        name = section.courseName,
                        absenceCount = stats.absenceCount,
                        absenceLimit = absenceLimit.takeIf { it > 0 },
                        percentText = null,
                        pendingCount = 0,
                        limitState = null,
                    )
                }
            }

            Text(
                text = if (onOpenAttendance != null) {
                    "برای دیدن جلسه‌های ثبت‌نشده، تاریخچه، سیاست غیبت و شبیه‌ساز بزنید."
                } else {
                    "برای ثبت، روی جلسهٔ کلاس در خانه یا جدول هفتگی بزنید."
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

private fun overviewPercentFa(percent: Double?): String =
    if (percent == null) "—" else "${JalaliDate.toFaDigits(percent.roundToInt())}٪"

@Composable
private fun CourseAbsenceRow(
    name: String,
    absenceCount: Int,
    absenceLimit: Int?,
    percentText: String?,
    pendingCount: Int,
    limitState: AttendanceLimitState?,
) {
    // A zero/unset limit should only warn once an absence actually exists;
    // comparing 0 >= 0 would otherwise flag every course from the first day.
    val atLimit = absenceLimit != null && absenceCount > 0 && absenceCount >= absenceLimit
    val nearOrReached = limitState == AttendanceLimitState.NEAR
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (percentText != null || pendingCount > 0 || absenceLimit == null) {
                Text(
                    text = buildString {
                        if (percentText != null) append(percentText)
                        if (pendingCount > 0) {
                            if (isNotEmpty()) append(" • ")
                            append("${JalaliDate.toFaDigits(pendingCount)} ثبت‌نشده")
                        }
                        if (absenceLimit == null) {
                            if (isNotEmpty()) append(" • ")
                            append("حد ثبت نشده")
                        }
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = if (pendingCount > 0) MaterialTheme.colorScheme.tertiary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        AbsencePill(
            value = absenceCount,
            color = when {
                atLimit -> MaterialTheme.colorScheme.error
                nearOrReached -> MaterialTheme.colorScheme.tertiary
                else -> MaterialTheme.colorScheme.onSurface
            },
            container = when {
                atLimit -> MaterialTheme.colorScheme.errorContainer
                nearOrReached -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f)
                else -> MaterialTheme.colorScheme.surfaceVariant
            }
        )
        if (atLimit || nearOrReached) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (atLimit) {
                    Icon(
                        Icons.Default.WarningAmber,
                        contentDescription = "رسیدن به حد غیبت",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                }
                when {
                    atLimit && absenceLimit > 0 -> Text(
                        text = "${JalaliDate.toFaDigits(absenceCount)} از ${JalaliDate.toFaDigits(absenceLimit)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 1
                    )
                    atLimit -> Text(
                        text = "غیبت ثبت شده",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 1
                    )
                    nearOrReached && absenceLimit != null -> Text(
                        text = "نزدیک حد",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.tertiary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun AbsencePill(
    value: Int,
    color: Color,
    container: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(CircleShape)
            .background(container)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = "غیبت",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
            color = color,
            maxLines = 1
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = JalaliDate.toFaDigits(value),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.5.sp),
            color = color,
            maxLines = 1
        )
    }
}
