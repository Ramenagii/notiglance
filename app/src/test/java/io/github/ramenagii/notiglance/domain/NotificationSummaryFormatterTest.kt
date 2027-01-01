package io.github.ramenagii.notiglance.domain

import io.github.ramenagii.notiglance.domain.engine.NotificationSummaryFormatter
import io.github.ramenagii.notiglance.domain.model.CategoryId
import io.github.ramenagii.notiglance.domain.model.NotificationItem
import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationSummaryFormatterTest {

    @Test
    fun condensesMoneyNotificationsIntoCrispSummaries() {
        val gcash = item(
            category = CategoryId.MONEY,
            appLabel = "GCash",
            title = "Money Received",
            text = "You have received ₱2,500.00 from Josh Reyes."
        )
        assertEquals("GCash · +₱2,500 from Josh", NotificationSummaryFormatter.summarizeItem(gcash))

        val maya = item(
            category = CategoryId.MONEY,
            appLabel = "Maya",
            title = "Payment Confirmed",
            text = "Paid ₱125.00 at Coffee Shop."
        )
        assertEquals("Maya · -₱125 at Coffee Shop", NotificationSummaryFormatter.summarizeItem(maya))
    }

    @Test
    fun condensesDeliveryNotificationsIntoCrispStatuses() {
        val shopee = item(
            category = CategoryId.DELIVERIES,
            appLabel = "Shopee",
            title = "Parcel Update",
            text = "Your parcel is nearby. Rider will arrive shortly."
        )
        assertEquals("Shopee · Arriving nearby", NotificationSummaryFormatter.summarizeItem(shopee))

        val grab = item(
            category = CategoryId.DELIVERIES,
            appLabel = "Grab",
            title = "GrabFood",
            text = "Driver picked up your order and is on the way"
        )
        assertEquals("Grab · On the way", NotificationSummaryFormatter.summarizeItem(grab))
    }

    @Test
    fun condensesWorkAndUpdatesWithoutBoilerplate() {
        val slack = item(
            category = CategoryId.WORK,
            appLabel = "Slack",
            title = "#eng",
            text = "Meeting moved to 3 PM today"
        )
        assertEquals("Slack · Meeting moved to 3 PM", NotificationSummaryFormatter.summarizeItem(slack))

        val promo = item(
            category = CategoryId.UPDATES,
            appLabel = "GCash",
            title = "Flash Deal!",
            text = "Claim your exclusive voucher and win cashback today"
        )
        assertEquals("GCash · Promo offer", NotificationSummaryFormatter.summarizeItem(promo))
    }

    @Test
    fun condensesMultipleSendersInGroupSummary() {
        val anna = item(CategoryId.PEOPLE, "Messenger", "Anna", "Are you coming later?", sender = "Anna")
        val josh = item(CategoryId.PEOPLE, "Messenger", "Josh", "Nasa BGC na kami!", sender = "Josh")
        val mika = item(CategoryId.PEOPLE, "Messenger", "Mika", "On my way!", sender = "Mika")
        assertEquals(
            "Anna, Josh +1 · Are you coming later?",
            NotificationSummaryFormatter.summarizeGroup(listOf(anna, josh, mika))
        )
    }

    @Test
    fun stripsTrailingEllipsisToAvoidDoubleDots() {
        val group = item(CategoryId.PEOPLE, "Messenger", "Dogs", "CRYPTO IS DEAD...", sender = "Dogs")
        assertEquals("Dogs · CRYPTO IS DEAD", NotificationSummaryFormatter.summarizeItem(group))
    }

    @Test
    fun condensesNoisySystemAndSocialNotificationsCleanly() {
        val power = item(CategoryId.OTHERS, "System UI", "Battery", "Turn on Power Saving Mode to extend battery life")
        assertEquals("System UI · Power Saving Mode", NotificationSummaryFormatter.summarizeItem(power))

        val dl = item(CategoryId.OTHERS, "Browser", "NotiGlance.apk", "Download complete • 2.30 MB • Tap to open")
        assertEquals("Browser · Download complete", NotificationSummaryFormatter.summarizeItem(dl))

        val fb = item(CategoryId.UPDATES, "Facebook Lite", "Facebook", "Reacted with a ❤️ to your video.")
        assertEquals("Facebook Lite · Reacted to your video", NotificationSummaryFormatter.summarizeItem(fb))

        val longMsg = item(CategoryId.PEOPLE, "Messenger", "Josh", "Hey are we still meeting at the coffee shop near BGC tonight?", sender = "Josh")
        assertEquals("Josh · Hey are we still meeting at", NotificationSummaryFormatter.summarizeItem(longMsg))
    }

    @Test
    fun summariesNeverReverseTheMeaning() {
        fun sum(category: CategoryId, text: String) =
            NotificationSummaryFormatter.summarizeItem(item(category, "App", "Title", text))
        assertEquals("App · Your order will be delivered tomorrow", sum(CategoryId.DELIVERIES, "Your order will be delivered tomorrow"))
        assertEquals("App · Your parcel could not be delivered", sum(CategoryId.DELIVERIES, "Your parcel could not be delivered"))
        assertEquals("App · Delivered", sum(CategoryId.DELIVERIES, "Your parcel has been delivered"))
        assertEquals("App · +₱500", sum(CategoryId.MONEY, "Josh sent you ₱500"))
        assertEquals("App · -₱500", sum(CategoryId.MONEY, "You sent ₱500 to Josh"))
        assertEquals("App · Transfer of ₱500 failed", sum(CategoryId.MONEY, "Transfer of ₱500 failed"))
        assertEquals("App · ₱500", sum(CategoryId.MONEY, "Your payment of ₱500 was received"))
    }

    private fun item(
        category: CategoryId,
        appLabel: String,
        title: String,
        text: String,
        sender: String? = null
    ) = NotificationItem(
        notificationKey = "k:$appLabel:$title",
        packageName = "com.test",
        appLabel = appLabel,
        conversationKey = "conv:$appLabel:$title",
        groupKey = null,
        category = category,
        title = title,
        textPreview = text,
        senderName = sender,
        contentHash = "h",
        firstSeenAtMs = 1L,
        lastUpdatedAtMs = 1L,
        lastEventSequence = 1L,
        isActiveInShade = true,
        isGroupSummary = false,
        isPinned = false,
        isDismissedFromOverview = false,
        updateCount = 1,
        messageCount = 1
    )
}
