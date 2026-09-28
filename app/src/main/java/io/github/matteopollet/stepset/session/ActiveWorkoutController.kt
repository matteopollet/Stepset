package io.github.matteopollet.stepset.session

import io.github.matteopollet.stepset.data.ActiveWorkout
import io.github.matteopollet.stepset.data.WorkoutRepository
import io.github.matteopollet.stepset.domain.SessionPlan
import io.github.matteopollet.stepset.domain.WorkoutState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Single owner of the workout in progress, shared by the session screen and the
 * foreground service. Transitions apply instantly in memory; persistence follows
 * asynchronously, always writing the latest state.
 */
class ActiveWorkoutController(
    private val repository: WorkoutRepository,
    private val scope: CoroutineScope,
) {
    private val _active = MutableStateFlow<ActiveWorkout?>(null)
    val active: StateFlow<ActiveWorkout?> = _active.asStateFlow()

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    private val pendingWrites = Channel<ActiveWorkout>(Channel.CONFLATED)

    init {
        scope.launch {
            _active.value = repository.active.first()
            _loaded.value = true
            for (workout in pendingWrites) repository.save(workout.id, workout.state)
        }
    }

    fun update(transition: WorkoutState.() -> WorkoutState) {
        val current = _active.value ?: return
        val next = current.copy(state = current.state.transition())
        if (next.state == current.state) return
        _active.value = next
        pendingWrites.trySend(next)
    }

    suspend fun start(programId: Long?, programName: String?, session: SessionPlan, defaultRestSeconds: Int) {
        if (_active.value != null) return
        val id = repository.start(programId, programName, session, defaultRestSeconds)
        _active.value = repository.active.first { it?.id == id }
    }

    suspend fun finish(): Long? {
        val workout = _active.value ?: return null
        _active.value = null
        repository.finish(workout)
        return workout.id.takeIf { workout.state.loggedSets.isNotEmpty() }
    }

    suspend fun discard() {
        val workout = _active.value ?: return
        _active.value = null
        repository.discard(workout.id)
    }
}
