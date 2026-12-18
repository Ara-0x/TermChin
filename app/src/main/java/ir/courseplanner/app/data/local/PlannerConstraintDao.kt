package ir.courseplanner.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PlannerConstraintDao {

    @Query("SELECT * FROM planner_constraints WHERE id = 1 LIMIT 1")
    fun observeConstraints(): Flow<PlannerConstraintsEntity?>

    @Query("SELECT * FROM planner_constraints WHERE id = 1 LIMIT 1")
    suspend fun getConstraintsOnce(): PlannerConstraintsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConstraints(entity: PlannerConstraintsEntity)

    @Query("DELETE FROM planner_constraints")
    suspend fun deleteAllConstraints()
}
