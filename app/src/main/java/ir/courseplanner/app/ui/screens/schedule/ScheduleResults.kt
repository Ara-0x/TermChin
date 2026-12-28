package ir.courseplanner.app.ui.screens.schedule

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ir.courseplanner.app.R
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.data.preferences.UserPreferences
import ir.courseplanner.app.engine.OptimizationPreference
import ir.courseplanner.app.engine.ScheduleEngine
import ir.courseplanner.app.engine.ScoredSchedule
import ir.courseplanner.app.ui.GenerationState
import ir.courseplanner.app.ui.components.TimetableItem
import ir.courseplanner.app.ui.components.WeeklyTimetable
import ir.courseplanner.app.ui.components.constraintRemovalLines
import ir.courseplanner.app.ui.presentation.schedule.ScheduleApplyPreview
import ir.courseplanner.app.ui.presentation.schedule.ScheduleEvent
import ir.courseplanner.app.ui.presentation.schedule.ScheduleUiState
import ir.courseplanner.app.ui.theme.AuroraCard
import ir.courseplanner.app.ui.theme.AuroraOnPrism
import ir.courseplanner.app.ui.theme.AuroraSurface
import ir.courseplanner.app.ui.theme.AuroraTone
import ir.courseplanner.app.ui.theme.TermChinDesign
import ir.courseplanner.app.util.JalaliDate

/**
 * Results area of the schedule builder:
 * - a structured zero-valid-schedule explanation with concrete relaxations,
 * - an alternatives strip comparing rank/labels/days/hours/gaps/start/end and
 *   soft trade-offs,
 * - a detailed card for the selected option (metrics, daily distribution,
 *   soft-violation list, weekly timetable preview, selected groups, manual
 *   group adjustment, explanation trigger and the save button).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScheduleResultsSection(
    state: ScheduleUiState,
    onEvent: (ScheduleEvent) -> Unit,
    onOpenConstraints: () -> Unit,
    onOpenExplanation: () -> Unit,
    onOpenAttendance: (TimetableItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val generationState = state.generationState
    val preferences = state.preferences
    val plannerConstraints = state.plannerConstraints
    val scoredList = generationState.combinations

    if (scoredList.isEmpty()) {
        NoValidScheduleCard(
            generationState = generationState,
            onEditConstraints = onOpenConstraints,
            onRetry = { onEvent(ScheduleEvent.Generate) },
            modifier = modifier
        )
        return
    }

    val currentIndex = generationState.currentIndex.coerceIn(0, scoredList.lastIndex)
    val currentScored = scoredList[currentIndex]
    val isBest = currentIndex == 0
    val totalCredits = currentScored.schedule.sumOf { it.course.credits }
    val currentWarnings = remember(currentScored) {
        ScheduleEngine.findExamWarnings(currentScored.schedule)
    }
    val resultParity = remember(preferences.semesterStartEpochDay, preferences.firstWeekIsOdd) {
        ScheduleEngine.academicWeek(
            JalaliDate.todayEpochDay(),
            preferences.semesterStartEpochDay,
            preferences.firstWeekIsOdd
        )?.parity
    }
    var expandAdjust by remember(currentIndex) { mutableStateOf(false) }

    // Notices: skipped courses, hard-constraint removals and the safety cap.
    val removalLines = constraintRemovalLines(generationState.constraintRemovals)
    val noticeLines = mutableListOf<String>()
    if (generationState.skippedCourses.isNotEmpty()) {
        noticeLines.add(
            stringResource(
                R.string.schedule_notice_skipped,
                generationState.skippedCourses.joinToString("، ")
            )
        )
    }
    if (removalLines.isNotEmpty()) {
        val prefix = stringResource(R.string.planner_constraints_removal_reason_prefix)
        for (line in removalLines) {
            noticeLines.add(prefix + line)
        }
    }
    if (generationState.truncated) {
        noticeLines.add(stringResource(R.string.schedule_notice_truncated))
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.schedule_results_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() }
                )
            }
            Text(
                text = stringResource(
                    R.string.schedule_results_subtitle,
                    fa(maxOf(generationState.totalValid, scoredList.size)),
                    fa(scoredList.size)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("schedule_results_subtitle")
            )
        }

        if (noticeLines.isNotEmpty()) {
            AuroraSurface(
                shape = TermChinDesign.ControlShape,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                border = null,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("schedule_results_notices")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    noticeLines.forEach { line ->
                        Text(
                            text = "• $line",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Soft preference trade-off: valid schedules are still shown; every
        // violated soft rule is named for the selected option.
        val anySoftViolations = scoredList.any { it.softViolations.isNotEmpty() }
        if (anySoftViolations) {
            AuroraSurface(
                shape = TermChinDesign.ControlShape,
                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.42f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.3f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("schedule_soft_tradeoff_notice")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.schedule_results_tradeoff_title),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                    Text(
                        text = stringResource(R.string.schedule_results_tradeoff_body),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    if (currentScored.softViolations.isNotEmpty()) {
                        currentScored.softViolations.forEach { violation ->
                            Text(
                                text = "• ${violation.titleFa}: ${violation.detailFa}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.schedule_results_soft_other),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }
        } else if (plannerConstraints.hasSoftPreferences) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("schedule_soft_ok")
            ) {
                Icon(
                    Icons.Default.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.schedule_results_soft_ok),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Alternatives comparison strip
        Text(
            text = stringResource(R.string.schedule_comparison_title),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() }
        )
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("schedule_comparison_strip"),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(
                items = scoredList,
                key = { index, _ -> "schedule_option_$index" }
            ) { index, scored ->
                AlternativeCard(
                    index = index,
                    scored = scored,
                    selected = index == currentIndex,
                    onClick = { onEvent(ScheduleEvent.SelectCombination(index)) }
                )
            }
        }

        // Detail of the selected option
        AuroraCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("schedule_selected_option"),
            shape = TermChinDesign.CardShape,
            tone = AuroraTone.Glass,
            contentPadding = PaddingValues(16.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Ranked proposal banner
                AuroraCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = TermChinDesign.RowShape,
                    tone = AuroraTone.Prism,
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val prevEnabled = scoredList.size > 1
                        IconButton(
                            onClick = { onEvent(ScheduleEvent.PreviousCombination) },
                            enabled = prevEnabled
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.schedule_option_prev),
                                tint = AuroraOnPrism.copy(alpha = if (prevEnabled) 1f else 0.4f)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (isBest) {
                                    Icon(
                                        Icons.Default.Star,
                                        contentDescription = null,
                                        tint = AuroraOnPrism,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                }
                                Text(
                                    text = if (isBest) {
                                        stringResource(R.string.schedule_option_best)
                                    } else {
                                        stringResource(R.string.schedule_option_title, fa(currentIndex + 1))
                                    },
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                    color = AuroraOnPrism,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                            Text(
                                text = stringResource(
                                    R.string.schedule_option_rank,
                                    fa(currentIndex + 1),
                                    fa(scoredList.size)
                                ) + " • " + stringResource(
                                    R.string.schedule_option_score,
                                    fa(currentScored.score)
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = AuroraOnPrism.copy(alpha = 0.88f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = stringResource(
                                    R.string.schedule_header_selected_summary,
                                    fa(currentScored.schedule.size),
                                    fa(totalCredits)
                                ) + " • " + stringResource(
                                    R.string.schedule_days_unit,
                                    fa(currentScored.activeDaysCount)
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = AuroraOnPrism.copy(alpha = 0.86f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                        IconButton(
                            onClick = { onEvent(ScheduleEvent.NextCombination) },
                            enabled = prevEnabled
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = stringResource(R.string.schedule_option_next),
                                tint = AuroraOnPrism.copy(alpha = if (prevEnabled) 1f else 0.4f)
                            )
                        }
                    }
                }

                // Computed labels (from real result properties) + legacy tags
                val chips = (currentScored.highlights + currentScored.tags).distinct()
                if (chips.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("schedule_option_labels"),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        chips.forEach { label ->
                            val isHighlight = label in currentScored.highlights
                            val bg = if (isHighlight) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                            }
                            val fg = if (isHighlight) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            }
                            Box(
                                modifier = Modifier
                                    .clip(TermChinDesign.ChipShape)
                                    .background(bg)
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = fg,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Six real metrics, responsive column count so labels stay legible.
                val gapValue = fa(currentScored.totalGapMinutes) + " " +
                    stringResource(R.string.schedule_metric_minutes_unit)
                val gapSubtitle = if (currentScored.totalGapMinutes == 0) {
                    stringResource(R.string.schedule_metric_zero_gap)
                } else {
                    stringResource(R.string.schedule_metric_gap_sub)
                }
                val startValue = currentScored.earliestStartMinutes
                    ?.let { faMinutesOfDay(it) } ?: "—"
                val endValue = currentScored.latestEndMinutes
                    ?.let { faMinutesOfDay(it) } ?: "—"
                val metrics = listOf(
                    ScheduleMetric(
                        title = stringResource(R.string.schedule_metric_gap),
                        value = gapValue,
                        subtitle = gapSubtitle,
                        icon = Icons.Default.HourglassEmpty
                    ),
                    ScheduleMetric(
                        title = stringResource(R.string.schedule_metric_days),
                        value = stringResource(R.string.schedule_days_unit, fa(currentScored.activeDaysCount)),
                        subtitle = stringResource(R.string.schedule_metric_days_sub),
                        icon = Icons.Default.CalendarMonth
                    ),
                    ScheduleMetric(
                        title = stringResource(R.string.schedule_metric_hours),
                        value = faHours(currentScored.totalWeeklyHours),
                        subtitle = stringResource(R.string.schedule_metric_hours_sub),
                        icon = Icons.Default.Schedule
                    ),
                    ScheduleMetric(
                        title = stringResource(R.string.schedule_metric_start),
                        value = startValue,
                        subtitle = stringResource(R.string.schedule_metric_start_sub),
                        icon = Icons.Default.Schedule
                    ),
                    ScheduleMetric(
                        title = stringResource(R.string.schedule_metric_end),
                        value = endValue,
                        subtitle = stringResource(R.string.schedule_metric_end_sub),
                        icon = Icons.Default.Schedule
                    ),
                    ScheduleMetric(
                        title = stringResource(R.string.schedule_metric_credits),
                        value = fa(totalCredits),
                        subtitle = stringResource(R.string.schedule_metric_credits_sub),
                        icon = Icons.Default.AutoAwesome
                    )
                )
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val columns = if (maxWidth >= 430.dp) 3 else 2
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("schedule_option_metrics"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        metrics.chunked(columns).forEach { rowMetrics ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowMetrics.forEach { metric ->
                                    MetricBox(
                                        metric = metric,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                repeat(columns - rowMetrics.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                // Daily distribution
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("schedule_daily_distribution"),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.schedule_daily_distribution_title),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (currentScored.dailyLoads.isEmpty()) {
                        Text(
                            text = stringResource(R.string.schedule_option_no_days),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            currentScored.dailyLoads.forEach { load ->
                                AuroraSurface(
                                    shape = TermChinDesign.ChipShape,
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    border = null
                                ) {
                                    Text(
                                        text = stringResource(
                                            R.string.schedule_option_day_chip,
                                            ClassSession.getDayName(load.dayOfWeek),
                                            fa(load.sessionCount),
                                            fa(load.classMinutes)
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Unsatisfied soft preferences for this exact option
                if (currentScored.softViolations.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("schedule_option_soft_violations"),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.schedule_option_explanation_soft),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        currentScored.softViolations.forEach { violation ->
                            Text(
                                text = "• ${violation.titleFa}: ${violation.detailFa}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Weekly timetable preview (same component as the active timetable)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("schedule_option_timetable")
                ) {
                    WeeklyTimetable(
                        sections = currentScored.schedule,
                        showThursday = preferences.showThursday,
                        density = preferences.timetableDensity,
                        currentParity = resultParity,
                        onOpenAttendance = onOpenAttendance,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (currentWarnings.isNotEmpty()) {
                    AuroraSurface(
                        shape = TermChinDesign.ControlShape,
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.3f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("schedule_exam_warnings")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "${fa(currentWarnings.size)} هشدار امتحانی (ساعت نامشخص) — مانع برنامه نیست، ولی بررسی کن:",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.error
                            )
                            currentWarnings.forEach { warning ->
                                Text(
                                    text = "• ${warning.descriptionFa}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = onOpenExplanation,
                    shape = TermChinDesign.ControlShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("schedule_option_why_button")
                ) {
                    Icon(
                        Icons.Default.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.schedule_option_why),
                        fontWeight = FontWeight.Bold
                    )
                }

                // Selected groups for every course in this option
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.schedule_option_groups_title),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    GroupLegendList(schedule = currentScored.schedule)
                }

                // Manual group adjustment with immediate validation in the VM
                OutlinedButton(
                    onClick = { expandAdjust = !expandAdjust },
                    enabled = generationState.isComplete,
                    shape = TermChinDesign.ControlShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("schedule_adjust_toggle")
                ) {
                    Icon(
                        Icons.Default.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(
                            if (expandAdjust) R.string.schedule_option_adjust_collapse
                            else R.string.schedule_option_adjust_toggle
                        ),
                        fontWeight = FontWeight.Bold
                    )
                }
                if (expandAdjust) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("schedule_option_adjust_panel"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.schedule_option_adjust_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        currentScored.schedule.forEach { section ->
                            val courseWithSections = state.coursesWithSections
                                .firstOrNull { it.course.id == section.course.id }
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.schedule_option_adjust_course,
                                        section.course.name
                                    ),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                val groups = courseWithSections?.sections.orEmpty()
                                if (groups.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.schedule_option_groups_empty),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        groups.forEach { group ->
                                            val isCurrent = group.section.id == section.section.id
                                            FilterChip(
                                                selected = isCurrent,
                                                onClick = {
                                                    if (!isCurrent) {
                                                        onEvent(
                                                            ScheduleEvent.AdjustCurrentGroup(
                                                                courseId = section.course.id,
                                                                sectionId = group.section.id
                                                            )
                                                        )
                                                    }
                                                },
                                                label = {
                                                    Text(
                                                        text = stringResource(
                                                            R.string.schedule_group_pill,
                                                            JalaliDate.toFaDigits(group.section.sectionCode)
                                                        ) + " • " + group.section.instructor.ifBlank { "استاد نامشخص" },
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.widthIn(max = 200.dp)
                                                    )
                                                },
                                                modifier = Modifier.testTag(
                                                    "schedule_adjust_course_${section.course.id}_section_${group.section.id}"
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Save — explicit preview/confirmation flow, never auto-save
                Button(
                    onClick = { onEvent(ScheduleEvent.RequestApplyGeneratedSchedule) },
                    enabled = generationState.canApplyCurrent && !state.isSaving,
                    shape = TermChinDesign.ControlShape,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("apply_generated_schedule_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (state.isSaving) {
                            stringResource(R.string.schedule_apply_saving)
                        } else {
                            stringResource(R.string.schedule_option_apply)
                        },
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (!generationState.isComplete) {
                    Text(
                        text = stringResource(R.string.schedule_option_incomplete),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("schedule_apply_incomplete_notice")
                    )
                }
                Text(
                    text = stringResource(R.string.schedule_apply_unsaved_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private data class ScheduleMetric(
    val title: String,
    val value: String,
    val subtitle: String,
    val icon: ImageVector
)

@Composable
private fun MetricBox(
    metric: ScheduleMetric,
    modifier: Modifier = Modifier
) {
    AuroraSurface(
        shape = TermChinDesign.RowShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = null,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = metric.title,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = metric.icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = metric.value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = metric.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * One compact alternative in the comparison strip: rank/labels, score, days,
 * hours, idle gap, start–end window, per-day distribution and the count of
 * traded-off soft preferences. Tapping selects it without touching config.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlternativeCard(
    index: Int,
    scored: ScoredSchedule,
    selected: Boolean,
    onClick: () -> Unit
) {
    val gapText = if (scored.totalGapMinutes == 0) {
        stringResource(R.string.schedule_metric_zero_gap)
    } else {
        fa(scored.totalGapMinutes) + " " + stringResource(R.string.schedule_metric_minutes_unit)
    }
    val metricsLine = stringResource(
        R.string.schedule_strip_metrics,
        fa(scored.activeDaysCount),
        faHours(scored.totalWeeklyHours),
        gapText
    )
    val timeRange = if (scored.earliestStartMinutes != null && scored.latestEndMinutes != null) {
        stringResource(
            R.string.schedule_option_time_range,
            faMinutesOfDay(scored.earliestStartMinutes),
            faMinutesOfDay(scored.latestEndMinutes)
        )
    } else {
        "—"
    }
    val dayParts = mutableListOf<String>()
    for (load in scored.dailyLoads) {
        dayParts.add(
            stringResource(
                R.string.schedule_compact_day_load,
                ClassSession.getDayName(load.dayOfWeek),
                fa(load.sessionCount)
            )
        )
    }
    val daySummary = if (dayParts.isEmpty()) {
        stringResource(R.string.schedule_option_no_days)
    } else {
        dayParts.joinToString("، ")
    }
    val softLine = if (scored.softViolations.isNotEmpty()) {
        stringResource(R.string.schedule_option_soft_count, fa(scored.softViolations.size))
    } else {
        null
    }

    AuroraSurface(
        onClick = onClick,
        shape = TermChinDesign.RowShape,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        },
        border = if (selected) {
            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        },
        modifier = Modifier
            .width(244.dp)
            .testTag("schedule_option_card_$index")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (index == 0) {
                        Icon(
                            Icons.Default.Star,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = if (index == 0) {
                            stringResource(R.string.schedule_option_best)
                        } else {
                            stringResource(R.string.schedule_option_title, fa(index + 1))
                        },
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                InfoPill(
                    text = stringResource(R.string.schedule_option_score, fa(scored.score)),
                    background = MaterialTheme.colorScheme.primaryContainer,
                    foreground = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            if (scored.highlights.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    scored.highlights.forEach { highlight ->
                        InfoPill(
                            text = highlight,
                            background = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.8f),
                            foreground = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
            Text(
                text = metricsLine,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = timeRange,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = daySummary,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (softLine != null) {
                InfoPill(
                    text = softLine,
                    background = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                    foreground = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    }
}

/**
 * Zero-valid-schedule state. Explains hard-constraint removals per course,
 * impossible course pairs, active hard limits and concrete relaxation
 * suggestions, with direct actions to edit constraints or retry.
 */
@Composable
private fun NoValidScheduleCard(
    generationState: GenerationState,
    onEditConstraints: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val diagnosis = generationState.diagnosis
    val removalLines = constraintRemovalLines(generationState.constraintRemovals)
    val hasStructured = diagnosis != null && (
        diagnosis.impossiblePairs.isNotEmpty() ||
            diagnosis.activeHardLimits.isNotEmpty() ||
            diagnosis.suggestions.isNotEmpty()
        )
    val hasCourseLists = generationState.skippedCourses.isNotEmpty() || removalLines.isNotEmpty()
    val mainBody = if (hasStructured || hasCourseLists) {
        stringResource(R.string.schedule_empty_default)
    } else {
        generationState.message ?: stringResource(R.string.schedule_empty_default)
    }

    AuroraSurface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("schedule_empty_state"),
        shape = TermChinDesign.CardShape,
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.3f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    Icons.Default.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(22.dp)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.schedule_empty_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = mainBody,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.testTag("schedule_empty_message")
                    )
                }
            }

            if (generationState.skippedCourses.isNotEmpty()) {
                Text(
                    text = stringResource(
                        R.string.schedule_notice_skipped,
                        generationState.skippedCourses.joinToString("، ")
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }

            if (removalLines.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = stringResource(R.string.planner_constraints_removal_reason_prefix).trim(),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    removalLines.forEach { line ->
                        Text(
                            text = "• $line",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            if (diagnosis != null && diagnosis.impossiblePairs.isNotEmpty()) {
                Column(
                    modifier = Modifier.testTag("schedule_empty_impossible_pairs"),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.schedule_empty_impossible_title),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    diagnosis.impossiblePairs.forEach { pair ->
                        Text(
                            text = "• " + stringResource(
                                R.string.schedule_empty_impossible_pair,
                                pair.courseA,
                                pair.courseB,
                                pair.detailFa
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            if (diagnosis != null && diagnosis.activeHardLimits.isNotEmpty()) {
                Column(
                    modifier = Modifier.testTag("schedule_empty_hard_limits"),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.schedule_empty_limits_title),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    diagnosis.activeHardLimits.forEach { limit ->
                        Text(
                            text = "• $limit",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            if (diagnosis != null && diagnosis.suggestions.isNotEmpty()) {
                Column(
                    modifier = Modifier.testTag("schedule_empty_suggestions"),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.schedule_empty_suggestions_title),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    diagnosis.suggestions.forEach { suggestion ->
                        Text(
                            text = "• $suggestion",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onEditConstraints,
                    shape = TermChinDesign.ControlShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("schedule_empty_edit_constraints")
                ) {
                    Icon(
                        Icons.Default.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.schedule_empty_edit_constraints),
                        fontWeight = FontWeight.Bold
                    )
                }
                OutlinedButton(
                    onClick = onRetry,
                    shape = TermChinDesign.ControlShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("schedule_empty_retry")
                ) {
                    Text(
                        text = stringResource(R.string.schedule_empty_retry),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

/**
 * Bottom-sheet content explaining a specific option: actual rank/trade-offs
 * from [ScheduleEngine.explainSchedule], the full score breakdown, and labels.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScheduleExplanationContent(
    scored: ScoredSchedule,
    preference: OptimizationPreference,
    all: List<ScoredSchedule>,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reasons = remember(scored, preference, all) {
        ScheduleEngine.explainSchedule(scored, preference, all)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp)
            .testTag("schedule_explanation_sheet"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.schedule_option_explanation_title),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() }
            )
            IconButton(onClick = onClose) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = stringResource(R.string.schedule_explanation_close)
                )
            }
        }

        SheetHeading(stringResource(R.string.schedule_option_explanation_reasons))
        reasons.forEach { line ->
            if (line.startsWith("•")) {
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Spacer(modifier = Modifier.height(2.dp))
        SheetHeading(stringResource(R.string.schedule_option_explanation_breakdown))
        scored.breakdown.forEach { component ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (component.delta >= 0) {
                        "✓ ${component.labelFa}"
                    } else {
                        "− ${component.labelFa}"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = if (component.delta >= 0) {
                        "+${fa(component.delta)}"
                    } else {
                        "−${fa(-component.delta)}"
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (component.delta >= 0) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    }
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.schedule_score_final),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = fa(scored.score),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
        }

        if (scored.tags.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                scored.tags.forEach { tag ->
                    InfoPill(
                        text = tag,
                        background = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        foreground = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        Button(
            onClick = onClose,
            shape = TermChinDesign.ControlShape,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("schedule_explanation_close_button")
        ) {
            Text(
                text = stringResource(R.string.schedule_explanation_close),
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/**
 * Explicit save-confirmation sheet. Shows the EXACT timetable preview and group
 * list that will be written, states whether an active timetable is replaced
 * (with the affected course names), and only writes after confirmation.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScheduleApplyPreviewContent(
    preview: ScheduleApplyPreview,
    isSaving: Boolean,
    preferences: UserPreferences,
    resultParity: ScheduleEngine.WeekParity?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp)
            .testTag("schedule_apply_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.schedule_apply_sheet_title),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            text = stringResource(R.string.schedule_apply_sheet_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (preview.replacesExisting) {
            AuroraSurface(
                shape = TermChinDesign.ControlShape,
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("schedule_apply_replace_warning")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.schedule_apply_replace_warning_title),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                    Text(
                        text = stringResource(
                            R.string.schedule_apply_replace_warning_body,
                            preview.existingCourseNames.joinToString("، ")
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        } else {
            AuroraSurface(
                shape = TermChinDesign.ControlShape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("schedule_apply_first_time")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.schedule_apply_first_time_title),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        SheetHeading(stringResource(R.string.schedule_apply_timetable_title))
        WeeklyTimetable(
            sections = preview.schedule,
            showThursday = preferences.showThursday,
            density = preferences.timetableDensity,
            currentParity = resultParity,
            modifier = Modifier.fillMaxWidth()
        )

        SheetHeading(
            stringResource(
                R.string.schedule_apply_groups_title,
                fa(preview.schedule.size)
            )
        )
        GroupLegendList(
            schedule = preview.schedule,
            tagPrefix = "schedule_apply_group_line"
        )

        Button(
            onClick = onConfirm,
            enabled = !isSaving,
            shape = TermChinDesign.ControlShape,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("apply_confirm_button")
        ) {
            Icon(
                imageVector = if (preview.replacesExisting) Icons.Default.Warning else Icons.Default.Check,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = when {
                    isSaving -> stringResource(R.string.schedule_apply_saving)
                    preview.replacesExisting -> stringResource(R.string.schedule_apply_replace_confirm)
                    else -> stringResource(R.string.schedule_apply_confirm)
                },
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        OutlinedButton(
            onClick = onDismiss,
            enabled = !isSaving,
            shape = TermChinDesign.ControlShape,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("apply_cancel_button")
        ) {
            Text(
                text = stringResource(R.string.schedule_apply_cancel),
                fontWeight = FontWeight.Bold
            )
        }
    }
}
