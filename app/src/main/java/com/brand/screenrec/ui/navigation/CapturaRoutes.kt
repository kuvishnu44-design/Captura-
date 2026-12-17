package com.brand.screenrec.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FiberManualRecord
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.ui.graphics.vector.ImageVector
import com.brand.screenrec.R
import kotlinx.serialization.Serializable

@Serializable
object SplashRoute

@Serializable
object OnboardingRoute

@Serializable
data class PermissionsRoute(val fromSettings: Boolean = false)

@Serializable
object HomeRoute

@Serializable
object LibraryRoute

@Serializable
object SettingsRoute

@Serializable
object OverlaySettingsRoute

@Serializable
object FacecamSetupRoute

@Serializable
data class PlayerRoute(val recordingId: Long)

@Serializable
data class EditorRoute(val recordingId: Long)

@Serializable
data class ExportRoute(val recordingId: Long)

@Serializable
data class TrimRoute(val recordingId: Long)

enum class TopLevelDestination(
    val route: Any,
    @StringRes val labelRes: Int,
    val icon: ImageVector,
    val testTag: String
) {
    HOME(
        route = HomeRoute,
        labelRes = R.string.nav_home,
        icon = Icons.Outlined.FiberManualRecord,
        testTag = "nav_tab_home"
    ),
    LIBRARY(
        route = LibraryRoute,
        labelRes = R.string.nav_library,
        icon = Icons.Outlined.VideoLibrary,
        testTag = "nav_tab_library"
    ),
    SETTINGS(
        route = SettingsRoute,
        labelRes = R.string.nav_settings,
        icon = Icons.Outlined.Settings,
        testTag = "nav_tab_settings"
    )
}
