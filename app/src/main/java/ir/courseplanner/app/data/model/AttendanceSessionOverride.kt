package ir.courseplanner.app.data.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Per-occurrence session state that is independent from attendance records:
 * a cancelled class or a note about a session. Auto-generated sessions stay
 * virtual (derived from the weekly timetable), so only deviations are stored.
 *
 * Logical key: (sectionId, dateEpochDay, startTime), mirroring AttendanceRecord.
 */
@Entity(
    tableName = "attendance_session_states",
    foreignKeys = [
        ForeignKey(
            entity = CourseSection::class,
            parentColumns = ["id"],
            childColumns = ["sectionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["sectionId"]),
        Index(value = ["sectionId", "dateEpochDay", "startTime"], unique = true)
    ]
)
data class AttendanceSessionOverride(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val sectionId: Long,
    val dateEpochDay: Long,
    val startTime: String,
    val endTime: String,
    val isCancelled: Boolean = false,
    val note: String = "",
    val updatedAt: Long = 0L
)
