package com.freepix.stickerstudio.core

data class PackSummary(
    val id: String,
    val title: String,
    val category: String = "General",
    val stickerCount: Int = 0,
    val isFavorite: Boolean = false
) {
    init {
        require(id.isNotBlank()) { "Pack id is required" }
        require(title.isNotBlank()) { "Pack title is required" }
        require(category.isNotBlank()) { "Pack category is required" }
        require(stickerCount >= 0) { "Sticker count cannot be negative" }
    }
}

object PackCatalog {
    fun search(packs: List<PackSummary>, query: String): List<PackSummary> {
        val term = query.trim()
        if (term.isEmpty()) return packs
        return packs.filter {
            it.title.contains(term, ignoreCase = true) ||
                it.category.contains(term, ignoreCase = true)
        }
    }

    fun favorites(packs: List<PackSummary>): List<PackSummary> =
        packs.filter { it.isFavorite }

    fun inCategory(packs: List<PackSummary>, category: String): List<PackSummary> =
        packs.filter { it.category.equals(category.trim(), ignoreCase = true) }

    fun rename(pack: PackSummary, newTitle: String): PackSummary {
        require(newTitle.isNotBlank()) { "Pack title cannot be blank" }
        return pack.copy(title = newTitle.trim().take(32))
    }

    fun toggleFavorite(pack: PackSummary): PackSummary =
        pack.copy(isFavorite = !pack.isFavorite)

    fun remove(packs: List<PackSummary>, id: String): List<PackSummary> =
        packs.filterNot { it.id == id }
}
