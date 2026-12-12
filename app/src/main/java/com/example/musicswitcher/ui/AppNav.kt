package com.example.musicswitcher.ui

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController

@Composable
fun AppNav() {
    val nav = rememberNavController()
    NavHost(nav, startDestination = HomeRoute) {
        composable<HomeRoute> {
            HomeScreen(
                onOpen = { gameId -> nav.navigate(GameRoute(gameId)) },
                onNewGame = { nav.navigate(EditGameRoute()) },
            )
        }
        composable<GameRoute> {
            GameScreen(
                onBack = { nav.popBackStack() },
                onEdit = { gameId -> nav.navigate(EditGameRoute(gameId)) },
            )
        }
        composable<EditGameRoute> {
            GameEditScreen(
                onDone = { nav.popBackStack() },
                // A deleted game's page no longer exists, so go all the way back to the list.
                onDeleted = { nav.popBackStack<HomeRoute>(inclusive = false) },
            )
        }
    }
}
