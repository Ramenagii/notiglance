package io.github.ramenagii.notiglance.domain

import io.github.ramenagii.notiglance.domain.engine.NotificationClassifier
import io.github.ramenagii.notiglance.domain.model.AppRule
import io.github.ramenagii.notiglance.domain.model.CategoryId
import io.github.ramenagii.notiglance.domain.model.RawNotificationInput
import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationClassifierTest {

    @Test
    fun classifiesPhilippineAndGlobalAppsAccurately() {
        val messenger = RawNotificationInput(
            notificationKey = "k1", packageName = "com.facebook.orca", appLabel = "Messenger",
            postTimeMs = 1L, androidCategory = "msg", title = "Anna", senderName = "Anna", text = "Tara?"
        )
        assertEquals(CategoryId.PEOPLE, NotificationClassifier.classify(messenger).category)

        val slack = RawNotificationInput(
            notificationKey = "k2", packageName = "com.Slack", appLabel = "Slack",
            postTimeMs = 1L, title = "#eng", text = "Standup in 5 mins"
        )
        assertEquals(CategoryId.WORK, NotificationClassifier.classify(slack).category)

        val gcashTx = RawNotificationInput(
            notificationKey = "k3", packageName = "com.globe.gcash.android", appLabel = "GCash",
            postTimeMs = 1L, channelId = "transactions", title = "Received", text = "Received ₱2,500"
        )
        assertEquals(CategoryId.MONEY, NotificationClassifier.classify(gcashTx).category)

        val gcashPromo = RawNotificationInput(
            notificationKey = "k4", packageName = "com.globe.gcash.android", appLabel = "GCash",
            postTimeMs = 1L, channelId = "promo_campaigns", title = "Flash Deal", text = "Claim voucher & cashback!"
        )
        assertEquals(CategoryId.UPDATES, NotificationClassifier.classify(gcashPromo).category)

        val grabFood = RawNotificationInput(
            notificationKey = "k5", packageName = "com.grabtaxi.passenger", appLabel = "Grab",
            postTimeMs = 1L, channelId = "orders", title = "GrabFood", text = "Driver picked up your order"
        )
        assertEquals(CategoryId.DELIVERIES, NotificationClassifier.classify(grabFood).category)

        val grabPromo = RawNotificationInput(
            notificationKey = "k6", packageName = "com.grabtaxi.passenger", appLabel = "Grab",
            postTimeMs = 1L, channelId = "marketing", title = "50% Off Today", text = "Exclusive deal voucher"
        )
        assertEquals(CategoryId.UPDATES, NotificationClassifier.classify(grabPromo).category)
    }

    @Test
    fun refinesMultiPurposeGmailNotifications() {
        val deliveryEmail = RawNotificationInput(
            notificationKey = "g1", packageName = "com.google.android.gm", appLabel = "Gmail",
            postTimeMs = 1L, androidCategory = "email", title = "Shopee", text = "Your parcel is out for delivery"
        )
        assertEquals(CategoryId.DELIVERIES, NotificationClassifier.classify(deliveryEmail).category)

        val moneyEmail = RawNotificationInput(
            notificationKey = "g2", packageName = "com.google.android.gm", appLabel = "Gmail",
            postTimeMs = 1L, androidCategory = "email", title = "Meralco", text = "Monthly statement and payment receipt"
        )
        assertEquals(CategoryId.MONEY, NotificationClassifier.classify(moneyEmail).category)

        val workEmail = RawNotificationInput(
            notificationKey = "g3", packageName = "com.google.android.gm", appLabel = "Gmail",
            postTimeMs = 1L, androidCategory = "email", title = "Calendar", text = "Invitation: Q1 Sprint Review meeting"
        )
        assertEquals(CategoryId.WORK, NotificationClassifier.classify(workEmail).category)
    }

    @Test
    fun userOverrideAlwaysTakesPrecedence() {
        val slack = RawNotificationInput(
            notificationKey = "u1", packageName = "com.Slack", appLabel = "Slack",
            postTimeMs = 1L, title = "#random", text = "Lunch?"
        )
        val override = AppRule(packageName = "com.Slack", overrideCategory = CategoryId.PEOPLE)
        val result = NotificationClassifier.classify(slack, override)
        assertEquals(CategoryId.PEOPLE, result.category)
        assertEquals("user_override", result.reason)
    }

    @Test
    fun fallsBackToOthersForUnknownApps() {
        val unknown = RawNotificationInput(
            notificationKey = "x1", packageName = "com.example.utility", appLabel = "Utility",
            postTimeMs = 1L, title = "Backup finished", text = "Completed cleanly"
        )
        assertEquals(CategoryId.OTHERS, NotificationClassifier.classify(unknown).category)
    }

    @Test
    fun keywordsOnlyMatchWholeWords() {
        fun email(text: String) = NotificationClassifier.classify(RawNotificationInput(
            "e", "com.google.android.gm", "Gmail", 1L, androidCategory = "email", title = "Ana", text = text)).category
        assertEquals(CategoryId.WORK, email("Slides for the presentation at our meeting"))
        assertEquals(CategoryId.UPDATES, email("A new npm package was published"))
        assertEquals(CategoryId.DELIVERIES, email("Your package has shipped"))
        assertEquals(CategoryId.MONEY, email("You were charged ₱250"))
        fun channel(id: String) = NotificationClassifier.classify(RawNotificationInput(
            "c", "com.example", "App", 1L, channelId = id, title = "T", text = "x")).category
        assertEquals(CategoryId.OTHERS, channel("screen_recorder"))
        assertEquals(CategoryId.OTHERS, channel("admin"))
        assertEquals(CategoryId.DELIVERIES, channel("OrderUpdates"))
        assertEquals(CategoryId.PEOPLE, channel("direct_messages"))
    }
}
