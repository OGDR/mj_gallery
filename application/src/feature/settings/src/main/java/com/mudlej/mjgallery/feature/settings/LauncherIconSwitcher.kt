package com.mudlej.mjgallery.feature.settings

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.mudlej.mjgallery.preferences.LauncherIconColor

/** Switches launcher aliases while leaving MainActivity's other intent filters intact. */
fun applyLauncherIcon(context: Context, selected: LauncherIconColor) {
    val packageManager = context.packageManager
    val aliases = mapOf(
        LauncherIconColor.ORIGINAL to "LauncherIconOriginal",
        LauncherIconColor.OGDR_BLUE to "LauncherIconBlue",
        LauncherIconColor.AMBER to "LauncherIconAmber",
        LauncherIconColor.BRONZE to "LauncherIconBronze",
        LauncherIconColor.PURPLE to "LauncherIconPurple",
    )
    val packageName = context.packageName
    packageManager.setComponentEnabledSetting(
        ComponentName(packageName, packageName + "." + aliases.getValue(selected)),
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
        PackageManager.DONT_KILL_APP,
    )
    aliases.filterKeys { it != selected }.values.forEach { alias ->
        packageManager.setComponentEnabledSetting(
            ComponentName(packageName, packageName + "." + alias),
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP,
        )
    }
}
