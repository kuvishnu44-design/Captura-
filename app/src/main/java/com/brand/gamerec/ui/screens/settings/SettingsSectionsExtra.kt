package com.brand.gamerec.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Feedback
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.StarRate
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.brand.gamerec.R
import com.brand.gamerec.core.integrity.AppIntegrityStatus
import com.brand.gamerec.core.permissions.PermissionGrantStatus
import com.brand.gamerec.core.permissions.PermissionState
import com.brand.gamerec.core.permissions.PermissionStep
import com.brand.gamerec.overlay.model.OverlayConfig
import com.brand.gamerec.settings.AccentPreset
import com.brand.gamerec.settings.AppIconOption
import com.brand.gamerec.settings.FontChoice
import com.brand.gamerec.settings.ThemeConfig
import com.brand.gamerec.settings.ThemeMode
import com.brand.gamerec.settings.WatermarkConfig
import com.brand.gamerec.settings.WatermarkMode
import com.brand.gamerec.ui.theme.LiveThemePreviewCard
import com.brand.gamerec.ui.theme.LocalCapturaColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppearanceAndWatermarkSection(
    themeConfig: ThemeConfig,
    watermarkConfig: WatermarkConfig,
    searchQuery: String,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onAccentPresetSelected: (AccentPreset) -> Unit,
    onOpenCustomAccentHex: () -> Unit,
    onFontChoiceSelected: (FontChoice) -> Unit,
    onAppIconSelected: (AppIconOption) -> Unit,
    onOpenWatermarkStudio: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val presets = AccentPreset.entries.filter { it != AccentPreset.CUSTOM }

    val showSurface = matchesSearch(searchQuery, "appearance", "theme", "surface", "amoled", "dark", "light", "system")
    val showAccent = matchesSearch(searchQuery, "appearance", "accent", "color", "neon", "cyber", "toxic", "crimson", "sunset", "ice", "purple", "gold", "hex", "gradient")
    val showFont = matchesSearch(searchQuery, "appearance", "font", "typography", "orbitron", "chakra", "rajdhani", "space grotesk", "mono")
    val showIcons = matchesSearch(searchQuery, "appearance", "icon", "launcher", "alternate", "stealth", "crimson", "gold")
    val showWatermark = matchesSearch(searchQuery, "appearance", "watermark", "logo", "text", "image", "none")

    if (!(showSurface || showAccent || showFont || showIcons || showWatermark)) return

    SettingsGroupCard(
        icon = Icons.Filled.Palette,
        title = stringResource(R.string.settings_theme_section).uppercase()
    ) {
        // Live Theme Preview Banner
        LiveThemePreviewCard(themeConfig = themeConfig)

        if (showSurface) {
            Text(stringResource(R.string.settings_theme_mode), style = MaterialTheme.typography.titleSmall)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                ThemeMode.entries.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = themeConfig.themeMode == mode,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onThemeModeSelected(mode)
                        },
                        shape = SegmentedButtonDefaults.itemShape(index, ThemeMode.entries.size),
                        modifier = Modifier.testTag("theme_mode_${mode.name.lowercase()}")
                    ) {
                        Text(mode.label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                }
            }
        }

        if (showAccent) {
            Text("Theme Presets & Gradient Accents", style = MaterialTheme.typography.titleSmall)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presets.forEach { preset ->
                    val isSelected = themeConfig.accentPreset == preset
                    Surface(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onAccentPresetSelected(preset)
                        },
                        shape = CircleShape,
                        color = if (isSelected) preset.color.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .border(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                brush = Brush.linearGradient(listOf(preset.color, preset.secondaryColor)),
                                shape = CircleShape
                            )
                            .testTag("accent_preset_${preset.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(preset.color, preset.secondaryColor))),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(12.dp))
                                }
                            }
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSelected) preset.color else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                val isCustom = themeConfig.accentPreset == AccentPreset.CUSTOM
                Surface(
                    onClick = { onOpenCustomAccentHex() },
                    shape = CircleShape,
                    color = if (isCustom) {
                        Color(themeConfig.customAccentHex).copy(alpha = 0.18f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    modifier = Modifier
                        .border(
                            width = if (isCustom) 1.5.dp else 1.dp,
                            color = if (isCustom) Color(themeConfig.customAccentHex) else MaterialTheme.colorScheme.outline,
                            shape = CircleShape
                        )
                        .testTag("accent_preset_custom")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Colorize,
                            contentDescription = "Custom dual gradient hex",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Custom Dual",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        if (showFont) {
            Text(stringResource(R.string.settings_font_choice), style = MaterialTheme.typography.titleSmall)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FontChoice.entries.forEach { font ->
                    FilterChip(
                        selected = themeConfig.fontChoice == font,
                        onClick = { onFontChoiceSelected(font) },
                        label = { Text(font.label, style = MaterialTheme.typography.labelLarge) },
                        modifier = Modifier.testTag("font_choice_${font.name.lowercase()}")
                    )
                }
            }
        }

        if (showIcons) {
            Text(stringResource(R.string.settings_app_icon), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppIconOption.entries.forEach { option ->
                    FilterChip(
                        selected = themeConfig.appIcon == option,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onAppIconSelected(option)
                        },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(Color(option.previewHex))
                                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                            )
                        },
                        label = { Text(option.label) },
                        modifier = Modifier.testTag("app_icon_${option.id}")
                    )
                }
            }
        }

        if (showWatermark) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val watermarkSummary = when (watermarkConfig.mode) {
                WatermarkMode.NONE -> "None (Off — optional & user-controlled)"
                WatermarkMode.TEXT -> "Text: \"${watermarkConfig.text.ifBlank { "Custom" }}\" • ${watermarkConfig.position.label}"
                WatermarkMode.IMAGE -> "Custom Image • ${watermarkConfig.position.label}"
            }
            SettingActionRow(
                title = "Watermark Studio",
                subtitle = watermarkSummary,
                icon = Icons.Filled.Badge,
                testTag = "settings_watermark_row",
                onClick = onOpenWatermarkStudio
            )
        }
    }
}

@Composable
internal fun OverlayLinkSection(
    overlayConfig: OverlayConfig,
    permissionState: PermissionState,
    searchQuery: String,
    onOpenOverlaySettings: () -> Unit
) {
    // Hide overlay section completely when No-Overlay Mode is active (unavailable or denied)
    if (permissionState.isNoOverlayMode) return
    if (!matchesSearch(searchQuery, "overlay", "floating", "hud", "bubble", "handedness")) {
        return
    }

    SettingsGroupCard(icon = Icons.Filled.Layers, title = "FLOATING HUD OVERLAY") {
        val summary = buildString {
            append(if (overlayConfig.enabled) "Active" else "Off")
            append(" • ${overlayConfig.bubbleSizeDp.toInt()}dp")
            append(" • ${overlayConfig.expandDirection.label}")
            append(" • ${overlayConfig.handedness.label} hand")
        }
        SettingActionRow(
            title = stringResource(R.string.overlay_settings_title),
            subtitle = summary,
            testTag = "settings_floating_hud_row",
            onClick = onOpenOverlaySettings
        )
    }
}

@Composable
internal fun PermissionsSettingsSection(
    permissionState: PermissionState,
    searchQuery: String,
    onOpenPermissionsWizard: () -> Unit,
    onFixPermissionStep: (PermissionStep) -> Unit
) {
    if (!matchesSearch(
            searchQuery,
            "permissions",
            "microphone",
            "audio",
            "notification",
            "overlay",
            "camera",
            "facecam",
            "battery"
        )
    ) {
        return
    }

    val extended = LocalCapturaColors.current
    val permsOk = permissionState.allRequiredGranted

    SettingsGroupCard(icon = Icons.Filled.Security, title = "PERMISSIONS & SYSTEM ACCESS") {
        Surface(
            onClick = onOpenPermissionsWizard,
            shape = MaterialTheme.shapes.medium,
            color = if (permsOk) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.errorContainer,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_permissions_row")
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = if (permsOk) extended.success else MaterialTheme.colorScheme.error
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.settings_permissions_title), style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = stringResource(
                            if (permsOk) R.string.settings_permissions_ok else R.string.settings_permissions_missing
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (permsOk) extended.success else MaterialTheme.colorScheme.error
                    )
                }
                Text("Wizard", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
        }

        PermissionRowItem("Microphone & Audio", permissionState.recordAudio, isOptional = false) {
            onFixPermissionStep(PermissionStep.RECORD_AUDIO)
        }
        PermissionRowItem("Notifications", permissionState.postNotifications, isOptional = false) {
            onFixPermissionStep(PermissionStep.POST_NOTIFICATIONS)
        }
        if (permissionState.overlayFeatureSupported) {
            PermissionRowItem("Floating Overlay (Optional)", permissionState.systemAlertWindow, isOptional = true) {
                onFixPermissionStep(PermissionStep.SYSTEM_ALERT_WINDOW)
            }
        }
        PermissionRowItem("Facecam Camera (Optional)", permissionState.camera, isOptional = true) {
            onFixPermissionStep(PermissionStep.CAMERA)
        }
        PermissionRowItem("Unrestricted Battery (Optional)", permissionState.batteryOptimization, isOptional = true) {
            onFixPermissionStep(PermissionStep.BATTERY_OPTIMIZATION)
        }
    }
}

@Composable
private fun PermissionRowItem(
    title: String,
    status: PermissionGrantStatus,
    isOptional: Boolean,
    onFix: () -> Unit
) {
    val extended = LocalCapturaColors.current
    val (statusLabel, isHealthy) = when (status) {
        PermissionGrantStatus.Granted -> "Granted" to true
        PermissionGrantStatus.NotRequired -> "Not Required" to true
        PermissionGrantStatus.Denied -> (if (isOptional) "Optional — Off" else "Denied") to isOptional
        PermissionGrantStatus.PermanentlyDenied -> "Denied in Settings" to false
    }
    val showFixButton = status != PermissionGrantStatus.Granted && status != PermissionGrantStatus.NotRequired
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = statusLabel,
                style = MaterialTheme.typography.labelSmall,
                color = when {
                    status == PermissionGrantStatus.Granted || status == PermissionGrantStatus.NotRequired -> extended.success
                    isOptional -> MaterialTheme.colorScheme.onSurfaceVariant
                    else -> MaterialTheme.colorScheme.error
                }
            )
        }
        if (showFixButton) {
            OutlinedButton(
                onClick = onFix,
                modifier = Modifier.testTag("fix_perm_${title.lowercase().replace(' ', '_')}")
            ) {
                Text(if (isOptional) "Allow" else "Fix")
            }
        }
    }
}

@Composable
internal fun BackupAndResetSection(
    searchQuery: String,
    onOpenBackupRestore: () -> Unit,
    onOpenResetDialog: () -> Unit
) {
    if (!matchesSearch(searchQuery, "backup", "restore", "json", "export", "import", "reset", "defaults")) {
        return
    }

    SettingsGroupCard(icon = Icons.Filled.SaveAlt, title = "BACKUP & RESET") {
        SettingActionRow(
            title = "Backup / Restore Settings (JSON)",
            subtitle = "Export all preferences as portable JSON or restore from a previous backup",
            testTag = "settings_backup_restore_row",
            onClick = onOpenBackupRestore
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        TextButton(
            onClick = onOpenResetDialog,
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_reset_all_row")
        ) {
            Icon(Icons.Filled.RestartAlt, null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Reset All Settings to Defaults")
        }
    }
}

@Composable
internal fun AboutAndPrivacySection(
    appVersionLabel: String,
    integrityStatus: AppIntegrityStatus,
    searchQuery: String,
    onOpenDoc: (AboutDocType) -> Unit,
    onRateApp: () -> Unit,
    onContactSupport: () -> Unit,
    onSendFeedback: () -> Unit
) {
    if (!matchesSearch(
            searchQuery,
            "about",
            "version",
            "privacy",
            "policy",
            "terms",
            "disclaimer",
            "licenses",
            "rate",
            "support",
            "feedback",
            "paid",
            "integrity"
        )
    ) {
        return
    }

    val extended = LocalCapturaColors.current
    SettingsGroupCard(icon = Icons.Filled.Info, title = "ABOUT & PRIVACY") {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = extended.success.copy(alpha = 0.1f),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, extended.success.copy(alpha = 0.4f), MaterialTheme.shapes.medium)
                .testTag("about_privacy_pledge")
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Filled.Shield,
                    contentDescription = null,
                    tint = extended.success,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = stringResource(R.string.settings_privacy_note_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = extended.success
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.settings_privacy_note_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        val integrityText = when (integrityStatus) {
            AppIntegrityStatus.VerifiedPaidApp -> "Google Play Paid Edition • Play Integrity verified"
            is AppIntegrityStatus.OptionalCheckInfo -> integrityStatus.summary
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Filled.VerifiedUser,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text("Captura Studio v$appVersionLabel", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = integrityText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        SettingActionRow("About Captura", "Architecture, paid license & hardware capabilities", Icons.Filled.Info, "about_info_row") {
            onOpenDoc(AboutDocType.ABOUT)
        }
        SettingActionRow("Privacy Policy", "Zero data collection, on-device guarantee & scoped storage", Icons.Filled.Policy, "about_privacy_row") {
            onOpenDoc(AboutDocType.PRIVACY)
        }
        SettingActionRow("Terms of Use", "Paid license, user consent & responsible capture", Icons.Filled.Gavel, "about_terms_row") {
            onOpenDoc(AboutDocType.TERMS)
        }
        SettingActionRow("Disclaimer", "DRM restrictions, audio capture limits & hardware parity", Icons.Filled.Shield, "about_disclaimer_row") {
            onOpenDoc(AboutDocType.DISCLAIMER)
        }
        SettingActionRow("Open-Source Licenses", "Jetpack, Media3, CameraX, Hilt, Coil & fonts", Icons.Filled.Description, "about_licenses_row") {
            onOpenDoc(AboutDocType.LICENSES)
        }
        SettingActionRow("Rate Captura", "Review the app on Google Play", Icons.Filled.StarRate, "about_rate_row", onRateApp)
        SettingActionRow("Contact Support", "Email support@captura.studio with device diagnostics", Icons.Filled.Email, "about_support_row", onContactSupport)
        SettingActionRow("Send Feedback", "Suggest features or improvements", Icons.Filled.Feedback, "about_feedback_row", onSendFeedback)
    }
}
