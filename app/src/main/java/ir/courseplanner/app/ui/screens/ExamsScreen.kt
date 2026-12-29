package ir.courseplanner.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.Exam
import ir.courseplanner.app.data.model.ExamType
import ir.courseplanner.app.data.preferences.EXAM_VIEW_MODE_CALENDAR
import ir.courseplanner.app.data.preferences.EXAM_VIEW_MODE_LIST
import ir.courseplanner.app.engine.ExamCenterEngine
import ir.courseplanner.app.engine.ExamSemesterStatus
import ir.courseplanner.app.engine.ExamWithCourse
import ir.courseplanner.app.notifications.ReminderNotifications
import ir.courseplanner.app.ui.CoursePlannerViewModel
import ir.courseplanner.app.ui.components.PageHeader
import ir.courseplanner.app.ui.presentation.exams.ExamFormState
import ir.courseplanner.app.ui.presentation.exams.ExamsEvent
import ir.courseplanner.app.ui.presentation.exams.ExamsUiState
import ir.courseplanner.app.ui.theme.AuroraCard
import ir.courseplanner.app.ui.theme.AuroraSurface
import ir.courseplanner.app.ui.theme.AuroraTone
import ir.courseplanner.app.ui.theme.TermChinDesign
import ir.courseplanner.app.ui.AppDestination
import ir.courseplanner.app.util.JalaliDate

@Composable
fun ExamsScreen(
    viewModel: CoursePlannerViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.examsUiState.collectAsStateWithLifecycle()
    ExamsContent(
        state = state,
        onEvent = viewModel::onExamsEvent,
        modifier = modifier,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExamsContent(
    state: ExamsUiState,
    onEvent: (ExamsEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    val form = state.form
    val details = state.detailsExam
    val deleteConfirm = state.deleteConfirmExam

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("exams_screen"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            PageHeader(
                title = "امتحانات",
                subtitle = "مدیریت تاریخ امتحانات و یادآوری‌ها",
                trailing = {
                    IconButton(
                        onClick = { onEvent(ExamsEvent.OpenReminderSettings) },
                        modifier = Modifier.testTag("exams_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "تنظیمات یادآوری‌ها",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        }

        item {
            Button(
                onClick = { onEvent(ExamsEvent.OpenAddExam) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(TermChinDesign.PrimaryButtonHeight)
                    .testTag("exams_add_button"),
                shape = TermChinDesign.PrimaryButtonShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    modifier = Modifier.size(TermChinDesign.IconMd)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "افزودن امتحان",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            }
        }

        if (state.activeCourses.isEmpty()) {
            item {
                NoCoursesNotice(onGoToCourses = { onEvent(ExamsEvent.Navigate(AppDestination.COURSES)) })
            }
        }

        if (state.semesterDatesInvalid) {
            item {
                SemesterSetupNotice(onGoToSettings = { onEvent(ExamsEvent.Navigate(AppDestination.SETTINGS)) })
            }
        }

        item {
            ExamSummaryCard(state = state)
        }

        val registration = state.registrationReminder
        if (registration != null) {
            item {
                RegistrationReminderBanner(
                    state = state,
                    stage = registration.stage,
                    progressPercent = registration.progressPercent,
                    thresholdPercent = registration.thresholdPercent,
                    missingCourses = registration.missingCourses,
                    onEvent = onEvent
                )
            }
        }

        if (!state.hasAnyExams) {
            item {
                EmptyExamsCard(onEvent = onEvent)
            }
        } else {
            val nearest = state.nearestUpcoming
            if (nearest != null) {
                item {
                    NearestExamHero(
                        item = nearest,
                        state = state,
                        onClick = { onEvent(ExamsEvent.OpenExamDetails(nearest.exam.id)) }
                    )
                }
            } else {
                item {
                    NoUpcomingCard(onEvent = onEvent)
                }
            }

            item {
                ViewModeToggle(state = state, onEvent = onEvent)
            }

            if (state.viewMode == EXAM_VIEW_MODE_LIST) {
                if (state.upcoming.isNotEmpty()) {
                    item {
                        SectionTitle(
                            title = "امتحان‌های پیش‌رو",
                            icon = Icons.Default.Event
                        )
                    }
                    items(state.upcoming) { item ->
                        ExamCompactCard(
                            item = item,
                            state = state,
                            isPast = false,
                            modifier = Modifier.testTag("exam_list_card_${item.exam.id}"),
                            onClick = { onEvent(ExamsEvent.OpenExamDetails(item.exam.id)) },
                            onDelete = { onEvent(ExamsEvent.RequestDeleteExam(item.exam.id)) }
                        )
                    }
                }
            } else {
                item {
                    ExamCalendarCard(state = state, onEvent = onEvent)
                }
                item {
                    SelectedDaySection(state = state, onEvent = onEvent)
                }
            }

            if (state.past.isNotEmpty()) {
                item {
                    SectionTitle(
                        title = "تاریخچهٔ امتحان‌ها",
                        icon = Icons.Default.History
                    )
                }
                items(state.past) { item ->
                    ExamCompactCard(
                        item = item,
                        state = state,
                        isPast = true,
                        modifier = Modifier.testTag("exam_history_card_${item.exam.id}"),
                        onClick = { onEvent(ExamsEvent.OpenExamDetails(item.exam.id)) },
                        onDelete = { onEvent(ExamsEvent.RequestDeleteExam(item.exam.id)) }
                    )
                }
            }
        }
    }

    if (form != null) {
        ExamFormDialog(
            state = state,
            form = form,
            onEvent = onEvent
        )
    }
    if (details != null) {
        ExamDetailsDialog(
            item = details,
            state = state,
            onEvent = onEvent
        )
    }
    if (deleteConfirm != null) {
        DeleteExamDialog(
            item = deleteConfirm,
            onEvent = onEvent
        )
    }
    if (state.showReminderSettings) {
        ExamReminderSettingsDialog(
            state = state,
            onEvent = onEvent
        )
    }
}

// ---------------------------------------------------------------------------
// Header / notices / summary
// ---------------------------------------------------------------------------

@Composable
private fun NoCoursesNotice(onGoToCourses: () -> Unit) {
    AuroraCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("exams_no_courses_notice"),
        shape = TermChinDesign.CardShape,
        tone = AuroraTone.Quiet,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "هنوز درسی نداری",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "برای ثبت امتحان، ابتدا در بخش دروس یک درس اضافه کن.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(
                onClick = onGoToCourses,
                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
            ) {
                Text("رفتن به دروس")
            }
        }
    }
}

@Composable
private fun SemesterSetupNotice(onGoToSettings: () -> Unit) {
    AuroraCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("exams_semester_notice"),
        shape = TermChinDesign.CardShape,
        tone = AuroraTone.Quiet,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(TermChinDesign.IconMd)
                )
                Text(
                    text = "تاریخ شروع ترم تنظیم نشده است",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = "برای محاسبهٔ پیشرفت ترم و نمایش یادآوری ثبت تاریخ امتحانات در روزهای پایانی ترم، ابتدا تاریخ شروع ترم را در تنظیمات آموزشی مشخص کن. تا آن زمان تاریخ‌ها، شمارش معکوس و یادآوری‌های امتحان‌ها عادی کار می‌کنند.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(
                onClick = onGoToSettings,
                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                modifier = Modifier.testTag("exam_semester_settings_button")
            ) {
                Text("تنظیم تاریخ ترم")
            }
        }
    }
}

@Composable
private fun ExamSummaryCard(state: ExamsUiState) {
    val total = state.exams.size
    val upcoming = state.upcoming.size
    val nearest = state.nearestUpcoming
    val remaining = nearest?.let { ExamCenterEngine.countdownLabel(it.exam, state.todayEpochDay) } ?: "—"
    val progress = state.semesterProgress

    AuroraCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("exams_summary_card"),
        shape = TermChinDesign.CardShape,
        tone = AuroraTone.Glass,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SummaryTile(
                    label = "کل امتحان‌ها",
                    value = JalaliDate.toFaDigits(total),
                    modifier = Modifier.weight(1f)
                )
                SummaryTile(
                    label = "امتحان‌های پیش‌رو",
                    value = JalaliDate.toFaDigits(upcoming),
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SummaryTile(
                    label = "نزدیک‌ترین امتحان",
                    value = nearest?.course?.name ?: "—",
                    modifier = Modifier.weight(1f)
                )
                SummaryTile(
                    label = "باقی‌مانده",
                    value = remaining,
                    modifier = Modifier.weight(1f)
                )
            }
            if (!state.semesterDatesInvalid) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "پیشرفت ترم",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val progressLabel = when (progress.status) {
                            ExamSemesterStatus.BEFORE_START -> "پیش از شروع ترم"
                            ExamSemesterStatus.ENDED -> "پایان ترم"
                            else -> "${JalaliDate.toFaDigits(progress.percent)}٪"
                        }
                        Text(
                            text = progressLabel,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (progress.percent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(TermChinDesign.PillShape),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    AuroraSurface(
        modifier = modifier,
        shape = TermChinDesign.RowShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RegistrationReminderBanner(
    state: ExamsUiState,
    stage: Int,
    progressPercent: Int,
    thresholdPercent: Int,
    missingCourses: List<Course>,
    onEvent: (ExamsEvent) -> Unit
) {
    val fa = JalaliDate.toFaDigits(progressPercent)
    val faThreshold = JalaliDate.toFaDigits(thresholdPercent)
    AuroraCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("exams_registration_banner"),
        shape = TermChinDesign.CardShape,
        tone = AuroraTone.Accent,
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                    Icon(
                        imageVector = Icons.Default.Event,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(TermChinDesign.IconMd)
                    )
                    Text(
                        text = if (stage == 2) "یادآوری پایانی ثبت امتحانات" else "ثبت تاریخ امتحانات",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                IconButton(
                    onClick = { onEvent(ExamsEvent.DismissRegistrationReminder(stage)) },
                    modifier = Modifier
                        .size(32.dp)
                        .testTag("exam_registration_dismiss_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.WarningAmber,
                        contentDescription = "بستن یادآوری",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.size(TermChinDesign.IconSm)
                    )
                }
            }
            Text(
                text = "به روزهای پایانی ترم نزدیک می‌شویم! تاریخ امتحاناتت را ثبت کن تا یادآوری‌ها را به‌موقع دریافت کنی.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                text = "پیشرفت ترم: $fa٪ (آستانهٔ یادآوری: $faThreshold٪) • ${JalaliDate.toFaDigits(missingCourses.size)} درس بدون تاریخ امتحان",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                missingCourses.forEach { course ->
                    FilterChip(
                        selected = false,
                        onClick = { onEvent(ExamsEvent.OpenAddExamForCourse(course.id)) },
                        label = {
                            Text(
                                text = course.name,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.testTag("exam_missing_course_${course.id}"),
                        shape = TermChinDesign.PillShape,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                            labelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = {
                        val firstMissing = missingCourses.firstOrNull()
                        if (firstMissing != null) {
                            onEvent(ExamsEvent.OpenAddExamForCourse(firstMissing.id))
                        } else {
                            onEvent(ExamsEvent.OpenAddExam)
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("exam_registration_add_button"),
                    shape = TermChinDesign.ControlShape
                ) {
                    Text(
                        text = "ثبت تاریخ امتحانات",
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TextButton(
                    onClick = { onEvent(ExamsEvent.DismissRegistrationReminder(stage)) },
                    modifier = Modifier.testTag("exam_registration_later_button")
                ) {
                    Text("بعداً", color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
        }
    }
}

@Composable
private fun EmptyExamsCard(onEvent: (ExamsEvent) -> Unit) {
    AuroraCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("exams_empty_state"),
        shape = TermChinDesign.CardShape,
        tone = AuroraTone.Glass,
        contentPadding = PaddingValues(24.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.EventBusy,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(48.dp)
            )
            Text(
                text = "هنوز امتحانی ثبت نکرده‌ای",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = "تاریخ امتحاناتت را اضافه کن تا زمان باقی‌مانده و یادآوری‌های آن‌ها را ببینی.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(2.dp))
            Button(
                onClick = { onEvent(ExamsEvent.OpenAddExam) },
                shape = TermChinDesign.ControlShape,
                modifier = Modifier.testTag("exams_add_first_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(TermChinDesign.IconSm))
                Spacer(modifier = Modifier.width(6.dp))
                Text("افزودن اولین امتحان", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun NoUpcomingCard(onEvent: (ExamsEvent) -> Unit) {
    AuroraCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("exams_no_upcoming"),
        shape = TermChinDesign.CardShape,
        tone = AuroraTone.Quiet,
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "امتحان پیش‌رویی نداری",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "همهٔ امتحان‌های ثبت‌شده گذشته‌اند. می‌توانی امتحان جدیدی اضافه کنی یا تاریخچه را پایین‌تر ببینی.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(
                onClick = { onEvent(ExamsEvent.OpenAddExam) },
                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
            ) {
                Text("افزودن امتحان جدید")
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Hero / cards / list
// ---------------------------------------------------------------------------

@Composable
private fun NearestExamHero(
    item: ExamWithCourse,
    state: ExamsUiState,
    onClick: () -> Unit
) {
    val exam = item.exam
    val time = ExamCenterEngine.formatTimeFa(exam.examTime)
    val days = ExamCenterEngine.daysUntil(exam, state.todayEpochDay)
    val countdown = ExamCenterEngine.countdownLabel(exam, state.todayEpochDay)
    val reminderText = reminderStatusText(state, exam)

    AuroraCard(
        modifier = Modifier
            .fillMaxWidth()
            .clip(TermChinDesign.HeroShape)
            .clickable(onClick = onClick)
            .testTag("exam_nearest_card"),
        shape = TermChinDesign.HeroShape,
        tone = AuroraTone.Prism,
        contentPadding = PaddingValues(18.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "نزدیک‌ترین امتحان",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White.copy(alpha = 0.82f)
                )
                AuroraSurface(
                    shape = TermChinDesign.PillShape,
                    color = Color.White.copy(alpha = 0.16f),
                    contentColor = Color.White,
                    border = null
                ) {
                    Text(
                        text = exam.examType.titleFa,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
            Text(
                text = item.course.name,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CalendarMonth,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(TermChinDesign.IconSm)
                )
                Text(
                    text = ExamCenterEngine.formatDateFa(exam.examDateEpochDay),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.95f)
                )
            }
            if (time.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(TermChinDesign.IconSm)
                    )
                    Text(
                        text = "ساعت $time",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.95f)
                    )
                }
            }
            if (exam.location.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(TermChinDesign.IconSm)
                    )
                    Text(
                        text = exam.location,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.95f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = countdown,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = Color.White
                    )
                    if (days >= 0L && exam.examTime.isNotBlank()) {
                        Text(
                            text = "به وقت محلی همین دستگاه",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.7f)
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Notifications,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = reminderText,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ViewModeToggle(
    state: ExamsUiState,
    onEvent: (ExamsEvent) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("exams_view_toggle"),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val calendarSelected = state.viewMode != EXAM_VIEW_MODE_LIST
        FilterChip(
            selected = calendarSelected,
            onClick = { onEvent(ExamsEvent.SelectViewMode(EXAM_VIEW_MODE_CALENDAR)) },
            label = { Text("نمای تقویم", fontWeight = if (calendarSelected) FontWeight.Bold else FontWeight.Normal) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.CalendarMonth,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            },
            modifier = Modifier
                .weight(1f)
                .testTag("exam_view_calendar_chip"),
            shape = TermChinDesign.PillShape,
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                labelColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
        )
        FilterChip(
            selected = !calendarSelected,
            onClick = { onEvent(ExamsEvent.SelectViewMode(EXAM_VIEW_MODE_LIST)) },
            label = { Text("نمای فهرست", fontWeight = if (!calendarSelected) FontWeight.Bold else FontWeight.Normal) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Event,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            },
            modifier = Modifier
                .weight(1f)
                .testTag("exam_view_list_chip"),
            shape = TermChinDesign.PillShape,
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                labelColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
        )
    }
}

@Composable
private fun SectionTitle(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(top = 2.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(TermChinDesign.IconMd)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun ExamCompactCard(
    item: ExamWithCourse,
    state: ExamsUiState,
    isPast: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val exam = item.exam
    val time = ExamCenterEngine.formatTimeFa(exam.examTime)
    val dateText = ExamCenterEngine.formatDateFa(exam.examDateEpochDay)
    val countdown = ExamCenterEngine.countdownLabel(exam, state.todayEpochDay)
    val reminderText = reminderStatusText(state, exam)

    AuroraCard(
        modifier = modifier
            .fillMaxWidth()
            .clip(TermChinDesign.CardShape)
            .clickable(onClick = onClick),
        shape = TermChinDesign.CardShape,
        tone = AuroraTone.Glass,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = item.course.name,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = exam.examType.titleFa,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                AuroraSurface(
                    shape = TermChinDesign.PillShape,
                    color = if (isPast) {
                        MaterialTheme.colorScheme.surfaceVariant
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    contentColor = if (isPast) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    },
                    border = null
                ) {
                    Text(
                        text = if (isPast) "گذشته" else countdown,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(32.dp)
                        .testTag("exam_card_delete_${exam.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "حذف امتحان",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(TermChinDesign.IconSm)
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CalendarMonth,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = if (time.isNotBlank()) "$dateText • ساعت $time" else dateText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (exam.location.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = exam.location,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (!isPast) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Notifications,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = reminderText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun reminderStatusText(state: ExamsUiState, exam: Exam): String {
    if (!state.preferences.notificationsEnabled) return "اعلان‌ها خاموش"
    val intervals = ExamCenterEngine.effectiveReminderIntervals(state.preferences, exam)
    if (intervals.isEmpty()) return "یادآوری خاموش"
    val fa = intervals.sortedDescending().joinToString("، ") {
        "${JalaliDate.toFaDigits(it)} روز قبل"
    }
    return "یادآوری: $fa"
}

// ---------------------------------------------------------------------------
// Calendar
// ---------------------------------------------------------------------------

@Composable
private fun ExamCalendarCard(
    state: ExamsUiState,
    onEvent: (ExamsEvent) -> Unit
) {
    val year = state.calendarYear
    val month = state.calendarMonth
    val cells = ExamCenterEngine.monthDayEpochDays(year, month)
    val selected = state.selectedDateEpochDay
    val weekdayLabels = listOf("ش", "ی", "د", "س", "چ", "پ", "ج")

    AuroraCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("exams_calendar_card"),
        shape = TermChinDesign.CardShape,
        tone = AuroraTone.Glass,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = { onEvent(ExamsEvent.PreviousMonth) },
                    modifier = Modifier.testTag("exam_calendar_prev")
                ) {
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = "ماه قبل",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = "${JalaliDate.monthNameFa(month)} ${JalaliDate.toFaDigits(year)}",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = { onEvent(ExamsEvent.GoToToday) },
                        modifier = Modifier.testTag("exam_calendar_today")
                    ) {
                        Text("امروز", fontSize = 12.sp)
                    }
                    IconButton(
                        onClick = { onEvent(ExamsEvent.NextMonth) },
                        modifier = Modifier.testTag("exam_calendar_next")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ChevronLeft,
                            contentDescription = "ماه بعد",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                weekdayLabels.forEach { label ->
                    Text(
                        text = label,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            cells.chunked(7).forEach { week ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    week.forEach { epochDay ->
                        if (epochDay == null) {
                            Spacer(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                            )
                        } else {
                            val dayExams = state.examsOnDay(epochDay)
                            CalendarDayCell(
                                epochDay = epochDay,
                                exams = dayExams,
                                isToday = epochDay == state.todayEpochDay,
                                isSelected = epochDay == selected,
                                onClick = { onEvent(ExamsEvent.SelectDate(epochDay)) },
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .testTag("exam_day_$epochDay")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarDayCell(
    epochDay: Long,
    exams: List<ExamWithCourse>,
    isToday: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val ymd = JalaliDate.fromEpochDay(epochDay)
    val dayNumber = ymd?.let { JalaliDate.toFaDigits(it.day) } ?: ""
    val background = if (isSelected) scheme.primaryContainer else Color.Transparent
    val contentColor = if (isSelected) scheme.onPrimaryContainer else scheme.onSurface
    val borderModifier = when {
        isToday && isSelected -> Modifier.border(1.5.dp, scheme.primary, TermChinDesign.ChipShape)
        isToday -> Modifier.border(1.5.dp, scheme.primary, TermChinDesign.ChipShape)
        exams.isNotEmpty() -> Modifier.border(1.dp, scheme.primary.copy(alpha = 0.25f), TermChinDesign.ChipShape)
        else -> Modifier
    }
    val dotColors = listOf(scheme.primary, scheme.tertiary, scheme.secondary)

    Column(
        modifier = modifier
            .clip(TermChinDesign.ChipShape)
            .background(background)
            .then(borderModifier)
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = dayNumber,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Normal),
            color = if (isToday && !isSelected) scheme.primary else contentColor
        )
        Spacer(modifier = Modifier.height(2.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.height(7.dp)
        ) {
            if (exams.isNotEmpty()) {
                exams.take(3).forEachIndexed { index, _ ->
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(dotColors[index % dotColors.size])
                    )
                }
                if (exams.size > 3) {
                    Text(
                        text = "+",
                        fontSize = 8.sp,
                        color = scheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectedDaySection(
    state: ExamsUiState,
    onEvent: (ExamsEvent) -> Unit
) {
    val selected = state.selectedDateEpochDay
    val dayExams = state.selectedDayExams

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (selected == null) {
            AuroraCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("exam_selected_day_hint"),
                shape = TermChinDesign.CardShape,
                tone = AuroraTone.Quiet,
                contentPadding = PaddingValues(14.dp)
            ) {
                Text(
                    text = "برای دیدن امتحان‌های هر روز، روی آن روز در تقویم بزن.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            SectionTitle(
                title = "امتحان‌های ${ExamCenterEngine.formatDateFa(selected)}",
                icon = Icons.Default.CalendarMonth
            )
            if (dayExams.isEmpty()) {
                AuroraCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("exam_selected_day_empty"),
                    shape = TermChinDesign.CardShape,
                    tone = AuroraTone.Quiet,
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "در این روز امتحانی ثبت نشده است.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(
                            onClick = { onEvent(ExamsEvent.OpenAddExam) },
                            contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("exam_selected_day_add_button")
                        ) {
                            Text("افزودن امتحان")
                        }
                    }
                }
            } else {
                dayExams.forEach { item ->
                    val past = item.exam.examDateEpochDay < state.todayEpochDay
                    ExamCompactCard(
                        item = item,
                        state = state,
                        isPast = past,
                        modifier = Modifier.testTag("exam_selected_day_card_${item.exam.id}"),
                        onClick = { onEvent(ExamsEvent.OpenExamDetails(item.exam.id)) },
                        onDelete = { onEvent(ExamsEvent.RequestDeleteExam(item.exam.id)) }
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Add / edit form
// ---------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExamFormDialog(
    state: ExamsUiState,
    form: ExamFormState,
    onEvent: (ExamsEvent) -> Unit
) {
    var courseMenuExpanded by remember { mutableStateOf(false) }
    val activeCourses = state.activeCourses
    val editingCourse = form.examId?.let { id ->
        state.exams.firstOrNull { it.exam.id == id }?.course
    }
    val choices = remember(activeCourses, editingCourse) {
        if (editingCourse != null && activeCourses.none { it.id == editingCourse.id }) {
            activeCourses + editingCourse
        } else {
            activeCourses
        }
    }
    val selectedCourse = choices.firstOrNull { it.id == form.courseId }
        ?: activeCourses.firstOrNull { it.id == form.courseId }

    val todayText = remember(state.todayEpochDay) {
        JalaliDate.fromEpochDay(state.todayEpochDay)?.let {
            JalaliDate.toFaDigits(JalaliDate.format(it.year, it.month, it.day))
        }.orEmpty()
    }
    val tomorrowText = remember(state.todayEpochDay) {
        JalaliDate.fromEpochDay(state.todayEpochDay + 1L)?.let {
            JalaliDate.toFaDigits(JalaliDate.format(it.year, it.month, it.day))
        }.orEmpty()
    }

    AlertDialog(
        modifier = Modifier.testTag("exam_form_dialog"),
        onDismissRequest = { onEvent(ExamsEvent.CloseExamForm) },
        title = {
            Text(
                text = if (form.isEdit) "ویرایش امتحان" else "افزودن امتحان",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "درس امتحان",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { courseMenuExpanded = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("exam_form_course_button"),
                        shape = TermChinDesign.ControlShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = selectedCourse?.let { "${it.name} (${it.code})" }
                                ?: if (choices.isEmpty()) "هیچ درسی ثبت نشده است" else "انتخاب درس",
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Start
                        )
                        Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                    }
                    DropdownMenu(
                        expanded = courseMenuExpanded,
                        onDismissRequest = { courseMenuExpanded = false }
                    ) {
                        choices.forEach { course ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (course.code.isBlank()) course.name
                                        else "${course.name} — ${course.code}",
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                onClick = {
                                    courseMenuExpanded = false
                                    onEvent(ExamsEvent.UpdateFormCourse(course.id))
                                }
                            )
                        }
                    }
                }
                form.courseError?.let { error ->
                    Text(
                        text = error,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("exam_form_course_error")
                    )
                }

                Text(
                    text = "نوع امتحان",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExamType.values().forEach { type ->
                        val selected = form.examType == type
                        FilterChip(
                            selected = selected,
                            onClick = { onEvent(ExamsEvent.UpdateFormType(type)) },
                            label = { Text(type.titleFa, fontSize = 12.sp) },
                            modifier = Modifier.testTag("exam_form_type_${type.name}"),
                            shape = TermChinDesign.PillShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                }

                OutlinedTextField(
                    value = form.examDate,
                    onValueChange = { onEvent(ExamsEvent.UpdateFormDate(it)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("exam_form_date_field"),
                    label = { Text("تاریخ امتحان (شمسی)") },
                    placeholder = { Text("۱۴۰۴/۰۷/۰۵") },
                    singleLine = true,
                    isError = form.dateError != null,
                    supportingText = form.dateError?.let { error ->
                        { Text(error, color = MaterialTheme.colorScheme.error) }
                    },
                    shape = TermChinDesign.ControlShape,
                    colors = examFieldColors()
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = form.examDate.trim() == todayText,
                        onClick = { onEvent(ExamsEvent.UpdateFormDate(todayText)) },
                        label = { Text("امروز", fontSize = 12.sp) },
                        shape = TermChinDesign.PillShape,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                    FilterChip(
                        selected = form.examDate.trim() == tomorrowText,
                        onClick = { onEvent(ExamsEvent.UpdateFormDate(tomorrowText)) },
                        label = { Text("فردا", fontSize = 12.sp) },
                        shape = TermChinDesign.PillShape,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }

                OutlinedTextField(
                    value = form.examTime,
                    onValueChange = { onEvent(ExamsEvent.UpdateFormTime(it)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("exam_form_time_field"),
                    label = { Text("ساعت امتحان (اختیاری)") },
                    placeholder = { Text("۰۹:۳۰") },
                    singleLine = true,
                    isError = form.timeError != null,
                    supportingText = form.timeError?.let { error ->
                        { Text(error, color = MaterialTheme.colorScheme.error) }
                    },
                    shape = TermChinDesign.ControlShape,
                    colors = examFieldColors()
                )

                OutlinedTextField(
                    value = form.location,
                    onValueChange = { onEvent(ExamsEvent.UpdateFormLocation(it)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("exam_form_location_field"),
                    label = { Text("مکان امتحان (اختیاری)") },
                    singleLine = true,
                    shape = TermChinDesign.ControlShape,
                    colors = examFieldColors()
                )

                OutlinedTextField(
                    value = form.notes,
                    onValueChange = { onEvent(ExamsEvent.UpdateFormNotes(it)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("exam_form_notes_field"),
                    label = { Text("یادداشت (اختیاری)") },
                    minLines = 2,
                    maxLines = 4,
                    shape = TermChinDesign.ControlShape,
                    colors = examFieldColors()
                )

                Text(
                    text = "یادآوری‌های این امتحان",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                ExamCenterEngine.REMINDER_INTERVALS.forEach { days ->
                    val globalEnabled = ExamCenterEngine.globalReminderEnabled(state.preferences, days)
                    val subtitle = if (!state.preferences.notificationsEnabled) {
                        "اعلان‌ها خاموش است"
                    } else if (!globalEnabled) {
                        "در تنظیمات سراسری خاموش است"
                    } else {
                        null
                    }
                    ReminderSwitchRow(
                        title = "یادآوری ${JalaliDate.toFaDigits(days)} روز قبل",
                        subtitle = subtitle,
                        checked = form.reminderEnabled(days),
                        onCheckedChange = { onEvent(ExamsEvent.ToggleFormReminder(days)) },
                        testTag = "exam_form_reminder_$days"
                    )
                }

                form.generalError?.let { error ->
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("exam_form_error")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onEvent(ExamsEvent.SubmitExamForm) },
                enabled = !form.isSaving,
                shape = TermChinDesign.ControlShape,
                modifier = Modifier.testTag("exam_form_submit")
            ) {
                if (form.isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(if (form.isEdit) "ذخیره تغییرات" else "ثبت امتحان", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = { onEvent(ExamsEvent.CloseExamForm) },
                enabled = !form.isSaving,
                modifier = Modifier.testTag("exam_form_cancel")
            ) {
                Text("انصراف")
            }
        }
    )
}

@Composable
private fun examFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surface,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
    focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
    unfocusedBorderColor = Color.Transparent,
    focusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
    cursorColor = MaterialTheme.colorScheme.primary
)

@Composable
private fun ReminderSwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.primary,
                checkedTrackColor = MaterialTheme.colorScheme.primaryContainer
            )
        )
    }
}

// ---------------------------------------------------------------------------
// Details / delete dialogs
// ---------------------------------------------------------------------------

@Composable
private fun ExamDetailsDialog(
    item: ExamWithCourse,
    state: ExamsUiState,
    onEvent: (ExamsEvent) -> Unit
) {
    val exam = item.exam
    val time = ExamCenterEngine.formatTimeFa(exam.examTime)
    val countdown = ExamCenterEngine.countdownLabel(exam, state.todayEpochDay)
    val isPast = exam.examDateEpochDay < state.todayEpochDay
    val anyReminderOn = exam.remind7Days || exam.remind3Days || exam.remind1Day

    AlertDialog(
        modifier = Modifier.testTag("exam_details_dialog"),
        onDismissRequest = { onEvent(ExamsEvent.CloseExamDetails) },
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.course.name,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.course.code.isNotBlank()) {
                    Text(
                        text = "کد درس: ${JalaliDate.toFaDigits(item.course.code)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AuroraSurface(
                        shape = TermChinDesign.PillShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        border = null
                    ) {
                        Text(
                            text = exam.examType.titleFa,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                    AuroraSurface(
                        shape = TermChinDesign.PillShape,
                        color = if (isPast) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = if (isPast) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSecondaryContainer,
                        border = null
                    ) {
                        Text(
                            text = if (isPast) "گذشته" else countdown,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                DetailRow(
                    icon = Icons.Default.CalendarMonth,
                    label = "تاریخ",
                    value = ExamCenterEngine.formatDateFa(exam.examDateEpochDay)
                )
                if (time.isNotBlank()) {
                    DetailRow(
                        icon = Icons.Default.Schedule,
                        label = "ساعت",
                        value = time
                    )
                }
                if (exam.location.isNotBlank()) {
                    DetailRow(
                        icon = Icons.Default.LocationOn,
                        label = "مکان",
                        value = exam.location
                    )
                }
                if (!isPast) {
                    DetailRow(
                        icon = Icons.Default.Event,
                        label = "زمان باقی‌مانده",
                        value = countdown
                    )
                }
                if (exam.notes.isNotBlank()) {
                    DetailRow(
                        icon = Icons.Default.Event,
                        label = "یادداشت",
                        value = exam.notes
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                Text(
                    text = "یادآوری‌های این امتحان",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!isPast) {
                    ExamCenterEngine.REMINDER_INTERVALS.forEach { days ->
                        val globalEnabled = ExamCenterEngine.globalReminderEnabled(state.preferences, days)
                        val subtitle = when {
                            !state.preferences.notificationsEnabled -> "اعلان‌ها خاموش است"
                            !globalEnabled -> "در تنظیمات سراسری خاموش است"
                            else -> null
                        }
                        ReminderSwitchRow(
                            title = "${JalaliDate.toFaDigits(days)} روز قبل",
                            subtitle = subtitle,
                            checked = exam.reminderEnabled(days),
                            onCheckedChange = { enabled ->
                                onEvent(ExamsEvent.SetExamReminder(exam.id, days, enabled))
                            },
                            testTag = "exam_details_reminder_${days}"
                        )
                    }
                    TextButton(
                        onClick = { onEvent(ExamsEvent.DisableAllExamReminders(exam.id)) },
                        enabled = anyReminderOn,
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("exam_details_disable_all")
                    ) {
                        Text("غیرفعال‌سازی همهٔ یادآوری‌های این امتحان")
                    }
                } else {
                    Text(
                        text = "این امتحان برگزار شده است؛ یادآوری زمان‌بندی‌شده‌ای برای آن ارسال نمی‌شود.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = {
                        onEvent(ExamsEvent.CloseExamDetails)
                        onEvent(ExamsEvent.OpenReminderSettings)
                    },
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("exam_details_manage_reminders")
                ) {
                    Text("تنظیمات سراسری یادآوری‌ها")
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = { onEvent(ExamsEvent.OpenEditExam(exam.id)) },
                    modifier = Modifier.testTag("exam_details_edit")
                ) {
                    Text("ویرایش")
                }
                TextButton(
                    onClick = { onEvent(ExamsEvent.RequestDeleteExam(exam.id)) },
                    modifier = Modifier.testTag("exam_details_delete")
                ) {
                    Text("حذف", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = { onEvent(ExamsEvent.CloseExamDetails) },
                modifier = Modifier.testTag("exam_details_close")
            ) {
                Text("بستن")
            }
        }
    )
}

@Composable
private fun DetailRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String
) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(top = 1.dp)
                .size(16.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun DeleteExamDialog(
    item: ExamWithCourse,
    onEvent: (ExamsEvent) -> Unit
) {
    AlertDialog(
        modifier = Modifier.testTag("exam_delete_dialog"),
        onDismissRequest = { onEvent(ExamsEvent.CancelDeleteExam) },
        title = {
            Text("حذف امتحان", fontWeight = FontWeight.Bold)
        },
        text = {
            Text(
                text = "آیا از حذف امتحان «${item.course.name}» (${item.exam.examType.titleFa} — ${ExamCenterEngine.formatDateFa(item.exam.examDateEpochDay, includeWeekday = false)}) مطمئن هستی؟ یادآوری‌های زمان‌بندی‌شدهٔ این امتحان هم لغو می‌شوند.",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(
                onClick = { onEvent(ExamsEvent.ConfirmDeleteExam) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                shape = TermChinDesign.ControlShape,
                modifier = Modifier.testTag("exam_delete_confirm")
            ) {
                Text("حذف", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = { onEvent(ExamsEvent.CancelDeleteExam) },
                modifier = Modifier.testTag("exam_delete_cancel")
            ) {
                Text("انصراف")
            }
        }
    )
}

// ---------------------------------------------------------------------------
// Global reminder settings dialog
// ---------------------------------------------------------------------------

@Composable
private fun ExamReminderSettingsDialog(
    state: ExamsUiState,
    onEvent: (ExamsEvent) -> Unit
) {
    val context = LocalContext.current
    val preferences = state.preferences
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onEvent(ExamsEvent.SetNotificationsEnabled(true))
    }
    val onToggleNotifications: (Boolean) -> Unit = { enabled ->
        if (!enabled) {
            onEvent(ExamsEvent.SetNotificationsEnabled(false))
        } else {
            val needsRuntimePermission =
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) != PackageManager.PERMISSION_GRANTED
            if (needsRuntimePermission) {
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                onEvent(ExamsEvent.SetNotificationsEnabled(true))
            }
        }
    }
    val permissionMissing = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        !ReminderNotifications.hasNotificationPermission(context)
    val progress = state.semesterProgress
    val timeMinutes = preferences.examReminderTimeMinutes.coerceIn(0, 23 * 60 + 59)
    val timeFa = JalaliDate.toFaDigits(
        "%02d:%02d".format(timeMinutes / 60, timeMinutes % 60)
    )
    val firstThreshold = ExamCenterEngine.firstRegistrationThreshold(preferences)
    val followUpThreshold = ExamCenterEngine.followUpRegistrationThreshold(preferences)

    AlertDialog(
        modifier = Modifier.testTag("exam_reminder_settings_dialog"),
        onDismissRequest = { onEvent(ExamsEvent.CloseReminderSettings) },
        title = {
            Text("تنظیمات یادآوری امتحان‌ها", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ReminderSwitchRow(
                    title = "اعلان‌ها و یادآوری‌های امتحان",
                    subtitle = "یادآوری‌ها فقط به‌صورت محلی روی همین دستگاه و بدون اینترنت زمان‌بندی می‌شوند.",
                    checked = preferences.notificationsEnabled,
                    onCheckedChange = onToggleNotifications,
                    testTag = "exam_settings_notifications_switch"
                )
                if (preferences.notificationsEnabled && permissionMissing) {
                    Text(
                        text = "اجازهٔ نمایش اعلان‌ها برای ترم‌چین در تنظیمات سیستم فعال نیست؛ تا فعال نشود یادآوری‌ها نمایش داده نمی‌شوند. تاریخ‌ها و شمارش معکوس امتحان‌ها همچنان کار می‌کنند.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("exam_settings_permission_warning")
                    )
                }
                if (!preferences.notificationsEnabled) {
                    Text(
                        text = "اعلان‌ها خاموش است؛ تاریخ‌ها، تقویم و شمارش معکوس کار می‌کنند ولی هیچ یادآوری‌ای زمان‌بندی یا ارسال نمی‌شود.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                Text(
                    text = "پیش‌فرض‌های سراسری",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                ReminderSwitchRow(
                    title = "یادآوری ۷ روز قبل",
                    subtitle = "«۷ روز تا امتحان … باقی مانده است.»",
                    checked = preferences.examReminder7DaysEnabled,
                    onCheckedChange = { onEvent(ExamsEvent.SetExamReminder7Days(it)) },
                    testTag = "exam_settings_reminder_7"
                )
                ReminderSwitchRow(
                    title = "یادآوری ۳ روز قبل",
                    subtitle = "«فقط ۳ روز تا امتحان … فرصت داری.»",
                    checked = preferences.examReminder3DaysEnabled,
                    onCheckedChange = { onEvent(ExamsEvent.SetExamReminder3Days(it)) },
                    testTag = "exam_settings_reminder_3"
                )
                ReminderSwitchRow(
                    title = "یادآوری ۱ روز قبل",
                    subtitle = "«یادآوری: امتحان … فرداست.»",
                    checked = preferences.examReminder1DayEnabled,
                    onCheckedChange = { onEvent(ExamsEvent.SetExamReminder1Day(it)) },
                    testTag = "exam_settings_reminder_1"
                )
                Text(
                    text = "یادآوری‌ها ساعت $timeFa به وقت محلی همین دستگاه بررسی می‌شوند. این کلیدها پیش‌فرض همهٔ امتحان‌ها هستند؛ در جزئیات هر امتحان می‌توانی یادآوری‌های همان امتحان را جداگانه روشن یا خاموش کنی.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                ReminderSwitchRow(
                    title = "یادآوری ثبت تاریخ امتحانات در پایان ترم",
                    subtitle = "وقتی پیشرفت ترم از ${JalaliDate.toFaDigits(firstThreshold)}٪ بگذرد و درسی بدون تاریخ امتحان باشد، یادآوری می‌شود؛ حداکثر یک یادآوری دیگر در ${JalaliDate.toFaDigits(followUpThreshold)}٪.",
                    checked = preferences.examRegistrationReminderEnabled,
                    onCheckedChange = { onEvent(ExamsEvent.SetExamRegistrationReminderEnabled(it)) },
                    testTag = "exam_settings_registration_switch"
                )
                if (state.semesterDatesInvalid) {
                    Text(
                        text = "تاریخ شروع ترم تنظیم نشده است؛ تا تنظیم آن، پیشرفت ترم محاسبه نمی‌شود و یادآوری ثبت تاریخ امتحانات نمایش داده نمی‌شود.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("exam_settings_semester_missing")
                    )
                } else {
                    val statusText = when (progress.status) {
                        ExamSemesterStatus.BEFORE_START -> "پیش از شروع ترم"
                        ExamSemesterStatus.ENDED -> "ترم به پایان رسیده است"
                        else -> "پیشرفت فعلی ترم: ${JalaliDate.toFaDigits(progress.percent)}٪"
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onEvent(ExamsEvent.CloseReminderSettings) },
                modifier = Modifier.testTag("exam_settings_close")
            ) {
                Text("بستن")
            }
        }
    )
}
