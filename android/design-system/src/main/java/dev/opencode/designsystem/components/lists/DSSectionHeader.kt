package dev.opencode.designsystem.components.lists

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSLink
import dev.opencode.designsystem.components.layout.LocalDSToEdge
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.asGround
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsNaturalWidth
import dev.opencode.designsystem.draw.outset
import dev.opencode.designsystem.theme.DSTheme

enum class DSSectionHeaderAction { none, link }

/** The title above a section. With the `link` [action] it ends in [actionContent], which calls [onAction]. */
@Composable
fun DSSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    action: DSSectionHeaderAction = DSSectionHeaderAction.none,
    actionContent: String? = null,
    onAction: () -> Unit = {},
) {
    val style = DSTheme.component("sectionHeader")
    val rule = style.option("rule")
    val colors = DSTheme.colors
    val linked = action == DSSectionHeaderAction.link && actionContent != null
    val band = style.option("band") == "sunken"
    // The words of a band stay where they are without it.
    val margin = if (band) LocalDSToEdge.current else 0.dp
    val ground = dsFill(if (band) "sunken" else "ghost").asGround()
    Column(modifier.fillMaxWidth().outset(start = margin, end = margin).background(ground.background)) {
        if (rule == "above") Rule()
        TitleRow(
            modifier =
                Modifier
                    .dsNaturalWidth()
                    .fillMaxWidth()
                    .padding(horizontal = margin + style.space("padX"))
                    .padding(
                        top = if (rule == "above" || band) DSTheme.space.sm else DSTheme.space.xs,
                        bottom = if (rule == "below" || band) DSTheme.space.sm else DSTheme.space.xs,
                    ),
            leastBesideButton = { 0.dp },
            end = { if (linked) DSLink(actionContent, onAction) },
        ) {
            DSLabel(
                text = title,
                type = style.text("text"),
                modifier = Modifier.semantics { heading() },
                color =
                    when (style.option("color")) {
                        "accent" -> colors.accentText
                        "text" -> colors.text
                        "textSubtle" -> colors.textSubtle
                        else -> colors.textMuted
                    },
            )
        }
        if (rule == "below") Rule()
    }
}

/** A line in Divider's stroke and colour. */
@Composable
private fun Rule() {
    val divider = DSTheme.component("divider")
    Spacer(Modifier.fillMaxWidth().height(divider.stroke("stroke")).background(divider.color("color")))
}
