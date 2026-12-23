package ir.courseplanner.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ir.courseplanner.app.R
import ir.courseplanner.app.data.model.CourseWithSections
import ir.courseplanner.app.engine.BlockedSlot
import ir.courseplanner.app.engine.CourseConstraintRemoval
import ir.courseplanner.app.engine.PlannerConstraints
import ir.courseplanner.app.engine.PlannerConstraintType
import ir.courseplanner.app.ui.theme.TermChinDesign
import ir.courseplanner.app.util.JalaliDate
import ir.courseplanner.app.ui.theme.AuroraSurface

private val DAY_NAME_RES = intArrayOf(
    R.string.day_saturday,
    R.string.day_sunday,
    R.string.day_monday,
    R.string.day_tuesday,
    R.string.day_wednesday,
    R.string.day_thursday,
    R.string.day_friday
)

@Composable
fun dayNameFa(dayOfWeek: Int): String =
    stringResource(DAY_NAME_RES.getOrElse(dayOfWeek) { R.string.day_saturday })

@Composable
fun constraintTypeLabel(type: PlannerConstraintType): String = when (type) {
    PlannerConstraintType.BLOCKED_SLOT -> stringResource(R.string.planner_constraint_type_blocked)
    PlannerConstraintType.LOCKED_GROUP -> stringResource(R.string.planner_constraint_type_locked)
    PlannerConstraintType.BANNED_INSTRUCTOR -> stringResource(R.string.planner_constraint_type_banned)
}

/**
 * Formats the structured zero-candidate explanation for the UI: every course
 * whose groups were all removed by hard constraints, together with the exact
 * constraint types that removed them. Returns an empty list when there is
 * nothing to explain (so callers can skip the notice entirely).
 */
@Composable
fun constraintRemovalLines(removals: List<CourseConstraintRemoval>): List<String> {
    val lines = mutableListOf<String>()
    for (removal in removals) {
        val reasons = mutableListOf<String>()
        for (type in removal.constraints) {
            reasons.add(constraintTypeLabel(type))
        }
        lines.add(
            stringResource(
                R.string.planner_constraints_removed_course,
                removal.courseName,
                reasons.joinToString("، ")
            )
        )
    }
    return lines
}

/**
 * Removable chips for every active planner constraint. Shared by the planner
 * screen summary and the bottom sheet so both always show the same state.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ActiveConstraintChips(
    constraints: PlannerConstraints,
    selectedCourses: List<CourseWithSections>,
    onRemoveBlockedSlot: (BlockedSlot) -> Unit,
    onClearLockedGroup: (Long) -> Unit,
    onSetInstructorBanned: (String, Boolean) -> Unit,
    onSetInstructorPreferred: (String, Boolean) -> Unit,
    onSetMaxDaysPerWeek: (Int?) -> Unit,
    modifier: Modifier = Modifier
) {
    val chips = mutableListOf<ActiveChip>()
    for (slot in constraints.blockedSlots) {
        val dayLabel = stringResource(DAY_NAME_RES.getOrElse(slot.dayOfWeek) { R.string.day_saturday })
        val label = stringResource(
            R.string.planner_constraints_blocked_chip,
            dayLabel,
            toFaTimeDigits(slot.startTime),
            toFaTimeDigits(slot.endTime)
        )
        chips.add(ActiveChip(label) { onRemoveBlockedSlot(slot) })
    }
    for ((courseId, sectionId) in constraints.lockedGroups) {
        val course = selectedCourses.firstOrNull { it.course.id == courseId }
        val courseName = course?.course?.name ?: courseId.toString()
        val sectionCode = course?.sections
            ?.firstOrNull { it.section.id == sectionId }
            ?.section?.sectionCode
            ?: sectionId.toString()
        val label = stringResource(
            R.string.planner_constraints_locked_active_chip,
            courseName,
            JalaliDate.toFaDigits(sectionCode)
        )
        chips.add(ActiveChip(label) { onClearLockedGroup(courseId) })
    }
    for (name in constraints.bannedInstructors.sorted()) {
        val label = stringResource(R.string.planner_constraints_banned_chip, name)
        chips.add(ActiveChip(label) { onSetInstructorBanned(name, false) })
    }
    for (name in constraints.preferredInstructors.sorted()) {
        val label = stringResource(R.string.planner_constraints_preferred_chip, name)
        chips.add(ActiveChip(label) { onSetInstructorPreferred(name, false) })
    }
    constraints.maxDaysPerWeek?.let { days ->
        val label = stringResource(
            R.string.planner_constraints_max_days_chip,
            JalaliDate.toFaDigits(days)
        )
        chips.add(ActiveChip(label) { onSetMaxDaysPerWeek(null) })
    }

    if (chips.isEmpty()) {
        Text(
            text = stringResource(R.string.planner_constraints_empty),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }

    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        for (chip in chips) {
            val removeDescription = stringResource(
                R.string.planner_constraints_remove,
                chip.label
            )
            AuroraSurface(
                shape = TermChinDesign.ChipShape,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                )
            ) {
                Row(
                    modifier = Modifier.padding(start = 10.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = chip.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                    IconButton(
                        onClick = chip.onRemove,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = removeDescription,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

private data class ActiveChip(
    val label: String,
    val onRemove: () -> Unit
)

/**
 * Small count badge used on the constraints trigger and generate button.
 * Uses intrinsic padding instead of a fixed size so large font scales never
 * clip the Persian digit count.
 */
@Composable
fun ConstraintCountBadge(
    count: Int,
    modifier: Modifier = Modifier
) {
    if (count <= 0) return
    val faCount = JalaliDate.toFaDigits(count)
    val description = stringResource(R.string.planner_constraints_badge_description, faCount)
    AuroraSurface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.error,
        contentColor = MaterialTheme.colorScheme.onError,
        modifier = modifier.semantics { contentDescription = description }
    ) {
        Text(
            text = faCount,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}

private fun toFaTimeDigits(time: String): String =
    time.map { ch -> if (ch in '0'..'9') JalaliDate.toFaDigits(ch.digitToInt()) else ch.toString() }
        .joinToString("")

/**
 * The full «محدودیت‌ها» bottom-sheet content: blocked slots, locked groups,
 * banned/preferred instructors, max days per week, and removable chips for
 * every active rule. All new copy lives in strings.xml and the layout uses
 * wrapping FlowRows + vertical scroll to stay usable at large font scales.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlannerConstraintsSheet(
    constraints: PlannerConstraints,
    selectedCourses: List<CourseWithSections>,
    onAddBlockedSlot: (Int, String, String) -> Unit,
    onRemoveBlockedSlot: (BlockedSlot) -> Unit,
    onSetLockedGroup: (Long, Long) -> Unit,
    onClearLockedGroup: (Long) -> Unit,
    onSetInstructorBanned: (String, Boolean) -> Unit,
    onSetInstructorPreferred: (String, Boolean) -> Unit,
    onSetMaxDaysPerWeek: (Int?) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedDay by rememberSaveable { mutableStateOf(0) }
    var startTime by rememberSaveable { mutableStateOf("08:00") }
    var endTime by rememberSaveable { mutableStateOf("10:00") }
    var bannedInput by rememberSaveable { mutableStateOf("") }
    var preferredInput by rememberSaveable { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp)
            .testTag("planner_constraints_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.planner_constraints_sheet_title),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() }
            )
            if (!constraints.isEmpty) {
                TextButton(onClick = onClearAll) {
                    Text(stringResource(R.string.planner_constraints_clear_all))
                }
            }
        }

        Text(
            text = stringResource(R.string.planner_constraints_sheet_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Active constraints summary (removable chips)
        Text(
            text = stringResource(R.string.planner_constraints_active_title),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() }
        )
        ActiveConstraintChips(
            constraints = constraints,
            selectedCourses = selectedCourses,
            onRemoveBlockedSlot = onRemoveBlockedSlot,
            onClearLockedGroup = onClearLockedGroup,
            onSetInstructorBanned = onSetInstructorBanned,
            onSetInstructorPreferred = onSetInstructorPreferred,
            onSetMaxDaysPerWeek = onSetMaxDaysPerWeek
        )

        SheetSectionTitle(stringResource(R.string.planner_constraints_blocked_section))
        Text(
            text = stringResource(R.string.planner_constraints_blocked_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = stringResource(R.string.planner_constraints_day_label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            for (day in DAY_NAME_RES.indices) {
                val res = DAY_NAME_RES[day]
                val dayDescription = stringResource(res)
                FilterChip(
                    selected = selectedDay == day,
                    onClick = { selectedDay = day },
                    label = { Text(dayDescription) },
                    modifier = Modifier
                        .testTag("constraints_day_chip_$day")
                        .semantics { contentDescription = dayDescription }
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = startTime,
                onValueChange = { startTime = it },
                label = { Text(stringResource(R.string.planner_constraints_start_label)) },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("constraints_blocked_start")
            )
            OutlinedTextField(
                value = endTime,
                onValueChange = { endTime = it },
                label = { Text(stringResource(R.string.planner_constraints_end_label)) },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("constraints_blocked_end")
            )
        }
        OutlinedButton(
            onClick = { onAddBlockedSlot(selectedDay, startTime, endTime) },
            shape = TermChinDesign.RowShape,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("constraints_add_blocked")
        ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.planner_constraints_add_blocked))
        }

        SheetSectionTitle(stringResource(R.string.planner_constraints_locked_section))
        Text(
            text = stringResource(R.string.planner_constraints_locked_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (selectedCourses.isEmpty()) {
            Text(
                text = stringResource(R.string.planner_constraints_locked_none),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            for (cws in selectedCourses) {
                val lockedSectionId = constraints.lockedGroups[cws.course.id]
                Text(
                    text = cws.course.name,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    for (sectionWithSessions in cws.sections) {
                        val section = sectionWithSessions.section
                        val selected = lockedSectionId == section.id
                        val label = stringResource(
                            R.string.planner_constraints_locked_chip_label,
                            JalaliDate.toFaDigits(section.sectionCode),
                            section.instructor
                        )
                        val description = stringResource(
                            R.string.planner_constraints_locked_chip_description,
                            JalaliDate.toFaDigits(section.sectionCode),
                            section.instructor,
                            cws.course.name
                        )
                        FilterChip(
                            selected = selected,
                            onClick = {
                                if (selected) {
                                    onClearLockedGroup(cws.course.id)
                                } else {
                                    onSetLockedGroup(cws.course.id, section.id)
                                }
                            },
                            label = { Text(label) },
                            leadingIcon = if (selected) {
                                {
                                    Icon(
                                        Icons.Default.Lock,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else null,
                            modifier = Modifier
                                .testTag("constraints_locked_course_${cws.course.id}_section_${section.id}")
                                .semantics { contentDescription = description }
                        )
                    }
                }
            }
        }

        SheetSectionTitle(stringResource(R.string.planner_constraints_instructors_section))
        OutlinedTextField(
            value = bannedInput,
            onValueChange = { bannedInput = it },
            label = { Text(stringResource(R.string.planner_constraints_ban_label)) },
            supportingText = { Text(stringResource(R.string.planner_constraints_ban_hint)) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("constraints_ban_input")
        )
        OutlinedButton(
            onClick = {
                if (bannedInput.isNotBlank()) {
                    onSetInstructorBanned(bannedInput, true)
                    bannedInput = ""
                }
            },
            enabled = bannedInput.isNotBlank(),
            shape = TermChinDesign.RowShape,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("constraints_add_ban")
        ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.planner_constraints_add_ban))
        }
        OutlinedTextField(
            value = preferredInput,
            onValueChange = { preferredInput = it },
            label = { Text(stringResource(R.string.planner_constraints_prefer_label)) },
            supportingText = { Text(stringResource(R.string.planner_constraints_prefer_hint)) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("constraints_prefer_input")
        )
        OutlinedButton(
            onClick = {
                if (preferredInput.isNotBlank()) {
                    onSetInstructorPreferred(preferredInput, true)
                    preferredInput = ""
                }
            },
            enabled = preferredInput.isNotBlank(),
            shape = TermChinDesign.RowShape,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("constraints_add_prefer")
        ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.planner_constraints_add_prefer))
        }

        SheetSectionTitle(stringResource(R.string.planner_constraints_max_days_section))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            FilterChip(
                selected = constraints.maxDaysPerWeek == null,
                onClick = { onSetMaxDaysPerWeek(null) },
                label = { Text(stringResource(R.string.planner_constraints_max_days_none)) },
                modifier = Modifier.testTag("constraints_max_days_none")
            )
            for (days in 1..7) {
                val label = stringResource(
                    R.string.planner_constraints_max_days_value,
                    JalaliDate.toFaDigits(days)
                )
                FilterChip(
                    selected = constraints.maxDaysPerWeek == days,
                    onClick = { onSetMaxDaysPerWeek(days) },
                    label = { Text(label) },
                    modifier = Modifier
                        .testTag("constraints_max_days_$days")
                        .semantics { contentDescription = label }
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Button(
            onClick = onDismiss,
            shape = TermChinDesign.RowShape,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("constraints_done")
        ) {
            Text(stringResource(R.string.planner_constraints_done))
        }
    }
}

@Composable
private fun SheetSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .padding(top = 4.dp)
            .semantics { heading() }
    )
}
