package com.example.ui.navigation

import android.app.Application
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.AppContainer
import com.example.domain.model.VideoSource
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.SavedWordsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.BlurredIconSwap
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.ShimakuMotion
import com.example.ui.viewmodel.HomeViewModel
import com.example.ui.viewmodel.PlayerViewModel
import com.example.ui.viewmodel.SavedWordsViewModel
import com.example.ui.viewmodel.SettingsViewModel
import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

@Serializable
data class PlayerYouTubeRoute(
    val videoId: String,
    val originalUrl: String,
    val title: String
)

@Serializable
data class PlayerLocalRoute(
    val videoId: String,
    val videoUri: String,
    val subtitleUri: String?,
    val title: String
)

@Serializable
data class PlayerSampleRoute(
    val sampleId: String,
    val title: String
)

@Serializable
data object SavedWordsRoute

@Serializable
data object SettingsRoute

private data class TopLevelDestination(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
    val isSelected: (androidx.navigation.NavDestination?) -> Boolean,
    val route: Any
)

@Composable
fun ShimakuNavHost(
    container: AppContainer,
    sharedText: String?,
    onSharedTextConsumed: () -> Unit
) {
    val navController = rememberNavController()
    val appContext = LocalContext.current.applicationContext as Application
    val reduceMotion = LocalReduceMotion.current
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val previousDestination = navController.previousBackStackEntry?.destination

    val isPlayerRoute = currentDestination?.let {
        it.hasRoute<PlayerYouTubeRoute>() ||
            it.hasRoute<PlayerLocalRoute>() ||
            it.hasRoute<PlayerSampleRoute>()
    } == true

    val cameFromPlayer = previousDestination?.let {
        it.hasRoute<PlayerYouTubeRoute>() ||
            it.hasRoute<PlayerLocalRoute>() ||
            it.hasRoute<PlayerSampleRoute>()
    } == true

    val showTopLevelNav = !isPlayerRoute

    val destinations = listOf(
        TopLevelDestination(
            label = "Home",
            selectedIcon = Icons.Rounded.Home,
            unselectedIcon = Icons.Outlined.Home,
            testTag = "nav_home_tab",
            isSelected = { dest -> dest?.hasRoute<HomeRoute>() == true },
            route = HomeRoute
        ),
        TopLevelDestination(
            label = "Saved",
            selectedIcon = Icons.Rounded.Bookmarks,
            unselectedIcon = Icons.Outlined.Bookmarks,
            testTag = "nav_saved_tab",
            isSelected = { dest -> dest?.hasRoute<SavedWordsRoute>() == true },
            route = SavedWordsRoute
        ),
        TopLevelDestination(
            label = "Settings",
            selectedIcon = Icons.Rounded.Settings,
            unselectedIcon = Icons.Outlined.Settings,
            testTag = "nav_settings_tab",
            isSelected = { dest -> dest?.hasRoute<SettingsRoute>() == true },
            route = SettingsRoute
        )
    )

    val navigateTopLevel: (Any) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(sharedText) {
        val text = sharedText?.trim() ?: return@LaunchedEffect
        val videoId = container.captionExtractor.extractYouTubeVideoId(text)
        if (videoId != null) {
            navController.navigate(
                PlayerYouTubeRoute(
                    videoId = videoId,
                    originalUrl = "https://www.youtube.com/watch?v=$videoId",
                    title = "YouTube Video"
                )
            )
        }
        onSharedTextConsumed()
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        val navHostContent: @Composable (Modifier) -> Unit = { hostModifier ->
            NavHost(
                navController = navController,
                startDestination = HomeRoute,
                modifier = hostModifier,
                enterTransition = {
                    if (reduceMotion) {
                        fadeIn(tween(1))
                    } else {
                        fadeIn(ShimakuMotion.enterTween()) + scaleIn(
                            initialScale = 0.985f,
                            animationSpec = ShimakuMotion.enterTween()
                        )
                    }
                },
                exitTransition = {
                    if (reduceMotion) fadeOut(tween(1)) else fadeOut(ShimakuMotion.exitTween())
                },
                popEnterTransition = {
                    if (reduceMotion) fadeIn(tween(1)) else fadeIn(ShimakuMotion.enterTween())
                },
                popExitTransition = {
                    if (reduceMotion) {
                        fadeOut(tween(1))
                    } else {
                        fadeOut(ShimakuMotion.exitTween()) + scaleOut(
                            targetScale = 0.985f,
                            animationSpec = ShimakuMotion.exitTween()
                        )
                    }
                }
            ) {
                composable<HomeRoute> {
                    val homeVm: HomeViewModel = viewModel(
                        factory = HomeViewModel.Factory(
                            container.captionExtractor,
                            container.vocabularyRepository,
                            container.dictionaryRepository
                        )
                    )
                    HomeScreen(
                        viewModel = homeVm,
                        onOpenVideo = { source ->
                            when (source) {
                                is VideoSource.YouTube -> navController.navigate(
                                    PlayerYouTubeRoute(
                                        videoId = source.videoId,
                                        originalUrl = source.originalUrl,
                                        title = source.title
                                    )
                                )
                                is VideoSource.Local -> navController.navigate(
                                    PlayerLocalRoute(
                                        videoId = source.videoId,
                                        videoUri = source.videoUri,
                                        subtitleUri = source.subtitleUri,
                                        title = source.title
                                    )
                                )
                                is VideoSource.Sample -> navController.navigate(
                                    PlayerSampleRoute(
                                        sampleId = source.sampleId,
                                        title = source.title
                                    )
                                )
                            }
                        }
                    )
                }

                composable<PlayerYouTubeRoute> { backStackEntry ->
                    val route = backStackEntry.toRoute<PlayerYouTubeRoute>()
                    val playerVm: PlayerViewModel = viewModel(
                        factory = PlayerViewModel.Factory(
                            appContext,
                            container.captionExtractor,
                            container.languageDetector,
                            container.transcriptTokenizer,
                            container.translationManager,
                            container.dictionaryRepository,
                            container.vocabularyRepository,
                            container.preferencesRepository,
                            container.voskTranscriber,
                            container.ttsAudioPrepManager
                        )
                    )
                    PlayerScreen(
                        source = VideoSource.YouTube(
                            videoId = route.videoId,
                            originalUrl = route.originalUrl,
                            title = route.title
                        ),
                        viewModel = playerVm,
                        onNavigateBack = { navController.popBackStack() },
                        onOpenSavedWords = { navController.navigate(SavedWordsRoute) }
                    )
                }

                composable<PlayerLocalRoute> { backStackEntry ->
                    val route = backStackEntry.toRoute<PlayerLocalRoute>()
                    val playerVm: PlayerViewModel = viewModel(
                        factory = PlayerViewModel.Factory(
                            appContext,
                            container.captionExtractor,
                            container.languageDetector,
                            container.transcriptTokenizer,
                            container.translationManager,
                            container.dictionaryRepository,
                            container.vocabularyRepository,
                            container.preferencesRepository,
                            container.voskTranscriber,
                            container.ttsAudioPrepManager
                        )
                    )
                    PlayerScreen(
                        source = VideoSource.Local(
                            videoId = route.videoId,
                            videoUri = route.videoUri,
                            subtitleUri = route.subtitleUri,
                            title = route.title
                        ),
                        viewModel = playerVm,
                        onNavigateBack = { navController.popBackStack() },
                        onOpenSavedWords = { navController.navigate(SavedWordsRoute) }
                    )
                }

                composable<PlayerSampleRoute> { backStackEntry ->
                    val route = backStackEntry.toRoute<PlayerSampleRoute>()
                    val playerVm: PlayerViewModel = viewModel(
                        factory = PlayerViewModel.Factory(
                            appContext,
                            container.captionExtractor,
                            container.languageDetector,
                            container.transcriptTokenizer,
                            container.translationManager,
                            container.dictionaryRepository,
                            container.vocabularyRepository,
                            container.preferencesRepository,
                            container.voskTranscriber,
                            container.ttsAudioPrepManager
                        )
                    )
                    PlayerScreen(
                        source = VideoSource.Sample(
                            sampleId = route.sampleId,
                            title = route.title
                        ),
                        viewModel = playerVm,
                        onNavigateBack = { navController.popBackStack() },
                        onOpenSavedWords = { navController.navigate(SavedWordsRoute) }
                    )
                }

                composable<SavedWordsRoute> {
                    val savedVm: SavedWordsViewModel = viewModel(
                        factory = SavedWordsViewModel.Factory(
                            appContext,
                            container.vocabularyRepository
                        )
                    )
                    SavedWordsScreen(
                        viewModel = savedVm,
                        showBackButton = cameFromPlayer,
                        onNavigateBack = { navController.popBackStack() }
                    )
                }

                composable<SettingsRoute> {
                    val settingsVm: SettingsViewModel = viewModel(
                        factory = SettingsViewModel.Factory(
                            container.preferencesRepository,
                            container.translationManager,
                            container.dictionaryRepository,
                            container.voskTranscriber
                        )
                    )
                    SettingsScreen(
                        viewModel = settingsVm,
                        showBackButton = false,
                        onNavigateBack = { navController.popBackStack() }
                    )
                }
            }
        }

        if (useNavRail) {
            Row(modifier = Modifier.fillMaxSize()) {
                if (showTopLevelNav) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        destinations.forEach { dest ->
                            val selected = dest.isSelected(currentDestination)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    BlurredIconSwap(targetState = selected) { active ->
                                        Icon(
                                            imageVector = if (active) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    }
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
                val contentModifier = if (showTopLevelNav) {
                    Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .navigationBarsPadding()
                } else {
                    Modifier.fillMaxSize()
                }
                navHostContent(contentModifier)
            }
        } else {
            Scaffold(
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    if (showTopLevelNav) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            destinations.forEach { dest ->
                                val selected = dest.isSelected(currentDestination)
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTopLevel(dest.route) },
                                    icon = {
                                        BlurredIconSwap(targetState = selected) { active ->
                                            Icon(
                                                imageVector = if (active) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = dest.label
                                            )
                                        }
                                    },
                                    label = { Text(dest.label) },
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                    }
                }
            ) { shellPadding ->
                navHostContent(
                    Modifier
                        .fillMaxSize()
                        .padding(shellPadding)
                )
            }
        }
    }
}
