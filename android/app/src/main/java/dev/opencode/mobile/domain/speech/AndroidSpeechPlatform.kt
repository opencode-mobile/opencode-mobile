package dev.opencode.mobile.domain.speech

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import dev.opencode.mobile.ui.sessionchat.dictation.DictationSupport
import dev.opencode.mobile.ui.sessionchat.dictation.probeDictationSupport
import dev.opencode.voiceengine.VoiceEngine
import dev.opencode.voiceengine.VoiceEngineApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** The voice engine, made once on first use and only where [OnDeviceSpeechGate] passes. */
class AndroidSpeechEngineProvider(
    context: Context,
) : SpeechEngineProvider {
    private val app = context.applicationContext
    private val engine: VoiceEngineApi? by lazy { if (OnDeviceSpeechGate.isAvailable) VoiceEngine(app) else null }

    override fun engine(): VoiceEngineApi? = engine
}

/** Built-in dictation exists where the existing probe finds the system recogniser (API 33+). */
class AndroidBuiltInDictationProbe(
    context: Context,
) : BuiltInDictationProbe {
    private val app = context.applicationContext

    // The probe asks the recogniser on the main thread.
    override suspend fun available(): Boolean = withContext(Dispatchers.Main) { probeDictationSupport(app) != DictationSupport.Hidden }
}

/** Android's own judgement of the default network: Wi-Fi is usually unmetered, mobile data and hotspots are not. */
class AndroidUnmeteredNetworkWatcher(
    context: Context,
) : UnmeteredNetworkWatcher {
    private val connectivity = context.applicationContext.getSystemService(ConnectivityManager::class.java)

    override suspend fun awaitUnmetered() {
        val manager = connectivity ?: return
        callbackFlow {
            val callback =
                object : ConnectivityManager.NetworkCallback() {
                    override fun onCapabilitiesChanged(
                        network: Network,
                        capabilities: NetworkCapabilities,
                    ) {
                        trySend(
                            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) ||
                                (
                                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                                        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_TEMPORARILY_NOT_METERED)
                                ),
                        )
                    }
                }
            manager.registerDefaultNetworkCallback(callback)
            awaitClose { manager.unregisterNetworkCallback(callback) }
        }.first { it }
    }
}
