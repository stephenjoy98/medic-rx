package io.github.stephenjoy98.medicrx.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Which releases the updater offers: every build, stable ones, or stable ones with new features only. */
enum class UpdateFrequency { BETA, STABLE, STABLE_FEATURES }

/** App settings as StateFlows, saved in SharedPreferences. Call [init] once from the Application. */
object Prefs {
    private lateinit var prefs: SharedPreferences

    private val _theme = MutableStateFlow(ThemeMode.SYSTEM)
    val theme: StateFlow<ThemeMode> = _theme
    private val _dynamicColor = MutableStateFlow(true)
    val dynamicColor: StateFlow<Boolean> = _dynamicColor
    private val _expressive = MutableStateFlow(true)
    val expressive: StateFlow<Boolean> = _expressive

    // Updates (see update/Updater): off by default, as in heat-map; the sheet offers each new version instead.
    private val _autoUpdate = MutableStateFlow(false)
    val autoUpdate: StateFlow<Boolean> = _autoUpdate
    private val _updateWifiOnly = MutableStateFlow(true)
    val updateWifiOnly: StateFlow<Boolean> = _updateWifiOnly
    private val _updateFrequency = MutableStateFlow(UpdateFrequency.STABLE)
    val updateFrequency: StateFlow<UpdateFrequency> = _updateFrequency

    // Reminders (see remind/Reminders).
    private val _remindSoon = MutableStateFlow(true)
    val remindSoon: StateFlow<Boolean> = _remindSoon
    private val _soonDays = MutableStateFlow(60)
    /** How many days before its date a package counts as expiring soon, in the list and for the reminder. */
    val soonDays: StateFlow<Int> = _soonDays
    private val _remindExpired = MutableStateFlow(true)
    val remindExpired: StateFlow<Boolean> = _remindExpired
    private val _remindLow = MutableStateFlow(true)
    val remindLow: StateFlow<Boolean> = _remindLow
    private val _usualLow = MutableStateFlow("10")
    /** The low level a new package starts with, as typed. */
    val usualLow: StateFlow<String> = _usualLow
    private val _reminderTime = MutableStateFlow("09:00")
    val reminderTime: StateFlow<String> = _reminderTime
    private val _hideOnLock = MutableStateFlow(true)
    val hideOnLock: StateFlow<Boolean> = _hideOnLock

    private val _lookUp = MutableStateFlow(true)
    /** Whether barcodes and DINs may be looked up on the internet at all. */
    val lookUp: StateFlow<Boolean> = _lookUp

    val SOON_CHOICES = listOf(30, 60, 90)

    fun init(context: Context) {
        prefs = context.getSharedPreferences("medicrx", Context.MODE_PRIVATE)
        _theme.value = enumOr(prefs.getString("theme", null), ThemeMode.SYSTEM)
        _dynamicColor.value = prefs.getBoolean("dynamic_color", true)
        _expressive.value = prefs.getBoolean("expressive", true)
        _autoUpdate.value = prefs.getBoolean("auto_update", false)
        _updateWifiOnly.value = prefs.getBoolean("update_wifi_only", true)
        _updateFrequency.value = enumOr(prefs.getString("update_frequency", null), UpdateFrequency.STABLE)
        _remindSoon.value = prefs.getBoolean("remind_soon", true)
        _soonDays.value = prefs.getInt("soon_days", 60).takeIf { it in SOON_CHOICES } ?: 60
        _remindExpired.value = prefs.getBoolean("remind_expired", true)
        _remindLow.value = prefs.getBoolean("remind_low", true)
        _usualLow.value = prefs.getString("usual_low", null) ?: "10"
        _reminderTime.value = prefs.getString("reminder_time", null) ?: "09:00"
        _hideOnLock.value = prefs.getBoolean("hide_on_lock", true)
        _lookUp.value = prefs.getBoolean("look_up", true)
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, fallback: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: fallback

    fun setTheme(v: ThemeMode) { _theme.value = v; prefs.edit().putString("theme", v.name).apply() }
    fun setDynamicColor(v: Boolean) { _dynamicColor.value = v; prefs.edit().putBoolean("dynamic_color", v).apply() }
    fun setExpressive(v: Boolean) { _expressive.value = v; prefs.edit().putBoolean("expressive", v).apply() }
    fun setAutoUpdate(v: Boolean) { _autoUpdate.value = v; prefs.edit().putBoolean("auto_update", v).apply() }
    fun setUpdateWifiOnly(v: Boolean) { _updateWifiOnly.value = v; prefs.edit().putBoolean("update_wifi_only", v).apply() }
    fun setUpdateFrequency(v: UpdateFrequency) { _updateFrequency.value = v; prefs.edit().putString("update_frequency", v.name).apply() }
    fun setRemindSoon(v: Boolean) { _remindSoon.value = v; prefs.edit().putBoolean("remind_soon", v).apply() }
    fun setSoonDays(v: Int) { _soonDays.value = v; prefs.edit().putInt("soon_days", v).apply() }
    fun setRemindExpired(v: Boolean) { _remindExpired.value = v; prefs.edit().putBoolean("remind_expired", v).apply() }
    fun setRemindLow(v: Boolean) { _remindLow.value = v; prefs.edit().putBoolean("remind_low", v).apply() }
    fun setUsualLow(v: String) { _usualLow.value = v; prefs.edit().putString("usual_low", v).apply() }
    fun setReminderTime(v: String) { _reminderTime.value = v; prefs.edit().putString("reminder_time", v).apply() }
    fun setHideOnLock(v: Boolean) { _hideOnLock.value = v; prefs.edit().putBoolean("hide_on_lock", v).apply() }
    fun setLookUp(v: Boolean) { _lookUp.value = v; prefs.edit().putBoolean("look_up", v).apply() }

    /** Android's question about notifications was shown once, after the first save. */
    var askedNotifications: Boolean
        get() = prefs.getBoolean("asked_notifications", false)
        set(v) { prefs.edit().putBoolean("asked_notifications", v).apply() }

    /** The day (ISO) the daily check last ran. */
    var lastReminderDay: String?
        get() = prefs.getString("last_reminder_day", null)
        set(v) { prefs.edit().putString("last_reminder_day", v).apply() }

    /** The release (label + build) last announced in a notification, so each is announced once. */
    var lastUpdateNotified: String?
        get() = prefs.getString("update_notified", null)
        set(v) { prefs.edit().putString("update_notified", v).apply() }

    // "What's new": the version the user last saw, and whether this is the first run.
    var lastSeenVersion: String?
        get() = prefs.getString("last_seen_version", null)
        set(v) { prefs.edit().putString("last_seen_version", v).apply() }
}
