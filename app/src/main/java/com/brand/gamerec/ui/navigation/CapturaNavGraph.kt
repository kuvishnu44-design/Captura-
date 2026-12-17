package com.brand.gamerec.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.brand.gamerec.core.permissions.PermissionState
import com.brand.gamerec.settings.AccentPreset
import com.brand.gamerec.settings.FontChoice
import com.brand.gamerec.settings.ThemeConfig
import com.brand.gamerec.settings.ThemeMode
import com.brand.gamerec.ui.screens.home.HomeScreen
import com.brand.gamerec.ui.screens.library.LibraryScreen
import com.brand.gamerec.ui.screens.onboarding.OnboardingScreen
import com.brand.gamerec.ui.screens.overlay.OverlaySettingsScreen
import com.brand.gamerec.ui.screens.permissions.PermissionsScreen
import com.brand.gamerec.ui.screens.player.PlayerScreen
import com.brand.gamerec.ui.screens.profiles.ProfilesScreen
import com.brand.gamerec.ui.screens.settings.SettingsScreen
import com.brand.gamerec.ui.screens.splash.SplashScreen
import com.brand.gamerec.ui.screens.trim.TrimScreen
import com.brand.gamerec.ui.theme.AnimatedStudioBackground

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

    AnimatedStudioBackground(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 600.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                containerColor = androidx.compose.ui.graphics.Color.Transparent,
            bottomBar = {
                if (showChrome && !useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        tonalElevation = 0.dp
                    ) {
                        TopLevelDestination.entries.forEach { tab ->
                            val selected = currentDestination.hierarchy.any {
                                it.hasRoute(tab.route::class)
                            }
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.labelRes),
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showChrome && useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        TopLevelDestination.entries.forEach { tab ->
                            val selected = currentDestination.hierarchy.any {
                                it.hasRoute(tab.route::class)
                            }
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.labelRes),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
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
                            }
                        )
                    }

                    composable<LibraryRoute> {
                        LibraryScreen(
                            onOpenPlayer = { recordingId ->
                                navController.navigate(PlayerRoute(recordingId))
                            },
                            onOpenTrimmer = { recordingId ->
                                navController.navigate(TrimRoute(recordingId))
                            }
                        )
                    }

                    composable<ProfilesRoute> {
                        ProfilesScreen()
                    }

                    composable<SettingsRoute> {
                        SettingsScreen(
                            onOpenPermissions = {
                                navController.navigate(PermissionsRoute(fromSettings = true))
                            },
                            onOpenOverlaySettings = {
                                navController.navigate(OverlaySettingsRoute)
                            }
                        )
                    }

                    composable<OverlaySettingsRoute> {
                        OverlaySettingsScreen(
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }

                    composable<PlayerRoute> {
                        PlayerScreen(
                            onNavigateBack = { navController.popBackStack() },
                            onOpenTrimmer = { recordingId ->
                                navController.navigate(TrimRoute(recordingId))
                            }
                        )
                    }

                    composable<TrimRoute> {
                        TrimScreen(
                            onNavigateBack = { navController.popBackStack() },
                            onOpenClipInPlayer = { recordingId ->
                                navController.navigate(PlayerRoute(recordingId)) {
                                    popUpTo<TrimRoute> { inclusive = true }
                                }
                            }
                        )
                    }
                }
            }
        }
        }
    }
}
