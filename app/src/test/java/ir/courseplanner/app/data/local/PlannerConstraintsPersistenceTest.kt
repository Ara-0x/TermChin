package ir.courseplanner.app.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import ir.courseplanner.app.data.model.Course
import ir.courseplanner.app.data.repository.CourseRepository
import ir.courseplanner.app.engine.BlockedSlot
import ir.courseplanner.app.engine.PlannerConstraints
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlannerConstraintsPersistenceTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: CourseRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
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
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `constraints are persisted normalized and read back from Room`() = runBlocking {
        val original = PlannerConstraints(
            blockedSlots = listOf(BlockedSlot(0, " 10:00 ", " 12:00 ")),
            bannedInstructors = setOf(" دکتر علي رضايي ", "  "),
            preferredInstructors = setOf("استاد سارا كاظمي"),
            lockedGroups = mapOf(12L to 34L),
            maxDaysPerWeek = 4
        )
        repository.savePlannerConstraints(original)

        val stored = withTimeoutMs { repository.getPlannerConstraintsOnce() }
        assertEquals(setOf("علی رضایی"), stored.bannedInstructors)
        assertEquals(setOf("سارا کاظمی"), stored.preferredInstructors)
        assertEquals(listOf(BlockedSlot(0, "10:00", "12:00")), stored.blockedSlots)
        assertEquals(mapOf(12L to 34L), stored.lockedGroups)
        assertEquals(4, stored.maxDaysPerWeek)
        assertEquals(stored, withTimeoutMs { repository.plannerConstraints.first() })
    }

    @Test
    fun `extended constraint fields round trip through Room with unchanged schema`() = runBlocking {
        val original = PlannerConstraints(
            blockedSlots = listOf(BlockedSlot(2, "08:00", "10:00")),
            bannedInstructors = setOf("رضایی"),
            preferredInstructors = setOf("احمدی"),
            lockedGroups = mapOf(12L to 34L),
            maxDaysPerWeek = 4,
            earliestStartTime = "09:00",
            latestEndTime = "18:00",
            unavailableDays = setOf(6),
            preferredDays = setOf(2),
            avoidedDays = setOf(0),
            preferredFreeSlots = listOf(BlockedSlot(3, "10:00", "12:00")),
            maxClassesPerDay = 2,
            preferredClassesPerDay = 1,
            maxDailyCredits = 6,
            balanceDailyLoad = true,
            maxGapMinutes = 45,
            preferConsecutiveClasses = true,
            preferShorterWaits = true,
            maxLongGapsPerDay = 0
        )
        repository.savePlannerConstraints(original)

        val stored = withTimeoutMs { repository.getPlannerConstraintsOnce() }
        assertEquals(original.normalized(), stored)
        assertEquals(mapOf(12L to 34L), stored.lockedGroups)
        assertEquals("09:00", stored.earliestStartTime)
        assertEquals("18:00", stored.latestEndTime)
        assertEquals(setOf(6), stored.unavailableDays)
        assertEquals(setOf(2), stored.preferredDays)
        assertEquals(setOf(0), stored.avoidedDays)
        assertEquals(listOf(BlockedSlot(3, "10:00", "12:00")), stored.preferredFreeSlots)
        assertEquals(2, stored.maxClassesPerDay)
        assertEquals(1, stored.preferredClassesPerDay)
        assertEquals(6, stored.maxDailyCredits)
        assertTrue(stored.balanceDailyLoad)
        assertEquals(45, stored.maxGapMinutes)
        assertTrue(stored.preferConsecutiveClasses)
        assertTrue(stored.preferShorterWaits)
        assertEquals(0, stored.maxLongGapsPerDay)

        // The new fields live inside the existing lockedGroups column under
        // "extra", so no extra schema column is needed for them.
        val entity = db.plannerConstraintDao().getConstraintsOnce()!!
        val lockedJson = org.json.JSONObject(entity.lockedGroups)
        assertTrue(lockedJson.has("extra"))
        assertEquals(34L, lockedJson.getLong("12"))
        assertEquals(APP_DATABASE_VERSION, db.openHelper.readableDatabase.version)

        // A row written before the extra fields existed loads defaults for them.
        db.plannerConstraintDao().upsertConstraints(
            PlannerConstraintsEntity(
                blockedSlots = "[]",
                bannedInstructors = "[]",
                preferredInstructors = "[]",
                lockedGroups = "{\"12\":34}",
                maxDaysPerWeek = 4
            )
        )
        val legacy = withTimeoutMs { repository.getPlannerConstraintsOnce() }
        assertEquals(PlannerConstraints(lockedGroups = mapOf(12L to 34L), maxDaysPerWeek = 4), legacy)
        assertNull(legacy.earliestStartTime)
        assertNull(legacy.latestEndTime)
        assertTrue(legacy.unavailableDays.isEmpty())
        assertNull(legacy.maxClassesPerDay)
        assertNull(legacy.maxGapMinutes)
    }

    @Test
    fun `saving empty constraints replaces the previous row instead of accumulating`() = runBlocking {
        repository.savePlannerConstraints(
            PlannerConstraints(
                bannedInstructors = setOf("رضایی"),
                maxDaysPerWeek = 2
            )
        )
        repository.savePlannerConstraints(PlannerConstraints.EMPTY)

        val stored = withTimeoutMs { repository.getPlannerConstraintsOnce() }
        assertTrue(stored.isEmpty)
        assertEquals(PlannerConstraints.EMPTY, stored)
    }

    @Test
    fun `malformed persisted columns fall back to empty constraints safely`() = runBlocking {
        db.plannerConstraintDao().upsertConstraints(
            PlannerConstraintsEntity(
                blockedSlots = "not-json",
                bannedInstructors = "{}",
                preferredInstructors = "null",
                lockedGroups = "[]",
                maxDaysPerWeek = null
            )
        )

        val stored = withTimeoutMs { repository.getPlannerConstraintsOnce() }
        assertEquals(PlannerConstraints.EMPTY, stored)
        assertNull(stored.maxDaysPerWeek)
        assertTrue(stored.isEmpty)
    }

    @Test
    fun `migration 6 to 7 adds planner constraints table and preserves existing data`() = runBlocking {
        db.close()
        val dbName = "migration-6-7-test.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()
        context.deleteDatabase(dbName)
        createVersion6Database(dbFile)

        db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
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

        // ALL_MIGRATIONS now runs 6→7→8→9→10 (attendance, archive, exams).
        assertEquals(APP_DATABASE_VERSION, db.openHelper.readableDatabase.version)
        assertEquals(listOf("MATH101"), db.courseDao().getAllCoursesOnce().map { it.code })
        assertEquals(35, db.courseDao().getAllCoursesOnce().single().credits)
        // v9 additive column defaults every existing course to active.
        assertEquals(false, db.courseDao().getAllCoursesOnce().single().isArchived)
        assertEquals(PlannerConstraints.EMPTY, repository.getPlannerConstraintsOnce())
        // v8 tables exist and are empty right after migration, with no data loss.
        assertEquals(emptyList<Any>(), db.attendanceSessionDao().getAllSessionStatesOnce())
        assertEquals(emptyList<Any>(), db.attendancePolicyDao().getAllPoliciesOnce())

        val constraints = PlannerConstraints(
            blockedSlots = listOf(BlockedSlot(2, "08:00", "10:00")),
            bannedInstructors = setOf("رضایی"),
            preferredInstructors = setOf("احمدی"),
            lockedGroups = mapOf(1L to 11L),
            maxDaysPerWeek = 5
        )
        repository.savePlannerConstraints(constraints)
        assertEquals(constraints.normalized(), repository.getPlannerConstraintsOnce())
    }

    @Test
    fun `migration 9 to 10 seeds exams from legacy section exam dates without touching legacy fields`() = runBlocking {
        db.close()
        val dbName = "migration-9-10-seed-test.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()
        context.deleteDatabase(dbName)
        createVersion6Database(dbFile, withLegacyExam = true)

        db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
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

        val seeded = repository.getExamsOnce()
        assertEquals(1, seeded.size)
        val exam = seeded.single()
        assertEquals(1L, exam.courseId)
        assertEquals(ir.courseplanner.app.data.model.ExamType.FINAL, exam.examType)
        assertEquals(ir.courseplanner.app.util.JalaliDate.toEpochDay(1404, 7, 20), exam.examDateEpochDay)
        assertEquals("09:00", exam.examTime)
        assertTrue(exam.remind7Days && exam.remind3Days && exam.remind1Day)

        // Legacy section fields and documents stay intact after the migration.
        val section = db.sectionDao().getAllSectionsWithDetailsOnce().single().section
        assertEquals("1404/07/20", section.examDate)
        assertEquals(1, db.courseDao().getAllCoursesOnce().size)
    }

    private suspend fun <T> withTimeoutMs(block: suspend () -> T): T {
        return kotlinx.coroutines.withTimeout(10_000) { block() }
    }

    private fun createVersion6Database(file: File, withLegacyExam: Boolean = false) {
        val sqLite = SQLiteDatabase.openOrCreateDatabase(file, null)
        try {
            // Exact v6 schema (identity hash a2cdf2b2d54ab58af4739c545a584c1c).
            sqLite.execSQL(
                "CREATE TABLE IF NOT EXISTS `courses` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `code` TEXT NOT NULL, `name` TEXT NOT NULL, `department` TEXT NOT NULL, `credits` INTEGER NOT NULL, `isSelectedForGeneration` INTEGER NOT NULL, `degree` TEXT)"
            )
            sqLite.execSQL(
                "CREATE TABLE IF NOT EXISTS `course_sections` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `courseId` INTEGER NOT NULL, `sectionCode` TEXT NOT NULL, `instructor` TEXT NOT NULL, `capacity` INTEGER NOT NULL, `examDate` TEXT NOT NULL, `examStartTime` TEXT NOT NULL, `examEndTime` TEXT NOT NULL, `isEnrolled` INTEGER NOT NULL, FOREIGN KEY(`courseId`) REFERENCES `courses`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
            sqLite.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_course_sections_courseId` ON `course_sections` (`courseId`)"
            )
            sqLite.execSQL(
                "CREATE TABLE IF NOT EXISTS `class_sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sectionId` INTEGER NOT NULL, `dayOfWeek` INTEGER NOT NULL, `startTime` TEXT NOT NULL, `endTime` TEXT NOT NULL, `location` TEXT NOT NULL, `weekType` TEXT NOT NULL, FOREIGN KEY(`sectionId`) REFERENCES `course_sections`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
            sqLite.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_class_sessions_sectionId` ON `class_sessions` (`sectionId`)"
            )
            sqLite.execSQL(
                "CREATE TABLE IF NOT EXISTS `course_documents` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `course_id` INTEGER NOT NULL, `title` TEXT NOT NULL, `category` TEXT NOT NULL, `contentNotes` TEXT NOT NULL, `fileUri` TEXT, `fileName` TEXT, `fileSizeBytes` INTEGER NOT NULL, `isBookmarked` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, FOREIGN KEY(`course_id`) REFERENCES `courses`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
            sqLite.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_course_documents_course_id` ON `course_documents` (`course_id`)"
            )
            sqLite.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_course_documents_category` ON `course_documents` (`category`)"
            )
            sqLite.execSQL(
                "CREATE TABLE IF NOT EXISTS `passed_courses` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `code` TEXT NOT NULL, `name` TEXT NOT NULL, `credits` INTEGER NOT NULL, `grade` TEXT, `termLabel` TEXT, `note` TEXT NOT NULL, `recordedAt` INTEGER NOT NULL)"
            )
            sqLite.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_passed_courses_code` ON `passed_courses` (`code`)"
            )
            sqLite.execSQL(
                "CREATE TABLE IF NOT EXISTS `attendance_records` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sectionId` INTEGER NOT NULL, `dateEpochDay` INTEGER NOT NULL, `startTime` TEXT NOT NULL, `endTime` TEXT NOT NULL, `status` TEXT NOT NULL, `note` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, FOREIGN KEY(`sectionId`) REFERENCES `course_sections`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
            sqLite.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_attendance_records_sectionId` ON `attendance_records` (`sectionId`)"
            )
            sqLite.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_attendance_records_sectionId_dateEpochDay_startTime` ON `attendance_records` (`sectionId`, `dateEpochDay`, `startTime`)"
            )
            sqLite.execSQL(
                "CREATE TABLE IF NOT EXISTS `academic_terms` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `startEpochDay` INTEGER, `endEpochDay` INTEGER NOT NULL, `endedAt` INTEGER NOT NULL, `note` TEXT NOT NULL)"
            )
            sqLite.execSQL(
                "CREATE TABLE IF NOT EXISTS `archived_courses` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `termId` INTEGER NOT NULL, `courseId` INTEGER NOT NULL, `code` TEXT NOT NULL, `name` TEXT NOT NULL, `credits` INTEGER NOT NULL, `department` TEXT NOT NULL, `sectionCode` TEXT NOT NULL, `instructor` TEXT NOT NULL, `status` TEXT NOT NULL, `grade` TEXT, `attendancePresent` INTEGER NOT NULL, `attendanceAbsent` INTEGER NOT NULL, `attendanceLate` INTEGER NOT NULL, `attendanceExcused` INTEGER NOT NULL, `archivedAt` INTEGER NOT NULL, FOREIGN KEY(`termId`) REFERENCES `academic_terms`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
            sqLite.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_archived_courses_termId` ON `archived_courses` (`termId`)"
            )
            sqLite.execSQL(
                "CREATE TABLE IF NOT EXISTS `archived_course_sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `archivedCourseId` INTEGER NOT NULL, `dayOfWeek` INTEGER NOT NULL, `startTime` TEXT NOT NULL, `endTime` TEXT NOT NULL, `location` TEXT NOT NULL, `weekType` TEXT NOT NULL, FOREIGN KEY(`archivedCourseId`) REFERENCES `archived_courses`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
            sqLite.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_archived_course_sessions_archivedCourseId` ON `archived_course_sessions` (`archivedCourseId`)"
            )
            sqLite.execSQL(
                "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)"
            )
            sqLite.execSQL(
                "INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, 'a2cdf2b2d54ab58af4739c545a584c1c')"
            )
            sqLite.execSQL(
                "INSERT INTO courses (id, code, name, department, credits, isSelectedForGeneration, degree) " +
                    "VALUES (1, 'MATH101', 'ریاضی', 'علوم پایه', 35, 1, 'کارشناسی')"
            )
            if (withLegacyExam) {
                sqLite.execSQL(
                    "INSERT INTO course_sections (id, courseId, sectionCode, instructor, capacity, examDate, examStartTime, examEndTime, isEnrolled) " +
                        "VALUES (1, 1, '01', 'دکتر کریمی', 30, '1404/07/20', '09:00', '11:00', 1)"
                )
            }
            sqLite.version = 6
        } finally {
            sqLite.close()
        }
    }
}
