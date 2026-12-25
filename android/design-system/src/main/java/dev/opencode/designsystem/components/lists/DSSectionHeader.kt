package dev.opencode.designsystem.components.lists

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsNaturalWidth
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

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
    // The link's touch size already leaves room above and below its text.
    val edge = if (linked) DSTheme.space.none else DSTheme.space.xs
    val ruled = if (linked) DSTheme.space.none else DSTheme.space.sm
    Column(modifier.fillMaxWidth()) {
        if (rule == "above") Rule()
        Row(
            modifier =
                Modifier
                    .dsNaturalWidth()
                    .fillMaxWidth()
                    .padding(horizontal = style.space("padX"))
                    .padding(
                        top = if (rule == "above") ruled else edge,
                        bottom = if (rule == "below") ruled else edge,
                    ),
            horizontalArrangement = Arrangement.spacedBy(DSTheme.space.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DSLabel(
                text = title,
                type = style.text("text"),
                modifier = Modifier.weight(1f).semantics { heading() },
                color =
                    when (style.option("color")) {
                        "accent" -> colors.accentText
                        "text" -> colors.text
                        else -> colors.textMuted
                    },
            )
            if (linked) ActionLink(actionContent, onAction)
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

/** Stands in for `DSLink` with `placement = standalone`: replace it with that. Reads the same settings. */
@Composable
private fun ActionLink(
    label: String,
    onClick: () -> Unit,
) {
    val style = DSTheme.component("link")
    val press = rememberDSPress()
    DSPressable(
        onClick = onClick,
        fill = dsFill("ghost", if (style.option("color") == "accent") DSTone.accent else DSTone.neutral),
        shape = dsShape(DSTheme.shape.xs),
        press = press,
    ) {
        val underline = style.option("underline")
        DSLabel(
            text = label,
            type = style.text("text"),
            underline = underline == "always" || underline == "pressed" && press.pressed,
        )
    }
}
