package io.github.matteopollet.stepset

import android.content.Context
import io.github.matteopollet.stepset.data.BackupService
import io.github.matteopollet.stepset.data.ProgramRepository
import io.github.matteopollet.stepset.data.SettingsRepository
import io.github.matteopollet.stepset.data.WorkoutRepository
import io.github.matteopollet.stepset.data.db.StepsetDatabase
import io.github.matteopollet.stepset.session.ActiveWorkoutController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Manual dependency container: one instance per process, owned by [StepsetApplication]. */
class AppContainer(context: Context) {
    private val database = StepsetDatabase.create(context)
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val programs = ProgramRepository(database.programDao())
    val workouts = WorkoutRepository(database.workoutDao())
    val settings = SettingsRepository(context)
    val backups = BackupService(programs, workouts)
    val activeWorkout = ActiveWorkoutController(workouts, appScope)
}
