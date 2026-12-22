import Foundation
import Testing
@testable import OpenCode_Mobile

struct AgentDomainAdapterTests {
    private let adapter = AgentDomainAdapter()

    @Test func toMentionableAgents_filtersPrimaryAndHidden() {
        let agents = adapter.toMentionableAgents([
            AgentDTO(name: "build", description: "Primary", mode: "primary", hidden: false),
            AgentDTO(name: "explore", description: "Explorer", mode: "subagent", hidden: false),
            AgentDTO(name: "title", description: nil, mode: "subagent", hidden: true),
            AgentDTO(name: "reviewer", description: "  ", mode: "all", hidden: nil),
            AgentDTO(name: "general", description: "General", mode: "subagent", hidden: false),
        ])
        #expect(agents.map(\.name) == ["explore", "reviewer", "general"])
        #expect(agents[0].description == "Explorer")
        #expect(agents[1].description == nil)
    }

    @Test func toSelectableAgents_keepsPrimaryAndAllNotHidden() {
        let agents = adapter.toSelectableAgents([
            AgentDTO(name: "build", description: "Primary", mode: "primary", hidden: false),
            AgentDTO(name: "plan", description: "Plan", mode: "PRIMARY", hidden: false),
            AgentDTO(name: "title", description: nil, mode: "primary", hidden: true),
            AgentDTO(name: "explore", description: "Explorer", mode: "subagent", hidden: false),
            AgentDTO(name: "review", description: "Reviews work", mode: "all", hidden: nil),
            AgentDTO(name: "code-reviewer", description: "  ", mode: "primary", hidden: false),
        ])
        #expect(agents.map(\.id) == ["build", "plan", "review", "code-reviewer"])
        #expect(agents.map(\.displayName) == ["Build", "Plan", "Review", "Code Reviewer"])
        #expect(agents[2].description == "Reviews work")
        #expect(agents[3].description == nil)
    }

    @Test func v1Agent_carriesItsConfiguredModelAndVariant() throws {
        let data = Data(#"[{"name":"build","mode":"primary","model":{"modelID":"claude-sonnet","providerID":"anthropic"},"variant":"high"},{"name":"plan","mode":"primary","variant":"default"},{"name":"odd","mode":"primary","model":"anthropic/x"}]"#.utf8)
        let agents = adapter.toSelectableAgents(try JSONDecoder().decode([AgentDTO].self, from: data))

        #expect(agents.map(\.id) == ["build", "plan", "odd"])
        #expect(agents[0].model == ModelReference(providerID: "anthropic", modelID: "claude-sonnet", variant: "high"))
        #expect(agents[1].model == nil)
        // A model shape the app doesn't know drops the model, not the agent.
        #expect(agents[2].model == nil)
    }

    @Test func v2Agent_carriesItsModelRef() throws {
        let data = Data(#"[{"id":"build","mode":"primary","hidden":false,"model":{"id":"gpt-5.5","providerID":"openai","variant":"default"}},{"id":"explore","mode":"subagent","hidden":false,"model":{"id":"haiku","providerID":"anthropic","variant":"low"}},{"id":"title","mode":"subagent","hidden":true}]"#.utf8)
        let dtos = try JSONDecoder().decode([V2AgentDTO].self, from: data)

        let selectable = adapter.toSelectableAgents(dtos)
        #expect(selectable.map(\.id) == ["build"])
        #expect(selectable[0].model == ModelReference(providerID: "openai", modelID: "gpt-5.5"))

        let defaults = adapter.toAgentModelDefaults(dtos)
        #expect(defaults.map(\.id) == ["build", "explore"])
        #expect(defaults.map(\.isSubagent) == [false, true])
        #expect(defaults[1].model == ModelReference(providerID: "anthropic", modelID: "haiku", variant: "low"))
    }
}
