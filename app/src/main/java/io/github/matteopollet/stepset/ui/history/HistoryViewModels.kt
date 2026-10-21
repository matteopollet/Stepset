package io.github.matteopollet.stepset.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.matteopollet.stepset.data.HistoryFilter
import io.github.matteopollet.stepset.data.SettingsRepository
import io.github.matteopollet.stepset.data.WorkoutRepository
import io.github.matteopollet.stepset.data.db.ExerciseBest
import io.github.matteopollet.stepset.data.db.WorkoutEntity
import io.github.matteopollet.stepset.domain.WeightUnit
import io.github.matteopollet.stepset.domain.WorkoutState
import io.github.matteopollet.stepset.domain.addLoggedSet
import io.github.matteopollet.stepset.domain.deleteSet
import io.github.matteopollet.stepset.domain.editSet
import io.github.matteopollet.stepset.format.WorkoutExport
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HistoryViewModel(
    private val workouts: WorkoutRepository,
    settings: SettingsRepository,
) : ViewModel() {
    val history: StateFlow<List<WorkoutEntity>?> = workouts.history
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val unit: StateFlow<WeightUnit> = settings.settings.map { it.unit }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WeightUnit.Kg)

    suspend fun exportJson(filter: HistoryFilter = HistoryFilter.All): String =
        WorkoutExport.exportHistoryJson(workouts.finishedStates(filter), unit.value)
}

class WorkoutDetailViewModel(
    private val workoutId: Long,
    private val workouts: WorkoutRepository,
    settings: SettingsRepository,
) : ViewModel() {
    val workout: StateFlow<WorkoutState?> = workouts.observe(workoutId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val unit: StateFlow<WeightUnit> = settings.settings.map { it.unit }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WeightUnit.Kg)

    fun progress(exerciseName: String): Flow<List<ExerciseBest>> = workouts.progress(exerciseName)

    /** Corrects a logged set; the flattened set rows are rewritten so stats follow. */
    fun updateSet(exerciseId: Long, setId: Long, reps: Int, loadKg: Double?) {
        val state = workout.value ?: return
        viewModelScope.launch {
            workouts.saveFinished(
                workoutId,
                state.editSet(exerciseId, setId, reps = reps, loadKg = loadKg, clearLoad = loadKg == null),
            )
        }
    }

    /** Adds a set that was lifted but never logged. */
    fun addSet(exerciseId: Long, reps: Int, loadKg: Double?) {
        val state = workout.value ?: return
        viewModelScope.launch { workouts.saveFinished(workoutId, state.addLoggedSet(exerciseId, reps, loadKg)) }
    }

    fun deleteSet(exerciseId: Long, setId: Long) {
        val state = workout.value ?: return
        viewModelScope.launch { workouts.saveFinished(workoutId, state.deleteSet(exerciseId, setId)) }
    }

    /** Forgets the exercise's sets from workouts finished before [beforeMs]. */
    fun resetExercise(name: String, beforeMs: Long) {
        viewModelScope.launch { workouts.resetExerciseBefore(name, beforeMs) }
    }

    suspend fun delete() = workouts.discard(workoutId)
}
