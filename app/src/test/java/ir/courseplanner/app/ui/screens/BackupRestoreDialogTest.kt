package ir.courseplanner.app.ui.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import ir.courseplanner.app.data.backup.BackupArchive
import ir.courseplanner.app.data.backup.BackupCounts
import ir.courseplanner.app.data.backup.BackupData
import ir.courseplanner.app.data.backup.BackupManifest
import ir.courseplanner.app.data.preferences.UserPreferences
import ir.courseplanner.app.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Contract tests for the explicit full-restore confirmation dialog: archive
 * counts are shown in Persian digits, confirm replaces data, cancel only
 * dismisses.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [34])
class BackupRestoreDialogTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun archive(): BackupArchive = BackupArchive(
        manifest = BackupManifest(
            appVersion = "2.22.0",
            counts = BackupCounts(
                courses = 11,
                sections = 12,
                sessions = 13,
                documents = 14,
                attachments = 15,
                passedCourses = 16,
                attendanceRecords = 17,
                academicTerms = 18,
                archivedCourses = 19
            )
        ),
        data = BackupData(),
        preferences = UserPreferences()
    )

    @Test
    fun `dialog shows archive counts and invokes confirm`() {
        var confirmed = 0
        var dismissed = 0
        composeTestRule.setContent {
            MyApplicationTheme {
                BackupRestoreConfirmDialog(
                    archive = archive(),
                    onDismiss = { dismissed++ },
                    onConfirm = { confirmed++ }
                )
            }
        }

        composeTestRule.onNodeWithTag("restore_backup_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithText("بازیابی کامل از فایل پشتیبان").assertIsDisplayed()
        composeTestRule.onNodeWithText("دروس").assertIsDisplayed()
        composeTestRule.onNodeWithText("دروس پاس‌شده").assertIsDisplayed()
        composeTestRule.onNodeWithText("۱۱").assertIsDisplayed()
        composeTestRule.onNodeWithText("۱۲").assertIsDisplayed()
        composeTestRule.onNodeWithText("۱۳").assertIsDisplayed()
        composeTestRule.onNodeWithText("۱۴").assertIsDisplayed()
        composeTestRule.onNodeWithText("۱۵").assertIsDisplayed()
        composeTestRule.onNodeWithText("۱۶").assertIsDisplayed()
        composeTestRule.onNodeWithText("۱۷").assertIsDisplayed()
        composeTestRule.onNodeWithText("۱۸").assertIsDisplayed()
        composeTestRule.onNodeWithText("ساخته‌شده با نسخهٔ ۲.۲۲.۰").assertIsDisplayed()

        composeTestRule.onNodeWithTag("restore_backup_confirm_button").performClick()
        assertEquals(1, confirmed)
        assertEquals(0, dismissed)
    }

    @Test
    fun `dialog cancel button invokes dismiss without confirming`() {
        var confirmed = 0
        var dismissed = 0
        composeTestRule.setContent {
            MyApplicationTheme {
                BackupRestoreConfirmDialog(
                    archive = archive(),
                    onDismiss = { dismissed++ },
                    onConfirm = { confirmed++ }
                )
            }
        }

        composeTestRule.onNodeWithTag("restore_backup_cancel_button").performClick()
        assertEquals(0, confirmed)
        assertEquals(1, dismissed)
    }
}
