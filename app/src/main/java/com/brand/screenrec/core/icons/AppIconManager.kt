package com.brand.screenrec.core.icons

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.brand.screenrec.settings.AppIconOption
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppIconManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun applyAppIcon(option: AppIconOption): Boolean {
        return runCatching {
            val pm = context.packageManager
            val packageName = context.packageName
            AppIconOption.entries.forEach { candidate ->
                val state = if (candidate == option) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                } else {
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                }
                pm.setComponentEnabledSetting(
                    ComponentName(packageName, candidate.aliasClassName),
                    state,
                    PackageManager.DONT_KILL_APP
                )
            }
            true
        }.getOrDefault(false)
    }
}
