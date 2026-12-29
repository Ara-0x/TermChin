package ir.courseplanner.app.data.backup

import ir.courseplanner.app.data.model.AcademicTermWithCourses
import ir.courseplanner.app.data.model.AttendancePolicyEntity
import ir.courseplanner.app.data.model.AttendanceRecord
import ir.courseplanner.app.data.model.AttendanceSessionOverride
import ir.courseplanner.app.data.model.CourseDocument
import ir.courseplanner.app.data.model.CourseWithSections
import ir.courseplanner.app.data.model.Exam
import ir.courseplanner.app.data.model.PassedCourse
import ir.courseplanner.app.data.preferences.UserPreferences
import ir.courseplanner.app.engine.PlannerConstraints

/**
 * Complete database snapshot used by the full ZIP backup.
 *
 * The nested relations mirror what Room already loads for the UI, and every row
 * keeps its original id inside the archive so [BackupCodec] can preserve
 * document → course and attendance → section references. During restore the
 * repository remaps those ids to freshly inserted rows instead of trusting them
 * as primary keys.
 */
data class BackupData(
    val courses: List<CourseWithSections> = emptyList(),
    val documents: List<CourseDocument> = emptyList(),
    val passedCourses: List<PassedCourse> = emptyList(),
    val attendanceRecords: List<AttendanceRecord> = emptyList(),
    /** Cancelled-session marks and session notes (optional in older archives). */
    val attendanceSessionStates: List<AttendanceSessionOverride> = emptyList(),
    /** Optional per-course attendance policy overrides (optional in older archives). */
    val attendancePolicies: List<AttendancePolicyEntity> = emptyList(),
    val academicTerms: List<AcademicTermWithCourses> = emptyList(),
    val plannerConstraints: PlannerConstraints = PlannerConstraints.EMPTY,
    /** Registered exams (dedicated exam center; optional in older archives). */
    val exams: List<Exam> = emptyList()
)

data class BackupCounts(
    val courses: Int = 0,
    val sections: Int = 0,
    val sessions: Int = 0,
    val documents: Int = 0,
    val attachments: Int = 0,
    val passedCourses: Int = 0,
    val attendanceRecords: Int = 0,
    val academicTerms: Int = 0,
    val archivedCourses: Int = 0,
    val exams: Int = 0
)

data class BackupManifest(
    val format: String = BackupCodec.FORMAT,
    val version: Int = BackupCodec.VERSION,
    val schemaVersion: Int = BackupCodec.SCHEMA_VERSION,
    val createdAtEpochMillis: Long = 0L,
    val appVersion: String = "",
    val databaseVersion: Int = 0,
    val counts: BackupCounts = BackupCounts()
)

data class BackupArchive(
    val manifest: BackupManifest,
    val data: BackupData,
    val preferences: UserPreferences,
    /** Original document id → raw bytes of the attached file stored in the ZIP. */
    val attachments: Map<Long, ByteArray> = emptyMap()
)

sealed interface BackupReadResult {
    data class Success(val archive: BackupArchive) : BackupReadResult
    data class Failure(val message: String) : BackupReadResult
}

class BackupFormatException(message: String) : Exception(message)
