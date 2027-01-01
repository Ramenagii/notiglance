package io.github.ramenagii.notiglance.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.ramenagii.notiglance.data.db.NotiGlanceDatabase
import io.github.ramenagii.notiglance.data.prefs.SettingsStore
import io.github.ramenagii.notiglance.debug.SyntheticNotificationGenerator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class AppGroupingTest {

    @Test
    fun groupsByAppWithTheSameTotalsAsTheOverview() = runBlocking {
        val now = 1_700_000_000_000L
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, NotiGlanceDatabase::class.java).allowMainThreadQueries().build()
        try {
            val repository = NotificationRepository(db, SettingsStore(context), clockMs = { now })
            repository.ingestBatch(SyntheticNotificationGenerator.mediumVolumeScenario(now))

            val overview = repository.observeOverviewSnapshot().first()
            val apps = repository.observeAppGroups().first()
            assertTrue(apps.size > 1)
            assertEquals(apps.size, apps.map { it.packageName }.toSet().size)
            assertEquals(overview.totalCount, apps.sumOf { it.totalCount })
            assertEquals(overview.totalNewCount, apps.sumOf { it.newCount })
            assertEquals(apps.map { it.latestTimestampMs }.sortedDescending(), apps.map { it.latestTimestampMs })

            val first = apps.first()
            val items = repository.observeAppItems(first.packageName).first()
            assertEquals(first.totalCount, items.size)
            assertTrue(items.all { it.packageName == first.packageName })

            // Archiving removes an alert from its app, and an app with nothing left disappears.
            items.forEach { repository.archiveItem(it) }
            assertTrue(repository.observeAppGroups().first().none { it.packageName == first.packageName })

            repository.acknowledgeAll()
            assertEquals(0, repository.observeAppGroups().first().sumOf { it.newCount })
        } finally {
            db.close()
        }
    }
}
