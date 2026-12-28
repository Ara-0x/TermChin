package ir.courseplanner.app.ui.screens.schedule

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ir.courseplanner.app.R
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.engine.ScheduleEngine
import ir.courseplanner.app.ui.theme.AuroraSurface
import ir.courseplanner.app.ui.theme.CourseColorListDark
import ir.courseplanner.app.ui.theme.CourseColorListLight
import ir.courseplanner.app.ui.theme.TermChinDesign
import ir.courseplanner.app.ui.theme.isDarkTheme
import ir.courseplanner.app.util.JalaliDate
import java.util.Locale

/** Persian digits for a non-negative integer. */
internal fun fa(value: Int): String = JalaliDate.toFaDigits(value)

/** Converts the Latin digits inside a time string ("08:30") to Persian digits. */
internal fun faTime(raw: String): String = raw.map { ch ->
    if (ch in '0'..'9') JalaliDate.toFaDigits(ch.digitToInt()) else ch.toString()
}.joinToString("")

/** "12.5" -> "۱۲٫۵" (Persian decimal separator). */
internal fun faHours(hours: Float): String =
    JalaliDate.toFaDigits(String.format(Locale.ROOT, "%.1f", hours).replace('.', '٫'))

/** "HH:mm" (Persian digits) for minutes from midnight. */
internal fun faMinutesOfDay(minutes: Int): String = faTime(ScheduleEngine.formatTime(minutes))

/**
 * Same color assignment as [WeeklyTimetable]: distinct course codes in the
 * given section order map onto the shared course palette. Used so group lines
 * next to a timetable preview carry the exact color of their timetable block.
 */
@Composable
internal fun rememberCourseColorMap(sections: List<SectionWithDetails>): Map<String, Color> {
    val isDark = isDarkTheme()
    return remember(sections, isDark) {
        val palette = if (isDark) CourseColorListDark else CourseColorListLight
        sections.map { it.courseCode }.distinct()
            .mapIndexed { index, code -> code to palette[index % palette.size] }
            .toMap()
    }
}

/** Compact rounded label used for counts and active-state summaries. */
@Composable
internal fun InfoPill(
    text: String,
    background: Color,
    foreground: Color,
    modifier: Modifier = Modifier,
    tag: String? = null
) {
    AuroraSurface(
        modifier = if (tag != null) modifier.testTag(tag) else modifier,
        shape = TermChinDesign.PillShape,
        color = background,
        contentColor = foreground,
        border = null
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = foreground,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

/** Small section title used inside cards and sheets. */
@Composable
internal fun SheetHeading(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
    )
}

/**
 * The list of selected groups of a concrete schedule, each with a course color
 * dot identical to the timetable preview and a compact session line. Shared by
 * the result options and the save-confirmation preview so they never disagree.
 */
@Composable
internal fun GroupLegendList(
    schedule: List<SectionWithDetails>,
    modifier: Modifier = Modifier,
    tagPrefix: String = "schedule_group_line"
) {
    val colors = rememberCourseColorMap(schedule)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (schedule.isEmpty()) {
            Text(
                text = stringResource(R.string.schedule_option_groups_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@Column
        }
        schedule.forEach { section ->
            val color = colors[section.courseCode] ?: MaterialTheme.colorScheme.primary
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(color)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(
                            R.string.schedule_option_group_line,
                            section.course.name,
                            JalaliDate.toFaDigits(section.section.sectionCode),
                            section.instructor.ifBlank { "استاد نامشخص" }
                        ),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("${tagPrefix}_${section.course.id}")
                    )
                    val sessionSummary = section.sessions
                        .sortedWith(compareBy({ it.dayOfWeek }, { it.startTime }))
                        .joinToString("، ") { session ->
                            val day = ClassSession.getDayName(session.dayOfWeek)
                            val range = "${faTime(session.startTime)}–${faTime(session.endTime)}"
                            if (session.weekType == ir.courseplanner.app.data.model.WeekType.EVERY_WEEK) {
                                "$day $range"
                            } else {
                                "$day $range (${session.weekType.titleFa})"
                            }
                        }
                    if (sessionSummary.isNotEmpty()) {
                        Text(
                            text = sessionSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

/** Static, non-animated progress track (safe for tests and low-end devices). */
@Composable
internal fun StaticProgressTrack(
    fraction: Float,
    modifier: Modifier = Modifier
) {
    val safe = fraction.coerceIn(0.05f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(TermChinDesign.PillShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(safe)
                .fillMaxHeight()
                .clip(TermChinDesign.PillShape)
                .background(MaterialTheme.colorScheme.primary)
        )
    }
}
