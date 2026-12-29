package ir.courseplanner.app.data.backup

import ir.courseplanner.app.data.local.APP_DATABASE_VERSION
import ir.courseplanner.app.data.model.AcademicTerm
import ir.courseplanner.app.data.model.AcademicTermWithCourses
import ir.courseplanner.app.data.model.ArchivedClassSession
import ir.courseplanner.app.data.model.ArchivedCourse
import ir.courseplanner.app.data.model.ArchivedCourseWithSessions
import ir.courseplanner.app.data.model.AttendanceRecord
import ir.courseplanner.app.data.model.AttendanceStatus
import ir.courseplanner.app.data.model.ClassSession
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.model.CourseDocument
import ir.courseplanner.app.data.model.CourseSection
import ir.courseplanner.app.data.model.CourseWithSections
import ir.courseplanner.app.data.model.DocumentCategory
import ir.courseplanner.app.data.model.Exam
import ir.courseplanner.app.data.model.ExamType
import ir.courseplanner.app.data.model.PassedCourse
import ir.courseplanner.app.data.model.SectionWithSessions
import ir.courseplanner.app.data.model.TermCourseStatus
import ir.courseplanner.app.data.model.WeekType
import ir.courseplanner.app.data.preferences.AppColorTheme
import ir.courseplanner.app.data.preferences.ThemeMode
import ir.courseplanner.app.data.preferences.TimetableDensity
import ir.courseplanner.app.data.preferences.UserPreferences
import ir.courseplanner.app.engine.BlockedSlot
import ir.courseplanner.app.engine.PlannerConstraints
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Contract tests for the full backup ZIP codec: exact round-trip of every
 * table/preference/attachment, stream ownership, skipped attachments, and
 * rejection of malformed or malicious archives before any restore can run.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupCodecTest {

    private class TrackingOutputStream : OutputStream() {
        val bytes = ByteArrayOutputStream()
        var closed = false

        override fun write(b: Int) {
            bytes.write(b)
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            bytes.write(b, off, len)
        }

        override fun close() {
            closed = true
            super.close()
        }

        fun toByteArray(): ByteArray = bytes.toByteArray()
    }

    private fun sampleData(): BackupData {
        return BackupData(
            courses = listOf(
                CourseWithSections(
                    course = Course(
                        id = 10L,
                        code = "MATH101",
                        name = "ریاضی مهندسی",
                        department = "علوم پایه",
                        credits = 4,
                        isSelectedForGeneration = true,
                        degree = "کارشناسی"
                    ),
                    sections = listOf(
                        SectionWithSessions(
                            section = CourseSection(
                                id = 20L,
                                courseId = 10L,
                                sectionCode = "01",
                                instructor = "دکتر رضایی",
                                capacity = 35,
                                examDate = "1404/10/20",
                                examStartTime = "08:30",
                                examEndTime = "11:30",
                                isEnrolled = true
                            ),
                            sessions = listOf(
                                ClassSession(
                                    id = 30L,
                                    sectionId = 20L,
                                    dayOfWeek = 1,
                                    startTime = "08:00",
                                    endTime = "10:00",
                                    location = "کلاس ۱۰۱",
                                    weekType = WeekType.ODD_WEEKS
                                )
                            )
                        )
                    )
                )
            ),
            documents = listOf(
                CourseDocument(
                    id = 41L,
                    courseId = 10L,
                    title = "جزوه فصل اول",
                    category = DocumentCategory.SUMMARY,
                    contentNotes = "یادداشت",
                    fileUri = "content://old/notes.pdf",
                    fileName = "notes.pdf",
                    fileSizeBytes = 5L,
                    isBookmarked = true,
                    createdAt = 1_700_000_000_000L
                ),
                CourseDocument(
                    id = 42L,
                    courseId = 10L,
                    title = "نمونه سوال",
                    category = DocumentCategory.EXAM_SAMPLE,
                    contentNotes = "",
                    fileUri = null,
                    fileName = null,
                    fileSizeBytes = 0L,
                    isBookmarked = false,
                    createdAt = 1_700_000_000_100L
                )
            ),
            passedCourses = listOf(
                PassedCourse(
                    id = 50L,
                    code = "PHYS101",
                    name = "فیزیک ۱",
                    credits = 4,
                    grade = "A",
                    termLabel = "نیم‌سال اول ۱۴۰۳-۱۴۰۴",
                    note = "قبولی",
                    recordedAt = 1_700_000_000_200L
                )
            ),
            attendanceRecords = listOf(
                AttendanceRecord(
                    id = 60L,
                    sectionId = 20L,
                    dateEpochDay = 20_000L,
                    startTime = "08:00",
                    endTime = "10:00",
                    status = AttendanceStatus.LATE,
                    note = "ترافیک",
                    updatedAt = 1_700_000_000_300L
                )
            ),
            academicTerms = listOf(
                AcademicTermWithCourses(
                    term = AcademicTerm(
                        id = 70L,
                        name = "نیم‌سال اول ۱۴۰۳-۱۴۰۴",
                        startEpochDay = 19_700L,
                        endEpochDay = 20_100L,
                        endedAt = 1_700_000_000_400L,
                        note = "پایان ترم"
                    ),
                    courses = listOf(
                        ArchivedCourseWithSessions(
                            course = ArchivedCourse(
                                id = 80L,
                                termId = 70L,
                                courseId = 10L,
                                code = "MATH101",
                                name = "ریاضی مهندسی",
                                credits = 4,
                                department = "علوم پایه",
                                sectionCode = "01",
                                instructor = "دکتر رضایی",
                                status = TermCourseStatus.PASSED,
                                grade = "۱۸.۵",
                                attendancePresent = 10,
                                attendanceAbsent = 2,
                                attendanceLate = 1,
                                attendanceExcused = 1,
                                archivedAt = 1_700_000_000_500L
                            ),
                            sessions = listOf(
                                ArchivedClassSession(
                                    id = 90L,
                                    archivedCourseId = 80L,
                                    dayOfWeek = 1,
                                    startTime = "08:00",
                                    endTime = "10:00",
                                    location = "کلاس ۱۰۱",
                                    weekType = WeekType.EVEN_WEEKS
                                )
                            )
                        )
                    )
                )
            )
        )
    }

    private fun samplePreferences(): UserPreferences {
        return UserPreferences(
            theme = AppColorTheme.MIDNIGHT,
            themeMode = ThemeMode.DARK,
            studentName = "امیر",
            major = "مهندسی کامپیوتر",
            semesterName = "نیم‌سال دوم ۱۴۰۴-۱۴۰۵",
            creditTarget = 24,
            showThursday = false,
            timetableDensity = TimetableDensity.SPACIOUS,
            semesterStartEpochDay = 19_950L,
            firstWeekIsOdd = false,
            semesterWeeks = 24,
            absenceLimit = 5,
            isTermActive = false,
            notificationsEnabled = true,
            reminderLeadMinutes = 30
        )
    }

    private fun writeZipEntry(zip: ZipOutputStream, name: String, bytes: ByteArray) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(bytes)
        zip.closeEntry()
    }

    private fun zipBytes(
        manifest: String = """{"format":"termchin-backup","version":1}""",
        data: String = "{}",
        preferences: String = "{}",
        includeManifest: Boolean = true,
        extraEntries: Map<String, ByteArray> = emptyMap()
    ): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            if (includeManifest) {
                writeZipEntry(zip, BackupCodec.MANIFEST_ENTRY, manifest.toByteArray(Charsets.UTF_8))
            }
            writeZipEntry(zip, BackupCodec.DATA_ENTRY, data.toByteArray(Charsets.UTF_8))
            writeZipEntry(zip, BackupCodec.PREFERENCES_ENTRY, preferences.toByteArray(Charsets.UTF_8))
            for ((name, bytes) in extraEntries) {
                writeZipEntry(zip, name, bytes)
            }
        }
        return out.toByteArray()
    }

    @Test
    fun `write and read round trips all tables attachments and preferences`() {
        val output = TrackingOutputStream()
        val attachmentBytes = "PDF-BYTES".toByteArray()

        val manifest = BackupCodec.write(
            output = output,
            data = sampleData(),
            preferences = samplePreferences(),
            appVersion = "2.22.0",
            databaseVersion = APP_DATABASE_VERSION,
            createdAtEpochMillis = 1_700_000_100_000L,
            readAttachment = { doc -> if (doc.id == 41L) attachmentBytes else null }
        )

        assertFalse("write must not close the caller-owned output stream", output.closed)
        val expectedCounts = BackupCounts(
            courses = 1,
            sections = 1,
            sessions = 1,
            documents = 2,
            attachments = 1,
            passedCourses = 1,
            attendanceRecords = 1,
            academicTerms = 1,
            archivedCourses = 1
        )
        assertEquals(expectedCounts, manifest.counts)

        val result = BackupCodec.read(ByteArrayInputStream(output.toByteArray()))
        assertTrue("expected success but was $result", result is BackupReadResult.Success)
        val archive = (result as BackupReadResult.Success).archive
        assertEquals(BackupCodec.FORMAT, archive.manifest.format)
        assertEquals(BackupCodec.VERSION, archive.manifest.version)
        assertEquals(1_700_000_100_000L, archive.manifest.createdAtEpochMillis)
        assertEquals("2.22.0", archive.manifest.appVersion)
        assertEquals(APP_DATABASE_VERSION, archive.manifest.databaseVersion)
        assertEquals(expectedCounts, archive.manifest.counts)
        assertEquals(sampleData(), archive.data)
        assertEquals(samplePreferences(), archive.preferences)
        assertTrue(attachmentBytes.contentEquals(archive.attachments.getValue(41L)))
        assertFalse(archive.attachments.containsKey(42L))
    }

    @Test
    fun `new backup schema round trips planner constraints and bumps schemaVersion`() {
        val constraints = PlannerConstraints(
            blockedSlots = listOf(BlockedSlot(0, "10:00", "12:00")),
            bannedInstructors = setOf("دکتر علي رضايي"),
            preferredInstructors = setOf("استاد سارا كاظمي"),
            lockedGroups = mapOf(10L to 20L),
            maxDaysPerWeek = 3
        )
        val out = ByteArrayOutputStream()
        val manifest = BackupCodec.write(
            output = out,
            data = sampleData().copy(plannerConstraints = constraints),
            preferences = samplePreferences(),
            appVersion = "2.22.0",
            databaseVersion = APP_DATABASE_VERSION
        )
        assertEquals(BackupCodec.SCHEMA_VERSION, manifest.schemaVersion)
        assertEquals(3, BackupCodec.SCHEMA_VERSION)

        val result = BackupCodec.read(ByteArrayInputStream(out.toByteArray()))
        assertTrue(result is BackupReadResult.Success)
        val archive = (result as BackupReadResult.Success).archive
        assertEquals(BackupCodec.SCHEMA_VERSION, archive.manifest.schemaVersion)
        assertEquals(constraints.normalized(), archive.data.plannerConstraints)
        assertEquals(mapOf(10L to 20L), archive.data.plannerConstraints.lockedGroups)
        assertEquals(setOf("علی رضایی"), archive.data.plannerConstraints.bannedInstructors)
    }

    @Test
    fun `backup schema v2 round trips extended planner constraints and old archives default them`() {
        val constraints = PlannerConstraints(
            blockedSlots = listOf(BlockedSlot(1, "10:00", "12:00")),
            maxDaysPerWeek = 5,
            earliestStartTime = "09:30",
            latestEndTime = "17:00",
            unavailableDays = setOf(5),
            preferredDays = setOf(2),
            avoidedDays = setOf(0),
            preferredFreeSlots = listOf(BlockedSlot(3, "12:00", "14:00")),
            maxClassesPerDay = 3,
            preferredClassesPerDay = 2,
            maxDailyCredits = 9,
            balanceDailyLoad = true,
            maxGapMinutes = 60,
            preferConsecutiveClasses = true,
            preferShorterWaits = true,
            maxLongGapsPerDay = 1
        )
        val out = ByteArrayOutputStream()
        BackupCodec.write(
            output = out,
            data = sampleData().copy(plannerConstraints = constraints),
            preferences = samplePreferences(),
            appVersion = "2.25.0",
            databaseVersion = APP_DATABASE_VERSION
        )
        assertEquals(3, BackupCodec.SCHEMA_VERSION)
        val result = BackupCodec.read(ByteArrayInputStream(out.toByteArray()))
        assertTrue("expected success but was $result", result is BackupReadResult.Success)
        val archive = (result as BackupReadResult.Success).archive
        assertEquals(constraints.normalized(), archive.data.plannerConstraints)

        // A schema v2 archive written before the new keys existed still imports
        // the legacy fields and defaults the extended ones.
        val legacyV2 = zipBytes(
            manifest = """{"format":"termchin-backup","version":1,"schemaVersion":2}""",
            data = """
                {"plannerConstraints":{
                  "blockedSlots":[{"dayOfWeek":0,"startTime":"08:00","endTime":"09:00"}],
                  "bannedInstructors":["رضایی"],
                  "preferredInstructors":[],
                  "lockedGroups":{"10":20},
                  "maxDaysPerWeek":3
                }}
            """.trimIndent()
        )
        val legacyResult = BackupCodec.read(ByteArrayInputStream(legacyV2))
        assertTrue("expected success but was $legacyResult", legacyResult is BackupReadResult.Success)
        val restored = (legacyResult as BackupReadResult.Success).archive.data.plannerConstraints
        assertEquals(
            PlannerConstraints(
                blockedSlots = listOf(BlockedSlot(0, "08:00", "09:00")),
                bannedInstructors = setOf("رضایی"),
                lockedGroups = mapOf(10L to 20L),
                maxDaysPerWeek = 3
            ),
            restored
        )
        assertNull(restored.earliestStartTime)
        assertTrue(restored.unavailableDays.isEmpty())
        assertFalse(restored.balanceDailyLoad)
        assertNull(restored.maxGapMinutes)
    }

    @Test
    fun `archive flag round trips and legacy payload without isArchived restores as active`() {
        val archivedData = sampleData().let { data ->
            data.copy(
                courses = data.courses.map { cws ->
                    cws.copy(
                        course = cws.course.copy(
                            isArchived = true,
                            isSelectedForGeneration = false
                        )
                    )
                }
            )
        }
        val out = ByteArrayOutputStream()
        BackupCodec.write(
            output = out,
            data = archivedData,
            preferences = samplePreferences(),
            appVersion = "2.24.0",
            databaseVersion = APP_DATABASE_VERSION
        )
        val result = BackupCodec.read(ByteArrayInputStream(out.toByteArray()))
        assertTrue("expected success but was $result", result is BackupReadResult.Success)
        val restoredCourse = (result as BackupReadResult.Success).archive.data.courses.single().course
        assertTrue(restoredCourse.isArchived)
        assertFalse(restoredCourse.isSelectedForGeneration)

        // Backups written before database v9 have no isArchived key at all.
        val legacyData = """
            {"courses":[{"id":10,"code":"OLD101","name":"درس قدیمی","department":"",
            "credits":3,"isSelectedForGeneration":false,"degree":null,"sections":[]}]}
        """.trimIndent()
        val legacy = BackupCodec.read(ByteArrayInputStream(zipBytes(data = legacyData)))
        assertTrue("expected success but was $legacy", legacy is BackupReadResult.Success)
        val legacyCourse = (legacy as BackupReadResult.Success).archive.data.courses.single().course
        assertEquals("OLD101", legacyCourse.code)
        assertFalse("pre-v9 backups import as active courses", legacyCourse.isArchived)
    }

    @Test
    fun `legacy backup without constraints imports empty constraints and schemaVersion 1`() {
        val legacy = zipBytes(
            manifest = """{"format":"termchin-backup","version":1}""",
            data = "{}"
        )
        val result = BackupCodec.read(ByteArrayInputStream(legacy))
        assertTrue(result is BackupReadResult.Success)
        val archive = (result as BackupReadResult.Success).archive
        assertEquals(1, archive.manifest.schemaVersion)
        assertTrue(archive.data.plannerConstraints.isEmpty)
        assertEquals(PlannerConstraints.EMPTY, archive.data.plannerConstraints)
    }

    @Test
    fun `backup payload from a newer schema is rejected`() {
        val newer = zipBytes(
            manifest = """{"format":"termchin-backup","version":1,"schemaVersion":4}"""
        )
        val result = BackupCodec.read(ByteArrayInputStream(newer))
        assertTrue(result is BackupReadResult.Failure)
    }

    @Test
    fun `unreadable attachments are skipped while document metadata is preserved`() {
        val out = ByteArrayOutputStream()
        val manifest = BackupCodec.write(
            output = out,
            data = sampleData(),
            preferences = samplePreferences(),
            appVersion = "2.22.0",
            databaseVersion = APP_DATABASE_VERSION,
            readAttachment = { doc ->
                when (doc.id) {
                    41L -> throw IllegalStateException("permission revoked")
                    else -> null
                }
            }
        )
        assertEquals(0, manifest.counts.attachments)

        val result = BackupCodec.read(ByteArrayInputStream(out.toByteArray()))
        assertTrue(result is BackupReadResult.Success)
        val archive = (result as BackupReadResult.Success).archive
        assertTrue(archive.attachments.isEmpty())
        assertEquals(2, archive.data.documents.size)
        assertEquals(0, archive.manifest.counts.attachments)
    }

    @Test
    fun `legacy preferences without reminder keys restore defaults and normalize lead`() {
        val legacy = zipBytes(
            preferences = """{"theme":"ocean","absenceLimit":4}"""
        )
        val legacyResult = BackupCodec.read(ByteArrayInputStream(legacy))
        assertTrue(legacyResult is BackupReadResult.Success)
        val restored = (legacyResult as BackupReadResult.Success).archive.preferences
        assertEquals(AppColorTheme.OCEAN, restored.theme)
        assertEquals(4, restored.absenceLimit)
        assertEquals(16, restored.semesterWeeks)
        assertFalse(restored.notificationsEnabled)
        assertEquals(15, restored.reminderLeadMinutes)

        val oddLead = zipBytes(
            preferences = """{"notificationsEnabled":true,"reminderLeadMinutes":7}"""
        )
        val oddResult = BackupCodec.read(ByteArrayInputStream(oddLead))
        assertTrue(oddResult is BackupReadResult.Success)
        val normalized = (oddResult as BackupReadResult.Success).archive.preferences
        assertTrue(normalized.notificationsEnabled)
        assertEquals(15, normalized.reminderLeadMinutes)

        // Out-of-range semester length in a tampered backup is clamped like the setter.
        val clamped = zipBytes(
            preferences = """{"semesterWeeks":99}"""
        )
        val clampedResult = BackupCodec.read(ByteArrayInputStream(clamped))
        assertTrue(clampedResult is BackupReadResult.Success)
        assertEquals(30, (clampedResult as BackupReadResult.Success).archive.preferences.semesterWeeks)
    }

    @Test
    fun `unknown extra zip entries are ignored`() {
        val bytes = zipBytes(
            extraEntries = mapOf("readme.txt" to "hello".toByteArray(Charsets.UTF_8))
        )
        val result = BackupCodec.read(ByteArrayInputStream(bytes))
        assertTrue(result is BackupReadResult.Success)
        val archive = (result as BackupReadResult.Success).archive
        assertEquals(BackupData(), archive.data)
        assertEquals(UserPreferences(), archive.preferences)
    }

    @Test
    fun `non zip bytes are rejected as a backup`() {
        val result = BackupCodec.read(
            ByteArrayInputStream("this is definitely not a zip archive".toByteArray())
        )
        assertTrue(result is BackupReadResult.Failure)
    }

    @Test
    fun `archive without manifest is rejected`() {
        val bytes = zipBytes(includeManifest = false)
        val result = BackupCodec.read(ByteArrayInputStream(bytes))
        assertTrue(result is BackupReadResult.Failure)
        assertTrue((result as BackupReadResult.Failure).message.contains("manifest.json"))
    }

    @Test
    fun `archive from a newer format version is rejected`() {
        val bytes = zipBytes(
            manifest = """{"format":"termchin-backup","version":99}"""
        )
        val result = BackupCodec.read(ByteArrayInputStream(bytes))
        assertTrue(result is BackupReadResult.Failure)
        assertTrue((result as BackupReadResult.Failure).message.contains("جدیدتر"))
    }

    @Test
    fun `document referencing a missing course is rejected`() {
        val data = """
            {
              "courses": [
                {"id": 1, "code": "MATH101", "name": "ریاضی", "sections": []}
              ],
              "documents": [
                {"id": 2, "courseId": 999, "title": "یتیم", "category": "NOTE"}
              ]
            }
        """.trimIndent()
        val result = BackupCodec.read(ByteArrayInputStream(zipBytes(data = data)))
        assertTrue(result is BackupReadResult.Failure)
        assertTrue((result as BackupReadResult.Failure).message.contains("جزوه"))
    }

    @Test
    fun `attendance referencing a missing section is rejected`() {
        val data = """
            {
              "courses": [
                {
                  "id": 1,
                  "code": "MATH101",
                  "name": "ریاضی",
                  "sections": [{"id": 2, "sectionCode": "01", "sessions": []}]
                }
              ],
              "attendanceRecords": [
                {
                  "sectionId": 999,
                  "dateEpochDay": 1,
                  "startTime": "08:00",
                  "endTime": "10:00",
                  "status": "PRESENT"
                }
              ]
            }
        """.trimIndent()
        val result = BackupCodec.read(ByteArrayInputStream(zipBytes(data = data)))
        assertTrue(result is BackupReadResult.Failure)
        assertTrue((result as BackupReadResult.Failure).message.contains("حضور و غیاب"))
    }

    @Test
    fun `attachment without a matching document is rejected`() {
        val bytes = zipBytes(
            data = "{}",
            extraEntries = mapOf(
                "${BackupCodec.ATTACHMENTS_PREFIX}77" to byteArrayOf(1, 2, 3)
            )
        )
        val result = BackupCodec.read(ByteArrayInputStream(bytes))
        assertTrue(result is BackupReadResult.Failure)
        assertTrue((result as BackupReadResult.Failure).message.contains("پیوست بدون سند"))
    }

    @Test
    fun `schema v3 round trips exams and exam reminder preferences`() {
        val exams = listOf(
            Exam(
                id = 101L,
                courseId = 10L,
                examType = ExamType.MIDTERM,
                examDateEpochDay = 20_050L,
                examTime = "09:30",
                location = "سالن ۱",
                notes = "فصل ۱ تا ۴",
                remind7Days = false,
                remind3Days = true,
                remind1Day = false,
                createdAt = 1_700_000_000_600L,
                updatedAt = 1_700_000_000_700L
            ),
            Exam(
                id = 102L,
                courseId = 10L,
                examType = ExamType.FINAL,
                examDateEpochDay = 20_080L,
                examTime = "",
                location = "",
                notes = "",
                remind7Days = true,
                remind3Days = true,
                remind1Day = true
            )
        )
        val prefs = samplePreferences().copy(
            examReminder7DaysEnabled = false,
            examReminder3DaysEnabled = true,
            examReminder1DayEnabled = false,
            examReminderTimeMinutes = 840,
            examRegistrationReminderEnabled = false,
            examRegistrationFirstThresholdPercent = 65,
            examRegistrationFollowUpThresholdPercent = 85,
            examRegistrationFirstDismissed = true,
            examRegistrationFollowUpNotified = true,
            examViewMode = "list"
        )
        val out = ByteArrayOutputStream()
        val manifest = BackupCodec.write(
            output = out,
            data = sampleData().copy(exams = exams),
            preferences = prefs,
            appVersion = "2.25.0",
            databaseVersion = APP_DATABASE_VERSION
        )
        assertEquals(3, BackupCodec.SCHEMA_VERSION)
        assertEquals(2, manifest.counts.exams)

        val result = BackupCodec.read(ByteArrayInputStream(out.toByteArray()))
        assertTrue("expected success but was $result", result is BackupReadResult.Success)
        val archive = (result as BackupReadResult.Success).archive
        assertEquals(3, archive.manifest.schemaVersion)
        assertEquals(exams, archive.data.exams)
        assertEquals(2, archive.manifest.counts.exams)
        assertEquals(prefs, archive.preferences)
    }

    @Test
    fun `older schema v2 archive without exams restores empty exams and default exam prefs`() {
        val legacyV2 = zipBytes(
            manifest = """{"format":"termchin-backup","version":1,"schemaVersion":2}""",
            data = """
                {"courses":[{"id":10,"code":"OLD101","name":"درس قدیمی",
                "department":"","credits":3,"isSelectedForGeneration":false,"degree":null,"sections":[]}]}
            """.trimIndent(),
            preferences = """{"theme":"midnight","notificationsEnabled":true,"absenceLimit":4}"""
        )
        val result = BackupCodec.read(ByteArrayInputStream(legacyV2))
        assertTrue("expected success but was $result", result is BackupReadResult.Success)
        val archive = (result as BackupReadResult.Success).archive
        assertEquals(2, archive.manifest.schemaVersion)
        assertTrue(archive.data.exams.isEmpty())
        assertTrue(archive.preferences.examReminder7DaysEnabled)
        assertTrue(archive.preferences.examReminder3DaysEnabled)
        assertTrue(archive.preferences.examReminder1DayEnabled)
        assertEquals(12 * 60, archive.preferences.examReminderTimeMinutes)
        assertTrue(archive.preferences.examRegistrationReminderEnabled)
        assertEquals(70, archive.preferences.examRegistrationFirstThresholdPercent)
        assertEquals(80, archive.preferences.examRegistrationFollowUpThresholdPercent)
        assertFalse(archive.preferences.examRegistrationFirstDismissed)
        assertEquals("calendar", archive.preferences.examViewMode)
    }

    @Test
    fun `invalid enum value in data is rejected`() {
        val data = """
            {
              "courses": [
                {"id": 1, "code": "MATH101", "name": "ریاضی", "sections": []}
              ],
              "documents": [
                {"id": 2, "courseId": 1, "title": "جزوه", "category": "BOGUS_CATEGORY"}
              ]
            }
        """.trimIndent()
        val result = BackupCodec.read(ByteArrayInputStream(zipBytes(data = data)))
        assertTrue(result is BackupReadResult.Failure)
        assertTrue((result as BackupReadResult.Failure).message.contains("دستهٔ جزوه"))
    }
}
