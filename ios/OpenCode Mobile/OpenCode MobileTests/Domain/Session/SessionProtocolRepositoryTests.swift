import Foundation
import Testing
@testable import OpenCode_Mobile

@Suite(.serialized)
@MainActor
struct SessionProtocolRepositoryTests {
    @Test func v1ListSessionsUsesFlatArrayAndDirectoryQuery() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [
            .json(#"[{"id":"ses_1","title":"One","projectID":"proj","directory":"/repo","time":{"created":1,"updated":2}}]"#)
        ])
        let repository = makeSessionRepository(serverProtocol: .v1)

        let sessions = try await repository.listSessions(directory: "/repo")

        #expect(sessions.map(\.id) == ["ses_1"])
        let url = try #require(ProtocolRoutingURLProtocol.requests.first?.url)
        #expect(url.path.hasSuffix("/session"))
        #expect(queryValue(url, "directory") == "/repo")
        #expect(queryValue(url, "archived") == nil)
    }

    @Test func v2ListSessionsIncludesWorktreeSessionsOfTheSameProject() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [
            .json(#"{"directory":"/repo","project":{"id":"proj","directory":"/repo","canonical":"/repo"}}"#),
            .json(#"""
            {
              "data": [
                {
                  "id": "ses_worktree",
                  "title": "Add project sheet prototype",
                  "projectID": "proj",
                  "cost": 0,
                  "tokens": {"input": 0, "output": 0, "reasoning": 0, "cache": {"read": 0, "write": 0}},
                  "time": {"created": 3, "updated": 9},
                  "location": {"directory": "/worktrees/add-project-browse"}
                },
                {
                  "id": "ses_2",
                  "title": "Two",
                  "projectID": "proj",
                  "cost": 0,
                  "tokens": {"input": 1, "output": 2, "reasoning": 0, "cache": {"read": 0, "write": 0}},
                  "time": {"created": 1, "updated": 2},
                  "location": {"directory": "/repo"}
                }
              ],
              "cursor": {"previous": null, "next": null}
            }
            """#)
        ])
        let repository = makeSessionRepository(serverProtocol: .v2)

        let sessions = try await repository.listSessions(directory: "/repo")

        #expect(sessions.map(\.id) == ["ses_worktree", "ses_2"])
        #expect(sessions.first?.directory == "/worktrees/add-project-browse")
        let listed = try #require(ProtocolRoutingURLProtocol.requests.first { $0.url?.path.hasSuffix("/api/session") == true }?.url)
        #expect(queryValue(listed, "project") == "proj")
        #expect(queryValue(listed, "directory") == nil)
        #expect(queryValue(listed, "archived") == "false")
    }

    @Test func v2ListSessionsAcceptsUntitledSessions() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [
            .json(#"{"directory":"/home/example"}"#),
            .json(#"""
            {
              "data": [
                {
                  "id": "ses_untitled",
                  "projectID": "global",
                  "cost": 0,
                  "tokens": {"input": 0, "output": 0, "reasoning": 0, "cache": {"read": 0, "write": 0}},
                  "time": {"created": 1, "updated": 1},
                  "location": {"directory": "/home/example"},
                  "subpath": "home/example"
                },
                {
                  "id": "ses_titled",
                  "title": "What is OpenCode 2?",
                  "projectID": "global",
                  "cost": 0,
                  "tokens": {"input": 1, "output": 2, "reasoning": 0, "cache": {"read": 0, "write": 0}},
                  "time": {"created": 2, "updated": 3},
                  "location": {"directory": "/home/example"}
                }
              ],
              "cursor": {"previous": null, "next": null}
            }
            """#)
        ])
        let repository = makeSessionRepository(serverProtocol: .v2)

        let sessions = try await repository.listSessions(directory: "/home/example")

        #expect(sessions.map(\.id) == ["ses_untitled", "ses_titled"])
        #expect(sessions.map(\.title) == ["New Session", "What is OpenCode 2?"])
        #expect(sessions.first?.directory == "/home/example")
    }

    @Test func v2ActiveStatusesMapRunningToBusy() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [
            .json(#"{"data":{"ses_busy":{"type":"running"}},"watermarks":{}}"#)
        ])
        let repository = makeSessionRepository(serverProtocol: .v2)

        let statuses = try await repository.getAllSessionStatuses(directory: "/repo")

        let status = try #require(statuses.first)
        #expect(statuses.count == 1)
        #expect(status.sessionID == "ses_busy")
        #expect(status.raw["type"] == "busy")
        let url = try #require(ProtocolRoutingURLProtocol.requests.first?.url)
        #expect(url.path.hasSuffix("/api/session/active"))
    }

    @Test func v2RenamePostsRenameThenReloadsSession() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [
            .noContent,
            .json(sessionEnvelope(id: "ses_1", title: "Renamed"))
        ])
        let repository = makeSessionRepository(serverProtocol: .v2)

        let session = try await repository.updateSession(id: "ses_1", title: "Renamed", directory: "/repo")

        #expect(session.title == "Renamed")
        #expect(ProtocolRoutingURLProtocol.requests.count == 2)
        #expect(ProtocolRoutingURLProtocol.requests[0].httpMethod == "PATCH")
        #expect(ProtocolRoutingURLProtocol.requests[0].url?.path.hasSuffix("/api/session/ses_1") == true)
        #expect(ProtocolRoutingURLProtocol.bodies[0]?.contains(#""title":"Renamed""#) == true)
        #expect(ProtocolRoutingURLProtocol.requests[1].url?.path.hasSuffix("/api/session/ses_1") == true)
    }

    @Test func v2ForkPostsBeforeCursor() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [
            .json(sessionEnvelope(id: "ses_fork", title: "Fork", forkSourceID: "ses_1"))
        ])
        let repository = makeSessionRepository(serverProtocol: .v2)

        let forked = try await repository.forkSession(id: "ses_1", atMessageID: "msg_1")

        #expect(forked.id == "ses_fork")
        #expect(forked.parentID == nil)
        let request = try #require(ProtocolRoutingURLProtocol.requests.first)
        #expect(request.httpMethod == "POST")
        #expect(request.url?.path.hasSuffix("/api/session/ses_1/fork") == true)
        let body = try #require(ProtocolRoutingURLProtocol.bodies.first.flatMap { $0 })
        #expect(body.contains(#""before":"msg_1""#))
        #expect(!body.contains(#""boundary""#))
        #expect(!body.contains(#""type""#))
        #expect(!body.contains(#""messageID""#))
    }

    @Test func v2CreateSessionPostsTitleAndLocation() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [
            .json(sessionEnvelope(id: "ses_new", title: "Named")),
        ])
        let repository = makeSessionRepository(serverProtocol: .v2)

        let created = try await repository.createSession(parentID: nil, title: "Named", directory: "/repo")

        #expect(created.id == "ses_new")
        #expect(created.title == "Named")
        #expect(ProtocolRoutingURLProtocol.requests.count == 1)
        #expect(ProtocolRoutingURLProtocol.requests[0].url?.path.hasSuffix("/api/session") == true)
        let createBody = try #require(ProtocolRoutingURLProtocol.bodies[0])
        #expect(createBody.contains(#""title":"Named""#))
        let location = try #require(jsonObject(createBody)?["location"] as? [String: Any])
        #expect(location["directory"] as? String == "/repo")
        #expect(jsonObject(createBody)?["parentID"] == nil)
    }

    @Test func v2CreateSessionWithParentSendsParentIDWithoutLocation() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [
            .json(sessionEnvelope(id: "ses_child", title: "Child")),
        ])
        let repository = makeSessionRepository(serverProtocol: .v2)

        _ = try await repository.createSession(parentID: "ses_parent", title: "Child", directory: "/repo")

        let createBody = try #require(ProtocolRoutingURLProtocol.bodies[0])
        let body = try #require(jsonObject(createBody))
        #expect(body["parentID"] as? String == "ses_parent")
        #expect(body["location"] == nil)
    }

    @Test func v2CreateSessionAcceptsUntitledCreateResponse() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [
            .json(sessionEnvelope(id: "ses_new", title: nil))
        ])
        let repository = makeSessionRepository(serverProtocol: .v2)

        let created = try await repository.createSession(parentID: nil, title: nil, directory: "/repo")

        #expect(created.id == "ses_new")
        #expect(created.title == "New Session")
        #expect(created.directory == "/repo")
        #expect(ProtocolRoutingURLProtocol.requests.count == 1)
    }

    @Test func v2CreateSessionAcceptsUnwrappedCreateResponse() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [
            .json(sessionEnvelope(id: "ses_bare", title: nil, wrapInData: false))
        ])
        let repository = makeSessionRepository(serverProtocol: .v2)

        let created = try await repository.createSession(parentID: nil, title: nil, directory: "/repo")

        #expect(created.id == "ses_bare")
        #expect(created.title == "New Session")
    }

    @Test func v2DeleteSessionUsesApiPath() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [.noContent])
        let repository = makeSessionRepository(serverProtocol: .v2)

        let deleted = try await repository.deleteSession(id: "ses_1", directory: "/repo")

        #expect(deleted)
        let request = try #require(ProtocolRoutingURLProtocol.requests.first)
        #expect(request.httpMethod == "DELETE")
        #expect(request.url?.path.hasSuffix("/api/session/ses_1") == true)
    }

    @Test func v2ArchiveSessionPatchesArchivedThenReloadsSession() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [
            .noContent,
            .json(sessionEnvelope(id: "ses_1", title: "Done", archived: 7)),
        ])
        let repository = makeSessionRepository(serverProtocol: .v2)

        let session = try await repository.archiveSession(id: "ses_1", directory: "/repo")

        #expect(session.archivedAtEpochMs == 7)
        let requests = ProtocolRoutingURLProtocol.requests
        #expect(requests.count == 2)
        #expect(requests[0].httpMethod == "PATCH")
        #expect(requests[0].url?.path.hasSuffix("/api/session/ses_1") == true)
        #expect(queryValue(try #require(requests[0].url), "directory") == nil)
        let body = try #require(ProtocolRoutingURLProtocol.bodies[0])
        #expect(jsonObject(body)?["archived"] as? Bool == true)
        #expect(jsonObject(body)?.count == 1)
        #expect(requests[1].httpMethod == "GET")
        #expect(requests[1].url?.path.hasSuffix("/api/session/ses_1") == true)
    }

    @Test func v2ListArchivedSessionsListsTheProjectWithArchivedTrue() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [
            .json(#"{"directory":"/repo","project":{"id":"proj","directory":"/repo","canonical":"/repo"}}"#),
            .json("{\"data\":[\(sessionEnvelope(id: "ses_old", title: "Old", archived: 5, wrapInData: false))],\"cursor\":{\"previous\":null,\"next\":null}}"),
        ])
        let repository = makeSessionRepository(serverProtocol: .v2)

        let sessions = try await repository.listArchivedSessions(directory: "/repo")

        #expect(sessions.map(\.archivedAtEpochMs) == [5])
        let listed = try #require(ProtocolRoutingURLProtocol.requests.first { $0.url?.path.hasSuffix("/api/session") == true }?.url)
        #expect(queryValue(listed, "project") == "proj")
        #expect(queryValue(listed, "archived") == "true")
    }

    @Test func v2UnarchiveSessionPatchesArchivedFalseAndClearsLaggingReload() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [
            .noContent,
            .json(sessionEnvelope(id: "ses_1", title: "Done", archived: 7)),
        ])
        let repository = makeSessionRepository(serverProtocol: .v2)

        let session = try await repository.unarchiveSession(id: "ses_1", directory: "/repo")

        #expect(!session.isArchived)
        let requests = ProtocolRoutingURLProtocol.requests
        #expect(requests[0].httpMethod == "PATCH")
        #expect(requests[0].url?.path.hasSuffix("/api/session/ses_1") == true)
        let body = try #require(ProtocolRoutingURLProtocol.bodies[0])
        #expect(jsonObject(body)?["archived"] as? Bool == false)
    }

    @Test func v1ArchivedSessionsAreUnavailableWithoutARequest() async {
        ProtocolRoutingURLProtocol.reset(responses: [.json("[]")])
        let repository = makeSessionRepository(serverProtocol: .v1)

        await #expect(throws: (any Error).self) { try await repository.listArchivedSessions(directory: "/repo") }
        await #expect(throws: (any Error).self) { try await repository.unarchiveSession(id: "ses_1", directory: "/repo") }
        #expect(ProtocolRoutingURLProtocol.requests.isEmpty)
    }

    @Test func v2ArchiveSessionMarksArchivedWhenReloadLagsBehind() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [
            .noContent,
            .json(sessionEnvelope(id: "ses_1", title: "Done")),
        ])
        let repository = makeSessionRepository(serverProtocol: .v2)

        let session = try await repository.archiveSession(id: "ses_1", directory: "/repo")

        #expect(session.isArchived)
    }

    @Test func v2ArchiveSessionSurfacesServerFailure() async {
        ProtocolRoutingURLProtocol.reset(responses: [StubResponse(statusCode: 404, body: "Not Found")])
        let repository = makeSessionRepository(serverProtocol: .v2)

        await #expect(throws: SessionError.self) {
            _ = try await repository.archiveSession(id: "ses_1", directory: "/repo")
        }
    }

    @Test func probeV2FeaturesReadsOpenAPIContract() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [.json(V2ServerContractTests.document(patchBody: V2ServerContractTests.v21PatchBody))])
        let service = ConnectionProbeService(urlSession: makeURLSession())

        let supported = try await service.probeV2Features(connection: try #require(makeManager(serverProtocol: .v2).connection)).sessionArchive

        #expect(supported)
        #expect(ProtocolRoutingURLProtocol.requests.first?.url?.path.hasSuffix("/openapi.json") == true)
    }

    @Test func probeV2FeaturesOlderServerIsUnsupported() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [.json(V2ServerContractTests.document(patchBody: V2ServerContractTests.v20PatchBody))])
        let service = ConnectionProbeService(urlSession: makeURLSession())

        let supported = try await service.probeV2Features(connection: try #require(makeManager(serverProtocol: .v2).connection)).sessionArchive

        #expect(!supported)
    }

    @Test func probeV2FeaturesThrowsWhenContractIsMissing() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [StubResponse(statusCode: 404, body: "Not Found")])
        let service = ConnectionProbeService(urlSession: makeURLSession())
        let connection = try #require(makeManager(serverProtocol: .v2).connection)

        await #expect(throws: (any Error).self) {
            _ = try await service.probeV2Features(connection: connection)
        }
    }

    @Test func probeV2FeaturesLeavesUploadUnresolvedWhenInfoFails() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [
            .json(StreamedUploadContractTests.route),
            StubResponse(statusCode: 503, body: "Unavailable"),
        ])
        let service = ConnectionProbeService(urlSession: makeURLSession())

        let features = try await service.probeV2Features(connection: try #require(makeManager(serverProtocol: .v2).connection))

        #expect(!features.streamedUpload)
        #expect(features.uploadDirectoryUnread)
    }

    @Test func probeV2FeaturesInfoWithoutTmpIsAFinalAnswer() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [.json(StreamedUploadContractTests.route), .json("{}")])
        let service = ConnectionProbeService(urlSession: makeURLSession())

        let features = try await service.probeV2Features(connection: try #require(makeManager(serverProtocol: .v2).connection))

        #expect(!features.streamedUpload)
        #expect(!features.uploadDirectoryUnread)
    }

    @Test func v2ProjectCurrentUsesLocationDirectoryQuery() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [.json(#"{"directory":"/repo","project":{"id":"proj_1","directory":"/repo","canonical":"/repo"}}"#)])
        let manager = makeManager(serverProtocol: .v2)
        let repository = DefaultProjectRepository(
            api: ProjectsAPIClient(fixedConnection: try #require(manager.connection), urlSession: makeURLSession()),
            adapter: ProjectDomainAdapter(),
            activeConnectionManager: manager
        )

        let project = try await repository.getCurrentProject(directory: "/repo")

        #expect(project.id == "proj_1")
        #expect(project.worktree == "/repo")
        let url = try #require(ProtocolRoutingURLProtocol.requests.first?.url)
        #expect(url.path.hasSuffix("/api/location"))
        #expect(queryValue(url, "location[directory]") == "/repo")
        #expect(queryValue(url, "directory") == nil)
    }

    @Test func v2ListProjectsUsesApiProjectAndCanonical() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [
            .json(#"[{"id":"proj_2","canonical":"/Users/me/app","vcs":"git","time":{"created":1,"updated":1},"sandboxes":[]}]"#)
        ])
        let manager = makeManager(serverProtocol: .v2)
        let repository = DefaultProjectRepository(
            api: ProjectsAPIClient(fixedConnection: try #require(manager.connection), urlSession: makeURLSession()),
            adapter: ProjectDomainAdapter(),
            activeConnectionManager: manager
        )

        let projects = try await repository.listProjects()

        #expect(projects.map(\.id) == ["proj_2"])
        #expect(projects.map(\.worktree) == ["/Users/me/app"])
        #expect(projects.map(\.isRepository) == [true])
        let url = try #require(ProtocolRoutingURLProtocol.requests.first?.url)
        #expect(url.path.hasSuffix("/api/project"))
        #expect(queryValue(url, "archived") == "false")
    }

    @Test func v2ListProjectsMarksArchivedProjects() async throws {
        // Servers before v2.0.27 ignore `archived=false` and may still list archived projects.
        ProtocolRoutingURLProtocol.reset(responses: [
            .json(#"""
            [
              {"id":"gone","canonical":"/gone","vcs":"git","time":{"created":1,"updated":2,"active":3,"archived":4}},
              {"id":"live","canonical":"/live","vcs":"git","time":{"created":1,"updated":2,"active":3}},
              {"id":"bare","canonical":"/bare","vcs":"git"}
            ]
            """#)
        ])
        let repository = makeProjectRepository(serverProtocol: .v2)

        let projects = try await repository.listProjects()

        #expect(projects.map(\.isArchived) == [true, false, false])
    }

    @Test func v2ListProjectsCarriesActivityTime() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [
            .json(#"""
            [
              {"id":"a","canonical":"/a","time":{"created":1,"updated":20,"active":30}},
              {"id":"b","canonical":"/b","time":{"created":1,"updated":20}},
              {"id":"c","canonical":"/c"}
            ]
            """#)
        ])
        let repository = makeProjectRepository(serverProtocol: .v2)

        let projects = try await repository.listProjects()

        #expect(projects.map(\.activityAtEpochMs) == [30, 20, nil])
        #expect(projects.map(\.isRepository) == [false, false, false])
    }

    @Test func v2ListProjectsFallsBackToProjectWhenApiProjectIsTheWebUI() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [
            StubResponse(statusCode: 200, body: "<!doctype html><html><body>opencode</body></html>"),
            .json(#"""
            [
              {"id":"global","worktree":"/","time":{"created":1,"updated":2}},
              {"id":"proj_1","worktree":"/repo","vcs":"git","time":{"created":1,"updated":1712000000000,"initialized":3}}
            ]
            """#),
        ])
        let repository = makeProjectRepository(serverProtocol: .v2)

        let projects = try await repository.listProjects()

        #expect(projects.map(\.worktree) == ["/", "/repo"])
        #expect(projects.map(\.activityAtEpochMs) == [2, 1_712_000_000_000])
        #expect(projects.map(\.isRepository) == [false, true])
        #expect(ProtocolRoutingURLProtocol.requests.count == 2)
        #expect(ProtocolRoutingURLProtocol.requests[0].url?.path.hasSuffix("/api/project") == true)
        let fallback = try #require(ProtocolRoutingURLProtocol.requests[1].url)
        #expect(fallback.path.hasSuffix("/project"))
        #expect(!fallback.path.hasSuffix("/api/project"))
        #expect(queryValue(fallback, "archived") == nil)
    }

    @Test func v2ListProjectsFallsBackToProjectOnNotFound() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [
            StubResponse(statusCode: 404, body: "Not Found"),
            .json(#"[{"id":"proj_1","worktree":"/repo"}]"#),
        ])
        let repository = makeProjectRepository(serverProtocol: .v2)

        let projects = try await repository.listProjects()

        #expect(projects.map(\.worktree) == ["/repo"])
        #expect(projects.map(\.activityAtEpochMs) == [nil])
        #expect(ProtocolRoutingURLProtocol.requests.count == 2)
    }

    private func makeProjectRepository(serverProtocol: ServerProtocol) -> DefaultProjectRepository {
        let manager = makeManager(serverProtocol: serverProtocol)
        return DefaultProjectRepository(
            api: ProjectsAPIClient(fixedConnection: manager.connection!, urlSession: makeURLSession()),
            adapter: ProjectDomainAdapter(),
            activeConnectionManager: manager
        )
    }

    @Test func v1ListProjectsUsesProjectAndWorktree() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [.json(#"[{"id":"proj_1","worktree":"/repo","vcs":"git"}]"#)])
        let manager = makeManager(serverProtocol: .v1)
        let repository = DefaultProjectRepository(
            api: ProjectsAPIClient(fixedConnection: try #require(manager.connection), urlSession: makeURLSession()),
            adapter: ProjectDomainAdapter(),
            activeConnectionManager: manager
        )

        let projects = try await repository.listProjects()

        #expect(projects.map(\.worktree) == ["/repo"])
        let url = try #require(ProtocolRoutingURLProtocol.requests.first?.url)
        #expect(url.path.hasSuffix("/project"))
        #expect(!url.path.hasSuffix("/api/project"))
        #expect(queryValue(url, "archived") == nil)
        #expect(projects.map(\.isArchived) == [false])
    }

    @Test func v1ProjectCurrentKeepsDirectoryQuery() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [.json(#"{"id":"proj_1","worktree":"/repo"}"#)])
        let manager = makeManager(serverProtocol: .v1)
        let repository = DefaultProjectRepository(
            api: ProjectsAPIClient(fixedConnection: try #require(manager.connection), urlSession: makeURLSession()),
            adapter: ProjectDomainAdapter(),
            activeConnectionManager: manager
        )

        let project = try await repository.getCurrentProject(directory: "/repo")

        #expect(project.worktree == "/repo")
        let url = try #require(ProtocolRoutingURLProtocol.requests.first?.url)
        #expect(url.path.hasSuffix("/project/current"))
        #expect(queryValue(url, "directory") == "/repo")
        #expect(queryValue(url, "location[directory]") == nil)
    }

    @Test func v2ListSessionsFollowsCursorPages() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [
            .json(#"{"directory":"/repo","project":{"id":"p","directory":"/repo","canonical":"/repo"}}"#),
            .json(#"""
            {"data":[{"id":"ses_a","title":"A","projectID":"p","cost":0,"tokens":{"input":0,"output":0,"reasoning":0,"cache":{"read":0,"write":0}},"time":{"created":1,"updated":2},"location":{"directory":"/repo"}}],"cursor":{"previous":null,"next":"page-2"}}
            """#),
            .json(#"""
            {"data":[{"id":"ses_b","title":"B","projectID":"p","cost":0,"tokens":{"input":0,"output":0,"reasoning":0,"cache":{"read":0,"write":0}},"time":{"created":3,"updated":4},"location":{"directory":"/repo"}}],"cursor":{"previous":"page-2","next":null}}
            """#)
        ])
        let repository = makeSessionRepository(serverProtocol: .v2)

        let sessions = try await repository.listSessions(directory: "/repo")

        let listed = ProtocolRoutingURLProtocol.requests.filter { $0.url?.path.hasSuffix("/api/session") == true }
        #expect(sessions.map(\.id) == ["ses_a", "ses_b"])
        #expect(listed.count == 2)
        #expect(queryValue(try #require(listed[0].url), "cursor") == nil)
        #expect(queryValue(try #require(listed[1].url), "cursor") == "page-2")
        #expect(queryValue(try #require(listed[0].url), "project") == "p")
    }

    @Test func v2RootSessionsWindowAsksForOneNewestFirstPageOfRoots() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [
            .json(#"{"directory":"/repo","project":{"id":"p","directory":"/repo","canonical":"/repo"}}"#),
            .json(#"""
            {"data":[
              {"id":"ses_b","title":"B","projectID":"p","cost":0,"tokens":{"input":0,"output":0,"reasoning":0,"cache":{"read":0,"write":0}},"time":{"created":3,"updated":4},"location":{"directory":"/repo"}},
              {"id":"ses_a","title":"A","projectID":"p","cost":0,"tokens":{"input":0,"output":0,"reasoning":0,"cache":{"read":0,"write":0}},"time":{"created":1,"updated":2},"location":{"directory":"/repo"}}
            ],"cursor":{"previous":null,"next":"page-2"}}
            """#)
        ])
        let repository = makeSessionRepository(serverProtocol: .v2)

        let window = try await repository.listRootSessionsWindow(directory: "/repo", limit: 2)

        #expect(window.sessions.map(\.id) == ["ses_b", "ses_a"])
        // A full page may have more; the cursor is never followed (the server sends one on the last page too).
        #expect(window.hasMore)
        let listed = ProtocolRoutingURLProtocol.requests.filter { $0.url?.path.hasSuffix("/api/session") == true }
        #expect(listed.count == 1)
        let url = try #require(listed.first?.url)
        #expect(queryValue(url, "project") == "p")
        #expect(queryValue(url, "parentID") == "null")
        #expect(queryValue(url, "archived") == "false")
        #expect(queryValue(url, "order") == "desc")
        #expect(queryValue(url, "limit") == "2")
        #expect(queryValue(url, "cursor") == nil)
    }

    @Test func v2RootSessionsWindowShorterThanTheLimitHasNoMore() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [
            .json(#"{"directory":"/home/example"}"#),
            .json(#"""
            {"data":[{"id":"ses_a","title":"A","projectID":"global","cost":0,"tokens":{"input":0,"output":0,"reasoning":0,"cache":{"read":0,"write":0}},"time":{"created":1,"updated":2},"location":{"directory":"/home/example"}}],"cursor":{"previous":null,"next":"page-2"}}
            """#)
        ])
        let repository = makeSessionRepository(serverProtocol: .v2)

        let window = try await repository.listRootSessionsWindow(directory: "/home/example", limit: 50)

        #expect(window.sessions.map(\.id) == ["ses_a"])
        #expect(!window.hasMore)
        let url = try #require(ProtocolRoutingURLProtocol.requests.first { $0.url?.path.hasSuffix("/api/session") == true }?.url)
        #expect(queryValue(url, "project") == nil)
        #expect(queryValue(url, "limit") == "50")
    }

    @Test func v1RootSessionsWindowSendsRootsAndLimitAndCountsTheRawReply() async throws {
        // An older server ignores both parameters and lists children and archived sessions too.
        ProtocolRoutingURLProtocol.reset(responses: [
            .json(#"""
            [
              {"id":"ses_root","title":"Root","directory":"/repo","time":{"created":1,"updated":5}},
              {"id":"ses_child","title":"Child","parentID":"ses_root","directory":"/repo","time":{"created":1,"updated":4}},
              {"id":"ses_archived","title":"Old","directory":"/repo","time":{"created":1,"updated":3,"archived":9}}
            ]
            """#)
        ])
        let repository = makeSessionRepository(serverProtocol: .v1)

        let window = try await repository.listRootSessionsWindow(directory: "/repo", limit: 3)

        #expect(window.sessions.map(\.id) == ["ses_root"])
        #expect(window.children.map(\.id) == ["ses_child"])
        #expect(window.hasMore)
        let url = try #require(ProtocolRoutingURLProtocol.requests.first?.url)
        #expect(url.path.hasSuffix("/session"))
        #expect(queryValue(url, "directory") == "/repo")
        #expect(queryValue(url, "roots") == "true")
        #expect(queryValue(url, "limit") == "3")

        ProtocolRoutingURLProtocol.reset(responses: [
            .json(#"[{"id":"ses_root","title":"Root","directory":"/repo","time":{"created":1,"updated":5}}]"#)
        ])
        let short = try await repository.listRootSessionsWindow(directory: "/repo", limit: 50)
        #expect(!short.hasMore)
    }

    @Test func unknownProtocolProbesBeforeRoutingToV2() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [
            .json(#"{"directory":"/repo"}"#),
            .json(#"""
            {"data":[{"id":"ses_2","title":"Two","projectID":"p","cost":0,"tokens":{"input":0,"output":0,"reasoning":0,"cache":{"read":0,"write":0}},"time":{"created":1,"updated":2},"location":{"directory":"/repo"}}],"cursor":{"next":null}}
            """#)
        ])
        let manager = makeManager(serverProtocol: nil, probing: StubV2Probe())
        let repository = DefaultSessionRepository(
            api: SessionsAPIClient(connectionProvider: { manager.connection }, urlSession: makeURLSession()),
            adapter: SessionDomainAdapter(),
            activeConnectionManager: manager
        )

        let sessions = try await repository.listSessions(directory: "/repo")

        #expect(sessions.map(\.id) == ["ses_2"])
        #expect(manager.serverProtocol == .v2)
        let url = try #require(ProtocolRoutingURLProtocol.requests.first { $0.url?.path.hasSuffix("/api/session") == true }?.url)
        #expect(url.path.hasSuffix("/api/session"))
    }

    @Test func v2ListPermissionsUnwrapsEnvelopeAndMapsAction() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [
            .json(#"""
            {"data":[{
              "id":"per_1",
              "sessionID":"ses_1",
              "action":"edit",
              "resources":["src/a.kt"],
              "save":["src/*"],
              "source":{"type":"tool","messageID":"msg_1","id":"call_1"}
            }]}
            """#)
        ])
        let repository = makeSessionRepository(serverProtocol: .v2)

        let permissions = try await repository.listPendingPermissions(directory: "/repo")

        let permission = try #require(permissions.first)
        #expect(permission.id == "per_1")
        #expect(permission.permission == "edit")
        #expect(permission.patterns == ["src/a.kt"])
        #expect(permission.toolMessageID == "msg_1")
        #expect(permission.toolCallID == "call_1")
        let url = try #require(ProtocolRoutingURLProtocol.requests.first?.url)
        #expect(url.path.hasSuffix("/api/permission/request"))
        #expect(queryValue(url, "location[directory]") == "/repo")
    }

    @Test func v2RespondToPermissionPostsDecisionBody() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [.noContent])
        let repository = makeSessionRepository(serverProtocol: .v2)

        let ok = try await repository.respondToPermission(
            sessionID: "ses_1",
            permissionID: "per_1",
            decision: .allowOnce,
            directory: "/repo"
        )

        #expect(ok)
        let request = try #require(ProtocolRoutingURLProtocol.requests.first)
        #expect(request.httpMethod == "POST")
        #expect(request.url?.path.hasSuffix("/api/session/ses_1/permission/per_1/reply") == true)
        let body = try #require(ProtocolRoutingURLProtocol.bodies.first ?? nil)
        #expect(body.contains(#""decision":"once""#))
        #expect(!body.contains(#""reply""#))
    }

    @Test func v2RespondToPermissionDenyPostsRejectDecision() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [.noContent])
        let repository = makeSessionRepository(serverProtocol: .v2)

        let ok = try await repository.respondToPermission(
            sessionID: "ses_1",
            permissionID: "per_1",
            decision: .deny,
            directory: "/repo"
        )

        #expect(ok)
        let request = try #require(ProtocolRoutingURLProtocol.requests.first)
        #expect(request.httpMethod == "POST")
        #expect(request.url?.path.hasSuffix("/api/session/ses_1/permission/per_1/reply") == true)
        let body = try #require(ProtocolRoutingURLProtocol.bodies.first ?? nil)
        #expect(body.contains(#""decision":"reject""#))
        #expect(!body.contains(#""reply""#))
    }

    @Test func v2DenyWithNotePostsTrimmedMessage() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [.noContent])
        let repository = makeSessionRepository(serverProtocol: .v2)

        let ok = try await repository.respondToPermission(
            sessionID: "ses_1",
            permissionID: "per_1",
            decision: .deny,
            directory: "/repo",
            message: "  Run the tests with --watch=false instead\n"
        )

        #expect(ok)
        let request = try #require(ProtocolRoutingURLProtocol.requests.first)
        #expect(request.url?.path.hasSuffix("/api/session/ses_1/permission/per_1/reply") == true)
        let body = try #require(ProtocolRoutingURLProtocol.bodies.first ?? nil)
        let json = try #require(try JSONSerialization.jsonObject(with: Data(body.utf8)) as? [String: Any])
        #expect(json["decision"] as? String == "reject")
        #expect(json["message"] as? String == "Run the tests with --watch=false instead")
        #expect(json.keys.sorted() == ["decision", "message"])
    }

    @Test func v2DenyWithBlankNoteOmitsMessage() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [.noContent])
        let repository = makeSessionRepository(serverProtocol: .v2)

        _ = try await repository.respondToPermission(
            sessionID: "ses_1",
            permissionID: "per_1",
            decision: .deny,
            directory: "/repo",
            message: "   "
        )

        let body = try #require(ProtocolRoutingURLProtocol.bodies.first ?? nil)
        #expect(!body.contains("message"))
    }

    @Test func v1DenyWithNotePostsMessageOnReplyRoute() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [.noContent])
        let repository = makeSessionRepository(serverProtocol: .v1)

        let ok = try await repository.respondToPermission(
            sessionID: "ses_1",
            permissionID: "per_1",
            decision: .deny,
            directory: "/repo",
            message: "Use the staging config"
        )

        #expect(ok)
        let request = try #require(ProtocolRoutingURLProtocol.requests.first)
        let path = try #require(request.url?.path)
        #expect(path.hasSuffix("/permission/per_1/reply"))
        let body = try #require(ProtocolRoutingURLProtocol.bodies.first ?? nil)
        let json = try #require(try JSONSerialization.jsonObject(with: Data(body.utf8)) as? [String: Any])
        #expect(json["reply"] as? String == "reject")
        #expect(json["message"] as? String == "Use the staging config")
    }

    @Test func v1AllowIgnoresNoteAndPlainDenySendsNone() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [.noContent, .noContent])
        let repository = makeSessionRepository(serverProtocol: .v1)

        _ = try await repository.respondToPermission(
            sessionID: "ses_1",
            permissionID: "per_1",
            decision: .allowOnce,
            directory: "/repo",
            message: "Not a deny"
        )
        _ = try await repository.respondToPermission(
            sessionID: "ses_1",
            permissionID: "per_2",
            decision: .deny,
            directory: "/repo"
        )

        let bodies = ProtocolRoutingURLProtocol.bodies.compactMap { $0 }
        #expect(bodies.count == 2)
        #expect(bodies.allSatisfy { !$0.contains("message") })
    }

    @Test func v1RespondToPermissionPostsPermissionReplyPath() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [.noContent])
        let repository = makeSessionRepository(serverProtocol: .v1)

        let ok = try await repository.respondToPermission(
            sessionID: "ses_1",
            permissionID: "per_1",
            decision: .allowOnce,
            directory: "/repo"
        )

        #expect(ok)
        let request = try #require(ProtocolRoutingURLProtocol.requests.first)
        #expect(request.httpMethod == "POST")
        let path = try #require(request.url?.path)
        #expect(path.hasSuffix("/permission/per_1/reply"))
        #expect(!path.contains("/permissions/"))
        let body = try #require(ProtocolRoutingURLProtocol.bodies.first ?? nil)
        #expect(body.contains(#""reply":"once""#))
        #expect(!body.contains(#""response""#))
    }

    @Test func v2ListPendingQuestionsReadsForms() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [
            .json(#"""
            {
              "data": [{
                "id": "frm_1",
                "sessionID": "ses_1",
                "title": "Task type",
                "fields": [{
                  "key": "q0",
                  "title": "Task type",
                  "description": "What would you like to work on?",
                  "options": [{"value": "Code changes", "label": "Code changes"}],
                  "custom": true
                }]
              }]
            }
            """#)
        ])
        let repository = makeSessionRepository(serverProtocol: .v2)

        let questions = try await repository.listPendingQuestions(directory: "/repo")

        #expect(questions.map(\.id) == ["frm_1"])
        let question = try #require(questions.first?.questions.first)
        #expect(question.question == "What would you like to work on?")
        #expect(ProtocolRoutingURLProtocol.requests.count == 1)
        #expect(ProtocolRoutingURLProtocol.requests[0].url?.path.hasSuffix("/api/form") == true)
        #expect(ProtocolRoutingURLProtocol.requests[0].url?.path.contains("/api/question/request") != true)
    }

    @Test func v2ReplyToFormUsesFieldKeysAndOptionValues() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [.noContent])
        let repository = makeSessionRepository(serverProtocol: .v2)
        let questions = [
            QuestionInfo(
                question: "Allow OpenCode to search the web for up-to-date information?",
                header: "Web Search",
                options: [
                    QuestionOption(
                        label: "Allow search via Exa, Firecrawl, Parallel, Tavily",
                        description: "",
                        value: "allow"
                    ),
                ],
                multiple: false,
                custom: false,
                fieldKey: "choice"
            ),
        ]

        let ok = try await repository.replyToQuestion(
            questionID: "frm_1",
            answers: [["Allow search via Exa, Firecrawl, Parallel, Tavily"]],
            directory: "/repo",
            sessionID: "ses_1",
            questions: questions
        )

        #expect(ok)
        let request = try #require(ProtocolRoutingURLProtocol.requests.first)
        #expect(request.url?.path.hasSuffix("/api/session/ses_1/form/frm_1/reply") == true)
        let body = try #require(ProtocolRoutingURLProtocol.bodies.first.flatMap { $0 })
        #expect(body.contains(#""choice""#))
        #expect(body.contains(#""allow""#))
        #expect(!body.contains(#""q0""#))
    }

    @Test func v2AbortSessionPostsInterrupt() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [.noContent])
        let repository = makeSessionRepository(serverProtocol: .v2)

        let ok = try await repository.abortSession(id: "ses_1", directory: "/repo")

        #expect(ok)
        let request = try #require(ProtocolRoutingURLProtocol.requests.first)
        #expect(request.httpMethod == "POST")
        #expect(request.url?.path.hasSuffix("/api/session/ses_1/interrupt") == true)
        // Input steered in during the run starts once the stop settles instead of staying parked.
        #expect(queryValue(try #require(request.url), "resume") == "true")
    }

    @Test func v1AbortSessionPostsAbortWithoutResume() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [.json("true")])
        let repository = makeSessionRepository(serverProtocol: .v1)

        _ = try await repository.abortSession(id: "ses_1", directory: "/repo")

        let request = try #require(ProtocolRoutingURLProtocol.requests.first)
        let url = try #require(request.url)
        #expect(request.httpMethod == "POST")
        #expect(url.path.hasSuffix("/session/ses_1/abort"))
        #expect(queryValue(url, "resume") == nil)
    }

    @Test func v2SummarizeSessionPostsCompactWithSteerDelivery() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [.noContent])
        let repository = makeSessionRepository(serverProtocol: .v2)

        let ok = try await repository.summarizeSession(id: "ses_1", providerID: "openai", modelID: "gpt-4.1")

        #expect(ok)
        let request = try #require(ProtocolRoutingURLProtocol.requests.first)
        #expect(request.httpMethod == "POST")
        #expect(request.url?.path.hasSuffix("/api/session/ses_1/compact") == true)
        let body = try #require(ProtocolRoutingURLProtocol.bodies.first.flatMap { $0 })
        #expect(body.contains("\"delivery\":\"steer\""))
    }

    @Test func v2CompactSessionIsEnqueued() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [.noContent])
        let repository = makeSessionRepository(serverProtocol: .v2)

        let start = try await repository.compactSession(id: "ses_1", providerID: "openai", modelID: "gpt-4.1")

        #expect(start == .enqueued)
        #expect(ProtocolRoutingURLProtocol.requests.first?.url?.path.hasSuffix("/api/session/ses_1/compact") == true)
    }

    @Test func v1CompactSessionIsFinishedWhenSummarizeReturns() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [.json("true")])
        let repository = makeSessionRepository(serverProtocol: .v1)

        let start = try await repository.compactSession(id: "ses_1", providerID: "openai", modelID: "gpt-4.1")

        #expect(start == .finished)
        #expect(ProtocolRoutingURLProtocol.requests.first?.url?.path.hasSuffix("/session/ses_1/summarize") == true)
    }

    @Test func v2RevertSessionStagesWithMessageAndFiles() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [.noContent])
        let repository = makeSessionRepository(serverProtocol: .v2)

        let ok = try await repository.revertSession(id: "ses_1", messageID: "msg_9", partID: "part_2")

        #expect(ok)
        let request = try #require(ProtocolRoutingURLProtocol.requests.first)
        #expect(request.url?.path.hasSuffix("/api/session/ses_1/revert/stage") == true)
        let body = try #require(ProtocolRoutingURLProtocol.bodies.first.flatMap { $0 })
        #expect(body.contains("\"messageID\":\"msg_9\""))
        #expect(!body.contains("\"partID\""))
        #expect(body.contains("\"files\":true"))
    }

    @Test func v2UnrevertSessionClearsStagedRevert() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [.noContent])
        let repository = makeSessionRepository(serverProtocol: .v2)

        let ok = try await repository.unrevertSession(id: "ses_1")

        #expect(ok)
        let request = try #require(ProtocolRoutingURLProtocol.requests.first)
        #expect(request.httpMethod == "DELETE")
        #expect(request.url?.path.hasSuffix("/api/session/ses_1/revert") == true)
    }

    @Test func v2CommitRevertPostsCommitWithoutBody() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [.noContent])
        let repository = makeSessionRepository(serverProtocol: .v2)

        let ok = try await repository.commitRevert(id: "ses_1")

        #expect(ok)
        let request = try #require(ProtocolRoutingURLProtocol.requests.first)
        #expect(request.httpMethod == "POST")
        #expect(request.url?.path.hasSuffix("/api/session/ses_1/revert/commit") == true)
        #expect((ProtocolRoutingURLProtocol.bodies.first.flatMap { $0 } ?? "").isEmpty)
    }

    @Test func v1CommitRevertSendsNoRequest() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [.json("{}")])
        let repository = makeSessionRepository(serverProtocol: .v1)

        let ok = try await repository.commitRevert(id: "ses_1")

        #expect(ok)
        #expect(ProtocolRoutingURLProtocol.requests.isEmpty)
    }

    @Test func v2ListSessionTodosSkipsRestAndSignalsUnavailable() async {
        ProtocolRoutingURLProtocol.reset(responses: [.json("[]")])
        let repository = makeSessionRepository(serverProtocol: .v2)

        await #expect(throws: SessionError.http(statusCode: 404, message: "Todos REST is unavailable on v2")) {
            _ = try await repository.listSessionTodos(id: "ses_1", directory: "/repo")
        }
        #expect(ProtocolRoutingURLProtocol.requests.isEmpty)
    }

    @Test func v2GetVcsInfoUnwrapsBranchEnvelope() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [
            .json(#"""
            {
              "location":{"directory":"/repo","project":{"id":"p","directory":"/repo","canonical":"/repo"}},
              "data":{"branch":{"current":"feature/review","default":"main"}}
            }
            """#)
        ])
        let repository = makeSessionRepository(serverProtocol: .v2)

        let info = try await repository.getVcsInfo(directory: "/repo")

        #expect(info.currentBranch == "feature/review")
        #expect(info.defaultBranch == "main")
        let url = try #require(ProtocolRoutingURLProtocol.requests.first?.url)
        #expect(url.path.hasSuffix("/api/vcs"))
        #expect(queryValue(url, "location[directory]") == "/repo")
    }

    @Test func v2GetVcsDiffMapsGitModeToWorking() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [
            .json(#"""
            {
              "location":{"directory":"/repo","project":{"id":"p","directory":"/repo","canonical":"/repo"}},
              "data":[{"file":"App.kt","patch":"@@","additions":1,"deletions":0,"status":"modified"}]
            }
            """#)
        ])
        let repository = makeSessionRepository(serverProtocol: .v2)

        let files = try await repository.getVcsDiff(mode: .workingTree, directory: "/repo", context: 12)

        #expect(files.map(\.path) == ["App.kt"])
        let url = try #require(ProtocolRoutingURLProtocol.requests.first?.url)
        #expect(url.path.hasSuffix("/api/vcs/diff"))
        #expect(queryValue(url, "mode") == "working")
        #expect(queryValue(url, "context") == "12")
        #expect(queryValue(url, "location[directory]") == "/repo")
    }

    @Test func v2GetSessionDiffReadsTurnFromUserMessage() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [
            .json(#"{"data":[{"file":"App.kt","patch":"@@","additions":2,"deletions":1,"status":"modified"}]}"#)
        ])
        let repository = makeSessionRepository(serverProtocol: .v2)

        let files = try await repository.getSessionDiff(id: "ses-1", messageID: "msg-1", directory: "/repo")

        #expect(files.map(\.path) == ["App.kt"])
        #expect(files.first?.additions == 2)
        let url = try #require(ProtocolRoutingURLProtocol.requests.first?.url)
        #expect(url.path.hasSuffix("/api/session/ses-1/diff"))
        #expect(queryValue(url, "from") == "msg-1")
        #expect(queryValue(url, "context") == "12")
    }

    @Test func v2GetSessionDiffMissingRouteIsHTTP404() async {
        ProtocolRoutingURLProtocol.reset(responses: [StubResponse(statusCode: 404, body: "Not Found")])
        let repository = makeSessionRepository(serverProtocol: .v2)

        do {
            _ = try await repository.getSessionDiff(id: "ses-1", messageID: "msg-1", directory: "/repo")
            Issue.record("expected HTTP 404")
        } catch let SessionError.http(statusCode, _) {
            #expect(statusCode == 404)
        } catch {
            Issue.record("unexpected error \(error)")
        }
    }

    @Test func v1ListCommandsAcceptsObjectTemplate() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [
            .json(
                #"""
                [
                  {"name":"init","description":"Setup","source":"command","template":"do init"},
                  {"name":"firebase:firebase_init","description":"Init Firebase","source":"mcp","template":{}}
                ]
                """#
            ),
        ])
        let manager = makeManager(serverProtocol: .v1)
        let repository = DefaultCommandRepository(
            api: CommandsAPIClient(connectionProvider: { manager.connection }, urlSession: makeURLSession()),
            adapter: CommandDomainAdapter(),
            activeConnectionManager: manager
        )

        let commands = try await repository.listCommands(directory: "/repo")

        #expect(commands.map(\.name) == ["init", "firebase:firebase_init"])
        #expect(commands[0].template == "do init")
        #expect(commands[1].template == nil)
        #expect(commands[1].source == .mcp)
    }

    @Test func v2ListCommandsUnwrapsLocationEnvelope() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [
            .json(#"{"data":[{"name":"init","template":"do init","description":"Setup"}]}"#)
        ])
        let manager = makeManager(serverProtocol: .v2)
        let repository = DefaultCommandRepository(
            api: CommandsAPIClient(connectionProvider: { manager.connection }, urlSession: makeURLSession()),
            adapter: CommandDomainAdapter(),
            activeConnectionManager: manager
        )

        let commands = try await repository.listCommands(directory: "/repo")

        #expect(commands.map(\.name) == ["init"])
        #expect(commands.first?.description == "Setup")
        let urls = ProtocolRoutingURLProtocol.requests.compactMap(\.url)
        #expect(urls.contains { $0.path.hasSuffix("/api/command") })
        #expect(urls.contains { $0.path.hasSuffix("/api/skill") })
        let commandURL = try #require(urls.first { $0.path.hasSuffix("/api/command") })
        #expect(queryValue(commandURL, "location[directory]") == "/repo")
    }

    @Test func v2ListCommandsMergesSkillsFromSkillEndpoint() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [
            .json(#"{"data":[{"name":"init","template":"do init","description":"Setup"}]}"#),
            .json(#"{"data":[{"name":"prototype","description":"A skill","location":"/skills/prototype/SKILL.md","content":"Do it"}]}"#),
        ])
        let manager = makeManager(serverProtocol: .v2)
        let repository = DefaultCommandRepository(
            api: CommandsAPIClient(connectionProvider: { manager.connection }, urlSession: makeURLSession()),
            adapter: CommandDomainAdapter(),
            activeConnectionManager: manager
        )

        let commands = try await repository.listCommands(directory: "/repo")

        #expect(commands.map(\.name) == ["init", "prototype"])
        #expect(commands[0].source == .command)
        #expect(commands[1].source == .skill)
    }

    @Test func v2RunCommandPostsModelFilesAndDeliveryWithoutDirectory() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [.noContent])
        let manager = makeManager(serverProtocol: .v2)
        let repository = DefaultCommandRepository(
            api: CommandsAPIClient(connectionProvider: { manager.connection }, urlSession: makeURLSession()),
            adapter: CommandDomainAdapter(),
            activeConnectionManager: manager
        )

        try await repository.runCommand(
            sessionID: "ses_1",
            options: CommandRunOptions(command: "init", arguments: "now"),
            directory: "/repo"
        )

        let request = try #require(ProtocolRoutingURLProtocol.requests.first)
        #expect(request.httpMethod == "POST")
        #expect(request.url?.path.hasSuffix("/api/session/ses_1/command") == true)
        let body = try #require(ProtocolRoutingURLProtocol.bodies.first.flatMap { $0 })
        #expect(body.contains(#""name":"init""#))
        #expect(body.contains(#""text":"now""#))
        #expect(body.contains(#""delivery":"steer""#))
        #expect(!body.contains(#""command""#))
        #expect(!body.contains(#""arguments""#))
        #expect(!body.contains(#""parts""#))
        #expect(queryValue(try #require(request.url), "directory") == nil)
        #expect(queryValue(try #require(request.url), "location[directory]") == nil)
    }

    @Test func v2RunCommandSwitchesAgentAndModelBeforeCommand() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [
            .json(#"{"data":{"id":"ses_1","agent":"plan"}}"#),
            .noContent,
            .noContent,
            .noContent
        ])
        let manager = makeManager(serverProtocol: .v2)
        let session = makeURLSession()
        let repository = DefaultCommandRepository(
            api: CommandsAPIClient(connectionProvider: { manager.connection }, urlSession: session),
            adapter: CommandDomainAdapter(),
            messages: MessagesAPIClient(connectionProvider: { manager.connection }, urlSession: session),
            activeConnectionManager: manager
        )

        try await repository.runCommand(
            sessionID: "ses_1",
            options: CommandRunOptions(
                command: "init",
                arguments: "",
                model: PromptModelSelection(providerID: "openai", modelID: "gpt-4"),
                variant: "high",
                mode: "build"
            ),
            directory: "/repo"
        )

        #expect(ProtocolRoutingURLProtocol.requests.count == 4)
        #expect(ProtocolRoutingURLProtocol.requests[0].httpMethod == "GET")
        #expect(ProtocolRoutingURLProtocol.requests[0].url?.path.hasSuffix("/api/session/ses_1") == true)
        #expect(ProtocolRoutingURLProtocol.requests[1].url?.path.hasSuffix("/api/session/ses_1/agent") == true)
        #expect(ProtocolRoutingURLProtocol.bodies[1]?.contains(#""agent":"build""#) == true)
        #expect(ProtocolRoutingURLProtocol.requests[2].url?.path.hasSuffix("/api/session/ses_1/model") == true)
        #expect(ProtocolRoutingURLProtocol.bodies[2]?.contains(#""id":"gpt-4""#) == true)
        #expect(ProtocolRoutingURLProtocol.bodies[2]?.contains(#""providerID":"openai""#) == true)
        #expect(ProtocolRoutingURLProtocol.requests[3].url?.path.hasSuffix("/api/session/ses_1/command") == true)
        #expect(ProtocolRoutingURLProtocol.bodies[3]?.contains(#""name":"init""#) == true)
        #expect(ProtocolRoutingURLProtocol.bodies[3]?.contains(#""text":"""#) == true)
        #expect(ProtocolRoutingURLProtocol.bodies[3]?.contains(#""agent""#) == false)
        #expect(ProtocolRoutingURLProtocol.bodies[3]?.contains(#""model""#) == false)
    }

    @Test func v2RunCommandSessionAlreadyOnAgentAndModelPostsOnlyCommand() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [
            .json(#"{"data":{"id":"ses_1","agent":"build","model":{"id":"gpt-4","providerID":"openai","variant":"high"}}}"#),
            .noContent
        ])
        let manager = makeManager(serverProtocol: .v2)
        let session = makeURLSession()
        let repository = DefaultCommandRepository(
            api: CommandsAPIClient(connectionProvider: { manager.connection }, urlSession: session),
            adapter: CommandDomainAdapter(),
            messages: MessagesAPIClient(connectionProvider: { manager.connection }, urlSession: session),
            activeConnectionManager: manager
        )

        try await repository.runCommand(
            sessionID: "ses_1",
            options: CommandRunOptions(
                command: "init",
                arguments: "",
                model: PromptModelSelection(providerID: "openai", modelID: "gpt-4"),
                variant: "high",
                mode: "build"
            ),
            directory: "/repo"
        )

        #expect(ProtocolRoutingURLProtocol.requests.map { "\($0.httpMethod ?? "") \($0.url?.path ?? "")" } == [
            "GET /api/session/ses_1",
            "POST /api/session/ses_1/command"
        ])
    }

    @Test func v2ListAgentsMapsIdAndFiltersPrimary() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [
            .json(#"""
            {"data":[
              {"id":"build","mode":"primary","hidden":false,"description":"Primary"},
              {"id":"explore","mode":"subagent","hidden":false,"description":"Explorer"}
            ]}
            """#)
        ])
        let manager = makeManager(serverProtocol: .v2)
        let repository = DefaultAgentRepository(
            api: AgentsAPIClient(connectionProvider: { manager.connection }, urlSession: makeURLSession()),
            adapter: AgentDomainAdapter(),
            activeConnectionManager: manager
        )

        let agents = try await repository.listMentionableAgents(directory: "/repo")

        #expect(agents.map(\.name) == ["explore"])
        #expect(agents.first?.description == "Explorer")
        let url = try #require(ProtocolRoutingURLProtocol.requests.first?.url)
        #expect(url.path.hasSuffix("/api/agent"))
        #expect(queryValue(url, "location[directory]") == "/repo")
    }

    @Test func v2ListSelectableAgentsMapsIdAndKeepsPrimary() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [
            .json(#"""
            {"data":[
              {"id":"build","mode":"primary","hidden":false,"description":"Primary"},
              {"id":"review","mode":"all","hidden":false,"description":"Reviews work"},
              {"id":"title","mode":"primary","hidden":true,"description":"Hidden"},
              {"id":"explore","mode":"subagent","hidden":false,"description":"Explorer"}
            ]}
            """#)
        ])
        let manager = makeManager(serverProtocol: .v2)
        let repository = DefaultAgentRepository(
            api: AgentsAPIClient(connectionProvider: { manager.connection }, urlSession: makeURLSession()),
            adapter: AgentDomainAdapter(),
            activeConnectionManager: manager
        )

        let agents = try await repository.listSelectableAgents(directory: "/repo")

        #expect(agents.map(\.id) == ["build", "review"])
        #expect(agents.map(\.displayName) == ["Build", "Review"])
        let url = try #require(ProtocolRoutingURLProtocol.requests.first?.url)
        #expect(url.path.hasSuffix("/api/agent"))
        #expect(queryValue(url, "location[directory]") == "/repo")
    }

    @Test func v2ListModelOptionsJoinsProviderAndModelLists() async throws {
        // The three catalog reads run concurrently, so answers are routed by path, not order.
        ProtocolRoutingURLProtocol.reset(responses: [], byPathSuffix: [
            "/api/provider": .json(#"{"data":[{"id":"anthropic","name":"Anthropic","disabled":false}]}"#),
            "/api/model": .json(#"""
            {"data":[{
              "id":"claude-sonnet",
              "providerID":"anthropic",
              "name":"Claude Sonnet",
              "enabled":true,
              "status":"active",
              "variants":[{"id":"high"},{"id":"low"}],
              "capabilities":{"tools":true,"input":["text","image"]},
              "limit":{"context":200000,"output":8192}
            }]}
            """#),
            "/api/model/default": .json(#"""
            {"location":{"directory":"/repo"},"data":{
              "id":"claude-sonnet",
              "modelID":"claude-sonnet",
              "providerID":"anthropic",
              "name":"Claude Sonnet",
              "enabled":true,
              "status":"active"
            }}
            """#)
        ])
        let manager = makeManager(serverProtocol: .v2)
        let repository = DefaultModelRepository(
            api: ModelsAPIClient(connectionProvider: { manager.connection }, urlSession: makeURLSession()),
            adapter: ModelDomainAdapter(),
            activeConnectionManager: manager
        )

        let catalog = try await repository.listModelOptions(directory: "/repo")

        let option = try #require(catalog.options.first)
        #expect(catalog.options.count == 1)
        #expect(option.providerID == "anthropic")
        #expect(option.providerName == "Anthropic")
        #expect(option.modelID == "claude-sonnet")
        #expect(option.variants == ["high", "low"])
        #expect(option.supportsImageInput)
        #expect(!option.supportsPdfInput)
        #expect(catalog.serverDefault?.modelID == "claude-sonnet")
        let requests = ProtocolRoutingURLProtocol.requests
        #expect(requests.count == 3)
        #expect(Set(requests.compactMap { $0.url?.path.split(separator: "/api/").last.map(String.init) }) == ["provider", "model", "model/default"])
        for request in requests {
            #expect(queryValue(try #require(request.url), "location[directory]") == "/repo")
        }
    }

    @Test func v1SearchSessionsSendsSearchAndRootsThenFiltersLocally() async throws {
        // An older server ignores the parameters and lists everything.
        ProtocolRoutingURLProtocol.reset(responses: [
            .json(#"""
            [
              {"id":"ses_match","title":"Fix Search bar","directory":"/repo","time":{"created":1,"updated":5}},
              {"id":"ses_other","title":"Refactor","directory":"/repo","time":{"created":1,"updated":4}},
              {"id":"ses_child","title":"search subtask","parentID":"ses_match","directory":"/repo","time":{"created":1,"updated":3}},
              {"id":"ses_archived","title":"Old search","directory":"/repo","time":{"created":1,"updated":2,"archived":9}}
            ]
            """#)
        ])
        let repository = makeSessionRepository(serverProtocol: .v1)

        let sessions = try await repository.searchSessions(query: "  search ", directory: "/repo")

        #expect(sessions.map(\.id) == ["ses_match"])
        let url = try #require(ProtocolRoutingURLProtocol.requests.first?.url)
        #expect(url.path.hasSuffix("/session"))
        #expect(queryValue(url, "directory") == "/repo")
        #expect(queryValue(url, "search") == "search")
        #expect(queryValue(url, "roots") == "true")
    }

    @Test func v2SearchSessionsUsesListScopeWithSearchRootsAndUnarchived() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [
            .json(#"{"directory":"/repo","project":{"id":"proj","directory":"/repo","canonical":"/repo"}}"#),
            .json(#"""
            {
              "data": [
                {
                  "id": "ses_match",
                  "title": "Search on Home",
                  "projectID": "proj",
                  "cost": 0,
                  "tokens": {"input": 0, "output": 0, "reasoning": 0, "cache": {"read": 0, "write": 0}},
                  "time": {"created": 1, "updated": 9},
                  "location": {"directory": "/worktrees/search"}
                },
                {
                  "id": "ses_other",
                  "title": "Unrelated",
                  "projectID": "proj",
                  "cost": 0,
                  "tokens": {"input": 0, "output": 0, "reasoning": 0, "cache": {"read": 0, "write": 0}},
                  "time": {"created": 1, "updated": 8},
                  "location": {"directory": "/repo"}
                }
              ],
              "cursor": {"previous": null, "next": null}
            }
            """#)
        ])
        let repository = makeSessionRepository(serverProtocol: .v2)

        let sessions = try await repository.searchSessions(query: "search", directory: "/repo")

        #expect(sessions.map(\.id) == ["ses_match"])
        #expect(sessions.first?.directory == "/worktrees/search")
        let listed = try #require(ProtocolRoutingURLProtocol.requests.first { $0.url?.path.hasSuffix("/api/session") == true }?.url)
        #expect(queryValue(listed, "project") == "proj")
        #expect(queryValue(listed, "directory") == nil)
        #expect(queryValue(listed, "search") == "search")
        #expect(queryValue(listed, "parentID") == "null")
        #expect(queryValue(listed, "archived") == "false")
    }

    @Test func v2SearchSessionsOutsideAProjectSearchesTheDirectory() async throws {
        ProtocolRoutingURLProtocol.reset(responses: [
            .json(#"{"directory":"/home/example"}"#),
            .json(#"{"data": [], "cursor": {"previous": null, "next": null}}"#)
        ])
        let repository = makeSessionRepository(serverProtocol: .v2)

        let sessions = try await repository.searchSessions(query: "notes", directory: "/home/example")

        #expect(sessions.isEmpty)
        let listed = try #require(ProtocolRoutingURLProtocol.requests.first { $0.url?.path.hasSuffix("/api/session") == true }?.url)
        #expect(queryValue(listed, "project") == nil)
        #expect(queryValue(listed, "search") == "notes")
        #expect(queryValue(listed, "parentID") == "null")
    }

    // MARK: - Helpers

    private func makeManager(serverProtocol: ServerProtocol?, probing: (any ConnectionProbing)? = nil) -> ActiveConnectionManager {
        let manager = ActiveConnectionManager(connectionProbing: probing)
        manager.applyConnection(
            ServerConnection(
                baseURL: URL(string: "https://example.test")!,
                username: "opencode",
                password: "secret",
                serverProtocol: serverProtocol
            )
        )
        return manager
    }

    private func makeURLSession() -> URLSession {
        let configuration = URLSessionConfiguration.ephemeral
        configuration.protocolClasses = [ProtocolRoutingURLProtocol.self]
        return URLSession(configuration: configuration)
    }

    private func makeSessionRepository(serverProtocol: ServerProtocol) -> DefaultSessionRepository {
        let manager = makeManager(serverProtocol: serverProtocol)
        let urlSession = makeURLSession()
        return DefaultSessionRepository(
            api: SessionsAPIClient(connectionProvider: { manager.connection }, urlSession: urlSession),
            adapter: SessionDomainAdapter(),
            activeConnectionManager: manager
        )
    }

    private func jsonObject(_ body: String) -> [String: Any]? {
        try? JSONSerialization.jsonObject(with: Data(body.utf8)) as? [String: Any]
    }

    private func queryValue(_ url: URL, _ name: String) -> String? {
        URLComponents(url: url, resolvingAgainstBaseURL: false)?
            .queryItems?
            .first { $0.name == name }?
            .value
    }

    private func sessionEnvelope(
        id: String,
        title: String?,
        parentID: String? = nil,
        forkSourceID: String? = nil,
        archived: Int64? = nil,
        wrapInData: Bool = true
    ) -> String {
        let titleField = title.map { "\"title\":\"\($0)\"," } ?? ""
        let parentField = (parentID.map { ",\"parentID\":\"\($0)\"" } ?? "")
            + (forkSourceID.map {
                ",\"fork\":{\"sessionID\":\"\($0)\",\"boundary\":{\"type\":\"before\",\"messageID\":\"msg_1\"}}"
            } ?? "")
        let archivedField = archived.map { ",\"archived\":\($0)" } ?? ""
        let session = "{"
            + "\"id\":\"\(id)\",\(titleField)\"projectID\":\"p\",\"cost\":0,"
            + "\"tokens\":{\"input\":0,\"output\":0,\"reasoning\":0,\"cache\":{\"read\":0,\"write\":0}},"
            + "\"time\":{\"created\":1,\"updated\":2\(archivedField)},"
            + "\"location\":{\"directory\":\"/repo\"}\(parentField)}"
        return wrapInData ? "{\"data\":\(session)}" : session
    }
}

private struct StubResponse {
    let statusCode: Int
    let body: String

    static func json(_ body: String) -> StubResponse {
        StubResponse(statusCode: 200, body: body)
    }

    static var noContent: StubResponse {
        StubResponse(statusCode: 204, body: "")
    }
}

private final class ProtocolRoutingURLProtocol: URLProtocol {
    static var requests: [URLRequest] = []
    static var bodies: [String?] = []
    static var responses: [StubResponse] = []
    /// Answers matched by request path suffix before falling back to `responses` in order.
    static var responsesByPathSuffix: [String: StubResponse] = [:]
    private static let lock = NSLock()

    static func reset(responses: [StubResponse], byPathSuffix: [String: StubResponse] = [:]) {
        requests = []
        bodies = []
        self.responses = responses
        responsesByPathSuffix = byPathSuffix
    }

    override class func canInit(with request: URLRequest) -> Bool { true }

    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }

    override func startLoading() {
        // Concurrent requests start on different threads.
        Self.lock.lock()
        Self.requests.append(request)
        Self.bodies.append(request.readBodyText())
        let path = request.url?.path ?? ""
        let routed = Self.responsesByPathSuffix
            .filter { path.hasSuffix($0.key) }
            .max { $0.key.count < $1.key.count }?
            .value
        let stub = routed ?? (Self.responses.isEmpty ? StubResponse.json("{}") : Self.responses.removeFirst())
        Self.lock.unlock()
        let response = HTTPURLResponse(
            url: request.url!,
            statusCode: stub.statusCode,
            httpVersion: nil,
            headerFields: ["Content-Type": "application/json"]
        )!
        client?.urlProtocol(self, didReceive: response, cacheStoragePolicy: .notAllowed)
        if !stub.body.isEmpty {
            client?.urlProtocol(self, didLoad: Data(stub.body.utf8))
        }
        client?.urlProtocolDidFinishLoading(self)
    }

    override func stopLoading() {}
}

private extension URLRequest {
    func readBodyText() -> String? {
        if let httpBody {
            return String(data: httpBody, encoding: .utf8)
        }
        guard let stream = httpBodyStream else { return nil }
        stream.open()
        defer { stream.close() }
        var data = Data()
        let bufferSize = 4096
        let buffer = UnsafeMutablePointer<UInt8>.allocate(capacity: bufferSize)
        defer { buffer.deallocate() }
        while stream.hasBytesAvailable {
            let read = stream.read(buffer, maxLength: bufferSize)
            if read <= 0 { break }
            data.append(buffer, count: read)
        }
        return String(data: data, encoding: .utf8)
    }
}

private struct StubV2Probe: ConnectionProbing {
    func probe(connection: ServerConnection) async throws -> ServerProtocol { .v2 }
}
