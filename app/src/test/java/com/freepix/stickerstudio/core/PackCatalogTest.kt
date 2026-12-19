package com.freepix.stickerstudio.core

import org.junit.Assert.*
import org.junit.Test

class PackCatalogTest {
    private val packs = listOf(
        PackSummary("a", "Cats", "Animals", 4, true),
        PackSummary("b", "Travel", "Places", 8, false),
        PackSummary("c", "Cute Animals", "Animals", 2, false)
    )

    @Test fun searchMatchesTitleAndCategoryCaseInsensitively() {
        assertEquals(listOf("a", "c"), PackCatalog.search(packs, "animal").map { it.id })
        assertEquals(listOf("b"), PackCatalog.search(packs, "TRAVEL").map { it.id })
    }

    @Test fun emptySearchReturnsAllPacks() {
        assertEquals(packs, PackCatalog.search(packs, "  "))
    }

    @Test fun favoritesOnlyReturnsFavoritePacks() {
        assertEquals(listOf("a"), PackCatalog.favorites(packs).map { it.id })
    }

    @Test fun categoryFilterIgnoresCase() {
        assertEquals(listOf("a", "c"), PackCatalog.inCategory(packs, "animals").map { it.id })
    }

    @Test fun renameTrimsAndLimitsTitle() {
        assertEquals("New Pack", PackCatalog.rename(packs[0], "  New Pack  ").title)
        assertEquals(32, PackCatalog.rename(packs[0], "x".repeat(50)).title.length)
    }

    @Test(expected = IllegalArgumentException::class)
    fun renameRejectsBlankTitle() {
        PackCatalog.rename(packs[0], "  ")
    }

    @Test fun favoriteCanBeToggled() {
        assertFalse(PackCatalog.toggleFavorite(packs[0]).isFavorite)
    }

    @Test fun removeDeletesOnlyMatchingPack() {
        assertEquals(listOf("a", "c"), PackCatalog.remove(packs, "b").map { it.id })
    }
}
