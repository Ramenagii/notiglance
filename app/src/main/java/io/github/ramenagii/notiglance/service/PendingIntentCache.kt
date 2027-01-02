package io.github.ramenagii.notiglance.service

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import java.util.concurrent.ConcurrentHashMap

/**
 * In-memory cache of active notification PendingIntents so tapping an active item
 * can open the exact conversation when possible, falling back to launching the source app.
 */
class PendingIntentCache {
    private val intents = ConcurrentHashMap<String, PendingIntent>()

    fun put(notificationKey: String, pendingIntent: PendingIntent?) {
        if (pendingIntent != null) {
            intents[notificationKey] = pendingIntent
        } else {
            intents.remove(notificationKey)
        }
    }

    fun remove(notificationKey: String) {
        intents.remove(notificationKey)
    }

    fun clear() {
        intents.clear()
    }

    // Android 14+ silently drops the launch unless the sender, which is on screen, lends its permission.
    private fun launchOptions(): Bundle? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return null
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_IF_VISIBLE
        } else {
            @Suppress("DEPRECATION")
            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
        }
        return ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(mode).toBundle()
    }

    fun openNotificationOrApp(context: Context, notificationKey: String, packageName: String): Boolean {
        val cached = intents[notificationKey]
        if (cached != null) {
            try {
                cached.send(context, 0, null, null, null, null, launchOptions())
                return true
            } catch (_: PendingIntent.CanceledException) {
                intents.remove(notificationKey)
            } catch (_: Exception) {
                intents.remove(notificationKey)
            }
        }

        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (launchIntent != null) {
            return try {
                context.startActivity(launchIntent)
                true
            } catch (_: Exception) {
                false
            }
        }
        return false
    }
}
