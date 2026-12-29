package ir.courseplanner.app.data.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** The kind of an exam in the exam management center. */
enum class ExamType(val titleFa: String) {
    MIDTERM("امتحان میان‌ترم"),
    FINAL("امتحان پایان‌ترم"),
    QUIZ("کوییز"),
    OTHER("سایر");

    companion object {
        fun fromName(raw: String?): ExamType {
            if (raw.isNullOrBlank()) return FINAL
            return values().firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: FINAL
        }
    }
}

/**
 * One registered exam for a course.
 *
 * A course may have several exams (for example a midterm and a final, or a
 * quiz on a different date) but the repository rejects an accidental duplicate
 * with the same course + type + date. Dates are stored as local epoch days so
 * countdowns never shift across time zones; the optional time is a normalized
 * local `HH:mm` wall-clock string (empty when unknown).
 *
 * Per-exam reminder flags default to the three standard intervals (7, 3 and 1
 * days before). Global switches in [ir.courseplanner.app.data.preferences.UserPreferences]
 * act as an additional gate; the effective reminder is enabled only when both
 * the global and per-exam flag are on.
 */
@Entity(
    tableName = "exams",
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
data class Exam(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val courseId: Long,
    val examType: ExamType = ExamType.FINAL,
    val examDateEpochDay: Long,
    /** Optional local wall-clock time in `HH:mm`, empty when not provided. */
    val examTime: String = "",
    val location: String = "",
    val notes: String = "",
    val remind7Days: Boolean = true,
    val remind3Days: Boolean = true,
    val remind1Day: Boolean = true,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
) {
    /** Reminder flag for one of the supported intervals (7, 3 or 1 days). */
    fun reminderEnabled(daysBefore: Int): Boolean = when (daysBefore) {
        7 -> remind7Days
        3 -> remind3Days
        1 -> remind1Day
        else -> false
    }
}
