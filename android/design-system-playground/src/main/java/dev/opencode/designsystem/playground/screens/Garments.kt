package dev.opencode.designsystem.playground.screens

import androidx.compose.ui.graphics.vector.ImageVector

// Clothes for the shop screens, drawn by us on nothing. Each has two colours.

private fun garment(body: String): ImageVector = drawing(60, 80, body)

private fun coat(
    a: String,
    b: String,
) = garment(
    """
    <path d="M22 14l8 5 8-5 11 7 5 30-7 2-4-17 1 34H16l1-34-4 17-7-2 5-30z" fill="$a"/><path d="M22 14l8 5 8-5-3 14-5 6-5-6z" fill="$b"/>
    <path d="M30 34v36" fill="none" stroke="$b" stroke-width="1.2"/><circle cx="33" cy="42" r="1.2" fill="$b"/><circle cx="33" cy="51" r="1.2" fill="$b"/>
    """,
)

private fun jumper(
    a: String,
    b: String,
) = garment(
    """
    <path d="M22 20q8 5 16 0l11 6 6 28-7 2-5-15v23H17V41l-5 15-7-2 6-28z" fill="$a"/><path d="M17 44h26v5H17zM17 54h26v3H17z" fill="$b"/>
    <path d="M22 20q8 5 16 0" fill="none" stroke="$b" stroke-width="2"/>
    """,
)

private fun trousers(
    a: String,
    b: String,
) = garment("""<path d="M19 10h22l5 60H33l-3-40-3 40H14z" fill="$a"/><path d="M19 10h22l.4 5H18.6z" fill="$b"/>""")

private fun boot(
    a: String,
    b: String,
) = garment(
    """
    <path d="M20 18h17v27q0 5 9 8 6 2 6 9H18z" fill="$a"/><path d="M17 62h36v5H29l-1 3H17z" fill="$b"/>
    <path d="M37 24v16" fill="none" stroke="$b" stroke-width="2"/>
    """,
)

private fun satchel(
    a: String,
    b: String,
) = garment(
    """
    <path d="M18 38q0-22 12-22t12 22" fill="none" stroke="$b" stroke-width="2.5"/><rect x="10" y="36" width="40" height="28" rx="4" fill="$a"/>
    <path d="M10 40q20 16 40 0" fill="none" stroke="$b" stroke-width="1.6"/><circle cx="30" cy="48" r="2" fill="$b"/>
    """,
)

/** A clothes rail in a room, [width] by [height] units, for the large pictures: the wall, the floor and what hangs there. */
internal fun rail(
    wall: String,
    floor: String,
    hangs: List<String>,
    width: Int = 160,
    height: Int = 90,
): ImageVector {
    val (a, b, c) = hangs
    val rug = height * FLOOR
    return drawing(
        width,
        height,
        """
        <rect width="$width" height="$height" fill="$wall"/><rect y="$rug" width="$width" height="${height - rug}" fill="$floor"/>
        <g transform="translate(${width / 2f - 60} ${height * RAIL_FOOT - 72})"><path d="M12 72V6h96v66" fill="none" stroke="#2b2b2b" stroke-width="2"/>
        <path d="M26 8l-9 8v34h20V16l-9-8z" fill="$a"/><path d="M56 8l-11 9 2 44h20l2-44-11-9z" fill="$b"/><path d="M90 8l-9 8v28h20V16l-9-8z" fill="$c"/></g>
        """,
    )
}

/** How far down the floor starts and the rail stands. */
private const val FLOOR = 0.8f
private const val RAIL_FOOT = 0.86f

/** Something the shop sells. [was] and [off] when it costs less now, [lowest] with the lowest price of the month and how far under it this is. */
internal class Ware(
    val maker: String,
    val name: String,
    val now: String,
    val art: ImageVector,
    val was: String? = null,
    val off: String? = null,
    val kept: Boolean = false,
    val lowest: Pair<String, String>? = null,
)

internal val longCoat =
    Ware(
        maker = "Otter & Oak",
        name = "Long coat with horn buttons",
        now = "€ 129.00",
        art = coat("#7a4b2c", "#4c2c18"),
        was = "€ 184.00",
        off = "-30%",
        kept = true,
        lowest = "€ 141.00" to "-9%",
    )
internal val boatJumper = Ware("Tuesday Mill", "Striped boat jumper", "€ 58.50", jumper("#2f4a6d", "#e9e2d2"))
internal val rainBoots = Ware("Pell", "Rain boots, low heel", "€ 74.00", boot("#3f5d45", "#22301f"))
internal val wideTrousers =
    Ware("Otter & Oak", "Wide canvas trousers", "€ 41.00", trousers("#b98a3c", "#7d5a20"), was = "€ 82.00", off = "-50%")
internal val halfMoon = Ware("Lindqvist Bags", "Half moon satchel", "€ 96.00", satchel("#8c2f39", "#4f161d"), kept = true)
internal val gardenJacket = Ware("Tuesday Mill", "Garden jacket in wax cotton", "€ 110.00", coat("#56663f", "#333f24"))
