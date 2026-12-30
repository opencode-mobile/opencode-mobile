package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import dev.opencode.designsystem.components.actions.DSButtonGroup
import dev.opencode.designsystem.components.actions.DSButtonGroupDistribution
import dev.opencode.designsystem.components.actions.DSButtonGroupItem
import dev.opencode.designsystem.components.feedback.DSSnackbarTone
import dev.opencode.designsystem.components.inputs.DSDateAndTime
import dev.opencode.designsystem.components.inputs.DSDateAndTimePicker
import dev.opencode.designsystem.components.inputs.DSDateAndTimePickerKind
import dev.opencode.designsystem.components.inputs.DSDay
import dev.opencode.designsystem.components.inputs.DSTime
import dev.opencode.designsystem.components.lists.DSKeyValueRow
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.lists.DSReorderableList
import dev.opencode.designsystem.components.lists.DSReorderableListRow
import dev.opencode.designsystem.components.lists.DSReorderableListWords
import dev.opencode.designsystem.components.navigation.DSToolbar
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarLeading
import java.text.SimpleDateFormat
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone

private val stops =
    listOf(
        "Ferry steps" to "Meet by the ticket office",
        "Harbour light" to "Ring the bell",
        "Fish market" to "Closed on Mondays",
        "Corner bakery" to "Coffee, 20 minutes",
        "Old bridge" to "Best view of the river",
        "Boathouse" to "Benches in the shade",
        "Rose garden" to "Open until six",
        "Tram stop" to "Line 4 goes back to town",
    )

/** What the playground's lists say to a screen reader. */
val reorderWords =
    DSReorderableListWords(
        handle = { "Move $it" },
        lifted = { name, place, of -> "$name picked up, $place of $of" },
        moved = { place, of -> "$place of $of" },
        dropped = { name, place, of -> "$name is now $place of $of" },
        cancelled = { name, place, of -> "$name is back at $place of $of" },
        moveUp = "Move up",
        moveDown = "Move down",
        moveToTop = "Move to top",
        moveToBottom = "Move to bottom",
    )

/** Such as "Sat 14 June, 09:30". */
internal fun startOf(plan: DSDateAndTime): String {
    val day = plan.value ?: return "No day yet"
    val time = plan.time ?: return "No time yet"
    val zone = TimeZone.getTimeZone("UTC")
    val calendar =
        GregorianCalendar(zone).apply {
            clear()
            set(day.year, day.month - 1, day.day, time.hour, time.minute)
        }
    return SimpleDateFormat("EEE d MMMM, HH:mm", Locale.UK).apply { timeZone = zone }.format(calendar.time)
}

/** A day, a time and stops to put in order. */
@Composable
internal fun PlanWalkScreen(place: SampleScreenPlace) {
    val scroll = rememberScrollState()
    val notices = rememberTapNotices()
    var start by sample("start") { DSDateAndTime(DSDay(2025, 6, 14), time = DSTime(9, 30)) }
    var order by sample("order") { stops }
    SampleScaffold(
        topBar = {
            DSTopBar(
                title = "Plan a walk",
                leading = DSTopBarLeading.back,
                onLeading = place.onBack,
                leadingLabel = "Back",
                scrolled = scroll.isScrolled(),
            )
        },
        bottomBar = {
            DSToolbar(accessibilityLabel = "Plan") {
                val save = { notices.show("Plan saved", DSSnackbarTone.success) }
                DSButtonGroup(listOf(DSButtonGroupItem("Save plan", save)), distribution = DSButtonGroupDistribution.fill)
            }
        },
        scroll = scroll,
        notices = notices,
    ) {
        ScreenColumn {
            DSListGroup {
                row { DSKeyValueRow("Start", startOf(start)) }
                row { DSKeyValueRow("From", order.first().first) }
                row { DSKeyValueRow("To", order.last().first) }
            }
            Part("When") {
                DSDateAndTimePicker(
                    accessibilityLabel = "Day of the walk",
                    onChange = { start = it },
                    kind = DSDateAndTimePickerKind.dateTime,
                    value = start.value,
                    time = start.time,
                    min = DSDay(2025, 6, 12),
                    max = DSDay(2025, 9, 30),
                    today = DSDay(2025, 6, 12),
                    minuteStep = 5,
                    locale = Locale.UK,
                )
            }
            Part("Stops") {
                DSReorderableList(
                    rows =
                        order.map { (title, detail) ->
                            DSReorderableListRow(title) { DSListItem(title, subtitle = detail, lines = DSListItemLines.two) }
                        },
                    onReorder = { from, to -> order = order.toMutableList().apply { add(to, removeAt(from)) } },
                    accessibilityLabel = "Stops",
                    words = reorderWords,
                )
            }
        }
    }
}
