package io.github.matteopollet.stepset.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.matteopollet.stepset.data.SettingsRepository
import io.github.matteopollet.stepset.data.WorkoutRepository
import io.github.matteopollet.stepset.data.db.DatedSet
import io.github.matteopollet.stepset.data.db.ExerciseBest
import io.github.matteopollet.stepset.domain.ExercisePoint
import io.github.matteopollet.stepset.domain.ExerciseTrend
import io.github.matteopollet.stepset.domain.Rhythm
import io.github.matteopollet.stepset.domain.Trend
import io.github.matteopollet.stepset.domain.WeightUnit
import io.github.matteopollet.stepset.domain.classifyTrend
import io.github.matteopollet.stepset.domain.rhythm
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class StatsUiState(
    val hasData: Boolean,
    val rhythm: Rhythm,
    /** Exercises that move — rising, plus ones too new to judge. */
    val movers: List<ExerciseTrend>,
    /** Exercises that need attention — flat or slipping. */
    val watch: List<ExerciseTrend>,
)

class StatsViewModel(
    private val workouts: WorkoutRepository,
    settings: SettingsRepository,
) : ViewModel() {
    val state: StateFlow<StatsUiState?> = combine(workouts.history, workouts.allWorkingSets) { history, sets ->
        val zone = ZoneId.systemDefault()
        val dates = history.map { Instant.ofEpochMilli(it.finishedAtMs ?: it.startedAtMs).atZone(zone).toLocalDate() }
        val trends = sets.groupBy { it.exerciseKey }.map { (key, exerciseSets) ->
            classifyTrend(name = exerciseSets.last().exerciseName, key = key, points = sessionBests(exerciseSets))
        }
        StatsUiState(
            hasData = history.isNotEmpty(),
            rhythm = rhythm(dates, LocalDate.now(zone)),
            movers = trends
                .filter { it.trend == Trend.Rising || it.trend == Trend.New }
                .sortedWith(
                    compareBy(
                        { it.trend != Trend.Rising },
                        { -it.deltaLoadKg },
                        { -it.deltaReps },
                        { -(it.lastBest?.finishedAtMs ?: 0L) },
                    ),
                ),
            watch = trends
                .filter { it.trend == Trend.Stalled || it.trend == Trend.Slipping }
                .sortedWith(compareBy({ it.trend != Trend.Slipping }, { -it.sessionsSinceBest })),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val unit: StateFlow<WeightUnit> = settings.settings.map { it.unit }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WeightUnit.Kg)

    fun progress(exerciseName: String): Flow<List<ExerciseBest>> = workouts.progress(exerciseName)

    /** Forgets the exercise's sets from workouts finished before [beforeMs]. */
    fun resetExercise(name: String, beforeMs: Long) {
        viewModelScope.launch { workouts.resetExerciseBefore(name, beforeMs) }
    }
}

/** Best working set per session, oldest first — the heaviest set, reps breaking ties. */
internal fun sessionBests(sets: List<DatedSet>): List<ExercisePoint> = sets
    .groupBy { it.finishedAtMs }
    .map { (at, sessionSets) ->
        sessionSets.maxWith(compareBy({ it.loadKg ?: 0.0 }, { it.reps }))
            .let { ExercisePoint(at, it.loadKg, it.reps) }
    }
    .sortedBy { it.finishedAtMs }
