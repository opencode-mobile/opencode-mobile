package dev.opencode.designsystem.components.inputs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.components.data.tabular
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.dsDisabled
import dev.opencode.designsystem.draw.lineHeight
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme

enum class DSFormFieldRequirement { none, required, optional }

/**
 * A label, helper text and error message around any [input]. An [error] takes the helper's place. The library's own
 * inputs take their screen reader name, error and disabled state from here.
 *
 * Without a [label] nothing stands above the input, which then names itself. [count] is a short text such as `58/60`, at the end of a line
 * of its own under the rest, also under an error.
 *
 * [requirementLabel] is the [requirement] in a word: shown for `optional`, and read out for the star of `required`.
 */
@Composable
fun DSFormField(
    label: String? = null,
    modifier: Modifier = Modifier,
    requirement: DSFormFieldRequirement = DSFormFieldRequirement.none,
    helper: String? = null,
    error: String? = null,
    enabled: Boolean = true,
    requirementLabel: String? = null,
    count: String? = null,
    input: @Composable () -> Unit,
) {
    val style = DSTheme.component("formField")
    Column(
        modifier = modifier.fillMaxWidth().dsDisabled(!enabled, style.sizeBetween("disabled")?.value ?: DSTheme.state.disabledOpacity),
        verticalArrangement = Arrangement.spacedBy(style.formGap()),
    ) {
        if (label != null) FormLabel(label, requirement, requirementLabel)
        CompositionLocalProvider(LocalFormField provides FormFieldInfo(label, error, enabled)) { input() }
        val note = error ?: helper
        if (note != null) FieldNote(note, isError = error != null)
        if (count != null) FieldCount(count, Modifier.align(Alignment.End))
    }
}

/** Between the parts of a Form Field. */
internal fun DSComponentStyle.formGap(): Dp = sizeBetween("gap") ?: space("gap")

/** The line above the input. */
@Composable
private fun FormLabel(
    label: String,
    requirement: DSFormFieldRequirement,
    requirementLabel: String?,
) {
    val style = DSTheme.component("formField")
    val colors = DSTheme.colors
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DSTheme.space.xs)) {
        val labelText = style.text("labelText")
        Row(
            modifier = Modifier.weight(1f).alignByBaseline(),
            horizontalArrangement = Arrangement.spacedBy(DSTheme.space.xs),
        ) {
            DSLabel(label, labelText, Modifier.weight(1f, fill = false), colors.text)
            if (requirement == DSFormFieldRequirement.required) {
                DSLabel(
                    "*",
                    labelText,
                    Modifier.clearAndSetSemantics { requirementLabel?.let { contentDescription = it } },
                    colors.dangerText,
                )
            }
        }
        if (requirement == DSFormFieldRequirement.optional && requirementLabel != null) {
            DSLabel(requirementLabel, style.text("helperText"), Modifier.alignByBaseline(), colors.textMuted)
        }
    }
}

/** The words under a field: help, or what is wrong with it. */
@Composable
internal fun FieldNote(
    note: String,
    isError: Boolean,
    modifier: Modifier = Modifier,
) {
    val style = DSTheme.component("formField")
    val helperText = style.text("helperText")
    val color = if (isError) DSTheme.colors.dangerText else DSTheme.colors.textMuted
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(DSTheme.space.xs)) {
        if (isError && style.option("errorMark") == "icon") {
            Box(Modifier.height(helperText.lineHeight()), Alignment.Center) {
                DSGlyphMark(DSGlyph.error, DSTheme.size.iconSm, color = color)
            }
        }
        DSLabel(note, helperText, color = color)
    }
}

/** How much is typed, against what fits. */
@Composable
private fun FieldCount(
    count: String,
    modifier: Modifier,
) {
    val style = DSTheme.component("formField")
    val helperText = style.text("helperText")
    val type = if (style.option("countDigits") == "tabular") helperText.tabular() else helperText
    DSLabel(count, type, modifier, style.color("countColor"))
}
