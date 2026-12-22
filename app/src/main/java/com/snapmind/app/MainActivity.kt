package com.snapmind.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.snapmind.app.ui.detail.DetailScreen
import com.snapmind.app.ui.gallery.GalleryScreen
import com.snapmind.app.ui.gallery.GalleryViewModel
import com.snapmind.app.ui.onboarding.OnboardingScreen
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme {
                val navController = rememberNavController()
                val galleryViewModel: GalleryViewModel = hiltViewModel()
                val startRoute = if (galleryViewModel.folderPrefs.isOnboardingCompleted()) {
                    "gallery"
                } else {
                    "onboarding"
                }

                NavHost(navController = navController, startDestination = startRoute) {
                    composable("gallery") {
                        GalleryScreen(
                            viewModel = galleryViewModel,
                            onOpenDetail = { id -> navController.navigate("detail/$id") },
                            onOpenOnboarding = { navController.navigate("onboarding") }
                        )
                    }
                    composable("onboarding") {
                        OnboardingScreen(
                            folderPrefs = galleryViewModel.folderPrefs,
                            onComplete = {
                                galleryViewModel.scanSelectedFolders()
                                if (navController.previousBackStackEntry != null) {
                                    navController.popBackStack()
                                } else {
                                    navController.navigate("gallery") {
                                        popUpTo("onboarding") { inclusive = true }
                                    }
                                }
                            }
                        )
                    }
                    composable(
                        route = "detail/{id}",
                        arguments = listOf(navArgument("id") { type = NavType.LongType })
                    ) { backStackEntry ->
                        val id = backStackEntry.arguments?.getLong("id") ?: 0L
                        DetailScreen(
                            screenshotId = id,
                            viewModel = galleryViewModel,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
