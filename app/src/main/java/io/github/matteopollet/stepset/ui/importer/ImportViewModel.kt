package io.github.matteopollet.stepset.ui.importer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.matteopollet.stepset.data.ProgramRepository
import io.github.matteopollet.stepset.data.SettingsRepository
import io.github.matteopollet.stepset.domain.ExercisePlan
import io.github.matteopollet.stepset.domain.Program
import io.github.matteopollet.stepset.domain.WeightUnit
import io.github.matteopollet.stepset.format.DecodeError
import io.github.matteopollet.stepset.format.DecodeResult
import io.github.matteopollet.stepset.format.ProgramCodec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ImportUi(
    val text: String = "",
    val error: DecodeError? = null,
    val fileError: Boolean = false,
    val review: Program? = null,
)

/** Import flow: raw text → decoded program → user review and fixes → saved program. */
class ImportViewModel(
    initialText: String?,
    private val programs: ProgramRepository,
    settings: SettingsRepository,
) : ViewModel() {
    private val _ui = MutableStateFlow(ImportUi(text = initialText.orEmpty()))
    val ui: StateFlow<ImportUi> = _ui.asStateFlow()

    val unit: StateFlow<WeightUnit> = settings.settings.map { it.unit }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WeightUnit.Kg)

    init {
        if (!initialText.isNullOrBlank()) read()
    }

    fun setText(text: String) = _ui.update { it.copy(text = text, error = null, fileError = false) }

    fun fileFailed() = _ui.update { it.copy(fileError = true) }

    fun read() = _ui.update { state ->
        when (val result = ProgramCodec.decode(state.text)) {
            is DecodeResult.Success -> state.copy(review = result.program, error = null)
            is DecodeResult.Failure -> state.copy(error = result.error)
        }
    }

    fun backToText() = _ui.update { it.copy(review = null) }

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

    fun save(onSaved: (Long) -> Unit) {
        val program = _ui.value.review ?: return
        val cleaned = program.copy(
            name = program.name.trim().ifEmpty { "Program" },
            sessions = program.sessions.filter { it.exercises.isNotEmpty() },
        )
        viewModelScope.launch { onSaved(programs.save(cleaned)) }
    }

    private fun editReview(transform: (Program) -> Program) = _ui.update { state ->
        state.review?.let { state.copy(review = transform(it)) } ?: state
    }
}
