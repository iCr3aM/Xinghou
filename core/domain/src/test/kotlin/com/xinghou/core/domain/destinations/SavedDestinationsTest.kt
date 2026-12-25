package com.xinghou.core.domain.destinations

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SavedDestinationsTest {

    private val available = setOf("mars_029", "earth_everest", "moon_017", "jupiter_044", "earth_tokyo")

    @Test
    fun normalize_fallsBackToDefaultsWhenEmptyOrUnknown() {
        assertEquals(SavedDestinations.DefaultIds, SavedDestinations.normalize(null, available))
        assertEquals(SavedDestinations.DefaultIds, SavedDestinations.normalize(emptyList(), available))
        assertEquals(
            SavedDestinations.DefaultIds,
            SavedDestinations.normalize(listOf("unknown", "also_unknown"), available),
        )
        assertEquals(listOf("earth_tokyo"), SavedDestinations.normalize(listOf("earth_tokyo", "earth_tokyo"), available))
    }

    @Test
    fun normalize_fallsBackToFirstAvailableWhenDefaultsMissing() {
        assertEquals(listOf("earth_tokyo"), SavedDestinations.normalize(null, setOf("earth_tokyo")))
    }

    @Test
    fun ensureContains_addsSelectedBodyOnce() {
        val saved = listOf("mars_029", "moon_017")
        assertEquals(listOf("mars_029", "moon_017", "earth_tokyo"),
            SavedDestinations.ensureContains(saved, available, "earth_tokyo"))
        assertEquals(saved, SavedDestinations.ensureContains(saved, available, "moon_017"))
        assertEquals(saved, SavedDestinations.ensureContains(saved, available, "unknown"))
    }

    @Test
    fun add_dedupesAndRejectsUnknown() {
        val saved = listOf("mars_029")
        assertEquals(listOf("mars_029", "earth_tokyo"), SavedDestinations.add(saved, available, "earth_tokyo"))
        assertEquals(saved, SavedDestinations.add(saved, available, "mars_029"))
        assertEquals(saved, SavedDestinations.add(saved, available, "unknown"))
    }

    @Test
    fun remove_keepsAtLeastOneItem() {
        val saved = listOf("mars_029", "moon_017")
        assertEquals(listOf("mars_029"), SavedDestinations.remove(saved, "moon_017"))
        assertEquals(listOf("mars_029"), SavedDestinations.remove(listOf("mars_029"), "mars_029"))
        assertEquals(saved, SavedDestinations.remove(saved, "unknown"))
    }

    @Test
    fun neighborAfterRemoval_switchesToAdjacentSelected() {
        val saved = listOf("a", "b", "c")
        assertEquals("c", SavedDestinations.neighborAfterRemoval(saved, "b", "b"))
        assertEquals("b", SavedDestinations.neighborAfterRemoval(saved, "a", "a"))
        assertEquals("b", SavedDestinations.neighborAfterRemoval(saved, "c", "c"))
        assertEquals("a", SavedDestinations.neighborAfterRemoval(saved, "b", "a"))
    }

    @Test
    fun nextAndPrevious_wrapAround() {
        val saved = listOf("a", "b", "c")
        assertEquals("b", SavedDestinations.next(saved, "a"))
        assertEquals("a", SavedDestinations.next(saved, "c"))
        assertEquals("c", SavedDestinations.previous(saved, "a"))
        assertEquals("b", SavedDestinations.previous(saved, "c"))
        assertNull(SavedDestinations.next(emptyList(), "a"))
        assertNull(SavedDestinations.previous(emptyList(), "a"))
    }

    @Test
    fun add_respectsUnifiedCapOfTen() {
        val many = (1..12).map { "b$it" }.toSet()
        var saved = emptyList<String>()
        for (id in many) saved = SavedDestinations.add(saved, many, id)
        assertEquals(SavedDestinations.MaxCount, saved.size)
        assertEquals(saved, SavedDestinations.add(saved, many, "b99".also { /* unknown */ }))
    }

    @Test
    fun direction_reportsForwardAndBackward() {
        val saved = listOf("a", "b", "c")
        assertEquals(1, SavedDestinations.direction(saved, "a", "b"))
        assertEquals(-1, SavedDestinations.direction(saved, "c", "b"))
        assertEquals(1, SavedDestinations.direction(saved, "c", "a"))
        assertEquals(-1, SavedDestinations.direction(saved, "a", "c"))
    }

    @Test
    fun noticeAfterMutation_clearsOnResetOrSavedListChange() {
        val warning = "至少保留 1 个目的地"
        assertEquals(warning, SavedDestinations.noticeAfterMutation(warning))
        assertEquals("", SavedDestinations.noticeAfterMutation(warning, resetConfirmed = true))
        assertEquals("", SavedDestinations.noticeAfterMutation(warning, savedIdsChanged = true))
        assertEquals("", SavedDestinations.noticeAfterMutation(""))
    }
}
