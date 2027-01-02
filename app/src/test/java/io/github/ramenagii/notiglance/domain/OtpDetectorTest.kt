package io.github.ramenagii.notiglance.domain

import io.github.ramenagii.notiglance.domain.engine.OtpDetector
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OtpDetectorTest {

    @Test
    fun detectsStandardOtpMessages() {
        assertTrue(OtpDetector.isSensitiveOtp("BPI", "Your One-Time PIN (OTP) is 482910. Do not share."))
        assertTrue(OtpDetector.isSensitiveOtp("GCash", "Your authentication code is 991-204"))
        assertTrue(OtpDetector.isSensitiveOtp("Login", "Use verification code 551029 to sign in"))
        assertTrue(OtpDetector.isSensitiveOtp("Security", "Huwag ibigay kanino man: 738291"))
    }

    @Test
    fun detectsAndroid15SystemRedactedFlag() {
        assertTrue(OtpDetector.isSensitiveOtp("Messages", "Sensitive notification content hidden", isSystemRedacted = true))
    }

    @Test
    fun avoidsFalsePositivesOnCurrencyAndNormalMessages() {
        assertFalse(OtpDetector.isSensitiveOtp("GCash", "You have received ₱2,500.00 from Josh Reyes."))
        assertFalse(OtpDetector.isSensitiveOtp("Shopee", "Your parcel #20261228 is out for delivery."))
        assertFalse(OtpDetector.isSensitiveOtp("Anna", "See you at 1430 today!"))
        assertFalse(OtpDetector.isSensitiveOtp("Slack", "Meeting moved to 3 PM in Room 402"))
    }

    @Test
    fun detectsCodesNamedAfterTheAppWithoutCatchingOtherCodes() {
        assertTrue(OtpDetector.isSensitiveOtp("WhatsApp", "Your WhatsApp code: 123-456. Don't share this code"))
        assertTrue(OtpDetector.isSensitiveOtp("Shop", "Your code is 4821"))
        assertFalse(OtpDetector.isSensitiveOtp("Shop", "Your discount code 2027 ends soon"))
        assertFalse(OtpDetector.isSensitiveOtp("Ana", "Don't share this yet, meet at 1430"))
    }
}
