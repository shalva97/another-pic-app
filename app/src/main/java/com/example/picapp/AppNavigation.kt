package com.example.picapp

import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.picapp.data.TokenRepository
import com.example.picapp.ui.gallery.GalleryScreen
import com.example.picapp.ui.token.TokenScreen
import com.example.picapp.ui.token.TokenViewModel
import com.example.picapp.ui.viewer.ViewerScreen

private object Routes {
    const val TOKEN = "token"
    const val GALLERY = "gallery"
    const val VIEWER = "viewer/{startIndex}"
    fun viewer(startIndex: Int) = "viewer/$startIndex"
}

@Composable
fun AppNavigation(
    tokenRepository: TokenRepository,
    tokenViewModel: TokenViewModel,
    darkMode: Boolean,
    onToggleDarkMode: () -> Unit
) {
    val navController = rememberNavController()
    val startDestination = if (tokenRepository.hasCredentials()) Routes.GALLERY else Routes.TOKEN

    NavHost(navController = navController, startDestination = startDestination) {

        composable(Routes.TOKEN) {
            TokenScreen(
                viewModel = tokenViewModel,
                onTokenSaved = {
                    navController.navigate(Routes.GALLERY) {
                        popUpTo(Routes.TOKEN) { inclusive = true }
                    }
                }
            )
        }

        composable(Routes.GALLERY) {
            GalleryScreen(
                onItemClick = { index ->
                    navController.navigate(Routes.viewer(index))
                },
                onLogout = {
                    tokenRepository.clearCredentials()
                    navController.navigate(Routes.TOKEN) {
                        popUpTo(Routes.GALLERY) { inclusive = true }
                    }
                },
                darkMode = darkMode,
                onToggleDarkMode = onToggleDarkMode
            )
        }

        composable(
            route = Routes.VIEWER,
            arguments = listOf(navArgument("startIndex") { type = NavType.IntType })
        ) { backStackEntry ->
            val startIndex = backStackEntry.arguments?.getInt("startIndex") ?: 0
            ViewerScreen(
                startIndex = startIndex,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
