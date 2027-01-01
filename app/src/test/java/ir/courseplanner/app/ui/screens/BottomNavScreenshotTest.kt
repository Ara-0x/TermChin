package ir.courseplanner.app.ui.screens

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.LayoutDirection
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import ir.courseplanner.app.TermChinBottomBar
import ir.courseplanner.app.data.local.AppDatabase
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.CourseSection
import ir.courseplanner.app.data.model.Exam
import ir.courseplanner.app.data.model.ExamType
import ir.courseplanner.app.data.preferences.AppColorTheme
import ir.courseplanner.app.data.preferences.PreferencesManager
import ir.courseplanner.app.data.repository.CourseRepository
import ir.courseplanner.app.ui.AppDestination
import ir.courseplanner.app.ui.CoursePlannerViewModel
import ir.courseplanner.app.ui.cancelForTest
import ir.courseplanner.app.ui.theme.AuroraBackground
import ir.courseplanner.app.ui.theme.MyApplicationTheme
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
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Visual captures of the real app shell with the new floating navigation bar. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [34])
@kotlin.OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class BottomNavScreenshotTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var db: AppDatabase
    private lateinit var viewModel: CoursePlannerViewModel
    private lateinit var collectorScope: CoroutineScope

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val context = ApplicationProvider.getApplicationContext<Context>()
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
        val preferences = PreferencesManager(context)
        viewModel = CoursePlannerViewModel(
            application = ApplicationProvider.getApplicationContext<Application>(),
            repository = repository,
            preferencesManager = preferences
        )
        collectorScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        collectorScope.launch {
            launch { viewModel.enrolledSections.collect { } }
            launch { viewModel.coursesWithSections.collect { } }
            launch { viewModel.attendanceRecords.collect { } }
            launch { viewModel.documentsWithCourse.collect { } }
            launch { viewModel.passedCourses.collect { } }
            launch { viewModel.currentTermCourseCount.collect { } }
            launch { viewModel.allCourses.collect { } }
            launch { viewModel.departmentNames.collect { } }
            launch { viewModel.coursesUiState.collect { } }
            launch { viewModel.examsUiState.collect { } }
        }
    }

    @After
    fun tearDown() {
        collectorScope.cancel()
        if (::viewModel.isInitialized) viewModel.cancelForTest()
        Dispatchers.resetMain()
        db.close()
    }

    @Test
    fun bottom_nav_home_dark() {
        runBlocking {
            seedAndCapture(
                name = "design_bottom_nav_home_dark",
                dark = true,
                selected = AppDestination.HOME
            ) { modifier ->
                HomeScreen(viewModel = viewModel, modifier = modifier)
            }
        }
    }

    @Test
    fun bottom_nav_home_light() {
        runBlocking {
            seedAndCapture(
                name = "design_bottom_nav_home_light",
                dark = false,
                selected = AppDestination.HOME
            ) { modifier ->
                HomeScreen(viewModel = viewModel, modifier = modifier)
            }
        }
    }

    @Test
    fun bottom_nav_courses_dark() {
        runBlocking {
            seedAndCapture(
                name = "design_bottom_nav_courses_dark",
                dark = true,
                selected = AppDestination.COURSES
            ) { modifier ->
                CoursesScreen(viewModel = viewModel, modifier = modifier)
            }
        }
    }

    @Test
    fun bottom_nav_exams_dark() {
        runBlocking {
            seedAndCapture(
                name = "design_bottom_nav_exams_dark",
                dark = true,
                selected = AppDestination.EXAMS,
                extraSeed = { courseIds ->
                    val today = JalaliDate.todayEpochDay()
                    db.examDao().insertExam(
                        Exam(
                            courseId = courseIds[0],
                            examType = ExamType.MIDTERM,
                            examDateEpochDay = today + 2,
                            examTime = "10:00",
                            location = "کلاس ۲۰۴"
                        )
                    )
                    db.examDao().insertExam(
                        Exam(
                            courseId = courseIds[1],
                            examType = ExamType.FINAL,
                            examDateEpochDay = today + 7,
                            examTime = "13:30",
                            location = "آزمایشگاه ۲"
                        )
                    )
                    db.examDao().insertExam(
                        Exam(
                            courseId = courseIds[2],
                            examType = ExamType.QUIZ,
                            examDateEpochDay = today + 14,
                            examTime = "08:00",
                            location = "کلاس ۱۰۱"
                        )
                    )
                }
            ) { modifier ->
                ExamsScreen(viewModel = viewModel, modifier = modifier)
            }
        }
    }

    private suspend fun seedAndCapture(
        name: String,
        dark: Boolean,
        selected: AppDestination,
        extraSeed: (suspend (List<Long>) -> Unit)? = null,
        screen: @Composable (Modifier) -> Unit
    ) {
        val preferences = PreferencesManager(
            ApplicationProvider.getApplicationContext()
        )
        preferences.setStudentProfile(
            name = "امیررضا",
            major = "مهندسی کامپیوتر",
            semester = "نیم‌سال اول ۱۴۰۴"
        )
        val now = dashboardNow(System.currentTimeMillis())
        preferences.setSemesterStartEpochDay(now.epochDay - 42)
        preferences.setCreditTarget(20)
        withTimeout(10_000) {
            preferences.preferences.first { it.studentName == "امیررضا" }
        }

        val courseIds = listOf(
            seedCourse(
                code = "10103",
                name = "ریاضی عمومی ۱",
                day = now.appDayIdx,
                start = minutes(now.nowMinutes - 30),
                end = minutes(now.nowMinutes + 60),
                location = "کلاس ۲۰۴"
            ),
            seedCourse(
                code = "10201",
                name = "برنامه‌سازی پیشرفته",
                day = now.appDayIdx,
                start = minutes(now.nowMinutes + 120),
                end = minutes(now.nowMinutes + 210),
                location = "آزمایشگاه ۲"
            ),
            seedCourse(
                code = "10302",
                name = "ساختمان داده",
                day = now.appDayIdx,
                start = minutes(now.nowMinutes - 240),
                end = minutes(now.nowMinutes - 150),
                location = "کلاس ۱۰۱"
            ),
            seedCourse(
                code = "10404",
                name = "مدارهای الکتریکی",
                day = (now.appDayIdx + 1) % 6,
                start = "08:00",
                end = "09:30",
                location = "کلاس ۳۰۲"
            )
        )
        extraSeed?.invoke(courseIds)

        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalLayoutDirection provides LayoutDirection.Rtl
            ) {
                MyApplicationTheme(darkTheme = dark, colorTheme = AppColorTheme.INDIGO) {
                    AuroraBackground(modifier = Modifier.fillMaxSize()) {
                        Scaffold(
                            modifier = Modifier.fillMaxSize(),
                            containerColor = Color.Transparent,
                            bottomBar = {
                                TermChinBottomBar(
                                    current = selected,
                                    onNavigate = {}
                                )
                            }
                        ) { innerPadding ->
                            screen(
                                Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding)
                            )
                        }
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    private suspend fun seedCourse(
        code: String,
        name: String,
        day: Int,
        start: String,
        end: String,
        location: String
    ): Long {
        val courseId = db.courseDao().insertCourse(
            Course(code = code, name = name, credits = 3, isSelectedForGeneration = true)
        )
        val sectionId = db.sectionDao().insertSection(
            CourseSection(
                courseId = courseId,
                sectionCode = "1",
                instructor = "دکتر نمونه",
                isEnrolled = true
            )
        )
        db.sectionDao().insertSession(
            ClassSession(
                sectionId = sectionId,
                dayOfWeek = day,
                startTime = start,
                endTime = end,
                location = location
            )
        )
        return courseId
    }

    private fun minutes(value: Int): String {
        val wrapped = ((value % 1440) + 1440) % 1440
        return "%02d:%02d".format(wrapped / 60, wrapped % 60)
    }
}
