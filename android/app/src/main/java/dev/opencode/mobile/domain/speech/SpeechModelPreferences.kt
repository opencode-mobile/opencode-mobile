package dev.opencode.mobile.domain.speech

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** What the person chose for dictation: the language they speak and the model on the card. Cleared by Clear All Data. */
interface SpeechModelPreferences {
    /** A short language code, or null to follow the device. */
    var spokenLanguage: String?

    var chosenModel: String?

    /** The person picked [chosenModel] themselves rather than leaving the app's automatic pick. */
    var picked: Boolean

    /** Languages whose no-model card got Not now in a composer: its mic opens Speech models instead. */
    var declinedSetup: Set<String>

    /** The "Try dictation" pill was closed or used, so it doesn't come back. */
    var inviteDismissed: Boolean

    fun clear()
}

/** Device-local: excluded from backup with the rest of the app's shared preferences that hold device state. */
@Singleton
class SharedSpeechModelPreferences
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : SpeechModelPreferences {
        private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        override var spokenLanguage: String?
            get() = prefs.getString(KEY_SPOKEN, null)
            set(value) = prefs.edit { putString(KEY_SPOKEN, value) }

        override var chosenModel: String?
            get() = prefs.getString(KEY_CHOSEN, null)
            set(value) = prefs.edit { putString(KEY_CHOSEN, value) }

        override var picked: Boolean
            get() = prefs.getBoolean(KEY_PICKED, false)
            set(value) = prefs.edit { putBoolean(KEY_PICKED, value) }

        override var declinedSetup: Set<String>
            get() = prefs.getStringSet(KEY_DECLINED_SETUP, null)?.toSet().orEmpty()
            set(value) = prefs.edit { putStringSet(KEY_DECLINED_SETUP, value.toSet()) }

        override var inviteDismissed: Boolean
            get() = prefs.getBoolean(KEY_INVITE_DISMISSED, false)
            set(value) = prefs.edit { putBoolean(KEY_INVITE_DISMISSED, value) }

        override fun clear() {
            prefs.edit { clear() }
        }

        private companion object {
            const val PREFS_NAME = "opencode_speech_models"
            const val KEY_SPOKEN = "spoken_language"
            const val KEY_CHOSEN = "chosen_model"
            const val KEY_PICKED = "picked"
            const val KEY_DECLINED_SETUP = "declined_setup"
            const val KEY_INVITE_DISMISSED = "invite_dismissed"
        }
    }
