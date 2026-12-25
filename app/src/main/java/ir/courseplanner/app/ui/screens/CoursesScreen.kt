package ir.courseplanner.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.ui.ManualSessionInput
import ir.courseplanner.app.ui.CourseDegreeFilter
import ir.courseplanner.app.ui.CoursePlannerViewModel
import ir.courseplanner.app.ui.CourseSortOrder
import ir.courseplanner.app.ui.CourseUnitsFilter
import ir.courseplanner.app.ui.FILTERABLE_DAYS
import ir.courseplanner.app.ui.components.AddCourseDialog
import ir.courseplanner.app.ui.components.AddSectionDialog
import ir.courseplanner.app.engine.ScheduleEngine
import ir.courseplanner.app.ui.components.EditCourseDialog
import ir.courseplanner.app.ui.components.PageHeader
import ir.courseplanner.app.ui.presentation.courses.CoursesEvent
import ir.courseplanner.app.ui.presentation.courses.CoursesUiState
import ir.courseplanner.app.ui.screens.courses.CatalogQuickAddResults
import ir.courseplanner.app.ui.screens.courses.CourseCard
import ir.courseplanner.app.ui.screens.courses.FilterLabelRow
import ir.courseplanner.app.ui.theme.AuroraSurface
import ir.courseplanner.app.ui.theme.TermChinDesign
import ir.courseplanner.app.util.JalaliDate

@Composable
fun CoursesScreen(
    viewModel: CoursePlannerViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.coursesUiState.collectAsStateWithLifecycle()
    CoursesContent(
        state = state,
        onEvent = viewModel::onCoursesEvent,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CoursesContent(
    state: CoursesUiState,
    onEvent: (CoursesEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    val searchQuery = state.searchQuery
    val selectedDept = state.selectedDept
    val sortOrder = state.sortOrder
    val filteredCourses = state.filteredCourses
    val allCoursesWithSections = state.coursesWithSections
    val sectionsByCourse = state.sectionsByCourse
    val documentCountByCourse = state.documentCountByCourse
    val departmentNames = state.departmentNames
    val catalogOnlyCourseCount = state.catalogOnlyCourseCount
    val selectedCount = remember(allCoursesWithSections) {
        allCoursesWithSections.count { it.course.isSelectedForGeneration }
    }
    val enrolledSections = state.enrolledSections
    val passedCourses = state.passedCourses
    val passedCourseCodes = state.passedCourseCodes

    var showAddCourseDialog by remember { mutableStateOf(false) }
    var courseForAddSection by remember { mutableStateOf<Course?>(null) }
    var courseToDelete by remember { mutableStateOf<Course?>(null) }
    var courseToEdit by remember { mutableStateOf<Course?>(null) }
    var sectionToEdit by remember { mutableStateOf<SectionWithDetails?>(null) }
    var showFiltersSheet by remember { mutableStateOf(false) }

    // Filter state lives here so both the compact toolbar badge and the filter
    // sheet read the same source of truth.
    val unitsFilter = state.unitsFilter
    val degreeFilter = state.degreeFilter
    val dayFilter = state.dayFilter
    val onlyWithSessions = state.onlyWithSessions
    val activeFilterCount =
        (if (selectedDept != null) 1 else 0) +
            (if (unitsFilter != CourseUnitsFilter.ALL) 1 else 0) +
            (if (degreeFilter != CourseDegreeFilter.ALL) 1 else 0) +
            (if (dayFilter != null) 1 else 0) +
            (if (onlyWithSessions) 1 else 0)
    val activeFilterSummary = listOfNotNull(
        selectedDept,
        degreeFilter.takeIf { it != CourseDegreeFilter.ALL }?.titleFa,
        unitsFilter.takeIf { it != CourseUnitsFilter.ALL }?.titleFa,
        dayFilter?.let { ClassSession.getDayName(it) },
        "دارای ساعت".takeIf { onlyWithSessions }
    ).joinToString(" • ")

    val departments = departmentNames
    // Stable signature of the enrollment set: conflict checks are recomputed
    // only when enrollments actually change, not on every recomposition.
    val enrolledKey = remember(enrolledSections) {
        enrolledSections.map { it.section.id }.sorted().joinToString(",")
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onEvent(CoursesEvent.OpenAddCourse) },
                icon = { Icon(Icons.Default.Add, contentDescription = "افزودن درس") },
                text = { Text("افزودن درس", fontWeight = FontWeight.Bold, fontSize = 13.sp) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = TermChinDesign.PillShape,
                elevation = androidx.compose.material3.FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
                modifier = Modifier.testTag("fab_add_course")
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            // Large-title header carries the count and the sort control, so the
            // screen needs neither a hero banner nor a separate info bar.
            PageHeader(
                title = "دروس من",
                subtitle = buildString {
                    append("${JalaliDate.toFaDigits(filteredCourses.size)} درس")
                    val credits = filteredCourses.sumOf { it.course.credits }
                    if (credits > 0) {
                        append(" • ${JalaliDate.toFaDigits(credits)} واحد")
                    }
                    if (selectedCount > 0) {
                        append(" • ${JalaliDate.toFaDigits(selectedCount)} در برنامه‌ساز")
                    }
                },
                trailing = {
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
                },
                modifier = Modifier.padding(top = 8.dp)
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Studio toolbar: a filled quiet search field paired with a single
            // filter button that opens the filter sheet. Filters are no longer
            // an inline panel pushing the ledger down the page.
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
                            "جست‌وجوی درس، کد یا استاد...",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
                        .clickable { showFiltersSheet = true }
                        .testTag("course_filter_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.FilterList,
                        contentDescription = "فیلترها",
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

            if (activeFilterSummary.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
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
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                    ) {
                        Text("حذف فیلترها", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Academic-record shortcut: a quiet tonal tile, never part of the
            // current-term ledger or the generator.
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
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(TermChinDesign.ControlShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.School,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "دروس پاس‌شده",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (passedCourses.isEmpty()) {
                            "سابقهٔ دروس گذرانده‌شده را ثبت کنید"
                        } else {
                            "${JalaliDate.toFaDigits(passedCourses.size)} درس • ${JalaliDate.toFaDigits(passedCourses.sumOf { it.credits })} واحد"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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

            // Quick-add by course code: matches inside the hidden portal catalog
            // (courses not yet in "my courses"). The cards are rendered inside the
            // LazyColumn below so any number of matches stays scrollable.
            val myCourseIds = remember(allCoursesWithSections) {
                allCoursesWithSections.filter { cws ->
                    cws.course.isSelectedForGeneration ||
                        cws.sections.any { it.section.isEnrolled }
                }.map { it.course.id }.toSet()
            }
            val catalogMatches = remember(searchQuery, allCoursesWithSections) {
                val q = searchQuery.trim()
                if (q.isEmpty()) emptyList()
                else allCoursesWithSections.filter { cws ->
                    cws.course.id !in myCourseIds &&
                        (cws.course.code.contains(q, ignoreCase = true) ||
                            cws.course.name.contains(q, ignoreCase = true))
                }.take(6)
            }

            Spacer(modifier = Modifier.height(4.dp))

            // The old sort chip row and info bar lived here. Both were merged
            // into the header (sort control + counts), leaving the list to start
            // right under the filter panel.

            // Whenever sorting or any filter/search changes, the result set is
            // rebuilt — jump back to the top so the user never has to scroll
            // up manually to see the new order.
            val listState = rememberLazyListState()
            LaunchedEffect(
                sortOrder, unitsFilter, degreeFilter,
                dayFilter, onlyWithSessions, selectedDept, searchQuery
            ) {
                listState.scrollToItem(0)
            }

            if (filteredCourses.isEmpty()) {
                // When the search matches catalog courses, show those scrollable
                // cards first — the "nothing found" box alone would hide them.
                if (catalogMatches.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CatalogQuickAddResults(
                            catalogMatches = catalogMatches,
                            sectionsByCourse = sectionsByCourse,
                            onAdd = { onEvent(CoursesEvent.AddCatalogCourse(it)) }
                        )
                        Text(
                            text = "در «دروس من» چیزی با این مشخصات یافت نشد.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    ir.courseplanner.app.ui.theme.AuroraCard(
                        shape = TermChinDesign.CardShape,
                        tone = ir.courseplanner.app.ui.theme.AuroraTone.Glass,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.School,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            // Guide the user when the portal catalog exists but
                            // "my courses" is still empty: search a code to add.
                            if (allCoursesWithSections.isEmpty()) {
                                Text(
                                    text = "کاتالوگ دروس هنوز خالی است.",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "می‌توانید اولین درس خود را دستی ثبت نمایید.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Button(
                                    onClick = { showAddCourseDialog = true },
                                    shape = TermChinDesign.RowShape
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("افزودن درس دستی")
                                }
                            } else if (searchQuery.isBlank() && catalogOnlyCourseCount > 0
                            ) {
                                Text(
                                    text = "کاتالوگ پرتال با $catalogOnlyCourseCount درس آماده است.",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "از صفحه «افزودن درس» می‌توانید پیشنهادهای سازگار با برنامه فعلی را ببینید و بدون وارد کردن کد، درس اضافه کنید.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                Button(
                                    onClick = { onEvent(CoursesEvent.OpenAddCourse) },
                                    shape = TermChinDesign.RowShape
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("مشاهده پیشنهادها و افزودن درس")
                                }
                            } else {
                                Text(
                                    text = "هیچ درسی با این مشخصات یافت نشد.",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "فیلترها یا عبارت جست‌وجو را بررسی کنید، یا درس جدید اضافه نمایید.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Button(
                                        onClick = { onEvent(CoursesEvent.OpenAddCourse) },
                                        shape = TermChinDesign.RowShape
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("افزودن درس")
                                    }
                                    TextButton(onClick = { onEvent(CoursesEvent.ClearCourseFilters) }) {
                                        Text("حذف همه فیلترها", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 88.dp)
                ) {
                    if (catalogMatches.isNotEmpty()) {
                        item(key = "catalog_quick_add") {
                            CatalogQuickAddResults(
                                catalogMatches = catalogMatches,
                                sectionsByCourse = sectionsByCourse,
                                onAdd = { onEvent(CoursesEvent.AddCatalogCourse(it)) }
                            )
                        }
                    }
                    items(filteredCourses, key = { it.course.id }) { cws ->
                        CourseCard(
                            courseWithSections = cws,
                            sections = sectionsByCourse[cws.course.id].orEmpty(),
                            enrolledKey = enrolledKey,
                            docCount = documentCountByCourse[cws.course.id] ?: 0,
                            isPassed = passedCourseCodes.contains(
                                ir.courseplanner.app.data.model.normalizeCode(cws.course.code)
                            ),
                            onOpenDocuments = {
                                onEvent(CoursesEvent.OpenCourseDocuments(cws.course.id))
                            },
                            onToggleSelectedForGeneration = { isSelected ->
                                onEvent(
                                    CoursesEvent.ToggleCourseSelectedForGeneration(
                                        cws.course.id,
                                        isSelected,
                                    )
                                )
                            },
                            onSelectSection = { sec, isEnrolled ->
                                onEvent(CoursesEvent.ToggleSectionEnrolled(sec, isEnrolled))
                            },
                            onAddSectionClick = {
                                courseForAddSection = cws.course
                            },
                            onEditCourseClick = {
                                courseToEdit = cws.course
                            },
                            onDeleteCourseClick = {
                                courseToDelete = cws.course
                            },
                            onDeleteSectionClick = { sec ->
                                onEvent(CoursesEvent.DeleteSection(sec.section.id, sec.sectionCode))
                            },
                            onEditSectionClick = { sec ->
                                sectionToEdit = sec
                            },
                            checkConflict = { sec ->
                                ScheduleEngine.findConflictWithCurrent(sec, enrolledSections)
                            }
                        )
                    }
                }
            }
        }
    }

    // Filter sheet: all course filters live in one bottom sheet instead of an
    // inline panel, so the ledger stays at the top of the screen.
    if (showFiltersSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showFiltersSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "فیلترهای درس‌ها",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    if (activeFilterCount > 0) {
                        TextButton(onClick = { onEvent(CoursesEvent.ClearCourseFilters) }) {
                            Text("حذف همه", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                FilterLabelRow(label = "دانشکده")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    departments.forEach { dept ->
                        val isSelected = if (dept == "همه") selectedDept == null else selectedDept == dept
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                onEvent(CoursesEvent.SelectDepartment(if (dept == "همه") null else dept))
                            },
                            label = {
                                Text(
                                    text = dept,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            shape = TermChinDesign.PillShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            )
                        )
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
                        val isSelected = degreeFilter == filter
                        FilterChip(
                            selected = isSelected,
                            onClick = { onEvent(CoursesEvent.SetDegreeFilter(filter)) },
                            label = {
                                Text(
                                    text = filter.titleFa,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            shape = TermChinDesign.PillShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            )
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
                        val isSelected = unitsFilter == filter
                        FilterChip(
                            selected = isSelected,
                            onClick = { onEvent(CoursesEvent.SetUnitsFilter(filter)) },
                            label = {
                                Text(
                                    text = filter.titleFa,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            shape = TermChinDesign.PillShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            )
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
                    FilterChip(
                        selected = dayFilter == null,
                        onClick = { onEvent(CoursesEvent.SetDayFilter(null)) },
                        label = { Text("همه روزها", fontSize = 12.sp) },
                        shape = TermChinDesign.PillShape
                    )
                    FILTERABLE_DAYS.forEach { day ->
                        val isSelected = dayFilter == day
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                onEvent(CoursesEvent.SetDayFilter(if (isSelected) null else day))
                            },
                            label = {
                                Text(
                                    text = ClassSession.getDayName(day),
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            shape = TermChinDesign.PillShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            )
                        )
                    }
                }

                FilterChip(
                    selected = onlyWithSessions,
                    onClick = { onEvent(CoursesEvent.SetOnlyWithSessions(!onlyWithSessions)) },
                    label = {
                        Text(
                            "فقط دارای ساعت کلاسی",
                            fontSize = 12.sp,
                            fontWeight = if (onlyWithSessions) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    shape = TermChinDesign.PillShape,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                    )
                )

                Button(
                    onClick = { showFiltersSheet = false },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(TermChinDesign.PrimaryButtonHeight),
                    shape = TermChinDesign.ControlShape
                ) {
                    Text(
                        text = if (activeFilterCount > 0) "نمایش نتایج" else "بستن",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    // Add Course Dialog
    if (showAddCourseDialog) {
        AddCourseDialog(
            onDismiss = { showAddCourseDialog = false },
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
                showAddCourseDialog = false
            }
        )
    }

    // Add Section Dialog
    courseForAddSection?.let { targetCourse ->
        AddSectionDialog(
            course = targetCourse,
            onDismiss = { courseForAddSection = null },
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
                courseForAddSection = null
            }
        )
    }

    // Edit Section Dialog (same form as add, prefilled; enrollment is kept)
    sectionToEdit?.let { targetSection ->
        AddSectionDialog(
            course = targetSection.course,
            onDismiss = { sectionToEdit = null },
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
                sectionToEdit = null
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
            confirmLabel = "ذخیره تغییرات"
        )
    }

    // Edit Course Dialog (in-place: sections, enrollments and docs are kept)
    courseToEdit?.let { targetCourse ->
        EditCourseDialog(
            course = targetCourse,
            onDismiss = { courseToEdit = null },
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
                courseToEdit = null
            }
        )
    }

    // Delete Course Confirmation
    courseToDelete?.let { targetCourse ->
        AlertDialog(
            onDismissRequest = { courseToDelete = null },
            shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            icon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("حذف درس «${targetCourse.name}»", fontWeight = FontWeight.Bold) },
            text = { Text("آیا مطمئن هستید که می‌خواهید این درس و تمام گروه‌های آن را حذف کنید؟") },
            confirmButton = {
                Button(
                    onClick = {
                        onEvent(CoursesEvent.DeleteCourse(targetCourse.id, targetCourse.name))
                        courseToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    shape = TermChinDesign.ControlShape
                ) {
                    Text("بله، حذف کن")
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

/**
 * Sort control for the course list: one tap cycles name → most credits → code.
 * It lives in the header rather than its own toolbar row, so the list starts
 * immediately under the filter panel.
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
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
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
