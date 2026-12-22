package dev.opencode.mobile.ui.main

import dev.opencode.mobile.domain.connection.ConnectionProfile
import dev.opencode.mobile.ui.sessionchat.SessionConnectionStatus
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServersSheetRepairTest {
    private val active = ConnectionProfile(baseUrl = "http://192.168.1.2:4096/", username = "opencode", id = "mini-id")

    @Test
    fun activeServerWhoseSignInFailed_offersRepair() {
        assertTrue(activeServerSignInFailed(active, SessionConnectionStatus.AuthFailed))
    }

    @Test
    fun otherLiveStates_doNotOfferRepair() {
        SessionConnectionStatus.entries
            .filter { it != SessionConnectionStatus.AuthFailed }
            .forEach { assertFalse(it.name, activeServerSignInFailed(active, it)) }
    }

    @Test
    fun noActiveServer_doesNotOfferRepair() {
        assertFalse(activeServerSignInFailed(null, SessionConnectionStatus.AuthFailed))
    }
}
