package com.example.security

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * Switches the Android launcher icon and label between standard CipherVault
 * and the camouflaged Calculator alias without altering MainActivity launchability.
 */
object LauncherCamouflageManager {

    private const val CALCULATOR_ALIAS_SUFFIX = ".CalculatorCoverAlias"

    fun setCalculatorIconEnabled(context: Context, enabled: Boolean): Result<Unit> = runCatching {
        val pm = context.packageManager
        val resolvedAlias = ComponentName(context, "com.example.CalculatorCoverAlias")
        val newState = if (enabled) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }
        pm.setComponentEnabledSetting(resolvedAlias, newState, PackageManager.DONT_KILL_APP)
    }
}
