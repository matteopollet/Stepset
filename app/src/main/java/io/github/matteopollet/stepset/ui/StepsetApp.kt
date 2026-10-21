package io.github.matteopollet.stepset.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.navigation.NavBackStackEntry
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.QueryStats
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import io.github.matteopollet.stepset.R
import io.github.matteopollet.stepset.data.ActiveWorkout
import io.github.matteopollet.stepset.ui.common.appContainer
import io.github.matteopollet.stepset.ui.common.formatClock
import io.github.matteopollet.stepset.ui.common.rememberNow
import io.github.matteopollet.stepset.ui.history.HistoryScreen
import io.github.matteopollet.stepset.ui.history.WorkoutDetailScreen
import io.github.matteopollet.stepset.ui.importer.ImportScreen
import io.github.matteopollet.stepset.ui.programs.ProgramDetailScreen
import io.github.matteopollet.stepset.ui.programs.ProgramsScreen
import io.github.matteopollet.stepset.ui.session.SessionScreen
import io.github.matteopollet.stepset.ui.settings.SettingsScreen
import io.github.matteopollet.stepset.ui.stats.StatsScreen
import kotlinx.serialization.Serializable

@Serializable data object ProgramsRoute
@Serializable data object HistoryRoute
@Serializable data object StatsRoute
@Serializable data object SettingsRoute
@Serializable data class ProgramDetailRoute(val programId: Long)
@Serializable data class ImportRoute(val sharedText: String? = null, val editProgramId: Long? = null)
@Serializable data object SessionRoute
@Serializable data class WorkoutDetailRoute(val workoutId: Long)

private data class TopLevel(val route: Any, val label: Int, val icon: ImageVector, val selectedIcon: ImageVector)

private val topLevels = listOf(
    TopLevel(ProgramsRoute, R.string.nav_programs, Icons.Outlined.FitnessCenter, Icons.Rounded.FitnessCenter),
    TopLevel(StatsRoute, R.string.nav_stats, Icons.Outlined.QueryStats, Icons.Rounded.QueryStats),
    TopLevel(HistoryRoute, R.string.nav_history, Icons.Outlined.History, Icons.Rounded.History),
    TopLevel(SettingsRoute, R.string.nav_settings, Icons.Outlined.Settings, Icons.Rounded.Settings),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun StepsetApp(sharedText: String?, onSharedTextConsumed: () -> Unit) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val destination = backStack?.destination
    val isTopLevel = topLevels.any { top -> destination?.hasRoute(top.route::class) == true }
    val active by appContainer().activeWorkout.active.collectAsStateWithLifecycle()

    LaunchedEffect(sharedText) {
        if (sharedText != null) {
            navController.navigate(ImportRoute(sharedText))
            onSharedTextConsumed()
        }
    }

    fun openSession() = navController.navigate(SessionRoute) { launchSingleTop = true }

    Scaffold(
        bottomBar = {
            // The bar slides away with the shared-axis transition instead of vanishing, so the
            // content resizes in step with the screen change rather than jumping before it.
            AnimatedVisibility(
                visible = destination == null || isTopLevel,
                enter = slideInVertically(tween(SHARED_AXIS_MS, easing = FastOutSlowInEasing)) { it },
                exit = slideOutVertically(tween(SHARED_AXIS_MS, easing = FastOutSlowInEasing)) { it },
            ) {
                Column {
                    AnimatedVisibility(active != null, enter = expandVertically(), exit = shrinkVertically()) {
                        active?.let { ResumeBanner(it, onResume = ::openSession) }
                    }
                    ShortNavigationBar {
                        topLevels.forEach { top ->
                            val selected = destination?.hasRoute(top.route::class) == true
                            ShortNavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(top.route) {
                                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(if (selected) top.selectedIcon else top.icon, contentDescription = null) },
                                label = { Text(stringResource(top.label)) },
                            )
                        }
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = ProgramsRoute,
            modifier = Modifier.padding(bottom = padding.calculateBottomPadding()),
            // Material motion: tabs are siblings and fade through; going deeper slides along the
            // shared X axis, and back reverses it. Short, so the task never waits on the transition.
            enterTransition = {
                if (initialState.isTopLevel() && targetState.isTopLevel()) fadeThroughIn() else sharedAxisIn(forward = true)
            },
            exitTransition = {
                if (initialState.isTopLevel() && targetState.isTopLevel()) fadeThroughOut() else sharedAxisOut(forward = true)
            },
            // Returning to Programs from another tab pops the back stack, yet it is still a tab switch.
            popEnterTransition = {
                if (initialState.isTopLevel() && targetState.isTopLevel()) fadeThroughIn() else sharedAxisIn(forward = false)
            },
            popExitTransition = {
                if (initialState.isTopLevel() && targetState.isTopLevel()) fadeThroughOut() else sharedAxisOut(forward = false)
            },
            // The back gesture previews that same return while it follows the finger (the library
            // default shrinks the page to the centre). Linear fades keep the preview gradual.
            predictivePopEnterTransition = {
                if (initialState.isTopLevel() && targetState.isTopLevel()) fadeIn(tween(SHARED_AXIS_MS)) else predictiveBackIn()
            },
            predictivePopExitTransition = {
                if (initialState.isTopLevel() && targetState.isTopLevel()) fadeOut(tween(SHARED_AXIS_MS)) else predictiveBackOut()
            },
        ) {
            composable<ProgramsRoute> {
                ProgramsScreen(
                    onOpenProgram = { navController.navigate(ProgramDetailRoute(it)) },
                    onImport = { navController.navigate(ImportRoute()) },
                    onStarted = ::openSession,
                )
            }
            composable<HistoryRoute> {
                HistoryScreen(onOpenWorkout = { navController.navigate(WorkoutDetailRoute(it)) })
            }
            composable<StatsRoute> { StatsScreen() }
            composable<SettingsRoute> { SettingsScreen() }
            composable<ProgramDetailRoute> { entry ->
                val programId = entry.toRoute<ProgramDetailRoute>().programId
                ProgramDetailScreen(
                    programId = programId,
                    onBack = navController::popBackStack,
                    onStarted = ::openSession,
                    onEdit = { navController.navigate(ImportRoute(editProgramId = programId)) },
                )
            }
            composable<ImportRoute> { entry ->
                val route = entry.toRoute<ImportRoute>()
                ImportScreen(
                    initialText = route.sharedText,
                    editProgramId = route.editProgramId,
                    onBack = navController::popBackStack,
                    onSaved = { id ->
                        navController.navigate(ProgramDetailRoute(id)) { popUpTo(ProgramsRoute) }
                    },
                )
            }
            composable<SessionRoute> {
                SessionScreen(
                    onBack = navController::popBackStack,
                    onFinished = { workoutId ->
                        navController.popBackStack(SessionRoute, inclusive = true)
                        workoutId?.let { navController.navigate(WorkoutDetailRoute(it)) }
                    },
                )
            }
            composable<WorkoutDetailRoute> { entry ->
                WorkoutDetailScreen(
                    workoutId = entry.toRoute<WorkoutDetailRoute>().workoutId,
                    onBack = navController::popBackStack,
                )
            }
        }
    }
}

@Composable
private fun ResumeBanner(active: ActiveWorkout, onResume: () -> Unit) {
    val now by rememberNow()
    val rest = active.state.rest
    val status = if (rest != null) {
        val remaining = (rest.endsAtMs - now) / 1000
        (if (remaining < 0) "+" else "") + formatClock(remaining)
    } else {
        formatClock((now - active.state.startedAtMs) / 1000)
    }
    Surface(
        onClick = onResume,
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(start = 24.dp, end = 16.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.workout_in_progress, active.state.sessionName),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(status, style = MaterialTheme.typography.bodyMedium)
            }
            Button(onClick = onResume) { Text(stringResource(R.string.action_resume)) }
        }
    }
}

private fun NavBackStackEntry.isTopLevel() = topLevels.any { destination.hasRoute(it.route::class) }

private const val FADE_THROUGH_OUT_MS = 90
private const val FADE_THROUGH_IN_MS = 210
private const val SHARED_AXIS_MS = 300
private const val SHARED_AXIS_SHIFT = 10 // a tenth of the width: a nudge that shows direction, not a slide-over

private fun fadeThroughIn(): EnterTransition =
    fadeIn(tween(FADE_THROUGH_IN_MS, delayMillis = FADE_THROUGH_OUT_MS, easing = LinearOutSlowInEasing))

private fun fadeThroughOut(): ExitTransition = fadeOut(tween(FADE_THROUGH_OUT_MS, easing = FastOutLinearInEasing))

private fun sharedAxisIn(forward: Boolean): EnterTransition =
    slideInHorizontally(tween(SHARED_AXIS_MS, easing = FastOutSlowInEasing)) { width -> (if (forward) width else -width) / SHARED_AXIS_SHIFT } +
        fadeIn(tween(FADE_THROUGH_IN_MS, delayMillis = FADE_THROUGH_OUT_MS, easing = LinearOutSlowInEasing))

private fun sharedAxisOut(forward: Boolean): ExitTransition =
    slideOutHorizontally(tween(SHARED_AXIS_MS, easing = FastOutSlowInEasing)) { width -> (if (forward) -width else width) / SHARED_AXIS_SHIFT } +
        fadeOut(tween(FADE_THROUGH_OUT_MS, easing = FastOutLinearInEasing))

private fun predictiveBackIn(): EnterTransition =
    slideInHorizontally(tween(SHARED_AXIS_MS, easing = LinearEasing)) { -it / SHARED_AXIS_SHIFT } + fadeIn(tween(SHARED_AXIS_MS, easing = LinearEasing))

private fun predictiveBackOut(): ExitTransition =
    slideOutHorizontally(tween(SHARED_AXIS_MS, easing = LinearEasing)) { it / SHARED_AXIS_SHIFT } + fadeOut(tween(SHARED_AXIS_MS, easing = LinearEasing))
