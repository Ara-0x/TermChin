package ir.courseplanner.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import ir.courseplanner.app.data.model.Exam
import kotlinx.coroutines.flow.Flow

@Dao
interface ExamDao {

    @Query(
        "SELECT * FROM exams " +
            "ORDER BY examDateEpochDay ASC, " +
            "CASE WHEN examTime = '' THEN 1 ELSE 0 END ASC, examTime ASC, id ASC"
    )
    fun observeAllExams(): Flow<List<Exam>>

    @Query(
        "SELECT * FROM exams " +
            "ORDER BY examDateEpochDay ASC, " +
            "CASE WHEN examTime = '' THEN 1 ELSE 0 END ASC, examTime ASC, id ASC"
    )
    suspend fun getAllExamsOnce(): List<Exam>

    @Query("SELECT * FROM exams WHERE id = :examId LIMIT 1")
    suspend fun getExamById(examId: Long): Exam?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertExam(exam: Exam): Long

    @Update
    suspend fun updateExam(exam: Exam)

    @Query(
        "UPDATE exams SET remind7Days = :remind7Days, remind3Days = :remind3Days, " +
            "remind1Day = :remind1Day, updatedAt = :updatedAt WHERE id = :examId"
    )
    suspend fun updateReminderFlags(
        examId: Long,
        remind7Days: Boolean,
        remind3Days: Boolean,
        remind1Day: Boolean,
        updatedAt: Long
    )

    @Query("DELETE FROM exams WHERE id = :examId")
    suspend fun deleteExamById(examId: Long)

    @Query("DELETE FROM exams")
    suspend fun deleteAllExams()
}
