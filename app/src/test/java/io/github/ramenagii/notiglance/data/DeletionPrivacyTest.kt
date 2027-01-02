package io.github.ramenagii.notiglance.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.ramenagii.notiglance.data.db.NotiGlanceDatabase
import io.github.ramenagii.notiglance.data.prefs.SettingsStore
import io.github.ramenagii.notiglance.domain.model.IngestOutcome
import io.github.ramenagii.notiglance.domain.model.RawNotificationInput
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class DeletionPrivacyTest {

    private lateinit var db: NotiGlanceDatabase
    private lateinit var repository: NotificationRepository
    private var fakeNowMs = 1_700_000_000_000L

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, NotiGlanceDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = NotificationRepository(
            db = db,
            settingsStore = SettingsStore(context),
            clockMs = { fakeNowMs }
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun chat(key: String, text: String, at: Long) = RawNotificationInput(
        key, "com.whatsapp", "WhatsApp", at, androidCategory = "msg", title = "Ana", senderName = "Ana",
        text = text
    )

    private suspend fun recent() = repository.searchItems("").first()

    private suspend fun remove(): DeletedItems {
        repository.ingest(chat("a", "Hello", fakeNowMs))
        return checkNotNull(repository.deleteItem(recent().single()))
    }

    @Test fun clearInvalidatesUndoAndRetainsShadeSuppression() = runBlocking {
        val deleted = remove()
        repository.clearAllHistory()
        repository.undoDelete(deleted)
        assertTrue(recent().isEmpty())
        assertEquals(IngestOutcome.IgnoredDeleted, repository.ingest(chat("a", "Hello", fakeNowMs)))
    }

    @Test fun hidingInvalidatesUndoEvenAfterUnhiding() = runBlocking {
        val deleted = remove()
        repository.setAppHidden("com.whatsapp", true)
        repository.setAppHidden("com.whatsapp", false)
        repository.undoDelete(deleted)
        assertTrue(recent().isEmpty())
    }

    @Test fun hidingAnUnrelatedAppPreservesUndo() = runBlocking {
        val deleted = remove()
        repository.setAppHidden("com.example.other", true)
        repository.undoDelete(deleted)
        assertEquals("Hello", recent().single().textPreview)
    }

    @Test fun oldUndoPreservesNewDeletion() = runBlocking {
        val deleted = remove()
        val newer = chat("a", "Later", fakeNowMs + 1)
        repository.ingest(newer)
        val latest = checkNotNull(repository.deleteItem(recent().single()))
        repository.undoDelete(deleted)
        assertTrue(recent().isEmpty())
        assertEquals(IngestOutcome.IgnoredDeleted, repository.ingest(newer))
        repository.undoDelete(latest)
        assertEquals("Later", recent().single().textPreview)
    }

    @Test fun olderUndoCannotReviveAChatAfterItsKeyChanges() = runBlocking {
        val deleted = remove()
        repository.ingest(chat("b", "Later", fakeNowMs + 1))
        checkNotNull(repository.deleteItem(recent().single()))
        repository.undoDelete(deleted)
        assertTrue(recent().isEmpty())
    }

    @Test fun retentionExpiresOnlyInactiveDeletionMarkers() = runBlocking {
        remove()
        fakeNowMs += 40L * 86_400_000
        repository.pruneExpired()
        assertEquals(listOf("a"), db.deletedAlertDao().getKeys())
        repository.onNotificationRemovedFromShade("a")
        repository.pruneExpired()
        assertTrue(db.deletedAlertDao().getKeys().isEmpty())
    }
}
