package io.github.ramenagii.notiglance.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.datastore.preferences.preferencesDataStoreFile
import io.github.ramenagii.notiglance.domain.model.UserSettings
import io.github.ramenagii.notiglance.domain.model.WidgetThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private const val STORE_NAME = "notiglance_settings"

internal fun Context.hasStoredSettings(): Boolean = preferencesDataStoreFile(STORE_NAME).exists()

private val Context.notiglanceSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = STORE_NAME
)

class SettingsStore(private val context: Context) {

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val HIDE_WIDGET_PREVIEWS = booleanPreferencesKey("hide_widget_previews")
        val DISMISS_SINCE = longPreferencesKey("dismiss_after_saving_since")
        val SWAP_SWIPES = booleanPreferencesKey("swap_swipes")
        val SWIPE_HINT_SEEN = booleanPreferencesKey("swipe_hint_seen")
        val GROUP_BY_APP = booleanPreferencesKey("group_by_app")
        val MONOCHROME = booleanPreferencesKey("monochrome")
        val RETENTION_DAYS = intPreferencesKey("retention_days")
        val OVERVIEW_HORIZON_HOURS = intPreferencesKey("overview_horizon_hours")
        val HIDE_SENSITIVE_OTP = booleanPreferencesKey("hide_sensitive_otp")
        val FILTER_ONGOING_NOISE = booleanPreferencesKey("filter_ongoing_noise")
        val WIDGET_THEME_MODE = stringPreferencesKey("widget_theme_mode")
    }

    val settingsFlow: Flow<UserSettings> = context.notiglanceSettingsDataStore.data.map { prefs ->
        UserSettings(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            hideWidgetPreviews = prefs[Keys.HIDE_WIDGET_PREVIEWS] ?: false,
            swapSwipes = prefs[Keys.SWAP_SWIPES] ?: false,
            swipeHintSeen = prefs[Keys.SWIPE_HINT_SEEN] ?: false,
            groupByApp = prefs[Keys.GROUP_BY_APP] ?: false,
            monochrome = prefs[Keys.MONOCHROME] ?: false,
            dismissAfterSavingSinceMs = prefs[Keys.DISMISS_SINCE],
            retentionDays = prefs[Keys.RETENTION_DAYS] ?: 7,
            overviewHorizonHours = prefs[Keys.OVERVIEW_HORIZON_HOURS] ?: 24,
            hideSensitiveOtp = prefs[Keys.HIDE_SENSITIVE_OTP] ?: true,
            filterOngoingNoise = prefs[Keys.FILTER_ONGOING_NOISE] ?: true,
            widgetThemeMode = WidgetThemeMode.fromNameOrDefault(prefs[Keys.WIDGET_THEME_MODE])
        )
    }

    suspend fun getCurrent(): UserSettings = settingsFlow.first()

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.notiglanceSettingsDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setHideWidgetPreviews(hidden: Boolean) {
        context.notiglanceSettingsDataStore.edit { it[Keys.HIDE_WIDGET_PREVIEWS] = hidden }
    }

    suspend fun setSwapSwipes(swap: Boolean) {
        context.notiglanceSettingsDataStore.edit { it[Keys.SWAP_SWIPES] = swap }
    }

    suspend fun setGroupByApp(byApp: Boolean) {
        context.notiglanceSettingsDataStore.edit { it[Keys.GROUP_BY_APP] = byApp }
    }

    suspend fun setMonochrome(monochrome: Boolean) {
        context.notiglanceSettingsDataStore.edit { it[Keys.MONOCHROME] = monochrome }
    }

    suspend fun setSwipeHintSeen() {
        context.notiglanceSettingsDataStore.edit { it[Keys.SWIPE_HINT_SEEN] = true }
    }

    suspend fun setDismissAfterSaving(enabled: Boolean) {
        context.notiglanceSettingsDataStore.edit {
            if (enabled) it[Keys.DISMISS_SINCE] = System.currentTimeMillis()
            else it.remove(Keys.DISMISS_SINCE)
        }
    }

    suspend fun setRetentionDays(days: Int) {
        context.notiglanceSettingsDataStore.edit { it[Keys.RETENTION_DAYS] = days.coerceIn(1, 30) }
    }

    suspend fun setOverviewHorizonHours(hours: Int) {
        context.notiglanceSettingsDataStore.edit { it[Keys.OVERVIEW_HORIZON_HOURS] = hours.coerceIn(6, 72) }
    }

    suspend fun setHideSensitiveOtp(hide: Boolean) {
        context.notiglanceSettingsDataStore.edit { it[Keys.HIDE_SENSITIVE_OTP] = hide }
    }

    suspend fun setFilterOngoingNoise(filter: Boolean) {
        context.notiglanceSettingsDataStore.edit { it[Keys.FILTER_ONGOING_NOISE] = filter }
    }

    suspend fun setWidgetThemeMode(mode: WidgetThemeMode) {
        context.notiglanceSettingsDataStore.edit { it[Keys.WIDGET_THEME_MODE] = mode.name }
    }
}
