package io.github.ramenagii.notiglance.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.ramenagii.notiglance.data.db.NotiGlanceDatabase
import io.github.ramenagii.notiglance.data.prefs.SettingsStore
import io.github.ramenagii.notiglance.debug.SyntheticNotificationGenerator
import io.github.ramenagii.notiglance.domain.model.CategoryId
import io.github.ramenagii.notiglance.domain.model.IngestOutcome
import io.github.ramenagii.notiglance.domain.model.RawNotificationInput
import io.github.ramenagii.notiglance.domain.model.WidgetSizeClass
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
class NotificationRepositoryTest {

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

    @Test
    fun endToEndVerticalSlice_capture_clearAll_caughtUp_andNextArrival() = runBlocking {
        // 1. Capture 3 notifications across People, Money, Deliveries
        val low = SyntheticNotificationGenerator.lowVolumeScenario(fakeNowMs)
        repository.ingestBatch(low)

        val initial = repository.buildWidgetSnapshot(WidgetSizeClass.STANDARD)
        assertEquals(3, initial.totalCount)
        assertEquals(3, initial.totalNewCount)

        // 2. Simulate Clear All in Android shade -> items MUST be retained without loss
        low.forEach { repository.onNotificationRemovedFromShade(it.notificationKey) }
        val afterClearAll = repository.buildWidgetSnapshot(WidgetSizeClass.STANDARD)
        assertEquals(3, afterClearAll.totalCount)
        assertEquals(3, afterClearAll.totalNewCount)

        // 3. Tap "Caught up" -> new count resets to 0, retained count stays 3
        repository.acknowledgeAll()
        val afterAck = repository.buildWidgetSnapshot(WidgetSizeClass.STANDARD)
        assertEquals(3, afterAck.totalCount)
        assertEquals(0, afterAck.totalNewCount)

        // 4. Identical re-post does NOT create false "+1 new"
        val repostOutcome = repository.ingest(low.first())
        assertTrue(repostOutcome is IngestOutcome.DeduplicatedNoChange)
        assertEquals(0, repository.buildWidgetSnapshot(WidgetSizeClass.STANDARD).totalNewCount)

        // 5. New arrival after Caught up immediately shows "+1 new"
        val newAlert = RawNotificationInput(
            notificationKey = "syn:new:after:ack",
            packageName = "com.Slack",
            appLabel = "Slack",
            postTimeMs = fakeNowMs + 5_000L,
            title = "#incidents",
            text = "Deploy succeeded"
        )
        repository.ingest(newAlert)
        val afterNewArrival = repository.buildWidgetSnapshot(WidgetSizeClass.STANDARD)
        assertEquals(4, afterNewArrival.totalCount)
        assertEquals(1, afterNewArrival.totalNewCount)
        assertEquals(1, afterNewArrival.categories.first { it.category == CategoryId.WORK }.newCount)
    }

    @Test
    fun filtersOtpAndOngoingNoiseAndCountsGroupChildrenAccurately() = runBlocking {
        val otpAndNoise = SyntheticNotificationGenerator.otpAndNoiseScenario(fakeNowMs)
        val outcomes = repository.ingestBatch(otpAndNoise)
        assertTrue(outcomes[0] is IngestOutcome.IgnoredSensitiveOtp)
        assertTrue(outcomes[1] is IngestOutcome.IgnoredNoise)
        assertTrue(outcomes[2] is IngestOutcome.IgnoredNoise)

        val groupEvents = SyntheticNotificationGenerator.groupSummaryAndChildrenScenario(fakeNowMs)
        repository.ingestBatch(groupEvents)

        val snapshot = repository.buildWidgetSnapshot(WidgetSizeClass.STANDARD)
        assertEquals(1, snapshot.totalCount) // 4 messages from same conversation compiled into 1 row, summary excluded
        assertEquals(1, snapshot.totalNewCount)
    }
}
