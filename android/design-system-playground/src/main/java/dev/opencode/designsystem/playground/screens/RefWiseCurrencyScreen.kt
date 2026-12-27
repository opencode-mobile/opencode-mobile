package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import dev.opencode.designsystem.components.inputs.DSPicker
import dev.opencode.designsystem.components.inputs.DSPickerOption
import dev.opencode.designsystem.components.inputs.DSPickerSection
import dev.opencode.designsystem.components.inputs.DSSearchField
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarLeading
import dev.opencode.designsystem.components.navigation.DSTopBarSize
import dev.opencode.designsystem.components.primitives.DSAvatar
import dev.opencode.designsystem.components.primitives.DSAvatarSize

private fun currencies(vararg list: Pair<String, String>) =
    list.map { (sign, code) ->
        DSPickerOption(code, leading = { DSAvatar(sign, size = DSAvatarSize.large, accessibilityLabel = "") })
    }

private val sections =
    listOf(
        DSPickerSection("Your currencies", currencies("€" to "EUR", "£" to "GBP", "$" to "USD", "kr" to "SEK")),
        DSPickerSection("All currencies", currencies("Fr" to "CHF", "Kč" to "CZK", "¥" to "JPY", "zł" to "PLN")),
    )

/** One choice from a long list, made for Wise in light. */
@Composable
internal fun RefWiseCurrencyScreen(place: SampleScreenPlace) {
    val scroll = rememberScrollState()
    var query by sample("query") { "" }
    var currency by sample<Int?>("currency") { null }
    SampleScaffold(
        topBar = {
            DSTopBar(
                title = "Choose a currency",
                size = DSTopBarSize.large,
                leading = DSTopBarLeading.back,
                onLeading = place.onBack,
                leadingLabel = "Back",
                scrolled = scroll.isScrolled(),
            )
        },
        scroll = scroll,
    ) {
        ScreenColumn {
            DSSearchField(query, { query = it }, "Clear", placeholder = "Search")
            DSPicker(currency, { currency = it }, "Currency", sections = sections)
        }
    }
}
