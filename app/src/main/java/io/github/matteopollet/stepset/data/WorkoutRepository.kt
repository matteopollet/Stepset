package io.github.matteopollet.stepset.data

import io.github.matteopollet.stepset.domain.ExercisePoint
import io.github.matteopollet.stepset.data.db.DatedSet
import io.github.matteopollet.stepset.data.db.ExerciseBest
import io.github.matteopollet.stepset.data.db.PerformedSetEntity
import io.github.matteopollet.stepset.data.db.WorkoutDao
import io.github.matteopollet.stepset.data.db.WorkoutEntity
import io.github.matteopollet.stepset.domain.SessionPlan
import io.github.matteopollet.stepset.domain.WorkoutState
import io.github.matteopollet.stepset.domain.exerciseKey
import io.github.matteopollet.stepset.domain.PastSet
import io.github.matteopollet.stepset.domain.SetType
import io.github.matteopollet.stepset.domain.carriedGain
import io.github.matteopollet.stepset.domain.finish
import io.github.matteopollet.stepset.domain.startWorkout
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

data class ActiveWorkout(val id: Long, val programId: Long?, val state: WorkoutState)

/** The last sets on one exercise (and machine), with the strength gained since on the usual machine. */
data class LastPerformance(val exerciseKey: String, val sets: List<PerformedSetEntity>, val carriedGain: Double = 0.0)

/** Which finished workouts an export covers. */
sealed interface HistoryFilter {
    data object All : HistoryFilter
    data class Last(val count: Int) : HistoryFilter
    data class Since(val fromMs: Long) : HistoryFilter
    data class Selection(val ids: Set<Long>) : HistoryFilter
}

class WorkoutRepository(
    private val dao: WorkoutDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val json = Json { ignoreUnknownKeys = true }

    val active: Flow<ActiveWorkout?> = dao.observeActive().map { it?.toActive() }

    val history: Flow<List<WorkoutEntity>> = dao.observeFinished()

    fun observe(id: Long): Flow<WorkoutState?> = dao.observe(id).map { it?.decodeState() }

    /** Decoded states of the finished workouts covered by [filter], newest first — for the export. */
    suspend fun finishedStates(filter: HistoryFilter = HistoryFilter.All): List<WorkoutState> =
        dao.finished().let { workouts ->
            when (filter) {
                HistoryFilter.All -> workouts
                is HistoryFilter.Last -> workouts.take(filter.count)
                is HistoryFilter.Since -> workouts.filter { (it.finishedAtMs ?: it.startedAtMs) >= filter.fromMs }
                is HistoryFilter.Selection -> workouts.filter { it.id in filter.ids }
            }
        }.map { it.decodeState() }

    suspend fun start(programId: Long?, programName: String?, session: SessionPlan, defaultRestSeconds: Int): Long {
        val state = startWorkout(programName, session, defaultRestSeconds, clock())
        return dao.insert(
            WorkoutEntity(
                programId = programId,
                programName = programName,
                sessionName = session.name,
                startedAtMs = state.startedAtMs,
                stateJson = encode(state),
            ),
        )
    }

    suspend fun save(id: Long, state: WorkoutState) = dao.updateState(id, encode(state))

    /** Freezes the workout into history. Workouts with no logged set are discarded instead. */
    suspend fun finish(active: ActiveWorkout) {
        val state = active.state.finish(clock())
        if (state.loggedSets.isEmpty()) {
            dao.delete(active.id)
            return
        }
        val sets = performedSets(active.id, state)
        val entity = WorkoutEntity(
            id = active.id,
            programId = active.programId,
            programName = state.programName,
            sessionName = state.sessionName,
            startedAtMs = state.startedAtMs,
            finishedAtMs = state.finishedAtMs,
            stateJson = encode(state),
            volumeKg = state.volumeKg,
            setCount = state.loggedSets.size,
        )
        dao.finish(entity, sets)
    }

    suspend fun discard(id: Long) = dao.delete(id)

    /**
     * Rewrites a finished workout after a correction from the history — the stored
     * document and the flattened set rows feeding stats and suggestions move together.
     */
    suspend fun saveFinished(id: Long, state: WorkoutState) {
        val existing = dao.get(id) ?: return
        dao.updateFinished(
            existing.copy(stateJson = encode(state), volumeKg = state.volumeKg, setCount = state.loggedSets.size),
            performedSets(id, state),
        )
    }

    /**
     * Inserts decoded workouts into history, skipping empty ones and any already present
     * (same start second and session name — exports keep whole seconds), so re-importing
     * the same document is a no-op.
     * Returns how many were actually added.
     */
    suspend fun importHistory(states: List<WorkoutState>): Int {
        val existing = dao.finished().mapTo(HashSet()) { it.startedAtMs / 1000 to it.sessionName }
        var imported = 0
        for (state in states) {
            if (state.loggedSets.isEmpty() || !existing.add(state.startedAtMs / 1000 to state.sessionName)) continue
            // workoutId 0 is rebound to the generated id inside the transaction
            val sets = performedSets(0, state)
            dao.importWorkout(
                WorkoutEntity(
                    programId = null,
                    programName = state.programName,
                    sessionName = state.sessionName,
                    startedAtMs = state.startedAtMs,
                    finishedAtMs = state.finishedAtMs,
                    stateJson = encode(state),
                    volumeKg = state.volumeKg,
                    setCount = state.loggedSets.size,
                ),
                sets,
            )
            imported++
        }
        return imported
    }

    /**
     * The last sets under [historyName]. When it is another machine of [usualName], also the
     * strength gained on the usual machine since that visit — see [carriedGain].
     */
    suspend fun lastPerformance(historyName: String, usualName: String? = null): LastPerformance? {
        val key = exerciseKey(historyName)
        val sets = dao.lastSetsFor(key).takeIf { it.isNotEmpty() } ?: return null
        val gain = usualName?.let { usual ->
            val visitMs = sets.maxOf { it.completedAtMs }
            carriedGain(dao.lastSetsFor(exerciseKey(usual), visitMs).firstWorking(), dao.lastSetsFor(exerciseKey(usual)).firstWorking())
        } ?: 0.0
        return LastPerformance(key, sets, gain)
    }

    private fun List<PerformedSetEntity>.firstWorking(): PastSet? =
        firstOrNull { it.type != SetType.Warmup.name }?.let { PastSet(it.reps, it.loadKg) }

    /** The best real set of each workout for one exercise — one set's load and reps, never two sets mixed. */
    fun progress(exerciseName: String): Flow<List<ExerciseBest>> = dao.observeWorkingSets(exerciseKey(exerciseName))
        .map { sets -> sessionBests(sets).map { ExerciseBest(it.finishedAtMs, it.loadKg, it.reps) } }

    /** Forgets an exercise's sets from workouts finished before [beforeMs] — see [WorkoutDao.dropSetsBefore]. */
    suspend fun resetExerciseBefore(exerciseName: String, beforeMs: Long) =
        dao.dropSetsBefore(exerciseKey(exerciseName), beforeMs)

    /** Every working set ever logged, with its workout's finish date. */
    val allWorkingSets: Flow<List<DatedSet>> = dao.observeAllWorkingSets()

    private fun performedSets(workoutId: Long, state: WorkoutState) =
        state.exercises.filter { it.logged.isNotEmpty() }.flatMapIndexed { order, run ->
            run.logged.mapIndexed { index, set ->
                PerformedSetEntity(
                    workoutId = workoutId,
                    exerciseName = run.historyName,
                    exerciseKey = exerciseKey(run.historyName),
                    exerciseOrder = order,
                    setIndex = index,
                    reps = set.reps,
                    loadKg = set.loadKg,
                    rir = set.rir,
                    type = set.type.name,
                    completedAtMs = set.completedAtMs,
                )
            }
        }

    private fun encode(state: WorkoutState) = json.encodeToString(WorkoutState.serializer(), state)

    private fun WorkoutEntity.decodeState(): WorkoutState = json.decodeFromString(WorkoutState.serializer(), stateJson)

    private fun WorkoutEntity.toActive() = ActiveWorkout(id, programId, decodeState())
}

/** Best working set per session, oldest first — the heaviest set, reps breaking ties. */
internal fun sessionBests(sets: List<DatedSet>): List<ExercisePoint> = sets
    .groupBy { it.finishedAtMs }
    .map { (at, sessionSets) ->
        sessionSets.maxWith(compareBy({ it.loadKg ?: 0.0 }, { it.reps }))
            .let { ExercisePoint(at, it.loadKg, it.reps) }
    }
    .sortedBy { it.finishedAtMs }
