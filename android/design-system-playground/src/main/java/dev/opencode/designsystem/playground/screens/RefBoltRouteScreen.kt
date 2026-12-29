package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.InterceptPlatformTextInput
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonSize
import dev.opencode.designsystem.components.inputs.DSFieldGroup
import dev.opencode.designsystem.components.inputs.DSFieldGroupRail
import dev.opencode.designsystem.components.inputs.DSGroupField
import dev.opencode.designsystem.components.inputs.DSTextInput
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarLeading
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSIconButtonLook
import dev.opencode.designsystem.spec.DSListItemLook
import dev.opencode.designsystem.spec.DSScreenScaffoldLook
import dev.opencode.designsystem.theme.DSTheme
import kotlinx.coroutines.flow.first

/** The two ends of a trip, made for Bolt in light. */
@Composable
internal fun RefBoltRouteScreen(onBack: () -> Unit) {
    val scroll = rememberScrollState()
    SampleScaffold(
        topBar = {
            DSTopBar(
                "Crossing",
                leading = DSTopBarLeading.close,
                onLeading = onBack,
                leadingLabel = "Close",
                leadingLook = DSIconButtonLook.own("bolt.bare"),
                scrolled = scroll.isScrolled(),
            )
        },
        look = DSScreenScaffoldLook.roomy,
        scroll = scroll,
    ) {
        Together {
            Ends()
            LinedRows {
                row { Place(DSGlyph.bookmark, "Lantern Museum", "4 Cooper Lane", "1.2 km") }
                row { Place(DSGlyph.music, "Harbour bandstand", "Pier 9, east side", "3.5 km") }
                row { Place(DSGlyph.gift, "Aunt Vera", "Mill Hill 31", "80 m") }
                row { Place(DSGlyph.pin, "Upper lock", "By the towpath", "5.1 km") }
                row { Place(DSGlyph.plane, "Balloon field", "Behind the orchard", "11 km") }
                row { Place(DSGlyph.music, "Choir hall", "Tanner Street 6", "2.7 km") }
                row { Place(DSGlyph.pin, "Night ferry", "Gate C, after ten", "8.4 km") }
            }
        }
    }
}

/** Both ends, the second in use from the start, and beside each a button that is one level with it. */
@Composable
private fun Ends() {
    var from by sample("from") { "Mill Hill 27" }
    var to by sample("to") { "" }
    val next = remember { FocusRequester() }
    LaunchedEffect(next) { next.requestFocus() }
    KeyboardOnTap { touched ->
        EndsRow(from, { from = it }, to, { to = it }, touched.focusRequester(next))
    }
}

/** Keeps the keyboard away from a field that is in use from the start, so that the places show, until the [content] is touched. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun KeyboardOnTap(content: @Composable (Modifier) -> Unit) {
    var touched by sample("touched") { false }
    InterceptPlatformTextInput(
        interceptor = { request, next ->
            snapshotFlow { touched }.first { it }
            next.startInputMethod(request)
        },
    ) {
        content(
            Modifier.pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    touched = true
                }
            },
        )
    }
}

@Composable
private fun EndsRow(
    from: String,
    onFrom: (String) -> Unit,
    to: String,
    onTo: (String) -> Unit,
    last: Modifier,
) {
    val space = DSTheme.space
    Row(
        Modifier
            .reaching(end = space.md, top = space.md)
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        Arrangement.spacedBy(space.md),
    ) {
        DSFieldGroup(
            fields =
                listOf(
                    DSGroupField { DSTextInput(from, onFrom, accessibilityLabel = "First pier") },
                    DSGroupField {
                        DSTextInput(
                            to,
                            onTo,
                            last,
                            placeholder = "And then?",
                            accessibilityLabel = "Last pier",
                            trailing = {
                                DSIconButton(
                                    DSGlyph.map,
                                    "Point at it on the map",
                                    tapNotice("Point at it on the map"),
                                    size = DSIconButtonSize.compact,
                                )
                            },
                        )
                    },
                ),
            modifier = Modifier.weight(1f),
            rail = DSFieldGroupRail.marks,
            accessibilityLabel = "The trip",
        )
        Column(Modifier.fillMaxHeight(), Arrangement.SpaceAround) {
            PlainButton(DSGlyph.plus, "Add a stop")
            PlainButton(DSGlyph.swap, "Turn the trip around")
        }
    }
}

@Composable
private fun Place(
    glyph: DSGlyph,
    title: String,
    about: String,
    far: String,
) = DSListItem(
    title = title,
    subtitle = about,
    lines = DSListItemLines.two,
    leading = DSListItemLeading.icon,
    leadingIcon = glyph,
    trailing = DSListItemTrailing.value,
    trailingValue = far,
    look = DSListItemLook.own("bolt.place"),
)
