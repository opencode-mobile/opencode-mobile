package dev.opencode.mobile.domain.event

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The event layer fills [OpencodeEvent.directory] and [OpencodeEvent.projectId] from the envelope (design 5.3). */
class EventScopeTest {
    private val adapter = EventDomainAdapter(Json { ignoreUnknownKeys = true })

    @Test
    fun v1GlobalEnvelopeNamesTheDirectory() {
        val event =
            adapter.parseEvent(
                """{"directory":"/repo","payload":{"type":"session.updated","properties":{"info":{"id":"ses-1","title":"T"}}}}""",
            )!!

        assertEquals("/repo", event.directory)
    }

    @Test
    fun v1InstanceFrameNamesNoDirectoryOfItsOwn() {
        val event = adapter.parseEvent("""{"type":"session.updated","properties":{"info":{"id":"ses-1","title":"T"}}}""")!!

        assertNull(event.directory)
    }

    @Test
    fun v2LocationNamesDirectoryAndProject() {
        val event =
            adapter.parseEvent(
                """{"id":"evt_1","type":"session.renamed","location":{"directory":"/repo/wt","project":{"id":"prj_1"}},""" +
                    """"data":{"sessionID":"ses-1","title":"New"}}""",
            )!!

        assertEquals("/repo/wt", event.directory)
        assertEquals("prj_1", event.projectId)
        assertEquals("session.updated", event.type)
    }

    @Test
    fun aPayloadProjectIdWinsOverNothing() {
        val event =
            adapter.parseEvent(
                """{"id":"evt_2","type":"session.created","location":{"directory":"/repo"},"data":{"sessionID":"ses-2","projectID":"prj_2"}}""",
            )!!

        assertEquals("/repo", event.directory)
        assertEquals("prj_2", event.projectId)
    }
}
