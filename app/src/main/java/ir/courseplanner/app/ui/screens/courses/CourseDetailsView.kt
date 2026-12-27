package ir.courseplanner.app.ui.screens.courses

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.courseplanner.app.data.model.AttendanceStats
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.CourseDocument
import ir.courseplanner.app.data.model.CourseWithSections
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.data.model.WeekType
import ir.courseplanner.app.engine.ScheduleEngine
import ir.courseplanner.app.ui.AppDestination
import ir.courseplanner.app.ui.presentation.courses.CoursesEvent
import ir.courseplanner.app.ui.presentation.courses.CoursesUiState
import ir.courseplanner.app.ui.screens.AddEditDocumentDialog
import ir.courseplanner.app.ui.screens.formatFileSize
import ir.courseplanner.app.ui.screens.formatTimestamp
import ir.courseplanner.app.ui.screens.getCategoryColors
import ir.courseplanner.app.ui.screens.openDocumentUri
import ir.courseplanner.app.ui.theme.AuroraCard
import ir.courseplanner.app.ui.theme.AuroraSurface
import ir.courseplanner.app.ui.theme.AuroraTone
import ir.courseplanner.app.ui.theme.TermChinDesign
import ir.courseplanner.app.util.JalaliDate

/**
 * Dedicated course details view: overview, weekly schedule, group management,
 * syllabus/materials and attendance summary. It reuses the real document
 * storage and links to the attendance page instead of duplicating it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CourseDetailsView(
    state: CoursesUiState,
    courseWithSections: CourseWithSections,
    sections: List<SectionWithDetails>,
    documents: List<CourseDocument>,
    enrolledSections: List<SectionWithDetails>,
    attendance: AttendanceStats?,
    archivedTermLabel: String?,
    onEvent: (CoursesEvent) -> Unit,
    onBack: () -> Unit,
    onEditCourse: () -> Unit,
    onAddSection: () -> Unit,
    onEditSection: (SectionWithDetails) -> Unit,
    onRequestDeleteCourse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val course = courseWithSections.course
    val archived = course.isArchived
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val inTimetable = sections.any { it.section.isEnrolled }
    val enrolledSection = sections.firstOrNull { it.section.isEnrolled }

    var sectionToDelete by remember { mutableStateOf<SectionWithDetails?>(null) }
    var docToDelete by remember { mutableStateOf<CourseDocument?>(null) }
    var docToEdit by remember { mutableStateOf<CourseDocument?>(null) }
    var showAddDocument by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 96.dp)
            .testTag("course_details_view")
    ) {
        // Back bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(TermChinDesign.MinTouchHeight)
                    .testTag("course_details_back")
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "بازگشت به دروس من",
                    tint = scheme.onSurface
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "جزئیات درس",
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant
                )
                Text(
                    text = course.name,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Overview card
        AuroraCard(
            shape = TermChinDesign.CardShape,
            tone = AuroraTone.Glass,
            contentPadding = PaddingValues(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("course_details_overview")
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(TermChinDesign.ControlShape)
                            .background(if (archived) scheme.surfaceVariant else scheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (archived) Icons.Default.Archive else Icons.Default.School,
                            contentDescription = null,
                            tint = if (archived) scheme.onSurfaceVariant else scheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = course.name,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                            color = scheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("course_details_name")
                        )
                        Text(
                            text = "کد ${JalaliDate.toFaDigits(course.code)} • ${JalaliDate.toFaDigits(course.credits)} واحد",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (archived) {
                        DetailsBadge("آرشیو", scheme.tertiaryContainer, scheme.onTertiaryContainer)
                        if (!archivedTermLabel.isNullOrBlank()) {
                            DetailsBadge(
                                "آخرین ترم: $archivedTermLabel",
                                scheme.tertiaryContainer.copy(alpha = 0.6f),
                                scheme.onTertiaryContainer
                            )
                        }
                    } else if (inTimetable) {
                        DetailsBadge(
                            "در برنامه هفتگی" + (enrolledSection?.let { " • گروه ${JalaliDate.toFaDigits(it.sectionCode)}" } ?: ""),
                            scheme.primaryContainer,
                            scheme.onPrimaryContainer
                        )
                    } else {
                        DetailsBadge("خارج از برنامه هفتگی", scheme.surfaceVariant, scheme.onSurfaceVariant)
                    }
                    if (course.isSelectedForGeneration && !archived) {
                        DetailsBadge("در برنامه‌ساز", scheme.secondaryContainer, scheme.onSecondaryContainer)
                    }
                    if (course.department.isNotBlank()) {
                        DetailsBadge(course.department, scheme.surfaceVariant, scheme.onSurfaceVariant)
                    }
                    if (!course.degree.isNullOrBlank()) {
                        DetailsBadge(course.degree!!, scheme.surfaceVariant, scheme.onSurfaceVariant)
                    }
                    DetailsBadge(
                        "${JalaliDate.toFaDigits(sections.size)} گروه",
                        scheme.surfaceVariant,
                        scheme.onSurfaceVariant
                    )
                    DetailsBadge(
                        "${JalaliDate.toFaDigits(documents.size)} جزوه",
                        scheme.surfaceVariant,
                        scheme.onSurfaceVariant
                    )
                }

                if (archived) {
                    AuroraSurface(
                        shape = TermChinDesign.RowShape,
                        color = scheme.tertiaryContainer.copy(alpha = 0.45f),
                        border = null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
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
                                text = "این درس در آرشیو است؛ برای تغییر گروه‌ها یا جزوه‌ها ابتدا آن را بازیابی کنید.",
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onTertiaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OverviewToggle(
                            icon = Icons.Default.Event,
                            label = "برنامه هفتگی",
                            checked = inTimetable,
                            onCheckedChange = { onEvent(CoursesEvent.ToggleCourseTimetable(course.id, it)) },
                            switchModifier = Modifier.testTag("details_timetable_toggle"),
                            modifier = Modifier.weight(1f)
                        )
                        OverviewToggle(
                            icon = Icons.Default.AutoAwesome,
                            label = "برنامه‌ساز",
                            checked = course.isSelectedForGeneration,
                            onCheckedChange = {
                                onEvent(CoursesEvent.ToggleCourseSelectedForGeneration(course.id, it))
                            },
                            switchModifier = Modifier.testTag("details_generator_toggle"),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!archived) {
                        OutlinedButton(
                            onClick = onEditCourse,
                            shape = TermChinDesign.ControlShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .height(TermChinDesign.MinTouchHeight)
                                .testTag("course_details_edit_course")
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("ویرایش درس", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = { onEvent(CoursesEvent.ArchiveCourse(course.id, course.name)) },
                            shape = TermChinDesign.ControlShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .height(TermChinDesign.MinTouchHeight)
                                .testTag("course_details_archive")
                        ) {
                            Icon(Icons.Default.Archive, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("انتقال به آرشیو", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        Button(
                            onClick = { onEvent(CoursesEvent.RestoreCourse(course.id, course.name)) },
                            shape = TermChinDesign.ControlShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .height(TermChinDesign.MinTouchHeight)
                                .testTag("course_details_restore")
                        ) {
                            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("بازیابی درس", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    TextButton(
                        onClick = onRequestDeleteCourse,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .height(TermChinDesign.MinTouchHeight)
                            .testTag("course_details_delete")
                    ) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = null,
                            tint = scheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (archived) "حذف دائمی" else "حذف درس",
                            color = scheme.error,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Weekly schedule
        DetailsSectionCard(
            title = "برنامه هفتگی این درس",
            icon = Icons.Default.Schedule,
            count = sections.filter { it.section.isEnrolled }.sumOf { it.sessions.size },
            tag = "course_details_schedule"
        ) {
            val sessionItems = sections
                .filter { it.section.isEnrolled }
                .flatMap { sec -> sec.sessions.map { sec to it } }
                .sortedWith(compareBy({ it.second.dayOfWeek }, { it.second.startTime }))
            if (sessionItems.isEmpty()) {
                DetailsEmptyState(
                    icon = Icons.Default.Event,
                    text = when {
                        archived -> "این درس در برنامه هفتگی ترم جاری فعال نیست."
                        sections.isEmpty() -> "برای افزودن این درس به برنامه هفتگی ابتدا یک گروه تعریف کنید."
                        else -> "هنوز گروهی از این درس در برنامه هفتگی انتخاب نشده است."
                    }
                )
                if (!archived) {
                    if (sections.isEmpty()) {
                        OutlinedButton(
                            onClick = onAddSection,
                            shape = TermChinDesign.ControlShape,
                            modifier = Modifier
                                .height(TermChinDesign.MinTouchHeight)
                                .testTag("details_schedule_add_section")
                        ) {
                            Icon(Icons.Default.GroupAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("افزودن گروه", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        OutlinedButton(
                            onClick = { onEvent(CoursesEvent.ToggleCourseTimetable(course.id, true)) },
                            shape = TermChinDesign.ControlShape,
                            modifier = Modifier
                                .height(TermChinDesign.MinTouchHeight)
                                .testTag("details_schedule_add_timetable")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("افزودن به برنامه هفتگی", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                sessionItems.forEach { (sec, sess) ->
                    AuroraSurface(
                        shape = TermChinDesign.RowShape,
                        color = scheme.primaryContainer.copy(alpha = 0.28f),
                        border = null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(TermChinDesign.ControlShape)
                                    .background(scheme.primary.copy(alpha = 0.14f))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = ClassSession.getDayName(sess.dayOfWeek),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = scheme.primary,
                                    maxLines = 1
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = JalaliDate.toFaDigits(
                                        "${sess.startTime} تا ${sess.endTime}" +
                                            if (sess.location.isNotBlank()) " • ${sess.location}" else ""
                                    ),
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = scheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "گروه ${JalaliDate.toFaDigits(sec.sectionCode)}" +
                                        (sec.instructor.takeIf { it.isNotBlank() }?.let { " • $it" } ?: "") +
                                        if (sess.weekType != WeekType.EVERY_WEEK) " • ${sess.weekType.titleFa}" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Groups management
        DetailsSectionCard(
            title = "گروه‌های درس",
            icon = Icons.Default.GroupAdd,
            count = sections.size,
            tag = "course_details_groups",
            trailing = {
                if (!archived) {
                    TextButton(
                        onClick = onAddSection,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier
                            .height(TermChinDesign.MinTouchHeight)
                            .testTag("course_details_add_section")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("گروه جدید", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        ) {
            if (sections.isEmpty()) {
                DetailsEmptyState(
                    icon = Icons.Default.GroupAdd,
                    text = if (archived) "گروهی برای این درس در آرشیو ثبت نشده است."
                    else "هنوز گروهی برای این درس ثبت نشده؛ برای استفاده در برنامه هفتگی یک گروه اضافه کنید."
                )
            } else {
                sections.forEach { sec ->
                    val isEnrolled = sec.section.isEnrolled
                    val conflict = remember(sec, isEnrolled, enrolledSections, archived) {
                        if (!isEnrolled && !archived) {
                            ScheduleEngine.findConflictWithCurrent(sec, enrolledSections)
                        } else null
                    }
                    SectionItem(
                        section = sec,
                        isEnrolled = isEnrolled,
                        conflict = conflict,
                        canDeleteSection = true,
                        onToggleEnroll = { onEvent(CoursesEvent.ToggleSectionEnrolled(sec, !isEnrolled)) },
                        onDeleteSection = { sectionToDelete = sec },
                        onEditSection = { onEditSection(sec) },
                        readOnly = archived
                    )
                }
            }
            if (archived && sections.isNotEmpty()) {
                Text(
                    text = "گروه‌های آرشیو فقط برای مشاهده و سابقه نگه داشته شده‌اند.",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Syllabus / materials
        DetailsSectionCard(
            title = "جزوه‌ها و سرفصل‌ها",
            icon = Icons.Default.Description,
            count = documents.size,
            tag = "course_details_documents",
            trailing = {
                if (!archived) {
                    TextButton(
                        onClick = { showAddDocument = true },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier
                            .height(TermChinDesign.MinTouchHeight)
                            .testTag("course_details_add_document")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("افزودن جزوه", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        ) {
            if (documents.isEmpty()) {
                DetailsEmptyState(
                    icon = Icons.Default.FolderOpen,
                    text = if (archived) "برای این درس در آرشیو جزوه یا سرفصلی ثبت نشده است."
                    else "هنوز جزوه، سرفصل یا فایلی برای این درس ثبت نشده است."
                )
                if (!archived) {
                    OutlinedButton(
                        onClick = { showAddDocument = true },
                        shape = TermChinDesign.ControlShape,
                        modifier = Modifier
                            .height(TermChinDesign.MinTouchHeight)
                            .testTag("details_documents_empty_add")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("افزودن اولین جزوه / سرفصل", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                documents.forEach { doc ->
                    val (bg, fg) = getCategoryColors(doc.category)
                    AuroraSurface(
                        shape = TermChinDesign.RowShape,
                        color = scheme.surfaceVariant.copy(alpha = 0.55f),
                        border = null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("course_document_${doc.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(TermChinDesign.PillShape)
                                        .background(bg)
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = doc.category.titleFa,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = fg,
                                        maxLines = 1
                                    )
                                }
                                if (doc.isBookmarked) {
                                    DetailsBadge("مهم", scheme.secondaryContainer, scheme.onSecondaryContainer)
                                }
                                Spacer(modifier = Modifier.weight(1f))
                                IconButton(
                                    onClick = {
                                        onEvent(
                                            CoursesEvent.ToggleDocumentBookmark(doc.id, !doc.isBookmarked)
                                        )
                                    },
                                    modifier = Modifier
                                        .size(TermChinDesign.MinTouchHeight)
                                        .testTag("document_bookmark_${doc.id}")
                                ) {
                                    Icon(
                                        imageVector = if (doc.isBookmarked) Icons.Default.Bookmark
                                        else Icons.Default.BookmarkBorder,
                                        contentDescription = if (doc.isBookmarked) "حذف نشان مهم"
                                        else "نشان کردن به عنوان مهم",
                                        tint = if (doc.isBookmarked) scheme.primary else scheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Text(
                                text = doc.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = scheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (doc.contentNotes.isNotBlank()) {
                                Text(
                                    text = doc.contentNotes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (!doc.fileUri.isNullOrBlank() || !doc.fileName.isNullOrBlank()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Default.AttachFile,
                                        contentDescription = null,
                                        tint = scheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = buildString {
                                            append(doc.fileName ?: "فایل پیوست")
                                            val size = formatFileSize(doc.fileSizeBytes)
                                            if (size.isNotBlank()) append(" • $size")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = scheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            Text(
                                text = "ثبت: ${formatTimestamp(doc.createdAt)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                if (!doc.fileUri.isNullOrBlank()) {
                                    TextButton(
                                        onClick = { openDocumentUri(context, doc.fileUri) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .height(TermChinDesign.MinTouchHeight)
                                            .testTag("document_open_${doc.id}")
                                    ) {
                                        Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("مشاهده فایل", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                if (!archived) {
                                    TextButton(
                                        onClick = { docToEdit = doc },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .height(TermChinDesign.MinTouchHeight)
                                            .testTag("document_edit_${doc.id}")
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            if (doc.fileUri.isNullOrBlank()) "ویرایش" else "ویرایش / جایگزینی",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    TextButton(
                                        onClick = { docToDelete = doc },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .height(TermChinDesign.MinTouchHeight)
                                            .testTag("document_delete_${doc.id}")
                                    ) {
                                        Icon(
                                            Icons.Default.DeleteOutline,
                                            contentDescription = null,
                                            tint = scheme.error,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            "حذف",
                                            color = scheme.error,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Attendance summary (links to the attendance screen; no duplicate system)
        DetailsSectionCard(
            title = "خلاصه حضور و غیاب",
            icon = Icons.Default.Check,
            count = attendance?.recorded ?: 0,
            tag = "course_details_attendance_section"
        ) {
            if (attendance == null || attendance.held == 0) {
                DetailsEmptyState(
                    icon = Icons.Default.Event,
                    text = "هنوز جلسه‌ای برای حضور و غیاب این درس ثبت نشده است."
                )
            } else {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DetailsBadge(
                        "حاضر ${JalaliDate.toFaDigits(attendance.present)}",
                        scheme.primaryContainer,
                        scheme.onPrimaryContainer
                    )
                    DetailsBadge(
                        "غایب ${JalaliDate.toFaDigits(attendance.absent)}",
                        scheme.errorContainer,
                        scheme.onErrorContainer
                    )
                    DetailsBadge(
                        "تأخیر ${JalaliDate.toFaDigits(attendance.late)}",
                        scheme.secondaryContainer,
                        scheme.onSecondaryContainer
                    )
                    DetailsBadge(
                        "موجه ${JalaliDate.toFaDigits(attendance.excused)}",
                        scheme.surfaceVariant,
                        scheme.onSurfaceVariant
                    )
                    if (attendance.unrecorded > 0) {
                        DetailsBadge(
                            "ثبت‌نشده ${JalaliDate.toFaDigits(attendance.unrecorded)}",
                            scheme.surfaceVariant,
                            scheme.onSurfaceVariant
                        )
                    }
                    DetailsBadge(
                        "کل ثبت‌شده ${JalaliDate.toFaDigits(attendance.recorded)}",
                        scheme.surfaceVariant,
                        scheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = "ثبت و مدیریت حضور و غیاب در صفحه اختصاصی حضور و غیاب انجام می‌شود.",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant
            )
            OutlinedButton(
                onClick = { onEvent(CoursesEvent.Navigate(AppDestination.ATTENDANCE)) },
                shape = TermChinDesign.ControlShape,
                modifier = Modifier
                    .height(TermChinDesign.MinTouchHeight)
                    .testTag("course_details_attendance")
            ) {
                Icon(Icons.Default.Event, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("مشاهده حضور و غیاب", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    // Delete group confirmation
    sectionToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { sectionToDelete = null },
            shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
            containerColor = scheme.surfaceContainerHigh,
            icon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = scheme.error) },
            title = { Text("حذف گروه ${JalaliDate.toFaDigits(target.sectionCode)}", fontWeight = FontWeight.Bold) },
            text = {
                Text("گروه ${JalaliDate.toFaDigits(target.sectionCode)} از درس «${course.name}» حذف می‌شود. خود درس و سایر گروه‌ها باقی می‌مانند.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onEvent(CoursesEvent.DeleteSection(target.section.id, target.sectionCode))
                        sectionToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.error),
                    shape = TermChinDesign.ControlShape,
                    modifier = Modifier.testTag("confirm_delete_section_button")
                ) {
                    Text("حذف گروه")
                }
            },
            dismissButton = {
                TextButton(onClick = { sectionToDelete = null }) { Text("انصراف") }
            }
        )
    }

    // Delete document confirmation
    docToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { docToDelete = null },
            shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
            containerColor = scheme.surfaceContainerHigh,
            icon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = scheme.error) },
            title = { Text("حذف «${target.title}»", fontWeight = FontWeight.Bold) },
            text = { Text("این جزوه/سند از درس «${course.name}» حذف می‌شود و قابل بازگشت نیست. فایل اصلی روی دستگاه حذف نمی‌شود.") },
            confirmButton = {
                Button(
                    onClick = {
                        onEvent(CoursesEvent.DeleteDocument(target.id))
                        docToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.error),
                    shape = TermChinDesign.ControlShape,
                    modifier = Modifier.testTag("confirm_delete_document_button")
                ) {
                    Text("حذف سند")
                }
            },
            dismissButton = {
                TextButton(onClick = { docToDelete = null }) { Text("انصراف") }
            }
        )
    }

    if (showAddDocument && !archived) {
        key(showAddDocument) {
            AddEditDocumentDialog(
                courses = listOf(course),
                initialCourseId = course.id,
                onDismiss = { showAddDocument = false },
                onConfirm = { _, title, category, notes, fileUri, fileName, fileSizeBytes, isBookmarked ->
                    onEvent(
                        CoursesEvent.AddDocument(
                            courseId = course.id,
                            title = title,
                            category = category,
                            notes = notes,
                            fileUri = fileUri,
                            fileName = fileName,
                            fileSizeBytes = fileSizeBytes,
                            isBookmarked = isBookmarked,
                        )
                    )
                    showAddDocument = false
                }
            )
        }
    }

    docToEdit?.let { existing ->
        key(existing.id) {
            AddEditDocumentDialog(
                courses = listOf(course),
                existingDocument = existing,
                initialCourseId = course.id,
                onDismiss = { docToEdit = null },
                onConfirm = { _, title, category, notes, fileUri, fileName, fileSizeBytes, isBookmarked ->
                    onEvent(
                        CoursesEvent.UpdateDocument(
                            existing.copy(
                                title = title.trim(),
                                category = category,
                                contentNotes = notes.trim(),
                                fileUri = fileUri,
                                fileName = fileName,
                                fileSizeBytes = fileSizeBytes,
                                isBookmarked = isBookmarked,
                            )
                        )
                    )
                    docToEdit = null
                }
            )
        }
    }
}

@Composable
private fun DetailsBadge(
    text: String,
    background: androidx.compose.ui.graphics.Color,
    foreground: androidx.compose.ui.graphics.Color,
) {
    Box(
        modifier = Modifier
            .clip(TermChinDesign.PillShape)
            .background(background)
            .padding(horizontal = 9.dp, vertical = 3.dp)
    ) {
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
private fun OverviewToggle(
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
                .padding(start = 8.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (checked) scheme.primary else scheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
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
private fun DetailsSectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    count: Int,
    tag: String,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    AuroraCard(
        shape = TermChinDesign.CardShape,
        tone = AuroraTone.Glass,
        contentPadding = PaddingValues(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(scheme.primaryContainer)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = JalaliDate.toFaDigits(count),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = scheme.onPrimaryContainer
                    )
                }
                trailing?.invoke()
            }
            content()
        }
    }
}

@Composable
private fun DetailsEmptyState(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(TermChinDesign.RowShape)
            .background(scheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = scheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
    }
}
