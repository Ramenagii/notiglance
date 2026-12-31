package io.github.ramenagii.notiglance.service

import android.app.Notification
import android.os.Process
import android.service.notification.StatusBarNotification
import io.github.ramenagii.notiglance.NotiGlanceApplication
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = NotiGlanceApplication::class)
class NotificationListenerTest {
    @Test fun dismissesOnlyNewSavedPostAndKeepsThePreview() = runBlocking {
        val controller = Robolectric.buildService(NotiGlanceNotificationListenerService::class.java).create()
        val listener = controller.get()
        val container = (listener.application as NotiGlanceApplication).container
        val dao = container.database.notificationDao()
        suspend fun awaitSaved(key: String) = withTimeout(10000) {
            while (dao.getByKey(key) == null) delay(10)
        }
        try {
            container.settingsStore.setDismissAfterSaving(true)
            val time = requireNotNull(container.settingsStore.getCurrent().dismissAfterSavingSinceMs)
            fun post(id: Int, category: String): StatusBarNotification {
                val notification = Notification.Builder(listener, "test")
                    .setContentTitle("Sample $id").setContentText("Synthetic alert")
                    .setCategory(category).setSmallIcon(android.R.drawable.ic_dialog_info).build()
                return StatusBarNotification(
                    "example.chat", "example.chat", id, null, 10123, 1, 0, notification,
                    Process.myUserHandle(), time + id
                ).also { shadowOf(listener).addActiveNotification(it) }
            }
            val existing = post(1, Notification.CATEGORY_MESSAGE)
            listener.onListenerConnected()
            awaitSaved(existing.key)
            val chat = post(2, Notification.CATEGORY_MESSAGE)
            listener.onNotificationPosted(chat, null)
            val alarm = post(3, Notification.CATEGORY_ALARM)
            listener.onNotificationPosted(alarm, null)
            awaitSaved(alarm.key)
            assertEquals(setOf(existing.key, alarm.key), listener.activeNotifications.map { it.key }.toSet())
            assertNotNull(dao.getByKey(chat.key))
            listener.onNotificationRemoved(chat, null, 10)
            withTimeout(10000) {
                while (dao.getByKey(chat.key)?.isActiveInShade == true) delay(10)
            }
            assertEquals("Synthetic alert", dao.getByKey(chat.key)?.textPreview)
        } finally {
            controller.destroy()
            container.appScope.cancel()
            container.database.close()
        }
    }
}
