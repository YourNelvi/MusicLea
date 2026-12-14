package com.musiclea.app.data.update

import android.content.Context
import com.musiclea.app.domain.update.UpdateCheckInterval

/**
 * The update check's persisted state.
 *
 * It is three words and one timestamp: a preference file is enough, and nothing here needs to be
 * queried fast enough to deserve a database.
 */
class UpdatePreferences(context: Context) {

    private val preferences = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** How often the app may check on its own. */
    var interval: UpdateCheckInterval
        get() = UpdateCheckInterval.fromStorage(preferences.getString(KEY_INTERVAL, null))
        set(value) {
            preferences.edit().putString(KEY_INTERVAL, value.storageKey).apply()
        }

    /**
     * Whether the app is allowed to check for a new release.
     *
     * It is off until the user turns it on: the check reads a public GitHub repository, and this
     * one is private, so a check would only ever answer "there are no releases".
     */
    var enabled: Boolean
        get() = preferences.getBoolean(KEY_ENABLED, false)
        set(value) {
            preferences.edit().putBoolean(KEY_ENABLED, value).apply()
        }

    /**
     * When the last check answered something.
     *
     * Only a successful check is recorded: a network failure must not make the app wait a whole
     * interval before trying again.
     */
    var lastSuccessfulCheckEpochMs: Long
        get() = preferences.getLong(KEY_LAST_CHECK, 0L)
        set(value) {
            preferences.edit().putLong(KEY_LAST_CHECK, value).apply()
        }

    /**
     * The release the user sent away with "Later".
     *
     * Without this, a check that runs on every launch would greet the user with the same notice
     * every time they open the app until they update. A newer release clears it: the notice is
     * about that version.
     */
    var dismissedVersion: String?
        get() = preferences.getString(KEY_DISMISSED_VERSION, null)
        set(value) {
            preferences.edit().putString(KEY_DISMISSED_VERSION, value).apply()
        }

    private companion object {
        const val PREFS_NAME = "update_check_prefs"
        const val KEY_ENABLED = "enabled"
        const val KEY_LAST_CHECK = "last_successful_check_epoch_ms"
        const val KEY_INTERVAL = "check_interval"
        const val KEY_DISMISSED_VERSION = "dismissed_version"
    }
}
