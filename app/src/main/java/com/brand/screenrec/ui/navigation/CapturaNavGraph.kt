package com.brand.screenrec.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.brand.screenrec.core.permissions.PermissionState
import com.brand.screenrec.settings.AccentPreset
import com.brand.screenrec.settings.FontChoice
import com.brand.screenrec.settings.ThemeConfig
import com.brand.screenrec.settings.ThemeMode
import com.brand.screenrec.ui.screens.editor.EditorScreen
import com.brand.screenrec.ui.screens.export.ExportScreen
import com.brand.screenrec.ui.screens.facecam.FacecamSetupScreen
import com.brand.screenrec.ui.screens.home.HomeScreen
import com.brand.screenrec.ui.screens.library.LibraryScreen
import com.brand.screenrec.ui.screens.onboarding.OnboardingScreen
import com.brand.screenrec.ui.screens.overlay.OverlaySettingsScreen
import com.brand.screenrec.ui.screens.permissions.PermissionsScreen
import com.brand.screenrec.ui.screens.player.PlayerScreen
import com.brand.screenrec.ui.screens.settings.SettingsScreen
import com.brand.screenrec.ui.screens.splash.SplashScreen
import com.brand.screenrec.ui.theme.BrandBottomBar
import com.brand.screenrec.ui.theme.BrandNavigationRail
import com.brand.screenrec.ui.theme.LocalCapturaColors

@Composable
fun CapturaNavGraph(
    themeConfig: ThemeConfig,
    onboardingDone: Boolean?,
    permissionsSetupDone: Boolean?,
    permissionState: PermissionState,
    openOverlaySettingsRequest: Boolean = false,
    onConsumedOpenOverlaySettings: () -> Unit = {},
    onThemeModeSelected: (ThemeMode) -> Unit,
    onAccentPresetSelected: (AccentPreset) -> Unit,
    onFontChoiceSelected: (FontChoice) -> Unit,
    onCompleteOnboarding: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val extended = LocalCapturaColors.current

    LaunchedEffect(openOverlaySettingsRequest, onboardingDone) {
        if (openOverlaySettingsRequest && onboardingDone == true) {
            onConsumedOpenOverlaySettings()
            navController.navigate(OverlaySettingsRoute) {
                launchSingleTop = true
            }
        }
    }

    val showChrome = currentDestination?.let { dest ->
        TopLevelDestination.entries.any { tab ->
            dest.hierarchy.any { it.hasRoute(tab.route::class) }
        }
    } ?: false

    val navigateToTab: (TopLevelDestination) -> Unit = { tab ->
        navController.navigate(tab.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(extended.background)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 600.dp

            Scaffold(
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                containerColor = Color.Transparent,
                bottomBar = {
                    if (showChrome && !useNavRail) {
                        BrandBottomBar(
                            destinations = TopLevelDestination.entries,
                            currentDestination = currentDestination,
                            onSelectDestination = navigateToTab
                        )
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (showChrome && useNavRail) {
                        BrandNavigationRail(
                            destinations = TopLevelDestination.entries,
                            currentDestination = currentDestination,
                            onSelectDestination = navigateToTab
                        )
                    }

                    NavHost(
                        navController = navController,
                        startDestination = SplashRoute,
                        enterTransition = { fadeIn(tween(220)) },
                        exitTransition = { fadeOut(tween(180)) },
                        popEnterTransition = { EnterTransition.None + fadeIn(tween(200)) },
                        popExitTransition = { ExitTransition.None + fadeOut(tween(180)) },
                        modifier = Modifier.weight(1f)
                    ) {
                        composable<SplashRoute> {
                            SplashScreen(
                                onboardingDone = onboardingDone,
                                permissionsSetupDone = permissionsSetupDone,
                                allRequiredPermissionsGranted = permissionState.allRequiredGranted,
                                onNavigateToOnboarding = {
                                    navController.navigate(OnboardingRoute) {
                                        popUpTo<SplashRoute> { inclusive = true }
                                        launchSingleTop = true
                                    }
                                },
                                onNavigateToPermissions = {
                                    navController.navigate(PermissionsRoute(fromSettings = false)) {
                                        popUpTo<SplashRoute> { inclusive = true }
                                        launchSingleTop = true
                                    }
                                },
                                onNavigateToHome = {
                                    navController.navigate(HomeRoute) {
                                        popUpTo<SplashRoute> { inclusive = true }
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }

                        composable<OnboardingRoute> {
                            OnboardingScreen(
                                onFinishOnboarding = {
                                    onCompleteOnboarding()
                                    val target: Any = if (permissionState.allRequiredGranted && permissionsSetupDone == true) {
                                        HomeRoute
                                    } else {
                                        PermissionsRoute(fromSettings = false)
                                    }
                                    navController.navigate(target) {
                                        popUpTo<OnboardingRoute> { inclusive = true }
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }

                        composable<PermissionsRoute> { entry ->
                            val args = entry.toRoute<PermissionsRoute>()
                            PermissionsScreen(
                                fromSettings = args.fromSettings,
                                onFinishPermissions = {
                                    navController.navigate(HomeRoute) {
                                        popUpTo<PermissionsRoute> { inclusive = true }
                                        launchSingleTop = true
                                    }
                                },
                                onNavigateBack = {
                                    navController.popBackStack()
                                }
                            )
                        }

                        composable<HomeRoute> {
                            HomeScreen(
                                allRequiredPermissionsGranted = permissionState.allRequiredGranted,
                                onOpenPermissions = {
                                    navController.navigate(PermissionsRoute(fromSettings = true))
                                },
                                onOpenOverlaySettings = {
                                    navController.navigate(OverlaySettingsRoute)
                                },
                                onOpenFacecamSetup = {
                                    navController.navigate(FacecamSetupRoute)
                                },
                                onOpenPlayer = { recordingId ->
                                    navController.navigate(PlayerRoute(recordingId))
                                },
                                onOpenEditor = { recordingId ->
                                    navController.navigate(EditorRoute(recordingId))
                                }
                            )
                        }

                        composable<LibraryRoute> {
                            LibraryScreen(
                                onOpenPlayer = { recordingId ->
                                    navController.navigate(PlayerRoute(recordingId))
                                },
                                onOpenTrimmer = { recordingId ->
                                    navController.navigate(EditorRoute(recordingId))
                                }
                            )
                        }

                        composable<SettingsRoute> {
                            SettingsScreen(
                                onOpenPermissions = {
                                    navController.navigate(PermissionsRoute(fromSettings = true))
                                },
                                onOpenOverlaySettings = {
                                    navController.navigate(OverlaySettingsRoute)
                                },
                                onOpenFacecamSetup = {
                                    navController.navigate(FacecamSetupRoute)
                                }
                            )
                        }

                        composable<OverlaySettingsRoute> {
                            OverlaySettingsScreen(
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }

                        composable<FacecamSetupRoute> {
                            FacecamSetupScreen(
                                onNavigateBack = { navController.popBackStack() },
                                onOpenOverlaySettings = {
                                    navController.navigate(OverlaySettingsRoute)
                                }
                            )
                        }

                        composable<PlayerRoute> {
                            PlayerScreen(
                                onNavigateBack = { navController.popBackStack() },
                                onOpenTrimmer = { recordingId ->
                                    navController.navigate(EditorRoute(recordingId))
                                }
                            )
                        }

                        composable<EditorRoute> {
                            EditorScreen(
                                onNavigateBack = { navController.popBackStack() },
                                onOpenExport = { id ->
                                    navController.navigate(ExportRoute(id))
                                }
                            )
                        }

                        composable<ExportRoute> {
                            ExportScreen(
                                onNavigateBack = { navController.popBackStack() },
                                onOpenClipInPlayer = { recordingId ->
                                    navController.navigate(PlayerRoute(recordingId)) {
                                        popUpTo<EditorRoute> { inclusive = true }
                                    }
                                }
                            )
                        }

                        composable<TrimRoute> {
                            EditorScreen(
                                onNavigateBack = { navController.popBackStack() },
                                onOpenExport = { id ->
                                    navController.navigate(ExportRoute(id))
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
