package io.github.matteopollet.stepset.data

import io.github.matteopollet.stepset.domain.WeightUnit
import io.github.matteopollet.stepset.format.Backup
import kotlinx.coroutines.flow.first

/** What a restore added; programs or workouts already on the device are left as they are. */
data class RestoreResult(val programs: Int, val workouts: Int)

class BackupService(private val programs: ProgramRepository, private val workouts: WorkoutRepository) {

    suspend fun export(unit: WeightUnit): String =
        Backup.encode(programs.programs.first().map { it.program }, workouts.finishedStates(), unit)

    /** Adds what is missing — programs by name, workouts by start time — and never deletes. Null if not a backup. */
    suspend fun restore(text: String): RestoreResult? {
        val content = Backup.decode(text) ?: return null
        val existing = programs.programs.first().map { it.program.name.trim().lowercase() }.toSet()
        val added = content.programs.filter { it.name.trim().lowercase() !in existing }
        added.forEach { programs.save(it) }
        return RestoreResult(added.size, workouts.importHistory(content.workouts))
    }
}
