package io.github.matteopollet.stepset

import android.content.Context
import io.github.matteopollet.stepset.data.ProgramRepository
import io.github.matteopollet.stepset.data.SettingsRepository
import io.github.matteopollet.stepset.data.WorkoutRepository
import io.github.matteopollet.stepset.data.db.StepsetDatabase

/** Manual dependency container: one instance per process, owned by [StepsetApplication]. */
class AppContainer(context: Context) {
    private val database = StepsetDatabase.create(context)

    val programs = ProgramRepository(database.programDao())
    val workouts = WorkoutRepository(database.workoutDao())
    val settings = SettingsRepository(context)
}
