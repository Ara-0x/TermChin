package ir.courseplanner.app.ui.screens

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import ir.courseplanner.app.data.local.AppDatabase
import ir.courseplanner.app.data.preferences.PreferencesManager
import ir.courseplanner.app.data.repository.CourseRepository
import ir.courseplanner.app.notifications.AppNotification
import ir.courseplanner.app.notifications.DeliveryStatus
import ir.courseplanner.app.notifications.NotificationCategory
import ir.courseplanner.app.notifications.NotificationDeepLinks
import ir.courseplanner.app.notifications.NotificationHistoryStore
import ir.courseplanner.app.ui.AppDestination
import ir.courseplanner.app.ui.CoursePlannerViewModel
import ir.courseplanner.app.ui.cancelForTest
import ir.courseplanner.app.ui.theme.MyApplicationTheme
import ir.courseplanner.app.util.EpochTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Notification Center UI + deep-link navigation contract. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
@kotlin.OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class NotificationCenterUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var db: AppDatabase
    private lateinit var viewModel: CoursePlannerViewModel
    private lateinit var collectorScope: CoroutineScope

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val context = ApplicationProvider.getApplicationContext<Application>()
        NotificationHistoryStore.get(context).clear()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repository = CourseRepository(
            db,
            db.courseDao(),
            db.sectionDao(),
            db.documentDao(),
            db.passedCourseDao(),
            db.attendanceDao()
        )
        viewModel = CoursePlannerViewModel(
            application = context,
            repository = repository,
            preferencesManager = PreferencesManager(context)
        )
        collectorScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        collectorScope.launch { viewModel.examsUiState.collect { } }
        collectorScope.launch { viewModel.selectedDocCourseId.collect { } }
        collectorScope.launch { viewModel.currentDestination.collect { } }
    }

    @After
    fun tearDown() {
        collectorScope.cancel()
        if (::viewModel.isInitialized) viewModel.cancelForTest()
        Dispatchers.resetMain()
        db.close()
    }

    private fun sample(timestamp: Long, id: String, category: NotificationCategory, read: Boolean = false) =
        AppNotification(
            id = id,
            category = category,
            title = "عنوان $id",
            message = "پیام $id",
            timestampMillis = timestamp,
            isRead = read,
            deliveryStatus = DeliveryStatus.DELIVERED,
            deepLink = NotificationDeepLinks.SCHEDULE
        )

    @Test
    fun notificationCenterFiltersGroupsMarksAndOpens() {
        val now = EpochTime.localDateTimeMillis(20_001L, 12 * 60)
        val yesterday = EpochTime.localDateTimeMillis(20_000L, 12 * 60)
        val todayItem = sample(now - 60_000L, "today", NotificationCategory.CLASS)
        val examItem = sample(now - 120_000L, "exam", NotificationCategory.EXAM)
        val oldItem = sample(yesterday, "old", NotificationCategory.ATTENDANCE)
        val items = listOf(todayItem, examItem, oldItem)
        val opened = mutableListOf<AppNotification>()
        val read = mutableListOf<String>()
        var markAll = 0
        var cleared = 0

        composeTestRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MyApplicationTheme {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        NotificationCenterContent(
                            notifications = items,
                            nowMillis = now,
                            onBack = {},
                            onOpen = { opened.add(it) },
                            onMarkRead = { read.add(it) },
                            onMarkAllRead = { markAll++ },
                            onClear = { cleared++ }
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("notifications_center_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("notification_item_today").assertIsDisplayed()
        composeTestRule.onNodeWithTag("notification_item_exam").assertIsDisplayed()
        // Group headers group by local day.
        composeTestRule.onNodeWithTag("notification_group_امروز").assertIsDisplayed()

        // Category filter shows only exams.
        composeTestRule.onNodeWithTag("notification_filter_EXAM").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("notification_item_exam").assertIsDisplayed()
        composeTestRule.onNodeWithTag("notification_item_today").assertDoesNotExist()
        composeTestRule.onNodeWithTag("notification_filter_ALL").performClick()
        composeTestRule.waitForIdle()

        // Opening an unread item marks it read and navigates via deep link callback.
        composeTestRule.onNodeWithTag("notification_item_today").performClick()
        composeTestRule.waitForIdle()
        assertTrue(read.contains("today"))
        assertEquals(todayItem, opened.single())

        composeTestRule.onNodeWithTag("notifications_mark_all_read_button").performClick()
        composeTestRule.onNodeWithTag("notifications_clear_button").performClick()
        assertEquals(1, markAll)
        assertEquals(1, cleared)
    }

    @Test
    fun notificationCenterShowsEmptyState() {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MyApplicationTheme {
                    NotificationCenterContent(
                        notifications = emptyList(),
                        nowMillis = 20_001L * 86_400_000L,
                        onBack = {},
                        onOpen = {},
                        onMarkRead = {},
                        onMarkAllRead = {},
                        onClear = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("notifications_empty_state").assertIsDisplayed()
    }

    @Test
    fun notificationDeepLinksRouteToSpecificDestinationsAndMarkRead() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val store = NotificationHistoryStore.get(context)
        val item = sample(System.currentTimeMillis(), "deep-1", NotificationCategory.EXAM)
            .copy(id = "deep-1", deepLink = NotificationDeepLinks.SCHEDULE)
        store.add(item)

        viewModel.openNotificationCenter()
        assertEquals(AppDestination.NOTIFICATIONS, viewModel.currentDestination.value)

        viewModel.openNotification(item)
        assertEquals(AppDestination.SCHEDULE, viewModel.currentDestination.value)
        assertTrue(store.notifications.value.first { it.id == "deep-1" }.isRead)

        viewModel.handleNotificationDeepLink(NotificationDeepLinks.ATTENDANCE)
        assertEquals(AppDestination.ATTENDANCE, viewModel.currentDestination.value)

        viewModel.handleNotificationDeepLink(NotificationDeepLinks.EXAM_ADD)
        assertEquals(AppDestination.EXAMS, viewModel.currentDestination.value)
        composeTestRule.waitForIdle()
        assertNotNull("Add-exam deep link should open the exam form", viewModel.examsUiState.value.form)

        viewModel.handleNotificationDeepLink(NotificationDeepLinks.exam(12))
        assertEquals(AppDestination.EXAMS, viewModel.currentDestination.value)
        composeTestRule.waitForIdle()
        assertEquals(12L, viewModel.examsUiState.value.detailsExamId)

        viewModel.handleNotificationDeepLink(NotificationDeepLinks.course(7))
        assertEquals(AppDestination.DOCUMENTS, viewModel.currentDestination.value)
        assertEquals(7L, viewModel.selectedDocCourseId.value)

        viewModel.markAllNotificationsRead()
        assertTrue(store.notifications.value.all { it.isRead })
        viewModel.clearNotificationHistory()
        assertTrue(store.notifications.value.isEmpty())
    }
}
