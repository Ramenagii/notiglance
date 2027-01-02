package io.github.ramenagii.notiglance.domain.engine

import io.github.ramenagii.notiglance.domain.model.CategoryId
import io.github.ramenagii.notiglance.domain.model.NotificationItem

/**
 * Deterministic, zero-AI extractive summary formatter.
 * Condenses verbose raw notification text into ultra-scannable glanceable summaries
 * without hallucinating or inventing facts not present in the original notification.
 */
object NotificationSummaryFormatter {

    private val currencyAmountRegex = Regex("(₱|PHP\\s*|\\$|USD\\s*)\\s*([\\d,]+(?:\\.\\d{1,2})?)", RegexOption.IGNORE_CASE)
    private val fromPersonRegex = Regex("\\bfrom\\s+([A-Z][a-zA-Z]+)")
    private val atMerchantRegex = Regex("\\bat\\s+([A-Z][a-zA-Z0-9\\s]{2,18}?)(?:[.,!]|$)")

    private val sentToYouRegex = Regex("\\bsent you\\b")
    private val futureRegex = Regex("\\b(will be|to be|expected)\\b")
    private val failedRegex =
        Regex("\\b(not|unable|fail(ed|s|ure)?|unsuccessful|declined|reversed|undelivered|attempt(ed)?|couldn['’]?t|cannot|can['’]?t)\\b")

    private val boilerplatePrefixes = listOf(
        Regex("^you have received\\s+", RegexOption.IGNORE_CASE),
        Regex("^you received\\s+", RegexOption.IGNORE_CASE),
        Regex("^you have sent\\s+", RegexOption.IGNORE_CASE),
        Regex("^your parcel is\\s+", RegexOption.IGNORE_CASE),
        Regex("^your order is\\s+", RegexOption.IGNORE_CASE),
        Regex("^your monthly\\s+", RegexOption.IGNORE_CASE),
        Regex("^for added security,\\s*", RegexOption.IGNORE_CASE),
        Regex("^reminder:\\s*", RegexOption.IGNORE_CASE),
        Regex("^notification:\\s*", RegexOption.IGNORE_CASE),
        Regex("^new message from\\s+", RegexOption.IGNORE_CASE)
    )

    fun summarizeItem(item: NotificationItem): String {
        val rawText = item.textPreview.ifBlank { item.title }.trim()
        if (rawText.isBlank()) return item.appLabel

        return when (item.category) {
            CategoryId.MONEY -> summarizeMoney(item, rawText)
            CategoryId.DELIVERIES -> summarizeDelivery(item, rawText)
            CategoryId.WORK -> summarizeWork(item, rawText)
            CategoryId.PEOPLE -> summarizePeople(item, rawText)
            CategoryId.UPDATES -> summarizeUpdate(item, rawText)
            CategoryId.OTHERS -> summarizeGeneric(item, rawText)
        }
    }

    fun summarizeGroup(reps: List<NotificationItem>): String {
        if (reps.isEmpty()) return ""
        val lead = reps.first()
        if (reps.size == 1) return summarizeItem(lead)

        val names = reps.map { shortSourceName(it) }.distinct()
        val sourceList = when (names.size) {
            1 -> names[0]
            2 -> "${names[0]}, ${names[1]}"
            else -> "${names[0]}, ${names[1]} +${names.size - 2}"
        }
        val leadBody = extractConciseBody(lead)
        return if (leadBody.isNotBlank()) "$sourceList · $leadBody" else sourceList
    }

    private fun summarizeMoney(item: NotificationItem, raw: String): String {
        val lower = raw.lowercase()
        val amountMatch = currencyAmountRegex.find(raw)
        val formattedAmount = amountMatch?.let { m ->
            val symbol = if (m.groupValues[1].trim().equals("PHP", ignoreCase = true)) "₱" else m.groupValues[1].trim()
            val num = m.groupValues[2].removeSuffix(".00")
            "$symbol$num"
        }

        // A bare amount would hide that the payment did not go through.
        if (failedRegex.containsMatchIn(lower)) {
            return "${item.appLabel} · ${shortenCleanly(stripBoilerplate(raw), maxChars = 42)}"
        }
        if (formattedAmount != null) {
            val action = when {
                sentToYouRegex.containsMatchIn(lower) -> "+$formattedAmount"
                lower.contains("your payment") -> formattedAmount
                lower.contains("received") || lower.contains("credited") || lower.contains("deposit") -> "+$formattedAmount"
                lower.contains("paid") || lower.contains("sent") || lower.contains("debited") || lower.contains("transfer") -> "-$formattedAmount"
                else -> formattedAmount
            }
            val fromMatch = fromPersonRegex.find(raw)?.groupValues?.getOrNull(1)
            val atMatch = atMerchantRegex.find(raw)?.groupValues?.getOrNull(1)?.trim()
            val detail = when {
                fromMatch != null -> "$action from $fromMatch"
                atMatch != null -> "$action at $atMatch"
                else -> action
            }
            return "${item.appLabel} · $detail"
        }

        if (lower.contains("bill") || lower.contains("statement") || lower.contains("invoice")) {
            val subject = item.title.takeIf { it.isNotBlank() && !it.equals(item.appLabel, true) }
            return if (subject != null) "${item.appLabel} · ${subject.take(28)} ready" else "${item.appLabel} · Bill statement ready"
        }

        return "${item.appLabel} · ${stripBoilerplate(raw).take(42)}"
    }

    private fun summarizeDelivery(item: NotificationItem, raw: String): String {
        val lower = raw.lowercase()
        val status = when {
            failedRegex.containsMatchIn(lower) -> shortenCleanly(stripBoilerplate(raw), maxChars = 42)
            lower.contains("delivered") && !futureRegex.containsMatchIn(lower) -> "Delivered"
            lower.contains("nearby") || lower.contains("arriving") -> "Arriving nearby"
            lower.contains("out for delivery") -> "Out for delivery"
            lower.contains("picked up") || lower.contains("on the way") -> "On the way"
            lower.contains("in transit") -> "In transit"
            lower.contains("shipped") -> "Shipped"
            lower.contains("prepared") || lower.contains("preparing") -> "Preparing order"
            else -> stripBoilerplate(raw).take(38)
        }
        return "${item.appLabel} · $status"
    }

    private fun summarizeWork(item: NotificationItem, raw: String): String {
        val concise = shortenCleanly(
            stripBoilerplate(raw).replace(Regex("\\s+today\\.?$", RegexOption.IGNORE_CASE), ""),
            maxChars = 32
        )
        return "${item.appLabel} · $concise"
    }

    private fun summarizePeople(item: NotificationItem, raw: String): String {
        val sender = shortSourceName(item)
        val countTag = if (item.messageCount > 1) " (${item.messageCount})" else ""
        val snippet = shortenCleanly(stripBoilerplate(raw), maxChars = 30)
        return "$sender$countTag · $snippet"
    }

    private fun summarizeUpdate(item: NotificationItem, raw: String): String {
        val lower = raw.lowercase()
        val concise = when {
            lower.contains("voucher") || lower.contains("cashback") || lower.contains("promo") || lower.contains("discount") -> "Promo offer"
            lower.contains("reacted") && lower.contains("video") -> "Reacted to your video"
            lower.contains("reacted") && lower.contains("photo") -> "Reacted to your photo"
            lower.contains("reacted") -> "New reaction"
            lower.contains("commented on") -> "New comment"
            lower.contains("liked your") -> "Liked your post"
            lower.contains("started following") || lower.contains("followed you") -> "New follower"
            else -> shortenCleanly(stripBoilerplate(raw), maxChars = 30)
        }
        return "${item.appLabel} · $concise"
    }

    private fun summarizeGeneric(item: NotificationItem, raw: String): String {
        val lower = raw.lowercase()
        val concise = when {
            lower.contains("download complete") || lower.contains("downloaded") -> "Download complete"
            lower.contains("power saving") || lower.contains("battery saver") -> "Power Saving Mode"
            lower.contains("low battery") || lower.contains("battery is low") -> "Low battery"
            lower.contains("screenshot saved") || lower.contains("screenshot captured") -> "Screenshot saved"
            lower.contains("software update") || lower.contains("system update") -> "System update ready"
            else -> shortenCleanly(stripBoilerplate(raw), maxChars = 30)
        }
        val source = item.appLabel.ifBlank { item.title }
        return if (concise.equals(source, ignoreCase = true)) source else "$source · $concise"
    }

    private fun extractConciseBody(item: NotificationItem): String {
        val full = summarizeItem(item)
        val idx = full.indexOf(" · ")
        return if (idx >= 0) full.substring(idx + 3) else full
    }

    private fun shortSourceName(item: NotificationItem): String {
        return when (item.category) {
            CategoryId.PEOPLE -> item.senderName?.takeIf { it.isNotBlank() }
                ?: item.title.takeIf { it.isNotBlank() }
                ?: item.appLabel
            else -> item.appLabel.ifBlank { item.title }
        }
    }

    private fun stripBoilerplate(raw: String): String {
        var result = raw.trim()
        for (prefix in boilerplatePrefixes) {
            result = result.replaceFirst(prefix, "")
        }
        result = result.trim().replace(Regex("[.…]+$"), "").trim()
        return result.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
    }

    /**
     * Shortens text cleanly at clause or word boundaries so summaries stay readable
     * without chopping words in half or relying on trailing "...".
     */
    private fun shortenCleanly(text: String, maxChars: Int): String {
        val cleaned = text.replace(Regex("\\s+"), " ").trim()
        if (cleaned.length <= maxChars) return cleaned

        // Prefer the first natural clause before metadata separators or sentence breaks
        val firstClause = cleaned
            .split(Regex("\\s*[•|—–]\\s*|(?<=[.!?])\\s+"))
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            ?.trimEnd('.', ',', ';', ':')
            ?: cleaned
        if (firstClause.length <= maxChars) return firstClause

        // Trim to the last complete word within maxChars
        val slice = firstClause.take(maxChars + 1)
        val lastSpace = slice.lastIndexOf(' ')
        return if (lastSpace >= 8) {
            slice.substring(0, lastSpace).trimEnd(',', ';', ':', '-')
        } else {
            firstClause.take(maxChars).trimEnd()
        }
    }
}
