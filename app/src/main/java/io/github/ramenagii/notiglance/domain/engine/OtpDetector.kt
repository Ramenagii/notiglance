package io.github.ramenagii.notiglance.domain.engine

/**
 * Deterministic local detector for one-time passwords (OTPs) and verification codes.
 * Designed to avoid false positives on currency amounts (e.g. "₱2,500") or parcel IDs.
 */
object OtpDetector {

    private val otpKeywordRegex = Regex(
        pattern = "\\b(otp|one[- ]?time\\s*(pin|passcode|password|code)|verification\\s*code|security\\s*code|auth(entication)?\\s*code|login\\s*code|2fa|mpin|confirmation\\s*code|your\\s+(?!(promo|voucher|discount|coupon|referral|invite|zip|postal|area|booking|tracking|order|qr)\\b)(\\w+\\s+)?code|(do\\s*not|don['’]?t)\\s*share\\s*((this|your|the)\\s*)?(code|otp|pin)|huwag\\s*ibigay|wag\\s*ibigay)\\b",
        option = RegexOption.IGNORE_CASE
    )

    private val standaloneCodeRegex = Regex(
        pattern = "(?<![₱$€£¥.,\\d])\\b\\d{4,8}\\b(?![.,]\\d)"
    )

    private val hyphenatedCodeRegex = Regex(
        pattern = "\\b\\d{3}-\\d{3}\\b"
    )

    fun isSensitiveOtp(title: String?, text: String?, isSystemRedacted: Boolean = false): Boolean {
        if (isSystemRedacted) return true
        val combined = buildString {
            if (!title.isNullOrBlank()) append(title).append(' ')
            if (!text.isNullOrBlank()) append(text)
        }.trim()
        if (combined.isEmpty()) return false

        val hasOtpKeyword = otpKeywordRegex.containsMatchIn(combined)
        if (!hasOtpKeyword) return false

        return standaloneCodeRegex.containsMatchIn(combined) ||
            hyphenatedCodeRegex.containsMatchIn(combined)
    }
}
