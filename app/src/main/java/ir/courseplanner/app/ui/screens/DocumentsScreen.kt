package ir.courseplanner.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues as LayoutPaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.courseplanner.app.ui.theme.BookmarkAmberDark
import ir.courseplanner.app.ui.theme.BookmarkAmberLight
import ir.courseplanner.app.ui.theme.CategoryGreenDark
import ir.courseplanner.app.ui.theme.CategoryGreenLight
import ir.courseplanner.app.ui.theme.CategoryOrangeDark
import ir.courseplanner.app.ui.theme.CategoryOrangeLight
import ir.courseplanner.app.ui.theme.CategoryPinkDark
import ir.courseplanner.app.ui.theme.CategoryPinkLight
import ir.courseplanner.app.ui.theme.CategoryPurpleDark
import ir.courseplanner.app.ui.theme.CategoryPurpleLight
import ir.courseplanner.app.ui.theme.CategoryTealDark
import ir.courseplanner.app.ui.theme.CategoryTealLight
import ir.courseplanner.app.ui.theme.isDarkTheme
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.CourseDocument
import ir.courseplanner.app.data.model.DocumentCategory
import ir.courseplanner.app.data.model.DocumentWithCourse
import ir.courseplanner.app.ui.AppDestination
import ir.courseplanner.app.ui.CoursePlannerViewModel
import ir.courseplanner.app.ui.components.PageHeader
import ir.courseplanner.app.ui.presentation.documents.DocumentsEvent
import ir.courseplanner.app.ui.presentation.documents.DocumentsUiState
import ir.courseplanner.app.ui.screens.courses.FilterLabelRow
import ir.courseplanner.app.ui.theme.AuroraCard
import ir.courseplanner.app.ui.theme.AuroraSurface
import ir.courseplanner.app.ui.theme.AuroraTone
import ir.courseplanner.app.ui.theme.TermChinDesign
import ir.courseplanner.app.util.JalaliDate
import java.util.Calendar
import java.util.Locale

@Composable
fun DocumentsScreen(
    viewModel: CoursePlannerViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.documentsUiState.collectAsStateWithLifecycle()
    DocumentsContent(
        state = state,
        onEvent = viewModel::onDocumentsEvent,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DocumentsContent(
    state: DocumentsUiState,
    onEvent: (DocumentsEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val allCourses = state.allCourses
    val enrolledSections = state.enrolledSections
    // Tabs and pickers only for courses that are on the applied weekly plan
    // (finalized enrollments), not the hidden portal catalog.
    val courses = remember(allCourses, enrolledSections) {
        val enrolledCourseIds = enrolledSections.map { it.course.id }.toSet()
        allCourses.filter { it.id in enrolledCourseIds }
    }
    val allDocsRaw = state.documentsWithCourse
    val allDocs = remember(allDocsRaw, courses) {
        val allowedIds = courses.map { it.id }.toSet()
        allDocsRaw.filter { it.course.id in allowedIds }
    }
    val filteredDocsRaw = state.filteredDocuments
    val filteredDocs = remember(filteredDocsRaw, courses) {
        val allowedIds = courses.map { it.id }.toSet()
        filteredDocsRaw.filter { it.course.id in allowedIds }
    }
    val selectedCourseId = state.selectedCourseId
    val selectedCategory = state.selectedCategory
    val searchQuery = state.searchQuery
    val onlyBookmarked = state.onlyBookmarked

    LaunchedEffect(courses, selectedCourseId) {
        if (selectedCourseId != null && courses.none { it.id == selectedCourseId }) {
            onEvent(DocumentsEvent.SelectCourseFilter(null))
        }
    }

    var showAddDialog by remember { mutableStateOf(false) }
    var editingDoc by remember { mutableStateOf<CourseDocument?>(null) }
    var docToDelete by remember { mutableStateOf<CourseDocument?>(null) }

    Scaffold(
        modifier = modifier.testTag("documents_screen"),
        containerColor = Color.Transparent,
        floatingActionButton = {
            if (courses.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = { showAddDialog = true },
                    icon = { Icon(Icons.Filled.Add, contentDescription = "افزودن سند") },
                    text = { Text("افزودن جزوه / سند", fontWeight = FontWeight.Bold) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = TermChinDesign.PillShape,
                    elevation = androidx.compose.material3.FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
                    modifier = Modifier.testTag("fab_add_document")
                )
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // Header — large title plus the one state toggle this screen needs.
            // No tonal band: the same large-title pattern as Courses/Settings.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp)
            ) {
                TermPageHeader(
                    title = "جزوات و اسناد",
                    subtitle = buildString {
                        append("${JalaliDate.toFaDigits(filteredDocs.size)} سند")
                        val docCourseCount = filteredDocs.map { it.course.id }.distinct().size
                        if (docCourseCount > 0) {
                            append(" • ${JalaliDate.toFaDigits(docCourseCount)} درس")
                        }
                    },
                    onBack = { onEvent(DocumentsEvent.Navigate(AppDestination.COURSES)) },
                    backDescription = "بازگشت به دروس",
                    backTestTag = "documents_back_button",
                    trailing = {
                        BookmarkFilterChip(
                            selected = onlyBookmarked,
                            onClick = { onEvent(DocumentsEvent.ToggleOnlyBookmarked) }
                        )
                    }
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Search Field
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { onEvent(DocumentsEvent.SearchQueryChange(it)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("doc_search_field"),
                    placeholder = {
                        Text(
                            "جستجو در عنوان، یادداشت، نام فایل یا درس...",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Filled.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onEvent(DocumentsEvent.SearchQueryChange("")) }) {
                                Icon(Icons.Filled.Clear, contentDescription = "پاک کردن", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                        unfocusedBorderColor = Color.Transparent,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        cursorColor = MaterialTheme.colorScheme.primary
                    ),
                    shape = TermChinDesign.ControlShape
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Filters: two full-bleed chip rows under small labels, the native
            // pattern for horizontal filters. A card clipped the scrolling
            // chips at its rounded corner, so they now run to the screen edge.
            if (courses.isNotEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterLabelRow(
                        label = "درس",
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            FilterChip(
                                selected = selectedCourseId == null,
                                onClick = { onEvent(DocumentsEvent.SelectCourseFilter(null)) },
                                shape = TermChinDesign.PillShape,
                                border = null,
                                colors = docFilterChipColors(),
                                label = { Text("همه دروس (${allDocs.size})", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false) }
                            )
                        }
                        items(courses, key = { it.id }) { course ->
                            val docCountForCourse = allDocs.count { it.course.id == course.id }
                            FilterChip(
                                selected = selectedCourseId == course.id,
                                onClick = { onEvent(DocumentsEvent.SelectCourseFilter(course.id)) },
                                shape = TermChinDesign.PillShape,
                                border = null,
                                colors = docFilterChipColors(),
                                label = {
                                    Text("${course.name} ($docCountForCourse)", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    FilterLabelRow(
                        label = "دسته",
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            FilterChip(
                                selected = selectedCategory == null,
                                onClick = { onEvent(DocumentsEvent.SelectCategoryFilter(null)) },
                                shape = TermChinDesign.PillShape,
                                border = null,
                                colors = docFilterChipColors(),
                                label = { Text("همه دسته‌ها", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false) }
                            )
                        }
                        items(DocumentCategory.values().toList(), key = { it.name }) { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { onEvent(DocumentsEvent.SelectCategoryFilter(cat)) },
                                shape = TermChinDesign.PillShape,
                                border = null,
                                colors = docFilterChipColors(),
                                label = { Text(cat.titleFa, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                }
            }

            // Main Content Area
            if (courses.isEmpty()) {
                // Empty state: No courses yet
                NoCoursesEmptyState(
                    onGoToCourses = { onEvent(DocumentsEvent.Navigate(AppDestination.COURSES)) }
                )
            } else if (allDocs.isEmpty()) {
                // Empty state: No documents added yet
                NoDocumentsEmptyState(onAddFirst = { showAddDialog = true })
            } else if (filteredDocs.isEmpty()) {
                // Empty state: Search/filter returned 0
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FilterList,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "هیچ سندی با این فیلترها یافت نشد",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "فیلترها یا عبارت جستجو را تغییر دهید.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        OutlinedButton(
                            onClick = { onEvent(DocumentsEvent.ClearFilters) }
                        ) {
                            Text("پاکسازی فیلترها")
                        }
                    }
                }
            } else {
                // Document List
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 88.dp)
                ) {
                    items(
                        items = filteredDocs,
                        key = { it.document.id }
                    ) { docWithCourse ->
                        DocumentItemCard(
                            item = docWithCourse,
                            onToggleBookmark = {
                                onEvent(
                                    DocumentsEvent.ToggleBookmark(
                                        docWithCourse.document.id,
                                        docWithCourse.document.isBookmarked,
                                    )
                                )
                            },
                            onEdit = { editingDoc = docWithCourse.document },
                            onDelete = { docToDelete = docWithCourse.document },
                            onOpenUri = { uriString ->
                                openDocumentUri(context, uriString)
                            },
                            onShare = {
                                shareDocumentDetails(context, docWithCourse)
                            },
                            onCopyNotes = { notes ->
                                copyToClipboard(context, notes)
                            }
                        )
                    }
                }
            }
        }
    }

    // Add Document Dialog
    if (showAddDialog) {
        AddEditDocumentDialog(
            courses = courses,
            initialCourseId = selectedCourseId ?: courses.firstOrNull()?.id,
            onDismiss = { showAddDialog = false },
            onConfirm = { courseId, title, cat, notes, uri, fileName, size, isBookmarked ->
                onEvent(
                    DocumentsEvent.AddDocument(
                        courseId = courseId,
                        title = title,
                        category = cat,
                        notes = notes,
                        fileUri = uri,
                        fileName = fileName,
                        fileSizeBytes = size,
                        isBookmarked = isBookmarked,
                    )
                )
                showAddDialog = false
            }
        )
    }

    // Edit Document Dialog
    editingDoc?.let { doc ->
        AddEditDocumentDialog(
            courses = courses,
            existingDocument = doc,
            initialCourseId = doc.courseId,
            onDismiss = { editingDoc = null },
            onConfirm = { courseId, title, cat, notes, uri, fileName, size, isBookmarked ->
                onEvent(
                    DocumentsEvent.UpdateDocument(
                        doc.copy(
                            courseId = courseId,
                            title = title,
                            category = cat,
                            contentNotes = notes,
                            fileUri = uri,
                            fileName = fileName,
                            fileSizeBytes = size,
                            isBookmarked = isBookmarked,
                        )
                    )
                )
                editingDoc = null
            }
        )
    }

    // Delete Confirmation Dialog
    docToDelete?.let { doc ->
        AlertDialog(
            onDismissRequest = { docToDelete = null },
            shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("حذف جزوه یا سند", fontWeight = FontWeight.Bold) },
            text = { Text("آیا از حذف «${doc.title}» اطمینان دارید؟ این عملیات غیرقابل بازگشت است.") },
            confirmButton = {
                Button(
                    onClick = {
                        onEvent(DocumentsEvent.DeleteDocument(doc.id))
                        docToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("حذف شود")
                }
            },
            dismissButton = {
                TextButton(onClick = { docToDelete = null }) {
                    Text("انصراف")
                }
            }
        )
    }
}

@Composable
private fun DocumentItemCard(
    item: DocumentWithCourse,
    onToggleBookmark: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onOpenUri: (String) -> Unit,
    onShare: () -> Unit,
    onCopyNotes: (String) -> Unit
) {
    val doc = item.document
    val course = item.course
    // The category keeps its color, but as a 7dp dot in the meta line instead
    // of a full pastel chip — the title stays the loudest thing on the card.
    val (_, categoryAccent) = getCategoryColors(doc.category)
    var expandedNotes by remember { mutableStateOf(false) }
    var actionsExpanded by remember { mutableStateOf(false) }

    // Same card language as the Courses screen (Surface + hairline border +
    // shared card shape). No shadow: elevation is reserved for things that
    // float (FAB), not for list rows.
    val scheme = MaterialTheme.colorScheme
    AuroraCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("doc_card_${doc.id}"),
        shape = TermChinDesign.CardShape,
        tone = AuroraTone.Glass,
        contentPadding = LayoutPaddingValues(0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 16.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 3.dp, end = 4.dp)
                ) {
                    // Title first: the document's name is what the user scans.
                    Text(
                        text = doc.title,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(
                        modifier = Modifier
                            .clip(TermChinDesign.PillShape)
                            .background(scheme.surfaceVariant.copy(alpha = 0.7f))
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(categoryAccent)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${doc.category.titleFa} • ${course.name}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Text(
                        text = formatTimestamp(doc.createdAt),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                        modifier = Modifier.padding(top = 3.dp)
                    )
                }

                // Bookmark is a state, so it stays a direct toggle; the three
                // secondary actions collapse into one menu so deletion never
                // outshouts the document itself.
                IconButton(
                    onClick = onToggleBookmark,
                    modifier = Modifier
                        .size(TermChinDesign.MinTouchHeight)
                        .testTag("doc_bookmark_${doc.id}")
                ) {
                    Icon(
                        imageVector = if (doc.isBookmarked) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = if (doc.isBookmarked) "برداشتن نشان" else "نشان کردن",
                        tint = if (doc.isBookmarked) {
                            if (isDarkTheme()) BookmarkAmberDark else BookmarkAmberLight
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }

                Box {
                    IconButton(
                        onClick = { actionsExpanded = true },
                        modifier = Modifier
                            .size(TermChinDesign.MinTouchHeight)
                            .testTag("doc_menu_${doc.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = "گزینه‌های سند",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = actionsExpanded,
                        onDismissRequest = { actionsExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("اشتراک‌گذاری") },
                            leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
                            onClick = {
                                actionsExpanded = false
                                onShare()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("ویرایش") },
                            leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                            onClick = {
                                actionsExpanded = false
                                onEdit()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("حذف", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            },
                            onClick = {
                                actionsExpanded = false
                                onDelete()
                            }
                        )
                    }
                }
            }

            // Notes / Text Content if available
            if (doc.contentNotes.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                AuroraSurface(
                    color = scheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = TermChinDesign.ControlShape,
                    border = null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 12.dp)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = doc.contentNotes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = if (expandedNotes) Int.MAX_VALUE else 3,
                            overflow = TextOverflow.Ellipsis
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (doc.contentNotes.length > 100) {
                                Text(
                                    text = if (expandedNotes) "نمایش کمتر" else "نمایش کامل...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable(role = Role.Button) { expandedNotes = !expandedNotes }
                                )
                            } else {
                                Spacer(modifier = Modifier.width(1.dp))
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.clickable(role = Role.Button) { onCopyNotes(doc.contentNotes) }
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentCopy,
                                    contentDescription = "کپی",
                                    modifier = Modifier.size(13.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "کپی متن",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            // Attached file: a quieter row than a bordered inner card.
            if (!doc.fileUri.isNullOrBlank() || !doc.fileName.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 10.dp)
                        .clip(TermChinDesign.RowShape)
                        .background(scheme.surfaceVariant.copy(alpha = 0.6f))
                        .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.AttachFile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = doc.fileName ?: "فایل پیوست",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            softWrap = false
                        )
                        if (doc.fileSizeBytes > 0) {
                            Text(
                                text = formatFileSize(doc.fileSizeBytes),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    if (!doc.fileUri.isNullOrBlank()) {
                        IconButton(
                            onClick = { onOpenUri(doc.fileUri) },
                            modifier = Modifier.size(TermChinDesign.MinTouchHeight)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = "مشاهده فایل",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Bookmark filter. The star behaves like a bookmark everywhere else in the app
 * (amber when on); the container stays neutral so the header keeps exactly one
 * accent at a time.
 */
@Composable
private fun BookmarkFilterChip(
    selected: Boolean,
    onClick: () -> Unit
) {
    AuroraSurface(
        onClick = onClick,
        shape = TermChinDesign.PillShape,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
        },
        border = null,
        modifier = Modifier.testTag("doc_bookmark_filter")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (selected) Icons.Filled.Star else Icons.Outlined.StarBorder,
                contentDescription = null,
                tint = if (selected) {
                    if (isDarkTheme()) BookmarkAmberDark else BookmarkAmberLight
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "نشان‌شده‌ها",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1
            )
        }
    }
}

/** One chip palette for both filter rows: the screen's primary accent. */
@Composable
private fun docFilterChipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
    labelColor = MaterialTheme.colorScheme.onSurfaceVariant
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun AddEditDocumentDialog(
    courses: List<Course>,
    existingDocument: CourseDocument? = null,
    initialCourseId: Long? = null,
    onDismiss: () -> Unit,
    onConfirm: (
        courseId: Long,
        title: String,
        category: DocumentCategory,
        notes: String,
        fileUri: String?,
        fileName: String?,
        fileSizeBytes: Long,
        isBookmarked: Boolean
    ) -> Unit
) {
    val context = LocalContext.current
    var selectedCourseId by remember {
        mutableStateOf(existingDocument?.courseId ?: initialCourseId ?: courses.firstOrNull()?.id ?: 0L)
    }
    var title by remember { mutableStateOf(existingDocument?.title ?: "") }
    var selectedCategory by remember { mutableStateOf(existingDocument?.category ?: DocumentCategory.PAMPHLET) }
    var notes by remember { mutableStateOf(existingDocument?.contentNotes ?: "") }
    var isBookmarked by remember { mutableStateOf(existingDocument?.isBookmarked ?: false) }

    var attachedUri by remember { mutableStateOf(existingDocument?.fileUri) }
    var attachedFileName by remember { mutableStateOf(existingDocument?.fileName) }
    var attachedFileSize by remember { mutableStateOf(existingDocument?.fileSizeBytes ?: 0L) }

    var courseDropdownExpanded by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // SAF file picker launcher
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                // Request persistable read permission
                val takeFlags: Int = Intent.FLAG_GRANT_READ_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, takeFlags)
            } catch (e: Exception) {
                // Persistable permission might fail on some providers; continue with uri
            }

            attachedUri = uri.toString()

            // Resolve file name and size from content provider
            var resolvedName: String? = null
            var resolvedSize: Long = 0L
            try {
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIndex != -1) {
                            resolvedName = cursor.getString(nameIndex)
                        }
                        if (sizeIndex != -1) {
                            resolvedSize = cursor.getLong(sizeIndex)
                        }
                    }
                }
            } catch (e: Exception) {
                // Fallback to last path segment
                resolvedName = uri.lastPathSegment
            }

            attachedFileName = resolvedName ?: "سند پیوست"
            attachedFileSize = resolvedSize
        }
    }

    // Controlled full-width dialog (like the course/section dialogs) with a
    // scrollable body so small screens and the soft keyboard never clip the
    // actions. The explicit width also avoids the platform-default-width
    // measure loop that text fields hit inside dialogs.
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        AuroraSurface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
            ) {
                Text(
                    text = if (existingDocument == null) "افزودن جزوه / سند جدید" else "ویرایش جزوه / سند",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Course selector: a read-only field with an overlay trigger and a
                // plain DropdownMenu. Deliberately avoids ExposedDropdownMenuBox /
                // menuAnchor, whose anchor measurement loop never settles inside a
                // dialog under Robolectric (and causes needless remeasures).
                Box(modifier = Modifier.fillMaxWidth()) {
                    val currentCourse = courses.find { it.id == selectedCourseId }
                    OutlinedTextField(
                        value = currentCourse?.let { "${it.name} (${it.code})" } ?: "انتخاب درس",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("درس مربوطه") },
                        trailingIcon = {
                            Icon(
                                Icons.Default.ArrowDropDown,
                                contentDescription = "انتخاب درس",
                                modifier = Modifier.size(22.dp)
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = TermChinDesign.RowShape
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clip(TermChinDesign.RowShape)
                            .clickable(role = Role.DropdownList) { courseDropdownExpanded = true }
                    )

                    DropdownMenu(
                        expanded = courseDropdownExpanded,
                        onDismissRequest = { courseDropdownExpanded = false }
                    ) {
                        courses.forEach { course ->
                            DropdownMenuItem(
                                text = { Text("${course.name} - ${course.department} (${course.code})") },
                                onClick = {
                                    selectedCourseId = course.id
                                    courseDropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Title field
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        if (it.isNotBlank()) errorMessage = null
                    },
                    label = { Text("عنوان سند / جزوه *") },
                    placeholder = { Text("مثلاً: جزوه فصول ۱ تا ۳ یا نمونه سوال پایان‌ترم") },
                    isError = errorMessage != null,
                    supportingText = errorMessage?.let { { Text(it, color = MaterialTheme.colorScheme.error) } },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_document_title"),
                    shape = TermChinDesign.RowShape
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Category chips
                Text(
                    text = "دسته‌بندی:",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DocumentCategory.values().forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat.titleFa, fontSize = 11.sp) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Notes / Summary Multiline text
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("خلاصه، یادداشت یا نکات کلیدی") },
                    placeholder = { Text("فرمول‌های مهم، سرفصل‌های امتحانی یا توضیحات...") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                    shape = TermChinDesign.RowShape
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Attached File Section
                if (!attachedUri.isNullOrBlank()) {
                    AuroraSurface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        shape = TermChinDesign.ControlShape,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    Icons.Filled.AttachFile,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = attachedFileName ?: "فایل پیوست",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    attachedUri = null
                                    attachedFileName = null
                                    attachedFileSize = 0L
                                },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "حذف فایل", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            filePickerLauncher.launch(
                                arrayOf(
                                    "application/pdf",
                                    "image/*",
                                    "application/msword",
                                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                    "text/plain",
                                    "*/*"
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = TermChinDesign.RowShape
                    ) {
                        Icon(Icons.Filled.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("پیوست فایل (PDF، تصویر یا سند)", fontSize = 12.5.sp)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Bookmark toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "نشان کردن به عنوان سند مهم",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Switch(
                        checked = isBookmarked,
                        onCheckedChange = { isBookmarked = it }
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("انصراف")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (title.isBlank()) {
                                errorMessage = "لطفاً عنوان را وارد نمایید."
                                return@Button
                            }
                            if (selectedCourseId == 0L) {
                                errorMessage = "لطفاً درس را انتخاب کنید."
                                return@Button
                            }
                            onConfirm(
                                selectedCourseId,
                                title,
                                selectedCategory,
                                notes,
                                attachedUri,
                                attachedFileName,
                                attachedFileSize,
                                isBookmarked
                            )
                        },
                        modifier = Modifier.testTag("submit_document_button"),
                        shape = TermChinDesign.RowShape
                    ) {
                        Text(if (existingDocument == null) "ذخیره سند" else "به‌روزرسانی")
                    }
                }
            }
        }
    }
}

@Composable
private fun NoCoursesEmptyState(onGoToCourses: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                 imageVector = Icons.AutoMirrored.Filled.MenuBook,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                modifier = Modifier.size(64.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "هنوز درس نهایی‌شده‌ای ندارید",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "تب جزوات فقط برای دروسی است که در برنامه هفتگی اعمال و نهایی شده‌اند. ابتدا دروس را انتخاب کنید و برنامه را اعمال نمایید.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(20.dp))
            Button(
                onClick = onGoToCourses,
                shape = TermChinDesign.RowShape
            ) {
                Text("ورود به بخش دروس و افزودن درس")
            }
        }
    }
}

@Composable
private fun NoDocumentsEmptyState(onAddFirst: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            AuroraSurface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                shape = CircleShape,
                modifier = Modifier.size(80.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.FolderOpen,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(44.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "دفترچه جزوات و اسناد شما خالی است",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "شما می‌توانید جزوه‌های کلاسی، خلاصه‌درس‌ها، نمونه‌سوالات امتحانی، اسلایدها و فایل‌های PDF را به تفکیک درس‌هایتان در اینجا ذخیره کنید.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(20.dp))
            Button(
                onClick = onAddFirst,
                shape = TermChinDesign.RowShape
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("افزودن اولین جزوه یا سند")
            }
        }
    }
}

@Composable
internal fun getCategoryColors(category: DocumentCategory): Pair<Color, Color> {
    // Category accents follow the active palette: the light variants stay
    // readable on a white card, the dark variants on a dark surface.
    val accent = if (isDarkTheme()) {
        when (category) {
            DocumentCategory.PAMPHLET -> MaterialTheme.colorScheme.primary
            DocumentCategory.SUMMARY -> CategoryGreenDark
            DocumentCategory.EXAM_SAMPLE -> CategoryPurpleDark
            DocumentCategory.ASSIGNMENT -> CategoryOrangeDark
            DocumentCategory.SLIDES -> CategoryTealDark
            DocumentCategory.NOTE -> CategoryPinkDark
        }
    } else {
        when (category) {
            DocumentCategory.PAMPHLET -> MaterialTheme.colorScheme.primary
            DocumentCategory.SUMMARY -> CategoryGreenLight
            DocumentCategory.EXAM_SAMPLE -> CategoryPurpleLight
            DocumentCategory.ASSIGNMENT -> CategoryOrangeLight
            DocumentCategory.SLIDES -> CategoryTealLight
            DocumentCategory.NOTE -> CategoryPinkLight
        }
    }
    return accent.copy(alpha = 0.15f) to accent
}

internal fun formatTimestamp(timestamp: Long): String {
    val cal = Calendar.getInstance().apply { timeInMillis = timestamp }
    val epochDay = JalaliDate.daysFromCivil(
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH) + 1,
        cal.get(Calendar.DAY_OF_MONTH)
    )
    val ymd = JalaliDate.fromEpochDay(epochDay) ?: return ""
    val time = String.format(
        Locale.US,
        "%02d:%02d",
        cal.get(Calendar.HOUR_OF_DAY),
        cal.get(Calendar.MINUTE)
    )
    return JalaliDate.toFaDigits("${JalaliDate.format(ymd.year, ymd.month, ymd.day)} - $time")
}

internal fun formatFileSize(bytes: Long): String {
    if (bytes <= 0) return ""
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return if (mb >= 1.0) {
        String.format(Locale.US, "%.1f MB", mb)
    } else {
        String.format(Locale.US, "%.0f KB", kb)
    }
}

internal fun openDocumentUri(context: Context, uriString: String) {
    try {
        val uri = Uri.parse(uriString)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, context.contentResolver.getType(uri) ?: "*/*")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "مشاهده سند"))
    } catch (e: Exception) {
        Toast.makeText(context, "امکان باز کردن مستقیم فایل وجود ندارد یا برنامه مناسب نصب نیست.", Toast.LENGTH_LONG).show()
    }
}

private fun shareDocumentDetails(context: Context, item: DocumentWithCourse) {
    val doc = item.document
    val text = buildString {
        appendLine("📚 ${doc.title}")
        appendLine("درس: ${item.course.name} (${item.course.code})")
        appendLine("دسته‌بندی: ${doc.category.titleFa}")
        if (doc.contentNotes.isNotBlank()) {
            appendLine("\nیادداشت‌ها و خلاصه:")
            appendLine(doc.contentNotes)
        }
        if (!doc.fileName.isNullOrBlank()) {
            appendLine("\nنام فایل پیوست: ${doc.fileName}")
        }
    }

    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, doc.title)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "اشتراک‌گذاری اطلاعات جزوه"))
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText("Notes", text)
    clipboard.setPrimaryClip(clip)
    Toast.makeText(context, "متن یادداشت در کلیپ‌بورد کپی شد.", Toast.LENGTH_SHORT).show()
}
