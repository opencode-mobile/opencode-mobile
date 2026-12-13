package dev.opencode.mobile.domain.icon

import dev.opencode.mobile.theme.LetterAccent
import org.junit.Assert.assertEquals
import org.junit.Test

class BadgeColorAssignmentTest {
    @Test
    fun hash_matchesTheSharedVectors() {
        val vectors =
            listOf(
                Triple("", 5381u, 5),
                Triple("a", 177670u, 6),
                Triple("/repo", 194101130u, 2),
                Triple("/Users/example/Projects/web-app", 4272118389u, 5),
                Triple("srv-studio", 1759669157u, 5),
                Triple("/home/example/проект", 746746551u, 7),
                Triple("/Users/example/🚀", 574519641u, 1),
            )
        vectors.forEach { (key, hash, slot) ->
            assertEquals(key, hash, BadgeColorAssignment.hash(key))
            assertEquals(key, slot, BadgeColorAssignment.slot(key))
        }
    }

    @Test
    fun v1_freshScopeSpreadsEightKeysOverEveryAccent() {
        val keys = ('a'..'h').map { "/p/$it" }
        val result = BadgeColorAssignment.resolve(keys.map { BadgeColorItem(it) }, emptyMap())

        assertEquals(
            listOf(
                LetterAccent.Cyan,
                LetterAccent.Blue,
                LetterAccent.Violet,
                LetterAccent.Rose,
                LetterAccent.Red,
                LetterAccent.Amber,
                LetterAccent.Lime,
                LetterAccent.Green,
            ),
            keys.map { result.colors.getValue(it) },
        )
        assertEquals(keys.associateWith { result.colors.getValue(it).id }, result.nextStored)
    }

    @Test
    fun v2_pickedAndStoredColorsCountAndRemovedKeysAreDropped() {
        val result =
            BadgeColorAssignment.resolve(
                listOf(
                    BadgeColorItem("/p/a", picked = LetterAccent.Blue),
                    BadgeColorItem("/p/b"),
                    BadgeColorItem("/p/c"),
                ),
                mapOf("/p/b" to "blue", "/p/gone" to "red"),
            )

        assertEquals(
            mapOf("/p/a" to LetterAccent.Blue, "/p/b" to LetterAccent.Blue, "/p/c" to LetterAccent.Violet),
            result.colors,
        )
        assertEquals(mapOf("/p/b" to "blue", "/p/c" to "violet"), result.nextStored)
    }

    @Test
    fun v3_addingAnItemKeepsTheStoredColors() {
        val first = BadgeColorAssignment.resolve(listOf("/p/a", "/p/b", "/p/c").map { BadgeColorItem(it) }, emptyMap())
        assertEquals(
            mapOf("/p/a" to LetterAccent.Cyan, "/p/b" to LetterAccent.Blue, "/p/c" to LetterAccent.Violet),
            first.colors,
        )

        val second =
            BadgeColorAssignment.resolve(
                listOf("/p/a", "/p/b", "/p/c", "/p/d").map { BadgeColorItem(it) },
                first.nextStored,
            )

        assertEquals(
            mapOf(
                "/p/a" to LetterAccent.Cyan,
                "/p/b" to LetterAccent.Blue,
                "/p/c" to LetterAccent.Violet,
                "/p/d" to LetterAccent.Rose,
            ),
            second.colors,
        )
    }

    @Test
    fun pickedItemKeepsItsPreviousStoredColorForLater() {
        val result =
            BadgeColorAssignment.resolve(
                listOf(BadgeColorItem("/p/a", picked = LetterAccent.Red)),
                mapOf("/p/a" to "cyan"),
            )

        assertEquals(mapOf("/p/a" to "cyan"), result.nextStored)
        assertEquals(LetterAccent.Red, result.colors["/p/a"])
    }

    @Test
    fun unknownStoredIdIsReassigned() {
        val result = BadgeColorAssignment.resolve(listOf(BadgeColorItem("/p/a")), mapOf("/p/a" to "teal"))

        assertEquals(LetterAccent.Cyan, result.colors["/p/a"])
        assertEquals(mapOf("/p/a" to "cyan"), result.nextStored)
    }

    @Test
    fun provisionalSkipsUsedAccents() {
        assertEquals(LetterAccent.Cyan, BadgeColorAssignment.provisional("/p/a", emptyMap()))
        assertEquals(LetterAccent.Blue, BadgeColorAssignment.provisional("/p/a", mapOf(LetterAccent.Cyan to 1)))
    }
}
