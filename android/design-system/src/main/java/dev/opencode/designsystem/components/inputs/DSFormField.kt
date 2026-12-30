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
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.dsDisabled
import dev.opencode.designsystem.draw.lineHeight
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

enum class DSFormFieldRequirement { none, required, optional }

/**
 * A label, helper text and error message around any [input]. An [error] takes the helper's place. The library's own
 * inputs take their screen reader name, error and disabled state from here.
 *
 * [requirementLabel] is the [requirement] in a word: shown for `optional`, and read out for the star of `required`.
 */
@Composable
fun DSFormField(
    label: String,
    modifier: Modifier = Modifier,
    requirement: DSFormFieldRequirement = DSFormFieldRequirement.none,
    helper: String? = null,
    error: String? = null,
    enabled: Boolean = true,
    requirementLabel: String? = null,
    input: @Composable () -> Unit,
) {
    val style = DSTheme.component("formField")
    val colors = DSTheme.colors
    val helperText = style.text("helperText")
    Column(
        modifier = modifier.fillMaxWidth().dsDisabled(!enabled),
        verticalArrangement = Arrangement.spacedBy(style.space("gap")),
    ) {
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
                DSLabel(requirementLabel, helperText, Modifier.alignByBaseline(), colors.textMuted)
            }
        }
        CompositionLocalProvider(LocalFormField provides FormFieldInfo(label, error, enabled)) { input() }
        val note = error ?: helper
        if (note != null) FieldNote(note, isError = error != null)
    }
}

/** The words under a field: help, or what is wrong with it. */
@Composable
internal fun FieldNote(
    note: String,
    isError: Boolean,
    modifier: Modifier = Modifier,
) {
    val helperText = DSTheme.component("formField").text("helperText")
    val color = if (isError) DSTheme.colors.dangerText else DSTheme.colors.textMuted
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(DSTheme.space.xs)) {
        if (isError) {
            Box(Modifier.height(helperText.lineHeight()), Alignment.Center) {
                DSGlyphMark(DSGlyph.error, DSTheme.size.iconSm, color = color)
            }
        }
        DSLabel(note, helperText, color = color)
    }
}
