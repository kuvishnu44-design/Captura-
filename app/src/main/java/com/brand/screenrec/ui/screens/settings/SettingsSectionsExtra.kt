package com.brand.screenrec.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Feedback
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.StarRate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.brand.screenrec.R
import com.brand.screenrec.core.integrity.AppIntegrityStatus
import com.brand.screenrec.core.permissions.PermissionGrantStatus
import com.brand.screenrec.core.permissions.PermissionState
import com.brand.screenrec.core.permissions.PermissionStep
import com.brand.screenrec.overlay.model.OverlayConfig
import com.brand.screenrec.settings.AppIconOption
import com.brand.screenrec.settings.WatermarkConfig
import com.brand.screenrec.settings.WatermarkMode
import com.brand.screenrec.ui.theme.BrandCard
import com.brand.screenrec.ui.theme.BrandChipShape
import com.brand.screenrec.ui.theme.BrandDivider
import com.brand.screenrec.ui.theme.BrandLogoMark
import com.brand.screenrec.ui.theme.BrandOutlinedButton
import com.brand.screenrec.ui.theme.LocalCapturaColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WatermarkAndIconSection(
    appIcon: AppIconOption,
    watermarkConfig: WatermarkConfig,
    searchQuery: String,
    onAppIconSelected: (AppIconOption) -> Unit,
    onOpenWatermarkStudio: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val extended = LocalCapturaColors.current

    val showIcons = matchesSearch(searchQuery, "icon", "launcher", "alternate", "stealth", "crimson", "gold")
    val showWatermark = matchesSearch(searchQuery, "watermark", "logo", "text", "image", "none")

    if (!(showIcons || showWatermark)) return

    SettingsGroupCard(
        icon = Icons.Outlined.Badge,
        title = stringResource(R.string.settings_theme_section).uppercase()
    ) {
        if (showIcons) {
            Text(
                text = stringResource(R.string.settings_app_icon),
                style = MaterialTheme.typography.titleSmall,
                color = extended.textPrimary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AppIconOption.entries.forEach { option ->
                    val isSelected = appIcon == option
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 38.dp)
                            .clip(BrandChipShape)
                            .then(
                                if (isSelected) {
                                    Modifier.background(extended.primaryGradient, BrandChipShape)
                                } else {
                                    Modifier
                                        .background(extended.card, BrandChipShape)
                                        .border(1.dp, extended.cardBorder, BrandChipShape)
                                }
                            )
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onAppIconSelected(option)
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                            .testTag("app_icon_${option.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(Color(option.previewHex))
                                .border(
                                    1.dp,
                                    if (isSelected) Color(0xFF05060C) else extended.cardBorder,
                                    CircleShape
                                )
                        )
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isSelected) Color(0xFF05060C) else extended.textSecondary
                        )
                    }
                }
            }
        }

        if (showIcons && showWatermark) {
            BrandDivider()
        }

        if (showWatermark) {
            val watermarkSummary = when (watermarkConfig.mode) {
                WatermarkMode.NONE -> "None (Off — optional & user-controlled)"
                WatermarkMode.TEXT -> "Text: \"${watermarkConfig.text.ifBlank { "Custom" }}\" • ${watermarkConfig.position.label}"
                WatermarkMode.IMAGE -> "Custom Image • ${watermarkConfig.position.label}"
            }
            SettingActionRow(
                title = "Watermark Studio",
                subtitle = watermarkSummary,
                icon = Icons.Outlined.Badge,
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
    if (permissionState.isNoOverlayMode) return
    if (!matchesSearch(searchQuery, "overlay", "floating", "hud", "bubble", "handedness")) {
        return
    }

    SettingsGroupCard(icon = Icons.Outlined.Layers, title = "FLOATING HUD OVERLAY") {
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

    SettingsGroupCard(icon = Icons.Outlined.Security, title = "PERMISSIONS & SYSTEM ACCESS") {
        BrandCard(
            onClick = onOpenPermissionsWizard,
            backgroundColor = extended.surface,
            borderColor = if (permsOk) extended.success.copy(alpha = 0.45f) else extended.recordRed.copy(alpha = 0.65f),
            contentPadding = PaddingValues(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_permissions_row")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = if (permsOk) extended.success else extended.recordRed,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_permissions_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = extended.textPrimary
                    )
                    Text(
                        text = stringResource(
                            if (permsOk) R.string.settings_permissions_ok else R.string.settings_permissions_missing
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (permsOk) extended.success else extended.recordRed
                    )
                }
                Text(
                    text = "WIZARD",
                    style = MaterialTheme.typography.labelLarge.copy(
                        letterSpacing = 0.6.sp
                    ),
                    color = extended.gradientStart
                )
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
    val statusLabel = when (status) {
        PermissionGrantStatus.Granted -> "Granted"
        PermissionGrantStatus.NotRequired -> "Not Required"
        PermissionGrantStatus.Denied -> if (isOptional) "Optional — Off" else "Denied"
        PermissionGrantStatus.PermanentlyDenied -> "Denied in Settings"
    }
    val showFixButton = status != PermissionGrantStatus.Granted && status != PermissionGrantStatus.NotRequired
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = extended.textPrimary
            )
            Text(
                text = statusLabel,
                style = MaterialTheme.typography.labelSmall,
                color = when {
                    status == PermissionGrantStatus.Granted || status == PermissionGrantStatus.NotRequired -> extended.success
                    isOptional -> extended.textSecondary
                    else -> extended.recordRed
                }
            )
        }
        if (showFixButton) {
            BrandOutlinedButton(
                text = if (isOptional) "Allow" else "Fix",
                onClick = onFix,
                modifier = Modifier.testTag("fix_perm_${title.lowercase().replace(' ', '_')}")
            )
        }
    }
}

@Composable
internal fun ResetSettingsSection(
    searchQuery: String,
    onOpenResetDialog: () -> Unit
) {
    if (!matchesSearch(searchQuery, "reset", "defaults")) {
        return
    }

    val extended = LocalCapturaColors.current
    SettingsGroupCard(icon = Icons.Outlined.RestartAlt, title = "RESET") {
        BrandOutlinedButton(
            text = "Reset All Settings to Defaults",
            icon = Icons.Outlined.RestartAlt,
            onClick = onOpenResetDialog,
            borderColor = extended.recordRed,
            textColor = extended.recordRed,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_reset_all_row")
        )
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
    SettingsGroupCard(icon = Icons.Outlined.Info, title = "ABOUT & PRIVACY") {
        BrandCard(
            backgroundColor = extended.surface,
            borderColor = extended.success.copy(alpha = 0.45f),
            contentPadding = PaddingValues(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("about_privacy_pledge")
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    imageVector = Icons.Outlined.Shield,
                    contentDescription = null,
                    tint = extended.success,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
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
                        color = extended.textSecondary
                    )
                }
            }
        }

        val integrityText = when (integrityStatus) {
            AppIntegrityStatus.VerifiedPaidApp -> "Google Play Paid Edition • Play Integrity verified"
            is AppIntegrityStatus.OptionalCheckInfo -> integrityStatus.summary
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            BrandLogoMark(size = 40.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = "Captura v$appVersionLabel",
                    style = MaterialTheme.typography.titleSmall,
                    color = extended.textPrimary
                )
                Text(
                    text = stringResource(R.string.tagline),
                    style = MaterialTheme.typography.labelSmall,
                    color = extended.gradientStart
                )
                Text(
                    text = integrityText,
                    style = MaterialTheme.typography.bodySmall,
                    color = extended.textSecondary
                )
            }
        }

        BrandDivider()
        SettingActionRow("About Captura", "Architecture, paid license & hardware capabilities", Icons.Outlined.Info, "about_info_row") {
            onOpenDoc(AboutDocType.ABOUT)
        }
        SettingActionRow("Privacy Policy", "Zero data collection, on-device guarantee & scoped storage", Icons.Outlined.Policy, "about_privacy_row") {
            onOpenDoc(AboutDocType.PRIVACY)
        }
        SettingActionRow("Terms of Use", "Paid license, user consent & responsible capture", Icons.Outlined.Gavel, "about_terms_row") {
            onOpenDoc(AboutDocType.TERMS)
        }
        SettingActionRow("Disclaimer", "DRM restrictions, audio capture limits & hardware parity", Icons.Outlined.Shield, "about_disclaimer_row") {
            onOpenDoc(AboutDocType.DISCLAIMER)
        }
        SettingActionRow("Open-Source Licenses", "Jetpack, Media3, CameraX, Hilt, Coil & fonts", Icons.Outlined.Description, "about_licenses_row") {
            onOpenDoc(AboutDocType.LICENSES)
        }
        SettingActionRow("Rate Captura", "Review the app on Google Play", Icons.Outlined.StarRate, "about_rate_row", onRateApp)
        SettingActionRow("Contact Support", "Email support@captura.studio with device diagnostics", Icons.Outlined.Email, "about_support_row", onContactSupport)
        SettingActionRow("Send Feedback", "Suggest features or improvements", Icons.Outlined.Feedback, "about_feedback_row", onSendFeedback)
    }
}
