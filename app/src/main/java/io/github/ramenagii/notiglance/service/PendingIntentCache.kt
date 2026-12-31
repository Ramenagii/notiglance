package io.github.ramenagii.notiglance.service

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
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

    fun openNotificationOrApp(context: Context, notificationKey: String, packageName: String): Boolean {
        val cached = intents[notificationKey]
        if (cached != null) {
            try {
                cached.send()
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
