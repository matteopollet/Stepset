package io.github.matteopollet.stepset.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ProgramDao {
    @Query("SELECT * FROM programs ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<ProgramEntity>>

    @Query("SELECT * FROM programs WHERE id = :id")
    fun observe(id: Long): Flow<ProgramEntity?>

    @Query("SELECT * FROM programs WHERE id = :id")
    suspend fun get(id: Long): ProgramEntity?

    @Insert
    suspend fun insert(program: ProgramEntity): Long

    @Update
    suspend fun update(program: ProgramEntity)

    @Query("DELETE FROM programs WHERE id = :id")
    suspend fun delete(id: Long)
}

data class ExerciseBest(val finishedAtMs: Long, val bestLoadKg: Double?, val bestReps: Int)

/** One working set with the date its workout finished — the raw material of the stats screen. */
data class DatedSet(
    val exerciseKey: String,
    val exerciseName: String,
    val reps: Int,
    val loadKg: Double?,
    val finishedAtMs: Long,
)

@Dao
interface WorkoutDao {
    @Query("SELECT * FROM workouts WHERE finishedAtMs IS NULL ORDER BY startedAtMs DESC LIMIT 1")
    fun observeActive(): Flow<WorkoutEntity?>

    @Query("SELECT * FROM workouts WHERE finishedAtMs IS NOT NULL ORDER BY finishedAtMs DESC")
    fun observeFinished(): Flow<List<WorkoutEntity>>

    @Query("SELECT * FROM workouts WHERE finishedAtMs IS NOT NULL ORDER BY finishedAtMs DESC")
    suspend fun finished(): List<WorkoutEntity>

    @Query("SELECT * FROM workouts WHERE id = :id")
    fun observe(id: Long): Flow<WorkoutEntity?>

    @Query("SELECT * FROM workouts WHERE id = :id")
    suspend fun get(id: Long): WorkoutEntity?

    @Insert
    suspend fun insert(workout: WorkoutEntity): Long

    @Query("UPDATE workouts SET stateJson = :stateJson WHERE id = :id")
    suspend fun updateState(id: Long, stateJson: String)

    @Update
    suspend fun update(workout: WorkoutEntity)

    @Query("DELETE FROM workouts WHERE id = :id")
    suspend fun delete(id: Long)

    @Insert
    suspend fun insertSets(sets: List<PerformedSetEntity>)

    @Query("DELETE FROM performed_sets WHERE workoutId = :workoutId")
    suspend fun deleteSetsFor(workoutId: Long)

    /**
     * Drops an exercise's sets from every workout finished before [beforeMs] — used to
     * recalibrate stats and suggestions when old data isn't comparable (e.g. a different
     * machine). The sets stay in each workout's stored document.
     */
    @Query(
        """
        DELETE FROM performed_sets WHERE exerciseKey = :key AND workoutId IN (
            SELECT id FROM workouts WHERE finishedAtMs < :beforeMs
        )
        """,
    )
    suspend fun dropSetsBefore(key: String, beforeMs: Long)

    @Transaction
    suspend fun finish(workout: WorkoutEntity, sets: List<PerformedSetEntity>) {
        update(workout)
        insertSets(sets)
    }

    /** Rewrites a finished workout and its set rows after a correction from the history. */
    @Transaction
    suspend fun updateFinished(workout: WorkoutEntity, sets: List<PerformedSetEntity>) {
        update(workout)
        deleteSetsFor(workout.id)
        insertSets(sets)
    }

    /** Inserts a finished workout and its sets; the generated id links the two. */
    @Transaction
    suspend fun importWorkout(workout: WorkoutEntity, sets: List<PerformedSetEntity>) {
        val workoutId = insert(workout)
        insertSets(sets.map { it.copy(workoutId = workoutId) })
    }

    /** Sets of the most recent workout finished by [beforeMs] that included this exercise. */
    @Query(
        """
        SELECT * FROM performed_sets WHERE exerciseKey = :key AND workoutId = (
            SELECT s.workoutId FROM performed_sets s JOIN workouts w ON w.id = s.workoutId
            WHERE s.exerciseKey = :key AND w.finishedAtMs IS NOT NULL AND w.finishedAtMs <= :beforeMs
            ORDER BY w.finishedAtMs DESC LIMIT 1
        ) ORDER BY setIndex
        """,
    )
    suspend fun lastSetsFor(key: String, beforeMs: Long = Long.MAX_VALUE): List<PerformedSetEntity>

    /** Every working set of one exercise across finished workouts, oldest first. */
    @Query(
        """
        SELECT s.exerciseKey AS exerciseKey, s.exerciseName AS exerciseName,
               s.reps AS reps, s.loadKg AS loadKg, w.finishedAtMs AS finishedAtMs
        FROM performed_sets s JOIN workouts w ON w.id = s.workoutId
        WHERE s.exerciseKey = :key AND s.type != 'Warmup' AND w.finishedAtMs IS NOT NULL
        ORDER BY w.finishedAtMs
        """,
    )
    fun observeWorkingSets(key: String): Flow<List<DatedSet>>

    /** Every working set of every finished workout, oldest first — grouped per exercise by the stats screen. */
    @Query(
        """
        SELECT s.exerciseKey AS exerciseKey, s.exerciseName AS exerciseName,
               s.reps AS reps, s.loadKg AS loadKg, w.finishedAtMs AS finishedAtMs
        FROM performed_sets s JOIN workouts w ON w.id = s.workoutId
        WHERE s.type != 'Warmup' AND w.finishedAtMs IS NOT NULL
        ORDER BY w.finishedAtMs
        """,
    )
    fun observeAllWorkingSets(): Flow<List<DatedSet>>
}
