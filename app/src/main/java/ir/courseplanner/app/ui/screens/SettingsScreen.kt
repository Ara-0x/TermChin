package ir.courseplanner.app.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewWeek
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.courseplanner.app.BuildConfig
import ir.courseplanner.app.data.importer.CourseImporter
import ir.courseplanner.app.data.importer.ImportItem
import ir.courseplanner.app.data.importer.ImportSectionItem
import ir.courseplanner.app.data.importer.PortalFileReader
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.preferences.AppColorTheme
import ir.courseplanner.app.data.preferences.REMINDER_LEAD_OPTIONS_MINUTES
import ir.courseplanner.app.data.preferences.ThemeMode
import ir.courseplanner.app.data.preferences.TimetableDensity
import ir.courseplanner.app.data.preferences.UserPreferences
import ir.courseplanner.app.engine.OptimizationPreference
import ir.courseplanner.app.engine.ScheduleEngine
import ir.courseplanner.app.notifications.ReminderNotifications
import ir.courseplanner.app.ui.CoursePlannerViewModel
import ir.courseplanner.app.ui.components.AdvancedDeleteDialog
import ir.courseplanner.app.ui.components.PageHeader
import ir.courseplanner.app.ui.presentation.settings.SettingsEvent
import ir.courseplanner.app.ui.presentation.settings.SettingsUiState
import ir.courseplanner.app.ui.theme.AuroraCard
import ir.courseplanner.app.ui.theme.AuroraIconBadge
import ir.courseplanner.app.ui.theme.AuroraOnPrism
import ir.courseplanner.app.ui.theme.AuroraSurface
import ir.courseplanner.app.ui.theme.AuroraTone
import ir.courseplanner.app.ui.theme.TermChinDesign
import ir.courseplanner.app.ui.theme.isDarkTheme
import ir.courseplanner.app.ui.theme.lumenCanvas
import ir.courseplanner.app.ui.theme.paletteOf
import ir.courseplanner.app.util.JalaliDate
import ir.courseplanner.app.util.TimetableExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_IMPORT_CHARS = 15_000_000
private const val SETTINGS_REPO_URL = "https://github.com/Ara-0x/TermChin"
private const val SETTINGS_RELEASES_URL = "https://github.com/Ara-0x/TermChin/releases"
private const val SETTINGS_ISSUES_URL = "https://github.com/Ara-0x/TermChin/issues"
private const val SETTINGS_LICENSE_URL = "https://github.com/Ara-0x/TermChin/blob/main/LICENSE"

/**
 * The eight control-center destinations, in the order a student thinks about
 * them: identity → look & feel → academic rules → schedule → notifications →
 * privacy → data → about. Every destination maps to real preferences or real
 * local data actions; there are no decorative settings.
 */
private enum class SettingsCategory(
    val id: String,
    val titleFa: String,
    val subtitleFa: String,
    val icon: ImageVector,
    val keywords: List<String>
) {
    ACCOUNT(
        id = "account",
        titleFa = "حساب کاربری",
        subtitleFa = "نام، رشته، نیم‌سال و هدف واحد",
        icon = Icons.Default.Person,
        keywords = listOf("حساب", "کاربری", "پروفایل", "نام", "رشته", "نیم سال", "ترم", "هدف", "واحد", "دانشجو", "profile", "account", "credit")
    ),
    APPEARANCE(
        id = "appearance",
        titleFa = "ظاهر و شخصی‌سازی",
        subtitleFa = "حالت نمایش و پالت رنگی",
        icon = Icons.Default.Palette,
        keywords = listOf("ظاهر", "شخصی سازی", "تم", "پالت", "رنگ", "حالت", "نمایش", "روشن", "تاریک", "خودکار", "theme", "palette", "appearance", "color")
    ),
    ACADEMIC(
        id = "academic",
        titleFa = "تنظیمات آموزشی",
        subtitleFa = "طول ترم، شروع ترم و حد غیبت",
        icon = Icons.Default.School,
        keywords = listOf("تنظیمات", "آموزشی", "ترم", "طول", "هفته", "شروع", "پایان", "تاریخ", "حد", "غیبت", "حضور", "semester", "weeks", "academic", "attendance")
    ),
    SCHEDULE(
        id = "schedule",
        titleFa = "برنامه و یادآوری‌ها",
        subtitleFa = "جدول هفتگی، اولویت انتخاب واحد و زمان یادآوری",
        icon = Icons.Default.Tune,
        keywords = listOf("برنامه", "یادآوری", "هفتگی", "جدول", "پنج شنبه", "تراکم", "انتخاب واحد", "اولویت", "برنامه ساز", "زمان", "schedule", "timetable", "optimization", "reminder")
    ),
    NOTIFICATIONS(
        id = "notifications",
        titleFa = "اعلان‌ها",
        subtitleFa = "یادآوری کلاس و امتحان، مجوز و ویجت‌ها",
        icon = Icons.Default.Notifications,
        keywords = listOf("اعلان", "یادآوری", "کلاس", "امتحان", "ویجت", "زمان", "دقیقه", "مجوز", "notifications", "widget", "lead")
    ),
    PRIVACY(
        id = "privacy",
        titleFa = "حریم خصوصی و امنیت",
        subtitleFa = "داده‌های محلی، پشتیبان‌گیری و اقدامات حساس",
        icon = Icons.Default.Lock,
        keywords = listOf("حریم", "خصوصی", "امنیت", "داده", "محلی", "آفلاین", "رمز", "عبور", "حساب", "آنلاین", "پشتیبان", "سیستم", "بازگردانی", "پیش فرض", "privacy", "security", "local", "backup", "reset")
    ),
    DATA(
        id = "data",
        titleFa = "مدیریت داده‌ها",
        subtitleFa = "ورود، خروجی، پشتیبان ZIP و پاک‌سازی",
        icon = Icons.Default.CloudDownload,
        keywords = listOf("مدیریت", "داده", "ورود", "خروجی", "پشتیبان", "zip", "بازیابی", "json", "csv", "پرتال", "html", "اشتراک", "پاک سازی", "حذف", "data", "import", "export", "backup", "restore", "cleanup", "delete")
    ),
    ABOUT(
        id = "about",
        titleFa = "درباره ترم‌چین",
        subtitleFa = "نسخه، سازنده، مجوز و پیوندها",
        icon = Icons.Default.Info,
        keywords = listOf("درباره", "ترم چین", "نسخه", "بیلد", "سازنده", "مجوز", "لایسنس", "پشتیبانی", "گیت هاب", "github", "about", "version", "license", "support")
    );

    val searchBlob: String
        get() = "$titleFa $subtitleFa ${keywords.joinToString(" ")}"

    companion object {
        fun fromId(id: String?): SettingsCategory =
            values().firstOrNull { it.id == id } ?: ACCOUNT
    }
}

/** Events that persist a preference and therefore deserve the «ذخیره شد» badge. */
private fun SettingsEvent.isPreferenceWrite(): Boolean = when (this) {
    is SettingsEvent.SetThemeMode,
    is SettingsEvent.SetColorTheme,
    is SettingsEvent.SetShowThursday,
    is SettingsEvent.SetTimetableDensity,
    is SettingsEvent.SetSemesterStartEpochDay,
    is SettingsEvent.SetFirstWeekIsOdd,
    is SettingsEvent.SetSemesterWeeks,
    is SettingsEvent.SetOptimizationPreference,
    is SettingsEvent.SetAbsenceLimit,
    is SettingsEvent.SetNotificationsEnabled,
    is SettingsEvent.SetReminderLeadMinutes,
    is SettingsEvent.SetExamReminder7Days,
    is SettingsEvent.SetExamReminder3Days,
    is SettingsEvent.SetExamReminder1Day,
    is SettingsEvent.SetExamRegistrationReminderEnabled,
    is SettingsEvent.SetStudentProfile,
    is SettingsEvent.SetCreditTarget,
    SettingsEvent.ResetPreferences -> true
    else -> false
}

private fun String.searchKey(): String = lowercase()
    .replace('ي', 'ی')
    .replace('ك', 'ک')
    .replace('أ', 'ا')
    .replace('إ', 'ا')
    .replace('آ', 'ا')
    .replace('ة', 'ه')
    .replace("\u200c", "")
    .replace(" ", "")

/**
 * Reads user-selected text without letting a huge file block the app.
 *
 * Throws when the content could not be opened at all: an unreadable file must
 * NOT come back as an empty string, otherwise the import would claim "the file
 * is empty" instead of "the file could not be read".
 */
private fun readImportText(context: Context, uri: Uri): String {
    val stream = context.contentResolver.openInputStream(uri)
        ?: throw java.io.IOException("input stream unavailable for $uri")
    return stream.bufferedReader(Charsets.UTF_8).use { reader ->
        val builder = StringBuilder()
        val buffer = CharArray(8192)
        var total = 0
        while (true) {
            val read = reader.read(buffer)
            if (read < 0) break
            total += read
            require(total <= MAX_IMPORT_CHARS) { "فایل انتخاب‌شده بزرگ‌تر از حد مجاز است." }
            builder.append(buffer, 0, read)
        }
        builder.toString()
    }
}

/** Converts Persian/Arabic digits typed in a numeric field to ASCII digits. */
internal fun String.normalizeDigitsForNumber(): String = map { char ->
    when (char) {
        in '۰'..'۹' -> ('0'.code + (char.code - '۰'.code)).toChar()
        in '٠'..'٩' -> ('0'.code + (char.code - '٠'.code)).toChar()
        else -> char
    }
}.joinToString("")

@Composable
fun SettingsScreen(
    viewModel: CoursePlannerViewModel,
    modifier: Modifier = Modifier,
    // Injectable wall clock for deterministic screenshots and tests; the app
    // always passes the real day, only the capture harness pins it.
    todayEpochDay: Long = JalaliDate.todayEpochDay()
) {
    val state by viewModel.settingsUiState.collectAsStateWithLifecycle()
    SettingsContent(
        state = state,
        onEvent = viewModel::onSettingsEvent,
        modifier = modifier,
        todayEpochDay = todayEpochDay,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsContent(
    state: SettingsUiState,
    onEvent: (SettingsEvent) -> Unit,
    modifier: Modifier = Modifier,
    todayEpochDay: Long = JalaliDate.todayEpochDay()
) {
    val context = LocalContext.current
    val preferences = state.preferences
    val allCoursesWithSections = state.coursesWithSections
    val userMessage = state.userMessage
    val isErrorMessage = state.isErrorMessage
    val pendingBackupRestore = state.pendingBackupRestore
    val optimizationPref = state.optimizationPreference

    var showDeleteAllDialog by remember { mutableStateOf(false) }
    var showImportJsonDialog by remember { mutableStateOf(false) }
    var showImportCsvDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showExportCsvDialog by remember { mutableStateOf(false) }
    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showSemesterStartDialog by remember { mutableStateOf(false) }
    var showSemesterWeeksDialog by remember { mutableStateOf(false) }
    var showResetPreferencesDialog by remember { mutableStateOf(false) }
    var showClearScheduleDialog by remember { mutableStateOf(false) }
    var portalFileName by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    // Category + search state survives configuration changes (rotation/theme).
    var selectedCategoryId by rememberSaveable { mutableStateOf(SettingsCategory.ACCOUNT.id) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val selectedCategory = SettingsCategory.fromId(selectedCategoryId)
    val queryTokens = remember(searchQuery) {
        searchQuery.trim()
            .split(Regex("\\s+"))
            .map { it.searchKey() }
            .filter { it.isNotEmpty() }
    }
    val hasActiveQuery = queryTokens.isNotEmpty()
    val filteredCategories = remember(queryTokens) {
        val all = SettingsCategory.values().toList()
        if (queryTokens.isEmpty()) all
        else all.filter { category ->
            val blob = category.searchBlob.searchKey()
            queryTokens.all { token -> blob.contains(token) }
        }
    }

    LaunchedEffect(hasActiveQuery) {
        if (hasActiveQuery) {
            filteredCategories.firstOrNull()?.let { selectedCategoryId = it.id }
        }
    }

    // Live-save feedback: a preference written through a user control lands in
    // DataStore and briefly shows the same calm «ذخیره شد» badge instead of a
    // toast wall. Changes that are not user-initiated (the initial DataStore
    // load, backup restore, reset from elsewhere) must not flash the badge.
    var lastSeenPreferences by remember { mutableStateOf<UserPreferences?>(null) }
    var savedNoticeVisible by remember { mutableStateOf(false) }
    var awaitingSaveFeedback by remember { mutableStateOf(false) }
    val dispatch: (SettingsEvent) -> Unit = { event ->
        if (event.isPreferenceWrite()) awaitingSaveFeedback = true
        onEvent(event)
    }
    LaunchedEffect(preferences) {
        val previous = lastSeenPreferences
        lastSeenPreferences = preferences
        val userInitiated = awaitingSaveFeedback
        awaitingSaveFeedback = false
        if (previous != null && previous != preferences) {
            if (userInitiated) {
                savedNoticeVisible = true
                delay(1_800)
                savedNoticeVisible = false
            } else {
                savedNoticeVisible = false
            }
        }
    }

    // Portal HTML file picker: the saved "presented courses" page is parsed
    // off-main-thread into the hidden catalog (see PooyaHtmlParser).
    // The four import stages stay distinguishable:
    //   (1) file could not be read → error naming the file,
    //   (2) file read but empty → "save the page again" error,
    //   (3) file read, nothing extracted → parser failure message,
    //   (4) courses imported → success message.
    val portalFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            val displayName = PortalFileReader.displayName(context, uri)
            val bytes = try {
                PortalFileReader.readBytes(context, uri)
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    portalFileName = displayName
                    dispatch(SettingsEvent.ReportImportFileReadFailed(e.toString(), displayName))
                }
                return@launch
            }
            withContext(Dispatchers.Main) {
                portalFileName = displayName
                if (bytes.isEmpty()) {
                    dispatch(SettingsEvent.ReportImportFileEmpty(displayName))
                } else {
                    dispatch(
                        SettingsEvent.ImportPortalBytes(
                            bytes = bytes,
                            displayName = displayName,
                            clearExisting = false,
                        )
                    )
                }
            }
        }
    }

    val jsonFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            val displayName = PortalFileReader.displayName(context, uri)
            val content = try {
                readImportText(context, uri)
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    dispatch(SettingsEvent.ReportImportFileReadFailed(e.toString(), displayName))
                }
                return@launch
            }
            withContext(Dispatchers.Main) {
                if (content.isBlank()) {
                    dispatch(SettingsEvent.ReportImportFileEmpty(displayName))
                } else {
                    dispatch(
                        SettingsEvent.ImportData(content, isJson = true, clearExisting = false)
                    )
                }
            }
        }
    }

    val csvFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            val displayName = PortalFileReader.displayName(context, uri)
            val content = try {
                readImportText(context, uri)
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    dispatch(SettingsEvent.ReportImportFileReadFailed(e.toString(), displayName))
                }
                return@launch
            }
            withContext(Dispatchers.Main) {
                if (content.isBlank()) {
                    dispatch(SettingsEvent.ReportImportFileEmpty(displayName))
                } else {
                    dispatch(
                        SettingsEvent.ImportData(content, isJson = false, clearExisting = false)
                    )
                }
            }
        }
    }

    // Full backup archive: CreateDocument writes one ZIP containing every DB
    // table, all preferences and readable document attachments.
    val zipBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) dispatch(SettingsEvent.ExportBackupZip(uri))
    }

    // Restore picker: accept any file so .zip files served with a generic MIME
    // type still reach BackupCodec, which performs the actual validation.
    val zipRestorePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) dispatch(SettingsEvent.PrepareBackupRestore(uri))
    }

    // Runtime POST_NOTIFICATIONS (Android 13+): asked only when the student
    // turns reminders on, never at app launch. Denial leaves the switch off.
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) dispatch(SettingsEvent.SetNotificationsEnabled(true))
    }
    val requestNotificationToggle: (Boolean) -> Unit = { enabled ->
        if (!enabled) {
            dispatch(SettingsEvent.SetNotificationsEnabled(false))
        } else {
            val needsRuntimePermission =
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) != PackageManager.PERMISSION_GRANTED
            if (needsRuntimePermission) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                dispatch(SettingsEvent.SetNotificationsEnabled(true))
            }
        }
    }

    val selectCategory: (SettingsCategory) -> Unit = { category ->
        selectedCategoryId = category.id
        if (searchQuery.isNotBlank()) searchQuery = ""
    }

    val contentScrollState = rememberScrollState()
    LaunchedEffect(selectedCategoryId, queryTokens) {
        contentScrollState.scrollTo(0)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .lumenCanvas()
    ) {
        val wideLayout = maxWidth >= 840.dp

        val header: @Composable () -> Unit = {
            PageHeader(
                title = "تنظیمات",
                subtitle = "مدیریت تجربه کاربری و تنظیمات ترم‌چین",
                trailing = {
                    AnimatedVisibility(
                        visible = savedNoticeVisible,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        AuroraSurface(
                            modifier = Modifier.testTag("settings_saved_indicator"),
                            shape = TermChinDesign.PillShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            border = null
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "ذخیره شد",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }
            )
        }

        val messageBanner: @Composable () -> Unit = {
            userMessage?.let { message ->
                SettingsMessageBanner(
                    message = message,
                    isError = isErrorMessage,
                    onDismiss = { dispatch(SettingsEvent.DismissUserMessage) }
                )
            }
        }

        val profileSummary: @Composable () -> Unit = {
            ProfileSummaryCard(
                preferences = preferences,
                todayEpochDay = todayEpochDay
            )
        }

        val emptySearchState: @Composable () -> Unit = {
            SettingsSearchEmptyState(
                query = searchQuery,
                onClear = { searchQuery = "" }
            )
        }

        if (wideLayout) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                header()
                messageBanner()
                profileSummary()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    SettingsSidebar(
                        categories = filteredCategories,
                        selectedCategory = selectedCategory,
                        searchQuery = searchQuery,
                        onSearchChange = { searchQuery = it },
                        onCategoryClick = selectCategory,
                        modifier = Modifier
                            .width(236.dp)
                            .fillMaxHeight()
                    )
                    if (hasActiveQuery && filteredCategories.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            emptySearchState()
                        }
                    } else {
                        SettingsPanelColumn(
                            category = selectedCategory,
                            state = state,
                            optimizationPref = optimizationPref,
                            todayEpochDay = todayEpochDay,
                            portalFileName = portalFileName,
                            contentScrollState = contentScrollState,
                            onEvent = onEvent,
                            onToggleNotifications = requestNotificationToggle,
                            onSelectCategory = selectCategory,
                            onEditProfile = { showEditProfileDialog = true },
                            onEditSemesterStart = { showSemesterStartDialog = true },
                            onEditSemesterWeeks = { showSemesterWeeksDialog = true },
                            onResetPreferences = { showResetPreferencesDialog = true },
                            onClearSchedule = { showClearScheduleDialog = true },
                            onDeleteData = { showDeleteAllDialog = true },
                            onImportJson = { showImportJsonDialog = true },
                            onImportCsv = { showImportCsvDialog = true },
                            onExportJson = { showExportDialog = true },
                            onExportCsv = { showExportCsvDialog = true },
                            onPickPortal = { portalFilePicker.launch("*/*") },
                            onPickJsonFile = { jsonFilePicker.launch("application/json") },
                            onPickCsvFile = { csvFilePicker.launch("text/*") },
                            onBackupZip = { zipBackupLauncher.launch("TermChin-backup-${BuildConfig.VERSION_NAME}.zip") },
                            onRestoreZip = { zipRestorePicker.launch("*/*") },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                header()
                messageBanner()
                profileSummary()
                SettingsSearchField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    compact = false
                )
                MobileCategoryChips(
                    categories = filteredCategories,
                    selectedCategory = selectedCategory,
                    onCategoryClick = selectCategory
                )
                if (hasActiveQuery && filteredCategories.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = 24.dp),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        emptySearchState()
                    }
                } else {
                    SettingsPanelColumn(
                        category = selectedCategory,
                        state = state,
                        optimizationPref = optimizationPref,
                        todayEpochDay = todayEpochDay,
                        portalFileName = portalFileName,
                        contentScrollState = contentScrollState,
                        onEvent = onEvent,
                        onToggleNotifications = requestNotificationToggle,
                        onSelectCategory = selectCategory,
                        onEditProfile = { showEditProfileDialog = true },
                        onEditSemesterStart = { showSemesterStartDialog = true },
                        onEditSemesterWeeks = { showSemesterWeeksDialog = true },
                        onResetPreferences = { showResetPreferencesDialog = true },
                        onClearSchedule = { showClearScheduleDialog = true },
                        onDeleteData = { showDeleteAllDialog = true },
                        onImportJson = { showImportJsonDialog = true },
                        onImportCsv = { showImportCsvDialog = true },
                        onExportJson = { showExportDialog = true },
                        onExportCsv = { showExportCsvDialog = true },
                        onPickPortal = { portalFilePicker.launch("*/*") },
                        onPickJsonFile = { jsonFilePicker.launch("application/json") },
                        onPickCsvFile = { csvFilePicker.launch("text/*") },
                        onBackupZip = { zipBackupLauncher.launch("TermChin-backup-${BuildConfig.VERSION_NAME}.zip") },
                        onRestoreZip = { zipRestorePicker.launch("*/*") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
            }
        }
    }

    // Advanced deletion dialog: explicit per-domain selection.
    if (showDeleteAllDialog) {
        AdvancedDeleteDialog(
            counts = state.dataCounts,
            hasProfile = preferences.studentName.isNotBlank() || preferences.major.isNotBlank(),
            onDismiss = { showDeleteAllDialog = false },
            onConfirm = { selection ->
                dispatch(SettingsEvent.DeleteSelectedData(selection))
                showDeleteAllDialog = false
            }
        )
    }

    // Import JSON Dialog
    if (showImportJsonDialog) {
        ImportTextDialog(
            title = "ورود داده با فرمت JSON",
            placeholder = """[
  {
    "code": "CE101",
    "name": "مبانی کامپیوتر",
    "department": "کامپیوتر",
    "credits": 3,
    "sections": [
      {
        "sectionCode": "01",
        "instructor": "دکتر رضایی",
        "examDate": "1403/10/25",
        "examStartTime": "09:00",
        "examEndTime": "12:00",
        "sessions": [
          { "dayOfWeek": 0, "startTime": "08:00", "endTime": "10:00", "location": "کلاس ۱۰۱" }
        ]
      }
    ]
  }
]""",
            onDismiss = { showImportJsonDialog = false },
            onImport = { content, clearExisting ->
                dispatch(SettingsEvent.ImportData(content, isJson = true, clearExisting = clearExisting))
                showImportJsonDialog = false
            }
        )
    }

    // Import CSV Dialog
    if (showImportCsvDialog) {
        ImportTextDialog(
            title = "ورود داده با فرمت CSV",
            placeholder = """course_code,course_name,department,credits,section_code,instructor,capacity,exam_date,exam_start,exam_end,day_of_week,start_time,end_time,location
MATH101,ریاضی ۱,علوم پایه,3,01,دکتر حسنی,40,1403/10/20,08:30,11:30,شنبه,08:00,10:00,کلاس ۱""",
            onDismiss = { showImportCsvDialog = false },
            onImport = { content, clearExisting ->
                dispatch(SettingsEvent.ImportData(content, isJson = false, clearExisting = clearExisting))
                showImportCsvDialog = false
            }
        )
    }

    // Export Dialog (JSON): the shared ExportTextDialog guarantees the same
    // RTL-first layout and button order as the CSV dialog.
    if (showExportDialog) {
        val importItems = allCoursesWithSections.map { cws ->
            ImportItem(
                course = cws.course,
                sections = cws.sections.map { sec ->
                    ImportSectionItem(section = sec.section, sessions = sec.sessions)
                }
            )
        }
        val exportedJson = CourseImporter.exportToJson(importItems)

        ExportTextDialog(
            title = "خروجی JSON (${importItems.size} درس)",
            bodyText = exportedJson,
            copyTestTag = "export_json_copy_button",
            onDismiss = { showExportDialog = false },
            onCopy = {
                // Copies the FULL text (not just the visible preview) so the
                // user can back it up outside the phone — the only backup path
                // while OS backup stays disabled.
                TimetableExporter.copyTextToClipboard(
                    context = context,
                    text = exportedJson,
                    label = "TermChin JSON Export",
                    toastMessage = "متن JSON در کلیپ‌بورد کپی شد"
                )
            }
        )
    }

    // Export CSV Dialog: same rows the CSV importer accepts, so a backup taken
    // here re-imports through «ورود فایل CSV» without edits.
    if (showExportCsvDialog) {
        val importItems = allCoursesWithSections.map { cws ->
            ImportItem(
                course = cws.course,
                sections = cws.sections.map { sec ->
                    ImportSectionItem(section = sec.section, sessions = sec.sessions)
                }
            )
        }
        val exportedCsv = CourseImporter.exportToCsv(importItems)

        ExportTextDialog(
            title = "خروجی CSV (${importItems.size} درس)",
            bodyText = exportedCsv,
            copyTestTag = "export_csv_copy_button",
            onDismiss = { showExportCsvDialog = false },
            onCopy = {
                TimetableExporter.copyTextToClipboard(
                    context = context,
                    text = exportedCsv,
                    label = "TermChin CSV Export",
                    toastMessage = "متن CSV در کلیپ‌بورد کپی شد"
                )
            }
        )
    }

    // Full ZIP restore confirmation: opened only after the picked archive was
    // read and validated. Nothing in the database changes until confirm.
    pendingBackupRestore?.let { archive ->
        BackupRestoreConfirmDialog(
            archive = archive,
            onDismiss = { dispatch(SettingsEvent.CancelBackupRestore) },
            onConfirm = { dispatch(SettingsEvent.ConfirmBackupRestore) }
        )
    }

    // Edit Student Profile Dialog (identity only: semester start lives in
    // «تنظیمات آموزشی» with its own dedicated dialog).
    if (showEditProfileDialog) {
        EditProfileDialog(
            initialName = preferences.studentName,
            initialMajor = preferences.major,
            initialSemester = preferences.semesterName,
            initialCreditTarget = preferences.creditTarget,
            onDismiss = { showEditProfileDialog = false },
            onSave = { name, major, semester, target ->
                dispatch(SettingsEvent.SetStudentProfile(name, major, semester))
                dispatch(SettingsEvent.SetCreditTarget(target))
                showEditProfileDialog = false
            }
        )
    }

    // Semester start dialog: the sole editor of the even/odd-week basis.
    if (showSemesterStartDialog) {
        val savedStart = preferences.semesterStartEpochDay?.let { JalaliDate.fromEpochDay(it) }
        EditSemesterStartDialog(
            initialSemesterStart = savedStart?.toString() ?: "",
            initialFirstWeekIsOdd = preferences.firstWeekIsOdd,
            onDismiss = { showSemesterStartDialog = false },
            onSave = { semesterStart, firstWeekIsOdd ->
                dispatch(
                    SettingsEvent.SetSemesterStartEpochDay(
                        semesterStart?.let { JalaliDate.toEpochDay(it.year, it.month, it.day) }
                    )
                )
                dispatch(SettingsEvent.SetFirstWeekIsOdd(firstWeekIsOdd))
                showSemesterStartDialog = false
            }
        )
    }

    if (showSemesterWeeksDialog) {
        EditSemesterWeeksDialog(
            initialWeeks = preferences.semesterWeeks,
            semesterStartEpochDay = preferences.semesterStartEpochDay,
            onDismiss = { showSemesterWeeksDialog = false },
            onSave = { weeks ->
                dispatch(SettingsEvent.SetSemesterWeeks(weeks))
                showSemesterWeeksDialog = false
            }
        )
    }

    if (showResetPreferencesDialog) {
        ResetPreferencesConfirmDialog(
            onDismiss = { showResetPreferencesDialog = false },
            onConfirm = {
                dispatch(SettingsEvent.ResetPreferences)
                showResetPreferencesDialog = false
            }
        )
    }

    if (showClearScheduleDialog) {
        ClearScheduleConfirmDialog(
            onDismiss = { showClearScheduleDialog = false },
            onConfirm = {
                dispatch(SettingsEvent.ClearScheduleOnly)
                showClearScheduleDialog = false
            }
        )
    }
}

@Composable
private fun SettingsMessageBanner(
    message: String,
    isError: Boolean,
    onDismiss: () -> Unit
) {
    val container = if (isError) MaterialTheme.colorScheme.errorContainer
    else MaterialTheme.colorScheme.primaryContainer
    val content = if (isError) MaterialTheme.colorScheme.onErrorContainer
    else MaterialTheme.colorScheme.onPrimaryContainer
    AuroraSurface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_message_banner"),
        shape = TermChinDesign.RowShape,
        color = container,
        contentColor = content,
        border = null
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (isError) Icons.Default.Warning else Icons.Default.CheckCircle,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(19.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = content,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("settings_message_dismiss"),
                colors = ButtonDefaults.textButtonColors(contentColor = content)
            ) {
                Text("بستن", fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun SettingsSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_search_input"),
        placeholder = {
            Text(
                text = if (compact) "جست‌وجو…" else "جست‌وجو در تنظیمات…",
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        leadingIcon = {
            Icon(
                Icons.Default.Search,
                contentDescription = "جست‌وجو در تنظیمات",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        trailingIcon = {
            if (value.isNotBlank()) {
                IconButton(
                    onClick = { onValueChange("") },
                    modifier = Modifier.testTag("settings_search_clear")
                ) {
                    Icon(
                        Icons.Default.Clear,
                        contentDescription = "پاک کردن جست‌وجو",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileSummaryCard(
    preferences: UserPreferences,
    todayEpochDay: Long
) {
    val ink = AuroraOnPrism
    val displayName = preferences.studentName.trim().ifBlank { "دانشجوی ترم‌چین" }
    val initials = remember(preferences.studentName) {
        val parts = preferences.studentName.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        when {
            parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}"
            parts.size == 1 -> parts.first().take(2)
            else -> ""
        }
    }
    val timeline = remember(
        todayEpochDay,
        preferences.semesterStartEpochDay,
        preferences.semesterWeeks
    ) {
        semesterTimeline(
            nowEpochDay = todayEpochDay,
            semesterStartEpochDay = preferences.semesterStartEpochDay,
            semesterWeeks = preferences.semesterWeeks
        )
    }
    val weekInfo = remember(
        todayEpochDay,
        preferences.semesterStartEpochDay,
        preferences.firstWeekIsOdd
    ) {
        preferences.semesterStartEpochDay?.let {
            ScheduleEngine.academicWeek(
                todayEpochDay,
                it,
                preferences.firstWeekIsOdd
            )
        }
    }
    val weekChip = when (timeline.state) {
        SemesterTimelineState.NOT_CONFIGURED -> "شروع ترم تنظیم نشده"
        SemesterTimelineState.BEFORE_START -> "ترم هنوز شروع نشده"
        SemesterTimelineState.COMPLETED -> "ترم کامل شد • ${JalaliDate.toFaDigits(timeline.totalWeeks)} هفته"
        SemesterTimelineState.IN_PROGRESS -> {
            val parity = weekInfo?.parity?.titleFa
            "هفتهٔ ${JalaliDate.toFaDigits(timeline.currentWeek)} از " +
                "${JalaliDate.toFaDigits(timeline.totalWeeks)}" +
                if (parity != null) " • $parity" else ""
        }
    }

    AuroraCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_profile_summary"),
        shape = TermChinDesign.HeroShape,
        tone = AuroraTone.Prism,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.18f))
                        .border(1.dp, Color.White.copy(alpha = 0.34f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (initials.isNotEmpty()) {
                        Text(
                            text = initials,
                            color = ink,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold)
                        )
                    } else {
                        Icon(
                            Icons.Default.Person,
                            contentDescription = null,
                            tint = ink,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = listOf(
                            preferences.major.trim().ifBlank { "رشته ثبت نشده" },
                            preferences.semesterName
                        ).joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = ink.copy(alpha = 0.82f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                AuroraSurface(
                    shape = TermChinDesign.PillShape,
                    color = Color.White.copy(alpha = 0.16f),
                    contentColor = ink,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Default.Lock,
                            contentDescription = null,
                            tint = ink,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "محلی",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = ink
                        )
                    }
                }
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ProfileStatChip(
                    icon = Icons.Default.School,
                    label = "هدف ${JalaliDate.toFaDigits(preferences.creditTarget)} واحد"
                )
                ProfileStatChip(
                    icon = Icons.Default.DateRange,
                    label = weekChip
                )
                ProfileStatChip(
                    icon = Icons.Default.Tune,
                    label = "طول ترم ${JalaliDate.toFaDigits(preferences.semesterWeeks)} هفته"
                )
            }
        }
    }
}

@Composable
private fun ProfileStatChip(
    icon: ImageVector,
    label: String
) {
    val ink = AuroraOnPrism
    AuroraSurface(
        shape = TermChinDesign.PillShape,
        color = Color.White.copy(alpha = 0.14f),
        contentColor = ink,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.20f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = ink,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SettingsSidebar(
    categories: List<SettingsCategory>,
    selectedCategory: SettingsCategory,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onCategoryClick: (SettingsCategory) -> Unit,
    modifier: Modifier = Modifier
) {
    AuroraCard(
        modifier = modifier,
        shape = TermChinDesign.HeroShape,
        tone = AuroraTone.Glass,
        contentPadding = PaddingValues(12.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SettingsSearchField(
                value = searchQuery,
                onValueChange = onSearchChange,
                compact = true
            )
            Text(
                text = "دسته‌بندی‌ها",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                categories.forEach { category ->
                    DesktopCategoryItem(
                        category = category,
                        selected = category == selectedCategory,
                        onClick = { onCategoryClick(category) },
                        modifier = Modifier.testTag("settings_category_${category.id}")
                    )
                }
            }
        }
    }
}

@Composable
private fun DesktopCategoryItem(
    category: SettingsCategory,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(TermChinDesign.RowShape)
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.Tab
            )
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer
                else Color.Transparent
            )
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(TermChinDesign.ControlShape)
                .background(
                    if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = category.icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
        Text(
            text = category.titleFa,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurface,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun MobileCategoryChips(
    categories: List<SettingsCategory>,
    selectedCategory: SettingsCategory,
    onCategoryClick: (SettingsCategory) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        categories.forEach { category ->
            val selected = category == selectedCategory
            FilterChip(
                selected = selected,
                onClick = { onCategoryClick(category) },
                label = {
                    Text(
                        text = category.titleFa,
                        fontSize = 12.sp,
                        maxLines = 1,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = category.icon,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                },
                shape = TermChinDesign.PillShape,
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    iconColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                modifier = Modifier.testTag("settings_category_${category.id}")
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
    }
}

@Composable
private fun SettingsSearchEmptyState(
    query: String,
    onClear: () -> Unit
) {
    AuroraCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_search_empty"),
        shape = TermChinDesign.CardShape,
        tone = AuroraTone.Glass,
        contentPadding = PaddingValues(20.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AuroraIconBadge(
                icon = Icons.Default.Search,
                contentDescription = null,
                size = 46.dp
            )
            Text(
                text = "نتیجه‌ای پیدا نشد",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "برای «$query» دسته‌بندی یا تنظیمی پیدا نشد. عبارت دیگری را امتحان کنید.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            OutlinedButton(
                onClick = onClear,
                shape = TermChinDesign.PillShape,
                modifier = Modifier.testTag("settings_search_clear_button")
            ) {
                Text("پاک کردن جست‌وجو")
            }
        }
    }
}

@Composable
private fun SettingsPanelColumn(
    category: SettingsCategory,
    state: SettingsUiState,
    optimizationPref: OptimizationPreference,
    todayEpochDay: Long,
    portalFileName: String?,
    contentScrollState: androidx.compose.foundation.ScrollState,
    onEvent: (SettingsEvent) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onSelectCategory: (SettingsCategory) -> Unit,
    onEditProfile: () -> Unit,
    onEditSemesterStart: () -> Unit,
    onEditSemesterWeeks: () -> Unit,
    onResetPreferences: () -> Unit,
    onClearSchedule: () -> Unit,
    onDeleteData: () -> Unit,
    onImportJson: () -> Unit,
    onImportCsv: () -> Unit,
    onExportJson: () -> Unit,
    onExportCsv: () -> Unit,
    onPickPortal: () -> Unit,
    onPickJsonFile: () -> Unit,
    onPickCsvFile: () -> Unit,
    onBackupZip: () -> Unit,
    onRestoreZip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val preferences = state.preferences
    Column(
        modifier = modifier
            .verticalScroll(contentScrollState)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SettingsPanelHeader(category)
        when (category) {
            SettingsCategory.ACCOUNT -> AccountPanel(
                preferences = preferences,
                onEditProfile = onEditProfile
            )
            SettingsCategory.APPEARANCE -> AppearancePanel(
                preferences = preferences,
                onEvent = onEvent
            )
            SettingsCategory.ACADEMIC -> AcademicPanel(
                preferences = preferences,
                todayEpochDay = todayEpochDay,
                onEditSemesterStart = onEditSemesterStart,
                onEditSemesterWeeks = onEditSemesterWeeks,
                onOpenNotifications = { onSelectCategory(SettingsCategory.NOTIFICATIONS) },
                onEvent = onEvent
            )
            SettingsCategory.SCHEDULE -> SchedulePanel(
                preferences = preferences,
                optimizationPref = optimizationPref,
                onOpenAcademic = { onSelectCategory(SettingsCategory.ACADEMIC) },
                onOpenNotifications = { onSelectCategory(SettingsCategory.NOTIFICATIONS) },
                onEvent = onEvent
            )
            SettingsCategory.NOTIFICATIONS -> NotificationsPanel(
                preferences = preferences,
                onToggleNotifications = onToggleNotifications,
                onEvent = onEvent
            )
            SettingsCategory.PRIVACY -> PrivacyPanel(
                onResetPreferences = onResetPreferences,
                onOpenData = { onSelectCategory(SettingsCategory.DATA) }
            )
            SettingsCategory.DATA -> DataPanel(
                state = state,
                portalFileName = portalFileName,
                onEvent = onEvent,
                onPickPortal = onPickPortal,
                onPickJsonFile = onPickJsonFile,
                onPickCsvFile = onPickCsvFile,
                onImportJson = onImportJson,
                onImportCsv = onImportCsv,
                onExportJson = onExportJson,
                onExportCsv = onExportCsv,
                onBackupZip = onBackupZip,
                onRestoreZip = onRestoreZip,
                onClearSchedule = onClearSchedule,
                onDeleteData = onDeleteData
            )
            SettingsCategory.ABOUT -> AboutPanel()
        }
    }
}

@Composable
private fun SettingsPanelHeader(category: SettingsCategory) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp)
            .testTag("settings_current_category"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AuroraIconBadge(
            icon = category.icon,
            contentDescription = null,
            size = 42.dp
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = category.titleFa,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = category.subtitleFa,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SettingsSectionCard(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    tag: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    AuroraCard(
        modifier = modifier
            .fillMaxWidth()
            .then(if (tag != null) Modifier.testTag(tag) else Modifier),
        shape = TermChinDesign.CardShape,
        tone = AuroraTone.Glass,
        contentPadding = PaddingValues(0.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SettingsCategoryTitle(icon = icon, title = title)
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            content()
        }
    }
}

@Composable
private fun SettingsCategoryTitle(
    icon: ImageVector,
    title: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        AuroraIconBadge(
            icon = icon,
            contentDescription = null,
            size = 36.dp
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() }
        )
    }
}

@Composable
private fun SettingsFactRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    valueWeight: FontWeight = FontWeight.Medium
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.42f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = valueWeight),
            color = valueColor,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.58f)
        )
    }
}

@Composable
private fun SettingsInfoRow(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        AuroraIconBadge(
            icon = icon,
            contentDescription = null,
            size = 32.dp
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SettingsSoftButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 40.dp,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
    contentColor: Color = MaterialTheme.colorScheme.primary,
    contentPadding: PaddingValues = PaddingValues(horizontal = 8.dp),
    content: @Composable RowScope.() -> Unit
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = height),
        shape = TermChinDesign.PillShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor
        ),
        contentPadding = contentPadding,
        content = content
    )
}

@Composable
private fun SettingsInlineLink(
    text: String,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    TextButton(
        onClick = onClick,
        modifier = modifier.testTag(tag),
        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp)
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
        Icon(
            Icons.Default.ChevronLeft,
            contentDescription = null,
            modifier = Modifier.size(16.dp)
        )
    }
}

// ---------------------------------------------------------------------------
// 1. حساب کاربری
// ---------------------------------------------------------------------------

@Composable
private fun AccountPanel(
    preferences: UserPreferences,
    onEditProfile: () -> Unit
) {
    SettingsSectionCard(
        tag = "settings_section_profile",
        icon = Icons.Default.Person,
        title = "اطلاعات دانشجو",
        subtitle = "این اطلاعات فقط روی همین دستگاه ذخیره می‌شود؛ ترم‌چین حساب آنلاین، رمز عبور یا همگام‌سازی ابری ندارد."
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = preferences.studentName.trim().ifBlank { "نام تنظیم نشده (اختیاری)" },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (preferences.studentName.isNotBlank()) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.outline
                )
                Text(
                    text = preferences.major.trim().ifBlank { "رشته تحصیلی تنظیم نشده" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            SettingsSoftButton(
                onClick = onEditProfile,
                modifier = Modifier.testTag("profile_edit_button"),
                height = 38.dp,
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) {
                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("ویرایش", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        AuroraSurface(
            shape = TermChinDesign.RowShape,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            border = null,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                SettingsFactRow(
                    label = "نام دانشجو:",
                    value = if (preferences.studentName.isNotBlank()) preferences.studentName else "تنظیم نشده (اختیاری)",
                    valueColor = if (preferences.studentName.isNotBlank()) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outline,
                    valueWeight = FontWeight.Bold
                )
                SettingsFactRow(
                    label = "رشته تحصیلی:",
                    value = if (preferences.major.isNotBlank()) preferences.major else "تنظیم نشده",
                    valueColor = if (preferences.major.isNotBlank()) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.outline
                )
                SettingsFactRow(
                    label = "نیم‌سال جاری:",
                    value = preferences.semesterName
                )
                SettingsFactRow(
                    label = "سقف واحد هدف:",
                    value = "${JalaliDate.toFaDigits(preferences.creditTarget)} واحد",
                    valueColor = MaterialTheme.colorScheme.primary,
                    valueWeight = FontWeight.Bold
                )
                SettingsFactRow(
                    label = "وضعیت ترم:",
                    value = if (preferences.isTermActive) "فعال" else "پایان‌یافته",
                    valueColor = if (preferences.isTermActive) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    valueWeight = FontWeight.SemiBold
                )
            }
        }

        Text(
            text = "نام، رشته و نیم‌سال در کارت خلاصهٔ صفحهٔ اصلی و خروجی‌ها استفاده می‌شوند. سقف واحد هدف بین ۱۰ تا ۳۰ واحد قابل تنظیم است.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// ---------------------------------------------------------------------------
// 2. ظاهر و شخصی‌سازی
// ---------------------------------------------------------------------------

@Composable
private fun AppearancePanel(
    preferences: UserPreferences,
    onEvent: (SettingsEvent) -> Unit
) {
    SettingsSectionCard(
        tag = "settings_section_appearance",
        icon = Icons.Default.Palette,
        title = "ظاهر و شخصی‌سازی",
        subtitle = "حالت نمایش و پالت رنگی مورد نظر را انتخاب کنید؛ تغییرات بلافاصله اعمال و ذخیره می‌شود."
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ThemeMode.values().forEach { mode ->
                val isSelected = preferences.themeMode == mode
                val icon = when (mode) {
                    ThemeMode.SYSTEM -> Icons.Default.BrightnessAuto
                    ThemeMode.LIGHT -> Icons.Default.LightMode
                    ThemeMode.DARK -> Icons.Default.DarkMode
                }
                FilterChip(
                    selected = isSelected,
                    onClick = { onEvent(SettingsEvent.SetThemeMode(mode)) },
                    label = {
                        Text(
                            mode.titleFa,
                            fontSize = 12.sp,
                            maxLines = 1,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    leadingIcon = {
                        Icon(icon, contentDescription = null, modifier = Modifier.size(15.dp))
                    },
                    shape = TermChinDesign.PillShape,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        iconColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("theme_mode_${mode.id}")
                )
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))

        Text(
            text = "انتخاب پالت رنگی:",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )

        val paletteThemes = AppColorTheme.values()
        for (index in paletteThemes.indices step 2) {
            val second = paletteThemes.getOrNull(index + 1)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_palette_row_$index"),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PaletteCard(
                    theme = paletteThemes[index],
                    selected = preferences.theme == paletteThemes[index],
                    onClick = { onEvent(SettingsEvent.SetColorTheme(paletteThemes[index])) },
                    modifier = Modifier.weight(1f)
                )
                if (second != null) {
                    PaletteCard(
                        theme = second,
                        selected = preferences.theme == second,
                        onClick = { onEvent(SettingsEvent.SetColorTheme(second)) },
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun PaletteCard(
    theme: AppColorTheme,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = paletteOf(theme)
    // The selected card previews the palette in the *current* mode: a light
    // pastel container would read as a grey block in dark mode.
    val activeScheme = if (isDarkTheme()) palette.dark else palette.light
    AuroraSurface(
        modifier = modifier
            .clip(TermChinDesign.CardShape)
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.RadioButton
            )
            .testTag("theme_palette_${theme.id}"),
        shape = TermChinDesign.CardShape,
        color = if (selected) activeScheme.primaryContainer.copy(alpha = 0.65f)
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(
            if (selected) 2.dp else 1.dp,
            if (selected) activeScheme.primary
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Brush.horizontalGradient(palette.swatch)),
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = null,
                            tint = palette.light.onPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                Text(
                    text = theme.titleFa,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    PaletteModePreview(palette.light)
                }
                Box(modifier = Modifier.weight(1f)) {
                    PaletteModePreview(palette.dark)
                }
            }
        }
    }
}

@Composable
private fun PaletteModePreview(scheme: ColorScheme) {
    AuroraSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = TermChinDesign.MicroShape,
        color = scheme.surface,
        border = BorderStroke(
            1.dp,
            scheme.outlineVariant.copy(alpha = 0.6f)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(scheme.primary))
            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(scheme.secondary))
            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(scheme.tertiary))
        }
    }
}

// ---------------------------------------------------------------------------
// 3. تنظیمات آموزشی
// ---------------------------------------------------------------------------

@Composable
private fun AcademicPanel(
    preferences: UserPreferences,
    todayEpochDay: Long,
    onEditSemesterStart: () -> Unit,
    onEditSemesterWeeks: () -> Unit,
    onOpenNotifications: () -> Unit,
    onEvent: (SettingsEvent) -> Unit
) {
    val startEpochDay = preferences.semesterStartEpochDay
    val savedStart = startEpochDay?.let { JalaliDate.fromEpochDay(it) }
    val timeline = remember(todayEpochDay, startEpochDay, preferences.semesterWeeks) {
        semesterTimeline(
            nowEpochDay = todayEpochDay,
            semesterStartEpochDay = startEpochDay,
            semesterWeeks = preferences.semesterWeeks
        )
    }
    val currentWeek = remember(todayEpochDay, startEpochDay, preferences.firstWeekIsOdd) {
        startEpochDay?.let {
            ScheduleEngine.academicWeek(
                todayEpochDay,
                it,
                preferences.firstWeekIsOdd
            )
        }
    }
    val currentWeekLabel = when (timeline.state) {
        SemesterTimelineState.NOT_CONFIGURED -> "تنظیم نشده"
        SemesterTimelineState.BEFORE_START -> "ترم هنوز شروع نشده"
        SemesterTimelineState.COMPLETED -> "ترم کامل شد"
        SemesterTimelineState.IN_PROGRESS -> {
            val parity = currentWeek?.parity?.titleFa
            "هفتهٔ ${JalaliDate.toFaDigits(timeline.currentWeek)} از " +
                "${JalaliDate.toFaDigits(timeline.totalWeeks)}" +
                if (parity != null) " • $parity" else ""
        }
    }
    val startDateLabel = if (startEpochDay != null) {
        val ymd = JalaliDate.fromEpochDay(startEpochDay)
        val weekday = ClassSession.getDayName(
            JalaliDate.appDayIndexOfEpochDay(startEpochDay)
        )
        val dateText = ymd?.toString() ?: JalaliDate.toFaDigits(startEpochDay.toString())
        "$weekday ${JalaliDate.toFaDigits(dateText)} • هفتهٔ اول " +
            if (preferences.firstWeekIsOdd) "فرد" else "زوج"
    } else {
        "تاریخ شروع تنظیم نشده؛ هفتهٔ زوج/فرد نامشخص است."
    }
    val endDateLabel = timeline.endEpochDay?.let { formatSemesterDateFa(it) }

    SettingsSectionCard(
        tag = "settings_section_semester",
        icon = Icons.Default.School,
        title = "ترم تحصیلی",
        subtitle = "شروع، طول و پایان ترم مبنای پیشرفت صفحهٔ اصلی و بازهٔ ساخت جلسات حضور و غیاب است."
    ) {
        AuroraSurface(
            shape = TermChinDesign.RowShape,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            border = null,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "شروع ترم و هفته اول",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = startDateLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    SettingsSoftButton(
                        onClick = onEditSemesterStart,
                        modifier = Modifier.testTag("semester_start_edit_button"),
                        height = 36.dp,
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("تنظیم", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "طول ترم",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = buildString {
                                append("${JalaliDate.toFaDigits(preferences.semesterWeeks)} هفته")
                                if (endDateLabel != null) append(" • پایان: $endDateLabel")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    SettingsSoftButton(
                        onClick = onEditSemesterWeeks,
                        modifier = Modifier.testTag("semester_weeks_edit_button"),
                        height = 36.dp,
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("تغییر", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "هفتهٔ جاری آموزشی",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = currentWeekLabel,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                        color = if (timeline.state == SemesterTimelineState.IN_PROGRESS)
                            MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("academic_current_week")
                    )
                }
            }
        }

        Text(
            text = "طول ترم بین ${JalaliDate.toFaDigits(ir.courseplanner.app.data.preferences.MIN_SEMESTER_WEEKS)} تا " +
                "${JalaliDate.toFaDigits(ir.courseplanner.app.data.preferences.MAX_SEMESTER_WEEKS)} هفته قابل تنظیم است؛ " +
                "تغییر آن پیشرفت صفحهٔ اصلی و بازهٔ ساخت جلسات حضور و غیاب را هماهنگ به‌روز می‌کند.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    SettingsSectionCard(
        tag = "settings_section_attendance",
        icon = Icons.Default.EventAvailable,
        title = "حضور و غیاب",
        subtitle = "حد غیبت سراسری فقط مبنای هشدار است و هیچ سابقه‌ای را تغییر نمی‌دهد."
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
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
                    text = "حد غیبت مجاز",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "با رسیدن به این تعداد در هر درس، هشدار نمایش داده می‌شود.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onEvent(SettingsEvent.SetAbsenceLimit(preferences.absenceLimit - 1))
                    },
                    enabled = preferences.absenceLimit > 0,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("absence_limit_decrease"),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Icon(
                        Icons.Default.Remove,
                        contentDescription = "کاهش حد غیبت",
                        modifier = Modifier.size(17.dp)
                    )
                }
                Text(
                    text = JalaliDate.toFaDigits(preferences.absenceLimit),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .widthIn(min = 26.dp)
                        .testTag("absence_limit_value"),
                    textAlign = TextAlign.Center
                )
                OutlinedButton(
                    onClick = {
                        onEvent(SettingsEvent.SetAbsenceLimit(preferences.absenceLimit + 1))
                    },
                    enabled = preferences.absenceLimit < 20,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("absence_limit_increase"),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = "افزایش حد غیبت",
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
        Text(
            text = "محدودهٔ قابل تنظیم ۰ تا ۲۰ است؛ ۰ یعنی بدون هشدار حد غیبت.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        AuroraSurface(
            shape = TermChinDesign.RowShape,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            border = null,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "جلسات ثبت‌نشده هرگز به‌طور خودکار غایب نمی‌شوند. حد غیبت، نحوهٔ محاسبهٔ تأخیر و مرخصی هر درس در صفحهٔ حضور و غیاب مستقل از این مقدار است.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "یادآوری‌های حضور و غیاب فقط درون برنامه نمایش داده می‌شوند و با کلید یادآوری‌های بخش «اعلان‌ها» فعال یا غیرفعال می‌شوند.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SettingsInlineLink(
                    text = "تنظیم اعلان‌ها",
                    tag = "attendance_open_notifications_button",
                    onClick = onOpenNotifications
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 4. برنامه و یادآوری‌ها
// ---------------------------------------------------------------------------

@Composable
private fun SchedulePanel(
    preferences: UserPreferences,
    optimizationPref: OptimizationPreference,
    onOpenAcademic: () -> Unit,
    onOpenNotifications: () -> Unit,
    onEvent: (SettingsEvent) -> Unit
) {
    SettingsSectionCard(
        tag = "settings_section_timetable",
        icon = Icons.Default.ViewWeek,
        title = "برنامه هفتگی",
        subtitle = "نحوهٔ نمایش جدول هفتگی و ارتفاع خانه‌های آن را تنظیم کنید."
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp)
            ) {
                Text(
                    text = "نمایش ستون روز پنج‌شنبه",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "با خاموش کردن، پنج‌شنبه پنهان شده و ستون‌های شنبه تا چهارشنبه فضای بزرگ‌تری دارند.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = preferences.showThursday,
                onCheckedChange = { onEvent(SettingsEvent.SetShowThursday(it)) },
                modifier = Modifier.testTag("show_thursday_switch"),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = MaterialTheme.colorScheme.primary,
                    checkedTrackColor = MaterialTheme.colorScheme.primaryContainer
                )
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "ارتفاع و تراکم خانه‌های جدول:",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TimetableDensity.values().forEach { density ->
                    val isSelected = preferences.timetableDensity == density
                    FilterChip(
                        selected = isSelected,
                        onClick = { onEvent(SettingsEvent.SetTimetableDensity(density)) },
                        label = {
                            Text(
                                density.titleFa,
                                fontSize = 12.sp,
                                maxLines = 1,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        shape = TermChinDesign.PillShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("timetable_density_${density.id}")
                    )
                }
            }
        }

        Text(
            text = "مبنای محاسبهٔ هفته‌های زوج و فرد از «شروع ترم» در تنظیمات آموزشی خوانده می‌شود.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        SettingsInlineLink(
            text = "تنظیمات آموزشی",
            tag = "schedule_open_academic_button",
            onClick = onOpenAcademic
        )
    }

    SettingsSectionCard(
        tag = "settings_section_selection",
        icon = Icons.Default.Tune,
        title = "ترجیحات انتخاب واحد",
        subtitle = "معیار رتبه‌بندی برنامه‌ها در برنامه‌ساز؛ تغییر در همین‌جا یا صفحهٔ برنامه‌ساز یکسان اعمال می‌شود."
    ) {
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OptimizationPreference.values().forEach { pref ->
                val isSelected = optimizationPref == pref
                FilterChip(
                    selected = isSelected,
                    onClick = { onEvent(SettingsEvent.SetOptimizationPreference(pref)) },
                    label = {
                        Text(
                            pref.titleFa,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    shape = TermChinDesign.PillShape,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier.testTag(
                        "optimization_preference_${pref.name.lowercase()}"
                    )
                )
            }
        }
        Text(
            text = optimizationPref.descriptionFa,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    SettingsSectionCard(
        tag = "settings_section_reminder_schedule",
        icon = Icons.Default.Event,
        title = "زمان‌بندی یادآوری‌ها",
        subtitle = "ترم‌چین فقط یادآوری‌های محلی پشتیبانی‌شده را زمان‌بندی می‌کند؛ خبری از پیامک یا سرویس ابری نیست."
    ) {
        val leadFa = JalaliDate.toFaDigits(preferences.reminderLeadMinutes)
        AuroraSurface(
            shape = TermChinDesign.RowShape,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            border = null,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "وضعیت یادآوری‌ها",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (preferences.notificationsEnabled) "روشن" else "خاموش",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (preferences.notificationsEnabled) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                SettingsInfoRow(
                    icon = Icons.Default.Event,
                    title = "یادآوری کلاس",
                    body = "${leadFa} دقیقه پیش از شروع هر کلاس، برای جلسات برنامهٔ هفتگی."
                )
                SettingsInfoRow(
                    icon = Icons.Default.Notifications,
                    title = "یادآوری امتحان",
                    body = "شب قبل از امتحان ساعت ۲۱:۰۰ و ${leadFa} دقیقه پیش از شروع امتحان."
                )
                SettingsInfoRow(
                    icon = Icons.Default.EventAvailable,
                    title = "یادآوری حضور و غیاب",
                    body = "فقط درون برنامه و وابسته به روشن بودن کلید یادآوری‌ها؛ بدون اعلان سیستمی جداگانه."
                )
            }
        }
        SettingsInlineLink(
            text = "باز کردن اعلان‌ها",
            tag = "schedule_open_notifications_button",
            onClick = onOpenNotifications
        )
    }
}

// ---------------------------------------------------------------------------
// 5. اعلان‌ها
// ---------------------------------------------------------------------------

@Composable
private fun SettingsToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
    enabled: Boolean = true
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        )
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

@Composable
private fun NotificationsPanel(
    preferences: UserPreferences,
    onToggleNotifications: (Boolean) -> Unit,
    onEvent: (SettingsEvent) -> Unit
) {
    val context = LocalContext.current
    val leadFa = JalaliDate.toFaDigits(preferences.reminderLeadMinutes)
    SettingsSectionCard(
        tag = "settings_section_notifications",
        icon = Icons.Default.Notifications,
        title = "اعلان‌ها و یادآوری‌ها",
        subtitle = "یادآوری کلاس‌ها و امتحان‌ها فقط روی همین دستگاه و بدون اینترنت نمایش داده می‌شود."
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp)
            ) {
                Text(
                    text = "یادآوری کلاس و امتحان",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "پیش از شروع کلاس و امتحان، و شب قبل از امتحان اطلاع بده؛ یادآوری‌های حضور و غیاب درون‌برنامه‌ای هم با همین کلید کنترل می‌شوند.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = preferences.notificationsEnabled,
                onCheckedChange = onToggleNotifications,
                modifier = Modifier.testTag("notifications_switch"),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = MaterialTheme.colorScheme.primary,
                    checkedTrackColor = MaterialTheme.colorScheme.primaryContainer
                )
            )
        }

        // OS permission state is deliberately separate from the in-app master
        // switch above: even when the system blocks banner notifications, every
        // reminder still lands in the in-app Notification Center.
        val systemPermissionGranted = ReminderNotifications.hasNotificationPermission(context)
        Text(
            text = if (systemPermissionGranted) {
                "اجازهٔ نمایش اعلان در سیستم‌عامل فعال است."
            } else {
                "اجازهٔ نمایش اعلان در سیستم‌عامل فعال نیست؛ یادآوری‌ها همچنان در مرکز اعلان‌های برنامه ثبت می‌شوند تا آن را فعال کنی."
            },
            style = MaterialTheme.typography.labelSmall,
            color = if (systemPermissionGranted) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.error
            },
            modifier = Modifier.testTag(
                if (preferences.notificationsEnabled && !systemPermissionGranted) {
                    "notifications_permission_warning"
                } else {
                    "notifications_permission_status"
                }
            )
        )
        if (!systemPermissionGranted) {
            SettingsSoftButton(
                onClick = {
                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    try {
                        context.startActivity(intent)
                    } catch (_: Exception) {
                        try {
                            context.startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.fromParts("package", context.packageName, null)
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                            )
                        } catch (_: Exception) {
                            // No system settings activity available on this device.
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_system_notification_settings_button")
            ) {
                Icon(Icons.Default.Notifications, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("باز کردن تنظیمات اعلان‌های سیستم", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        Text(
            text = "اعلان‌های کلاس‌ها",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
        SettingsToggleRow(
            title = "یادآوری کلاس‌ها روشن باشد",
            checked = preferences.classNotificationsEnabled,
            onCheckedChange = { onEvent(SettingsEvent.SetClassNotificationsEnabled(it)) },
            testTag = "class_notifications_switch"
        )
        SettingsToggleRow(
            title = "اعلان تغییر برنامهٔ کلاس‌ها",
            checked = preferences.classNotifyOnTimetableChange,
            onCheckedChange = { onEvent(SettingsEvent.SetClassNotifyOnTimetableChange(it)) },
            testTag = "timetable_change_notifications_switch"
        )

        Text(
            text = "زمان یادآوری پیش از شروع کلاس:",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            REMINDER_LEAD_OPTIONS_MINUTES.forEach { minutes ->
                val selected = preferences.reminderLeadMinutes == minutes
                FilterChip(
                    selected = selected,
                    onClick = { onEvent(SettingsEvent.SetReminderLeadMinutes(minutes)) },
                    label = {
                        Text(
                            text = "${JalaliDate.toFaDigits(minutes)} دقیقه",
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("reminder_lead_${minutes}_chip"),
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

        AuroraSurface(
            shape = TermChinDesign.RowShape,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            border = null,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                Text(
                    text = "یادآوری‌های پشتیبانی‌شده",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                SettingsInfoRow(
                    icon = Icons.Default.Event,
                    title = "کلاس‌ها",
                    body = "$leadFa دقیقه پیش از شروع هر کلاس."
                )
                SettingsInfoRow(
                    icon = Icons.Default.Notifications,
                    title = "امتحان‌ها",
                    body = "یادآوری‌های مرکز امتحانات (۷، ۳ و ۱ روز قبل) به‌علاوهٔ یادآوری شب امتحان و $leadFa دقیقه پیش از شروع امتحان."
                )
                SettingsInfoRow(
                    icon = Icons.Default.EventAvailable,
                    title = "حضور و غیاب",
                    body = "فقط درون برنامه و وابسته به همین کلید؛ جلسات ثبت‌نشده هرگز خودکار غایب نمی‌شوند."
                )
            }
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

        Text(
            text = "اعلان‌های امتحان‌ها",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
        SettingsToggleRow(
            title = "یادآوری امتحان‌ها روشن باشد",
            checked = preferences.examNotificationsEnabled,
            onCheckedChange = { onEvent(SettingsEvent.SetExamNotificationsEnabled(it)) },
            testTag = "exam_notifications_switch"
        )
        Text(
            text = "یادآوری‌های امتحان (پیش‌فرض سراسری)",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = "این کلیدها پیش‌فرض همهٔ امتحان‌ها هستند؛ در صفحهٔ «امتحانات» و جزئیات هر امتحان می‌توانی یادآوری‌های همان امتحان را جداگانه روشن یا خاموش کنی. یادآوری‌ها به‌صورت محلی و بدون اینترنت زمان‌بندی می‌شوند.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        SettingsToggleRow(
            title = "یادآوری ۷ روز قبل از امتحان",
            checked = preferences.examReminder7DaysEnabled,
            onCheckedChange = { onEvent(SettingsEvent.SetExamReminder7Days(it)) },
            testTag = "settings_exam_reminder_7_switch"
        )
        SettingsToggleRow(
            title = "یادآوری ۳ روز قبل از امتحان",
            checked = preferences.examReminder3DaysEnabled,
            onCheckedChange = { onEvent(SettingsEvent.SetExamReminder3Days(it)) },
            testTag = "settings_exam_reminder_3_switch"
        )
        SettingsToggleRow(
            title = "یادآوری ۱ روز قبل از امتحان",
            checked = preferences.examReminder1DayEnabled,
            onCheckedChange = { onEvent(SettingsEvent.SetExamReminder1Day(it)) },
            testTag = "settings_exam_reminder_1_switch"
        )
        SettingsToggleRow(
            title = "یادآوری ثبت تاریخ امتحانات در پایان ترم",
            checked = preferences.examRegistrationReminderEnabled,
            onCheckedChange = { onEvent(SettingsEvent.SetExamRegistrationReminderEnabled(it)) },
            testTag = "settings_exam_registration_reminder_switch"
        )

        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

        Text(
            text = "اعلان‌های حضور و غیاب",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = "جلسات ثبت‌نشده هرگز خودکار غایب نمی‌شوند؛ این اعلان‌ها فقط یادآوری می‌کنند و هشدار سقف غیبت تنها وقتی سیاست غیبت واقعی تنظیم شده باشد نمایش داده می‌شود.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        SettingsToggleRow(
            title = "اعلان‌های حضور و غیاب روشن باشد",
            checked = preferences.attendanceNotificationsEnabled,
            onCheckedChange = { onEvent(SettingsEvent.SetAttendanceNotificationsEnabled(it)) },
            testTag = "attendance_notifications_switch"
        )
        SettingsToggleRow(
            title = "یادآوری جلسات بدون ثبت حضور",
            checked = preferences.attendanceMissingRecordReminderEnabled,
            onCheckedChange = {
                onEvent(SettingsEvent.SetAttendanceMissingRecordReminderEnabled(it))
            },
            testTag = "attendance_missing_record_switch"
        )
        SettingsToggleRow(
            title = "هشدار نزدیک شدن به سقف غیبت",
            checked = preferences.attendanceAbsenceLimitReminderEnabled,
            onCheckedChange = {
                onEvent(SettingsEvent.SetAttendanceAbsenceLimitReminderEnabled(it))
            },
            testTag = "attendance_absence_limit_switch"
        )

        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

        Text(
            text = "اعلان‌های ترم",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
        SettingsToggleRow(
            title = "اعلان‌های ترم روشن باشد",
            checked = preferences.semesterNotificationsEnabled,
            onCheckedChange = { onEvent(SettingsEvent.SetSemesterNotificationsEnabled(it)) },
            testTag = "semester_notifications_switch"
        )
        SettingsToggleRow(
            title = "یادآوری نقاط عطف ترم (نیمه و روزهای پایانی)",
            checked = preferences.semesterMilestoneReminderEnabled,
            onCheckedChange = {
                onEvent(SettingsEvent.SetSemesterMilestoneReminderEnabled(it))
            },
            testTag = "semester_milestone_switch"
        )
        SettingsToggleRow(
            title = "یادآوری ثبت تاریخ امتحانات (۷۰٪ و پیگیری ۸۰٪)",
            checked = preferences.semesterMissingExamReminderEnabled,
            onCheckedChange = {
                onEvent(SettingsEvent.SetSemesterMissingExamReminderEnabled(it))
            },
            testTag = "semester_missing_exam_switch"
        )

        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

        Text(
            text = "صدا، لرزش و ساعات سکوت",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
        SettingsToggleRow(
            title = "پخش صدای اعلان",
            checked = preferences.notificationSoundEnabled,
            onCheckedChange = { onEvent(SettingsEvent.SetNotificationSoundEnabled(it)) },
            testTag = "notification_sound_switch"
        )
        SettingsToggleRow(
            title = "لرزش اعلان",
            checked = preferences.notificationVibrationEnabled,
            onCheckedChange = { onEvent(SettingsEvent.SetNotificationVibrationEnabled(it)) },
            testTag = "notification_vibration_switch"
        )
        SettingsToggleRow(
            title = "ساعات سکوت (اعلان سیستمی در این بازه نمایش داده نمی‌شود)",
            checked = preferences.quietHoursEnabled,
            onCheckedChange = { onEvent(SettingsEvent.SetQuietHoursEnabled(it)) },
            testTag = "quiet_hours_switch"
        )
        if (preferences.quietHoursEnabled) {
            Text(
                text = "شروع ساعات سکوت:",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(21, 22, 23).forEach { hour ->
                    val selected = preferences.quietHoursStartMinutes == hour * 60
                    FilterChip(
                        selected = selected,
                        onClick = {
                            onEvent(SettingsEvent.SetQuietHoursStartMinutes(hour * 60))
                        },
                        label = {
                            Text(
                                text = "${JalaliDate.toFaDigits(hour)}:۰۰",
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quiet_hours_start_${hour}_chip"),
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
            Text(
                text = "پایان ساعات سکوت:",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(6, 7, 8).forEach { hour ->
                    val selected = preferences.quietHoursEndMinutes == hour * 60
                    FilterChip(
                        selected = selected,
                        onClick = { onEvent(SettingsEvent.SetQuietHoursEndMinutes(hour * 60)) },
                        label = {
                            Text(
                                text = "${JalaliDate.toFaDigits(hour)}:۰۰",
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quiet_hours_end_${hour}_chip"),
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
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

        Text(
            text = "ویجت‌های صفحهٔ اصلی: «ترم‌چین — کلاس بعدی»، «ترم‌چین — برنامه امروز»، «ترم‌چین — امتحان بعدی» و «ترم‌چین — وضعیت ترم» (هر چهار ویجت در اندازه‌های کوچک، متوسط و بزرگ). برای افزودن، روی صفحهٔ اصلی گوشی نگه دارید و از بخش «ویجت‌ها» یکی را انتخاب کنید.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("widget_hint_text")
        )
    }
}

// ---------------------------------------------------------------------------
// 6. حریم خصوصی و امنیت
// ---------------------------------------------------------------------------

@Composable
private fun PrivacyPanel(
    onResetPreferences: () -> Unit,
    onOpenData: () -> Unit
) {
    SettingsSectionCard(
        tag = "settings_section_privacy",
        icon = Icons.Default.Lock,
        title = "حریم خصوصی و امنیت",
        subtitle = "ترم‌چین یک برنامهٔ کاملاً محلی و آفلاین است؛ هیچ حساب کاربری آنلاین یا سروری ندارد."
    ) {
        SettingsInfoRow(
            icon = Icons.Default.Lock,
            title = "فضای محلی و بدون حساب کاربری",
            body = "همهٔ داده‌ها در حافظهٔ همین دستگاه ذخیره می‌شوند. ترم‌چین حساب کاربری آنلاین، رمز عبور، نشست (Session) یا خروج از حساب ندارد."
        )
        SettingsInfoRow(
            icon = Icons.Default.CheckCircle,
            title = "بدون ارسال داده به سرور",
            body = "دروس، برنامهٔ هفتگی، جزوات، سوابق حضور و غیاب و تنظیمات هرگز به سرور ارسال نمی‌شوند."
        )
        SettingsInfoRow(
            icon = Icons.Default.FileDownload,
            title = "پشتیبان‌گیری سیستم‌عامل غیرفعال است",
            body = "Android backup برای ترم‌چین غیرفعال است؛ پشتیبان‌گیری کامل فقط با «پشتیبان ZIP» در بخش مدیریت داده‌ها انجام می‌شود."
        )
        SettingsInfoRow(
            icon = Icons.Default.Info,
            title = "تنها ارتباط شبکه",
            body = "بررسی به‌روزرسانی نسخه از GitHub، بدون ورود و بدون ارسال اطلاعات شخصی. سایر بخش‌ها کاملاً آفلاین کار می‌کنند."
        )
        SettingsInfoRow(
            icon = Icons.Default.Notifications,
            title = "مجوزها",
            body = "اجازهٔ اعلان فقط هنگام روشن‌کردن یادآوری‌ها درخواست می‌شود و دسترسی به فایل فقط هنگام انتخاب فایل توسط شماست."
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

        Text(
            text = "اقدام حساس",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.error
        )
        Text(
            text = "با بازگرداندن تنظیمات به پیش‌فرض، نام و رشته، تم و پالت، تنظیمات ترم، حد غیبت و یادآوری‌ها به حالت اولیه برمی‌گردند. دروس، برنامهٔ هفتگی، جزوات و سوابق حضور و غیاب دست‌نخورده می‌مانند. این کار قابل بازگشت نیست.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        SettingsSoftButton(
            onClick = onResetPreferences,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("reset_preferences_button"),
            height = 44.dp,
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        ) {
            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                "بازگرداندن تنظیمات به پیش‌فرض",
                fontWeight = FontWeight.Bold
            )
        }
        SettingsInlineLink(
            text = "مدیریت داده‌ها و پاک‌سازی",
            tag = "privacy_open_data_button",
            onClick = onOpenData
        )
    }
}

// ---------------------------------------------------------------------------
// 7. مدیریت داده‌ها
// ---------------------------------------------------------------------------

@Composable
private fun DataPanel(
    state: SettingsUiState,
    portalFileName: String?,
    onEvent: (SettingsEvent) -> Unit,
    onPickPortal: () -> Unit,
    onPickJsonFile: () -> Unit,
    onPickCsvFile: () -> Unit,
    onImportJson: () -> Unit,
    onImportCsv: () -> Unit,
    onExportJson: () -> Unit,
    onExportCsv: () -> Unit,
    onBackupZip: () -> Unit,
    onRestoreZip: () -> Unit,
    onClearSchedule: () -> Unit,
    onDeleteData: () -> Unit
) {
    val context = LocalContext.current
    val preferences = state.preferences
    val enrolledSections = state.enrolledSections
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_group_data"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SettingsSectionCard(
            tag = "settings_section_import",
            icon = Icons.Default.CloudDownload,
            title = "ورود اطلاعات",
            subtitle = "کاتالوگ دروس را کاملاً آفلاین از فایل یا متن وارد کنید:"
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SettingsSoftButton(
                    onClick = onPickJsonFile,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("import_json_button"),
                    height = 42.dp
                ) {
                    Icon(Icons.Default.DataObject, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        "فایل JSON",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                SettingsSoftButton(
                    onClick = onPickCsvFile,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("import_csv_button"),
                    height = 42.dp
                ) {
                    Icon(Icons.Default.TableView, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        "فایل CSV",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SettingsSoftButton(
                    onClick = onImportJson,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("paste_json_button"),
                    height = 40.dp
                ) {
                    Icon(Icons.Default.DataObject, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        "چسباندن JSON",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                SettingsSoftButton(
                    onClick = onImportCsv,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("paste_csv_button"),
                    height = 40.dp
                ) {
                    Icon(Icons.Default.TableView, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        "چسباندن CSV",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Portal HTML file import (Pooya / Golestan / Sama …)
            // The saved "presented courses" page becomes a hidden catalog;
            // courses are added to "my courses" later by entering their code.
            AuroraSurface(
                shape = TermChinDesign.RowShape,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "۱. در مرورگر وارد پرتال دانشگاه شوید و صفحهٔ «دروس ارائه‌شدهٔ ترم» را باز کنید.",
                        "۲. از منوی سه‌نقطهٔ مرورگر، دکمهٔ دانلود (فلش رو به پایین، بالای منو) را بزنید.",
                        "۳. فایل ذخیره‌شده را در فایل‌منیجر لمس کنید و «باز کردن با ترم‌چین» (Open with TermChin) را انتخاب کنید؛ یا همین‌جا «ورود فایل HTML/MHT پرتال» را بزنید و فایل را انتخاب کنید."
                    ).forEach { step ->
                        Text(
                            text = step,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "اگر مرورگرتان دکمهٔ دانلود ندارد، صفحه را با «Save as → Webpage, HTML only» " +
                            "یا «Single File (.mht)» ذخیره کنید.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            SettingsSoftButton(
                onClick = onPickPortal,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("import_portal_html_button"),
                height = 44.dp,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ) {
                Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    if (portalFileName != null) "فایل پرتال: $portalFileName" else "ورود فایل HTML/MHT پرتال",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "همه دروس با ساعت کلاس، استاد و ظرفیت وارد کاتالوگ پنهان می‌شوند؛ افزودن آن‌ها به «دروس من» از صفحه «افزودن درس» انجام می‌شود.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        SettingsSectionCard(
            tag = "settings_section_export",
            icon = Icons.Default.FileDownload,
            title = "خروجی و پشتیبان",
            subtitle = "برای پشتیبان‌گیری کامل (دروس، برنامه، جزوات و پیوست‌ها، سوابق، ترم‌های پایان‌یافته و تنظیمات) از «پشتیبان ZIP» استفاده کنید. خروجی JSON یا CSV فقط کاتالوگ دروس و گروه‌ها را بدون فایل‌های پیوست ذخیره می‌کند."
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SettingsSoftButton(
                    onClick = onBackupZip,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("backup_zip_button"),
                    height = 44.dp,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ) {
                    Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        "پشتیبان ZIP",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                SettingsSoftButton(
                    onClick = onRestoreZip,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("restore_zip_button"),
                    height = 44.dp
                ) {
                    Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        "بازیابی ZIP",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SettingsSoftButton(
                    onClick = onExportJson,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("export_json_button"),
                    height = 42.dp
                ) {
                    Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("خروجی JSON", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                SettingsSoftButton(
                    onClick = onExportCsv,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("export_csv_button"),
                    height = 42.dp
                ) {
                    Icon(Icons.Default.TableView, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("خروجی CSV", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            SettingsSoftButton(
                onClick = {
                    TimetableExporter.shareSchedule(
                        context = context,
                        sections = enrolledSections,
                        studentName = preferences.studentName,
                        major = preferences.major,
                        semester = preferences.semesterName
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("share_schedule_button"),
                height = 42.dp,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("اشتراک برنامه هفتگی", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        SettingsSectionCard(
            tag = "settings_section_cleanup",
            icon = Icons.Default.CleaningServices,
            title = "پاک‌سازی داده‌ها",
            subtitle = "برنامهٔ هفتگی را بدون حذف دروس خالی کنید، یا با انتخاب دقیق مشخص کنید کدام داده‌ها پاک شوند:"
        ) {
            SettingsSoftButton(
                onClick = onClearSchedule,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("clear_schedule_button"),
                height = 44.dp
            ) {
                Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("خالی کردن برنامه هفتگی (حفظ لیست دروس)", fontWeight = FontWeight.SemiBold)
            }
            Text(
                text = "جزوات حذف نمی‌شوند، اما تا زمان نهایی‌کردن دوبارهٔ درس‌ها در بخش جزوات نمایش داده نخواهند شد. پیش از اجرا تأیید گرفته می‌شود.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            // Advanced, explicitly scoped deletion (replaces the old
            // single "delete everything" button). Tonal error instead of a
            // full-bleed red slab: still unmistakably destructive, but the
            // screen keeps its calm surface until the confirmation dialog.
            SettingsSoftButton(
                onClick = onDeleteData,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("delete_all_data_button"),
                height = 44.dp,
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer
            ) {
                Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("پاک‌سازی پیشرفته (انتخاب داده‌ها)", fontWeight = FontWeight.Bold)
            }
            Text(
                text = "همهٔ عملیات این بخش روی داده‌های محلی همین دستگاه انجام می‌شود و پیش از حذف، تأیید انتخاب‌های شما گرفته می‌شود.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// ---------------------------------------------------------------------------
// 8. درباره ترم‌چین
// ---------------------------------------------------------------------------

@Composable
private fun AboutPanel() {
    val context = LocalContext.current
    SettingsSectionCard(
        tag = "settings_section_about",
        icon = Icons.Default.Info,
        title = "درباره ترم‌چین",
        subtitle = "دستیار آفلاین برنامه‌ریزی دروس، برنامهٔ هفتگی و حضور و غیاب ترم دانشگاهی."
    ) {
        AuroraSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = TermChinDesign.RowShape,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            border = null
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                AuroraIconBadge(
                    icon = Icons.Default.School,
                    contentDescription = null,
                    size = 52.dp
                )
                Text(
                    text = "ترم‌چین",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "نسخهٔ ${JalaliDate.toFaDigits(BuildConfig.VERSION_NAME)} (${JalaliDate.toFaDigits(BuildConfig.VERSION_CODE)})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("about_version_text")
                )
                Text(
                    text = "بیلد ${BuildConfig.GIT_SHA} • ${BuildConfig.BUILD_TIME.substringBefore('T')}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }

        Text(
            text = "ترم‌چین کاملاً آفلاین است: کاتالوگ دروس را از فایل پرتال یا نمونه وارد کنید، درس‌ها را از صفحه «دروس» به «دروس من» اضافه کنید، از صفحه «برنامه‌ساز» بهترین ترکیب گروه‌ها را بسازید و حضور و غیاب را ساده ثبت کنید.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        AuroraSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = TermChinDesign.RowShape,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            border = null
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                SettingsFactRow(
                    label = "سازنده:",
                    value = "امیررضا (Ara-0x)",
                    valueWeight = FontWeight.SemiBold
                )
                SettingsFactRow(
                    label = "مخزن پروژه:",
                    value = "Ara-0x/TermChin"
                )
                SettingsFactRow(
                    label = "مجوز:",
                    value = "MIT"
                )
            }
        }

        Text(
            text = "پیوندها",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AboutLinkRow(
                label = "مخزن گیت‌هاب پروژه",
                testTag = "about_github_link",
                onClick = { openExternalUrl(context, SETTINGS_REPO_URL) }
            )
            AboutLinkRow(
                label = "نسخه‌های منتشرشده",
                testTag = "about_releases_link",
                onClick = { openExternalUrl(context, SETTINGS_RELEASES_URL) }
            )
            AboutLinkRow(
                label = "گزارش خطا و پشتیبانی",
                testTag = "about_issues_link",
                onClick = { openExternalUrl(context, SETTINGS_ISSUES_URL) }
            )
            AboutLinkRow(
                label = "متن مجوز MIT",
                testTag = "about_license_link",
                onClick = { openExternalUrl(context, SETTINGS_LICENSE_URL) }
            )
        }
        Text(
            text = "کد این برنامه تحت مجوز MIT © ۲۰۲۶ امیررضا (Ara-0x) منتشر شده است.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun AboutLinkRow(
    label: String,
    testTag: String,
    onClick: () -> Unit
) {
    AuroraSurface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(TermChinDesign.RowShape)
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = TermChinDesign.RowShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = null
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                Icons.Default.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Icon(
                Icons.Default.ChevronLeft,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

private fun openExternalUrl(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
        .onFailure {
            Toast.makeText(
                context,
                "امکان باز کردن پیوند در این دستگاه وجود ندارد.",
                Toast.LENGTH_SHORT
            ).show()
        }
}
