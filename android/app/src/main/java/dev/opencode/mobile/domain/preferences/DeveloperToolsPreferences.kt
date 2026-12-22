package dev.opencode.mobile.domain.preferences

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Device-local Developer Tools choices (#1250). [pinInSettings] shows Developer Tools as the
 * first row of Settings, besides its row in About. Off until turned on.
 */
object DeveloperToolsPreferences {
    private const val PREFS_NAME = "opencode_developer_tools"
    private const val KEY_PIN_IN_SETTINGS = "pin_developer_tools_in_settings"

    var pinInSettings: Boolean by mutableStateOf(false)
        private set

    private var appContext: Context? = null

    fun initialize(context: Context) {
        appContext = context.applicationContext
        pinInSettings = prefs()?.getBoolean(KEY_PIN_IN_SETTINGS, false) == true
    }

    fun updatePinInSettings(value: Boolean) {
        pinInSettings = value
        prefs()?.edit()?.putBoolean(KEY_PIN_IN_SETTINGS, value)?.apply()
    }

    fun clear() {
        prefs()?.edit()?.remove(KEY_PIN_IN_SETTINGS)?.apply()
        pinInSettings = false
    }

    private fun prefs() = appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
