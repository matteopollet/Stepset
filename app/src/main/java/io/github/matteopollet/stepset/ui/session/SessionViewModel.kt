package io.github.matteopollet.stepset.ui.session

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.matteopollet.stepset.data.ActiveWorkout
import io.github.matteopollet.stepset.data.LastPerformance
import io.github.matteopollet.stepset.data.ProgramRepository
import io.github.matteopollet.stepset.data.Settings
import io.github.matteopollet.stepset.data.SettingsRepository
import io.github.matteopollet.stepset.data.WorkoutRepository
import io.github.matteopollet.stepset.domain.PastSet
import io.github.matteopollet.stepset.domain.SessionDiff
import io.github.matteopollet.stepset.domain.SessionPlan
import io.github.matteopollet.stepset.domain.SetType
import io.github.matteopollet.stepset.domain.WorkoutState
import io.github.matteopollet.stepset.domain.completeSet
import io.github.matteopollet.stepset.domain.deviationFrom
import io.github.matteopollet.stepset.domain.Program
import io.github.matteopollet.stepset.domain.exerciseKey
import io.github.matteopollet.stepset.domain.MACHINE_SEPARATOR
import io.github.matteopollet.stepset.domain.performedSession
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

/** What to do with the routine when the finished session no longer matches it. */
enum class SyncChoice { Update, SaveAsNew, Keep }

/** A workout that deviated from the session plan it started from, with the sync material. */
data class FinishDeviation(
    val programId: Long,
    val plan: SessionPlan,
    val diff: SessionDiff,
    val performed: SessionPlan,
)

class SessionViewModel(
    private val controller: ActiveWorkoutController,
    private val programs: ProgramRepository,
    workouts: WorkoutRepository,
    settings: SettingsRepository,
) : ViewModel() {

    @OptIn(ExperimentalCoroutinesApi::class)
    private val lastTime = controller.active
        .map { it?.state?.current?.let { run -> run.historyName to run.name.takeIf { run.machine != null } } }
        .distinctUntilChanged()
        .mapLatest { names -> names?.let { (history, usual) -> workouts.lastPerformance(history, usual) } }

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
                    run.needsLoad || last?.exerciseKey != exerciseKey(run.historyName)
                ) {
                    return@collect
                }
                val past = last!!.sets.filter { it.type != SetType.Warmup.name }.map { PastSet(it.reps, it.loadKg) }
                suggestNext(plan.reps, past, prefs.unit, run.loadStepKg, run.repCap, last.carriedGain)?.let { s ->
                    controller.update { updateDraft(reps = s.reps, loadKg = s.loadKg, clearLoad = s.loadKg == null) }
                }
            }
        }
    }

    /** Every history name already lifted, most recent first, machines included. */
    val historyNames: StateFlow<List<String>> = workouts.allWorkingSets
        .map { sets -> sets.asReversed().map { it.exerciseName }.distinctBy(::exerciseKey) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Every exercise name already lifted, most recent first: one tap instead of typing. */
    val knownExercises: StateFlow<List<String>> = historyNames
        // shortcut: an exercise whose own name holds " · " is taken for a machine and not suggested.
        .map { names -> names.filterNot { MACHINE_SEPARATOR in it } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** A session started empty, not from a program. */
    val isFree: Boolean get() = controller.active.value?.programId == null

    /** Finishes a free session and keeps what was lifted as a one-session program named [name]. */
    suspend fun finishAsProgram(name: String): Long? {
        val active = controller.active.value ?: return null
        val session = active.state.performedSession(SessionPlan(name, emptyList())).copy(name = name)
        val workoutId = controller.finish()
        if (workoutId != null && session.exercises.isNotEmpty()) programs.save(Program(name, listOf(session)))
        return workoutId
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

    /**
     * How the session that is about to finish deviates from the routine it started from,
     * or null when it ran as planned (or has nothing to sync back).
     */
    suspend fun deviation(): FinishDeviation? {
        val active = controller.active.value ?: return null
        val programId = active.programId ?: return null
        if (active.state.loggedSets.isEmpty()) return null
        val stored = programs.get(programId) ?: return null
        val plan = stored.program.sessions.firstOrNull { it.name == active.state.sessionName } ?: return null
        val diff = active.state.deviationFrom(plan) ?: return null
        return FinishDeviation(programId, plan, diff, active.state.performedSession(plan))
    }

    /** Finishes the workout, then writes the performed exercises back to the routine per [sync]. */
    suspend fun finish(deviation: FinishDeviation, sync: SyncChoice): Long? {
        val workoutId = controller.finish()
        if (workoutId != null) {
            when (sync) {
                SyncChoice.Update -> programs.updateSession(deviation.programId, deviation.performed)
                SyncChoice.SaveAsNew -> programs.addSessionCopy(deviation.programId, deviation.performed)
                SyncChoice.Keep -> Unit
            }
        }
        return workoutId
    }

    suspend fun discard() = controller.discard()

    private companion object {
        const val DOUBLE_TAP_GUARD_MS = 1_500L
    }
}
