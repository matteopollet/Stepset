package io.github.matteopollet.stepset.ui.importer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.matteopollet.stepset.data.ProgramRepository
import io.github.matteopollet.stepset.data.SettingsRepository
import io.github.matteopollet.stepset.data.StoredProgram
import io.github.matteopollet.stepset.data.WorkoutRepository
import io.github.matteopollet.stepset.domain.ExercisePlan
import io.github.matteopollet.stepset.domain.Program
import io.github.matteopollet.stepset.domain.SessionPlan
import io.github.matteopollet.stepset.domain.WeightUnit
import io.github.matteopollet.stepset.domain.WorkoutState
import io.github.matteopollet.stepset.domain.exerciseKey
import io.github.matteopollet.stepset.domain.withAddedSession
import io.github.matteopollet.stepset.format.DecodeError
import io.github.matteopollet.stepset.format.DecodeResult
import io.github.matteopollet.stepset.format.HistoryResult
import io.github.matteopollet.stepset.format.ProgramCodec
import io.github.matteopollet.stepset.format.WorkoutImport
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ImportUi(
    val text: String = "",
    val error: DecodeError? = null,
    val fileError: Boolean = false,
    val review: Program? = null,
    /** Workouts decoded from a `stepset.workout`/`stepset.history` document, pending import. */
    val history: List<WorkoutState>? = null,
    /** Set when editing an existing program instead of importing a new one. */
    val editingId: Long? = null,
    /** True when the review started empty: a program written by hand. */
    val creating: Boolean = false,
)

/** Import flow: raw text → decoded program or history → user review and fixes → saved. */
class ImportViewModel(
    initialText: String?,
    editProgramId: Long?,
    private val programs: ProgramRepository,
    private val workouts: WorkoutRepository,
    settings: SettingsRepository,
) : ViewModel() {
    private val _ui = MutableStateFlow(ImportUi(text = initialText.orEmpty(), editingId = editProgramId))
    val ui: StateFlow<ImportUi> = _ui.asStateFlow()

    val unit: StateFlow<WeightUnit> = settings.settings.map { it.unit }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WeightUnit.Kg)

    /** Every exercise name already lifted, most recent first, to fill names in one tap. */
    val knownExercises: StateFlow<List<String>> = workouts.allWorkingSets
        .map { sets -> sets.asReversed().map { it.exerciseName }.distinctBy(::exerciseKey) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        if (editProgramId != null) {
            viewModelScope.launch {
                val stored = programs.get(editProgramId)
                _ui.update {
                    if (stored != null) it.copy(review = stored.program) else it.copy(editingId = null)
                }
            }
        } else if (!initialText.isNullOrBlank()) {
            read()
        }
    }

    fun setText(text: String) = _ui.update { it.copy(text = text, error = null, fileError = false) }

    fun fileFailed() = _ui.update { it.copy(fileError = true) }

    fun read() = _ui.update { state ->
        when (val result = ProgramCodec.decode(state.text)) {
            is DecodeResult.Success -> state.copy(review = result.program, error = null)
            is DecodeResult.Failure -> when (val history = WorkoutImport.decode(state.text)) {
                is HistoryResult.Success -> state.copy(history = history.workouts, error = null)
                is HistoryResult.Failure -> state.copy(error = result.error)
            }
        }
    }

    /** Opens the review on an empty program, to write one by hand with the same editor. */
    fun startBlank(programName: String, sessionName: String) = _ui.update {
        it.copy(review = Program(programName, listOf(SessionPlan(sessionName, emptyList()))), error = null, creating = true)
    }

    fun addSession(name: String) = editReview { it.copy(sessions = it.sessions.withAddedSession(name)) }

    fun backToText() = _ui.update { if (it.editingId != null) it else it.copy(review = null, history = null, creating = false) }

    fun renameProgram(name: String) = editReview { it.copy(name = name) }

    fun renameSession(index: Int, name: String) = editReview { program ->
        program.copy(sessions = program.sessions.mapIndexed { i, s -> if (i == index) s.copy(name = name) else s })
    }

    fun updateExercise(sessionIndex: Int, exerciseIndex: Int, exercise: ExercisePlan?) = editReview { program ->
        program.copy(
            sessions = program.sessions.mapIndexed { i, session ->
                if (i != sessionIndex) {
                    session
                } else {
                    val exercises = session.exercises.toMutableList()
                    if (exercise == null) exercises.removeAt(exerciseIndex) else exercises[exerciseIndex] = exercise
                    session.copy(exercises = exercises)
                }
            },
        )
    }

    fun addExercise(sessionIndex: Int, exercise: ExercisePlan) = editReview { program ->
        program.copy(
            sessions = program.sessions.mapIndexed { i, session ->
                if (i == sessionIndex) session.copy(exercises = session.exercises + exercise) else session
            },
        )
    }

    /** A saved program — other than the one being edited — with the same name as the review. */
    suspend fun nameConflict(): StoredProgram? {
        val name = _ui.value.review?.name?.trim() ?: return null
        val editingId = _ui.value.editingId
        return programs.programs.first()
            .firstOrNull { it.id != editingId && it.program.name.trim().equals(name, ignoreCase = true) }
    }

    /** Saves the reviewed program: replaces `replaceId`, the program being edited, or inserts a new one. */
    fun save(replaceId: Long? = null, onSaved: (Long) -> Unit) {
        val program = _ui.value.review ?: return
        val cleaned = program.copy(
            name = program.name.trim().ifEmpty { "Program" },
            sessions = program.sessions.filter { it.exercises.isNotEmpty() },
        )
        viewModelScope.launch { onSaved(programs.save(cleaned, replaceId ?: _ui.value.editingId)) }
    }

    /** Inserts the decoded workouts into history; [onSaved] gets how many were new. */
    fun saveHistory(onSaved: (Int) -> Unit) {
        val states = _ui.value.history ?: return
        viewModelScope.launch { onSaved(workouts.importHistory(states)) }
    }

    private fun editReview(transform: (Program) -> Program) = _ui.update { state ->
        state.review?.let { state.copy(review = transform(it)) } ?: state
    }
}
