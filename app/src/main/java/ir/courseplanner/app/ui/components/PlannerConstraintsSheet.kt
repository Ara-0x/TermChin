package ir.courseplanner.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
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
import ir.courseplanner.app.ui.theme.AuroraSurface
import ir.courseplanner.app.ui.theme.TermChinDesign
import ir.courseplanner.app.util.JalaliDate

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
private fun dayNamesFa(): List<String> {
    val names = mutableListOf<String>()
    for (res in DAY_NAME_RES) {
        names.add(stringResource(res))
    }
    return names
}

@Composable
fun constraintTypeLabel(type: PlannerConstraintType): String = when (type) {
    PlannerConstraintType.BLOCKED_SLOT -> stringResource(R.string.planner_constraint_type_blocked)
    PlannerConstraintType.LOCKED_GROUP -> stringResource(R.string.planner_constraint_type_locked)
    PlannerConstraintType.BANNED_INSTRUCTOR -> stringResource(R.string.planner_constraint_type_banned)
    PlannerConstraintType.EARLIEST_START -> stringResource(R.string.planner_constraint_type_earliest_start)
    PlannerConstraintType.LATEST_END -> stringResource(R.string.planner_constraint_type_latest_end)
    PlannerConstraintType.UNAVAILABLE_DAY -> stringResource(R.string.planner_constraint_type_unavailable_day)
    PlannerConstraintType.MAX_CLASSES_PER_DAY -> stringResource(R.string.planner_constraint_type_max_classes_per_day)
    PlannerConstraintType.MAX_DAILY_CREDITS -> stringResource(R.string.planner_constraint_type_max_daily_credits)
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
    modifier: Modifier = Modifier,
    onSetEarliestStart: (String?) -> Unit = {},
    onSetLatestEnd: (String?) -> Unit = {},
    onSetUnavailableDay: (Int, Boolean) -> Unit = { _, _ -> },
    onSetPreferredDay: (Int, Boolean) -> Unit = { _, _ -> },
    onSetAvoidedDay: (Int, Boolean) -> Unit = { _, _ -> },
    onRemovePreferredFreeSlot: (BlockedSlot) -> Unit = {},
    onSetMaxClassesPerDay: (Int?) -> Unit = {},
    onSetPreferredClassesPerDay: (Int?) -> Unit = {},
    onSetMaxDailyCredits: (Int?) -> Unit = {},
    onSetBalanceDailyLoad: (Boolean) -> Unit = {},
    onSetMaxGapMinutes: (Int?) -> Unit = {},
    onSetPreferConsecutiveClasses: (Boolean) -> Unit = {},
    onSetPreferShorterWaits: (Boolean) -> Unit = {},
    onSetMaxLongGapsPerDay: (Int?) -> Unit = {}
) {
    val chips = mutableListOf<ActiveChip>()
    val dayNames = dayNamesFa()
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
    constraints.earliestStartTime?.let { time ->
        val label = stringResource(R.string.planner_constraints_chip_earliest, toFaTimeDigits(time))
        chips.add(ActiveChip(label) { onSetEarliestStart(null) })
    }
    constraints.latestEndTime?.let { time ->
        val label = stringResource(R.string.planner_constraints_chip_latest, toFaTimeDigits(time))
        chips.add(ActiveChip(label) { onSetLatestEnd(null) })
    }
    if (constraints.unavailableDays.isNotEmpty()) {
        val days = constraints.unavailableDays.sorted().joinToString("، ") { dayNames[it] }
        chips.add(
            ActiveChip(stringResource(R.string.planner_constraints_chip_unavailable, days)) {
                // Removing the chip clears all unavailable days at once.
                for (day in constraints.unavailableDays.sorted().toList()) {
                    onSetUnavailableDay(day, false)
                }
            }
        )
    }
    if (constraints.preferredDays.isNotEmpty()) {
        val days = constraints.preferredDays.sorted().joinToString("، ") { dayNames[it] }
        chips.add(
            ActiveChip(stringResource(R.string.planner_constraints_chip_preferred_days, days)) {
                for (day in constraints.preferredDays.sorted().toList()) {
                    onSetPreferredDay(day, false)
                }
            }
        )
    }
    if (constraints.avoidedDays.isNotEmpty()) {
        val days = constraints.avoidedDays.sorted().joinToString("، ") { dayNames[it] }
        chips.add(
            ActiveChip(stringResource(R.string.planner_constraints_chip_avoided_days, days)) {
                for (day in constraints.avoidedDays.sorted().toList()) {
                    onSetAvoidedDay(day, false)
                }
            }
        )
    }
    for (slot in constraints.preferredFreeSlots) {
        val dayLabel = stringResource(DAY_NAME_RES.getOrElse(slot.dayOfWeek) { R.string.day_saturday })
        val label = stringResource(
            R.string.planner_constraints_free_chip,
            dayLabel,
            toFaTimeDigits(slot.startTime),
            toFaTimeDigits(slot.endTime)
        )
        chips.add(ActiveChip(label) { onRemovePreferredFreeSlot(slot) })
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
    constraints.maxClassesPerDay?.let { count ->
        val label = stringResource(
            R.string.planner_constraints_chip_max_classes,
            JalaliDate.toFaDigits(count)
        )
        chips.add(ActiveChip(label) { onSetMaxClassesPerDay(null) })
    }
    constraints.preferredClassesPerDay?.let { count ->
        val label = stringResource(
            R.string.planner_constraints_chip_preferred_classes,
            JalaliDate.toFaDigits(count)
        )
        chips.add(ActiveChip(label) { onSetPreferredClassesPerDay(null) })
    }
    constraints.maxDailyCredits?.let { credits ->
        val label = stringResource(
            R.string.planner_constraints_chip_max_credits,
            JalaliDate.toFaDigits(credits)
        )
        chips.add(ActiveChip(label) { onSetMaxDailyCredits(null) })
    }
    if (constraints.balanceDailyLoad) {
        chips.add(
            ActiveChip(stringResource(R.string.planner_constraints_chip_balance)) {
                onSetBalanceDailyLoad(false)
            }
        )
    }
    constraints.maxGapMinutes?.let { minutes ->
        val label = stringResource(
            R.string.planner_constraints_chip_max_gap,
            JalaliDate.toFaDigits(minutes)
        )
        chips.add(ActiveChip(label) { onSetMaxGapMinutes(null) })
    }
    if (constraints.preferConsecutiveClasses) {
        chips.add(
            ActiveChip(stringResource(R.string.planner_constraints_chip_consecutive)) {
                onSetPreferConsecutiveClasses(false)
            }
        )
    }
    if (constraints.preferShorterWaits) {
        chips.add(
            ActiveChip(stringResource(R.string.planner_constraints_chip_shorter_waits)) {
                onSetPreferShorterWaits(false)
            }
        )
    }
    constraints.maxLongGapsPerDay?.let { count ->
        val label = stringResource(
            R.string.planner_constraints_chip_long_gaps,
            JalaliDate.toFaDigits(count)
        )
        chips.add(ActiveChip(label) { onSetMaxLongGapsPerDay(null) })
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
                border = BorderStroke(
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

private fun faNumber(value: Int): String = JalaliDate.toFaDigits(value)

/**
 * The full «محدودیت‌ها» bottom-sheet content, grouped into five expandable
 * categories (all expanded by default). Hard rules are marked «سخت» and remove
 * candidates before search; soft rules are marked «نرم» and only shape ranking.
 * Legacy test tags / callback contracts are preserved for every existing rule.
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
    modifier: Modifier = Modifier,
    onSetEarliestStart: (String?) -> Unit = {},
    onSetLatestEnd: (String?) -> Unit = {},
    onSetUnavailableDay: (Int, Boolean) -> Unit = { _, _ -> },
    onSetPreferredDay: (Int, Boolean) -> Unit = { _, _ -> },
    onSetAvoidedDay: (Int, Boolean) -> Unit = { _, _ -> },
    onAddPreferredFreeSlot: (Int, String, String) -> Unit = { _, _, _ -> },
    onRemovePreferredFreeSlot: (BlockedSlot) -> Unit = {},
    onSetMaxClassesPerDay: (Int?) -> Unit = {},
    onSetPreferredClassesPerDay: (Int?) -> Unit = {},
    onSetMaxDailyCredits: (Int?) -> Unit = {},
    onSetBalanceDailyLoad: (Boolean) -> Unit = {},
    onSetMaxGapMinutes: (Int?) -> Unit = {},
    onSetPreferConsecutiveClasses: (Boolean) -> Unit = {},
    onSetPreferShorterWaits: (Boolean) -> Unit = {},
    onSetMaxLongGapsPerDay: (Int?) -> Unit = {}
) {
    var selectedDay by rememberSaveable { mutableStateOf(0) }
    var startTime by rememberSaveable { mutableStateOf("08:00") }
    var endTime by rememberSaveable { mutableStateOf("10:00") }
    var bannedInput by rememberSaveable { mutableStateOf("") }
    var preferredInput by rememberSaveable { mutableStateOf("") }
    var freeDay by rememberSaveable { mutableStateOf(0) }
    var freeStart by rememberSaveable { mutableStateOf("12:00") }
    var freeEnd by rememberSaveable { mutableStateOf("14:00") }
    var earliestInput by rememberSaveable(constraints.earliestStartTime) {
        mutableStateOf(constraints.earliestStartTime.orEmpty())
    }
    var latestInput by rememberSaveable(constraints.latestEndTime) {
        mutableStateOf(constraints.latestEndTime.orEmpty())
    }

    var timeExpanded by rememberSaveable { mutableStateOf(true) }
    var daysExpanded by rememberSaveable { mutableStateOf(true) }
    var gapExpanded by rememberSaveable { mutableStateOf(true) }
    var dailyExpanded by rememberSaveable { mutableStateOf(true) }
    var personalExpanded by rememberSaveable { mutableStateOf(true) }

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
            text = stringResource(R.string.planner_constraints_sheet_subtitle_v2),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Compact hard/soft counters.
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ConstraintSummaryPill(
                text = stringResource(
                    R.string.schedule_constraints_summary_hard,
                    faNumber(constraints.hardConstraintCount)
                ),
                tone = PillTone.Hard
            )
            ConstraintSummaryPill(
                text = stringResource(
                    R.string.schedule_constraints_summary_soft,
                    faNumber(constraints.softConstraintCount)
                ),
                tone = PillTone.Soft
            )
        }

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
            onSetMaxDaysPerWeek = onSetMaxDaysPerWeek,
            onSetEarliestStart = onSetEarliestStart,
            onSetLatestEnd = onSetLatestEnd,
            onSetUnavailableDay = onSetUnavailableDay,
            onSetPreferredDay = onSetPreferredDay,
            onSetAvoidedDay = onSetAvoidedDay,
            onRemovePreferredFreeSlot = onRemovePreferredFreeSlot,
            onSetMaxClassesPerDay = onSetMaxClassesPerDay,
            onSetPreferredClassesPerDay = onSetPreferredClassesPerDay,
            onSetMaxDailyCredits = onSetMaxDailyCredits,
            onSetBalanceDailyLoad = onSetBalanceDailyLoad,
            onSetMaxGapMinutes = onSetMaxGapMinutes,
            onSetPreferConsecutiveClasses = onSetPreferConsecutiveClasses,
            onSetPreferShorterWaits = onSetPreferShorterWaits,
            onSetMaxLongGapsPerDay = onSetMaxLongGapsPerDay
        )

        // ---------------- Category: time window + blocked slots ----------------
        CategoryHeader(
            title = stringResource(R.string.planner_constraints_cat_time),
            hardCount = 2 + constraints.blockedSlots.size,
            expanded = timeExpanded,
            onToggle = { timeExpanded = !timeExpanded },
            testTag = "constraints_category_time"
        )
        if (timeExpanded) {
            Text(
                text = stringResource(R.string.planner_constraints_earliest_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = earliestInput,
                    onValueChange = { earliestInput = it },
                    placeholder = { Text("09:00") },
                    supportingText = { Text(stringResource(R.string.planner_constraints_earliest_hint)) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("constraints_earliest_input")
                )
                if (constraints.earliestStartTime != null) {
                    TextButton(
                        onClick = {
                            earliestInput = ""
                            onSetEarliestStart(null)
                        },
                        modifier = Modifier.testTag("constraints_earliest_clear")
                    ) {
                        Text(stringResource(R.string.planner_constraints_time_clear))
                    }
                }
            }
            OutlinedButton(
                onClick = { onSetEarliestStart(earliestInput.trim().takeIf { it.isNotEmpty() }) },
                shape = TermChinDesign.RowShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("constraints_earliest_apply")
            ) {
                Text(stringResource(R.string.planner_constraints_time_apply))
            }

            Text(
                text = stringResource(R.string.planner_constraints_latest_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = latestInput,
                    onValueChange = { latestInput = it },
                    placeholder = { Text("18:00") },
                    supportingText = { Text(stringResource(R.string.planner_constraints_latest_hint)) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("constraints_latest_input")
                )
                if (constraints.latestEndTime != null) {
                    TextButton(
                        onClick = {
                            latestInput = ""
                            onSetLatestEnd(null)
                        },
                        modifier = Modifier.testTag("constraints_latest_clear")
                    ) {
                        Text(stringResource(R.string.planner_constraints_time_clear))
                    }
                }
            }
            OutlinedButton(
                onClick = { onSetLatestEnd(latestInput.trim().takeIf { it.isNotEmpty() }) },
                shape = TermChinDesign.RowShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("constraints_latest_apply")
            ) {
                Text(stringResource(R.string.planner_constraints_time_apply))
            }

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
        }

        // ---------------- Category: weekdays ----------------
        CategoryHeader(
            title = stringResource(R.string.planner_constraints_cat_days),
            hardCount = constraints.unavailableDays.size,
            softCount = constraints.preferredDays.size + constraints.avoidedDays.size,
            expanded = daysExpanded,
            onToggle = { daysExpanded = !daysExpanded },
            testTag = "constraints_category_days"
        )
        if (daysExpanded) {
            Text(
                text = stringResource(R.string.planner_constraints_unavailable_title),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.planner_constraints_unavailable_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                for (day in DAY_NAME_RES.indices) {
                    val dayLabel = stringResource(DAY_NAME_RES[day])
                    val selected = day in constraints.unavailableDays
                    FilterChip(
                        selected = selected,
                        onClick = { onSetUnavailableDay(day, !selected) },
                        label = { Text(dayLabel) },
                        modifier = Modifier.testTag("constraints_unavailable_day_$day")
                    )
                }
            }

            Text(
                text = stringResource(R.string.planner_constraints_preferred_days_title),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 4.dp)
            )
            Text(
                text = stringResource(R.string.planner_constraints_preferred_days_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                for (day in DAY_NAME_RES.indices) {
                    val dayLabel = stringResource(DAY_NAME_RES[day])
                    val selected = day in constraints.preferredDays
                    val blocked = day in constraints.unavailableDays
                    FilterChip(
                        selected = selected,
                        enabled = !blocked,
                        onClick = { onSetPreferredDay(day, !selected) },
                        label = { Text(dayLabel) },
                        modifier = Modifier.testTag("constraints_preferred_day_$day")
                    )
                }
            }

            Text(
                text = stringResource(R.string.planner_constraints_avoided_days_title),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 4.dp)
            )
            Text(
                text = stringResource(R.string.planner_constraints_avoided_days_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                for (day in DAY_NAME_RES.indices) {
                    val dayLabel = stringResource(DAY_NAME_RES[day])
                    val selected = day in constraints.avoidedDays
                    val blocked = day in constraints.unavailableDays || day in constraints.preferredDays
                    FilterChip(
                        selected = selected,
                        enabled = !blocked,
                        onClick = { onSetAvoidedDay(day, !selected) },
                        label = { Text(dayLabel) },
                        modifier = Modifier.testTag("constraints_avoided_day_$day")
                    )
                }
            }
        }

        // ---------------- Category: gaps & waiting ----------------
        CategoryHeader(
            title = stringResource(R.string.planner_constraints_cat_gap),
            hardCount = 0,
            softCount = (if (constraints.maxGapMinutes != null) 1 else 0) +
                (if (constraints.preferConsecutiveClasses) 1 else 0) +
                (if (constraints.preferShorterWaits) 1 else 0) +
                (if (constraints.maxLongGapsPerDay != null) 1 else 0) +
                constraints.preferredFreeSlots.size,
            expanded = gapExpanded,
            onToggle = { gapExpanded = !gapExpanded },
            testTag = "constraints_category_gap"
        )
        if (gapExpanded) {
            Text(
                text = stringResource(R.string.planner_constraints_max_gap_title),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.planner_constraints_max_gap_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            NumericChoiceRow(
                values = listOf(30, 60, 90, 120),
                selected = constraints.maxGapMinutes,
                label = { value -> stringResource(R.string.planner_constraints_minutes_option, faNumber(value)) },
                noneLabel = stringResource(R.string.planner_constraints_none_option),
                tagPrefix = "constraints_max_gap",
                onSelect = onSetMaxGapMinutes
            )

            Text(
                text = stringResource(R.string.planner_constraints_long_gaps_title),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 4.dp)
            )
            Text(
                text = stringResource(R.string.planner_constraints_long_gaps_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            NumericChoiceRow(
                values = listOf(0, 1, 2, 3),
                selected = constraints.maxLongGapsPerDay,
                label = { value -> faNumber(value) },
                noneLabel = stringResource(R.string.planner_constraints_none_option),
                tagPrefix = "constraints_long_gaps",
                onSelect = onSetMaxLongGapsPerDay
            )

            ToggleChipRow(
                title = stringResource(R.string.planner_constraints_consecutive_title),
                hint = stringResource(R.string.planner_constraints_consecutive_hint),
                checked = constraints.preferConsecutiveClasses,
                onCheckedChange = onSetPreferConsecutiveClasses,
                testTag = "constraints_consecutive_toggle"
            )
            ToggleChipRow(
                title = stringResource(R.string.planner_constraints_shorter_waits_title),
                hint = stringResource(R.string.planner_constraints_shorter_waits_hint),
                checked = constraints.preferShorterWaits,
                onCheckedChange = onSetPreferShorterWaits,
                testTag = "constraints_shorter_waits_toggle"
            )

            Text(
                text = stringResource(R.string.planner_constraints_preferred_free_title),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 4.dp)
            )
            Text(
                text = stringResource(R.string.planner_constraints_preferred_free_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                for (day in DAY_NAME_RES.indices) {
                    val dayLabel = stringResource(DAY_NAME_RES[day])
                    FilterChip(
                        selected = freeDay == day,
                        onClick = { freeDay = day },
                        label = { Text(dayLabel) },
                        modifier = Modifier.testTag("constraints_free_day_$day")
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = freeStart,
                    onValueChange = { freeStart = it },
                    label = { Text(stringResource(R.string.planner_constraints_start_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("constraints_free_start")
                )
                OutlinedTextField(
                    value = freeEnd,
                    onValueChange = { freeEnd = it },
                    label = { Text(stringResource(R.string.planner_constraints_end_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("constraints_free_end")
                )
            }
            OutlinedButton(
                onClick = { onAddPreferredFreeSlot(freeDay, freeStart, freeEnd) },
                shape = TermChinDesign.RowShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("constraints_add_free")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.planner_constraints_add_free))
            }
        }

        // ---------------- Category: daily workload ----------------
        CategoryHeader(
            title = stringResource(R.string.planner_constraints_cat_daily),
            hardCount = (if (constraints.maxClassesPerDay != null) 1 else 0) +
                (if (constraints.maxDailyCredits != null) 1 else 0),
            softCount = (if (constraints.preferredClassesPerDay != null) 1 else 0) +
                (if (constraints.balanceDailyLoad) 1 else 0),
            expanded = dailyExpanded,
            onToggle = { dailyExpanded = !dailyExpanded },
            testTag = "constraints_category_daily"
        )
        if (dailyExpanded) {
            Text(
                text = stringResource(R.string.planner_constraints_max_classes_title),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.planner_constraints_max_classes_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            NumericChoiceRow(
                values = listOf(1, 2, 3, 4, 5, 6),
                selected = constraints.maxClassesPerDay,
                label = { value -> faNumber(value) },
                noneLabel = stringResource(R.string.planner_constraints_none_option),
                tagPrefix = "constraints_max_classes",
                onSelect = onSetMaxClassesPerDay
            )

            Text(
                text = stringResource(R.string.planner_constraints_preferred_classes_title),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 4.dp)
            )
            Text(
                text = stringResource(R.string.planner_constraints_preferred_classes_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            NumericChoiceRow(
                values = listOf(1, 2, 3, 4, 5),
                selected = constraints.preferredClassesPerDay,
                label = { value -> faNumber(value) },
                noneLabel = stringResource(R.string.planner_constraints_none_option),
                tagPrefix = "constraints_preferred_classes",
                onSelect = onSetPreferredClassesPerDay
            )

            Text(
                text = stringResource(R.string.planner_constraints_max_credits_title),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 4.dp)
            )
            Text(
                text = stringResource(R.string.planner_constraints_max_credits_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            NumericChoiceRow(
                values = listOf(3, 6, 9, 12, 15, 18),
                selected = constraints.maxDailyCredits,
                label = { value -> faNumber(value) },
                noneLabel = stringResource(R.string.planner_constraints_none_option),
                tagPrefix = "constraints_max_credits",
                onSelect = onSetMaxDailyCredits
            )

            ToggleChipRow(
                title = stringResource(R.string.planner_constraints_balance_title),
                hint = stringResource(R.string.planner_constraints_balance_hint),
                checked = constraints.balanceDailyLoad,
                onCheckedChange = onSetBalanceDailyLoad,
                testTag = "constraints_balance_toggle"
            )
        }

        // ---------------- Category: personal / legacy rules ----------------
        CategoryHeader(
            title = stringResource(R.string.planner_constraints_cat_personal),
            hardCount = constraints.bannedInstructors.size +
                constraints.lockedGroups.size +
                (if (constraints.maxDaysPerWeek != null) 1 else 0),
            softCount = constraints.preferredInstructors.size,
            expanded = personalExpanded,
            onToggle = { personalExpanded = !personalExpanded },
            testTag = "constraints_category_personal"
        )
        if (personalExpanded) {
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

private enum class PillTone { Hard, Soft }

@Composable
private fun ConstraintSummaryPill(text: String, tone: PillTone) {
    val bg = if (tone == PillTone.Hard) {
        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
    }
    val fg = if (tone == PillTone.Hard) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer
    }
    AuroraSurface(shape = TermChinDesign.PillShape, color = bg, border = null) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = fg,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun CategoryHeader(
    title: String,
    hardCount: Int,
    softCount: Int = 0,
    expanded: Boolean,
    onToggle: () -> Unit,
    testTag: String
) {
    val expandDescription = stringResource(
        if (expanded) R.string.planner_constraints_collapse else R.string.planner_constraints_expand,
        title
    )
    AuroraSurface(
        shape = TermChinDesign.RowShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = null,
        modifier = Modifier
            .fillMaxWidth()
            .clip(TermChinDesign.RowShape)
            .clickable(role = Role.Button, onClick = onToggle)
            .testTag(testTag)
            .semantics { contentDescription = expandDescription }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() }
            )
            if (hardCount > 0) {
                ConstraintSummaryPill(
                    text = stringResource(R.string.planner_constraints_hard_badge) + " " + faNumber(hardCount),
                    tone = PillTone.Hard
                )
            }
            if (softCount > 0) {
                ConstraintSummaryPill(
                    text = stringResource(R.string.planner_constraints_soft_badge) + " " + faNumber(softCount),
                    tone = PillTone.Soft
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NumericChoiceRow(
    values: List<Int>,
    selected: Int?,
    label: @Composable (Int) -> String,
    noneLabel: String,
    tagPrefix: String,
    onSelect: (Int?) -> Unit
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        FilterChip(
            selected = selected == null,
            onClick = { onSelect(null) },
            label = { Text(noneLabel) },
            modifier = Modifier.testTag("${tagPrefix}_none")
        )
        for (value in values) {
            val text = label(value)
            FilterChip(
                selected = selected == value,
                onClick = { onSelect(value) },
                label = { Text(text) },
                modifier = Modifier
                    .testTag("${tagPrefix}_$value")
                    .semantics { contentDescription = text }
            )
        }
    }
}

@Composable
private fun ToggleChipRow(
    title: String,
    hint: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        FilterChip(
            selected = checked,
            onClick = { onCheckedChange(!checked) },
            label = { Text(title) },
            modifier = Modifier.testTag(testTag)
        )
        Text(
            text = hint,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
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
