package de.levelup.app.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import de.levelup.app.AppContainer
import de.levelup.app.domain.EditScope
import de.levelup.app.ui.detail.DetailScreen
import de.levelup.app.ui.detail.DetailViewModel
import de.levelup.app.ui.editor.EditorScreen
import de.levelup.app.ui.editor.EditorViewModel
import de.levelup.app.ui.home.HomeScreen
import de.levelup.app.ui.home.HomeViewModel
import de.levelup.app.ui.settings.SettingsScreen
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.LocalDate

private object Routes {
    const val HOME = "home"
    const val DETAIL = "detail/{id}"
    const val EDITOR = "editor?eventId={eventId}&scope={scope}&date={date}"
    const val SETTINGS = "settings"

    fun detail(id: Long) = "detail/$id"
    fun newEvent(date: LocalDate) = "editor?eventId=-1&scope=&date=${date.toEpochDay()}"
    fun edit(id: Long, scope: EditScope?) = "editor?eventId=$id&scope=${scope?.name ?: ""}&date=${Long.MIN_VALUE}"
}

/** Zurück nur, wenn der Bildschirm aktiv ist – verhindert doppeltes Zurückspringen. */
private fun NavHostController.popFrom(entry: NavBackStackEntry) {
    if (entry.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) popBackStack()
}

@Composable
fun LevelUpNavHost(container: AppContainer, pendingEventId: MutableStateFlow<Long?>) {
    val nav = rememberNavController()
    val pending by pendingEventId.collectAsStateWithLifecycle()

    // Antippen einer Benachrichtigung → Termin direkt öffnen
    LaunchedEffect(pending) {
        val id = pending ?: return@LaunchedEffect
        nav.navigate(Routes.detail(id)) {
            popUpTo(Routes.HOME)
            launchSingleTop = true
        }
        pendingEventId.value = null
    }

    NavHost(
        navController = nav,
        startDestination = Routes.HOME,
        enterTransition = { slideInHorizontally(tween(280)) { it / 6 } + fadeIn(tween(280)) },
        exitTransition = { fadeOut(tween(180)) },
        popEnterTransition = { fadeIn(tween(280)) },
        popExitTransition = { slideOutHorizontally(tween(240)) { it / 6 } + fadeOut(tween(240)) },
    ) {
        composable(Routes.HOME) {
            val vm: HomeViewModel = viewModel(factory = viewModelFactory { initializer { HomeViewModel(container.repository) } })
            HomeScreen(
                vm = vm,
                onOpenEvent = { nav.navigate(Routes.detail(it)) { launchSingleTop = true } },
                onCreate = { nav.navigate(Routes.newEvent(it)) { launchSingleTop = true } },
                onSettings = { nav.navigate(Routes.SETTINGS) { launchSingleTop = true } },
            )
        }
        composable(
            Routes.DETAIL,
            arguments = listOf(navArgument("id") { type = NavType.LongType }),
        ) { entry ->
            val id = entry.arguments?.getLong("id") ?: -1L
            val vm: DetailViewModel = viewModel(
                key = "detail-$id",
                factory = viewModelFactory { initializer { DetailViewModel(id, container.repository) } },
            )
            DetailScreen(
                vm = vm,
                onBack = { nav.popFrom(entry) },
                onEdit = { scope -> nav.navigate(Routes.edit(id, scope)) { launchSingleTop = true } },
            )
        }
        composable(
            Routes.EDITOR,
            arguments = listOf(
                navArgument("eventId") { type = NavType.LongType; defaultValue = -1L },
                navArgument("scope") { type = NavType.StringType; defaultValue = "" },
                navArgument("date") { type = NavType.LongType; defaultValue = Long.MIN_VALUE },
            ),
        ) { entry ->
            val vm: EditorViewModel = viewModel(
                factory = viewModelFactory { initializer { EditorViewModel(createSavedStateHandle(), container.repository) } },
            )
            EditorScreen(vm = vm, onClose = { nav.popFrom(entry) })
        }
        composable(Routes.SETTINGS) { entry ->
            SettingsScreen(container = container, onBack = { nav.popFrom(entry) })
        }
    }
}
