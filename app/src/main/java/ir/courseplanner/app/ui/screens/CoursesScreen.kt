package ir.courseplanner.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.data.model.normalizeCode
import ir.courseplanner.app.engine.ScheduleEngine
import ir.courseplanner.app.ui.CourseDegreeFilter
import ir.courseplanner.app.ui.CourseGroupFilter
import ir.courseplanner.app.ui.CourseMaterialFilter
import ir.courseplanner.app.ui.CoursePlannerViewModel
import ir.courseplanner.app.ui.CourseSortOrder
import ir.courseplanner.app.ui.CourseStatusFilter
import ir.courseplanner.app.ui.CourseUnitsFilter
import ir.courseplanner.app.ui.FILTERABLE_DAYS
import ir.courseplanner.app.ui.ManualSessionInput
import ir.courseplanner.app.ui.components.AddCourseDialog
import ir.courseplanner.app.ui.components.AddSectionDialog
import ir.courseplanner.app.ui.components.EditCourseDialog
import ir.courseplanner.app.ui.presentation.courses.CourseFormFeedback
import ir.courseplanner.app.ui.presentation.courses.CourseFormKind
import ir.courseplanner.app.ui.presentation.courses.CoursesEvent
import ir.courseplanner.app.ui.presentation.courses.CoursesUiState
import ir.courseplanner.app.ui.courseMatchesSearch
import ir.courseplanner.app.ui.screens.courses.CatalogQuickAddResults
import ir.courseplanner.app.ui.screens.courses.CourseCard
import ir.courseplanner.app.ui.screens.courses.CourseDetailsView
import ir.courseplanner.app.ui.screens.courses.FilterLabelRow
import ir.courseplanner.app.ui.theme.AuroraCard
import ir.courseplanner.app.ui.theme.AuroraSurface
import ir.courseplanner.app.ui.theme.AuroraTone
import ir.courseplanner.app.ui.theme.TermChinDesign
import ir.courseplanner.app.util.JalaliDate

@Composable
fun CoursesScreen(
    viewModel: CoursePlannerViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.coursesUiState.collectAsStateWithLifecycle()
    val feedback by viewModel.courseFormFeedback.collectAsStateWithLifecycle()
    CoursesContent(
        state = state,
        onEvent = viewModel::onCoursesEvent,
        modifier = modifier,
        feedback = feedback,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun CoursesContent(
    state: CoursesUiState,
    onEvent: (CoursesEvent) -> Unit,
    modifier: Modifier = Modifier,
    feedback: CourseFormFeedback? = null,
) {
    val searchQuery = state.searchQuery
    val selectedDept = state.selectedDept
    val sortOrder = state.sortOrder
    val filteredCourses = state.filteredCourses
    val activeCourses = state.coursesWithSections
    val archivedCourses = state.archivedCoursesWithSections
    val sectionsByCourse = state.sectionsByCourse
    val documentCountByCourse = state.documentCountByCourse
    val departmentNames = state.departmentNames
    val catalogOnlyCourseCount = state.catalogOnlyCourseCount
    val enrolledSections = state.enrolledSections
    val passedCourses = state.passedCourses
    val passedCourseCodes = state.passedCourseCodes
    val statusFilter = state.statusFilter
    val groupFilter = state.groupFilter
    val materialFilter = state.materialFilter
    val unitsFilter = state.unitsFilter
    val degreeFilter = state.degreeFilter
    val dayFilter = state.dayFilter
    val onlyWithSessions = state.onlyWithSessions

    var showAddCourseDialog by remember { mutableStateOf(false) }
    var courseForAddSection by remember { mutableStateOf<Course?>(null) }
    var courseToDelete by remember { mutableStateOf<Course?>(null) }
    var courseToEdit by remember { mutableStateOf<Course?>(null) }
    var sectionToEdit by remember { mutableStateOf<SectionWithDetails?>(null) }
    var sectionToDelete by remember { mutableStateOf<SectionWithDetails?>(null) }
    var showAdvancedFilters by rememberSaveable { mutableStateOf(false) }

    // Header summary: active «my courses» only; archived rows never inflate it.
    val myActiveCourses = remember(activeCourses) {
        activeCourses.filter { cws ->
            cws.course.isSelectedForGeneration ||
                cws.sections.any { it.section.isEnrolled }
        }
    }
    val myUnits = remember(myActiveCourses) { myActiveCourses.sumOf { it.course.credits } }
    val timetableCount = remember(myActiveCourses) {
        myActiveCourses.count { cws -> cws.sections.any { it.section.isEnrolled } }
    }
    val archivedCount = archivedCourses.size
    val sourceTotal = if (statusFilter == CourseStatusFilter.ARCHIVED) archivedCount else activeCourses.size

    val activeFilterCount =
        (if (selectedDept != null) 1 else 0) +
            (if (statusFilter != CourseStatusFilter.MY_COURSES) 1 else 0) +
            (if (unitsFilter != CourseUnitsFilter.ALL) 1 else 0) +
            (if (degreeFilter != CourseDegreeFilter.ALL) 1 else 0) +
            (if (dayFilter != null) 1 else 0) +
            (if (onlyWithSessions) 1 else 0) +
            (if (groupFilter != CourseGroupFilter.ALL) 1 else 0) +
            (if (materialFilter != CourseMaterialFilter.ALL) 1 else 0)
    val activeFilterSummary = listOfNotNull(
        statusFilter.takeIf { it != CourseStatusFilter.MY_COURSES }?.titleFa,
        selectedDept,
        groupFilter.takeIf { it != CourseGroupFilter.ALL }?.titleFa,
        materialFilter.takeIf { it != CourseMaterialFilter.ALL }?.titleFa,
        degreeFilter.takeIf { it != CourseDegreeFilter.ALL }?.titleFa,
        unitsFilter.takeIf { it != CourseUnitsFilter.ALL }?.titleFa,
        dayFilter?.let { ClassSession.getDayName(it) },
        "دارای ساعت کلاسی".takeIf { onlyWithSessions }
    ).joinToString(" • ")

    val allCourses = remember(activeCourses, archivedCourses) { activeCourses + archivedCourses }
    val allCourseCodes = remember(allCourses) {
        allCourses.map { normalizeCode(it.course.code) }.toSet()
    }

    // Catalog quick-add: portal-catalog rows that are not in «my courses» yet.
    val myCourseIds = remember(myActiveCourses) { myActiveCourses.map { it.course.id }.toSet() }
    val catalogMatches = remember(searchQuery, activeCourses, myCourseIds, statusFilter) {
        val q = searchQuery.trim()
        if (q.isEmpty() || statusFilter == CourseStatusFilter.ARCHIVED) emptyList()
        else activeCourses.filter { cws ->
            cws.course.id !in myCourseIds && courseMatchesSearch(cws, q)
        }.take(6)
    }

    val enrolledKey = remember(enrolledSections) {
        enrolledSections.map { it.section.id }.sorted().joinToString(",")
    }

    val detailsId = state.detailsCourseId
    val detailsCws = if (detailsId != null) {
        allCourses.firstOrNull { it.course.id == detailsId }
    } else null
    if (detailsId != null && detailsCws == null) {
        LaunchedEffect(detailsId) { onEvent(CoursesEvent.CloseCourseDetails) }
    }

    // Dialog lifecycle: a successful form result closes the matching dialog; a
    // failure keeps it open with the user's inputs and the inline error.
    LaunchedEffect(feedback?.id) {
        val result = feedback ?: return@LaunchedEffect
        if (!result.success) return@LaunchedEffect
        val handled = when (result.form) {
            CourseFormKind.ADD_COURSE -> {
                if (showAddCourseDialog) {
                    showAddCourseDialog = false
                    true
                } else false
            }
            CourseFormKind.EDIT_COURSE -> {
                if (courseToEdit != null) {
                    courseToEdit = null
                    true
                } else false
            }
            CourseFormKind.ADD_SECTION -> {
                if (courseForAddSection != null) {
                    courseForAddSection = null
                    true
                } else false
            }
            CourseFormKind.EDIT_SECTION -> {
                if (sectionToEdit != null) {
                    sectionToEdit = null
                    true
                } else false
            }
        }
        if (handled) onEvent(CoursesEvent.ClearCourseFormFeedback)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        floatingActionButton = {
            if (detailsCws == null) {
                ExtendedFloatingActionButton(
                    onClick = { onEvent(CoursesEvent.OpenAddCourse) },
                    icon = { Icon(Icons.Default.School, contentDescription = "کاتالوگ دروس") },
                    text = { Text("کاتالوگ دروس", fontWeight = FontWeight.Bold, fontSize = 13.sp) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = TermChinDesign.PillShape,
                    elevation = androidx.compose.material3.FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
                    modifier = Modifier.testTag("fab_add_course")
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (detailsCws != null) {
                val courseId = detailsCws.course.id
                CourseDetailsView(
                    state = state,
                    courseWithSections = detailsCws,
                    sections = sectionsByCourse[courseId].orEmpty(),
                    documents = state.documentsByCourse[courseId].orEmpty(),
                    enrolledSections = enrolledSections,
                    attendance = state.attendanceByCourse[courseId],
                    archivedTermLabel = state.lastArchivedTermByCourse[courseId],
                    onEvent = onEvent,
                    onBack = { onEvent(CoursesEvent.CloseCourseDetails) },
                    onEditCourse = {
                        onEvent(CoursesEvent.ClearCourseFormFeedback)
                        courseToEdit = detailsCws.course
                    },
                    onAddSection = {
                        onEvent(CoursesEvent.ClearCourseFormFeedback)
                        courseForAddSection = detailsCws.course
                    },
                    onEditSection = { sec ->
                        onEvent(CoursesEvent.ClearCourseFormFeedback)
                        sectionToEdit = sec
                    },
                    onRequestDeleteCourse = { courseToDelete = detailsCws.course },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                )
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val columns = when {
                        maxWidth >= 1080.dp -> 3
                        maxWidth >= 700.dp -> 2
                        else -> 1
                    }
                    val gridState = rememberLazyGridState()
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns),
                        state = gridState,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("courses_grid"),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 8.dp,
                            bottom = 112.dp
                        )
                    ) {
                        item(
                            key = "courses_header",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                // Masthead: title + honest summary + prominent Add Course.
                                Column(modifier = Modifier.padding(top = 8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "دروس من",
                                                style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.ExtraBold),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "مدیریت دروس، گروه‌ها و جزوه‌های ترم",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Button(
                                            onClick = {
                                                onEvent(CoursesEvent.ClearCourseFormFeedback)
                                                showAddCourseDialog = true
                                            },
                                            shape = TermChinDesign.ControlShape,
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            modifier = Modifier
                                                .height(TermChinDesign.MinTouchHeight)
                                                .testTag("add_course_button")
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "افزودن درس",
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        SummaryChip(
                                            icon = Icons.Default.School,
                                            text = "${JalaliDate.toFaDigits(myActiveCourses.size)} درس فعال",
                                            tag = "summary_courses"
                                        )
                                        SummaryChip(
                                            icon = Icons.AutoMirrored.Filled.MenuBook,
                                            text = "${JalaliDate.toFaDigits(myUnits)} واحد",
                                            tag = "summary_units"
                                        )
                                        SummaryChip(
                                            icon = Icons.Default.Event,
                                            text = "${JalaliDate.toFaDigits(timetableCount)} در برنامه هفتگی",
                                            tag = "summary_timetable"
                                        )
                                        SummaryChip(
                                            icon = Icons.Default.Archive,
                                            text = "${JalaliDate.toFaDigits(archivedCount)} آرشیو",
                                            tag = "summary_archived",
                                            highlighted = statusFilter == CourseStatusFilter.ARCHIVED,
                                            onClick = { onEvent(CoursesEvent.SetStatusFilter(CourseStatusFilter.ARCHIVED)) }
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                // Search + advanced filter toggle
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    TextField(
                                        value = searchQuery,
                                        onValueChange = { onEvent(CoursesEvent.SearchQueryChange(it)) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("course_search_input"),
                                        placeholder = {
                                            Text(
                                                "نام، کد، دانشکده، استاد یا گروه...",
                                                fontSize = 12.5.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Default.Search,
                                                contentDescription = "جست‌وجوی درس",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        },
                                        trailingIcon = {
                                            if (searchQuery.isNotBlank()) {
                                                IconButton(onClick = { onEvent(CoursesEvent.SearchQueryChange("")) }) {
                                                    Icon(Icons.Default.Clear, contentDescription = "پاک کردن جست‌وجو")
                                                }
                                            }
                                        },
                                        singleLine = true,
                                        colors = TextFieldDefaults.colors(
                                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                            focusedIndicatorColor = Color.Transparent,
                                            unfocusedIndicatorColor = Color.Transparent,
                                            disabledIndicatorColor = Color.Transparent,
                                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                                            cursorColor = MaterialTheme.colorScheme.primary
                                        ),
                                        shape = TermChinDesign.ControlShape
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(TermChinDesign.MinTouchHeight)
                                            .clip(TermChinDesign.ControlShape)
                                            .background(
                                                if (activeFilterCount > 0) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                            )
                                            .clickable { showAdvancedFilters = !showAdvancedFilters }
                                            .testTag("course_filter_button"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Default.FilterList,
                                            contentDescription = if (showAdvancedFilters) "بستن فیلترهای پیشرفته" else "فیلترهای پیشرفته",
                                            tint = if (activeFilterCount > 0) MaterialTheme.colorScheme.onPrimary
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        if (activeFilterCount > 0) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(4.dp)
                                                    .size(16.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.onPrimary),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = JalaliDate.toFaDigits(activeFilterCount),
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                // Scope chips (all courses / timetable / archive ...)
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(0.dp)
                                ) {
                                    val scopes = CourseStatusFilter.activeScopes + CourseStatusFilter.ARCHIVED
                                    scopes.forEach { scope ->
                                        val selected = statusFilter == scope
                                        val label = if (scope == CourseStatusFilter.ARCHIVED) {
                                            "${scope.titleFa} (${JalaliDate.toFaDigits(archivedCount)})"
                                        } else scope.titleFa
                                        FilterChip(
                                            selected = selected,
                                            onClick = { onEvent(CoursesEvent.SetStatusFilter(scope)) },
                                            label = {
                                                Text(
                                                    text = label,
                                                    fontSize = 12.sp,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            },
                                            shape = TermChinDesign.PillShape,
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                            ),
                                            modifier = Modifier.testTag("status_filter_${scope.name}")
                                        )
                                    }
                                }

                                // Collapsible advanced filters
                                AnimatedVisibility(
                                    visible = showAdvancedFilters,
                                    enter = fadeIn(),
                                    exit = fadeOut()
                                ) {
                                    AuroraCard(
                                        shape = TermChinDesign.CardShape,
                                        tone = AuroraTone.Glass,
                                        contentPadding = PaddingValues(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 6.dp)
                                            .testTag("course_advanced_filters")
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "فیلترهای پیشرفته",
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Text(
                                                    text = "${JalaliDate.toFaDigits(filteredCourses.size)} نتیجه",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.testTag("filter_result_count")
                                                )
                                                if (activeFilterCount > 0 || searchQuery.isNotBlank()) {
                                                    TextButton(
                                                        onClick = { onEvent(CoursesEvent.ClearCourseFilters) },
                                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                                    ) {
                                                        Text("بازنشانی", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                            }

                                            FilterLabelRow(label = "وضعیت گروه")
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                CourseGroupFilter.values().forEach { filter ->
                                                    SelectChip(
                                                        label = filter.titleFa,
                                                        selected = groupFilter == filter,
                                                        onClick = { onEvent(CoursesEvent.SetGroupFilter(filter)) },
                                                        tag = "group_filter_${filter.name}"
                                                    )
                                                }
                                            }

                                            FilterLabelRow(label = "جزوه و سرفصل")
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                CourseMaterialFilter.values().forEach { filter ->
                                                    SelectChip(
                                                        label = filter.titleFa,
                                                        selected = materialFilter == filter,
                                                        onClick = { onEvent(CoursesEvent.SetMaterialFilter(filter)) },
                                                        tag = "material_filter_${filter.name}"
                                                    )
                                                }
                                            }

                                            if (departmentNames.isNotEmpty()) {
                                                FilterLabelRow(label = "دانشکده")
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .horizontalScroll(rememberScrollState()),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    departmentNames.forEach { dept ->
                                                        val isSelected = if (dept == "همه") selectedDept == null else selectedDept == dept
                                                        SelectChip(
                                                            label = dept,
                                                            selected = isSelected,
                                                            onClick = {
                                                                onEvent(CoursesEvent.SelectDepartment(if (dept == "همه") null else dept))
                                                            }
                                                        )
                                                    }
                                                }
                                            }

                                            FilterLabelRow(label = "مقطع")
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                CourseDegreeFilter.values().forEach { filter ->
                                                    SelectChip(
                                                        label = filter.titleFa,
                                                        selected = degreeFilter == filter,
                                                        onClick = { onEvent(CoursesEvent.SetDegreeFilter(filter)) }
                                                    )
                                                }
                                            }

                                            FilterLabelRow(label = "واحد")
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                CourseUnitsFilter.values().forEach { filter ->
                                                    SelectChip(
                                                        label = filter.titleFa,
                                                        selected = unitsFilter == filter,
                                                        onClick = { onEvent(CoursesEvent.SetUnitsFilter(filter)) }
                                                    )
                                                }
                                            }

                                            FilterLabelRow(label = "روز کلاس")
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                SelectChip(
                                                    label = "همه روزها",
                                                    selected = dayFilter == null,
                                                    onClick = { onEvent(CoursesEvent.SetDayFilter(null)) }
                                                )
                                                FILTERABLE_DAYS.forEach { day ->
                                                    val isSelected = dayFilter == day
                                                    SelectChip(
                                                        label = ClassSession.getDayName(day),
                                                        selected = isSelected,
                                                        onClick = {
                                                            onEvent(CoursesEvent.SetDayFilter(if (isSelected) null else day))
                                                        }
                                                    )
                                                }
                                            }

                                            SelectChip(
                                                label = "فقط دارای ساعت کلاسی",
                                                selected = onlyWithSessions,
                                                onClick = { onEvent(CoursesEvent.SetOnlyWithSessions(!onlyWithSessions)) }
                                            )
                                        }
                                    }
                                }

                                if (activeFilterSummary.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = activeFilterSummary,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(
                                            onClick = { onEvent(CoursesEvent.ClearCourseFilters) },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                            modifier = Modifier.testTag("clear_filters_button")
                                        ) {
                                            Text("حذف فیلترها", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }

                                // Results row: matching count + sort control + passed-courses shortcut.
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "نمایش ${JalaliDate.toFaDigits(filteredCourses.size)} از ${JalaliDate.toFaDigits(sourceTotal)} درس",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("courses_result_count")
                                    )
                                    SortChip(
                                        sortOrder = sortOrder,
                                        onClick = {
                                            val next = when (sortOrder) {
                                                CourseSortOrder.NAME -> CourseSortOrder.CREDITS_DESC
                                                CourseSortOrder.CREDITS_DESC -> CourseSortOrder.CODE
                                                CourseSortOrder.CODE -> CourseSortOrder.NAME
                                            }
                                            onEvent(CoursesEvent.SetSortOrder(next))
                                        }
                                    )
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                // Passed-courses academic-record shortcut (compact row).
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(TermChinDesign.RowShape)
                                        .background(MaterialTheme.colorScheme.surface)
                                        .border(
                                            1.dp,
                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                                            TermChinDesign.RowShape
                                        )
                                        .clickable { onEvent(CoursesEvent.OpenPassedCourses) }
                                        .testTag("open_passed_courses")
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(TermChinDesign.ControlShape)
                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Default.School,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "دروس پاس‌شده",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = if (passedCourses.isEmpty()) {
                                                "سابقهٔ دروس گذرانده‌شده را ثبت کنید"
                                            } else {
                                                "${JalaliDate.toFaDigits(passedCourses.size)} درس • ${JalaliDate.toFaDigits(passedCourses.sumOf { it.credits })} واحد"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        Icons.Default.ChevronLeft,
                                        contentDescription = "باز کردن دروس پاس‌شده",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))
                            }
                        }

                        if (!state.isLoading && catalogMatches.isNotEmpty()) {
                            item(
                                key = "catalog_quick_add",
                                span = { GridItemSpan(maxLineSpan) }
                            ) {
                                CatalogQuickAddResults(
                                    catalogMatches = catalogMatches,
                                    sectionsByCourse = sectionsByCourse,
                                    onAdd = { onEvent(CoursesEvent.AddCatalogCourse(it)) }
                                )
                            }
                        }

                        if (state.isLoading) {
                            item(
                                key = "courses_loading",
                                span = { GridItemSpan(maxLineSpan) }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 36.dp)
                                        .testTag("courses_loading"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        CircularProgressIndicator()
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Text(
                                            text = "در حال بارگذاری دروس…",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        } else if (filteredCourses.isEmpty()) {
                            if (catalogMatches.isEmpty()) {
                                item(
                                    key = "courses_empty_state",
                                    span = { GridItemSpan(maxLineSpan) }
                                ) {
                                    CoursesEmptyContent(
                                        state = state,
                                        activeCourses = activeCourses,
                                        archivedCourses = archivedCourses,
                                        myActiveCourses = myActiveCourses,
                                        activeFilterCount = activeFilterCount,
                                        onEvent = onEvent,
                                        onOpenManualAdd = {
                                            onEvent(CoursesEvent.ClearCourseFormFeedback)
                                            showAddCourseDialog = true
                                        },
                                    )
                                }
                            } else {
                                item(
                                    key = "catalog_empty_note",
                                    span = { GridItemSpan(maxLineSpan) }
                                ) {
                                    Text(
                                        text = "در «دروس من» چیزی با این مشخصات یافت نشد.",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 4.dp)
                                    )
                                }
                            }
                        } else {
                            items(filteredCourses, key = { it.course.id }) { cws ->
                                val course = cws.course
                                val courseSections = sectionsByCourse[course.id].orEmpty()
                                CourseCard(
                                    courseWithSections = cws,
                                    sections = courseSections,
                                    enrolledKey = enrolledKey,
                                    docCount = documentCountByCourse[course.id] ?: 0,
                                    isPassed = passedCourseCodes.contains(normalizeCode(course.code)),
                                    onOpenDocuments = {
                                        onEvent(CoursesEvent.OpenCourseDocuments(course.id))
                                    },
                                    onToggleSelectedForGeneration = { isSelected ->
                                        onEvent(
                                            CoursesEvent.ToggleCourseSelectedForGeneration(
                                                course.id,
                                                isSelected,
                                            )
                                        )
                                    },
                                    onSelectSection = { sec, isEnrolled ->
                                        onEvent(CoursesEvent.ToggleSectionEnrolled(sec, isEnrolled))
                                    },
                                    onAddSectionClick = {
                                        onEvent(CoursesEvent.ClearCourseFormFeedback)
                                        courseForAddSection = course
                                    },
                                    onEditCourseClick = {
                                        onEvent(CoursesEvent.ClearCourseFormFeedback)
                                        courseToEdit = course
                                    },
                                    onDeleteCourseClick = { courseToDelete = course },
                                    onDeleteSectionClick = { sec -> sectionToDelete = sec },
                                    onEditSectionClick = { sec ->
                                        onEvent(CoursesEvent.ClearCourseFormFeedback)
                                        sectionToEdit = sec
                                    },
                                    checkConflict = { sec ->
                                        ScheduleEngine.findConflictWithCurrent(sec, enrolledSections)
                                    },
                                    onToggleTimetable = { inTimetable ->
                                        onEvent(CoursesEvent.ToggleCourseTimetable(course.id, inTimetable))
                                    },
                                    onOpenDetails = {
                                        onEvent(CoursesEvent.OpenCourseDetails(course.id))
                                    },
                                    onArchiveCourse = {
                                        onEvent(CoursesEvent.ArchiveCourse(course.id, course.name))
                                    },
                                    onRestoreCourse = {
                                        onEvent(CoursesEvent.RestoreCourse(course.id, course.name))
                                    },
                                    archivedTermLabel = state.lastArchivedTermByCourse[course.id],
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Add Course Dialog (manual form; waits for success feedback before closing)
    if (showAddCourseDialog) {
        AddCourseDialog(
            onDismiss = {
                showAddCourseDialog = false
                onEvent(CoursesEvent.ClearCourseFormFeedback)
            },
            onConfirm = { name, code, dept, credits, secCode, instructor, examDate, examStart, examEnd, sessions ->
                onEvent(
                    CoursesEvent.AddManualCourse(
                        name = name,
                        code = code,
                        department = dept,
                        credits = credits,
                        sectionCode = secCode,
                        instructor = instructor,
                        examDate = examDate,
                        examStartTime = examStart,
                        examEndTime = examEnd,
                        sessions = sessions,
                    )
                )
            },
            feedback = feedback,
            onClearFeedback = { onEvent(CoursesEvent.ClearCourseFormFeedback) },
            existingCourseCodes = allCourseCodes,
        )
    }

    // Add Section Dialog
    courseForAddSection?.let { targetCourse ->
        val existingCodes = remember(targetCourse.id, state.sectionsByCourse) {
            sectionsByCourse[targetCourse.id].orEmpty().map { it.section.sectionCode }.toSet()
        }
        AddSectionDialog(
            course = targetCourse,
            onDismiss = {
                courseForAddSection = null
                onEvent(CoursesEvent.ClearCourseFormFeedback)
            },
            onConfirm = { secCode, instructor, examDate, examStart, examEnd, sessions ->
                onEvent(
                    CoursesEvent.AddSectionToCourse(
                        courseId = targetCourse.id,
                        sectionCode = secCode,
                        instructor = instructor,
                        examDate = examDate,
                        examStartTime = examStart,
                        examEndTime = examEnd,
                        sessions = sessions,
                    )
                )
            },
            feedback = feedback,
            onClearFeedback = { onEvent(CoursesEvent.ClearCourseFormFeedback) },
            formKind = CourseFormKind.ADD_SECTION,
            existingSectionCodes = existingCodes,
        )
    }

    // Edit Section Dialog (same form as add, prefilled; enrollment is kept)
    sectionToEdit?.let { targetSection ->
        val existingCodes = remember(targetSection.section.id, state.sectionsByCourse) {
            sectionsByCourse[targetSection.section.courseId].orEmpty()
                .filter { it.section.id != targetSection.section.id }
                .map { it.section.sectionCode }
                .toSet()
        }
        AddSectionDialog(
            course = targetSection.course,
            onDismiss = {
                sectionToEdit = null
                onEvent(CoursesEvent.ClearCourseFormFeedback)
            },
            onConfirm = { secCode, instructor, examDate, examStart, examEnd, sessions ->
                onEvent(
                    CoursesEvent.UpdateSection(
                        sectionId = targetSection.section.id,
                        sectionCode = secCode,
                        instructor = instructor,
                        examDate = examDate,
                        examStartTime = examStart,
                        examEndTime = examEnd,
                        sessions = sessions,
                    )
                )
            },
            initialSectionCode = targetSection.section.sectionCode,
            initialInstructor = targetSection.section.instructor,
            initialExamDate = targetSection.section.examDate,
            initialExamTimeRange = targetSection.examTimeRange,
            initialSessions = targetSection.sessions.map { sess ->
                ManualSessionInput(
                    dayOfWeek = sess.dayOfWeek,
                    startTime = sess.startTime,
                    endTime = sess.endTime,
                    location = sess.location,
                    weekType = sess.weekType
                )
            },
            dialogTitle = "ویرایش گروه ${targetSection.section.sectionCode} • ${targetSection.course.name}",
            confirmLabel = "ذخیره تغییرات",
            feedback = feedback,
            onClearFeedback = { onEvent(CoursesEvent.ClearCourseFormFeedback) },
            formKind = CourseFormKind.EDIT_SECTION,
            existingSectionCodes = existingCodes,
        )
    }

    // Edit Course Dialog (in-place: sections, enrollments and docs are kept)
    courseToEdit?.let { targetCourse ->
        val otherCodes = remember(targetCourse.id, allCourseCodes) {
            allCourseCodes - normalizeCode(targetCourse.code)
        }
        EditCourseDialog(
            course = targetCourse,
            onDismiss = {
                courseToEdit = null
                onEvent(CoursesEvent.ClearCourseFormFeedback)
            },
            onConfirm = { name, code, department, credits ->
                onEvent(
                    CoursesEvent.UpdateCourse(
                        courseId = targetCourse.id,
                        name = name,
                        code = code,
                        department = department,
                        credits = credits,
                    )
                )
            },
            feedback = feedback,
            onClearFeedback = { onEvent(CoursesEvent.ClearCourseFormFeedback) },
            existingCourseCodes = otherCodes,
        )
    }

    // Delete Group Confirmation (course always stays intact)
    sectionToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { sectionToDelete = null },
            shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            icon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = {
                Text(
                    "حذف گروه ${JalaliDate.toFaDigits(target.sectionCode)}",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text("گروه ${JalaliDate.toFaDigits(target.sectionCode)} از درس «${target.course.name}» حذف می‌شود. خود درس و سایر گروه‌ها باقی می‌مانند.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onEvent(CoursesEvent.DeleteSection(target.section.id, target.sectionCode))
                        sectionToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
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

    // Delete Course Confirmation (explicit; archived wording warns about permanence)
    courseToDelete?.let { targetCourse ->
        val liveCourse = allCourses.firstOrNull { it.course.id == targetCourse.id }?.course
        val archived = liveCourse?.isArchived ?: targetCourse.isArchived
        AlertDialog(
            onDismissRequest = { courseToDelete = null },
            shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            icon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = {
                Text(
                    if (archived) "حذف دائمی درس «${targetCourse.name}»"
                    else "حذف درس «${targetCourse.name}»",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    if (archived) {
                        "این درس برای همیشه حذف می‌شود؛ گروه‌ها، جزوات و سابقه حضور آن نیز از بین می‌رود. این عمل قابل بازگشت نیست."
                    } else {
                        "این درس و همه گروه‌ها، جزوات و سابقه حضور آن حذف می‌شوند. اگر می‌خواهید سابقه حفظ شود، به‌جای حذف آن را آرشیو کنید."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onEvent(CoursesEvent.DeleteCourse(targetCourse.id, targetCourse.name))
                        courseToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    shape = TermChinDesign.ControlShape,
                    modifier = Modifier.testTag("confirm_delete_course_button")
                ) {
                    Text(if (archived) "بله، حذف دائمی" else "بله، حذف کن")
                }
            },
            dismissButton = {
                TextButton(onClick = { courseToDelete = null }) {
                    Text("انصراف")
                }
            }
        )
    }
}

@Composable
private fun SummaryChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    tag: String,
    highlighted: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val background = if (highlighted) scheme.tertiaryContainer else scheme.surfaceVariant.copy(alpha = 0.65f)
    val foreground = if (highlighted) scheme.onTertiaryContainer else scheme.onSurfaceVariant
    val content: @Composable () -> Unit = {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlighted) scheme.onTertiaryContainer else scheme.primary,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = foreground,
                maxLines = 1,
                softWrap = false
            )
        }
    }
    if (onClick != null) {
        AuroraSurface(
            onClick = onClick,
            shape = TermChinDesign.PillShape,
            color = background,
            border = null,
            modifier = Modifier
                .testTag(tag)
                .semantics(mergeDescendants = true) {}
        ) { content() }
    } else {
        AuroraSurface(
            shape = TermChinDesign.PillShape,
            color = background,
            border = null,
            modifier = Modifier
                .testTag(tag)
                .semantics(mergeDescendants = true) {}
        ) { content() }
    }
}

@Composable
private fun SelectChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String? = null,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                softWrap = false
            )
        },
        shape = TermChinDesign.PillShape,
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
        ),
        modifier = if (tag != null) Modifier.testTag(tag) else Modifier
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CoursesEmptyContent(
    state: CoursesUiState,
    activeCourses: List<ir.courseplanner.app.data.model.CourseWithSections>,
    archivedCourses: List<ir.courseplanner.app.data.model.CourseWithSections>,
    myActiveCourses: List<ir.courseplanner.app.data.model.CourseWithSections>,
    activeFilterCount: Int,
    onEvent: (CoursesEvent) -> Unit,
    onOpenManualAdd: () -> Unit,
) {
    val searchQuery = state.searchQuery
    val statusFilter = state.statusFilter
    val catalogOnlyCourseCount = state.catalogOnlyCourseCount

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("courses_empty_state"),
        contentAlignment = Alignment.TopCenter
    ) {
        AuroraCard(
            shape = TermChinDesign.CardShape,
            tone = AuroraTone.Glass,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (statusFilter == CourseStatusFilter.ARCHIVED) Icons.Default.Archive
                        else Icons.Default.School,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))

                val headline: String
                val body: String
                var primaryAction: @Composable () -> Unit = {}
                var secondaryAction: (@Composable () -> Unit)? = null

                when {
                    activeCourses.isEmpty() && archivedCourses.isEmpty() -> {
                        headline = "کاتالوگ دروس هنوز خالی است."
                        body = "می‌توانید اولین درس خود را دستی ثبت نمایید یا از کاتالوگ پرتال درس اضافه کنید."
                        primaryAction = {
                            Button(
                                onClick = onOpenManualAdd,
                                shape = TermChinDesign.RowShape,
                                modifier = Modifier.testTag("empty_add_manual_button")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("افزودن درس دستی")
                            }
                        }
                    }
                    statusFilter == CourseStatusFilter.ARCHIVED && archivedCourses.isEmpty() -> {
                        headline = "درسی در آرشیو نیست."
                        body = "دروس تمام‌شده یا قدیمی را می‌توانید آرشیو کنید تا سابقه، گروه‌ها و جزوه‌هایشان حفظ شود و از فهرست دروس فعال خارج شوند."
                        primaryAction = {
                            Button(
                                onClick = { onEvent(CoursesEvent.SetStatusFilter(CourseStatusFilter.MY_COURSES)) },
                                shape = TermChinDesign.RowShape,
                                modifier = Modifier.testTag("empty_back_to_active_button")
                            ) {
                                Text("بازگشت به دروس فعال")
                            }
                        }
                    }
                    myActiveCourses.isEmpty() && searchQuery.isBlank() &&
                        activeFilterCount == 0 && catalogOnlyCourseCount > 0 -> {
                        headline = "کاتالوگ پرتال با ${JalaliDate.toFaDigits(catalogOnlyCourseCount)} درس آماده است."
                        body = "از صفحه کاتالوگ می‌توانید پیشنهادهای سازگار با برنامه فعلی را ببینید و بدون وارد کردن کد، درس اضافه کنید."
                        primaryAction = {
                            Button(
                                onClick = { onEvent(CoursesEvent.OpenAddCourse) },
                                shape = TermChinDesign.RowShape
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("مشاهده پیشنهادها و افزودن درس")
                            }
                        }
                        secondaryAction = {
                            TextButton(
                                onClick = onOpenManualAdd,
                                modifier = Modifier.testTag("empty_add_manual_button")
                            ) {
                                Text("افزودن درس دستی", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    else -> {
                        headline = if (statusFilter == CourseStatusFilter.ARCHIVED) {
                            "هیچ درسی در آرشیو با این مشخصات یافت نشد."
                        } else {
                            "هیچ درسی با این مشخصات یافت نشد."
                        }
                        body = "فیلترها یا عبارت جست‌وجو را بررسی کنید، یا درس جدید اضافه نمایید."
                        primaryAction = {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = { onEvent(CoursesEvent.ClearCourseFilters) },
                                    shape = TermChinDesign.RowShape,
                                    modifier = Modifier.testTag("empty_clear_filters_button")
                                ) {
                                    Text("حذف همه فیلترها")
                                }
                                TextButton(
                                    onClick = onOpenManualAdd,
                                    modifier = Modifier.testTag("empty_add_manual_button")
                                ) {
                                    Text("افزودن درس", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                Text(
                    text = headline,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(14.dp))
                primaryAction()
                if (secondaryAction != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    secondaryAction.invoke()
                }
            }
        }
    }
}

/**
 * Sort control for the course list: one tap cycles name → most credits → code.
 */
@Composable
private fun SortChip(
    sortOrder: CourseSortOrder,
    onClick: () -> Unit
) {
    AuroraSurface(
        onClick = onClick,
        shape = TermChinDesign.PillShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        border = null,
        modifier = Modifier.testTag("course_sort_control")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.AutoMirrored.Filled.Sort,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = sortOrder.titleFa,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1
            )
        }
    }
}
