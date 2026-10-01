package io.github.matteopollet.stepset.ui.session

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.matteopollet.stepset.data.ActiveWorkout
import io.github.matteopollet.stepset.data.LastPerformance
import io.github.matteopollet.stepset.data.Settings
import io.github.matteopollet.stepset.data.SettingsRepository
import io.github.matteopollet.stepset.data.WorkoutRepository
import io.github.matteopollet.stepset.data.db.exerciseKey
import io.github.matteopollet.stepset.domain.PastSet
import io.github.matteopollet.stepset.domain.SetType
import io.github.matteopollet.stepset.domain.WorkoutState
import io.github.matteopollet.stepset.domain.completeSet
import io.github.matteopollet.stepset.domain.suggestNext
import io.github.matteopollet.stepset.domain.updateDraft
import io.github.matteopollet.stepset.session.ActiveWorkoutController
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SessionUi(
    val workout: ActiveWorkout?,
    val loaded: Boolean,
    val settings: Settings,
    val lastTime: LastPerformance?,
)

class SessionViewModel(
    private val controller: ActiveWorkoutController,
    workouts: WorkoutRepository,
    settings: SettingsRepository,
) : ViewModel() {

    @OptIn(ExperimentalCoroutinesApi::class)
    private val lastTime = controller.active
        .map { it?.state?.current?.name }
        .distinctUntilChanged()
        .mapLatest { name -> name?.let { workouts.lastPerformance(it) } }

    val ui: StateFlow<SessionUi> = combine(
        controller.active,
        controller.loaded,
        settings.settings,
        lastTime,
    ) { workout, loaded, prefs, last -> SessionUi(workout, loaded, prefs, last) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SessionUi(null, false, Settings(), null))

    init {
        // Progressive overload: when an exercise starts, seed its first working set's draft
        // with the double-progression target so "Set done" logs the push by default.
        viewModelScope.launch {
            combine(controller.active, settings.settings, lastTime, ::Triple).collect { (active, prefs, last) ->
                val run = active?.state?.current ?: return@collect
                val plan = run.nextPlan
                val untapped = run.draft == null && run.logged.none { it.type != SetType.Warmup }
                if (!untapped || plan.type != SetType.Normal || plan.reps?.amrap == true ||
                    run.needsLoad || last?.exerciseKey != exerciseKey(run.name)
                ) {
                    return@collect
                }
                val past = last!!.sets.filter { it.type != SetType.Warmup.name }.map { PastSet(it.reps, it.loadKg) }
                suggestNext(plan.reps, past, prefs.unit, run.loadStepKg, run.repCap)?.let { s ->
                    controller.update { updateDraft(reps = s.reps, loadKg = s.loadKg, clearLoad = s.loadKg == null) }
                }
            }
        }
    }

    private var lastCompletedAtMs = 0L

    fun update(transition: WorkoutState.() -> WorkoutState) = controller.update(transition)

    /**
     * Logs the next set, ignoring a second tap within [DOUBLE_TAP_GUARD_MS] so a bounce
     * or a sweaty double tap never records a set that was not lifted. Returns true if logged.
     */
    fun completeSet(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (nowMs - lastCompletedAtMs < DOUBLE_TAP_GUARD_MS) return false
        lastCompletedAtMs = nowMs
        controller.update { completeSet(nowMs) }
        return true
    }

    suspend fun finish(): Long? = controller.finish()

    suspend fun discard() = controller.discard()

    private companion object {
        const val DOUBLE_TAP_GUARD_MS = 1_500L
    }
}
