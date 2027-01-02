package dev.opencode.mobile.ui.settings

/** Settings sub-screens that render as the trailing pane of the tablet split view. */
enum class SettingsDetail {
    Servers,
    Notifications,

    /** Each agent's default model (#1278). */
    Agents,
    Appearance,
    Language,

    /** On-device speech models (#1347). */
    SpeechModels,
    DiagnosticLogs,
    DeveloperTools,
    WhatsNew,
    PrivacySecurity,
    Storage,
    About,

    /** Ways to help the project, opened from About and the one-time popup (#1430). */
    SupportUs,
}
