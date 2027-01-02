package dev.opencode.mobile.data.remote

import dev.opencode.mobile.data.remote.dto.ProjectDto
import dev.opencode.mobile.data.remote.dto.V2LocationInfoDto
import dev.opencode.mobile.data.remote.dto.V2ProjectDto
import dev.opencode.mobile.network.OpencodeHttpClient
import dev.opencode.mobile.network.applyDirectory
import dev.opencode.mobile.network.applyLocationDirectory
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter

class ProjectsApi private constructor(
    private val httpClient: ClientProvider,
) {
    constructor(httpClient: OpencodeHttpClient) : this(ClientProvider(httpClient::get))

    constructor(httpClient: HttpClient) : this(ClientProvider { httpClient })

    suspend fun listProjects(): List<ProjectDto> = httpClient.get().get("project").body()

    /** Asks for unarchived projects; servers before v2.0.27 ignore `archived` and list them all. */
    suspend fun listProjectsV2(): List<ProjectDto> =
        httpClient
            .get()
            .get("api/project") {
                parameter("archived", "false")
            }.body<List<V2ProjectDto>>()
            .map { ProjectDto(id = it.id, directory = it.canonical, vcs = it.vcs, time = it.time, name = it.name) }

    suspend fun getCurrentProject(directory: String? = null): ProjectDto =
        httpClient
            .get()
            .get("project/current") {
                applyDirectory(directory)
            }.body()

    suspend fun getCurrentProjectV2(directory: String? = null): ProjectDto = currentProjectFromLocation(locationV2(directory))

    /** `GET /api/location`: where [directory] runs and which project it belongs to (v2). */
    suspend fun locationV2(directory: String? = null): V2LocationInfoDto =
        httpClient
            .get()
            .get("api/location") {
                applyLocationDirectory(directory)
            }.requireSuccess()
            .body()

    companion object {
        /** The project a v2 location answer names; `canonical` is the main checkout every worktree shares. */
        fun currentProjectFromLocation(location: V2LocationInfoDto): ProjectDto {
            val project = requireNotNull(location.project)
            return ProjectDto(
                id = requireNotNull(project.id),
                worktree = project.canonical?.takeIf { it.isNotBlank() },
                directory = requireNotNull(project.directory),
            )
        }
    }

    private fun interface ClientProvider {
        fun get(): HttpClient
    }
}
