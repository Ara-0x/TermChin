package ir.courseplanner.app.ui.screens.schedule

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ir.courseplanner.app.R
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.CourseWithSections
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.data.model.SectionWithSessions
import ir.courseplanner.app.data.model.WeekType
import ir.courseplanner.app.engine.OptimizationPreference
import ir.courseplanner.app.engine.PlannerConstraints
import ir.courseplanner.app.ui.components.ActiveConstraintChips
import ir.courseplanner.app.ui.components.ConstraintCountBadge
import ir.courseplanner.app.ui.presentation.schedule.ScheduleEvent
import ir.courseplanner.app.ui.theme.AuroraCard
import ir.courseplanner.app.ui.theme.AuroraSurface
import ir.courseplanner.app.ui.theme.AuroraTone
import ir.courseplanner.app.ui.theme.TermChinDesign
import ir.courseplanner.app.util.JalaliDate

/**
 * Header snapshot: selected courses + units, how many selected courses have a
 * usable group, and the current strategy/constraint configuration in one line.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScheduleSummaryCard(
    selectedCount: Int,
    selectedCredits: Int,
    validSelectedCount: Int,
    preference: OptimizationPreference,
    constraintCount: Int,
    modifier: Modifier = Modifier
) {
    val missingCount = selectedCount - validSelectedCount
    val configSummary = if (constraintCount > 0) {
        stringResource(R.string.schedule_header_config_summary, preference.titleFa, fa(constraintCount))
    } else {
        preference.titleFa + " • " + stringResource(R.string.schedule_header_config_none)
    }
    AuroraCard(
        modifier = modifier.fillMaxWidth(),
        shape = TermChinDesign.CardShape,
        tone = AuroraTone.Glass,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(TermChinDesign.ControlShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    InfoPill(
                        text = stringResource(
                            R.string.schedule_header_selected_summary,
                            fa(selectedCount),
                            fa(selectedCredits)
                        ),
                        background = MaterialTheme.colorScheme.primaryContainer,
                        foreground = MaterialTheme.colorScheme.onPrimaryContainer,
                        tag = "schedule_summary_selected"
                    )
                    InfoPill(
                        text = stringResource(R.string.schedule_header_valid_summary, fa(validSelectedCount)),
                        background = MaterialTheme.colorScheme.secondaryContainer,
                        foreground = MaterialTheme.colorScheme.onSecondaryContainer,
                        tag = "schedule_summary_valid"
                    )
                    if (missingCount > 0) {
                        InfoPill(
                            text = stringResource(R.string.schedule_header_missing_groups, fa(missingCount)),
                            background = MaterialTheme.colorScheme.errorContainer,
                            foreground = MaterialTheme.colorScheme.onErrorContainer,
                            tag = "schedule_summary_missing"
                        )
                    }
                }
            }
            Text(
                text = configSummary,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("schedule_summary_config")
            )
        }
    }
}

/**
 * Target courses: every active (non-archived) course with a toggle, units,
 * group count / missing-group flag, expandable group & session details, plus
 * bulk select/deselect. Courses without groups stay visibly flagged and are
 * never invented or hidden.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScheduleTargetsCard(
    courses: List<CourseWithSections>,
    onToggleCourse: (Long, Boolean) -> Unit,
    onSelectAll: (Boolean) -> Unit,
    onNavigateCourses: () -> Unit,
    modifier: Modifier = Modifier
) {
    val selected = courses.filter { it.course.isSelectedForGeneration }
    val validSelectedCount = selected.count { it.sections.isNotEmpty() }
    val missingSelected = selected.filter { it.sections.isEmpty() }
    val allSelected = courses.isNotEmpty() && courses.all { it.course.isSelectedForGeneration }
    val noneSelected = courses.none { it.course.isSelectedForGeneration }

    AuroraCard(
        modifier = modifier.fillMaxWidth(),
        shape = TermChinDesign.CardShape,
        tone = AuroraTone.Glass,
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                    text = stringResource(R.string.schedule_section_targets),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() }
                )
            }

            if (courses.isEmpty()) {
                Text(
                    text = stringResource(R.string.schedule_targets_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("schedule_targets_empty")
                )
                OutlinedButton(
                    onClick = onNavigateCourses,
                    shape = TermChinDesign.RowShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text(
                        text = stringResource(R.string.schedule_targets_go_courses),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = { onSelectAll(true) },
                        enabled = !allSelected,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("schedule_select_all")
                    ) {
                        Text(stringResource(R.string.schedule_targets_select_all))
                    }
                    TextButton(
                        onClick = { onSelectAll(false) },
                        enabled = !noneSelected,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("schedule_deselect_all")
                    ) {
                        Text(stringResource(R.string.schedule_targets_deselect_all))
                    }
                }

                Text(
                    text = stringResource(
                        R.string.schedule_targets_summary_valid,
                        fa(validSelectedCount),
                        fa(missingSelected.size)
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("schedule_targets_summary")
                )

                if (missingSelected.isNotEmpty()) {
                    AuroraSurface(
                        shape = TermChinDesign.ControlShape,
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.25f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("schedule_targets_missing_notice")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(
                                    R.string.schedule_targets_no_groups_hint,
                                    missingSelected.joinToString("، ") { it.course.name }
                                ),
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
                    courses.forEach { cws ->
                        TargetCourseRow(
                            cws = cws,
                            onToggle = { checked -> onToggleCourse(cws.course.id, checked) }
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.schedule_targets_archived_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TargetCourseRow(
    cws: CourseWithSections,
    onToggle: (Boolean) -> Unit
) {
    val hasGroups = cws.sections.isNotEmpty()
    val selected = cws.course.isSelectedForGeneration
    var expanded by rememberSaveable(cws.course.id) { mutableStateOf(false) }

    AuroraSurface(
        shape = TermChinDesign.ControlShape,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        },
        border = if (selected) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
        } else {
            null
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag("schedule_target_row_${cws.course.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 2.dp, end = 10.dp, top = 2.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = selected,
                    onCheckedChange = onToggle,
                    modifier = Modifier.testTag("schedule_target_toggle_${cws.course.id}")
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = cws.course.name,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        InfoPill(
                            text = stringResource(R.string.schedule_targets_units, fa(cws.course.credits)),
                            background = MaterialTheme.colorScheme.surface,
                            foreground = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (hasGroups) {
                            InfoPill(
                                text = stringResource(
                                    R.string.schedule_targets_groups_count,
                                    fa(cws.sections.size)
                                ),
                                background = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.8f),
                                foreground = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        } else {
                            InfoPill(
                                text = stringResource(R.string.schedule_targets_no_groups),
                                background = MaterialTheme.colorScheme.errorContainer,
                                foreground = MaterialTheme.colorScheme.onErrorContainer,
                                tag = "schedule_target_no_groups_${cws.course.id}"
                            )
                        }
                    }
                }
            }

            if (hasGroups) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 40.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = { expanded = !expanded },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("schedule_targets_groups_toggle_${cws.course.id}")
                    ) {
                        Text(
                            text = stringResource(
                                if (expanded) R.string.schedule_targets_hide_groups
                                else R.string.schedule_targets_view_groups
                            ),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
                AnimatedVisibility(visible = expanded) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 40.dp, end = 2.dp, bottom = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.schedule_targets_groups_title, cws.course.name),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        cws.sections.forEach { sws ->
                            GroupPreviewCard(sws)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupPreviewCard(sws: SectionWithSessions) {
    AuroraSurface(
        shape = TermChinDesign.RowShape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                InfoPill(
                    text = stringResource(
                        R.string.schedule_group_pill,
                        JalaliDate.toFaDigits(sws.section.sectionCode)
                    ),
                    background = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f),
                    foreground = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = sws.section.instructor.ifBlank { "استاد نامشخص" },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            if (sws.sessions.isEmpty()) {
                Text(
                    text = stringResource(R.string.schedule_targets_group_sessions_empty),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                sws.sessions
                    .sortedWith(compareBy({ it.dayOfWeek }, { it.startTime }))
                    .forEach { session ->
                        val day = ClassSession.getDayName(session.dayOfWeek)
                        val line = if (session.weekType == WeekType.EVERY_WEEK) {
                            stringResource(
                                R.string.schedule_session_line,
                                day,
                                faTime(session.startTime),
                                faTime(session.endTime)
                            )
                        } else {
                            stringResource(
                                R.string.schedule_session_line_parity,
                                day,
                                faTime(session.startTime),
                                faTime(session.endTime),
                                session.weekType.titleFa
                            )
                        }
                        Text(
                            text = line,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
            }
        }
    }
}

/** Compact 2x2 strategy cards; the active strategy is highlighted + explained. */
@Composable
internal fun ScheduleStrategyCard(
    preference: OptimizationPreference,
    onSelect: (OptimizationPreference) -> Unit,
    modifier: Modifier = Modifier
) {
    AuroraCard(
        modifier = modifier.fillMaxWidth(),
        shape = TermChinDesign.CardShape,
        tone = AuroraTone.Glass,
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Default.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.schedule_section_strategy),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() }
                )
            }
            val strategies = OptimizationPreference.values().toList()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                strategies.chunked(2).forEach { rowStrategies ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowStrategies.forEach { strategy ->
                            StrategyCard(
                                preference = strategy,
                                selected = preference == strategy,
                                onClick = { onSelect(strategy) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (rowStrategies.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StrategyCard(
    preference: OptimizationPreference,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AuroraSurface(
        shape = TermChinDesign.RowShape,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        },
        border = if (selected) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
        } else {
            null
        },
        modifier = modifier
            .clip(TermChinDesign.RowShape)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick
            )
            .testTag("strategy_${preference.name}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = if (selected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(top = 1.dp)
                        .size(16.dp)
                )
                Text(
                    text = preference.titleFa,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                text = preference.descriptionFa,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (selected) 3 else 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Constraint summary + trigger for the categorized constraints sheet. All
 * active rules are listed as removable chips with identical semantics to the
 * sheet. The trigger keeps the legacy test tags so the existing UI contract
 * stays intact.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScheduleConstraintsCard(
    constraints: PlannerConstraints,
    selectedCourses: List<CourseWithSections>,
    onOpenSheet: () -> Unit,
    onEvent: (ScheduleEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    AuroraCard(
        modifier = modifier.fillMaxWidth(),
        shape = TermChinDesign.CardShape,
        tone = AuroraTone.Glass,
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Default.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.schedule_section_constraints),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() }
                )
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                InfoPill(
                    text = stringResource(
                        R.string.schedule_constraints_summary_hard,
                        fa(constraints.hardConstraintCount)
                    ),
                    background = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                    foreground = MaterialTheme.colorScheme.onErrorContainer,
                    tag = "schedule_hard_count_pill"
                )
                InfoPill(
                    text = stringResource(
                        R.string.schedule_constraints_summary_soft,
                        fa(constraints.softConstraintCount)
                    ),
                    background = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    foreground = MaterialTheme.colorScheme.onPrimaryContainer,
                    tag = "schedule_soft_count_pill"
                )
            }
            Text(
                text = if (constraints.isEmpty) {
                    stringResource(R.string.schedule_constraints_summary_empty)
                } else {
                    stringResource(R.string.schedule_constraints_summary_hint)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(
                onClick = onOpenSheet,
                shape = TermChinDesign.ControlShape,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("planner_constraints_button")
            ) {
                Icon(
                    Icons.Default.Tune,
                    contentDescription = stringResource(R.string.planner_constraints_button_description),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.planner_constraints_button),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                ConstraintCountBadge(
                    count = constraints.activeConstraintCount,
                    modifier = Modifier.testTag("planner_constraints_button_badge")
                )
            }
            if (!constraints.isEmpty) {
                ActiveConstraintChips(
                    constraints = constraints,
                    selectedCourses = selectedCourses,
                    onRemoveBlockedSlot = { onEvent(ScheduleEvent.RemoveBlockedSlot(it)) },
                    onClearLockedGroup = { onEvent(ScheduleEvent.ClearLockedGroup(it)) },
                    onSetInstructorBanned = { name, banned ->
                        onEvent(ScheduleEvent.SetInstructorBanned(name, banned))
                    },
                    onSetInstructorPreferred = { name, preferred ->
                        onEvent(ScheduleEvent.SetInstructorPreferred(name, preferred))
                    },
                    onSetMaxDaysPerWeek = { onEvent(ScheduleEvent.SetMaxDaysPerWeek(it)) },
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
    }
}

/**
 * Primary generate / regenerate button with the legacy badge tags, a static
 * progress track and the visited-node counter while a long search runs.
 */
@Composable
internal fun ScheduleGenerateSection(
    isGenerating: Boolean,
    generationProgress: Int,
    hasGenerated: Boolean,
    canGenerate: Boolean,
    constraintCount: Int,
    onGenerate: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Button(
            onClick = onGenerate,
            enabled = canGenerate && !isGenerating,
            shape = TermChinDesign.ControlShape,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("generate_schedules_button")
        ) {
            Icon(
                imageVector = if (hasGenerated) Icons.Default.Refresh else Icons.Default.AutoAwesome,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = when {
                    isGenerating -> stringResource(R.string.schedule_generating)
                    hasGenerated -> stringResource(R.string.schedule_regenerate)
                    else -> stringResource(R.string.schedule_generate)
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Start,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            ConstraintCountBadge(
                count = constraintCount,
                modifier = Modifier.testTag("generate_schedules_badge")
            )
        }
        if (!canGenerate && !isGenerating) {
            Text(
                text = stringResource(R.string.schedule_generate_needs_course),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("schedule_generate_needs_course")
            )
        }
        if (isGenerating) {
            StaticProgressTrack(fraction = 0.35f, modifier = Modifier.padding(top = 2.dp))
            Text(
                text = if (generationProgress > 0) {
                    stringResource(R.string.schedule_generating_progress, fa(generationProgress))
                } else {
                    stringResource(R.string.schedule_generating)
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("schedule_generating_progress")
            )
        }
    }
}

/**
 * The authoritative active weekly timetable. Generated options are explicitly
 * described as separate and unsaved until the confirmation flow succeeds; the
 * app has no saved-alternative store, so no mock saved-config list is shown.
 */
@Composable
internal fun ScheduleActiveTimetableCard(
    enrolledSections: List<SectionWithDetails>,
    onOpenTimetable: () -> Unit,
    modifier: Modifier = Modifier
) {
    val courseCount = enrolledSections.map { it.course.id }.distinct().size
    AuroraCard(
        modifier = modifier.fillMaxWidth(),
        shape = TermChinDesign.CardShape,
        tone = AuroraTone.Glass,
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Default.CalendarMonth,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.schedule_active_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() }
                )
            }
            if (enrolledSections.isEmpty()) {
                Text(
                    text = stringResource(R.string.schedule_active_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("schedule_active_empty")
                )
            } else {
                InfoPill(
                    text = stringResource(
                        R.string.schedule_active_summary,
                        fa(courseCount),
                        fa(enrolledSections.size)
                    ),
                    background = MaterialTheme.colorScheme.secondaryContainer,
                    foreground = MaterialTheme.colorScheme.onSecondaryContainer,
                    tag = "schedule_active_summary"
                )
                Text(
                    text = stringResource(R.string.schedule_active_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = onOpenTimetable,
                    shape = TermChinDesign.ControlShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("schedule_active_open_timetable")
                ) {
                    Icon(
                        Icons.Default.CalendarMonth,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.schedule_active_open_timetable),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
