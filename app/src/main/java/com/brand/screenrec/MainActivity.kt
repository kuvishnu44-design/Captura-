package com.brand.screenrec

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.brand.screenrec.overlay.service.FloatingOverlayService
import com.brand.screenrec.ui.AppViewModel
import com.brand.screenrec.ui.navigation.CapturaNavGraph
import com.brand.screenrec.ui.theme.CapturaTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val appViewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntentExtras(intent)

        setContent {
            val themeConfig by appViewModel.themeConfig.collectAsStateWithLifecycle()
            val onboardingDone by appViewModel.onboardingDone.collectAsStateWithLifecycle()
            val permissionsSetupDone by appViewModel.permissionsSetupDone.collectAsStateWithLifecycle()
            val permissionState by appViewModel.permissionState.collectAsStateWithLifecycle()
            val openOverlaySettingsRequest by appViewModel.openOverlaySettingsRequest.collectAsStateWithLifecycle()

            CapturaTheme(themeConfig = themeConfig) {
                CapturaNavGraph(
                    themeConfig = themeConfig,
                    onboardingDone = onboardingDone,
                    permissionsSetupDone = permissionsSetupDone,
                    permissionState = permissionState,
                    openOverlaySettingsRequest = openOverlaySettingsRequest,
                    onConsumedOpenOverlaySettings = appViewModel::consumeOpenOverlaySettings,
                    onThemeModeSelected = appViewModel::setThemeMode,
                    onAccentPresetSelected = appViewModel::setAccentPreset,
                    onFontChoiceSelected = appViewModel::setFontChoice,
                    onCompleteOnboarding = appViewModel::completeOnboarding
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntentExtras(intent)
    }

    override fun onResume() {
        super.onResume()
        appViewModel.refreshPermissions()
    }

    private fun handleIntentExtras(intent: Intent?) {
        if (intent?.getBooleanExtra(FloatingOverlayService.EXTRA_OPEN_OVERLAY_SETTINGS, false) == true) {
            intent.removeExtra(FloatingOverlayService.EXTRA_OPEN_OVERLAY_SETTINGS)
            appViewModel.requestOpenOverlaySettings()
        }
    }
}
