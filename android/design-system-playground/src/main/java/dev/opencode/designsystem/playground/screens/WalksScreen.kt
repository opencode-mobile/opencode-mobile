package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import dev.opencode.designsystem.components.lists.DSTable
import dev.opencode.designsystem.components.lists.DSTableAlign
import dev.opencode.designsystem.components.lists.DSTableCell
import dev.opencode.designsystem.components.lists.DSTableColumn
import dev.opencode.designsystem.components.lists.DSTableDirection
import dev.opencode.designsystem.components.lists.DSTableSort
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarLeading
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.spec.DSGlyph
import java.util.Locale

/** One walk of the log. [month] and [day] are in 2025. */
internal class LoggedWalk(
    val name: String,
    val month: Int,
    val day: Int,
    val km: Double,
    val minutes: Int,
    val climb: Int,
) {
    val speed: Double get() = km / minutes * 60

    val cells: List<String>
        get() =
            listOf(
                name,
                "$day ${if (month == 5) "May" else "Jun"}",
                oneDigit(km) + " km",
                if (minutes <
                    60
                ) {
                    "$minutes min"
                } else if (minutes % 60 == 0) {
                    "${minutes / 60} h"
                } else {
                    "${minutes / 60} h ${minutes % 60} min"
                },
                "$climb m",
                oneDigit(speed) + " km/h",
            )
}

private fun oneDigit(number: Double) = String.format(Locale.ROOT, "%.1f", number)

internal val loggedWalks =
    listOf(
        LoggedWalk("Morning walk", 6, 14, 4.2, 52, 38),
        LoggedWalk("Bakery and back", 6, 13, 2.6, 31, 12),
        LoggedWalk("River bend", 6, 12, 3.6, 43, 25),
        LoggedWalk("Canal at dusk", 6, 10, 2.9, 36, 9),
        LoggedWalk("Hill path", 6, 9, 5.1, 80, 128),
        LoggedWalk("Old town loop", 6, 7, 6.8, 110, 74),
        LoggedWalk("Harbour and back", 6, 5, 2.9, 35, 8),
        LoggedWalk("Lake shore", 6, 3, 4.4, 55, 21),
        LoggedWalk("Lighthouse road", 6, 1, 7.2, 120, 96),
        LoggedWalk("Pine ridge", 5, 31, 8.3, 151, 240),
        LoggedWalk("Market round", 5, 29, 1.9, 26, 6),
        LoggedWalk("Two bridges", 5, 27, 3.8, 47, 18),
        LoggedWalk("Orchard lane", 5, 25, 5.6, 71, 63),
        LoggedWalk("Long way home", 5, 24, 9.4, 136, 87),
        LoggedWalk("Mill pond", 5, 22, 2.2, 29, 11),
        LoggedWalk("North beach", 5, 20, 6.1, 88, 15),
    )

private const val DATE = 1

/** Sorted by the amounts and the day themselves and not by their words. */
internal fun List<LoggedWalk>.sortedBy(sort: DSTableSort): List<LoggedWalk> {
    val order: Comparator<LoggedWalk> =
        when (sort.column) {
            0 -> compareBy { it.name }
            DATE -> compareBy({ it.month }, { it.day })
            2 -> compareBy { it.km }
            3 -> compareBy { it.minutes }
            4 -> compareBy { it.climb }
            else -> compareBy { it.speed }
        }
    return sortedWith(if (sort.direction == DSTableDirection.ascending) order else order.reversed())
}

/** A long table with more columns than fit. */
@Composable
internal fun WalksScreen(place: SampleScreenPlace) {
    val scroll = rememberScrollState()
    var sort by sample("sort") { DSTableSort(DATE, DSTableDirection.descending) }
    SampleScaffold(
        topBar = {
            DSTopBar(
                title = "Walk log",
                leading = DSTopBarLeading.back,
                onLeading = place.onBack,
                leadingLabel = "Back",
                actions = listOf(DSBarAction(DSGlyph.filter, "Filter", onClick = tapNotice("Filter"))),
                scrolled = scroll.isScrolled(),
            )
        },
        scroll = scroll,
    ) {
        ScreenColumn {
            val all = oneDigit(loggedWalks.sumOf { it.km })
            DSText("${loggedWalks.size} walks, $all km", role = DSTextRole.caption, tone = DSTextTone.muted)
            DSTable(
                columns =
                    listOf("Walk", "Date", "Distance", "Time", "Climb", "Speed").mapIndexed { index, label ->
                        DSTableColumn(label, if (index > DATE) DSTableAlign.number else DSTableAlign.start, sortable = true)
                    },
                rows = loggedWalks.sortedBy(sort).map { walk -> walk.cells.map(::DSTableCell) },
                accessibilityLabel = "Walks",
                sort = sort,
                onSort = { sort = it },
                ascendingLabel = "Ascending",
                unsortedLabel = "Not sorted",
                descendingLabel = "Descending",
            )
        }
    }
}
