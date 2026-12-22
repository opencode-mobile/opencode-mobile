package dev.opencode.mobile.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class OpenCodeChipRowsSplitTest {
    private fun widths(
        widths: List<Int>,
        rows: List<IntRange>,
        spacing: Int,
    ): List<Int> = rows.map { range -> OpenCodeChipRowsSplit.rowWidth(range.map { widths[it] }, spacing) }

    @Test
    fun noChipsIsNoRows() {
        assertEquals(emptyList<IntRange>(), OpenCodeChipRowsSplit.rows(emptyList(), spacing = 8))
    }

    @Test
    fun oneChipIsOneRow() {
        assertEquals(listOf(0..0), OpenCodeChipRowsSplit.rows(listOf(120), spacing = 8))
    }

    @Test
    fun twoChipsTakeARowEach() {
        assertEquals(listOf(0..0, 1..1), OpenCodeChipRowsSplit.rows(listOf(50, 200), spacing = 8))
    }

    @Test
    fun keepsOrderInContiguousRows() {
        val chips = listOf(40, 90, 60, 120, 80, 70, 100, 50, 110, 90)
        val rows = OpenCodeChipRowsSplit.rows(chips, spacing = 8)
        assertEquals(2, rows.size)
        assertEquals((0 until chips.size).toList(), rows.flatMap { it.toList() })
    }

    @Test
    fun balancesTheWidestRow() {
        val chips = listOf(40, 90, 60, 120, 80, 70, 100, 50, 110, 90)
        val spacing = 8
        val rows = OpenCodeChipRowsSplit.rows(chips, spacing)
        val best =
            (1 until chips.size).minOf { k ->
                maxOf(
                    OpenCodeChipRowsSplit.rowWidth(chips.subList(0, k), spacing),
                    OpenCodeChipRowsSplit.rowWidth(chips.subList(k, chips.size), spacing),
                )
            }
        assertEquals(best, widths(chips, rows, spacing).max())
    }

    @Test
    fun equalChipsSplitInHalf() {
        assertEquals(listOf(0..1, 2..3), OpenCodeChipRowsSplit.rows(List(4) { 100 }, spacing = 8))
    }

    @Test
    fun tieGivesTheFirstRowMore() {
        assertEquals(listOf(0..2, 3..4), OpenCodeChipRowsSplit.rows(List(5) { 100 }, spacing = 8))
    }

    @Test
    fun oneVeryWideChipSetsTheWidth() {
        val chips = listOf(60, 70, 1000, 50, 40)
        val rows = OpenCodeChipRowsSplit.rows(chips, spacing = 8)
        // Every split has the wide chip's row as the widest; the narrowest such row wins.
        assertEquals(listOf(0..1, 2..4), rows)
        assertEquals(1000 + 50 + 40 + 2 * 8, widths(chips, rows, 8).max())
    }

    @Test
    fun moreRowsThanChipsGivesARowEach() {
        assertEquals(listOf(0..0, 1..1), OpenCodeChipRowsSplit.rows(listOf(30, 40), spacing = 8, rows = 4))
    }

    @Test
    fun threeRowsBalance() {
        assertEquals(listOf(0..1, 2..3, 4..5), OpenCodeChipRowsSplit.rows(List(6) { 100 }, spacing = 8, rows = 3))
    }

    @Test
    fun fittingUsesOneRowWhenItFits() {
        // 100 + 8 + 100 + 8 + 100 = 316
        assertEquals(listOf(0..2), OpenCodeChipRowsSplit.fitting(List(3) { 100 }, spacing = 8, maxRows = 2, available = 316))
    }

    @Test
    fun fittingSplitsWhenOneRowOverflows() {
        assertEquals(listOf(0..1, 2..2), OpenCodeChipRowsSplit.fitting(List(3) { 100 }, spacing = 8, maxRows = 2, available = 315))
    }

    @Test
    fun fittingUsesMaxRowsWhenUnknownOrNothingFits() {
        assertEquals(listOf(0..1, 2..2), OpenCodeChipRowsSplit.fitting(List(3) { 100 }, spacing = 8, maxRows = 2, available = null))
        assertEquals(listOf(0..1, 2..3), OpenCodeChipRowsSplit.fitting(List(4) { 300 }, spacing = 8, maxRows = 2, available = 200))
    }
}
