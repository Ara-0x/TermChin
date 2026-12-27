package ir.courseplanner.app.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import ir.courseplanner.app.data.local.AppDatabase
import ir.courseplanner.app.data.model.AttendanceStatus
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.CourseDocument
import ir.courseplanner.app.data.model.CourseSection
import ir.courseplanner.app.data.model.DataDeletionSelection
import ir.courseplanner.app.data.model.DocumentCategory
import ir.courseplanner.app.data.model.SectionWithDetails
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
 * Data-integrity coverage for the redesigned Courses center:
 * - soft archive/restore preserves groups, sessions, documents and attendance;
 * - archived courses reject new groups, planner opt-in and enrollment;
 * - course-level timetable toggle can never enroll two groups of one course;
 * - group add/edit/delete keeps normalized uniqueness and the parent course;
 * - editing a course keeps every linked record (isolation);
 * - permanent deletion removes the course and its dependents only on request;
 * - catalog clear/schedule clear leave archived history intact.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CourseArchiveAndGroupsTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: CourseRepository

    @Before
    fun setup() = runBlocking {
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

    private suspend fun createCourse(
        code: String = "CE205",
        selected: Boolean = true,
        enrolled: Boolean = true,
    ): Long {
        repository.addManualCourse(
            course = Course(
                code = code,
                name = "درس $code",
                department = "مهندسی کامپیوتر",
                credits = 3,
                isSelectedForGeneration = selected
            ),
            section = CourseSection(
                courseId = 0,
                sectionCode = "01",
                instructor = "دکتر کریمی"
            ),
            sessions = listOf(
                ClassSession(
                    sectionId = 0,
                    dayOfWeek = 0,
                    startTime = "08:00",
                    endTime = "10:00",
                    location = "کلاس ۱۰۱"
                )
            )
        )
        val id = db.courseDao().getCourseByCode(code)!!.id
        if (enrolled) {
            val section = db.sectionDao().getSectionsByCourseId(id).single()
            db.sectionDao().setSectionEnrolled(section.id, true)
        }
        return id
    }

    private suspend fun sectionDetails(courseId: Long, code: String): SectionWithDetails =
        db.sectionDao().getAllSectionsWithDetails().first()
            .first { it.section.courseId == courseId && it.section.sectionCode == code }

    @Test
    fun `archive clears planner and timetable but preserves groups sessions documents and attendance`() =
        runBlocking {
            val courseId = createCourse(code = "ARCH101", selected = true, enrolled = true)
            val section = db.sectionDao().getSectionsByCourseId(courseId).single()
            repository.insertDocument(
                CourseDocument(
                    courseId = courseId,
                    title = "سرفصل درس",
                    category = DocumentCategory.PAMPHLET,
                    fileUri = "content://docs/syllabus.pdf",
                    fileName = "syllabus.pdf",
                    fileSizeBytes = 2048,
                )
            )
            repository.markAttendance(
                sectionId = section.id,
                dateEpochDay = 20_100L,
                startTime = "08:00",
                endTime = "10:00",
                status = AttendanceStatus.PRESENT
            )

            assertTrue(repository.archiveCourse(courseId))

            // Leaves every active flow immediately.
            assertTrue(repository.coursesWithSections.first { it.isEmpty() }.isEmpty())
            assertTrue(repository.selectedForGeneration.first { it.isEmpty() }.isEmpty())
            assertEquals(1, db.courseDao().getArchivedCourseCount())

            // History is intact under the archive.
            val archived = repository.archivedCoursesWithSections.first().single()
            assertTrue(archived.course.isArchived)
            assertFalse(archived.course.isSelectedForGeneration)
            val archivedSection = archived.sections.single()
            assertEquals("01", archivedSection.section.sectionCode)
            assertFalse(archivedSection.section.isEnrolled)
            assertEquals("08:00", archivedSection.sessions.single().startTime)
            assertEquals("دکتر کریمی", archivedSection.section.instructor)
            assertEquals(1, db.documentDao().countDocuments())
            assertEquals(1, db.attendanceDao().getAttendanceCount())

            // Restore only flips the flag; the student re-adds timetable/planner.
            assertTrue(repository.restoreCourse(courseId))
            val restored = repository.coursesWithSections.first { it.size == 1 }.single()
            assertFalse(restored.course.isArchived)
            assertFalse(restored.course.isSelectedForGeneration)
            assertFalse(restored.sections.any { it.section.isEnrolled })
            assertEquals("01", restored.sections.single().section.sectionCode)
            assertEquals("08:00", restored.sections.single().sessions.single().startTime)
            assertEquals(1, db.documentDao().countDocuments())
            assertEquals(1, db.attendanceDao().getAttendanceCount())
            assertEquals(0, db.courseDao().getArchivedCourseCount())
        }

    @Test
    fun `archived course is read-only for groups planner and timetable until restored`() = runBlocking {
        val courseId = createCourse(code = "ARCH102", selected = true, enrolled = true)
        assertTrue(repository.archiveCourse(courseId))

        val addResult = repository.addSectionToCourse(
            courseId,
            CourseSection(courseId = courseId, sectionCode = "02"),
            emptyList()
        )
        assertEquals(CourseRepository.AddSectionResult.CourseArchived, addResult)

        repository.toggleCourseSelectedForGeneration(courseId, true)
        assertFalse(db.courseDao().getCourseById(courseId)!!.isSelectedForGeneration)

        val archivedSection = repository.archivedCoursesWithSections.first().single().sections.single()
        repository.setSectionEnrolled(
            SectionWithDetails(archivedSection.section, db.courseDao().getCourseById(courseId)!!, archivedSection.sessions),
            true
        )
        assertEquals(0, db.sectionDao().getEnrolledSectionCount())
        assertEquals(1, db.sectionDao().getSectionsByCourseId(courseId).size)

        // Restoring allows adding groups again.
        assertTrue(repository.restoreCourse(courseId))
        val restoredAdd = repository.addSectionToCourse(
            courseId,
            CourseSection(courseId = courseId, sectionCode = "02"),
            emptyList()
        )
        assertTrue(restoredAdd is CourseRepository.AddSectionResult.Success)
    }

    @Test
    fun `enrolling another group unenrolls the previous one so the timetable never duplicates`() =
        runBlocking {
            val courseId = createCourse(code = "TT101", selected = false, enrolled = false)
            val addSecond = repository.addSectionToCourse(
                courseId,
                CourseSection(courseId = courseId, sectionCode = "02", instructor = "استاد ب"),
                listOf(ClassSession(sectionId = 0, dayOfWeek = 1, startTime = "10:00", endTime = "12:00"))
            )
            assertTrue(addSecond is CourseRepository.AddSectionResult.Success)

            val sec1 = sectionDetails(courseId, "01")
            val sec2 = sectionDetails(courseId, "02")

            repository.setSectionEnrolled(sec1, true)
            assertEquals(listOf("01"), db.sectionDao().getSectionsByCourseId(courseId).filter { it.isEnrolled }.map { it.sectionCode })

            repository.setSectionEnrolled(sec2, true)
            val enrolledAfterSwitch = db.sectionDao().getSectionsByCourseId(courseId).filter { it.isEnrolled }
            assertEquals(listOf("02"), enrolledAfterSwitch.map { it.sectionCode })
            assertEquals(1, db.sectionDao().getEnrolledSectionCount())

            // Enrolling the same group again is idempotent.
            repository.setSectionEnrolled(sec2, true)
            assertEquals(listOf("02"), db.sectionDao().getSectionsByCourseId(courseId).filter { it.isEnrolled }.map { it.sectionCode })
            assertEquals(1, db.sectionDao().getEnrolledSectionCount())

            repository.setSectionEnrolled(sec2, false)
            assertEquals(0, db.sectionDao().getEnrolledSectionCount())
            assertEquals(2, db.sectionDao().getSectionsByCourseId(courseId).size)
        }

    @Test
    fun `group add edit delete keeps parent course and other groups and rejects duplicate codes`() =
        runBlocking {
            val courseId = createCourse(code = "GRP101", selected = true, enrolled = true)
            val originalSection = db.sectionDao().getSectionsByCourseId(courseId).single()
            repository.setSectionEnrolled(
                SectionWithDetails(originalSection, db.courseDao().getCourseById(courseId)!!, emptyList()),
                true
            )

            // Add a second group.
            val added = repository.addSectionToCourse(
                courseId,
                CourseSection(courseId = courseId, sectionCode = "02", instructor = "استاد ب"),
                listOf(ClassSession(sectionId = 0, dayOfWeek = 2, startTime = "14:00", endTime = "16:00"))
            )
            assertTrue(added is CourseRepository.AddSectionResult.Success)
            val secondId = (added as CourseRepository.AddSectionResult.Success).sectionId

            // Duplicate codes are normalized ("۰۲" == " 02 ").
            assertEquals(
                CourseRepository.AddSectionResult.DuplicateCode,
                repository.addSectionToCourse(
                    courseId,
                    CourseSection(courseId = courseId, sectionCode = " ۰۲ "),
                    emptyList()
                )
            )

            // Enroll the second group, then edit it in place: enrollment and parent stay.
            val secondBefore = sectionDetails(courseId, "02")
            repository.setSectionEnrolled(secondBefore, true)
            val updated = repository.updateSectionDetails(
                sectionId = secondId,
                sectionCode = "03",
                instructor = "استاد ج",
                examDate = "1404/01/20",
                examStartTime = "08:00",
                examEndTime = "10:00",
                sessions = listOf(
                    ClassSession(sectionId = secondId, dayOfWeek = 3, startTime = "10:00", endTime = "12:00", location = "کلاس ۲۰۳")
                )
            )
            assertEquals(CourseRepository.UpdateSectionResult.Success, updated)
            val edited = db.sectionDao().getSectionWithDetailsById(secondId)!!
            assertEquals("03", edited.section.sectionCode)
            assertEquals("استاد ج", edited.section.instructor)
            assertTrue("editing a group must keep it enrolled", edited.section.isEnrolled)
            assertEquals("10:00", edited.sessions.single().startTime)
            assertEquals(courseId, edited.section.courseId)
            assertEquals(2, db.sectionDao().getSectionsByCourseId(courseId).size)

            // Editing to a sibling's code is rejected and leaves data untouched.
            assertEquals(
                CourseRepository.UpdateSectionResult.DuplicateCode,
                repository.updateSectionDetails(
                    sectionId = secondId,
                    sectionCode = "01",
                    instructor = "استاد ج",
                    examDate = "",
                    examStartTime = "",
                    examEndTime = "",
                    sessions = emptyList()
                )
            )
            assertEquals("03", db.sectionDao().getSectionById(secondId)!!.sectionCode)

            // Removing a group never deletes the parent course or its sibling.
            repository.deleteSection(secondId)
            assertNotNull(db.courseDao().getCourseById(courseId))
            val remaining = db.sectionDao().getSectionsByCourseId(courseId)
            assertEquals(listOf("01"), remaining.map { it.sectionCode })
            assertEquals(1, db.courseDao().getCourseCount())
        }

    @Test
    fun `editing course fields keeps sections enrollment documents and attendance isolation`() =
        runBlocking {
            val courseId = createCourse(code = "EDIT101", selected = true, enrolled = true)
            val section = db.sectionDao().getSectionsByCourseId(courseId).single()
            repository.insertDocument(CourseDocument(courseId = courseId, title = "جزوه"))
            repository.markAttendance(
                sectionId = section.id,
                dateEpochDay = 20_101L,
                startTime = "08:00",
                endTime = "10:00",
                status = AttendanceStatus.LATE
            )
            val docId = db.documentDao().getAllDocumentsOnce().single().id

            val result = repository.updateCourseDetails(
                courseId = courseId,
                name = "ساختمان داده پیشرفته",
                code = "CE305",
                department = "دانشکده فنی",
                credits = 4
            )
            assertEquals(CourseRepository.UpdateCourseResult.Success, result)

            val edited = db.courseDao().getCourseById(courseId)!!
            assertEquals(courseId, edited.id)
            assertEquals("CE305", edited.code)
            assertEquals("ساختمان داده پیشرفته", edited.name)
            assertEquals(4, edited.credits)
            assertTrue(edited.isSelectedForGeneration)

            val sectionAfter = db.sectionDao().getSectionWithDetailsById(section.id)!!
            assertTrue(sectionAfter.section.isEnrolled)
            assertTrue(sectionAfter.course.code == "CE305")
            assertEquals(1, sectionAfter.sessions.size)
            val docAfter = db.documentDao().getDocumentById(docId)!!
            assertEquals(courseId, docAfter.courseId)
            assertEquals(1, db.attendanceDao().getAttendanceCount())

            // Duplicate code is refused and leaves the course untouched.
            createCourse(code = "OTHER1", selected = false, enrolled = false)
            assertEquals(
                CourseRepository.UpdateCourseResult.DuplicateCode,
                repository.updateCourseDetails(courseId, "نام جدید", "other 1", "", 3)
            )
            assertEquals("CE305", db.courseDao().getCourseById(courseId)!!.code)
        }

    @Test
    fun `document attach open fields replace bookmark and remove reuse real storage`() =
        runBlocking {
            val courseId = createCourse(code = "DOC101", selected = true, enrolled = false)
            val docId = repository.insertDocument(
                CourseDocument(
                    courseId = courseId,
                    title = "سرفصل",
                    category = DocumentCategory.PAMPHLET,
                    contentNotes = "یادداشت اول",
                    fileUri = "content://docs/v1.pdf",
                    fileName = "v1.pdf",
                    fileSizeBytes = 1024
                )
            )

            val inserted = db.documentDao().getDocumentById(docId)!!
            assertEquals("content://docs/v1.pdf", inserted.fileUri)
            assertEquals("v1.pdf", inserted.fileName)
            assertEquals(1024L, inserted.fileSizeBytes)

            // Replace file + metadata via the edit path.
            repository.updateDocument(
                inserted.copy(
                    title = "سرفصل ویرایش‌شده",
                    contentNotes = "یادداشت دوم",
                    fileUri = "content://docs/v2.pdf",
                    fileName = "v2.pdf",
                    fileSizeBytes = 4096,
                    category = DocumentCategory.SUMMARY,
                    isBookmarked = true
                )
            )
            val updated = db.documentDao().getDocumentById(docId)!!
            assertEquals("سرفصل ویرایش‌شده", updated.title)
            assertEquals("content://docs/v2.pdf", updated.fileUri)
            assertEquals("v2.pdf", updated.fileName)
            assertEquals(4096L, updated.fileSizeBytes)
            assertEquals(DocumentCategory.SUMMARY, updated.category)
            assertTrue(updated.isBookmarked)

            repository.toggleDocumentBookmark(docId, false)
            assertFalse(db.documentDao().getDocumentById(docId)!!.isBookmarked)

            repository.deleteDocument(docId)
            assertNull(db.documentDao().getDocumentById(docId))
            assertNotNull("deleting a material keeps the parent course", db.courseDao().getCourseById(courseId))
        }

    @Test
    fun `permanent delete removes course and cascades while catalog clear preserves archived history`() =
        runBlocking {
            val archivedId = createCourse(code = "HIST101", selected = false, enrolled = false)
            val catalogId = createCourse(code = "CAT101", selected = false, enrolled = false)
            val activeId = createCourse(code = "ACT101", selected = true, enrolled = false)
            val archivedSection = db.sectionDao().getSectionsByCourseId(archivedId).single()
            repository.insertDocument(CourseDocument(courseId = archivedId, title = "جزوه آرشیو"))
            repository.markAttendance(
                sectionId = archivedSection.id,
                dateEpochDay = 20_102L,
                startTime = "08:00",
                endTime = "10:00",
                status = AttendanceStatus.PRESENT
            )
            repository.archiveCourse(archivedId)

            // Catalog clear drops only the unselected active catalog row.
            repository.clearData(DataDeletionSelection(catalog = true))
            assertNull(db.courseDao().getCourseById(catalogId))
            assertNotNull(db.courseDao().getCourseById(activeId))
            assertNotNull("archived courses survive catalog clear", db.courseDao().getCourseById(archivedId))
            assertEquals(1, db.documentDao().countDocuments())
            assertEquals(1, db.attendanceDao().getAttendanceCount())

            // Explicit permanent delete of the archived row cascades everything.
            repository.deleteCourse(archivedId)
            assertNull(db.courseDao().getCourseById(archivedId))
            assertEquals(0, db.documentDao().countDocuments())
            assertEquals(0, db.attendanceDao().getAttendanceCount())
            assertEquals(0, db.sectionDao().getSectionsByCourseId(archivedId).size)
            assertNotNull("unrelated active course is untouched", db.courseDao().getCourseById(activeId))
        }

    @Test
    fun `full backup snapshot and restore keep the archived flag and history`() = runBlocking {
        val archivedId = createCourse(code = "BK101", selected = true, enrolled = true)
        val section = db.sectionDao().getSectionsByCourseId(archivedId).single()
        repository.insertDocument(
            CourseDocument(
                courseId = archivedId,
                title = "جزوه بکاپ",
                fileUri = "content://docs/bk.pdf",
                fileName = "bk.pdf"
            )
        )
        repository.markAttendance(
            sectionId = section.id,
            dateEpochDay = 20_300L,
            startTime = "08:00",
            endTime = "10:00",
            status = AttendanceStatus.PRESENT
        )
        repository.archiveCourse(archivedId)

        val snapshot = repository.snapshotBackupData()
        assertTrue(snapshot.courses.single().course.isArchived)
        assertEquals(1, snapshot.documents.size)
        assertEquals(1, snapshot.attendanceRecords.size)

        repository.restoreBackup(snapshot)
        val archived = repository.archivedCoursesWithSections.first()
        assertEquals(1, archived.size)
        assertTrue(archived.single().course.isArchived)
        assertFalse(archived.single().course.isSelectedForGeneration)
        assertEquals(1, archived.single().sections.size)
        assertEquals(0, db.sectionDao().getEnrolledSectionCount())
        assertTrue(repository.coursesWithSections.first().isEmpty())
        assertEquals(1, db.documentDao().countDocuments())
        assertEquals(1, db.attendanceDao().getAttendanceCount())
    }
}
