package com.beworkall.medialocker.security

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

data class Disguise(
    val index: Int,
    val label: String,
    val note: String
)

/**
 * Swaps which launcher alias is enabled. The home screen then shows that alias's
 * icon and name instead of ours.
 *
 * Constraint worth knowing: Android only lets an app present icons that are compiled
 * into its own APK. Nothing can download an arbitrary icon at runtime and become it.
 * So the disguises are a bundled set — add more by adding another activity-alias
 * plus its mipmap and appending to [ALL]. They are look-alikes, not copies of any
 * real company's artwork, which also keeps the app publishable.
 */
object DisguiseManager {

    val ALL = listOf(
        Disguise(0, "Sealbox", "The real name. No disguise."),
        Disguise(1, "Calculator", "Blends into every phone's tool folder."),
        Disguise(2, "Notes", "Boring on purpose."),
        Disguise(3, "Clock", "Nobody opens someone else's clock."),
        Disguise(4, "System Service", "Reads as something the phone shipped with."),
        Disguise(5, "Battery Care", "Looks like a vendor utility.")
    )

    private fun alias(context: Context, index: Int) =
        ComponentName(context, "${context.packageName}.Disguise$index")

    /**
     * Applies the swap — **only ever call this while the app is going to the background.**
     *
     * This is the line that killed setup on real phones. Disabling the activity-alias
     * that launched the current task tears the task down, and `DONT_KILL_APP` does not
     * save you: it promises the *process* survives, not the task. On One UI the app just
     * vanishes. During onboarding that meant the icon changed, the app closed, and the
     * user started setup over — which is exactly what was reported.
     *
     * So nothing calls this from a button any more. The chosen disguise is stored as a
     * preference and [applyIfNeeded] runs it from `onStop`, when being torn down costs
     * nothing because we were leaving anyway.
     */
    private fun apply(context: Context, index: Int) {
        val pm = context.packageManager
        pm.setComponentEnabledSetting(
            alias(context, index),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP
        )
        ALL.filter { it.index != index }.forEach {
            pm.setComponentEnabledSetting(
                alias(context, it.index),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
        }
    }

    /**
     * Reconciles the launcher with the stored preference. Safe to call every time the
     * app goes to the background; it does nothing when they already agree.
     */
    fun applyIfNeeded(context: Context, desiredIndex: Int) {
        if (desiredIndex !in ALL.indices) return
        if (current(context) == desiredIndex) return
        runCatching { apply(context, desiredIndex) }
    }

    fun current(context: Context): Int {
        val pm = context.packageManager
        return ALL.firstOrNull {
            pm.getComponentEnabledSetting(alias(context, it.index)) ==
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        }?.index ?: 0
    }
}
