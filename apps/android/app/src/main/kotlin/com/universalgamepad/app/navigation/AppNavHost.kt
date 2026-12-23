package com.universalgamepad.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.navigation.compose.currentBackStackEntryAsState
import com.universalgamepad.app.ui.common.ImmersiveLandscape
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.universalgamepad.app.UniversalGamepadApp
import com.universalgamepad.app.ui.connect.ConnectScreen
import com.universalgamepad.app.ui.connect.ConnectViewModel
import com.universalgamepad.app.ui.controller.ControllerScreen
import com.universalgamepad.app.ui.controller.ControllerViewModel
import com.universalgamepad.app.ui.editor.LayoutEditorScreen
import com.universalgamepad.app.ui.editor.LayoutEditorViewModel
import com.universalgamepad.app.ui.games.GamesScreen
import com.universalgamepad.app.ui.games.GamesViewModel
import com.universalgamepad.app.ui.settings.SettingsScreen
import com.universalgamepad.app.ui.settings.SettingsViewModel
import com.universalgamepad.app.ui.update.UpdateDialog
import com.universalgamepad.app.ui.update.UpdateViewModel

object Routes {
    const val CONNECT = "connect"
    const val GAMES = "games"
    const val CONTROLLER = "controller"
    const val EDITOR = "editor"
    const val SETTINGS = "settings"
}

@Composable
fun AppNavHost(app: UniversalGamepadApp, navController: NavHostController = rememberNavController()) {
    // Outside the NavHost so it is scoped to the Activity and shared by all screens.
    val updateViewModel: UpdateViewModel = viewModel(factory = UpdateViewModel.factory(app))
    UpdateDialog(updateViewModel)

    // Owned here, not by the screens: during a screen transition both are on
    // screen at once, and the leaving one would undo the new one's orientation.
    val backStackEntry by navController.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route
    ImmersiveLandscape(enabled = route == Routes.CONTROLLER || route == Routes.EDITOR)

    NavHost(navController = navController, startDestination = Routes.CONNECT) {
        composable(Routes.CONNECT) {
            val vm: ConnectViewModel = viewModel(factory = ConnectViewModel.factory(app))
            ConnectScreen(
                viewModel = vm,
                onConnected = { navController.navigate(Routes.GAMES) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
            )
        }
        composable(Routes.GAMES) {
            val vm: GamesViewModel = viewModel(factory = GamesViewModel.factory(app))
            GamesScreen(
                viewModel = vm,
                onProfileChosen = { navController.navigate(Routes.CONTROLLER) },
                onControlPc = { navController.navigate(Routes.CONTROLLER) },
                onOpenEditor = { navController.navigate(Routes.EDITOR) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
            )
        }
        composable(Routes.CONTROLLER) {
            val vm: ControllerViewModel = viewModel(factory = ControllerViewModel.factory(app))
            ControllerScreen(
                viewModel = vm,
                onOpenEditor = { navController.navigate(Routes.EDITOR) },
                onBackToGames = { navController.popBackStack(Routes.GAMES, inclusive = false) },
            )
        }
        composable(Routes.EDITOR) {
            val vm: LayoutEditorViewModel = viewModel(factory = LayoutEditorViewModel.factory(app))
            LayoutEditorScreen(
                viewModel = vm,
                onDone = { navController.popBackStack() },
            )
        }
        composable(Routes.SETTINGS) {
            val vm: SettingsViewModel = viewModel(factory = SettingsViewModel.factory(app))
            SettingsScreen(
                viewModel = vm,
                onCheckForUpdate = { updateViewModel.check(userInitiated = true) },
                onBack = { navController.popBackStack() },
            )
        }
    }
}
