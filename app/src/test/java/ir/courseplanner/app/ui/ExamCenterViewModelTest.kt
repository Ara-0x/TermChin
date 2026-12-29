package ir.courseplanner.app.ui

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import ir.courseplanner.app.data.local.AppDatabase
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.ExamType
import ir.courseplanner.app.data.preferences.EXAM_VIEW_MODE_CALENDAR
import ir.courseplanner.app.data.preferences.EXAM_VIEW_MODE_LIST
import ir.courseplanner.app.data.preferences.PreferencesManager
import ir.courseplanner.app.data.repository.CourseRepository
import ir.courseplanner.app.engine.ExamCenterEngine
import ir.courseplanner.app.ui.presentation.exams.ExamsEvent
import ir.courseplanner.app.ui.presentation.exams.ExamsUiState
import ir.courseplanner.app.util.EpochTime
import ir.courseplanner.app.util.JalaliDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * End-to-end ViewModel coverage for exam-center scenarios A–K on the real
 * repository (in-memory Room) and DataStore preferences with a fixed clock:
 * add/validation/duplicate, reminders, editing, deletion, calendar/list view,
 * history, registration banner dismissal and missing semester configuration.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@kotlin.OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ExamCenterViewModelTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: CourseRepository
    private lateinit var preferences: PreferencesManager
    private lateinit var viewModel: CoursePlannerViewModel
    private lateinit var collectorScope: CoroutineScope

    private val today = 20_001L
    private val examDay = today + 10

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = CourseRepository(
            db,
            db.courseDao(),
            db.sectionDao(),
            db.documentDao(),
            db.passedCourseDao(),
            db.attendanceDao()
        )
        preferences = PreferencesManager(context)
        viewModel = CoursePlannerViewModel(
            application = ApplicationProvider.getApplicationContext<Application>(),
            repository = repository,
            preferencesManager = preferences
        )
        viewModel.examNowMillisOverride = EpochTime.localDateTimeMillis(today, 10 * 60)
        collectorScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        collectorScope.launch { viewModel.examsUiState.collect { } }
        collectorScope.launch { viewModel.userPreferences.collect { } }
    }

    @After
    fun tearDown() {
        collectorScope.cancel()
        if (::viewModel.isInitialized) viewModel.cancelForTest()
        Dispatchers.resetMain()
        db.close()
    }

    private suspend fun seedCourse(
        code: String,
        name: String = "درس $code",
        archived: Boolean = false
    ): Long = db.courseDao().insertCourse(
        Course(
            code = code,
            name = name,
            department = "مهندسی",
            credits = 3,
            isSelectedForGeneration = !archived,
            isArchived = archived
        )
    )

    private fun jalaliInput(epochDay: Long): String {
        val ymd = JalaliDate.fromEpochDay(epochDay)!!
        return "${ymd.year}/${ymd.month.toString().padStart(2, '0')}/" +
            ymd.day.toString().padStart(2, '0')
    }

    private suspend fun awaitState(predicate: (ExamsUiState) -> Boolean): ExamsUiState =
        withTimeout(10_000) { viewModel.examsUiState.first(predicate) }

    private fun fillForm(
        courseId: Long,
        date: String = jalaliInput(examDay),
        time: String = "09:30",
        location: String = "سالن ۱",
        notes: String = "یادداشت"
    ) {
        viewModel.onExamsEvent(ExamsEvent.UpdateFormCourse(courseId))
        viewModel.onExamsEvent(ExamsEvent.UpdateFormDate(date))
        viewModel.onExamsEvent(ExamsEvent.UpdateFormTime(time))
        viewModel.onExamsEvent(ExamsEvent.UpdateFormLocation(location))
        viewModel.onExamsEvent(ExamsEvent.UpdateFormNotes(notes))
    }

    // ------------------------------------------------- A: add + validation

    @Test
    fun `add exam validates required fields preserves the draft and then saves`() = runBlocking {
        val courseId = seedCourse("MATH101", "ریاضی")
        viewModel.onExamsEvent(ExamsEvent.OpenAddExam)
        assertNotNull(viewModel.examsUiState.value.form)

        viewModel.onExamsEvent(ExamsEvent.UpdateFormLocation("سالن ۲"))
        viewModel.onExamsEvent(ExamsEvent.SubmitExamForm)
        val invalid = viewModel.examsUiState.value.form!!
        assertNotNull(invalid.courseError)
        assertNotNull(invalid.dateError)
        assertEquals("سالن ۲", invalid.location)
        assertTrue(viewModel.examsUiState.value.exams.isEmpty())

        viewModel.onExamsEvent(ExamsEvent.UpdateFormCourse(courseId))
        viewModel.onExamsEvent(ExamsEvent.UpdateFormDate("1404/13/40"))
        viewModel.onExamsEvent(ExamsEvent.UpdateFormTime("25:99"))
        viewModel.onExamsEvent(ExamsEvent.SubmitExamForm)
        val stillInvalid = viewModel.examsUiState.value.form!!
        assertNull(stillInvalid.courseError)
        assertNotNull(stillInvalid.dateError)
        assertNotNull(stillInvalid.timeError)
        assertEquals(courseId, stillInvalid.courseId)

        viewModel.onExamsEvent(ExamsEvent.UpdateFormDate(jalaliInput(examDay)))
        viewModel.onExamsEvent(ExamsEvent.UpdateFormTime("۹:۳۰"))
        viewModel.onExamsEvent(ExamsEvent.UpdateFormType(ExamType.MIDTERM))
        viewModel.onExamsEvent(ExamsEvent.SubmitExamForm)

        val state = awaitState { it.exams.size == 1 && it.form == null }
        val saved = state.exams.single()
        assertEquals(courseId, saved.course.id)
        assertEquals(ExamType.MIDTERM, saved.exam.examType)
        assertEquals(examDay, saved.exam.examDateEpochDay)
        assertEquals("09:30", saved.exam.examTime)
        assertEquals("سالن ۲", saved.exam.location)
        assertTrue(saved.exam.remind7Days && saved.exam.remind3Days && saved.exam.remind1Day)
        assertNull(state.detailsExam)
    }

    @Test
    fun `duplicate exam is rejected inline while another type or date is accepted`() = runBlocking {
        val courseId = seedCourse("PHYS101", "فیزیک")
        viewModel.onExamsEvent(ExamsEvent.OpenAddExam)
        fillForm(courseId)
        viewModel.onExamsEvent(ExamsEvent.SubmitExamForm)
        awaitState { it.exams.size == 1 && it.form == null }

        viewModel.onExamsEvent(ExamsEvent.OpenAddExam)
        fillForm(courseId)
        viewModel.onExamsEvent(ExamsEvent.SubmitExamForm)
        val duplicate = awaitState { it.form?.generalError != null }.form!!
        assertTrue(duplicate.generalError!!.contains("قبلاً ثبت شده"))
        assertEquals(courseId, duplicate.courseId)
        assertEquals("سالن ۱", duplicate.location)
        assertEquals(1, repository.getExamsOnce().size)

        // Different type on the same date is allowed and closes the form.
        viewModel.onExamsEvent(ExamsEvent.UpdateFormType(ExamType.QUIZ))
        viewModel.onExamsEvent(ExamsEvent.SubmitExamForm)
        val afterQuiz = awaitState { it.exams.size == 2 && it.form == null }
        assertEquals(
            setOf(ExamType.FINAL, ExamType.QUIZ),
            afterQuiz.exams.map { it.exam.examType }.toSet()
        )

        // Same type on another date is allowed too.
        viewModel.onExamsEvent(ExamsEvent.OpenAddExam)
        fillForm(courseId, date = jalaliInput(examDay + 5))
        viewModel.onExamsEvent(ExamsEvent.SubmitExamForm)
        val third = awaitState { it.exams.size == 3 && it.form == null }
        assertEquals(3, third.exams.size)
    }

    // -------------------------------------------- B/D/E: reminders/edit/delete

    @Test
    fun `per-exam reminder toggles and disable-all persist and global prefs gate intervals`() = runBlocking {
        val courseId = seedCourse("CHEM101", "شیمی")
        val id = repository.addExam(
            courseId = courseId,
            examType = ExamType.FINAL,
            examDateEpochDay = examDay
        )
        val initial = awaitState { it.exams.any { it.exam.id == id } }
        assertEquals(
            listOf(7, 3, 1),
            ExamCenterEngine.effectiveReminderIntervals(
                initial.preferences,
                initial.exams.single().exam
            )
        )

        viewModel.onExamsEvent(ExamsEvent.SetExamReminder(id, 3, false))
        val oneOff = awaitState { it.exams.single().exam.remind3Days.not() }
        assertEquals(
            listOf(7, 1),
            ExamCenterEngine.effectiveReminderIntervals(
                oneOff.preferences,
                oneOff.exams.single().exam
            )
        )

        viewModel.onExamsEvent(ExamsEvent.SetExamReminder7Days(false))
        val globalOff = awaitState { it.preferences.examReminder7DaysEnabled.not() }
        assertEquals(
            listOf(1),
            ExamCenterEngine.effectiveReminderIntervals(
                globalOff.preferences,
                globalOff.exams.single().exam
            )
        )
        viewModel.onExamsEvent(ExamsEvent.SetExamReminder7Days(true))
        awaitState { it.preferences.examReminder7DaysEnabled }

        viewModel.onExamsEvent(ExamsEvent.DisableAllExamReminders(id))
        val allOff = awaitState {
            it.exams.single().exam.let { e -> !e.remind7Days && !e.remind3Days && !e.remind1Day }
        }
        assertTrue(
            ExamCenterEngine.effectiveReminderIntervals(
                allOff.preferences,
                allOff.exams.single().exam
            ).isEmpty()
        )
    }

    @Test
    fun `edit exam prefills Persian date updates date time and keeps reminders`() = runBlocking {
        val courseId = seedCourse("CS101", "برنامه‌نویسی")
        val id = repository.addExam(
            courseId = courseId,
            examType = ExamType.FINAL,
            examDateEpochDay = examDay,
            examTime = "08:00",
            remind7Days = false,
            remind3Days = true,
            remind1Day = false
        )
        awaitState { it.exams.any { it.exam.id == id } }
        viewModel.onExamsEvent(ExamsEvent.OpenEditExam(id))
        val form = viewModel.examsUiState.value.form!!
        assertEquals(id, form.examId)
        assertEquals(courseId, form.courseId)
        assertEquals(JalaliDate.toFaDigits(jalaliInput(examDay)), form.examDate)
        assertTrue(form.examDate.any { it in '۰'..'۹' })
        assertEquals("08:00", form.examTime)
        assertFalse(form.remind7Days)
        assertTrue(form.remind3Days)
        assertFalse(form.remind1Day)

        viewModel.onExamsEvent(ExamsEvent.UpdateFormDate(jalaliInput(examDay + 7)))
        viewModel.onExamsEvent(ExamsEvent.UpdateFormTime("14:15"))
        viewModel.onExamsEvent(ExamsEvent.ToggleFormReminder(1))
        viewModel.onExamsEvent(ExamsEvent.SubmitExamForm)
        val updated = awaitState {
            it.form == null && it.exams.single().exam.examDateEpochDay == examDay + 7
        }.exams.single().exam
        assertEquals(id, updated.id)
        assertEquals("14:15", updated.examTime)
        assertFalse(updated.remind7Days)
        assertTrue(updated.remind3Days)
        assertTrue(updated.remind1Day)
    }

    @Test
    fun `delete requires confirmation and removes only the chosen exam`() = runBlocking {
        val courseId = seedCourse("ELEC101", "الکترونیک")
        val first = repository.addExam(
            courseId = courseId,
            examType = ExamType.MIDTERM,
            examDateEpochDay = examDay - 20
        )
        val second = repository.addExam(
            courseId = courseId,
            examType = ExamType.FINAL,
            examDateEpochDay = examDay
        )
        val loaded = awaitState { it.exams.size == 2 }

        viewModel.onExamsEvent(ExamsEvent.RequestDeleteExam(first))
        assertEquals(first, viewModel.examsUiState.value.deleteConfirmExamId)
        assertEquals(2, repository.getExamsOnce().size)
        viewModel.onExamsEvent(ExamsEvent.CancelDeleteExam)
        assertNull(viewModel.examsUiState.value.deleteConfirmExamId)
        assertEquals(2, repository.getExamsOnce().size)

        viewModel.onExamsEvent(ExamsEvent.OpenExamDetails(second))
        assertEquals(second, viewModel.examsUiState.value.detailsExam?.exam?.id)
        viewModel.onExamsEvent(ExamsEvent.RequestDeleteExam(second))
        viewModel.onExamsEvent(ExamsEvent.ConfirmDeleteExam)
        val after = awaitState { it.exams.size == 1 && it.deleteConfirmExamId == null }
        assertEquals(first, after.exams.single().exam.id)
        assertNull(after.detailsExam)
        // The past exam remains in history and is never auto-deleted.
        assertTrue(loaded.past.any { it.exam.id == first })
        assertEquals(listOf(first), after.past.map { it.exam.id })
        assertTrue(after.upcoming.isEmpty())
    }

    // ------------------------------------------------ F/G: calendar/list/history

    @Test
    fun `view mode is remembered and calendar selection lists that day exams`() = runBlocking {
        val c1 = seedCourse("C1", "درس یک")
        val c2 = seedCourse("C2", "درس دو")
        val sameDayA = repository.addExam(
            courseId = c1,
            examType = ExamType.FINAL,
            examDateEpochDay = examDay,
            examTime = "14:00"
        )
        val sameDayB = repository.addExam(
            courseId = c2,
            examType = ExamType.MIDTERM,
            examDateEpochDay = examDay,
            examTime = "08:00"
        )
        awaitState { it.exams.size == 2 }

        assertEquals(EXAM_VIEW_MODE_CALENDAR, viewModel.examsUiState.value.viewMode)
        viewModel.onExamsEvent(ExamsEvent.SelectViewMode(EXAM_VIEW_MODE_LIST))
        val listState = awaitState { it.viewMode == EXAM_VIEW_MODE_LIST }
        assertEquals(EXAM_VIEW_MODE_LIST, listState.preferences.examViewMode)
        assertEquals(EXAM_VIEW_MODE_LIST, preferences.preferences.first().examViewMode)

        viewModel.onExamsEvent(ExamsEvent.SelectViewMode(EXAM_VIEW_MODE_CALENDAR))
        awaitState { it.viewMode == EXAM_VIEW_MODE_CALENDAR }

        viewModel.onExamsEvent(ExamsEvent.SelectDate(examDay))
        val selected = awaitState { it.selectedDateEpochDay == examDay }
        assertEquals(listOf(sameDayB, sameDayA), selected.selectedDayExams.map { it.exam.id })
        assertEquals(2, selected.examsOnDay(examDay).size)

        // Selecting a day without exams yields an empty day (not null).
        viewModel.onExamsEvent(ExamsEvent.SelectDate(examDay + 1))
        val emptyDay = awaitState { it.selectedDateEpochDay == examDay + 1 }
        assertTrue(emptyDay.selectedDayExams.isEmpty())

        // Month navigation moves across Jalali months and clears the selection.
        val startYm = ExamCenterEngine.currentYearMonth(today)
        viewModel.onExamsEvent(ExamsEvent.NextMonth)
        val next = awaitState { it.selectedDateEpochDay == null }
        assertTrue(
            next.calendarYear != startYm.year || next.calendarMonth != startYm.month
        )
        viewModel.onExamsEvent(ExamsEvent.GoToToday)
        val backToday = awaitState { it.selectedDateEpochDay == today }
        val todayYm = ExamCenterEngine.currentYearMonth(today)
        assertEquals(todayYm.year, backToday.calendarYear)
        assertEquals(todayYm.month, backToday.calendarMonth)
    }

    @Test
    fun `past exams stay in history while upcoming excludes them`() = runBlocking {
        val courseId = seedCourse("HIST101", "تاریخ")
        val pastId = repository.addExam(
            courseId = courseId,
            examType = ExamType.MIDTERM,
            examDateEpochDay = today - 1
        )
        val upcomingId = repository.addExam(
            courseId = courseId,
            examType = ExamType.FINAL,
            examDateEpochDay = today
        )
        val state = awaitState { it.exams.size == 2 }
        assertEquals(listOf(upcomingId), state.upcoming.map { it.exam.id })
        assertEquals(listOf(pastId), state.past.map { it.exam.id })
        assertEquals(upcomingId, state.nearestUpcoming?.exam?.id)
        assertEquals("امروز", ExamCenterEngine.countdownLabel(state.upcoming.single().exam, today))
        assertEquals(2, state.exams.size)
    }

    @Test
    fun `archived courses are excluded from active courses and missing exam list`() = runBlocking {
        seedCourse("ACT101", "فعال")
        seedCourse("ARC101", "بایگانی", archived = true)
        val state = awaitState { it.activeCourses.size == 1 }
        assertEquals(listOf("ACT101"), state.activeCourses.map { it.code })
        assertEquals(listOf("ACT101"), state.missingExamCourses.map { it.code })
    }

    // --------------------------------------- H–K: registration reminder states

    @Test
    fun `registration reminder shows at 70 percent lists missing courses and can be dismissed`() = runBlocking {
        val registered = seedCourse("REG101", "ثبت‌شده")
        seedCourse("MISS101", "بدون تاریخ")
        seedCourse("OLD101", "بایگانی", archived = true)
        preferences.setNotificationsEnabled(true)
        preferences.setSemesterStartEpochDay(today - 49)
        preferences.setSemesterWeeks(10)
        repository.addExam(
            courseId = registered,
            examType = ExamType.FINAL,
            examDateEpochDay = examDay
        )
        val state = awaitState {
            it.exams.size == 1 &&
                it.preferences.semesterStartEpochDay != null &&
                it.preferences.semesterWeeks == 10
        }
        assertEquals(70, state.semesterProgress.percent)
        val decision = state.registrationReminder
        assertNotNull(decision)
        assertEquals(1, decision!!.stage)
        assertEquals(listOf("MISS101"), decision.missingCourses.map { it.code })

        viewModel.onExamsEvent(ExamsEvent.DismissRegistrationReminder(1))
        val dismissed = awaitState { it.preferences.examRegistrationFirstDismissed }
        assertNull(dismissed.registrationReminder)

        // Once the missing course also gets an exam, no reminder state remains.
        viewModel.onExamsEvent(ExamsEvent.OpenAddExamForCourse(decision.missingCourses.single().id))
        val form = viewModel.examsUiState.value.form!!
        assertEquals(decision.missingCourses.single().id, form.courseId)
        viewModel.onExamsEvent(ExamsEvent.UpdateFormDate(jalaliInput(examDay + 2)))
        viewModel.onExamsEvent(ExamsEvent.SubmitExamForm)
        val completed = awaitState { it.exams.size == 2 && it.form == null }
        assertTrue(completed.missingExamCourses.isEmpty())
        assertNull(completed.registrationReminder)
    }

    @Test
    fun `missing semester dates mark progress unconfigured and suppress registration reminder`() = runBlocking {
        seedCourse("NODATE101", "درس")
        val initial = awaitState { it.activeCourses.isNotEmpty() }
        assertNull(initial.preferences.semesterStartEpochDay)
        assertTrue(initial.semesterDatesInvalid)
        assertNull(initial.registrationReminder)
        assertEquals(0, initial.semesterProgress.percent)
        assertFalse(initial.semesterProgress.isConfigured)

        // Even with an exam missing, disabling global notifications suppresses everything.
        preferences.setSemesterStartEpochDay(today - 49)
        preferences.setSemesterWeeks(10)
        preferences.setNotificationsEnabled(false)
        val disabled = awaitState {
            it.preferences.semesterStartEpochDay != null && !it.preferences.notificationsEnabled
        }
        assertFalse(disabled.semesterDatesInvalid)
        assertNull(disabled.registrationReminder)

        preferences.setNotificationsEnabled(true)
        preferences.setExamRegistrationReminderEnabled(false)
        val registrationDisabled = awaitState {
            it.preferences.notificationsEnabled && !it.preferences.examRegistrationReminderEnabled
        }
        assertNull(registrationDisabled.registrationReminder)
    }
}
