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
        "promo", "voucher", "cashback", "discount", "sale", "win ", "raffle",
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
        "mentioned you in", "invitation:", "sprint", "deploy", "review requested",
        "calendar reminder"
    )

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
        val combinedText = listOfNotNull(input.title, input.text, input.subText)
            .joinToString(" ")
            .lowercase()
        val channelMeta = listOfNotNull(input.channelId, input.channelName)
            .joinToString(" ")
            .lowercase()

        val isPromoSignal = channelMeta.contains("promo") ||
            channelMeta.contains("marketing") ||
            channelMeta.contains("campaign") ||
            input.androidCategory == "promo" ||
            promoKeywords.any { combinedText.contains(it) }

        // 2. Multi-purpose app refinements (avoid promos polluting Money/Deliveries)
        if (pkg in moneyPackages) {
            return if (isPromoSignal && moneyKeywords.none { combinedText.contains(it) }) {
                ClassificationResult(CategoryId.UPDATES, 0.80, "money_app_promo")
            } else {
                ClassificationResult(CategoryId.MONEY, 0.90, "curated_money_app")
            }
        }

        if (pkg in deliveryPackages) {
            return if (isPromoSignal && deliveryKeywords.none { combinedText.contains(it) }) {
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
                channelMeta.contains("direct") ||
                channelMeta.contains("message") ||
                !input.senderName.isNullOrBlank()
            return if (isDm) {
                ClassificationResult(CategoryId.PEOPLE, 0.85, "instagram_dm")
            } else {
                ClassificationResult(CategoryId.UPDATES, 0.80, "instagram_feed")
            }
        }

        // Gmail / email multi-purpose refinement
        if (pkg == "com.google.android.gm" || input.androidCategory == "email") {
            if (deliveryKeywords.any { combinedText.contains(it) }) {
                return ClassificationResult(CategoryId.DELIVERIES, 0.78, "email_delivery_keyword")
            }
            if (moneyKeywords.any { combinedText.contains(it) } && !isPromoSignal) {
                return ClassificationResult(CategoryId.MONEY, 0.78, "email_money_keyword")
            }
            if (workKeywords.any { combinedText.contains(it) }) {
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

        if (channelMeta.contains("message") || channelMeta.contains("chat") || channelMeta.contains("dm")) {
            return ClassificationResult(CategoryId.PEOPLE, 0.80, "channel_message")
        }
        if (channelMeta.contains("order") || channelMeta.contains("delivery") || channelMeta.contains("ride")) {
            return ClassificationResult(CategoryId.DELIVERIES, 0.80, "channel_delivery")
        }
        if (channelMeta.contains("transaction") || channelMeta.contains("payment") || channelMeta.contains("bank")) {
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
