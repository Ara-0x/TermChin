package ir.courseplanner.app.data.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Optional per-course attendance policy override. Null fields inherit the
 * existing app-wide settings; the row never invents a limit by itself.
 *
 * [absenceLimit] follows the existing convention: 0 (or any non-positive
 * value) means "limit not set"; null inherits `UserPreferences.absenceLimit`.
 */
@Entity(
    tableName = "attendance_policies",
    foreignKeys = [
        ForeignKey(
            entity = Course::class,
            parentColumns = ["id"],
            childColumns = ["courseId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["courseId"])]
)
data class AttendancePolicyEntity(
    @PrimaryKey
    val courseId: Long,
    val absenceLimit: Int? = null,
    val lateCountsAsPresent: Boolean? = null,
    val excusedCountsAsAbsence: Boolean? = null,
    val updatedAt: Long = 0L
)

/**
 * Effective attendance policy for one course after merging its optional
 * override with the app-wide settings. Pure and fully testable.
 */
data class AttendancePolicy(
    /** Positive maximum tolerated absences; null means "limit not set". */
    val absenceLimit: Int?,
    val lateCountsAsPresent: Boolean = true,
    val excusedCountsAsAbsence: Boolean = false,
    /** True when the effective limit is the per-course override. */
    val hasCourseOverride: Boolean = false
) {
    val hasLimit: Boolean get() = absenceLimit != null
}
