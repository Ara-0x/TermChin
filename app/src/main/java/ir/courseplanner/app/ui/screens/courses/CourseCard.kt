package ir.courseplanner.app.ui.screens.courses

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.CourseWithSections
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.data.model.WeekType
import ir.courseplanner.app.ui.theme.AuroraCard
import ir.courseplanner.app.ui.theme.AuroraSurface
import ir.courseplanner.app.ui.theme.AuroraTone
import ir.courseplanner.app.ui.theme.TermChinDesign
import ir.courseplanner.app.util.JalaliDate

/**
 * Compact premium course card.
 *
 * Layout contract (kept stable for the existing tests and the visual baselines):
 *  - group drawer is always closed by default, even for an enrolled course;
 *  - the timetable/generator toggles mirror real persisted state;
 *  - secondary actions (edit, groups, documents, archive, delete) live behind
 *    one overflow menu, while details and the timetable toggle are one tap.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CourseCard(
    courseWithSections: CourseWithSections,
    sections: List<SectionWithDetails>,
    enrolledKey: String,
    docCount: Int = 0,
    isPassed: Boolean = false,
    onOpenDocuments: () -> Unit = {},
    onToggleSelectedForGeneration: (Boolean) -> Unit,
    onSelectSection: (SectionWithDetails, Boolean) -> Unit,
    onAddSectionClick: () -> Unit,
    onEditCourseClick: () -> Unit,
    onDeleteCourseClick: () -> Unit,
    onDeleteSectionClick: (SectionWithDetails) -> Unit,
    onEditSectionClick: (SectionWithDetails) -> Unit,
    checkConflict: (SectionWithDetails) -> ir.courseplanner.app.data.model.Conflict?,
    onToggleTimetable: (Boolean) -> Unit = {},
    onOpenDetails: () -> Unit = {},
    onArchiveCourse: () -> Unit = {},
    onRestoreCourse: () -> Unit = {},
    archivedTermLabel: String? = null,
) {
    val course = courseWithSections.course
    val sectionsWithDetails = sections
    val archived = course.isArchived
    val scheme = MaterialTheme.colorScheme
    val inTimetable = sectionsWithDetails.any { it.section.isEnrolled }
    val enrolledSection = remember(sectionsWithDetails, enrolledKey) {
        sectionsWithDetails.firstOrNull { it.section.isEnrolled }
    }
    val representativeSection = enrolledSection ?: sectionsWithDetails.firstOrNull()
    val instructor = representativeSection?.instructor.orEmpty()
    val hasSessions = sectionsWithDetails.any { it.sessions.isNotEmpty() }

    var sectionsExpanded by rememberSaveable(course.id) { mutableStateOf(false) }

    AuroraCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("course_card_${course.code}"),
        shape = TermChinDesign.CardShape,
        tone = AuroraTone.Glass,
        contentPadding = PaddingValues(0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            // 1) Header: icon tile + name + one-line identity + details/menu.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(TermChinDesign.ControlShape)
                        .background(
                            if (archived) scheme.surfaceVariant
                            else scheme.primaryContainer
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (archived) Icons.Default.Archive else Icons.Default.School,
                        contentDescription = null,
                        tint = if (archived) scheme.onSurfaceVariant else scheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = course.name,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.ExtraBold,
                                lineHeight = 22.sp
                            ),
                            color = scheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .testTag("course_card_name_${course.code}")
                        )
                        if (archived) {
                            MetaPill(
                                text = "آرشیو",
                                background = scheme.tertiaryContainer,
                                foreground = scheme.onTertiaryContainer
                            )
                        } else if (isPassed) {
                            MetaPill(
                                text = "پاس شده",
                                background = scheme.surfaceVariant,
                                foreground = scheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = buildString {
                            append("کد ${JalaliDate.toFaDigits(course.code)}")
                            append(" • ${JalaliDate.toFaDigits(course.credits)} واحد")
                            if (course.department.isNotBlank()) {
                                append(" • ${course.department}")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onOpenDetails,
                    modifier = Modifier
                        .size(TermChinDesign.MinTouchHeight)
                        .testTag("course_details_button_${course.code}")
                ) {
                    Icon(
                        Icons.Default.ChevronLeft,
                        contentDescription = "جزئیات درس ${course.name}",
                        tint = scheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                CourseActionsMenu(
                    course = course,
                    archived = archived,
                    courseName = course.name,
                    onOpenDetails = onOpenDetails,
                    onOpenDocuments = onOpenDocuments,
                    onEdit = onEditCourseClick,
                    onShowGroups = { sectionsExpanded = true },
                    onAddSection = {
                        sectionsExpanded = true
                        onAddSectionClick()
                    },
                    onArchive = onArchiveCourse,
                    onRestore = onRestoreCourse,
                    onDelete = onDeleteCourseClick,
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 2) Facts: units, faculty, instructor, assigned group, documents.
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (course.department.isNotBlank()) {
                    MetaChip(
                        icon = Icons.Default.School,
                        text = course.department,
                        background = scheme.surfaceVariant.copy(alpha = 0.75f),
                        foreground = scheme.onSurfaceVariant
                    )
                }
                if (instructor.isNotBlank()) {
                    MetaChip(
                        icon = Icons.Default.Person,
                        text = instructor,
                        background = scheme.surfaceVariant.copy(alpha = 0.75f),
                        foreground = scheme.onSurfaceVariant
                    )
                }
                val groupText = when {
                    archived -> if (sectionsWithDetails.isEmpty()) "بدون گروه" else
                        "${JalaliDate.toFaDigits(sectionsWithDetails.size)} گروه (بایگانی)"
                    enrolledSection != null ->
                        "گروه ${JalaliDate.toFaDigits(enrolledSection.sectionCode)} در برنامه"
                    sectionsWithDetails.isEmpty() -> "بدون گروه"
                    else -> "${JalaliDate.toFaDigits(sectionsWithDetails.size)} گروه"
                }
                MetaChip(
                    icon = Icons.Default.Schedule,
                    text = groupText,
                    background = if (inTimetable && !archived) scheme.primaryContainer
                    else scheme.surfaceVariant.copy(alpha = 0.75f),
                    foreground = if (inTimetable && !archived) scheme.onPrimaryContainer
                    else scheme.onSurfaceVariant
                )
                // Documents & Pamphlets shortcut chip.
                AuroraSurface(
                    onClick = onOpenDocuments,
                    shape = TermChinDesign.PillShape,
                    color = scheme.secondaryContainer,
                    border = null,
                    modifier = Modifier.testTag("course_docs_chip_${course.code}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Description,
                            contentDescription = "جزوه‌ها و اسناد درس",
                            tint = scheme.onSecondaryContainer,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (docCount > 0) "${JalaliDate.toFaDigits(docCount)} جزوه"
                            else "بدون جزوه",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = scheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            softWrap = false
                        )
                    }
                }
                if (archived && !archivedTermLabel.isNullOrBlank()) {
                    MetaChip(
                        icon = Icons.Default.Archive,
                        text = archivedTermLabel,
                        background = scheme.tertiaryContainer.copy(alpha = 0.7f),
                        foreground = scheme.onTertiaryContainer
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (archived) {
                // Archived card: read-only history summary with a one-tap restore.
                AuroraSurface(
                    shape = TermChinDesign.RowShape,
                    color = scheme.tertiaryContainer.copy(alpha = 0.45f),
                    border = null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.Archive,
                            contentDescription = null,
                            tint = scheme.onTertiaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "گروه‌ها، جزوات و سابقه حضور حفظ شده‌اند.",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onTertiaryContainer,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        TextButton(
                            onClick = onRestoreCourse,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(TermChinDesign.MinTouchHeight)
                                .testTag("course_restore_${course.code}")
                        ) {
                            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("بازیابی", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val stackToggles = maxWidth < 290.dp
                    val timetableToggle: @Composable (Modifier) -> Unit = { cellModifier ->
                        ToggleCell(
                            icon = Icons.Default.Event,
                            label = "در برنامه هفتگی",
                            checked = inTimetable,
                            onCheckedChange = onToggleTimetable,
                            switchModifier = Modifier.testTag("course_timetable_toggle_${course.code}"),
                            modifier = cellModifier
                        )
                    }
                    val generatorToggle: @Composable (Modifier) -> Unit = { cellModifier ->
                        ToggleCell(
                            icon = Icons.Default.AutoAwesome,
                            label = "در برنامه‌ساز",
                            checked = course.isSelectedForGeneration,
                            onCheckedChange = onToggleSelectedForGeneration,
                            switchModifier = Modifier.testTag("course_generator_switch_${course.code}"),
                            modifier = cellModifier
                        )
                    }
                    if (stackToggles) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            timetableToggle(Modifier.fillMaxWidth())
                            generatorToggle(Modifier.fillMaxWidth())
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            timetableToggle(Modifier.weight(1f))
                            generatorToggle(Modifier.weight(1f))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 3) Groups expander: one bar per course, closed by default.
            val chevronRotation by animateFloatAsState(
                targetValue = if (sectionsExpanded) 180f else 0f,
                animationSpec = tween(durationMillis = 180),
                label = "sectionsChevron"
            )
            val expanderColor by animateColorAsState(
                targetValue = if (sectionsExpanded) {
                    scheme.primaryContainer.copy(alpha = 0.55f)
                } else {
                    scheme.surfaceVariant.copy(alpha = 0.55f)
                },
                label = "sectionsExpanderColor"
            )
            AuroraSurface(
                shape = TermChinDesign.RowShape,
                color = expanderColor,
                border = null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(TermChinDesign.ControlShape)
                            .toggleable(
                                value = sectionsExpanded,
                                role = Role.Button,
                                onValueChange = { sectionsExpanded = it }
                            )
                            .semantics {
                                stateDescription = if (sectionsExpanded) "باز" else "بسته"
                            }
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                            .testTag("course_sections_toggle_${course.code}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "گروه‌های ارائه شده",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = when {
                                    sectionsWithDetails.isEmpty() ->
                                        "هنوز گروهی ثبت نشده است"
                                    enrolledSection != null ->
                                        "${JalaliDate.toFaDigits(sectionsWithDetails.size)} گروه • گروه ${JalaliDate.toFaDigits(enrolledSection.sectionCode)} در برنامه"
                                    else ->
                                        "${JalaliDate.toFaDigits(sectionsWithDetails.size)} گروه • ${if (hasSessions) "دارای ساعت کلاسی" else "بدون ساعت کلاسی"}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.ExpandMore,
                            contentDescription = if (sectionsExpanded) "بستن گروه‌ها" else "نمایش گروه‌ها",
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier
                                .padding(start = 4.dp)
                                .size(20.dp)
                                .rotate(chevronRotation)
                        )
                    }

                    if (!archived) {
                        TextButton(
                            onClick = {
                                // Adding a group is a clear request to see it.
                                sectionsExpanded = true
                                onAddSectionClick()
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .height(TermChinDesign.MinTouchHeight)
                                .testTag("course_add_section_${course.code}")
                        ) {
                            Icon(Icons.Default.GroupAdd, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "افزودن گروه",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = sectionsExpanded,
                enter = expandVertically(animationSpec = tween(180)) + fadeIn(animationSpec = tween(120)),
                exit = shrinkVertically(animationSpec = tween(160)) + fadeOut(animationSpec = tween(100))
            ) {
                Column(
                    modifier = Modifier.padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (sectionsWithDetails.isEmpty()) {
                        EmptyGroupsNote(
                            archived = archived,
                            onAddSection = {
                                sectionsExpanded = true
                                onAddSectionClick()
                            }
                        )
                    } else {
                        sectionsWithDetails.forEach { sec ->
                            val isEnrolled = sec.section.isEnrolled
                            val conflict = remember(sec, isEnrolled, enrolledKey) {
                                if (!isEnrolled && !archived) checkConflict(sec) else null
                            }
                            SectionItem(
                                section = sec,
                                isEnrolled = isEnrolled,
                                conflict = conflict,
                                canDeleteSection = true,
                                onToggleEnroll = { onSelectSection(sec, !isEnrolled) },
                                onDeleteSection = { onDeleteSectionClick(sec) },
                                onEditSection = { onEditSectionClick(sec) },
                                readOnly = archived
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleCell(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    switchModifier: Modifier,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    AuroraSurface(
        shape = TermChinDesign.ControlShape,
        color = scheme.surfaceVariant.copy(alpha = 0.55f),
        border = null,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (checked) scheme.primary else scheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = switchModifier
            )
        }
    }
}

@Composable
private fun EmptyGroupsNote(
    archived: Boolean,
    onAddSection: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    AuroraSurface(
        shape = TermChinDesign.RowShape,
        color = scheme.surfaceVariant.copy(alpha = 0.55f),
        border = null,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (archived) "گروهی برای این درس در آرشیو ثبت نشده است."
                else "هنوز گروهی ثبت نشده است؛ برای استفاده در برنامه هفتگی یک گروه اضافه کنید.",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            if (!archived) {
                TextButton(
                    onClick = onAddSection,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.testTag("empty_add_section_button")
                ) {
                    Text("افزودن گروه", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun MetaPill(
    text: String,
    background: Color,
    foreground: Color,
) {
    Box(
        modifier = Modifier
            .clip(TermChinDesign.PillShape)
            .background(background)
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = foreground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            softWrap = false
        )
    }
}

@Composable
private fun MetaChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    background: Color,
    foreground: Color,
) {
    Row(
        modifier = Modifier
            .clip(TermChinDesign.PillShape)
            .background(background)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = foreground,
            modifier = Modifier.size(12.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = foreground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun SectionItem(
    section: SectionWithDetails,
    isEnrolled: Boolean,
    conflict: ir.courseplanner.app.data.model.Conflict?,
    canDeleteSection: Boolean,
    onToggleEnroll: () -> Unit,
    onDeleteSection: () -> Unit,
    onEditSection: () -> Unit,
    readOnly: Boolean = false,
) {
    val borderColor by animateColorAsState(
        targetValue = when {
            isEnrolled && !readOnly -> MaterialTheme.colorScheme.primary
            conflict != null -> MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
            else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
        },
        label = "borderColor"
    )

    val bgColor by animateColorAsState(
        targetValue = when {
            isEnrolled && !readOnly -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
            conflict != null -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
        },
        label = "bgColor"
    )

    AuroraSurface(
        shape = TermChinDesign.RowShape,
        color = bgColor,
        border = null,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("section_item_${section.section.id}")
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(TermChinDesign.MicroShape)
                            .background(
                                if (isEnrolled && !readOnly) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                else MaterialTheme.colorScheme.surface
                            )
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "گروه ${JalaliDate.toFaDigits(section.sectionCode)}",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = if (isEnrolled && !readOnly) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            softWrap = false
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Icon(
                            Icons.Default.Person,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = section.instructor.ifBlank { "استاد نامشخص" },
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            softWrap = false
                        )
                    }
                }

                if (!readOnly) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (isEnrolled) {
                            Button(
                                onClick = onToggleEnroll,
                                shape = TermChinDesign.ControlShape,
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                modifier = Modifier
                                    .height(TermChinDesign.MinTouchHeight)
                                    .widthIn(min = 96.dp)
                                    .testTag("section_enroll_${section.section.id}")
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(TermChinDesign.IconSm))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "انتخاب شده",
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    softWrap = false
                                )
                            }
                        } else {
                            OutlinedButton(
                                onClick = onToggleEnroll,
                                shape = TermChinDesign.ControlShape,
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                modifier = Modifier
                                    .height(TermChinDesign.MinTouchHeight)
                                    .widthIn(min = 96.dp)
                                    .testTag("section_enroll_${section.section.id}")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(TermChinDesign.IconSm))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "انتخاب گروه",
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    softWrap = false
                                )
                            }
                        }

                        IconButton(
                            onClick = onEditSection,
                            modifier = Modifier
                                .size(TermChinDesign.MinTouchHeight)
                                .testTag("section_edit_${section.section.id}")
                        ) {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = "ویرایش گروه",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(TermChinDesign.IconSm)
                            )
                        }
                        if (canDeleteSection) {
                            IconButton(
                                onClick = onDeleteSection,
                                modifier = Modifier
                                    .size(TermChinDesign.MinTouchHeight)
                                    .testTag("section_delete_${section.section.id}")
                            ) {
                                Icon(
                                    Icons.Default.DeleteOutline,
                                    contentDescription = "حذف گروه",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(TermChinDesign.IconSm)
                                )
                            }
                        }
                    }
                } else if (isEnrolled) {
                    MetaPill(
                        text = "در برنامه سابق",
                        background = MaterialTheme.colorScheme.surface,
                        foreground = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (section.sessions.isEmpty()) {
                Text(
                    text = "بدون ساعت کلاسی ثبت‌شده",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    section.sessions.sortedWith(
                        compareBy({ it.dayOfWeek }, { it.startTime })
                    ).forEach { sess ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Default.Schedule,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = JalaliDate.toFaDigits(
                                    "${ClassSession.getDayName(sess.dayOfWeek)} ${sess.startTime} تا ${sess.endTime}" +
                                        if (sess.location.isNotBlank()) " (${sess.location})" else ""
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                softWrap = false,
                                modifier = Modifier.weight(1f, fill = false)
                            )

                            if (sess.weekType != WeekType.EVERY_WEEK) {
                                Box(
                                    modifier = Modifier
                                        .clip(TermChinDesign.MicroShape)
                                        .background(
                                            if (sess.weekType == WeekType.EVEN_WEEKS) MaterialTheme.colorScheme.primaryContainer
                                            else MaterialTheme.colorScheme.secondaryContainer
                                        )
                                        .padding(horizontal = 6.dp, vertical = 1.dp)
                                ) {
                                    Text(
                                        text = sess.weekType.titleFa,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (sess.weekType == WeekType.EVEN_WEEKS) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSecondaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (section.examDate.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Event,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                        tint = MaterialTheme.colorScheme.outline
                    )
                    Text(
                        text = "امتحان: ${JalaliDate.toFaDigits(section.examDate)} ${JalaliDate.toFaDigits(section.examTimeRange)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        softWrap = false
                    )
                }
            }

            if (conflict != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(TermChinDesign.ChipShape)
                        .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Warning,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "هشدار تداخل: ${conflict.descriptionFa}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        softWrap = false
                    )
                }
            }
        }
    }
}

/**
 * Overflow for the course's secondary actions. Keeps the card calm while
 * giving every action (details, edit, groups, documents, archive, delete) an
 * explicit labelled entry with deletion styled as destructive.
 */
@Composable
private fun CourseActionsMenu(
    course: Course,
    archived: Boolean,
    courseName: String,
    onOpenDetails: () -> Unit,
    onOpenDocuments: () -> Unit,
    onEdit: () -> Unit,
    onShowGroups: () -> Unit,
    onAddSection: () -> Unit,
    onArchive: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier
                .size(TermChinDesign.MinTouchHeight)
                .testTag("course_menu_button_${course.code}")
        ) {
            Icon(
                Icons.Default.MoreVert,
                contentDescription = "گزینه‌های درس $courseName",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("مشاهده جزئیات") },
                leadingIcon = { Icon(Icons.Default.ChevronLeft, contentDescription = null) },
                onClick = {
                    expanded = false
                    onOpenDetails()
                }
            )
            DropdownMenuItem(
                text = { Text("جزوه‌ها و سرفصل‌ها") },
                leadingIcon = { Icon(Icons.Default.Description, contentDescription = null) },
                onClick = {
                    expanded = false
                    onOpenDocuments()
                }
            )
            if (!archived) {
                DropdownMenuItem(
                    text = { Text("ویرایش درس") },
                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                    onClick = {
                        expanded = false
                        onEdit()
                    }
                )
                DropdownMenuItem(
                    text = { Text("مدیریت گروه‌ها") },
                    leadingIcon = { Icon(Icons.Default.Schedule, contentDescription = null) },
                    onClick = {
                        expanded = false
                        onShowGroups()
                    }
                )
                DropdownMenuItem(
                    text = { Text("افزودن گروه") },
                    leadingIcon = { Icon(Icons.Default.GroupAdd, contentDescription = null) },
                    onClick = {
                        expanded = false
                        onAddSection()
                    }
                )
                DropdownMenuItem(
                    text = { Text("انتقال به آرشیو") },
                    leadingIcon = { Icon(Icons.Default.Archive, contentDescription = null) },
                    onClick = {
                        expanded = false
                        onArchive()
                    }
                )
            } else {
                DropdownMenuItem(
                    text = { Text("بازیابی به دروس فعال") },
                    leadingIcon = { Icon(Icons.Default.Restore, contentDescription = null) },
                    onClick = {
                        expanded = false
                        onRestore()
                    }
                )
            }
            HorizontalDivider()
            DropdownMenuItem(
                text = {
                    Text(
                        text = if (archived) "حذف دائمی درس" else "حذف درس",
                        color = MaterialTheme.colorScheme.error
                    )
                },
                leadingIcon = {
                    Icon(
                        Icons.Default.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                },
                onClick = {
                    expanded = false
                    onDelete()
                }
            )
        }
    }
}
