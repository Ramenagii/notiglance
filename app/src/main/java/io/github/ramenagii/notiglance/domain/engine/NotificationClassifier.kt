package io.github.ramenagii.notiglance.domain.engine

import io.github.ramenagii.notiglance.domain.model.AppRule
import io.github.ramenagii.notiglance.domain.model.CategoryId
import io.github.ramenagii.notiglance.domain.model.ClassificationResult
import io.github.ramenagii.notiglance.domain.model.RawNotificationInput

/**
 * Deterministic 6-category notification classifier.
 * Precedence:
 * 1. Explicit user app override
 * 2. Curated multi-purpose app + keyword/channel refinement
 * 3. Android notification category & channel metadata
 * 4. Curated single-purpose package defaults
 * 5. Fallback to OTHERS
 */
object NotificationClassifier {

    private val peoplePackages = setOf(
        "com.facebook.orca",          // Messenger
        "com.facebook.mlite",         // Messenger Lite
        "com.whatsapp",               // WhatsApp
        "com.whatsapp.w4b",           // WhatsApp Business
        "com.viber.voip",             // Viber
        "org.telegram.messenger",     // Telegram
        "org.thoughtcrime.securesms", // Signal
        "com.google.android.apps.messaging",
        "com.samsung.android.messaging",
        "com.android.mms",
        "com.discord",
        "com.google.android.dialer",
        "com.samsung.android.incallui",
        "com.instagram.android"       // DMs handled via category/channel, feed -> UPDATES below
    )

    private val workPackages = setOf(
        "com.slack",
        "com.Slack",
        "com.microsoft.teams",
        "com.microsoft.office.outlook",
        "us.zoom.videomeetings",
        "com.google.android.calendar",
        "com.google.android.apps.dynamite", // Google Chat
        "com.google.android.apps.meetings", // Google Meet
        "com.atlassian.android.jira.core",
        "com.github.android",
        "com.linear.app",
        "com.notion.id",
        "com.asana.app",
        "com.trello"
    )

    private val moneyPackages = setOf(
        "com.globe.gcash.android",     // GCash
        "com.paymaya",                 // Maya
        "com.bpi.ng.mobilebanking",    // BPI
        "com.bpi.ng.app",              // BPI new app
        "ph.com.bdo.retail",           // BDO
        "com.unionbankph.online",      // UnionBank
        "ph.com.gotyme",               // GoTyme
        "ph.com.seabank.seabank",      // SeaBank
        "com.transferwise.android",    // Wise
        "com.paypal.android.p2pmobile",
        "com.google.android.apps.walletnfcrel"
    )

    private val deliveryPackages = setOf(
        "com.shopee.ph",
        "com.shopee.id",
        "com.lazada.android",
        "com.grabtaxi.passenger",      // Grab
        "com.global.foodpanda.android",// Foodpanda
        "com.lalamove.global.client",  // Lalamove
        "com.jtexpress.ph",            // J&T Express
        "com.lbcexpress.lbc",          // LBC
        "com.angkas.passenger",        // Angkas
        "com.joyride.passenger",       // JoyRide
        "com.ubercab",
        "com.ubercab.eats"
    )

    private val updatesPackages = setOf(
        "com.google.android.gm",       // Gmail
        "com.facebook.katana",         // Facebook
        "com.facebook.lite",           // Facebook Lite
        "com.instagram.android",       // Instagram
        "com.google.android.youtube",  // YouTube
        "com.reddit.frontpage",        // Reddit
        "com.zhiliaoapp.musically",    // TikTok
        "com.zhiliaoapp.musically.go", // TikTok Lite
        "com.twitter.android",         // X / Twitter
        "com.spotify.music",
        "com.netflix.mediaclient"
    )

    private val promoKeywords = listOf(
        "promo", "voucher", "cashback", "discount", "sale", "win", "raffle",
        "flash deal", "free shipping", "claim now", "limited offer", "off today",
        "exclusive deal", "subscribe", "recommended for you"
    )

    private val deliveryKeywords = listOf(
        "out for delivery", "parcel", "package", "shipped", "delivered",
        "rider", "driver", "arriving", "on the way", "order is being prepared",
        "picked up your order", "in transit", "tracking", "courier", "nearby"
    )

    private val moneyKeywords = listOf(
        "received", "sent", "transferred", "payment", "paid", "debited",
        "credited", "transaction", "statement", "invoice", "bill due",
        "receipt", "php", "₱", "usd", "$", "balance", "deposit", "withdrawal"
    )

    private val workKeywords = listOf(
        "meeting", "calendar", "standup", "pull request", "pr #", "issue #",
        "mentioned you in", "invitation", "sprint", "deploy", "review requested",
        "calendar reminder"
    )

    // Too common in ordinary email to decide the category by themselves ("npm package", "sent from my phone").
    private val emailDeliveryKeywords =
        deliveryKeywords - setOf("package", "rider", "driver", "nearby") + "your package"
    private val emailMoneyKeywords = moneyKeywords - setOf("received", "sent")

    private val camelCase = Regex("(?<=[a-z])(?=[A-Z])")
    private val nonWord = Regex("[^\\p{L}\\p{N}]+")

    /** Matches whole words and simple plurals, so "recorder" is not an order and "admin" is not a DM. */
    private class Words(source: String) {
        private val raw = source.lowercase()
        private val spaced = " ${source.replace(camelCase, " ").lowercase().replace(nonWord, " ").trim()} "

        fun has(keyword: String): Boolean {
            if (!keyword.last().isLetterOrDigit()) return raw.contains(keyword) // ₱, $, "pr #"
            return spaced.contains(" $keyword ") || spaced.contains(" ${keyword}s ")
        }

        fun hasAny(keywords: List<String>) = keywords.any(::has)
    }

    fun classify(input: RawNotificationInput, userRule: AppRule? = null): ClassificationResult {
        // 1. User override always wins
        if (userRule?.overrideCategory != null) {
            return ClassificationResult(
                category = userRule.overrideCategory,
                confidence = 1.0,
                reason = "user_override"
            )
        }

        val pkg = input.packageName
        val combinedText = Words(listOfNotNull(input.title, input.text, input.subText).joinToString(" "))
        val channelMeta = Words(listOfNotNull(input.channelId, input.channelName).joinToString(" "))

        val isPromoSignal = channelMeta.has("promo") ||
            channelMeta.has("marketing") ||
            channelMeta.has("campaign") ||
            input.androidCategory == "promo" ||
            combinedText.hasAny(promoKeywords)

        // 2. Multi-purpose app refinements (avoid promos polluting Money/Deliveries)
        if (pkg in moneyPackages) {
            return if (isPromoSignal && !combinedText.hasAny(moneyKeywords)) {
                ClassificationResult(CategoryId.UPDATES, 0.80, "money_app_promo")
            } else {
                ClassificationResult(CategoryId.MONEY, 0.90, "curated_money_app")
            }
        }

        if (pkg in deliveryPackages) {
            return if (isPromoSignal && !combinedText.hasAny(deliveryKeywords)) {
                ClassificationResult(CategoryId.UPDATES, 0.80, "delivery_app_promo")
            } else {
                ClassificationResult(CategoryId.DELIVERIES, 0.90, "curated_delivery_app")
            }
        }

        if (pkg in workPackages) {
            return ClassificationResult(CategoryId.WORK, 0.90, "curated_work_app")
        }

        // Instagram: direct messages -> PEOPLE, feed/likes -> UPDATES
        if (pkg == "com.instagram.android") {
            val isDm = input.androidCategory == "msg" ||
                channelMeta.has("direct") ||
                channelMeta.has("message") ||
                !input.senderName.isNullOrBlank()
            return if (isDm) {
                ClassificationResult(CategoryId.PEOPLE, 0.85, "instagram_dm")
            } else {
                ClassificationResult(CategoryId.UPDATES, 0.80, "instagram_feed")
            }
        }

        // Gmail / email multi-purpose refinement
        if (pkg == "com.google.android.gm" || input.androidCategory == "email") {
            if (combinedText.hasAny(emailDeliveryKeywords)) {
                return ClassificationResult(CategoryId.DELIVERIES, 0.78, "email_delivery_keyword")
            }
            if (combinedText.hasAny(emailMoneyKeywords) && !isPromoSignal) {
                return ClassificationResult(CategoryId.MONEY, 0.78, "email_money_keyword")
            }
            if (combinedText.hasAny(workKeywords)) {
                return ClassificationResult(CategoryId.WORK, 0.75, "email_work_keyword")
            }
            return ClassificationResult(CategoryId.UPDATES, 0.75, "email_default")
        }

        if (pkg in peoplePackages) {
            return ClassificationResult(CategoryId.PEOPLE, 0.90, "curated_people_app")
        }

        // 3. Android notification category & channel signals
        when (input.androidCategory) {
            "msg", "call", "missed_call" -> {
                return ClassificationResult(CategoryId.PEOPLE, 0.85, "android_category_msg_call")
            }
            "event", "reminder" -> {
                return ClassificationResult(CategoryId.WORK, 0.80, "android_category_event")
            }
            "social", "promo", "recommendation" -> {
                return ClassificationResult(CategoryId.UPDATES, 0.75, "android_category_social_promo")
            }
        }

        if (channelMeta.has("message") || channelMeta.has("chat") || channelMeta.has("dm")) {
            return ClassificationResult(CategoryId.PEOPLE, 0.80, "channel_message")
        }
        if (channelMeta.has("order") || channelMeta.has("delivery") || channelMeta.has("ride")) {
            return ClassificationResult(CategoryId.DELIVERIES, 0.80, "channel_delivery")
        }
        if (channelMeta.has("transaction") || channelMeta.has("payment") || channelMeta.has("bank")) {
            return ClassificationResult(CategoryId.MONEY, 0.80, "channel_money")
        }

        // 4. General curated updates apps
        if (pkg in updatesPackages) {
            return ClassificationResult(CategoryId.UPDATES, 0.80, "curated_updates_app")
        }

        // 5. Fallback
        return ClassificationResult(CategoryId.OTHERS, 0.30, "fallback_others")
    }
}
