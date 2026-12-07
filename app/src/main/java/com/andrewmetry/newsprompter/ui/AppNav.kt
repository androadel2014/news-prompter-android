package com.andrewmetry.newsprompter.ui

import android.net.Uri
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.andrewmetry.newsprompter.AppGraph
import com.andrewmetry.newsprompter.ui.editor.ScriptEditorScreen
import com.andrewmetry.newsprompter.ui.home.HomeScreen
import com.andrewmetry.newsprompter.ui.home.HomeTab
import com.andrewmetry.newsprompter.ui.onboarding.OnboardingScreen
import com.andrewmetry.newsprompter.ui.prompter.PrompterScreen
import com.andrewmetry.newsprompter.ui.settings.SettingsScreen
import com.andrewmetry.newsprompter.ui.theme.NP
import kotlinx.coroutines.flow.MutableStateFlow

object Routes {
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val SETTINGS = "settings"
    const val EDITOR = "editor?id={id}"
    const val PROMPTER = "prompter/{kind}/{id}"
    const val KIND_SCRIPT = "script"
    const val KIND_ASSIGNMENT = "assignment"

    fun editor(id: String?) = if (id == null) "editor" else "editor?id=${Uri.encode(id)}"
    fun prompter(kind: String, id: String) = "prompter/$kind/${Uri.encode(id)}"
}

@Composable
fun AppNav(pendingAssignment: MutableStateFlow<String?>) {
    val nav = rememberNavController()
    val start = remember { if (AppGraph.settings.onboardingDone) Routes.HOME else Routes.ONBOARDING }
    var tab by rememberSaveable { mutableIntStateOf(HomeTab.SCRIPTS.ordinal) }
    val pending by pendingAssignment.collectAsState()

    // A tapped assignment notification opens the prompter directly on that script.
    LaunchedEffect(pending) {
        val id = pending ?: return@LaunchedEffect
        pendingAssignment.value = null
        if (!AppGraph.settings.onboardingDone) {
            AppGraph.settings.onboardingDone = true
            nav.navigate(Routes.HOME) { popUpTo(Routes.ONBOARDING) { inclusive = true } }
        }
        tab = HomeTab.ASSIGNMENTS.ordinal
        nav.navigate(Routes.prompter(Routes.KIND_ASSIGNMENT, id)) { launchSingleTop = true }
    }

    NavHost(
        navController = nav,
        startDestination = start,
        modifier = Modifier
            .fillMaxSize()
            .background(NP.Background),
        enterTransition = { fadeIn(tween(220)) + slideInHorizontally(tween(260)) { it / 10 } },
        exitTransition = { fadeOut(tween(160)) },
        popEnterTransition = { fadeIn(tween(220)) },
        popExitTransition = { fadeOut(tween(160)) + slideOutHorizontally(tween(220)) { it / 10 } },
    ) {
        composable(Routes.ONBOARDING) {
            OnboardingScreen(onFinished = {
                AppGraph.settings.onboardingDone = true
                nav.navigate(Routes.HOME) { popUpTo(Routes.ONBOARDING) { inclusive = true } }
            })
        }
        composable(Routes.HOME) {
            HomeScreen(
                selectedTab = HomeTab.entries[tab],
                onSelectTab = { tab = it.ordinal },
                onNewScript = { nav.navigate(Routes.editor(null)) },
                onEditScript = { id -> nav.navigate(Routes.editor(id)) },
                onPromptScript = { id -> nav.navigate(Routes.prompter(Routes.KIND_SCRIPT, id)) },
                onFilmAssignment = { id -> nav.navigate(Routes.prompter(Routes.KIND_ASSIGNMENT, id)) },
                onOpenSettings = { nav.navigate(Routes.SETTINGS) },
            )
        }
        composable(
            Routes.EDITOR,
            arguments = listOf(navArgument("id") {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            }),
        ) { entry ->
            ScriptEditorScreen(
                scriptId = entry.arguments?.getString("id"),
                onClose = { nav.popBackStack() },
                onSavedAndPrompt = { id ->
                    nav.popBackStack()
                    nav.navigate(Routes.prompter(Routes.KIND_SCRIPT, id))
                },
            )
        }
        composable(
            Routes.PROMPTER,
            arguments = listOf(
                navArgument("kind") { type = NavType.StringType },
                navArgument("id") { type = NavType.StringType },
            ),
        ) { entry ->
            PrompterScreen(
                kind = entry.arguments?.getString("kind") ?: Routes.KIND_SCRIPT,
                id = entry.arguments?.getString("id").orEmpty(),
                onBack = { nav.popBackStack() },
                onOpenRecordings = {
                    tab = HomeTab.RECORDINGS.ordinal
                    nav.backToHome()
                },
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                onBack = { nav.popBackStack() },
                onReplayIntro = {
                    AppGraph.settings.onboardingDone = false
                    nav.navigate(Routes.ONBOARDING) { popUpTo(Routes.HOME) { inclusive = true } }
                },
            )
        }
    }
}

private fun NavHostController.backToHome() {
    if (!popBackStack(Routes.HOME, inclusive = false)) {
        navigate(Routes.HOME) { launchSingleTop = true }
    }
}
