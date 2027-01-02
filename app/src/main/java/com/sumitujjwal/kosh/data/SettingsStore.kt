package com.sumitujjwal.kosh.data

import android.content.Context
import com.sumitujjwal.kosh.domain.bin.BackfillDays
import com.sumitujjwal.kosh.domain.quiet.QuietHoursConfig
import com.sumitujjwal.kosh.ui.theme.ThemePreference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Small non-sensitive preferences (quiet hours, backfill state, theme). */
class SettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("kosh_settings", Context.MODE_PRIVATE)
    private val _quiet = MutableStateFlow(readQuiet())
    val quietHours: StateFlow<QuietHoursConfig> = _quiet

    private val _theme = MutableStateFlow(ThemePreference.fromStorage(prefs.getString(KEY_THEME, ThemePreference.SYSTEM.storage)))
    val themePreference: StateFlow<ThemePreference> = _theme

    fun setThemePreference(preference: ThemePreference) {
        prefs.edit().putString(KEY_THEME, preference.storage).apply()
        _theme.value = preference
    }

    private fun readQuiet() = QuietHoursConfig(
        enabled = prefs.getBoolean(KEY_QUIET_ENABLED, true),
        startMinute = prefs.getInt(KEY_QUIET_START, 23 * 60),
        endMinute = prefs.getInt(KEY_QUIET_END, 8 * 60),
    )

    fun setQuietHours(config: QuietHoursConfig) {
        prefs.edit()
            .putBoolean(KEY_QUIET_ENABLED, config.enabled)
            .putInt(KEY_QUIET_START, config.startMinute)
            .putInt(KEY_QUIET_END, config.endMinute)
            .apply()
        _quiet.value = config
    }

    var initialBackfillDone: Boolean
        get() = prefs.getBoolean(KEY_BACKFILL_DONE, false)
        set(v) = prefs.edit().putBoolean(KEY_BACKFILL_DONE, v).apply()

    var lastBackfillSummary: String?
        get() = prefs.getString(KEY_BACKFILL_SUMMARY, null)
        set(v) = prefs.edit().putString(KEY_BACKFILL_SUMMARY, v).apply()

    /** One-time repair of SMS timestamps stored 12 hours off because AM/PM was missing. */
    var twelveHourSmsTimeRepairDone: Boolean
        get() = prefs.getBoolean(KEY_TWELVE_HOUR_REPAIR, false)
        set(v) = prefs.edit().putBoolean(KEY_TWELVE_HOUR_REPAIR, v).apply()

    private val _backfillDays = MutableStateFlow(BackfillDays.clamp(prefs.getInt(KEY_BACKFILL_DAYS, BackfillDays.DEFAULT)))
    val backfillDays: StateFlow<Int> = _backfillDays

    fun setBackfillDays(days: Int) {
        val d = BackfillDays.clamp(days)
        prefs.edit().putInt(KEY_BACKFILL_DAYS, d).apply()
        _backfillDays.value = d
    }

    private companion object {
        const val KEY_QUIET_ENABLED = "quiet_enabled"
        const val KEY_QUIET_START = "quiet_start"
        const val KEY_QUIET_END = "quiet_end"
        const val KEY_BACKFILL_DONE = "backfill_done"
        const val KEY_BACKFILL_SUMMARY = "backfill_summary"
        const val KEY_BACKFILL_DAYS = "backfill_days"
        const val KEY_THEME = "theme_preference"
        const val KEY_TWELVE_HOUR_REPAIR = "twelve_hour_sms_time_repair_done"
    }
}
