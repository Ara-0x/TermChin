package ir.courseplanner.app.ui.presentation.settings

import android.net.Uri
import ir.courseplanner.app.data.backup.BackupArchive
import ir.courseplanner.app.data.model.CourseWithSections
import ir.courseplanner.app.data.model.DataCounts
import ir.courseplanner.app.data.model.DataDeletionSelection
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.data.preferences.AppColorTheme
import ir.courseplanner.app.data.preferences.ThemeMode
import ir.courseplanner.app.data.preferences.TimetableDensity
import ir.courseplanner.app.data.preferences.UserPreferences
import ir.courseplanner.app.engine.OptimizationPreference
import ir.courseplanner.app.ui.mvi.UiEvent
import ir.courseplanner.app.ui.mvi.UiState

/** Immutable snapshot for the settings hub: appearance, data, profile, backups. */
data class SettingsUiState(
    val coursesWithSections: List<CourseWithSections> = emptyList(),
    val enrolledSections: List<SectionWithDetails> = emptyList(),
    val preferences: UserPreferences = UserPreferences(),
    val dataCounts: DataCounts = DataCounts(),
    val userMessage: String? = null,
    val isErrorMessage: Boolean = false,
    val pendingBackupRestore: BackupArchive? = null,
    val optimizationPreference: OptimizationPreference = OptimizationPreference.BALANCED,
) : UiState

/** Every intent the settings screen can send upward. */
sealed interface SettingsEvent : UiEvent {
    data class SetThemeMode(val mode: ThemeMode) : SettingsEvent
    data class SetColorTheme(val theme: AppColorTheme) : SettingsEvent
    data class SetShowThursday(val show: Boolean) : SettingsEvent
    data class SetTimetableDensity(val density: TimetableDensity) : SettingsEvent
    data class SetSemesterStartEpochDay(val epochDay: Long?) : SettingsEvent
    data class SetFirstWeekIsOdd(val firstWeekIsOdd: Boolean) : SettingsEvent
    data class SetSemesterWeeks(val weeks: Int) : SettingsEvent
    data class SetOptimizationPreference(val preference: OptimizationPreference) : SettingsEvent
    data class SetAbsenceLimit(val limit: Int) : SettingsEvent
    data class SetNotificationsEnabled(val enabled: Boolean) : SettingsEvent
    data class SetReminderLeadMinutes(val minutes: Int) : SettingsEvent
    data class SetExamReminder7Days(val enabled: Boolean) : SettingsEvent
    data class SetExamReminder3Days(val enabled: Boolean) : SettingsEvent
    data class SetExamReminder1Day(val enabled: Boolean) : SettingsEvent
    data class SetExamRegistrationReminderEnabled(val enabled: Boolean) : SettingsEvent
    data class SetQuietHoursEnabled(val enabled: Boolean) : SettingsEvent
    data class SetQuietHoursStartMinutes(val minutes: Int) : SettingsEvent
    data class SetQuietHoursEndMinutes(val minutes: Int) : SettingsEvent
    data class SetNotificationSoundEnabled(val enabled: Boolean) : SettingsEvent
    data class SetNotificationVibrationEnabled(val enabled: Boolean) : SettingsEvent
    data class SetClassNotificationsEnabled(val enabled: Boolean) : SettingsEvent
    data class SetClassNotifyOnTimetableChange(val enabled: Boolean) : SettingsEvent
    data class SetExamNotificationsEnabled(val enabled: Boolean) : SettingsEvent
    data class SetAttendanceNotificationsEnabled(val enabled: Boolean) : SettingsEvent
    data class SetAttendanceMissingRecordReminderEnabled(val enabled: Boolean) : SettingsEvent
    data class SetAttendanceAbsenceLimitReminderEnabled(val enabled: Boolean) : SettingsEvent
    data class SetSemesterNotificationsEnabled(val enabled: Boolean) : SettingsEvent
    data class SetSemesterMilestoneReminderEnabled(val enabled: Boolean) : SettingsEvent
    data class SetSemesterMissingExamReminderEnabled(val enabled: Boolean) : SettingsEvent
    data class SetStudentProfile(
        val name: String,
        val major: String,
        val semester: String,
    ) : SettingsEvent
    data class SetCreditTarget(val target: Int) : SettingsEvent

    data class ReportImportFileReadFailed(
        val detail: String,
        val displayName: String? = null,
    ) : SettingsEvent

    data class ReportImportFileEmpty(val displayName: String? = null) : SettingsEvent
    data class ImportPortalBytes(
        val bytes: ByteArray,
        val displayName: String?,
        val clearExisting: Boolean = false,
    ) : SettingsEvent

    data class ImportData(
        val content: String,
        val isJson: Boolean,
        val clearExisting: Boolean,
    ) : SettingsEvent

    data class ExportBackupZip(val uri: Uri) : SettingsEvent
    data class PrepareBackupRestore(val uri: Uri) : SettingsEvent
    data object CancelBackupRestore : SettingsEvent
    data object ConfirmBackupRestore : SettingsEvent

    data object ClearScheduleOnly : SettingsEvent
    data object ResetPreferences : SettingsEvent
    data class DeleteSelectedData(val selection: DataDeletionSelection) : SettingsEvent
    data object DismissUserMessage : SettingsEvent
}
