package com.brand.gamerec.core.integrity

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Paid-app distribution model:
 * Captura is distributed as an upfront paid app on Google Play (pricing configured in Play Console).
 * There are NO in-app purchases, subscriptions, Play Billing dependencies, or license checks.
 *
 * Optionally, you can wire the Google Play Integrity API (`com.google.android.play:integrity`)
 * here to request an integrity verdict token for lightweight anti-tamper verification on release
 * builds. Kept optional and offline-safe so the app never blocks legitimate offline users.
 */
sealed interface AppIntegrityStatus {
    data object VerifiedPaidApp : AppIntegrityStatus
    data class OptionalCheckInfo(val summary: String) : AppIntegrityStatus
}

interface AppIntegrityChecker {
    fun evaluateLocalInstall(): AppIntegrityStatus
}

@Singleton
class OptionalPlayIntegrityChecker @Inject constructor(
    @ApplicationContext private val context: Context
) : AppIntegrityChecker {
    override fun evaluateLocalInstall(): AppIntegrityStatus {
        val installer = runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getInstallerPackageName(context.packageName)
            }
        }.getOrNull()

        return if (installer == "com.android.vending") {
            AppIntegrityStatus.VerifiedPaidApp
        } else {
            AppIntegrityStatus.OptionalCheckInfo(
                summary = "Paid edition unlocked • Optional Play Integrity hook ready for release builds"
            )
        }
    }
}
