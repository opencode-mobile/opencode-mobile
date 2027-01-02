package dev.opencode.designsystem

import dev.opencode.designsystem.spec.DSColors
import dev.opencode.designsystem.spec.DSComponentSpec
import dev.opencode.designsystem.spec.DSStyleFile
import kotlinx.serialization.descriptors.elementNames
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * What the catalogue lists for a built component is in the module: its variant options as enum entries, its content as
 * parameters and its settings where the component reads them. A failure names what is missing.
 */
class CatalogCoverageTest {
    /** The third wave is planned. Its components have no code yet. */
    private val built = bundledLibrary().catalog.components.filter { it.wave < 3 && it.id !in CatalogPending.components }
    private val sources = Sources()

    @Test
    fun `every variant option is an enum entry`() {
        val missing = mutableListOf<String>()
        val extra = mutableListOf<String>()
        built.forEach { component ->
            component.variants.forEach { (id, options) ->
                val name = "${component.id}.$id"
                val entries = sources.entries(enumNames[name] ?: "DS${component.typeName}${id.capital()}")
                missing += (options - entries.toSet()).map { "$name: $it" }
                extra += (entries - options.toSet()).map { "$name: $it" }
            }
        }
        assertOwed("in the catalogue and not in the module", missing, CatalogPending.options)
        assertNone("in the module and not in the catalogue", extra - notInCatalogue)
    }

    @Test
    fun `every content field is a parameter`() {
        val missing =
            built.flatMap { component ->
                val parameters = sources.parameters(component)
                component.content.filter { (contentNames["${component.id}.$it"] ?: it) !in parameters }.map { "${component.id}.$it" }
            }
        assertOwed("no public function or class takes it", missing, CatalogPending.content)
    }

    @Test
    fun `every setting is read`() {
        val missing =
            built.flatMap { component ->
                val code = sources.readers(component, sharedReaders[component.id].orEmpty())
                component.style.keys
                    .filter { "\"$it\"" !in code }
                    .map { "${component.id}.$it" }
                    .filter { it !in drawnBySystem && it !in onlyOnIos }
            }
        assertOwed("no code reads it", missing, CatalogPending.settings)
    }

    /** Most words are read by an `else`, so the code does not show which of them are drawn. The list says it. */
    @Test
    fun `every word of a setting is drawn`() {
        val words =
            built.flatMap { component ->
                component.style
                    .filterKeys { "${component.id}.$it" !in CatalogPending.settings }
                    .flatMap { (id, setting) -> setting.options.map { "${component.id}.$id: $it" } }
            }
        val drawn =
            File("src/test/resources/drawn-words.txt").readLines().filterNot { it.startsWith("#") }.flatMap { line ->
                val (setting, options) = line.split(": ")
                options.split(" ").map { "$setting: $it" }
            }
        assertOwed("neither in drawn-words.txt nor in CatalogPending", words - drawn.toSet(), CatalogPending.settingValues)
        assertNone("in drawn-words.txt and not in the catalogue", drawn - words.toSet())
    }

    @Test
    fun `every colour role has a name`() {
        val named = DSColors::class.java.methods.map { it.name.substringBefore('-') }
        val roles = bundledLibrary().catalog.settingTypes.getValue("color")
        assertOwed("no colour of DSColors", roles.filter { "get${it.capital()}" !in named }, CatalogPending.colorRoles)
    }

    /** The parser passes over what it does not know, so that a newer file still loads. This one does not. */
    @Test
    fun `every field of a style file is read`() {
        val style = DSStyleFile.serializer().descriptor
        val platform = style.getElementDescriptor(style.getElementIndex("platforms")).getElementDescriptor(1)
        val state = style.getElementDescriptor(style.getElementIndex("state"))
        val unread =
            styleFiles.flatMap { file ->
                val here = (file["platforms"] as? JsonObject)?.get("android") as? JsonObject
                val states = file.getValue("state").jsonObject.keys - state.elementNames.toSet()
                val platforms = here?.keys.orEmpty() - platform.elementNames.toSet()
                (file.keys - style.elementNames.toSet()) + states.map { "state.$it" } + platforms.map { "platforms.$it" }
            }
        assertOwed("no code reads it", (unread - notForAndroid).distinct(), CatalogPending.styleFields)
    }

    @Test
    fun `every component a style gives a look takes one`() {
        val looked = styleFiles.flatMap { (it["looks"] as? JsonObject)?.keys.orEmpty() }.toSet()
        val missing = built.filter { it.id in looked && it.looks.isEmpty() && "look" !in sources.parameters(it) }.map { it.id }
        assertOwed("takes no look", missing, CatalogPending.looksOfAStyle)
    }

    @Test
    fun `every size between two steps is asked for`() {
        val missing =
            built.flatMap { component ->
                val code = sources.readers(component, sharedReaders[component.id].orEmpty())
                component.between.keys
                    .filter { "Between(\"$it\")" !in code }
                    .map { "${component.id}.$it" }
                    .filter { it !in timedBySystem && it !in onlyOnIos }
            }
        assertOwed("no code asks for it", missing, CatalogPending.between)
    }

    @Test
    fun `every common look has a constant, and what has looks takes one`() {
        val missing =
            built.filter { it.looks.isNotEmpty() }.flatMap { component ->
                val constants = sources.constants("DS${component.typeName}Look")
                assertEquals(component.id, component.looks, constants)
                listOf(component.id).filter { "look" !in sources.parameters(component) }
            }
        assertOwed("takes no look", missing, CatalogPending.looks)
    }

    /** What is missing against what is known to be: a new name fails, and so does one on the list that is drawn after all. */
    private fun assertOwed(
        what: String,
        missing: List<String>,
        owed: Set<String>,
    ) {
        assertNone(what, missing - owed)
        assertNone("in CatalogPending, but drawn", (owed - missing.toSet()).toList())
    }

    private fun assertNone(
        what: String,
        names: List<String>,
    ) = assertEquals("$what:", "", names.joinToString("\n"))

    private companion object {
        /** The style files as they are written. */
        val styleFiles =
            File("src/main/assets/design-system/styles")
                .listFiles { file -> file.extension == "json" && file.name != "manifest.json" }
                .orEmpty()
                .map { Json.parseToJsonElement(it.readText()).jsonObject }

        /** Compose holds a colour in the same 255 steps as the two digits, so an exact share changes nothing here. */
        val notForAndroid = setOf("alpha")

        /** Variants whose enum is not named after the component and the variant. */
        val enumNames =
            mapOf(
                // The group's avatars are Avatars, in the Avatar's own sizes.
                "avatarGroup.size" to "DSAvatarSize",
                // `DSMenuItem` is the row itself.
                "menu.item" to "DSMenuItemKind",
                // Both ends choose from the same gaps.
                "splitRow.startGap" to "DSSplitRowGap",
                "splitRow.endGap" to "DSSplitRowGap",
                // The corner is the same choice for all that have a badge on it.
                "avatar.badgePlace" to "DSBadgePlace",
                "iconButton.badgePlace" to "DSBadgePlace",
            )

        /** Enum entries that are no choice of the catalogue. */
        val notInCatalogue =
            setOf(
                // The size is Avatar's own. The group of the catalogue is not asked for these.
                "avatarGroup.size: mini",
                "avatarGroup.size: xl",
                "avatarGroup.size: xxl",
            )

        /** Content with another name in Kotlin. */
        val contentNames =
            mapOf(
                // The action is a label and what it does.
                "emptyState.action" to "actionLabel",
                // The items come in the groups a divider separates.
                "menu.items" to "sections",
                "contextMenu.items" to "sections",
                // A badge belongs to an item, and the drawer's items are the Rail's.
                "navigationDrawer.badge" to "sections",
            )

        /** Files that read the settings of a component handed to them. */
        val sharedReaders =
            mapOf(
                "textInput" to listOf("FieldFrame"),
                "fieldGroup" to listOf("FieldFrame", "DSTextInput"),
                "slider" to listOf("DSTrack"),
                "meter" to listOf("DSTrack"),
                "progressBar" to listOf("DSTrack"),
                "topBar" to listOf("BarParts"),
                "bottomSheet" to listOf("SheetHead"),
                "dialog" to listOf("DSOwnShadow"),
                "snackbar" to listOf("DSOwnShadow"),
                "charts" to listOf("DSTrack"),
                "listGroup" to listOf("DSDivider"),
                "buttonGroup" to listOf("ButtonPill"),
                "picker" to listOf("DSDivider"),
            )

        /** A long press takes as long as the person has set for all of Android. */
        val timedBySystem = setOf("button.hold", "listItem.hold")

        /** Settings and sizes that the README of the spec has "on iOS" alone. */
        val onlyOnIos =
            setOf(
                "listItem.measures",
                "listItem.popStrength",
                "sectionHeader.trackingGrows",
                "menu.noRoom",
                "menu.trackingGrows",
                "menu.itemInset",
                "swipeActions.dragStart",
                "swipeActions.dragSlope",
                "topBar.ruleReach",
                "topBar.windowControls",
            )

        /** What the README of the spec says that Android's own controls do not let a style choose. */
        val drawnBySystem =
            setOf(
                "dateTimePicker.radius",
                "dateTimePicker.selection",
                "dateTimePicker.today",
                // `auto` and `system` are the same here: "On Android the ripple is the system's already, so nothing changes."
                "segmentedControl.press",
                "chips.press",
                // Android has no round face, and every corner of its is an arc of a circle.
                "chips.letterFace",
                "splitButton.corners",
                "link.press",
                "sectionHeader.actionPress",
                "swipeActions.press",
                "treeRow.press",
                "selectableCard.press",
                "topBar.actionPress",
                "topBar.titlePress",
            )
    }
}

private fun String.capital() = replaceFirstChar { it.uppercase() }

private val DSComponentSpec.typeName: String get() = title.split(" ").joinToString("") { it.capital() }

/** The module's Kotlin files without their comments. */
private class Sources {
    private val files =
        File("src/main/java").walk().filter { it.extension == "kt" }.associate { file ->
            file.nameWithoutExtension to
                file.readText().replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), "").replace(Regex("""(?m)^\s*//.*$"""), "")
        }

    /** The entries of the enum called [name], none when there is no such enum. */
    fun entries(name: String): List<String> {
        val body = files.values.firstNotNullOfOrNull { Regex("""enum class $name\s*\{([^}]*)}""").find(it) } ?: return emptyList()
        return body.groupValues[1]
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }

    /** The public constants of the class called [name]. */
    fun constants(name: String): List<String> {
        val body = files.values.firstNotNullOfOrNull { Regex("""(?s)value class $name .*?companion object \{(.*?)fun own""").find(it) }
        return Regex("""val (\w+) =""").findAll(body?.groupValues?.get(1).orEmpty()).map { it.groupValues[1] }.toList()
    }

    /** What the public functions and classes in the component's file take. */
    fun parameters(component: DSComponentSpec): Set<String> {
        val code = files["DS${component.typeName}"].orEmpty()
        return Regex("""(?m)^(?:fun|(?:data )?class) DS\w+\(""")
            .findAll(code)
            .flatMap { start ->
                var depth = 1
                val list =
                    code.substring(start.range.last + 1).takeWhile {
                        if (it == '(') {
                            depth++
                        } else if (it == ')') {
                            depth--
                        }
                        depth > 0
                    }
                Regex("""(\w+):""").findAll(list).map { it.groupValues[1] }
            }.toSet()
    }

    /** The component's file, every file that asks the theme for its settings, and [also]. */
    fun readers(
        component: DSComponentSpec,
        also: List<String>,
    ): String =
        files
            .filter { (name, code) -> name == "DS${component.typeName}" || name in also || "component(\"${component.id}\"" in code }
            .values
            .joinToString("\n")
}
