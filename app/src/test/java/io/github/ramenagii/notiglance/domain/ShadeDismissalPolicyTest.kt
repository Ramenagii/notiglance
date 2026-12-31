package io.github.ramenagii.notiglance.domain

import io.github.ramenagii.notiglance.domain.engine.ShadeDismissalPolicy
import io.github.ramenagii.notiglance.domain.model.IngestOutcome
import io.github.ramenagii.notiglance.domain.model.RawNotificationInput
import io.github.ramenagii.notiglance.domain.model.UserSettings
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShadeDismissalPolicyTest {
    private val post = RawNotificationInput("key", "example.chat", "Chat", 100, text = "Lunch?")
    private fun eligible(
        input: RawNotificationInput = post,
        result: IngestOutcome = IngestOutcome.Stored("key", 1, false),
        since: Long? = 90,
        clearable: Boolean = true,
        fullScreen: Boolean = false
    ) = ShadeDismissalPolicy.eligible(input, result, since, clearable, fullScreen)

    @Test fun requiresOptInBeforePostAndMatchingCommit() {
        assertTrue(eligible())
        assertFalse(eligible(since = UserSettings().dismissAfterSavingSinceMs))
        assertFalse(eligible(since = 100))
        assertFalse(eligible(since = 101))
        listOf(
            IngestOutcome.IgnoredHiddenApp, IngestOutcome.IgnoredSensitiveOtp,
            IngestOutcome.IgnoredEmpty, IngestOutcome.IgnoredNoise,
            IngestOutcome.DeduplicatedNoChange("key"), IngestOutcome.Stored("other", 1, false)
        ).forEach { assertFalse(eligible(result = it)) }
    }

    @Test fun protectsCriticalAndSensitiveAlertsEvenWhenSaved() {
        assertFalse(eligible(clearable = false))
        assertFalse(eligible(fullScreen = true))
        listOf("call", "alarm", "sys", "service", "transport", "navigation", "emergency").forEach {
            assertFalse(eligible(post.copy(androidCategory = it)))
        }
        listOf(
            post.copy(isOngoing = true), post.copy(isGroupSummary = true),
            post.copy(isProgress = true), post.copy(isMedia = true),
            post.copy(isRedactedSensitive = true), post.copy(text = "Verification code 482109"),
            post.copy(packageName = "android"), post.copy(packageName = "com.android.systemui")
        ).forEach { assertFalse(eligible(it)) }
    }
}
