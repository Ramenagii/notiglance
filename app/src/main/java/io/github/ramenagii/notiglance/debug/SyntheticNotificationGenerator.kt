package io.github.ramenagii.notiglance.debug

import io.github.ramenagii.notiglance.domain.model.RawNotificationInput

/**
 * Deterministic synthetic notification scenarios for development and testing
 * without requiring access to real private notifications (FR-015, TEST-001..TEST-011).
 */
object SyntheticNotificationGenerator {

    fun lowVolumeScenario(nowMs: Long = System.currentTimeMillis()): List<RawNotificationInput> = listOf(
        RawNotificationInput(
            notificationKey = "syn:messenger:anna:1",
            packageName = "com.facebook.orca",
            appLabel = "Messenger",
            postTimeMs = nowMs - 120_000L,
            androidCategory = "msg",
            title = "Anna",
            senderName = "Anna",
            text = "Are you coming later?"
        ),
        RawNotificationInput(
            notificationKey = "syn:gcash:tx:1",
            packageName = "com.globe.gcash.android",
            appLabel = "GCash",
            postTimeMs = nowMs - 300_000L,
            channelId = "transactions",
            title = "Money Received",
            text = "You have received ₱2,500.00 from Josh Reyes."
        ),
        RawNotificationInput(
            notificationKey = "syn:shopee:parcel:1",
            packageName = "com.shopee.ph",
            appLabel = "Shopee",
            postTimeMs = nowMs - 600_000L,
            channelId = "order_updates",
            title = "Parcel Out for Delivery",
            text = "Your parcel is nearby. Rider will arrive shortly."
        )
    )

    fun mediumVolumeScenario(nowMs: Long = System.currentTimeMillis()): List<RawNotificationInput> {
        val base = lowVolumeScenario(nowMs).toMutableList()
        base += listOf(
            RawNotificationInput(
                notificationKey = "syn:messenger:josh:1",
                packageName = "com.facebook.orca",
                appLabel = "Messenger",
                postTimeMs = nowMs - 90_000L,
                androidCategory = "msg",
                title = "Josh",
                senderName = "Josh",
                text = "Nasa BGC na kami, tara!"
            ),
            RawNotificationInput(
                notificationKey = "syn:slack:eng:1",
                packageName = "com.Slack",
                appLabel = "Slack",
                postTimeMs = nowMs - 180_000L,
                title = "#product-eng",
                text = "Meeting moved to 3 PM today"
            ),
            RawNotificationInput(
                notificationKey = "syn:teams:standup:1",
                packageName = "com.microsoft.teams",
                appLabel = "Teams",
                postTimeMs = nowMs - 240_000L,
                title = "Design Review",
                text = "Maya shared updated widget mocks"
            ),
            RawNotificationInput(
                notificationKey = "syn:grab:food:1",
                packageName = "com.grabtaxi.passenger",
                appLabel = "Grab",
                postTimeMs = nowMs - 60_000L,
                channelId = "order_status",
                title = "GrabFood",
                text = "Driver picked up your order and is on the way"
            ),
            RawNotificationInput(
                notificationKey = "syn:gcash:promo:1",
                packageName = "com.globe.gcash.android",
                appLabel = "GCash",
                postTimeMs = nowMs - 400_000L,
                channelId = "promo_campaigns",
                title = "Flash Deal!",
                text = "Claim your exclusive voucher and win cashback today"
            ),
            RawNotificationInput(
                notificationKey = "syn:gmail:receipt:1",
                packageName = "com.google.android.gm",
                appLabel = "Gmail",
                postTimeMs = nowMs - 500_000L,
                androidCategory = "email",
                title = "Meralco e-Bill",
                text = "Your monthly statement and bill due receipt is ready"
            ),
            RawNotificationInput(
                notificationKey = "syn:youtube:sub:1",
                packageName = "com.google.android.youtube",
                appLabel = "YouTube",
                postTimeMs = nowMs - 700_000L,
                title = "Android Developers",
                text = "What's new in Jetpack Glance 1.2"
            )
        )
        return base
    }

    fun highVolumeBurstScenario(
        count: Int = 50,
        nowMs: Long = System.currentTimeMillis()
    ): List<RawNotificationInput> {
        val senders = listOf("Anna", "Josh", "Mika", "Carlo", "Bea", "Ken", "Tricia")
        return (1..count).map { index ->
            val offset = (count - index) * 1000L
            when (index % 5) {
                0 -> {
                    val sender = senders[index % senders.size]
                    RawNotificationInput(
                        notificationKey = "syn:burst:people:$index",
                        packageName = "com.facebook.orca",
                        appLabel = "Messenger",
                        postTimeMs = nowMs - offset,
                        androidCategory = "msg",
                        title = sender,
                        senderName = sender,
                        text = "Quick update #$index — see you at 7!"
                    )
                }
                1 -> RawNotificationInput(
                    notificationKey = "syn:burst:work:$index",
                    packageName = "com.Slack",
                    appLabel = "Slack",
                    postTimeMs = nowMs - offset,
                    title = "#release-$index",
                    text = "Build #$index passed all checks"
                )
                2 -> RawNotificationInput(
                    notificationKey = "syn:burst:delivery:$index",
                    packageName = "com.shopee.ph",
                    appLabel = "Shopee",
                    postTimeMs = nowMs - offset,
                    title = "Parcel #$index",
                    text = "Your parcel is in transit at Manila hub"
                )
                3 -> RawNotificationInput(
                    notificationKey = "syn:burst:money:$index",
                    packageName = "com.paymaya",
                    appLabel = "Maya",
                    postTimeMs = nowMs - offset,
                    title = "Payment Confirmed",
                    text = "Paid ₱${120 + index}.00 at Coffee Shop"
                )
                else -> RawNotificationInput(
                    notificationKey = "syn:burst:updates:$index",
                    packageName = "com.reddit.frontpage",
                    appLabel = "Reddit",
                    postTimeMs = nowMs - offset,
                    title = "r/androiddev",
                    text = "Thread #$index: Glance widget tips"
                )
            }
        }
    }

    fun groupSummaryAndChildrenScenario(nowMs: Long = System.currentTimeMillis()): List<RawNotificationInput> {
        val groupKey = "0|com.whatsapp|group_family"
        val summary = RawNotificationInput(
            notificationKey = "syn:wa:summary",
            packageName = "com.whatsapp",
            appLabel = "WhatsApp",
            postTimeMs = nowMs,
            androidCategory = "msg",
            groupKey = groupKey,
            isGroupSummary = true,
            title = "WhatsApp",
            text = "4 new messages"
        )
        val children = (1..4).map { i ->
            RawNotificationInput(
                notificationKey = "syn:wa:child:$i",
                packageName = "com.whatsapp",
                appLabel = "WhatsApp",
                postTimeMs = nowMs - (4 - i) * 5_000L,
                androidCategory = "msg",
                groupKey = groupKey,
                isGroupSummary = false,
                title = "Family Chat",
                senderName = "Member $i",
                conversationTitle = "Family Chat",
                text = "Message $i from family chat"
            )
        }
        return listOf(summary) + children
    }

    fun otpAndNoiseScenario(nowMs: Long = System.currentTimeMillis()): List<RawNotificationInput> = listOf(
        RawNotificationInput(
            notificationKey = "syn:bpi:otp:1",
            packageName = "com.bpi.ng.mobilebanking",
            appLabel = "BPI",
            postTimeMs = nowMs,
            title = "BPI Verification",
            text = "Your One-Time PIN (OTP) is 482910. Do not share this code."
        ),
        RawNotificationInput(
            notificationKey = "syn:spotify:media:1",
            packageName = "com.spotify.music",
            appLabel = "Spotify",
            postTimeMs = nowMs,
            isOngoing = true,
            isMedia = true,
            androidCategory = "transport",
            title = "Now Playing",
            text = "Lofi Beats"
        ),
        RawNotificationInput(
            notificationKey = "syn:chrome:download:1",
            packageName = "com.android.chrome",
            appLabel = "Chrome",
            postTimeMs = nowMs,
            isProgress = true,
            title = "Downloading update.zip",
            text = "45%"
        )
    )
}
