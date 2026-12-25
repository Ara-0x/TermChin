package ir.courseplanner.app.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.view.View
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewWeek
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.courseplanner.app.BuildConfig
import ir.courseplanner.app.data.backup.BackupArchive
import ir.courseplanner.app.data.importer.CourseImporter
import ir.courseplanner.app.data.importer.ImportItem
import ir.courseplanner.app.data.importer.ImportSectionItem
import ir.courseplanner.app.data.importer.PortalFileReader
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.preferences.AppColorTheme
import ir.courseplanner.app.data.preferences.REMINDER_LEAD_OPTIONS_MINUTES
import ir.courseplanner.app.data.preferences.ThemeMode
import ir.courseplanner.app.data.preferences.TimetableDensity
import ir.courseplanner.app.engine.OptimizationPreference
import ir.courseplanner.app.engine.ScheduleEngine
import ir.courseplanner.app.notifications.ReminderNotifications
import ir.courseplanner.app.ui.CoursePlannerViewModel
import ir.courseplanner.app.ui.components.AdvancedDeleteDialog
import ir.courseplanner.app.ui.components.PageHeader
import ir.courseplanner.app.ui.presentation.settings.SettingsEvent
import ir.courseplanner.app.ui.presentation.settings.SettingsUiState
import ir.courseplanner.app.ui.theme.AuroraCard
import ir.courseplanner.app.ui.theme.AuroraSurface
import ir.courseplanner.app.ui.theme.AuroraTone
import ir.courseplanner.app.ui.theme.lumenCanvas
import ir.courseplanner.app.ui.theme.TermChinDesign
import ir.courseplanner.app.ui.theme.isDarkTheme
import ir.courseplanner.app.ui.theme.paletteOf
import ir.courseplanner.app.util.JalaliDate
import ir.courseplanner.app.util.JalaliYmd
import ir.courseplanner.app.util.TimetableExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_IMPORT_CHARS = 15_000_000

/** One entry in the settings quick-nav index: icon, short label, section slot. */
private data class SettingsShortcut(
    val icon: ImageVector,
    val label: String,
    val index: Int
)

/** The six settings categories, in on-screen order, for the quick-nav grid. */
private val SETTINGS_SHORTCUTS = listOf(
    SettingsShortcut(Icons.Default.Palette, "ظاهر", 0),
    SettingsShortcut(Icons.Default.ViewWeek, "تقویم", 1),
    SettingsShortcut(Icons.Default.Tune, "انتخاب واحد", 2),
    SettingsShortcut(Icons.Default.Person, "ترم", 3),
    SettingsShortcut(Icons.Default.CloudDownload, "داده‌ها", 4),
    SettingsShortcut(Icons.Default.Info, "درباره", 5)
)

/**
 * Shared header of the six settings categories: meaningful icon, short title
 * and a clear one-line description with uniform spacing and typography.
 */
@Composable
private fun SettingsCategoryTitle(
    icon: ImageVector,
    title: String
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(TermChinDesign.RowShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() }
        )
    }
}

/** A lightweight label for a category that spans several related cards. */
@Composable
private fun SettingsGroupHeader(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * One key/value line of the profile summary. Both sides get explicit weight so
 * a long name or major wraps on the value side instead of shoving the label
 * out of the card.
 */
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

/**
 * Calm filled action used across the data cards. A tonal container keeps the
 * accent on the label/icon instead of painting a wall of outlined boxes;
 * [containerColor] is overridden for primary and destructive actions.
 */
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

/** A compact index of the six categories: tap a tile to scroll straight there. */
@Composable
private fun SettingsQuickNav(onJump: (Int) -> Unit) {
    AuroraCard(
        modifier = Modifier.fillMaxWidth(),
        shape = TermChinDesign.CardShape,
        tone = AuroraTone.Glass,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "دسترسی سریع",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SETTINGS_SHORTCUTS.chunked(3).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowItems.forEach { shortcut ->
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(TermChinDesign.RowShape)
                                .clickable { onJump(shortcut.index) }
                                .testTag("settings_nav_${shortcut.index}")
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                                .padding(vertical = 11.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                shortcut.icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = shortcut.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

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

private fun String.normalizeDigitsForNumber(): String = map { char ->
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
    val allCoursesWithSections = state.coursesWithSections
    val enrolledSections = state.enrolledSections
    val preferences = state.preferences
    val dataCounts = state.dataCounts
    val userMessage = state.userMessage
    val isErrorMessage = state.isErrorMessage
    val pendingBackupRestore = state.pendingBackupRestore
    // ترجیحات انتخاب واحد: منبع state واحد مشترک با صفحه برنامه‌ساز.
    val optimizationPref = state.optimizationPreference

    var showDeleteAllDialog by remember { mutableStateOf(false) }
    var showImportJsonDialog by remember { mutableStateOf(false) }
    var showImportCsvDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showExportCsvDialog by remember { mutableStateOf(false) }
    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showSemesterStartDialog by remember { mutableStateOf(false) }
    var portalFileName by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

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
                    onEvent(SettingsEvent.ReportImportFileReadFailed(e.toString(), displayName))
                }
                return@launch
            }
            withContext(Dispatchers.Main) {
                portalFileName = displayName
                if (bytes.isEmpty()) {
                    onEvent(SettingsEvent.ReportImportFileEmpty(displayName))
                } else {
                    onEvent(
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
                    onEvent(SettingsEvent.ReportImportFileReadFailed(e.toString(), displayName))
                }
                return@launch
            }
            withContext(Dispatchers.Main) {
                if (content.isBlank()) {
                    onEvent(SettingsEvent.ReportImportFileEmpty(displayName))
                } else {
                    onEvent(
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
                    onEvent(SettingsEvent.ReportImportFileReadFailed(e.toString(), displayName))
                }
                return@launch
            }
            withContext(Dispatchers.Main) {
                if (content.isBlank()) {
                    onEvent(SettingsEvent.ReportImportFileEmpty(displayName))
                } else {
                    onEvent(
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
        if (uri != null) onEvent(SettingsEvent.ExportBackupZip(uri))
    }

    // Restore picker: accept any file so .zip files served with a generic MIME
    // type still reach BackupCodec, which performs the actual validation.
    val zipRestorePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) onEvent(SettingsEvent.PrepareBackupRestore(uri))
    }

    // Runtime POST_NOTIFICATIONS (Android 13+): asked only when the student
    // turns reminders on, never at app launch. Denial leaves the switch off.
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onEvent(SettingsEvent.SetNotificationsEnabled(true))
    }

    val scrollState = rememberScrollState()
    // Top offset (in scroll content) of each category, captured from layout so
    // the quick-nav can animate straight to it without a fixed height guess.
    val sectionOffsets = remember { mutableStateMapOf<Int, Int>() }
    val jumpToSection: (Int) -> Unit = { index ->
        sectionOffsets[index]?.let { y -> scope.launch { scrollState.animateScrollTo(y) } }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .lumenCanvas()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Large title, same as every other top-level screen. The old tinted
        // banner made Settings open with a card that behaved like a header.
        PageHeader(
            title = "تنظیمات",
            subtitle = "ظاهر، تقویم، انتخاب واحد، ترم و داده‌های شما",
            modifier = Modifier.padding(top = 8.dp)
        )

        // Status / Message Alert Banner
        userMessage?.let { msg ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(TermChinDesign.ControlShape)
                    .background(
                        if (isErrorMessage) MaterialTheme.colorScheme.errorContainer
                        else MaterialTheme.colorScheme.primaryContainer
                    )
                    .padding(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (isErrorMessage) Icons.Default.Warning else Icons.Default.Info,
                        contentDescription = null,
                        tint = if (isErrorMessage) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = if (isErrorMessage) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { onEvent(SettingsEvent.DismissUserMessage) }) {
                        Text("بستن", fontSize = 11.sp)
                    }
                }
            }
        }

        SettingsQuickNav(onJump = jumpToSection)

        // ظاهر و شخصی‌سازی
        AuroraCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_section_appearance")
                .onGloballyPositioned { sectionOffsets[0] = it.positionInParent().y.toInt() },
            shape = TermChinDesign.CardShape,
            tone = AuroraTone.Glass,
            contentPadding = PaddingValues(0.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // «ظاهر و شخصی‌سازی»: عنوان، توضیح و کنترل‌های حالت نمایش و پالت.
                SettingsCategoryTitle(
                    icon = Icons.Default.Palette,
                    title = "ظاهر و شخصی‌سازی"
                )

                Text(
                    text = "حالت نمایش و پالت رنگی مورد نظر خود را برای محیط برنامه انتخاب کنید:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Dark/Light Mode Selector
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
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))

                Text(
                    text = "انتخاب پالت رنگی:",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )

                // Palette cards: gradient accent + light/dark surface preview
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


        // برنامه هفتگی
        AuroraCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_section_timetable")
                .onGloballyPositioned { sectionOffsets[1] = it.positionInParent().y.toInt() },
            shape = TermChinDesign.CardShape,
            tone = AuroraTone.Glass,
            contentPadding = PaddingValues(0.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // «برنامه هفتگی»: توضیح کوتاه و کنترل‌های نمایش جدول و هفته آموزشی.
                SettingsCategoryTitle(
                    icon = Icons.Default.ViewWeek,
                    title = "برنامه هفتگی"
                )

                Text(
                    text = "نحوه نمایش جدول هفتگی و مبنای محاسبه هفته‌های زوج و فرد:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Show Thursday Toggle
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
                            text = "با خاموش کردن، پنج‌شنبه پنهان شده و ستون روزهای شنبه تا چهارشنبه فضای بزرگ‌تری دارند.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Switch(
                        checked = preferences.showThursday,
                        onCheckedChange = { onEvent(SettingsEvent.SetShowThursday(it)) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.primary,
                            checkedTrackColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))

                // Density Selector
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
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))

                // Semester start + first-week parity: the SOLE place to manage
                // these. They drive the academic even/odd-week calculation, so
                // they live here — not in the student identity dialog.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "شروع ترم و هفته اول",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val savedStart = preferences.semesterStartEpochDay
                            ?.let { JalaliDate.fromEpochDay(it) }
                        Text(
                            text = if (savedStart != null) {
                                "شروع کلاس‌ها: ${JalaliDate.toFaDigits(savedStart.toString())} • هفتهٔ اول " +
                                    if (preferences.firstWeekIsOdd) "فرد" else "زوج"
                            } else {
                                "تاریخ شروع ترم تنظیم نشده؛ هفته زوج/فرد نامشخص می‌ماند."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    SettingsSoftButton(
                        onClick = { showSemesterStartDialog = true },
                        modifier = Modifier.testTag("semester_start_edit_button"),
                        height = 34.dp,
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("تنظیم", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // ترجیحات انتخاب واحد: همان منبع state مشترک با صفحه برنامه‌ساز.
        // هیچ ذخیره‌سازی یا منطق تازه‌ای اضافه نشده؛ فقط ورودی دیگری به
        // [state.optimizationPreference] است تا انتخاب کاربر در تمام
        // صفحات هماهنگ بماند.
        AuroraCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_section_selection")
                .onGloballyPositioned { sectionOffsets[2] = it.positionInParent().y.toInt() },
            shape = TermChinDesign.CardShape,
            tone = AuroraTone.Glass,
            contentPadding = PaddingValues(0.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SettingsCategoryTitle(
                    icon = Icons.Default.Tune,
                    title = "ترجیحات انتخاب واحد"
                )
                Text(
                    text = "معیار رتبه‌بندی برنامه‌ها در صفحه برنامه‌ساز. تغییر آن در همین‌جا یا در صفحه برنامه‌ساز، همان انتخاب واحد را به‌روز می‌کند:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                // FlowRow, not a horizontal scroller: the three criteria must
                // all be visible — the old row clipped «فشرده‌ترین روزها» at the
                // edge, which looked like a rendering bug and hid an option.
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
        }

        // اطلاعات دانشجو و ترم
        AuroraCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_section_profile")
                .onGloballyPositioned { sectionOffsets[3] = it.positionInParent().y.toInt() },
            shape = TermChinDesign.CardShape,
            tone = AuroraTone.Glass,
            contentPadding = PaddingValues(0.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // «اطلاعات دانشجو و ترم»: خلاصه پروفایل و اقدام ویرایش.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SettingsCategoryTitle(
                            icon = Icons.Default.Person,
                            title = "اطلاعات دانشجو و ترم"
                        )
                        Text(
                            text = "نام، رشته، نیم‌سال جاری و هدف تعداد واحد:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))
                    SettingsSoftButton(
                        onClick = { showEditProfileDialog = true },
                        height = 34.dp,
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("ویرایش", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // Profile Summary Card
                AuroraSurface(
                    shape = TermChinDesign.RowShape,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        val savedStart = preferences.semesterStartEpochDay
                            ?.let { JalaliDate.fromEpochDay(it) }
                        val todayEpoch = remember(todayEpochDay) { todayEpochDay }
                        val currentWeek = remember(
                            preferences.semesterStartEpochDay,
                            preferences.firstWeekIsOdd
                        ) {
                            ScheduleEngine.academicWeek(
                                todayEpoch,
                                preferences.semesterStartEpochDay,
                                preferences.firstWeekIsOdd
                            )
                        }

                        // Key/value rows share one alignment: labels live at the
                        // right edge, values at the left, and a long value wraps
                        // instead of pushing its label off the card.
                        SettingsFactRow(
                            label = "نام دانشجو:",
                            value = if (preferences.studentName.isNotBlank()) preferences.studentName else "تنظیم نشده (اختیاری)",
                            valueColor = if (preferences.studentName.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            valueWeight = FontWeight.Bold
                        )
                        SettingsFactRow(
                            label = "رشته تحصیلی:",
                            value = if (preferences.major.isNotBlank()) preferences.major else "تنظیم نشده",
                            valueColor = if (preferences.major.isNotBlank()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline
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

                        // Absence limit: label and stepper share a row, and the
                        // explanation sits underneath at full width. It used to
                        // be squeezed into the label column and wrapped to three
                        // tiny lines next to the buttons.
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "حد غیبت مجاز:",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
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
                                    modifier = Modifier.size(40.dp),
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
                                    modifier = Modifier.widthIn(min = 24.dp),
                                    textAlign = TextAlign.Center
                                )
                                OutlinedButton(
                                    onClick = {
                                        onEvent(SettingsEvent.SetAbsenceLimit(preferences.absenceLimit + 1))
                                    },
                                    enabled = preferences.absenceLimit < 20,
                                    shape = CircleShape,
                                    modifier = Modifier.size(40.dp),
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
                            text = "با رسیدن به این تعداد، هشدار نمایش داده می‌شود.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        val startDateLabel = if (savedStart != null) {
                            val weekday = ClassSession.getDayName(
                                JalaliDate.appDayIndexOfEpochDay(
                                    preferences.semesterStartEpochDay!!
                                )
                            )
                            "$weekday ${JalaliDate.toFaDigits(savedStart.toString())}"
                        } else "تنظیم نشده"
                        SettingsFactRow(
                            label = "شروع کلاس‌ها:",
                            value = startDateLabel,
                            valueColor = if (savedStart != null) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.outline
                        )
                        SettingsFactRow(
                            label = "هفته جاری آموزشی:",
                            value = when {
                                preferences.semesterStartEpochDay == null -> "تنظیم نشده"
                                currentWeek == null -> "ترم هنوز شروع نشده"
                                else -> "هفتهٔ ${JalaliDate.toFaDigits(currentWeek.number)}، ${currentWeek.parity.titleFa}"
                            },
                            valueColor = if (currentWeek != null) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline,
                            valueWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }


        // یادآوری‌ها و ویجت‌ها: یادآوری کلاس و امتحان + راهنمای ویجت صفحه اصلی
        AuroraCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_section_notifications"),
            shape = TermChinDesign.CardShape,
            tone = AuroraTone.Glass,
            contentPadding = PaddingValues(0.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SettingsCategoryTitle(
                    icon = Icons.Default.Notifications,
                    title = "یادآوری‌ها و ویجت"
                )
                Text(
                    text = "یادآوری کلاس‌ها و امتحان‌ها فقط روی همین دستگاه و بدون اینترنت نمایش داده می‌شود.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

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
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "پیش از شروع کلاس و امتحان، و شب قبل از امتحان اطلاع بده",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = preferences.notificationsEnabled,
                        onCheckedChange = { enabled ->
                            if (!enabled) {
                                onEvent(SettingsEvent.SetNotificationsEnabled(false))
                            } else {
                                val needsRuntimePermission =
                                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.POST_NOTIFICATIONS
                                        ) != PackageManager.PERMISSION_GRANTED
                                if (needsRuntimePermission) {
                                    notificationPermissionLauncher.launch(
                                        Manifest.permission.POST_NOTIFICATIONS
                                    )
                                } else {
                                    onEvent(SettingsEvent.SetNotificationsEnabled(true))
                                }
                            }
                        },
                        modifier = Modifier.testTag("notifications_switch")
                    )
                }

                if (preferences.notificationsEnabled &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !ReminderNotifications.hasNotificationPermission(context)
                ) {
                    Text(
                        text = "اجازهٔ نمایش اعلان‌ها برای ترم‌چین در تنظیمات سیستم فعال نیست؛ تا فعال نشود یادآوری‌ها نمایش داده نمی‌شوند.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Text(
                    text = "زمان یادآوری پیش از شروع کلاس یا امتحان:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
                            modifier = Modifier.testTag("reminder_lead_${minutes}_chip"),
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

                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                Text(
                    text = "ویجت صفحهٔ اصلی: «ترم‌چین — کلاس بعدی» (ساعت و نام درس بعدی) و «ترم‌چین — برنامه امروز» (فهرست کلاس‌های امروز). برای افزودن، روی صفحهٔ اصلی گوشی نگه دارید و از بخش «ویجت‌ها» یکی را انتخاب کنید.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("widget_hint_text")
                )
            }
        }

        // مدیریت داده‌ها — ورود، پشتیبان و پاک‌سازی در یک گروه روشن.
        SettingsGroupHeader(
            title = "مدیریت داده‌ها",
            subtitle = "ورود، خروجی، اشتراک‌گذاری و پاک‌سازی اطلاعات آفلاین",
            modifier = Modifier.testTag("settings_group_data")
        )
        AuroraCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_section_import")
                .onGloballyPositioned { sectionOffsets[4] = it.positionInParent().y.toInt() },
            shape = TermChinDesign.CardShape,
            tone = AuroraTone.Glass,
            contentPadding = PaddingValues(0.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // «مدیریت داده‌ها — ورود اطلاعات»: ورود آفلاین کاتالوگ از فایل یا متن.
                SettingsCategoryTitle(
                    icon = Icons.Default.CloudDownload,
                    title = "ورود اطلاعات"
                )
                Text(
                    text = "می‌توانید کاتالوگ دروس را کاملاً آفلاین وارد کنید. فایل را انتخاب کنید یا متن را بچسبانید:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SettingsSoftButton(
                        onClick = { jsonFilePicker.launch("application/json") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("import_json_button"),
                        height = 40.dp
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
                        onClick = { csvFilePicker.launch("text/*") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("import_csv_button"),
                        height = 40.dp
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
                        onClick = { showImportJsonDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("paste_json_button"),
                        height = 38.dp
                    ) {
                        Icon(Icons.Default.DataObject, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("چسباندن JSON", fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    SettingsSoftButton(
                        onClick = { showImportCsvDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("paste_csv_button"),
                        height = 38.dp
                    ) {
                        Icon(Icons.Default.TableView, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("چسباندن CSV", fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                    onClick = { portalFilePicker.launch("*/*") },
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
        }

        // مدیریت داده‌ها — خروجی و پشتیبان
        AuroraCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_section_export"),
            shape = TermChinDesign.CardShape,
            tone = AuroraTone.Glass,
            contentPadding = PaddingValues(0.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // «مدیریت داده‌ها — خروجی و پشتیبان»: خروجی JSON و اشتراک برنامه هفتگی.
                SettingsCategoryTitle(
                    icon = Icons.Default.FileDownload,
                    title = "خروجی و پشتیبان"
                )
                Text(
                    text = "برای پشتیبان‌گیری کامل (دروس، برنامه، جزوات و پیوست‌ها، سوابق، ترم‌های پایان‌یافته و تنظیمات) از «پشتیبان ZIP» استفاده کنید. خروجی JSON یا CSV فقط کاتالوگ دروس و گروه‌ها را بدون فایل‌های پیوست ذخیره می‌کند.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SettingsSoftButton(
                        onClick = {
                            zipBackupLauncher.launch(
                                "TermChin-backup-${BuildConfig.VERSION_NAME}.zip"
                            )
                        },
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
                        onClick = { zipRestorePicker.launch("*/*") },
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
                        onClick = { showExportDialog = true },
                        modifier = Modifier.weight(1f),
                        height = 42.dp
                    ) {
                        Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("خروجی JSON", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }

                    SettingsSoftButton(
                        onClick = { showExportCsvDialog = true },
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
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
                        modifier = Modifier.weight(1f),
                        height = 42.dp,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("اشتراک برنامه", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // مدیریت داده‌ها — پاک‌سازی داده‌ها
        AuroraCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_section_cleanup"),
            shape = TermChinDesign.CardShape,
            tone = AuroraTone.Glass,
            contentPadding = PaddingValues(0.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // «مدیریت داده‌ها — پاک‌سازی»: خالی‌کردن برنامه هفتگی و حذف کامل داده‌ها.
                SettingsCategoryTitle(
                    icon = Icons.Default.CleaningServices,
                    title = "پاک‌سازی داده‌ها"
                )
                Text(
                    text = "برنامه هفتگی را بدون حذف دروس خالی کنید، یا با انتخاب دقیق مشخص کنید کدام داده‌ها پاک شوند:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Clear Schedule Only
                SettingsSoftButton(
                    onClick = { onEvent(SettingsEvent.ClearScheduleOnly) },
                    modifier = Modifier.fillMaxWidth(),
                    height = 42.dp
                ) {
                    Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("خالی کردن برنامه هفتگی (حفظ لیست دروس)", fontWeight = FontWeight.SemiBold)
                }
                Text(
                    text = "جزوات حذف نمی‌شوند، اما تا زمان نهایی‌کردن دوبارهٔ درس‌ها در بخش جزوات نمایش داده نخواهند شد.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                // Advanced, explicitly scoped deletion (replaces the old
                // single "delete everything" button). Tonal error instead of a
                // full-bleed red slab: still unmistakably destructive, but the
                // screen keeps its calm surface until the confirmation dialog.
                SettingsSoftButton(
                    onClick = { showDeleteAllDialog = true },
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
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // درباره و اطلاعات برنامه: نسخه واقعی بیلد و راهنمای کوتاه استفاده.
        AuroraCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_section_about")
                .onGloballyPositioned { sectionOffsets[5] = it.positionInParent().y.toInt() },
            shape = TermChinDesign.CardShape,
            tone = AuroraTone.Glass,
            contentPadding = PaddingValues(0.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SettingsCategoryTitle(
                    icon = Icons.Default.Info,
                    title = "دربارهٔ برنامه"
                )
                Text(
                    text = "ترم‌چین کاملاً آفلاین است: کاتالوگ دروس را از فایل پرتال یا نمونه وارد کنید، درس‌ها را از صفحه «دروس» به «دروس من» اضافه کنید و از صفحه «برنامه‌ساز» بهترین ترکیب گروه‌ها را بسازید.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                // App version footer: proves which exact build is installed.
                // If latest changes are missing, compare GIT_SHA with GitHub commit.
                AuroraSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = TermChinDesign.RowShape,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = null
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "ترم‌چین",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "نسخهٔ ${JalaliDate.toFaDigits(BuildConfig.VERSION_NAME)} (${JalaliDate.toFaDigits(BuildConfig.VERSION_CODE)})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "بیلد ${BuildConfig.GIT_SHA} • ${BuildConfig.BUILD_TIME.substringBefore('T')}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }

    // Advanced deletion dialog: explicit per-domain selection.
    if (showDeleteAllDialog) {
        AdvancedDeleteDialog(
            counts = dataCounts,
            hasProfile = preferences.studentName.isNotBlank() || preferences.major.isNotBlank(),
            onDismiss = { showDeleteAllDialog = false },
            onConfirm = { selection ->
                onEvent(SettingsEvent.DeleteSelectedData(selection))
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
                onEvent(SettingsEvent.ImportData(content, isJson = true, clearExisting = clearExisting))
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
                onEvent(SettingsEvent.ImportData(content, isJson = false, clearExisting = clearExisting))
                showImportCsvDialog = false
            }
        )
    }

    // Export Dialog (JSON): the shared ExportTextDialog below guarantees the
    // same RTL-first layout and button order as the CSV dialog.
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

    // Export CSV Dialog: same rows the CSV importer accepts, so a backup
    // taken here re-imports through «ورود فایل CSV» without edits.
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
            onDismiss = { onEvent(SettingsEvent.CancelBackupRestore) },
            onConfirm = { onEvent(SettingsEvent.ConfirmBackupRestore) }
        )
    }

    // Edit Student Profile Dialog (identity only: semester start lives in
    // «برنامه هفتگی» with its own dedicated dialog below).
    if (showEditProfileDialog) {
        EditProfileDialog(
            initialName = preferences.studentName,
            initialMajor = preferences.major,
            initialSemester = preferences.semesterName,
            initialCreditTarget = preferences.creditTarget,
            onDismiss = { showEditProfileDialog = false },
            onSave = { name, major, semester, target ->
                onEvent(SettingsEvent.SetStudentProfile(name, major, semester))
                onEvent(SettingsEvent.SetCreditTarget(target))
                showEditProfileDialog = false
            }
        )
    }

    // Semester start dialog: the sole editor of the even/odd-week basis.
    // Same DataStore keys, same ViewModel setters — only the UI path moved.
    if (showSemesterStartDialog) {
        val savedStart = preferences.semesterStartEpochDay?.let { JalaliDate.fromEpochDay(it) }
        EditSemesterStartDialog(
            initialSemesterStart = savedStart?.toString() ?: "",
            initialFirstWeekIsOdd = preferences.firstWeekIsOdd,
            onDismiss = { showSemesterStartDialog = false },
            onSave = { semesterStart, firstWeekIsOdd ->
                onEvent(
                    SettingsEvent.SetSemesterStartEpochDay(
                        semesterStart?.let { JalaliDate.toEpochDay(it.year, it.month, it.day) }
                    )
                )
                onEvent(SettingsEvent.SetFirstWeekIsOdd(firstWeekIsOdd))
                showSemesterStartDialog = false
            }
        )
    }
}

/**
 * Single implementation behind the JSON and CSV export dialogs, so their
 * layout, direction and button order can never drift apart.
 *
 * RTL-stability contract (no delays, no masking animations, no state hacks):
 * - Content layer: an explicit RTL provider, so title/buttons are RTL from
 *   the very first composition whatever the call-site context is.
 * - Window layer: a Compose Dialog owns a separate Window whose decor
 *   direction is resolved by the system locale (often LTR), while the app
 *   forces RTL content — that mismatch is what made the dialog visibly jump
 *   sides right after opening. The decor direction is pinned to RTL on window
 *   attach (i.e. before the first draw), synchronously with the dialog
 *   lifecycle.
 * - Data layer: JSON/CSV are LTR machine formats, so the preview renders LTR
 *   (bidi can never reorder the data visually). Copy still uses the raw
 *   [bodyText] string, never the rendered glyphs.
 */
@Composable
internal fun ExportTextDialog(
    title: String,
    bodyText: String,
    copyTestTag: String,
    onDismiss: () -> Unit,
    onCopy: () -> Unit
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        val view = LocalView.current
        DisposableEffect(view) {
            fun pinDialogWindowRtl(v: View) {
                var parent = v.parent
                while (parent != null) {
                    if (parent is DialogWindowProvider) {
                        parent.window?.decorView?.layoutDirection = View.LAYOUT_DIRECTION_RTL
                        break
                    }
                    parent = parent.parent
                }
            }
            // Recomposition path: already attached, pin in the same frame.
            if (view.isAttachedToWindow) pinDialogWindowRtl(view)
            // First-show path: the window attaches after Dialog.show(), still
            // before its first draw.
            val attachListener = object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) = pinDialogWindowRtl(v)
                override fun onViewDetachedFromWindow(v: View) = Unit
            }
            view.addOnAttachStateChangeListener(attachListener)
            onDispose { view.removeOnAttachStateChangeListener(attachListener) }
        }
        AlertDialog(
            onDismissRequest = onDismiss,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold)
                )
            },
            text = {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(300.dp)
                            .clip(TermChinDesign.ChipShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .verticalScroll(rememberScrollState())
                            .padding(8.dp)
                    ) {
                        Text(
                            text = bodyText,
                            textAlign = TextAlign.Start,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp
                            ),
                            modifier = Modifier.testTag("export_preview_text")
                        )
                    }
                }
            },
            confirmButton = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onCopy,
                        modifier = Modifier.testTag(copyTestTag)
                    ) {
                        Text("کپی")
                    }
                    TextButton(onClick = onDismiss) {
                        Text("بستن")
                    }
                }
            }
        )
    }
}

@Composable
internal fun BackupRestoreConfirmDialog(
    archive: BackupArchive,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val counts = archive.manifest.counts
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.testTag("restore_backup_dialog"),
        title = {
            Text(
                text = "بازیابی کامل از فایل پشتیبان",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "با تأیید، تمام داده‌های فعلی برنامه با محتوای این فایل ZIP جایگزین می‌شوند. این عملیات قابل بازگشت نیست.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                AuroraSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = TermChinDesign.RowShape,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = null
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        BackupCountLine("دروس", counts.courses)
                        BackupCountLine("گروه‌ها", counts.sections)
                        BackupCountLine("جلسات", counts.sessions)
                        BackupCountLine("جزوات", counts.documents)
                        BackupCountLine("پیوست‌ها", counts.attachments)
                        BackupCountLine("دروس پاس‌شده", counts.passedCourses)
                        BackupCountLine("حضور و غیاب", counts.attendanceRecords)
                        BackupCountLine("ترم‌های پایان‌یافته", counts.academicTerms)
                    }
                }
                if (archive.manifest.appVersion.isNotBlank()) {
                    Text(
                        text = "ساخته‌شده با نسخهٔ ${JalaliDate.toFaDigits(archive.manifest.appVersion)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                modifier = Modifier.testTag("restore_backup_confirm_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text("جای‌گزینی داده‌ها")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("restore_backup_cancel_button")
            ) {
                Text("انصراف")
            }
        }
    )
}

@Composable
private fun BackupCountLine(label: String, value: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = JalaliDate.toFaDigits(value.toString()),
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun ImportTextDialog(
    title: String,
    placeholder: String,
    onDismiss: () -> Unit,
    onImport: (content: String, clearExisting: Boolean) -> Unit
) {
    var text by remember { mutableStateOf("") }
    var clearExisting by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(text = title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = {
                        Text(
                            placeholder,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = clearExisting,
                        onCheckedChange = { clearExisting = it }
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "پاک کردن دروس قبلی پیش از بارگذاری",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onImport(text, clearExisting) },
                enabled = text.isNotBlank()
            ) {
                Text("تأیید و بارگذاری")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("انصراف")
            }
        }
    )
}

@Composable
internal fun EditProfileDialog(
    initialName: String,
    initialMajor: String,
    initialSemester: String,
    initialCreditTarget: Int,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        major: String,
        semester: String,
        target: Int
    ) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var major by remember { mutableStateOf(initialMajor) }
    var semester by remember { mutableStateOf(initialSemester) }
    var creditTarget by remember { mutableStateOf(initialCreditTarget.toString()) }
    var creditTargetError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = "ویرایش اطلاعات دانشجو",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("نام و نام خانوادگی") },
                    placeholder = { Text("مثلاً: زهرا محمدی") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = major,
                    onValueChange = { major = it },
                    label = { Text("رشته تحصیلی") },
                    placeholder = { Text("مثلاً: مهندسی کامپیوتر") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = semester,
                    onValueChange = { semester = it },
                    label = { Text("نیم‌سال تحصیلی") },
                    placeholder = { Text("مثلاً: نیم‌سال اول ۱۴۰۳-۱۴۰۴") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = creditTarget,
                    onValueChange = { input ->
                        if (input.all { it.isDigit() } && input.length <= 2) {
                            creditTarget = input
                            creditTargetError = null
                        }
                    },
                    label = { Text("سقف واحد هدف (ترم)") },
                    placeholder = { Text("۲۰") },
                    singleLine = true,
                    isError = creditTargetError != null,
                    supportingText = { creditTargetError?.let { Text(it) } },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val targetInt = creditTarget.normalizeDigitsForNumber().toIntOrNull()
                    if (targetInt == null || targetInt !in 1..24) {
                        creditTargetError = "سقف واحد باید عددی بین ۱ تا ۲۴ باشد."
                        return@Button
                    }
                    onSave(name, major, semester, targetInt)
                }
            ) {
                Text("ذخیره")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("انصراف")
            }
        }
    )
}

/**
 * Sole editor of the semester start date and first-week parity. These drive
 * the academic even/odd-week calculation (timetable, schedule engine), so
 * they live in «برنامه هفتگی» — not in the student identity dialog.
 * An invalid date blocks saving and shows an inline error; it is never
 * persisted.
 */
@Composable
internal fun EditSemesterStartDialog(
    initialSemesterStart: String,
    initialFirstWeekIsOdd: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        semesterStart: JalaliYmd?,
        firstWeekIsOdd: Boolean
    ) -> Unit
) {
    var semesterStartInput by remember { mutableStateOf(initialSemesterStart) }
    var semesterStartError by remember { mutableStateOf<String?>(null) }
    var firstWeekIsOdd by remember { mutableStateOf(initialFirstWeekIsOdd) }
    val parsedStart = remember(semesterStartInput) {
        semesterStartInput.takeIf { it.isNotBlank() }?.let { JalaliDate.parse(it) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = "شروع ترم و هفته اول",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "مبنای محاسبه هفته‌های زوج و فرد در جدول برنامه و برنامه‌ساز:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = semesterStartInput,
                    onValueChange = {
                        semesterStartInput = it
                        semesterStartError = null
                    },
                    label = { Text("تاریخ شروع کلاس‌ها (شمسی)") },
                    placeholder = { Text("مثلاً: ۱۴۰۴/۰۷/۰۵") },
                    singleLine = true,
                    isError = semesterStartError != null,
                    supportingText = {
                        when {
                            semesterStartError != null -> Text(semesterStartError!!)
                            parsedStart != null -> {
                                val epoch = JalaliDate.toEpochDay(
                                    parsedStart.year, parsedStart.month, parsedStart.day
                                )!!
                                val weekday = ClassSession.getDayName(
                                    JalaliDate.appDayIndexOfEpochDay(epoch)
                                )
                                Text("✓ $weekday، ${parsedStart}")
                            }
                            semesterStartInput.isNotBlank() -> Text("قالب درست: سال/ماه/روز، مثل ۱۴۰۴/۰۷/۰۵")
                            else -> Text("خالی بماند یعنی هفته زوج/فرد نامشخص می‌ماند.")
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("semester_start_input")
                )

                Text(
                    text = "هفته اول ترم:",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = firstWeekIsOdd,
                        onClick = { firstWeekIsOdd = true },
                        label = { Text("هفته فرد", fontSize = 11.5.sp) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = !firstWeekIsOdd,
                        onClick = { firstWeekIsOdd = false },
                        label = { Text("هفته زوج", fontSize = 11.5.sp) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (semesterStartInput.isNotBlank() && parsedStart == null) {
                        semesterStartError = "تاریخ معتبر نیست (مثلاً ۱۴۰۴/۰۷/۰۵)."
                        return@Button
                    }
                    onSave(parsedStart, firstWeekIsOdd)
                },
                modifier = Modifier.testTag("semester_start_save_button")
            ) {
                Text("ذخیره")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("انصراف")
            }
        }
    )
}

/**
 * One selectable palette card: theme name, gradient accent dot (ticked when
 * selected) and a miniature light/dark surface preview, so the chosen theme
 * reads clearly without switching theme mode first.
 */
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
        border = androidx.compose.foundation.BorderStroke(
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

/** Tiny strip: a mode's surface carrying its primary/secondary/tertiary dots. */
@Composable
private fun PaletteModePreview(scheme: ColorScheme) {
    AuroraSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = TermChinDesign.MicroShape,
        color = scheme.surface,
        border = androidx.compose.foundation.BorderStroke(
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
