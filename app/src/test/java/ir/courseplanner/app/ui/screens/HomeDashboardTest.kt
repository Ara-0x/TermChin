package ir.courseplanner.app.ui.screens

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.CourseSection
import ir.courseplanner.app.data.model.SectionWithDetails
import ir.courseplanner.app.data.model.WeekType
import ir.courseplanner.app.engine.ScheduleEngine
import ir.courseplanner.app.engine.ScheduleEngine.UpcomingSession
import ir.courseplanner.app.ui.theme.MyApplicationTheme
import ir.courseplanner.app.util.JalaliDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Calendar
import java.util.TimeZone

/**
 * Dashboard contracts for the Home redesign: deterministic clock derivation,
 * now/next resolution (ongoing vs upcoming vs future day vs none), parity
 * honesty, zero-target credit safety, attention prioritization, and the key
 * rendered states. Time-dependent logic runs on explicit inputs only — no
 * real-elapsed-time flakes.
 */
class HomeDashboardPureTest {

    private val tehran = TimeZone.getTimeZone("Asia/Tehran")

    private fun millis(y: Int, m: Int, d: Int, h: Int, min: Int): Long {
        val cal = Calendar.getInstance(tehran).apply {
            set(Calendar.YEAR, y)
            set(Calendar.MONTH, m - 1)
            set(Calendar.DAY_OF_MONTH, d)
            set(Calendar.HOUR_OF_DAY, h)
            set(Calendar.MINUTE, min)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    private fun details(
        courseName: String = "ریاضی ۱",
        day: Int = 3,
        start: String = "10:00",
        end: String = "12:00",
        weekType: WeekType = WeekType.EVERY_WEEK
    ): SectionWithDetails {
        val section = CourseSection(courseId = 1, sectionCode = "01", instructor = "استاد")
        return SectionWithDetails(
            section = section,
            course = Course(id = 1, code = "MATH101", name = courseName),
            sessions = listOf(
                ClassSession(
                    sectionId = 1,
                    dayOfWeek = day,
                    startTime = start,
                    endTime = end,
                    weekType = weekType
                )
            )
        )
    }

    // -- clock ---------------------------------------------------------------

    @Test
    fun `dashboardNow derives weekday minutes and epoch coherently`() {
        // Tuesday 1404/… 10:30 Asia/Tehran.
        val now = dashboardNow(millis(2025, 10, 14, 10, 30), tehran)

        assertEquals(3, now.appDayIdx) // Tuesday
        assertEquals(630, now.nowMinutes)
        // Epoch and weekday must agree with each other.
        assertEquals(now.appDayIdx, JalaliDate.appDayIndexOfEpochDay(now.epochDay))
        val ymd = JalaliDate.fromEpochDay(now.epochDay)!!
        assertEquals(1404, ymd.year)
        assertEquals(7, ymd.month)
    }

    @Test
    fun `midnight rollover moves day and epoch together`() {
        val before = dashboardNow(millis(2025, 10, 14, 23, 59), tehran)
        val after = dashboardNow(millis(2025, 10, 15, 0, 1), tehran)

        assertEquals(before.epochDay + 1, after.epochDay)
        assertEquals((before.appDayIdx + 1) % 7, after.appDayIdx)
        assertEquals(1, after.nowMinutes)
    }

    // -- now/next ------------------------------------------------------------

    private fun upcoming(
        day: Int,
        start: String,
        end: String,
        ongoing: Boolean
    ): UpcomingSession {
        val sec = details(day = day, start = start, end = end)
        return UpcomingSession(sec, sec.sessions.single(), day, ongoing)
    }

    @Test
    fun `ongoing class counts down to its real end`() {
        // 10:00-12:00 at 10:20 → the card stays honest until 12:00 → 100 left.
        val state = resolveNowNext(upcoming(3, "10:00", "12:00", true), 3, 620)

        assertTrue(state is NowNextState.Ongoing)
        assertEquals(100, (state as NowNextState.Ongoing).minutesLeft)
    }

    @Test
    fun `ninety minute class is never rounded up to two hours`() {
        // 08:00-09:30 at 08:00 → exactly 90 minutes left, not 120.
        val state = resolveNowNext(upcoming(3, "08:00", "09:30", true), 3, 480)

        assertTrue(state is NowNextState.Ongoing)
        assertEquals(90, (state as NowNextState.Ongoing).minutesLeft)
        assertEquals("۱ ساعت و ۳۰ دقیقه تا پایان کلاس", ongoingRemainingFa(90))
    }

    @Test
    fun `upcoming class today reports minutes to start`() {
        val state = resolveNowNext(upcoming(3, "10:00", "12:00", false), 3, 565)

        assertTrue(state is NowNextState.UpcomingToday)
        assertEquals(35, (state as NowNextState.UpcomingToday).minutesToStart)
    }

    @Test
    fun `future-day class is never reported as today`() {
        val state = resolveNowNext(upcoming(4, "08:00", "10:00", false), 3, 700)

        assertTrue(state is NowNextState.LaterDay)
        assertEquals(4, (state as NowNextState.LaterDay).item.dayOfWeek)
    }

    @Test
    fun `null next means none scheduled`() {
        assertEquals(NowNextState.NoneScheduled, resolveNowNext(null, 3, 700))
    }

    @Test
    fun `past sessions are skipped by the engine lookup`() {
        // 08:00-10:00 already over at 11:00; 14:00-16:00 is next.
        val sec = SectionWithDetails(
            section = CourseSection(courseId = 1, sectionCode = "01"),
            course = Course(id = 1, code = "C1", name = "درس"),
            sessions = listOf(
                ClassSession(sectionId = 1, dayOfWeek = 2, startTime = "08:00", endTime = "10:00"),
                ClassSession(sectionId = 1, dayOfWeek = 2, startTime = "14:00", endTime = "16:00")
            )
        )
        val next = ScheduleEngine.nextUpcomingSession(listOf(sec), 2, 660)

        assertEquals("14:00", next!!.session.startTime)
        assertEquals(false, next.ongoing)
    }

    @Test
    fun `odd-week session is not next in an even week`() {
        val sec = details(weekType = WeekType.ODD_WEEKS)
        val next = ScheduleEngine.nextUpcomingSession(
            sections = listOf(sec),
            dayOfWeek = 3,
            nowMinutes = 500,
            todayParity = ScheduleEngine.WeekParity.EVEN
        )

        assertNull(next)
    }

    @Test
    fun `unknown parity keeps every session visible`() {
        val sec = details(weekType = WeekType.ODD_WEEKS)
        val todays = ScheduleEngine.sessionsOnDay(listOf(sec), 3, null)
        val next = ScheduleEngine.nextUpcomingSession(listOf(sec), 3, 500, null)

        assertEquals(1, todays.size)
        assertTrue(next != null)
    }

    // -- countdown / credits / gaps ------------------------------------------

    @Test
    fun `countdown uses Persian digits`() {
        assertEquals("۳۵ دقیقه تا شروع کلاس", countdownFa(35))
        assertEquals("کمتر از یک دقیقه تا شروع کلاس", countdownFa(0))
    }

    @Test
    fun `credit progress is null for zero target`() {
        assertNull(creditProgressRatio(12, 0))
        assertNull(creditProgressRatio(12, -3))
        assertEquals(0.6f, creditProgressRatio(12, 20)!!, 0.001f)
        assertEquals(1f, creditProgressRatio(25, 20)!!, 0.001f)
    }

    @Test
    fun `gap formatting is human Persian`() {
        assertEquals("ندارد", formatGapFa(0))
        assertEquals("۴۵ دقیقه", formatGapFa(45))
        assertEquals("۲ ساعت", formatGapFa(120))
        assertEquals("۲ ساعت و ۳۰ دقیقه", formatGapFa(150))
    }

    // -- attention -----------------------------------------------------------

    @Test
    fun `no enrolled courses means no attention items`() {
        assertTrue(
            buildAttentionItems(
                classConflicts = 2,
                examConflicts = 1,
                examWarnings = 1,
                parityKnown = false,
                hasEnrolled = false
            ).isEmpty()
        )
    }

    @Test
    fun `attention prioritizes class over exam over missing start over warnings`() {
        val items = buildAttentionItems(
            classConflicts = 1,
            examConflicts = 1,
            examWarnings = 2,
            parityKnown = false,
            hasEnrolled = true
        )

        assertEquals(
            listOf(
                AttentionKind.CLASS_CONFLICT,
                AttentionKind.EXAM_CONFLICT,
                AttentionKind.MISSING_SEMESTER_START
            ),
            items.take(3).map { it.kind }
        )
    }

    @Test
    fun `known parity drops the missing-start item`() {
        val items = buildAttentionItems(
            classConflicts = 0,
            examConflicts = 0,
            examWarnings = 1,
            parityKnown = true,
            hasEnrolled = true
        )

        assertEquals(listOf(AttentionKind.EXAM_WARNING), items.map { it.kind })
    }

    @Test
    fun `clean program yields no attention card`() {
        assertTrue(
            buildAttentionItems(0, 0, 0, parityKnown = true, hasEnrolled = true).isEmpty()
        )
    }

    // -- Jalali helpers ------------------------------------------------------

    @Test
    fun `month names and fa digits`() {
        assertEquals("مهر", JalaliDate.monthNameFa(7))
        assertEquals("اسفند", JalaliDate.monthNameFa(12))
        assertEquals("", JalaliDate.monthNameFa(13))
        assertEquals("۱۲۳", JalaliDate.toFaDigits(123))
        assertEquals("کد ۱۰۱", JalaliDate.toFaDigits("کد 101"))
    }

    @Test
    fun `greeting follows the time of day`() {
        assertEquals("شب بخیر، امیر", greetingFa(299, "امیر"))
        assertEquals("صبح بخیر، امیر", greetingFa(300, "امیر"))
        assertEquals("صبح بخیر، امیر", greetingFa(719, "امیر"))
        assertEquals("ظهر بخیر، امیر", greetingFa(720, "امیر"))
        assertEquals("ظهر بخیر، امیر", greetingFa(1019, "امیر"))
        assertEquals("عصر بخیر، امیر", greetingFa(1020, "امیر"))
        assertEquals("عصر بخیر، امیر", greetingFa(1199, "امیر"))
        assertEquals("شب بخیر، امیر", greetingFa(1200, "امیر"))
        assertEquals("شب بخیر، امیر", greetingFa(1400, "امیر"))
        assertEquals("ترم‌چین", greetingFa(600, ""))
        assertEquals("ترم‌چین", greetingFa(600, "   "))
    }

    // -- timeline identity ---------------------------------------------------

    private fun occurrence(
        code: String = "MATH101",
        sectionCode: String = "01",
        day: Int = 3,
        start: String = "10:00",
        end: String = "12:00",
        ongoing: Boolean = false
    ): UpcomingSession {
        val section = CourseSection(courseId = 1, sectionCode = sectionCode)
        val sec = SectionWithDetails(
            section = section,
            course = Course(id = 1, code = code, name = "درس"),
            sessions = listOf(
                ClassSession(sectionId = 1, dayOfWeek = day, startTime = start, endTime = end)
            )
        )
        return UpcomingSession(sec, sec.sessions.single(), day, ongoing)
    }

    @Test
    fun `focused key ignores the ongoing flag`() {
        val plain = occurrence(ongoing = false)
        val live = occurrence(ongoing = true)

        assertEquals(focusedSessionKey(plain), focusedSessionKey(live))
    }

    @Test
    fun `focused key separates groups days and times`() {
        val base = occurrence()
        assertTrue(focusedSessionKey(base) != focusedSessionKey(occurrence(sectionCode = "02")))
        assertTrue(focusedSessionKey(base) != focusedSessionKey(occurrence(day = 4)))
        assertTrue(focusedSessionKey(base) != focusedSessionKey(occurrence(start = "14:00", end = "16:00")))
        assertTrue(focusedSessionKey(base) != focusedSessionKey(occurrence(code = "PHYS204")))
    }

    @Test
    fun `ongoing countdown counts down to the end of class`() {
        assertEquals("۱ ساعت و ۱۰ دقیقه تا پایان کلاس", ongoingRemainingFa(70))
        assertEquals("۳۰ دقیقه تا پایان کلاس", ongoingRemainingFa(30))
        assertEquals("لحظه‌های پایانی کلاس", ongoingRemainingFa(0))
    }

    @Test
    fun `upcoming countdown reads as hours and minutes`() {
        // A wait over an hour must not render as a bare minute count.
        assertEquals("۱ ساعت و ۳۵ دقیقه تا شروع کلاس", countdownFa(95))
        assertEquals("۲ ساعت تا شروع کلاس", countdownFa(120))
        assertEquals("۳۵ دقیقه تا شروع کلاس", countdownFa(35))
    }

    // -- semester timeline ---------------------------------------------------

    @Test
    fun `semester timeline requires a real configured start date`() {
        val missing = semesterTimeline(nowEpochDay = 20_000L, semesterStartEpochDay = null)
        assertEquals(SemesterTimelineState.NOT_CONFIGURED, missing.state)
        assertEquals(0f, missing.progress, 0.0001f)
        assertNull(missing.startEpochDay)
        assertNull(missing.endEpochDay)
    }

    @Test
    fun `semester timeline counts down before the start date`() {
        val start = 20_000L
        val before = semesterTimeline(nowEpochDay = start - 10, semesterStartEpochDay = start)
        assertEquals(SemesterTimelineState.BEFORE_START, before.state)
        assertEquals(10, before.countdownDays)
        assertEquals(0, before.elapsedDays)
        assertEquals(SEMESTER_TOTAL_DAYS, before.remainingDays)
        assertEquals(0f, before.progress, 0.0001f)
        assertEquals(0, before.progressPercent)
        assertEquals(start, before.startEpochDay)
        assertEquals(start + SEMESTER_TOTAL_DAYS, before.endEpochDay)
    }

    @Test
    fun `semester timeline starts at zero percent on day one`() {
        val start = 20_000L
        val day0 = semesterTimeline(nowEpochDay = start, semesterStartEpochDay = start)
        assertEquals(SemesterTimelineState.IN_PROGRESS, day0.state)
        assertEquals(1, day0.currentWeek)
        assertEquals(0, day0.elapsedDays)
        assertEquals(112, day0.remainingDays)
        assertEquals(0, day0.progressPercent)
        assertEquals(0f, day0.progress, 0.0001f)
    }

    @Test
    fun `semester timeline reports week seven and split elapsed remaining at day 42`() {
        val start = 20_000L
        val mid = semesterTimeline(nowEpochDay = start + 42, semesterStartEpochDay = start)
        assertEquals(SemesterTimelineState.IN_PROGRESS, mid.state)
        assertEquals(7, mid.currentWeek)
        assertEquals(42, mid.elapsedDays)
        assertEquals(70, mid.remainingDays)
        assertEquals(6, mid.elapsedWeeks)
        assertEquals(0, mid.elapsedExtraDays)
        assertEquals(10, mid.remainingWeeks)
        assertEquals(0, mid.remainingExtraDays)
        assertEquals(0.375f, mid.progress, 0.0001f)
        assertEquals(38, mid.progressPercent)
        assertEquals(start + 112, mid.endEpochDay)
    }

    @Test
    fun `semester timeline keeps days inside the week`() {
        val start = 20_000L
        val day52 = semesterTimeline(nowEpochDay = start + 52, semesterStartEpochDay = start)
        assertEquals(8, day52.currentWeek)
        assertEquals(7, day52.elapsedWeeks)
        assertEquals(3, day52.elapsedExtraDays)
        assertEquals(8, day52.remainingWeeks)
        assertEquals(4, day52.remainingExtraDays)
        assertEquals(52 + 60, day52.elapsedDays + day52.remainingDays)
    }

    @Test
    fun `semester timeline last day stays below one hundred percent`() {
        val start = 20_000L
        val lastDay = semesterTimeline(nowEpochDay = start + 111, semesterStartEpochDay = start)
        assertEquals(SemesterTimelineState.IN_PROGRESS, lastDay.state)
        assertEquals(16, lastDay.currentWeek)
        assertEquals(15, lastDay.elapsedWeeks)
        assertEquals(6, lastDay.elapsedExtraDays)
        assertEquals(1, lastDay.remainingDays)
        assertEquals(99, lastDay.progressPercent)
        assertTrue(lastDay.progress <= 1f && lastDay.progress >= 0f)
    }

    @Test
    fun `semester timeline completes at 112 days and never overflows`() {
        val start = 20_000L
        val done = semesterTimeline(nowEpochDay = start + 112, semesterStartEpochDay = start)
        assertEquals(SemesterTimelineState.COMPLETED, done.state)
        assertEquals(16, done.currentWeek)
        assertEquals(112, done.elapsedDays)
        assertEquals(0, done.remainingDays)
        assertEquals(1f, done.progress, 0.0001f)
        assertEquals(100, done.progressPercent)

        val longDone = semesterTimeline(nowEpochDay = start + 10_000, semesterStartEpochDay = start)
        assertEquals(SemesterTimelineState.COMPLETED, longDone.state)
        assertEquals(1f, longDone.progress, 0.0001f)
        assertEquals(100, longDone.progressPercent)
        assertEquals(0, longDone.remainingDays)
        assertTrue(longDone.progress in 0f..1f)
    }

    @Test
    fun `semester timeline respects configured term length in weeks`() {
        val start = 20_000L
        val before = semesterTimeline(start - 3, start, semesterWeeks = 20)
        assertEquals(SemesterTimelineState.BEFORE_START, before.state)
        assertEquals(140, before.totalDays)
        assertEquals(140, before.remainingDays)
        assertEquals(20, before.totalWeeks)
        assertEquals(start + 140, before.endEpochDay)

        val mid = semesterTimeline(start + 70, start, semesterWeeks = 20)
        assertEquals(SemesterTimelineState.IN_PROGRESS, mid.state)
        assertEquals(11, mid.currentWeek)
        assertEquals(70, mid.elapsedDays)
        assertEquals(70, mid.remainingDays)
        assertEquals(0.5f, mid.progress, 0.0001f)
        assertEquals(20, mid.totalWeeks)

        val done = semesterTimeline(start + 140, start, semesterWeeks = 20)
        assertEquals(SemesterTimelineState.COMPLETED, done.state)
        assertEquals(20, done.currentWeek)
        assertEquals(140, done.elapsedDays)
        assertEquals(1f, done.progress, 0.0001f)

        // Shorter/longer and out-of-range values stay coherent.
        val short = semesterTimeline(start + 28, start, semesterWeeks = 4)
        assertEquals(SemesterTimelineState.COMPLETED, short.state)
        assertEquals(28, short.elapsedDays)
        val clampedLow = semesterTimeline(start, start, semesterWeeks = 0)
        assertEquals(7, clampedLow.totalDays)
        val clampedHigh = semesterTimeline(start, start, semesterWeeks = 99)
        assertEquals(210, clampedHigh.totalDays)
        assertEquals(30, clampedHigh.totalWeeks)
    }

    @Test
    fun `semester timeline formats Persian spans and dates`() {
        assertEquals("۶ هفته", formatWeeksDaysFa(6, 0))
        assertEquals("۶ هفته و ۲ روز", formatWeeksDaysFa(6, 2))
        assertEquals("۰ روز", formatWeeksDaysFa(0, 0))
        assertEquals("۱ روز", formatWeeksDaysFa(0, 1))
        val start = 20_000L
        assertEquals(
            formatSemesterDateFa(start),
            formatSemesterDateFa(semesterTimeline(start + 5, start).startEpochDay!!)
        )
        assertTrue(formatSemesterDateFa(start).any { it in "۰۱۲۳۴۵۶۷۸۹" })
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class HomeDashboardUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun details(
        courseName: String = "ریاضی ۱",
        day: Int = 3,
        start: String = "10:00",
        end: String = "12:00",
        location: String = "کلاس ۱۰۱"
    ): SectionWithDetails {
        val section = CourseSection(courseId = 1, sectionCode = "01", instructor = "استاد")
        return SectionWithDetails(
            section = section,
            course = Course(id = 1, code = "MATH101", name = courseName),
            sessions = listOf(
                ClassSession(
                    sectionId = 1,
                    dayOfWeek = day,
                    startTime = start,
                    endTime = end,
                    location = location
                )
            )
        )
    }

    private fun upcoming(
        day: Int,
        start: String,
        end: String,
        ongoing: Boolean
    ): UpcomingSession {
        val sec = details(day = day, start = start, end = end)
        return UpcomingSession(sec, sec.sessions.single(), day, ongoing)
    }

    @Test
    fun ongoingCardShowsStatusAndCountdown() {
        val item = upcoming(3, "10:00", "12:00", true)
        composeTestRule.setContent {
            MyApplicationTheme {
                NowNextCard(
                    todayIdx = 3,
                    todayClasses = listOf(item),
                    state = NowNextState.Ongoing(item, 70),
                    nowMinutes = 620,
                    onManageCourses = {}
                )
            }
        }

        composeTestRule.onNodeWithText("در حال برگزاری").assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_now_next_headline")
            .assertTextEquals("ریاضی ۱")
        composeTestRule.onNodeWithTag("home_now_next_countdown").assertIsDisplayed()
        // The countdown names its target explicitly: it counts down to the end.
        composeTestRule.onNodeWithText("تا پایان کلاس", substring = true).assertIsDisplayed()
    }

    @Test
    fun upcomingCardShowsCountdownToStart() {
        val item = upcoming(3, "10:00", "12:00", false)
        composeTestRule.setContent {
            MyApplicationTheme {
                NowNextCard(
                    todayIdx = 3,
                    todayClasses = listOf(item),
                    state = NowNextState.UpcomingToday(item, 35),
                    nowMinutes = 565,
                    onManageCourses = {}
                )
            }
        }

        composeTestRule.onNodeWithText("کلاس بعدی").assertIsDisplayed()
        composeTestRule.onNodeWithText("۳۵ دقیقه تا شروع کلاس").assertIsDisplayed()
    }

    @Test
    fun noneScheduledShowsManageAction() {
        composeTestRule.setContent {
            MyApplicationTheme {
                NowNextCard(
                    todayIdx = 3,
                    todayClasses = emptyList(),
                    state = NowNextState.NoneScheduled,
                    nowMinutes = 700,
                    onManageCourses = {}
                )
            }
        }

        composeTestRule.onNodeWithText("امروز کلاسی نداری.").assertIsDisplayed()
        composeTestRule.onNodeWithText("تکمیل ساعت کلاس‌ها").assertIsDisplayed()
    }

    @Test
    fun attentionCardListsIssuesWithActions() {
        composeTestRule.setContent {
            MyApplicationTheme {
                AttentionCard(
                    items = listOf(
                        AttentionItem(
                            AttentionKind.CLASS_CONFLICT,
                            "تداخل ساعت کلاسی",
                            "۱ مورد"
                        ),
                        AttentionItem(
                            AttentionKind.MISSING_SEMESTER_START,
                            "شروع ترم تنظیم نشده",
                            "…"
                        )
                    ),
                    onAction = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("home_attention_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("تداخل ساعت کلاسی").assertIsDisplayed()
        composeTestRule.onNodeWithText("شروع ترم تنظیم نشده").assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_attention_action_CLASS_CONFLICT").assertIsDisplayed()
    }

    @Test
    fun emptyAttentionListRendersNothing() {
        composeTestRule.setContent {
            MyApplicationTheme {
                AttentionCard(items = emptyList(), onAction = {})
            }
        }

        composeTestRule.onAllNodesWithText("نیاز به توجه", substring = true)
            .assertCountEquals(0)
    }

    @Test
    fun overviewWithZeroTargetShowsCreditsWithoutBar() {
        composeTestRule.setContent {
            MyApplicationTheme {
                OverviewCard(
                    credits = 12,
                    target = 0,
                    activeDays = 3,
                    gapMinutes = 45,
                    courseCount = 4,
                    onOptimize = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("home_overview_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_overview_credits_value")
            .assertTextEquals("۱۲ واحد ثبت شده")
    }

    @Test
    fun overviewOffersOptimizeForSubstantialGaps() {
        composeTestRule.setContent {
            MyApplicationTheme {
                OverviewCard(
                    credits = 12,
                    target = 20,
                    activeDays = 3,
                    gapMinutes = 150,
                    courseCount = 4,
                    onOptimize = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("home_optimize_schedule_button").assertIsDisplayed()
        composeTestRule.onNodeWithText("۲ ساعت و ۳۰ دقیقه").assertIsDisplayed()
    }

    @Test
    fun overviewHidesOptimizeForSmallGaps() {
        composeTestRule.setContent {
            MyApplicationTheme {
                OverviewCard(
                    credits = 12,
                    target = 20,
                    activeDays = 3,
                    gapMinutes = 30,
                    courseCount = 4,
                    onOptimize = {}
                )
            }
        }

        composeTestRule.onNodeWithText("۳۰ دقیقه").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("بازبینی در برنامه‌ساز", substring = true)
            .assertCountEquals(0)
    }

    @Test
    fun headerShowsGreetingAndCreditProgress() {
        val now = DashboardNow(epochDay = JalaliDate.todayEpochDay(), appDayIdx = 3, nowMinutes = 600)
        composeTestRule.setContent {
            MyApplicationTheme {
                DashboardHeader(
                    studentName = "امیر",
                    semesterName = "نیم‌سال اول",
                    major = "کامپیوتر",
                    credits = 12,
                    creditTarget = 20,
                    weekInfo = null,
                    now = now
                )
            }
        }

        composeTestRule.onNodeWithText("صبح بخیر، امیر").assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_header_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("نیم‌سال اول • کامپیوتر", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("۱۲ از ۲۰ واحد", substring = true).assertIsDisplayed()
    }

    @Test
    fun headerMergesJalaliDateAndAcademicWeek() {
        val now = DashboardNow(epochDay = JalaliDate.todayEpochDay(), appDayIdx = 3, nowMinutes = 600)
        composeTestRule.setContent {
            MyApplicationTheme {
                DashboardHeader(
                    studentName = "امیر",
                    semesterName = "نیم‌سال اول",
                    major = "کامپیوتر",
                    credits = 12,
                    creditTarget = 20,
                    weekInfo = ScheduleEngine.AcademicWeek(4, ScheduleEngine.WeekParity.ODD),
                    now = now
                )
            }
        }

        // The date and the academic week now live inside the greeting card —
        // one block, no second near-identical surface above the hero.
        composeTestRule.onNodeWithTag("home_header_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_header_date_row").assertIsDisplayed()
        // appDayIdx = 3 is Tuesday (سه‌شنبه) in the Saturday-first academic week.
        composeTestRule.onNodeWithText("سه‌شنبه", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("هفته ۴، فرد").assertIsDisplayed()
    }

    @Test
    fun headerDropsTheWeekChipOnceTheTermIsEnded() {
        val now = DashboardNow(epochDay = JalaliDate.todayEpochDay(), appDayIdx = 3, nowMinutes = 600)
        composeTestRule.setContent {
            MyApplicationTheme {
                DashboardHeader(
                    studentName = "امیر",
                    semesterName = "نیم‌سال اول",
                    major = "کامپیوتر",
                    credits = 12,
                    creditTarget = 20,
                    weekInfo = ScheduleEngine.AcademicWeek(4, ScheduleEngine.WeekParity.ODD),
                    now = now,
                    isTermActive = false
                )
            }
        }

        // The archived week number would be stale: the card keeps the credit
        // fact and leaves the «ترم فعالی ندارید» explanation to InactiveTermCard.
        composeTestRule.onAllNodesWithText("هفته ۴، فرد").assertCountEquals(0)
        composeTestRule.onNodeWithText("۱۲ از ۲۰ واحد", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_header_card").assertIsDisplayed()
    }

    @Test
    fun headerStaysReadableWhenSemesterStartIsUnset() {
        val now = DashboardNow(epochDay = JalaliDate.todayEpochDay(), appDayIdx = 3, nowMinutes = 600)
        composeTestRule.setContent {
            MyApplicationTheme {
                DashboardHeader(
                    studentName = "امیر",
                    semesterName = "نیم‌سال اول",
                    major = "کامپیوتر",
                    credits = 12,
                    creditTarget = 20,
                    weekInfo = null,
                    now = now
                )
            }
        }

        composeTestRule.onNodeWithTag("home_header_date_row").assertIsDisplayed()
        composeTestRule.onNodeWithText("هفته نامشخص").assertIsDisplayed()
    }

    @Test
    fun guidedEmptyStateShowsThreeDistinctSteps() {
        composeTestRule.setContent {
            MyApplicationTheme {
                GuidedEmptyState(onOpenSettings = {}, onOpenCourses = {})
            }
        }

        composeTestRule.onNodeWithTag("home_empty_state").assertIsDisplayed()
        composeTestRule.onNodeWithText("ورود اطلاعات درسی").assertIsDisplayed()
        composeTestRule.onNodeWithText("انتخاب درس‌ها").assertIsDisplayed()
        composeTestRule.onNodeWithText("ساخت برنامه هوشمند").assertIsDisplayed()
    }

    @Test
    fun focusedClassAppearsExactlyOnceInTimeline() {
        val first = upcoming(3, "08:00", "10:00", false)
        val focused = upcoming(3, "10:00", "12:00", false)
        composeTestRule.setContent {
            MyApplicationTheme {
                NowNextCard(
                    todayIdx = 3,
                    todayClasses = listOf(first, focused),
                    state = NowNextState.UpcomingToday(focused, 35),
                    nowMinutes = 565,
                    onManageCourses = {}
                )
            }
        }

        // The focused class is emphasized inline, never duplicated as a hero.
        composeTestRule.onAllNodesWithTag("home_now_next_headline").assertCountEquals(1)
        composeTestRule.onNodeWithText("۳۵ دقیقه تا شروع کلاس").assertIsDisplayed()
    }

    @Test
    fun laterDayShowsFutureDayWithTimetableRoute() {
        val item = upcoming(4, "08:00", "10:00", false)
        composeTestRule.setContent {
            MyApplicationTheme {
                NowNextCard(
                    todayIdx = 3,
                    todayClasses = emptyList(),
                    state = NowNextState.LaterDay(item),
                    nowMinutes = 700,
                    onManageCourses = {}
                )
            }
        }

        // A day with no class must say so — never "today's classes are over".
        composeTestRule.onNodeWithText("امروز کلاسی نداری").assertIsDisplayed()
        composeTestRule.onNodeWithText("چهارشنبه", substring = true).assertIsDisplayed()
    }

    @Test
    fun ongoingStateKeepsTimetableRoute() {
        val item = upcoming(3, "10:00", "12:00", true)
        composeTestRule.setContent {
            MyApplicationTheme {
                NowNextCard(
                    todayIdx = 3,
                    todayClasses = listOf(item),
                    state = NowNextState.Ongoing(item, 70),
                    nowMinutes = 620,
                    onManageCourses = {}
                )
            }
        }

        composeTestRule.onNodeWithText("در حال برگزاری").assertIsDisplayed()
    }

    @Test
    fun contextualSetupCardRoutesToBothWorkflows() {
        var courses = false
        var schedule = false
        composeTestRule.setContent {
            MyApplicationTheme {
                ContextualSetupCard(
                    onOpenCourses = { courses = true },
                    onOpenSchedule = { schedule = true }
                )
            }
        }

        composeTestRule.onNodeWithText("دروس").performClick()
        assertTrue(courses)
        composeTestRule.onNodeWithText("برنامه‌ساز").performClick()
        assertTrue(schedule)
    }

    @Test
    fun documentsLineShowsRealCount() {
        composeTestRule.setContent {
            MyApplicationTheme {
                SecondaryDocumentsLine(count = 3, onOpen = {})
            }
        }

        composeTestRule.onNodeWithText("۳ جزوه ثبت شده").assertIsDisplayed()
        composeTestRule.onNodeWithText("مشاهده جزوات").assertIsDisplayed()
    }

    // -- semester timeline in the hero ---------------------------------------

    @Test
    fun overviewShowsTimelineWeekElapsedAndRemaining() {
        val start = 20_000L
        composeTestRule.setContent {
            MyApplicationTheme {
                OverviewCard(
                    credits = 12,
                    target = 20,
                    activeDays = 3,
                    gapMinutes = 30,
                    courseCount = 4,
                    onOptimize = {},
                    semesterStartEpochDay = start,
                    nowEpochDay = start + 42
                )
            }
        }

        composeTestRule.onNodeWithTag("semester_timeline_progress").assertIsDisplayed()
        composeTestRule.onNodeWithText("هفته ۷ از ۱۶").assertIsDisplayed()
        composeTestRule.onNodeWithTag("semester_timeline_week")
            .assertTextEquals("۳۸٪ سپری شده")
        composeTestRule.onNodeWithTag("semester_timeline_percent")
            .assertTextEquals("۳۸٪")
        composeTestRule.onNodeWithTag("semester_timeline_elapsed")
            .assertTextEquals("۶ هفته")
        composeTestRule.onNodeWithTag("semester_timeline_remaining")
            .assertTextEquals("۱۰ هفته")
        composeTestRule.onNodeWithTag("semester_timeline_start").assertIsDisplayed()
        composeTestRule.onNodeWithTag("semester_timeline_end").assertIsDisplayed()
        composeTestRule.onNodeWithTag("semester_timeline_bar").assertIsDisplayed()
        // Existing hero facts stay intact alongside the timeline.
        composeTestRule.onNodeWithTag("home_overview_credits_value")
            .assertTextEquals("۱۲ از ۲۰ واحد")
        composeTestRule.onNodeWithText("۳۰ دقیقه").assertIsDisplayed()
    }

    @Test
    fun overviewMissingStartShowsConfigurationStateInsteadOfInventedDate() {
        var configured = false
        composeTestRule.setContent {
            MyApplicationTheme {
                OverviewCard(
                    credits = 12,
                    target = 20,
                    activeDays = 3,
                    gapMinutes = 30,
                    courseCount = 4,
                    onOptimize = {},
                    semesterStartEpochDay = null,
                    nowEpochDay = 20_000L,
                    onConfigureSemester = { configured = true }
                )
            }
        }

        composeTestRule.onNodeWithText("زمان‌بندی ترم تنظیم نشده").assertIsDisplayed()
        composeTestRule.onNodeWithTag("semester_timeline_percent")
            .assertTextEquals("—")
        composeTestRule.onAllNodesWithTag("semester_timeline_start")
            .assertCountEquals(0)
        composeTestRule.onNodeWithTag("home_configure_semester_button").performClick()
        assertTrue(configured)
        // The rest of the hero stays functional.
        composeTestRule.onNodeWithTag("home_overview_credits_value")
            .assertTextEquals("۱۲ از ۲۰ واحد")
    }

    @Test
    fun overviewBeforeStartShowsCountdown() {
        val start = 20_000L
        composeTestRule.setContent {
            MyApplicationTheme {
                OverviewCard(
                    credits = 12,
                    target = 20,
                    activeDays = 3,
                    gapMinutes = 30,
                    courseCount = 4,
                    onOptimize = {},
                    semesterStartEpochDay = start,
                    nowEpochDay = start - 10
                )
            }
        }

        composeTestRule.onNodeWithText("ترم هنوز شروع نشده").assertIsDisplayed()
        composeTestRule.onNodeWithTag("semester_timeline_countdown")
            .assertTextEquals("۱ هفته و ۳ روز تا شروع")
        composeTestRule.onNodeWithTag("semester_timeline_percent")
            .assertTextEquals("۰٪")
    }

    @Test
    fun overviewAfterEndShowsCompletedState() {
        val start = 20_000L
        composeTestRule.setContent {
            MyApplicationTheme {
                OverviewCard(
                    credits = 12,
                    target = 20,
                    activeDays = 3,
                    gapMinutes = 30,
                    courseCount = 4,
                    onOptimize = {},
                    semesterStartEpochDay = start,
                    nowEpochDay = start + 200
                )
            }
        }

        composeTestRule.onNodeWithText("ترم کامل شد").assertIsDisplayed()
        composeTestRule.onNodeWithTag("semester_timeline_percent")
            .assertTextEquals("۱۰۰٪")
        composeTestRule.onNodeWithTag("semester_timeline_remaining")
            .assertTextEquals("۰ روز")
        composeTestRule.onNodeWithTag("semester_timeline_elapsed")
            .assertTextEquals("۱۶ هفته")
    }
}
