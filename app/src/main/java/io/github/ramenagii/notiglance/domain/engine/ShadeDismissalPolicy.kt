package io.github.ramenagii.notiglance.domain.engine

import io.github.ramenagii.notiglance.domain.model.IngestOutcome
import io.github.ramenagii.notiglance.domain.model.RawNotificationInput

/** Applies only to live posts. Reconciliation must never clear the existing shade. */
object ShadeDismissalPolicy {
    private val protectedCategories = setOf(
        "call", "missed_call", "alarm", "sys", "service", "transport", "navigation",
        "emergency", "safety", "car_emergency", "car_warning", "stopwatch"
    )

    fun eligible(
        input: RawNotificationInput,
        outcome: IngestOutcome,
        enabledSinceMs: Long?,
        clearable: Boolean,
        fullScreen: Boolean
    ): Boolean {
        if (enabledSinceMs == null || input.postTimeMs <= enabledSinceMs) return false
        if (outcome !is IngestOutcome.Stored || outcome.notificationKey != input.notificationKey) return false
        if (!clearable || fullScreen || input.isOngoing || input.isGroupSummary ||
            input.isProgress || input.isMedia || input.androidCategory in protectedCategories
        ) return false
        if (input.packageName == "android" || input.packageName == "com.android.systemui") return false
        return !OtpDetector.isSensitiveOtp(input.title, input.text, input.isRedactedSensitive)
    }
}
