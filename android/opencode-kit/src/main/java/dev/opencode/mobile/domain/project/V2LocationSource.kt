package dev.opencode.mobile.domain.project

import dev.opencode.mobile.data.remote.dto.V2LocationInfoDto

/**
 * Shared v2 `GET /api/location` answers, so project resolution and session lists send one
 * location call per directory and TTL (#1263). [fetch] reads the server when no fresh answer is
 * known. Throws [LocationUnavailable] when the server answered without a location.
 */
fun interface V2LocationSource {
    suspend fun location(
        directory: String,
        fetch: suspend () -> V2LocationInfoDto,
    ): V2LocationInfoDto

    /** The server answered without a location (an older server without the route). */
    class LocationUnavailable : IllegalStateException("location unavailable")
}
