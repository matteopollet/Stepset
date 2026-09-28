package io.github.matteopollet.stepset.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.matteopollet.stepset.AppContainer
import io.github.matteopollet.stepset.StepsetApplication

@Composable
fun appContainer(): AppContainer = (LocalContext.current.applicationContext as StepsetApplication).container

/** Creates a screen ViewModel from the app container, scoped to the current navigation entry. */
@Composable
inline fun <reified VM : ViewModel> stepsetViewModel(key: String? = null, crossinline create: (AppContainer) -> VM): VM {
    val container = appContainer()
    return viewModel(key = key) { create(container) }
}
