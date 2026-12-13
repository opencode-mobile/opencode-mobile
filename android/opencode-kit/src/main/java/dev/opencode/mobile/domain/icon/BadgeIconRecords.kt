package dev.opencode.mobile.domain.icon

/**
 * Device-local badge data next to the saved servers: the automatic server colors, and per
 * Connection Profile id the project icons and automatic project colors (keyed by project path).
 * Server icons live on the Connection Profile itself.
 */
data class BadgeIconRecords(
    val serverColors: Map<String, String> = emptyMap(),
    val projectIcons: Map<String, Map<String, ItemIcon>> = emptyMap(),
    val projectColors: Map<String, Map<String, String>> = emptyMap(),
)
