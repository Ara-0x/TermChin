package ir.courseplanner.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import ir.courseplanner.app.ui.AppDestination
import ir.courseplanner.app.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Contract for the premium floating bottom navigation: all five destinations
 * render with stable tags/labels in RTL order, taps route to the right
 * destination and never re-trigger the current one, the active capsule follows
 * the selection, touch targets stay comfortable on small screens, the bar is
 * width-capped on large screens, and Scaffold content is not obscured.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
@OptIn(ExperimentalTestApi::class)
class TermChinBottomBarTest {

    /** Mirrors the platform's animation-scale control (1 = normal, 0 = reduced motion). */
    private class TestMotionDurationScale(override var scaleFactor: Float = 1f) :
        MotionDurationScale

    private val motionDurationScale = TestMotionDurationScale()

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>(motionDurationScale)

    private val tagToDestination = mapOf(
        "nav_item_home" to AppDestination.HOME,
        "nav_item_courses" to AppDestination.COURSES,
        "nav_item_schedule" to AppDestination.SCHEDULE,
        "nav_item_exams" to AppDestination.EXAMS,
        "nav_item_settings" to AppDestination.SETTINGS
    )

    private fun setStatefulBar(
        initial: AppDestination = AppDestination.HOME,
        onNavigate: (AppDestination) -> Unit = {}
    ) {
        composeTestRule.setContent {
            var current by remember { mutableStateOf(initial) }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MyApplicationTheme {
                    TermChinBottomBar(
                        current = current,
                        onNavigate = {
                            onNavigate(it)
                            current = it
                        }
                    )
                }
            }
        }
    }

    private fun setStaticBar(current: AppDestination = AppDestination.HOME) {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MyApplicationTheme {
                    TermChinBottomBar(current = current, onNavigate = {})
                }
            }
        }
    }

    @Test
    fun allFiveDestinationsAreVisibleInRtlOrder() {
        setStaticBar()

        composeTestRule.onNodeWithTag("main_bottom_nav").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_active_capsule").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_item_home").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_item_courses").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_item_schedule").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_item_exams").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_item_settings").assertIsDisplayed()
        composeTestRule.onNodeWithText("خانه").assertIsDisplayed()
        composeTestRule.onNodeWithText("دروس").assertIsDisplayed()
        composeTestRule.onNodeWithText("برنامه‌ساز").assertIsDisplayed()
        composeTestRule.onNodeWithText("امتحانات").assertIsDisplayed()
        composeTestRule.onNodeWithText("تنظیمات").assertIsDisplayed()

        // RTL order: Home is rightmost and Settings is leftmost.
        val home = composeTestRule.onNodeWithTag("nav_item_home").getUnclippedBoundsInRoot()
        val courses = composeTestRule.onNodeWithTag("nav_item_courses").getUnclippedBoundsInRoot()
        val schedule = composeTestRule.onNodeWithTag("nav_item_schedule").getUnclippedBoundsInRoot()
        val exams = composeTestRule.onNodeWithTag("nav_item_exams").getUnclippedBoundsInRoot()
        val settings = composeTestRule.onNodeWithTag("nav_item_settings").getUnclippedBoundsInRoot()
        assertTrue("Home must sit to the right of Courses", home.left > courses.left)
        assertTrue("Courses must sit to the right of Schedule", courses.left > schedule.left)
        assertTrue("Schedule must sit to the right of Exams", schedule.left > exams.left)
        assertTrue("Exams must sit to the right of Settings", exams.left > settings.left)
    }

    @Test
    fun activeStateUsesSelectionSemanticsAndMovesTheCapsule() {
        setStatefulBar()

        composeTestRule.onNodeWithTag("nav_item_home").assertIsSelected()
        composeTestRule.onNodeWithTag("nav_item_exams").assertIsNotSelected()
        val homeCapsule = composeTestRule.onNodeWithTag("nav_active_capsule")
            .getUnclippedBoundsInRoot()
        val homeItem = composeTestRule.onNodeWithTag("nav_item_home").getUnclippedBoundsInRoot()
        assertEquals(homeItem.left.value, homeCapsule.left.value, 2f)
        assertEquals(homeItem.top.value, homeCapsule.top.value, 2f)

        composeTestRule.onNodeWithTag("nav_item_exams").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("nav_item_home").assertIsNotSelected()
        composeTestRule.onNodeWithTag("nav_item_exams").assertIsSelected()
        val examsCapsule = composeTestRule.onNodeWithTag("nav_active_capsule")
            .getUnclippedBoundsInRoot()
        val examsItem = composeTestRule.onNodeWithTag("nav_item_exams").getUnclippedBoundsInRoot()
        assertTrue("Capsule should slide left in RTL", examsCapsule.left < homeCapsule.left)
        assertEquals(examsItem.left.value, examsCapsule.left.value, 2f)
        assertEquals(examsItem.top.value, examsCapsule.top.value, 2f)
    }

    @Test
    fun tapsRouteToEveryDestinationAndIgnoreTheCurrentOne() {
        val navigated = mutableListOf<AppDestination>()
        setStatefulBar(onNavigate = { navigated.add(it) })

        // Tapping the already selected Home is a no-op (no state reset/reload).
        composeTestRule.onNodeWithTag("nav_item_home").performClick()
        composeTestRule.waitForIdle()
        assertTrue("Tapping current destination must not navigate", navigated.isEmpty())

        val sequence = listOf(
            "nav_item_courses" to AppDestination.COURSES,
            "nav_item_schedule" to AppDestination.SCHEDULE,
            "nav_item_exams" to AppDestination.EXAMS,
            "nav_item_settings" to AppDestination.SETTINGS,
            "nav_item_home" to AppDestination.HOME
        )
        for ((tag, destination) in sequence) {
            composeTestRule.onNodeWithTag(tag).performClick()
            composeTestRule.waitForIdle()
            assertEquals(destination, navigated.last())
            assertEquals(destination, tagToDestination.getValue(tag))
            composeTestRule.onNodeWithTag(tag).assertIsSelected()
            val before = navigated.size
            composeTestRule.onNodeWithTag(tag).performClick()
            composeTestRule.waitForIdle()
            assertEquals("Re-selecting $destination must not fire again", before, navigated.size)
        }
        assertEquals(sequence.size, navigated.size)
    }

    @Test
    fun capsuleSlidesSmoothlyAndSettlesOnTheSelectedItem() {
        setStatefulBar()
        composeTestRule.waitForIdle()
        val startCapsule = composeTestRule.onNodeWithTag("nav_active_capsule")
            .getUnclippedBoundsInRoot()
        val examsItem = composeTestRule.onNodeWithTag("nav_item_exams").getUnclippedBoundsInRoot()

        composeTestRule.mainClock.autoAdvance = false
        try {
            composeTestRule.onNodeWithTag("nav_item_exams").performClick()
            composeTestRule.mainClock.advanceTimeBy(90L)
            val midCapsule = composeTestRule.onNodeWithTag("nav_active_capsule")
                .getUnclippedBoundsInRoot()
            assertTrue(
                "Capsule must animate through an intermediate position " +
                    "(start=${startCapsule.left}, mid=${midCapsule.left}, end=${examsItem.left})",
                midCapsule.left > examsItem.left && midCapsule.left < startCapsule.left
            )

            composeTestRule.mainClock.advanceTimeBy(400L)
            composeTestRule.waitForIdle()
            val endCapsule = composeTestRule.onNodeWithTag("nav_active_capsule")
                .getUnclippedBoundsInRoot()
            assertEquals(examsItem.left.value, endCapsule.left.value, 2f)
        } finally {
            composeTestRule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun reducedMotionSnapsCapsuleImmediately() {
        motionDurationScale.scaleFactor = 0f
        try {
            setStatefulBar()
            composeTestRule.waitForIdle()
            val examsItem = composeTestRule.onNodeWithTag("nav_item_exams")
                .getUnclippedBoundsInRoot()

            composeTestRule.mainClock.autoAdvance = false
            composeTestRule.onNodeWithTag("nav_item_exams").performClick()
            // Under normal motion this point is mid-slide (covered by the test
            // above); with reduced motion it must already be settled.
            composeTestRule.mainClock.advanceTimeBy(90L)
            val capsule = composeTestRule.onNodeWithTag("nav_active_capsule")
                .getUnclippedBoundsInRoot()
            assertEquals(
                "With animations disabled the capsule should snap to the target",
                examsItem.left.value,
                capsule.left.value,
                2f
            )
        } finally {
            composeTestRule.mainClock.autoAdvance = true
            motionDurationScale.scaleFactor = 1f
        }
    }

    @Test
    fun itemsMeetMinimumTouchTargets() {
        setStaticBar()
        for (tag in tagToDestination.keys) {
            composeTestRule.onNodeWithTag(tag)
                .assertHeightIsAtLeast(48.dp)
                .assertWidthIsAtLeast(48.dp)
        }
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp")
    fun smallScreenKeepsAllItemsReadableAndNonOverlapping() {
        setStatefulBar()

        for (tag in tagToDestination.keys) {
            composeTestRule.onNodeWithTag(tag)
                .assertIsDisplayed()
                .assertHeightIsAtLeast(48.dp)
                .assertWidthIsAtLeast(48.dp)
        }
        composeTestRule.onNodeWithText("برنامه‌ساز").assertIsDisplayed()

        val ordered = listOf(
            "nav_item_home",
            "nav_item_courses",
            "nav_item_schedule",
            "nav_item_exams",
            "nav_item_settings"
        ).map { composeTestRule.onNodeWithTag(it).getUnclippedBoundsInRoot() }
        for (i in 0 until ordered.lastIndex) {
            assertTrue(
                "Item ${i + 1} overlaps the next item in RTL",
                ordered[i].left >= ordered[i + 1].right - 0.5.dp
            )
        }
    }

    @Test
    @Config(qualifiers = "w840dp-h1200dp")
    fun largeScreenCapsTheBarWidthAndCentersIt() {
        setStaticBar()

        val root = composeTestRule.onRoot().getUnclippedBoundsInRoot()
        val bar = composeTestRule.onNodeWithTag("main_bottom_nav").getUnclippedBoundsInRoot()
        assertTrue("Bar must not stretch across tablet/desktop width", bar.right - bar.left <= 520.dp)
        val leftGap = bar.left - root.left
        val rightGap = root.right - bar.right
        assertTrue(
            "Bar should be horizontally centered (left=$leftGap, right=$rightGap)",
            abs(leftGap.value - rightGap.value) <= 2f
        )
    }

    @Test
    fun scaffoldContentEndsAboveTheFloatingBar() {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MyApplicationTheme {
                    Scaffold(
                        containerColor = Color.Transparent,
                        bottomBar = {
                            TermChinBottomBar(
                                current = AppDestination.HOME,
                                onNavigate = {}
                            )
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                                .testTag("shell_content")
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        val content = composeTestRule.onNodeWithTag("shell_content").getUnclippedBoundsInRoot()
        val bar = composeTestRule.onNodeWithTag("main_bottom_nav").getUnclippedBoundsInRoot()
        assertTrue(
            "Page content must end above the floating bar (content=${content.bottom}, bar=${bar.top})",
            content.bottom <= bar.top + 0.5.dp
        )
    }

    @Test
    fun floatingBarRespectsBottomSystemNavigationInset() {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MyApplicationTheme {
                    Scaffold(
                        containerColor = Color.Transparent,
                        bottomBar = {
                            TermChinBottomBar(
                                current = AppDestination.HOME,
                                onNavigate = {}
                            )
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                                .testTag("shell_content")
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        val root = composeTestRule.onRoot().getUnclippedBoundsInRoot()
        val barBefore = composeTestRule.onNodeWithTag("main_bottom_nav")
            .getUnclippedBoundsInRoot()
        val contentBefore = composeTestRule.onNodeWithTag("shell_content")
            .getUnclippedBoundsInRoot()

        val insetPx = (48 * composeTestRule.activity.resources.displayMetrics.density)
            .roundToInt()
        val insets = WindowInsetsCompat.Builder()
            .setInsets(
                WindowInsetsCompat.Type.navigationBars(),
                Insets.of(0, 0, 0, insetPx)
            )
            .build()
        composeTestRule.runOnUiThread {
            ViewCompat.dispatchApplyWindowInsets(
                composeTestRule.activity.window.decorView,
                insets
            )
        }
        composeTestRule.waitForIdle()

        val barAfter = composeTestRule.onNodeWithTag("main_bottom_nav")
            .getUnclippedBoundsInRoot()
        val contentAfter = composeTestRule.onNodeWithTag("shell_content")
            .getUnclippedBoundsInRoot()
        assertTrue(
            "Bar must lift above the system navigation inset " +
                "(before=${barBefore.bottom}, after=${barAfter.bottom}, root=${root.bottom})",
            barBefore.bottom - barAfter.bottom >= 47.dp
        )
        assertTrue(
            "Content must lift with the inset-aware bar",
            contentBefore.bottom - contentAfter.bottom >= 47.dp
        )
    }
}
