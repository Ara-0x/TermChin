package ir.courseplanner.app.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import ir.courseplanner.app.data.backup.BackupFormatException
import ir.courseplanner.app.data.local.AppDatabase
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.DataCounts
import ir.courseplanner.app.data.model.DataDeletionSelection
import ir.courseplanner.app.data.model.Exam
import ir.courseplanner.app.data.model.ExamType
import ir.courseplanner.app.util.JalaliDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Persistence contract of the exam management center on a real in-memory Room:
 * active-course FK validation, duplicate rejection, multiple exams per course,
 * per-exam reminder flags, cascade delete, backup snapshot + restore remap,
 * deletion counts and non-destructive defaults.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExamRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: CourseRepository

    private val examDay = JalaliDate.toEpochDay(1404, 7, 20)!!

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = CourseRepository(
            db = db,
            courseDao = db.courseDao(),
            sectionDao = db.sectionDao(),
            documentDao = db.documentDao(),
            passedCourseDao = db.passedCourseDao(),
            attendanceDao = db.attendanceDao()
        )
    }

    @After
    fun teardown() {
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

    @Test
    fun `add exam persists normalized fields with all three reminders on by default`() = runBlocking {
        val courseId = seedCourse("MATH101", "ریاضی")
        val id = repository.addExam(
            courseId = courseId,
            examType = ExamType.MIDTERM,
            examDateEpochDay = examDay,
            examTime = "09:30",
            location = "سالن ۱",
            notes = "فصل ۱ تا ۴",
            nowMillis = 1_000L
        )

        val saved = repository.getExamsOnce().single()
        assertEquals(id, saved.id)
        assertEquals(courseId, saved.courseId)
        assertEquals(ExamType.MIDTERM, saved.examType)
        assertEquals(examDay, saved.examDateEpochDay)
        assertEquals("09:30", saved.examTime)
        assertEquals("سالن ۱", saved.location)
        assertEquals("فصل ۱ تا ۴", saved.notes)
        assertTrue(saved.remind7Days)
        assertTrue(saved.remind3Days)
        assertTrue(saved.remind1Day)
        assertEquals(1_000L, saved.createdAt)
        assertEquals(1_000L, saved.updatedAt)
        assertEquals(listOf(saved), repository.exams.first())
    }

    @Test
    fun `duplicate course type date is rejected while different type or date is allowed`() = runBlocking {
        val courseId = seedCourse("PHYS101")
        repository.addExam(
            courseId = courseId,
            examType = ExamType.FINAL,
            examDateEpochDay = examDay
        )

        val duplicate = runCatching {
            repository.addExam(
                courseId = courseId,
                examType = ExamType.FINAL,
                examDateEpochDay = examDay,
                examTime = "10:00"
            )
        }
        assertTrue(duplicate.isFailure)
        assertTrue(duplicate.exceptionOrNull() is IllegalArgumentException)

        // Another type on the same day and another date for the same type are allowed.
        repository.addExam(
            courseId = courseId,
            examType = ExamType.MIDTERM,
            examDateEpochDay = examDay
        )
        repository.addExam(
            courseId = courseId,
            examType = ExamType.FINAL,
            examDateEpochDay = examDay + 5
        )
        assertEquals(3, repository.getExamsOnce().size)
    }

    @Test
    fun `exam requires an existing active course`() = runBlocking {
        val missing = runCatching {
            repository.addExam(courseId = 999L, examType = ExamType.FINAL, examDateEpochDay = examDay)
        }
        assertTrue(missing.isFailure)

        val archivedId = seedCourse("OLD101", archived = true)
        val archived = runCatching {
            repository.addExam(courseId = archivedId, examType = ExamType.FINAL, examDateEpochDay = examDay)
        }
        assertTrue(archived.isFailure)

        val invalidDate = runCatching {
            repository.addExam(courseId = seedCourse("NEW101"), examType = ExamType.FINAL, examDateEpochDay = -5L)
        }
        assertTrue(invalidDate.isFailure)
        assertTrue(repository.getExamsOnce().isEmpty())
    }

    @Test
    fun `update exam changes date and fields and never duplicates itself`() = runBlocking {
        val courseId = seedCourse("CS101")
        val id = repository.addExam(
            courseId = courseId,
            examType = ExamType.FINAL,
            examDateEpochDay = examDay,
            nowMillis = 100L
        )
        repository.updateExam(
            examId = id,
            courseId = courseId,
            examType = ExamType.FINAL,
            examDateEpochDay = examDay + 7,
            examTime = "14:00",
            location = "کلاس ۲۰",
            notes = "به‌روزرسانی",
            remind7Days = true,
            remind3Days = false,
            remind1Day = true,
            nowMillis = 200L
        )
        val updated = repository.getExamsOnce().single()
        assertEquals(examDay + 7, updated.examDateEpochDay)
        assertEquals("14:00", updated.examTime)
        assertEquals("کلاس ۲۰", updated.location)
        assertEquals("به‌روزرسانی", updated.notes)
        assertEquals(false, updated.remind3Days)
        assertEquals(100L, updated.createdAt)
        assertEquals(200L, updated.updatedAt)
    }

    @Test
    fun `reminder flags toggle individually and disable all`() = runBlocking {
        val courseId = seedCourse("CHEM101")
        val id = repository.addExam(
            courseId = courseId,
            examType = ExamType.QUIZ,
            examDateEpochDay = examDay
        )
        repository.updateExamReminderFlags(
            examId = id,
            remind7Days = false,
            remind3Days = true,
            remind1Day = true,
            nowMillis = 300L
        )
        var exam = repository.getExamsOnce().single()
        assertEquals(false, exam.remind7Days)
        assertEquals(true, exam.remind3Days)
        assertEquals(true, exam.remind1Day)

        repository.updateExamReminderFlags(
            examId = id,
            remind7Days = false,
            remind3Days = false,
            remind1Day = false,
            nowMillis = 400L
        )
        exam = repository.getExamsOnce().single()
        assertEquals(false, exam.remind7Days)
        assertEquals(false, exam.remind3Days)
        assertEquals(false, exam.remind1Day)
    }

    @Test
    fun `deleting an exam removes only that row and deleting a course cascades its exams`() = runBlocking {
        val c1 = seedCourse("C1")
        val c2 = seedCourse("C2")
        val e1 = repository.addExam(courseId = c1, examType = ExamType.FINAL, examDateEpochDay = examDay)
        val e2 = repository.addExam(courseId = c2, examType = ExamType.FINAL, examDateEpochDay = examDay)

        repository.deleteExam(e1)
        assertEquals(listOf(e2), repository.getExamsOnce().map { it.id })

        db.courseDao().deleteCourseById(c2)
        assertTrue(repository.getExamsOnce().isEmpty())
        // Only the owning course was removed; the other course survives.
        assertEquals(listOf(c1), db.courseDao().getAllCoursesOnce().map { it.id })
    }

    @Test
    fun `data counts and selective clearing include exams without touching courses`() = runBlocking {
        val courseId = seedCourse("ELEC101")
        repository.addExam(courseId = courseId, examType = ExamType.FINAL, examDateEpochDay = examDay)
        repository.addExam(
            courseId = courseId,
            examType = ExamType.MIDTERM,
            examDateEpochDay = examDay - 10
        )

        val counts = repository.dataCounts.first { it.exams == 2 }
        assertEquals(2, counts.exams)
        assertEquals(1, counts.myCourses)
        assertEquals(
            DataCounts(
                enrolledSections = 0,
                myCourses = 1,
                catalogCourses = 0,
                documents = 0,
                passedCourses = 0,
                attendanceRecords = 0,
                exams = 2
            ),
            counts
        )

        repository.clearData(DataDeletionSelection(exams = true))
        assertTrue(repository.getExamsOnce().isEmpty())
        assertEquals(1, db.courseDao().getAllCoursesOnce().size)
    }

    @Test
    fun `backup snapshot and restore remap exam course ids and preserve reminder flags`() = runBlocking {
        val c1 = seedCourse("M1")
        val c2 = seedCourse("M2")
        val e1 = repository.addExam(
            courseId = c1,
            examType = ExamType.MIDTERM,
            examDateEpochDay = examDay,
            examTime = "08:00",
            remind7Days = false,
            remind3Days = true,
            remind1Day = false
        )
        repository.addExam(
            courseId = c2,
            examType = ExamType.FINAL,
            examDateEpochDay = examDay + 3
        )

        val backup = repository.snapshotBackupData()
        assertEquals(2, backup.exams.size)

        // Wipe everything and restore: exam ids and course ids are remapped consistently.
        repository.restoreBackup(
            data = backup.copy(
                courses = backup.courses.map { cws ->
                    cws.copy(course = cws.course.copy(id = cws.course.id + 100))
                },
                exams = backup.exams.map { exam ->
                    exam.copy(
                        id = exam.id + 100,
                        courseId = exam.courseId + 100
                    )
                }
            )
        )
        val restored = repository.getExamsOnce().sortedBy { it.examType }
        assertEquals(2, restored.size)
        assertEquals(setOf(ExamType.MIDTERM, ExamType.FINAL), restored.map { it.examType }.toSet())
        val restoredMidterm = restored.first { it.examType == ExamType.MIDTERM }
        assertEquals("08:00", restoredMidterm.examTime)
        assertEquals(false, restoredMidterm.remind7Days)
        assertEquals(true, restoredMidterm.remind3Days)
        assertEquals(false, restoredMidterm.remind1Day)
        assertNotEquals(e1, restoredMidterm.id)
        val courseIds = db.courseDao().getAllCoursesOnce().map { it.id }.toSet()
        assertTrue(restored.all { it.courseId in courseIds })
    }

    @Test
    fun `restore rejects exams that reference a missing course before touching existing data`() = runBlocking {
        val courseId = seedCourse("KEEP1")
        repository.addExam(courseId = courseId, examType = ExamType.FINAL, examDateEpochDay = examDay)
        val before = repository.getExamsOnce()

        val failure = runCatching {
            repository.restoreBackup(
                data = repository.snapshotBackupData().copy(
                    exams = listOf(
                        Exam(
                            id = 1L,
                            courseId = 404L,
                            examType = ExamType.FINAL,
                            examDateEpochDay = examDay
                        )
                    )
                )
            )
        }
        assertTrue(failure.isFailure)
        assertTrue(failure.exceptionOrNull() is BackupFormatException)
        assertEquals(before, repository.getExamsOnce())
        assertNull(repository.getExamsOnce().firstOrNull { it.courseId == 404L })
    }
}
