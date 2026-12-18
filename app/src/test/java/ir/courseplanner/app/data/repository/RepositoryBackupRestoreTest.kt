package ir.courseplanner.app.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import ir.courseplanner.app.data.backup.BackupData
import ir.courseplanner.app.data.backup.BackupFormatException
import ir.courseplanner.app.data.local.AppDatabase
import ir.courseplanner.app.data.model.AcademicTerm
import ir.courseplanner.app.data.model.ArchivedClassSession
import ir.courseplanner.app.data.model.ArchivedCourse
import ir.courseplanner.app.data.model.AttendanceRecord
import ir.courseplanner.app.data.model.AttendanceStatus
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.CourseDocument
import ir.courseplanner.app.data.model.CourseSection
import ir.courseplanner.app.data.model.DocumentCategory
import ir.courseplanner.app.data.model.PassedCourse
import ir.courseplanner.app.data.model.TermCourseStatus
import ir.courseplanner.app.data.model.WeekType
import ir.courseplanner.app.engine.BlockedSlot
import ir.courseplanner.app.engine.PlannerConstraints
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Full ZIP restore against a real (in-memory) Room database:
 * - every table is replaced atomically and old ids are remapped consistently;
 * - restored attachment URIs override document.fileUri per old document id;
 * - extra rows added after the backup disappear;
 * - repeating the restore is idempotent;
 * - malformed snapshots fail before touching existing data.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RepositoryBackupRestoreTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: CourseRepository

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

    private data class SeededIds(
        val courseId: Long,
        val sectionId: Long,
        val doc1Id: Long,
        val doc2Id: Long,
        val termId: Long
    )

    private suspend fun seedOriginal(): SeededIds {
        val courseId = db.courseDao().insertCourse(
            Course(
                code = "MATH101",
                name = "ریاضی ۱",
                department = "علوم پایه",
                credits = 3,
                isSelectedForGeneration = true,
                degree = "کارشناسی"
            )
        )
        val sectionId = db.sectionDao().insertSection(
            CourseSection(
                courseId = courseId,
                sectionCode = "01",
                instructor = "دکتر حسنی",
                capacity = 30,
                examDate = "1404/10/20",
                examStartTime = "08:30",
                examEndTime = "11:30",
                isEnrolled = true
            )
        )
        db.sectionDao().insertSession(
            ClassSession(
                sectionId = sectionId,
                dayOfWeek = 1,
                startTime = "08:00",
                endTime = "10:00",
                location = "کلاس ۱",
                weekType = WeekType.ODD_WEEKS
            )
        )
        val doc1Id = db.documentDao().insertDocument(
            CourseDocument(
                courseId = courseId,
                title = "جزوه ریاضی",
                category = DocumentCategory.PAMPHLET,
                contentNotes = "فصل ۱",
                fileUri = "content://old/notes.pdf",
                fileName = "notes.pdf",
                fileSizeBytes = 3L,
                isBookmarked = true,
                createdAt = 1_700_000_000_000L
            )
        )
        val doc2Id = db.documentDao().insertDocument(
            CourseDocument(
                courseId = courseId,
                title = "نمونه سوال",
                category = DocumentCategory.EXAM_SAMPLE,
                contentNotes = "",
                fileUri = "content://old/exam.pdf",
                fileName = "exam.pdf",
                fileSizeBytes = 7L,
                isBookmarked = false,
                createdAt = 1_700_000_000_100L
            )
        )
        db.passedCourseDao().insertPassedCourse(
            PassedCourse(
                code = "PHYS101",
                name = "فیزیک ۱",
                credits = 4,
                grade = "A",
                termLabel = "نیم‌سال اول",
                note = "قبولی",
                recordedAt = 1_700_000_000_200L
            )
        )
        db.attendanceDao().upsertAttendance(
            AttendanceRecord(
                sectionId = sectionId,
                dateEpochDay = 20_000L,
                startTime = "08:00",
                endTime = "10:00",
                status = AttendanceStatus.LATE,
                note = "ترافیک",
                updatedAt = 1_700_000_000_300L
            )
        )
        val termId = db.academicTermDao().insertTerm(
            AcademicTerm(
                name = "نیم‌سال اول ۱۴۰۳-۱۴۰۴",
                startEpochDay = 19_700L,
                endEpochDay = 20_100L,
                endedAt = 1_700_000_000_400L,
                note = "پایان ترم"
            )
        )
        val archivedIds = db.academicTermDao().insertArchivedCourses(
            listOf(
                ArchivedCourse(
                    termId = termId,
                    courseId = courseId,
                    code = "MATH101",
                    name = "ریاضی ۱",
                    credits = 3,
                    department = "علوم پایه",
                    sectionCode = "01",
                    instructor = "دکتر حسنی",
                    status = TermCourseStatus.PASSED,
                    grade = "۱۸.۵",
                    attendancePresent = 10,
                    attendanceAbsent = 2,
                    attendanceLate = 1,
                    attendanceExcused = 1,
                    archivedAt = 1_700_000_000_500L
                )
            )
        )
        db.academicTermDao().insertArchivedSessions(
            listOf(
                ArchivedClassSession(
                    archivedCourseId = archivedIds.first(),
                    dayOfWeek = 1,
                    startTime = "08:00",
                    endTime = "10:00",
                    location = "کلاس ۱",
                    weekType = WeekType.EVEN_WEEKS
                )
            )
        )
        return SeededIds(courseId, sectionId, doc1Id, doc2Id, termId)
    }

    private suspend fun captureFailure(block: suspend () -> Unit): BackupFormatException? {
        return try {
            block()
            null
        } catch (e: BackupFormatException) {
            e
        }
    }

    @Test
    fun `full restore remaps ids wipes extra rows and applies restored attachment uris`() = runBlocking {
        val ids = seedOriginal()
        val snapshot = repository.snapshotBackupData()
        assertEquals(1, snapshot.courses.size)
        assertEquals(2, snapshot.documents.size)
        assertEquals(1, snapshot.attendanceRecords.size)
        assertEquals(1, snapshot.academicTerms.size)

        // Rows added after the backup must disappear on restore.
        val extraCourseId = db.courseDao().insertCourse(
            Course(code = "EXTRA101", name = "درس اضافه")
        )
        val extraSectionId = db.sectionDao().insertSection(
            CourseSection(courseId = extraCourseId, sectionCode = "99", isEnrolled = true)
        )
        db.sectionDao().insertSession(
            ClassSession(
                sectionId = extraSectionId,
                dayOfWeek = 0,
                startTime = "08:00",
                endTime = "09:00"
            )
        )
        db.documentDao().insertDocument(
            CourseDocument(courseId = extraCourseId, title = "سند اضافه")
        )
        db.passedCourseDao().insertPassedCourse(
            PassedCourse(code = "EXTRA102", name = "درس اضافه")
        )
        db.attendanceDao().upsertAttendance(
            AttendanceRecord(
                sectionId = extraSectionId,
                dateEpochDay = 20_001L,
                startTime = "08:00",
                endTime = "09:00",
                status = AttendanceStatus.PRESENT
            )
        )
        val extraTermId = db.academicTermDao().insertTerm(
            AcademicTerm(
                name = "ترم اضافه",
                endEpochDay = 20_200L,
                endedAt = 1_700_000_001_000L
            )
        )
        db.academicTermDao().insertArchivedCourses(
            listOf(
                ArchivedCourse(
                    termId = extraTermId,
                    courseId = extraCourseId,
                    code = "EXTRA101",
                    name = "درس اضافه"
                )
            )
        )

        repository.restoreBackup(
            data = snapshot,
            attachmentUrisByDocumentId = mapOf(ids.doc1Id to "content://new/restored-notes.pdf")
        )

        val courses = db.courseDao().getAllCoursesOnce()
        assertEquals(listOf("MATH101"), courses.map { it.code })
        val restoredCourse = courses.single()
        assertNotEquals(ids.courseId, restoredCourse.id)
        assertTrue(restoredCourse.isSelectedForGeneration)
        assertEquals("کارشناسی", restoredCourse.degree)

        val restoredSections = db.sectionDao().getSectionsByCourseId(restoredCourse.id)
        assertEquals(1, restoredSections.size)
        val restoredSection = restoredSections.single()
        assertNotEquals(ids.sectionId, restoredSection.id)
        assertTrue(restoredSection.isEnrolled)
        val detail = db.sectionDao().getSectionWithDetailsById(restoredSection.id)
        assertNotNull(detail)
        assertEquals(1, detail!!.sessions.size)
        assertEquals("08:00", detail.sessions.single().startTime)
        assertEquals(WeekType.ODD_WEEKS, detail.sessions.single().weekType)

        val docs = db.documentDao().getAllDocumentsOnce().associateBy { it.title }
        assertEquals(setOf("جزوه ریاضی", "نمونه سوال"), docs.keys)
        val restoredDoc1 = docs.getValue("جزوه ریاضی")
        val restoredDoc2 = docs.getValue("نمونه سوال")
        assertEquals(restoredCourse.id, restoredDoc1.courseId)
        assertEquals("content://new/restored-notes.pdf", restoredDoc1.fileUri)
        assertEquals(restoredCourse.id, restoredDoc2.courseId)
        assertEquals("content://old/exam.pdf", restoredDoc2.fileUri)
        assertNotEquals(ids.doc1Id, restoredDoc1.id)
        assertNotEquals(ids.doc2Id, restoredDoc2.id)

        val passed = db.passedCourseDao().getAllPassedCoursesOnce()
        assertEquals(listOf("PHYS101"), passed.map { it.code })

        val attendance = db.attendanceDao().getAllAttendanceOnce()
        assertEquals(1, attendance.size)
        assertEquals(restoredSection.id, attendance.single().sectionId)
        assertEquals(AttendanceStatus.LATE, attendance.single().status)
        assertEquals("ترافیک", attendance.single().note)

        assertEquals(1, db.academicTermDao().getTermCount())
        assertEquals(1, db.academicTermDao().getArchivedCourseCount())
        val term = db.academicTermDao().getAllTermsOnce().single()
        assertNotEquals(ids.termId, term.term.id)
        assertEquals("نیم‌سال اول ۱۴۰۳-۱۴۰۴", term.term.name)
        val archivedCourse = term.courses.single()
        assertEquals(term.term.id, archivedCourse.course.termId)
        assertEquals(restoredCourse.id, archivedCourse.course.courseId)
        assertEquals("MATH101", archivedCourse.course.code)
        assertEquals(TermCourseStatus.PASSED, archivedCourse.course.status)
        assertEquals("۱۸.۵", archivedCourse.course.grade)
        assertEquals(1, archivedCourse.sessions.size)
        assertEquals(archivedCourse.course.id, archivedCourse.sessions.single().archivedCourseId)
        assertEquals(WeekType.EVEN_WEEKS, archivedCourse.sessions.single().weekType)
    }

    @Test
    fun `restoring the same snapshot twice is idempotent and keeps references consistent`() = runBlocking {
        val ids = seedOriginal()
        val snapshot = repository.snapshotBackupData()

        repository.restoreBackup(
            data = snapshot,
            attachmentUrisByDocumentId = mapOf(ids.doc1Id to "content://new/first.pdf")
        )
        val firstCourseId = db.courseDao().getCourseByCode("MATH101")!!.id
        val firstSectionId = db.sectionDao().getSectionsByCourseId(firstCourseId).single().id

        repository.restoreBackup(
            data = snapshot,
            attachmentUrisByDocumentId = mapOf(ids.doc1Id to "content://new/second.pdf")
        )

        val courses = db.courseDao().getAllCoursesOnce()
        assertEquals(1, courses.size)
        val courseId = courses.single().id
        assertNotEquals(firstCourseId, courseId)

        val sections = db.sectionDao().getSectionsByCourseId(courseId)
        assertEquals(1, sections.size)
        assertNotEquals(firstSectionId, sections.single().id)

        val docs = db.documentDao().getAllDocumentsOnce()
        assertEquals(2, docs.size)
        assertTrue(docs.all { it.courseId == courseId })
        assertEquals("content://new/second.pdf", docs.first { it.title == "جزوه ریاضی" }.fileUri)

        val attendance = db.attendanceDao().getAllAttendanceOnce()
        assertEquals(1, attendance.size)
        assertEquals(sections.single().id, attendance.single().sectionId)

        assertEquals(1, db.passedCourseDao().getPassedCourseCount())
        assertEquals(1, db.academicTermDao().getTermCount())
        assertEquals(1, db.academicTermDao().getArchivedCourseCount())
        val term = db.academicTermDao().getAllTermsOnce().single()
        val archived = term.courses.single()
        assertEquals(term.term.id, archived.course.termId)
        assertEquals(1, archived.sessions.size)
        assertEquals(archived.course.id, archived.sessions.single().archivedCourseId)
    }

    @Test
    fun `restore with invalid references throws and leaves existing data untouched`() = runBlocking {
        seedOriginal()
        val before = repository.snapshotBackupData()

        val danglingDocument = before.copy(
            documents = before.documents + CourseDocument(
                id = 9_999L,
                courseId = 404_404L,
                title = "یتیم"
            )
        )
        assertNotNull(captureFailure { repository.restoreBackup(danglingDocument) })
        assertEquals(before, repository.snapshotBackupData())

        val danglingAttendance = before.copy(
            attendanceRecords = before.attendanceRecords.map { it.copy(sectionId = 404_404L) }
        )
        assertNotNull(captureFailure { repository.restoreBackup(danglingAttendance) })
        assertEquals(before, repository.snapshotBackupData())

        val duplicateCourses = before.copy(courses = before.courses + before.courses)
        assertNotNull(captureFailure { repository.restoreBackup(duplicateCourses) })
        assertEquals(before, repository.snapshotBackupData())
    }

    @Test
    fun `planner constraints survive backup restore with locked ids remapped`() = runBlocking {
        val ids = seedOriginal()
        val snapshot = repository.snapshotBackupData().copy(
            plannerConstraints = PlannerConstraints(
                blockedSlots = listOf(BlockedSlot(1, "08:00", "10:00")),
                bannedInstructors = setOf("دکتر رضایی"),
                preferredInstructors = setOf("استاد احمدی"),
                lockedGroups = mapOf(ids.courseId to ids.sectionId),
                maxDaysPerWeek = 4
            )
        )

        repository.restoreBackup(snapshot)

        val newCourseId = db.courseDao().getCourseByCode("MATH101")!!.id
        val newSectionId = db.sectionDao().getSectionsByCourseId(newCourseId).single().id
        val restored = repository.getPlannerConstraintsOnce()
        assertEquals(listOf(BlockedSlot(1, "08:00", "10:00")), restored.blockedSlots)
        assertEquals(setOf("رضایی"), restored.bannedInstructors)
        assertEquals(setOf("احمدی"), restored.preferredInstructors)
        assertEquals(mapOf(newCourseId to newSectionId), restored.lockedGroups)
        assertEquals(4, restored.maxDaysPerWeek)

        // A legacy archive (default empty constraints) clears them on restore.
        repository.restoreBackup(BackupData())
        assertTrue(repository.getPlannerConstraintsOnce().isEmpty)
    }

    @Test
    fun `restoring an empty backup clears every table`() = runBlocking {
        seedOriginal()
        repository.savePlannerConstraints(
            PlannerConstraints(bannedInstructors = setOf("رضایی"), maxDaysPerWeek = 2)
        )

        repository.restoreBackup(BackupData())

        assertEquals(0, db.courseDao().getCourseCount())
        assertEquals(0, db.sectionDao().getEnrolledSections().first().size)
        assertEquals(0, db.documentDao().countDocuments())
        assertEquals(0, db.passedCourseDao().getPassedCourseCount())
        assertEquals(0, db.attendanceDao().getAttendanceCount())
        assertEquals(0, db.academicTermDao().getTermCount())
        assertEquals(0, db.academicTermDao().getArchivedCourseCount())
        assertTrue(repository.getPlannerConstraintsOnce().isEmpty)
    }
}
