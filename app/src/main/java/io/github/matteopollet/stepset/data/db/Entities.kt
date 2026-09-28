package io.github.matteopollet.stepset.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** A program stored in the canonical portable format, so export is a straight read. */
@Entity(tableName = "programs")
data class ProgramEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val document: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

/**
 * A workout, in progress (`finishedAtMs == null`) or finished. [stateJson] holds the full
 * serialized workout state and is rewritten after every action while in progress.
 */
@Entity(tableName = "workouts", indices = [Index("finishedAtMs")])
data class WorkoutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val programId: Long?,
    val programName: String?,
    val sessionName: String,
    val startedAtMs: Long,
    val finishedAtMs: Long? = null,
    val stateJson: String,
    val volumeKg: Double = 0.0,
    val setCount: Int = 0,
)

/** One performed set of a finished workout, flattened for history and progression queries. */
@Entity(
    tableName = "performed_sets",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutEntity::class,
            parentColumns = ["id"],
            childColumns = ["workoutId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("workoutId"), Index("exerciseKey")],
)
data class PerformedSetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutId: Long,
    val exerciseName: String,
    val exerciseKey: String,
    val exerciseOrder: Int,
    val setIndex: Int,
    val reps: Int,
    val loadKg: Double?,
    val rir: Int?,
    val type: String,
    val completedAtMs: Long,
)

/** Normalizes an exercise name so "Bench Press " and "bench press" share their history. */
fun exerciseKey(name: String): String = name.trim().lowercase().replace(Regex("\\s+"), " ")
