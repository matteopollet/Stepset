package io.github.matteopollet.stepset.ui.programs

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.matteopollet.stepset.data.ProgramRepository
import io.github.matteopollet.stepset.data.SettingsRepository
import io.github.matteopollet.stepset.data.StoredProgram
import io.github.matteopollet.stepset.domain.SessionPlan
import io.github.matteopollet.stepset.domain.WeightUnit
import io.github.matteopollet.stepset.domain.withAddedSession
import io.github.matteopollet.stepset.domain.withCopiedSession
import io.github.matteopollet.stepset.domain.withRenamedSession
import io.github.matteopollet.stepset.domain.withoutSession
import io.github.matteopollet.stepset.format.ExamplePrograms
import io.github.matteopollet.stepset.session.ActiveWorkoutController
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ProgramsUi(val programs: List<StoredProgram>? = null, val unit: WeightUnit = WeightUnit.Kg)

class ProgramsViewModel(
    private val programs: ProgramRepository,
    settings: SettingsRepository,
) : ViewModel() {
    val ui: StateFlow<ProgramsUi> = combine(programs.programs, settings.settings) { list, prefs -> ProgramsUi(list, prefs.unit) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProgramsUi())

    fun addExample(french: Boolean, onAdded: (Long) -> Unit) {
        viewModelScope.launch { onAdded(programs.save(ExamplePrograms.pushPullLegs(french))) }
    }
}

sealed interface StartResult {
    data object Started : StartResult
    data object AnotherInProgress : StartResult
}

class ProgramDetailViewModel(
    private val programId: Long,
    private val programs: ProgramRepository,
    private val settings: SettingsRepository,
    private val controller: ActiveWorkoutController,
) : ViewModel() {
    val program: StateFlow<StoredProgram?> = programs.observe(programId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val unit: StateFlow<WeightUnit> = settings.settings.map { it.unit }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WeightUnit.Kg)

    suspend fun start(sessionIndex: Int): StartResult {
        if (controller.active.value != null) return StartResult.AnotherInProgress
        val stored = program.value ?: programs.get(programId) ?: return StartResult.AnotherInProgress
        val session = stored.program.sessions.getOrNull(sessionIndex) ?: return StartResult.AnotherInProgress
        controller.start(programId, stored.program.name, session, settings.settings.first().defaultRestSeconds)
        return StartResult.Started
    }

    suspend fun exportJson(): String? = programs.export(programId, unit.value)

    suspend fun delete() = programs.delete(programId)

    /** Applies a session-list edit; a program left without any exercise would fail to decode. */
    private suspend fun updateSessions(transform: (List<SessionPlan>) -> List<SessionPlan>) {
        val stored = program.value ?: programs.get(programId) ?: return
        val sessions = transform(stored.program.sessions)
        if (sessions.none { it.exercises.isNotEmpty() }) return
        programs.save(stored.program.copy(sessions = sessions), programId)
    }

    suspend fun addSession(name: String) = updateSessions { it.withAddedSession(name) }

    suspend fun renameSession(index: Int, name: String) = updateSessions { it.withRenamedSession(index, name) }

    suspend fun duplicateSession(index: Int) = updateSessions { it.withCopiedSession(index) }

    suspend fun deleteSession(index: Int) = updateSessions { it.withoutSession(index) }
}
