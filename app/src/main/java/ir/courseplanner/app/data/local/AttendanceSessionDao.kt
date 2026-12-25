package ir.courseplanner.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import ir.courseplanner.app.data.model.AttendancePolicyEntity
import ir.courseplanner.app.data.model.AttendanceSessionOverride
import kotlinx.coroutines.flow.Flow

@Dao
interface AttendanceSessionDao {

    @Query("SELECT * FROM attendance_session_states ORDER BY dateEpochDay DESC, startTime ASC")
    fun getAllSessionStates(): Flow<List<AttendanceSessionOverride>>

    @Query("SELECT * FROM attendance_session_states ORDER BY dateEpochDay DESC, startTime ASC")
    suspend fun getAllSessionStatesOnce(): List<AttendanceSessionOverride>

    @Query(
        """
        SELECT * FROM attendance_session_states
        WHERE sectionId = :sectionId
          AND dateEpochDay = :dateEpochDay
          AND startTime = :startTime
        LIMIT 1
        """
    )
    suspend fun getSessionState(
        sectionId: Long,
        dateEpochDay: Long,
        startTime: String
    ): AttendanceSessionOverride?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSessionState(state: AttendanceSessionOverride): Long

    @Query(
        """
        DELETE FROM attendance_session_states
        WHERE sectionId = :sectionId
          AND dateEpochDay = :dateEpochDay
          AND startTime = :startTime
        """
    )
    suspend fun deleteSessionState(
        sectionId: Long,
        dateEpochDay: Long,
        startTime: String
    )

    @Query("DELETE FROM attendance_session_states")
    suspend fun deleteAllSessionStates()
}

@Dao
interface AttendancePolicyDao {

    @Query("SELECT * FROM attendance_policies")
    fun getAllPolicies(): Flow<List<AttendancePolicyEntity>>

    @Query("SELECT * FROM attendance_policies")
    suspend fun getAllPoliciesOnce(): List<AttendancePolicyEntity>

    @Query("SELECT * FROM attendance_policies WHERE courseId = :courseId LIMIT 1")
    suspend fun getPolicy(courseId: Long): AttendancePolicyEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPolicy(policy: AttendancePolicyEntity)

    @Query("DELETE FROM attendance_policies WHERE courseId = :courseId")
    suspend fun deletePolicy(courseId: Long)

    @Query("DELETE FROM attendance_policies")
    suspend fun deleteAllPolicies()
}
