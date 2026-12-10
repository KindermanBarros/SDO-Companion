package com.kinderman.sdo.domain.catalog

import com.kinderman.sdo.domain.model.Achievement
import kotlinx.serialization.json.Json
import kotlinx.serialization.Serializable

@Serializable
private data class AchievementCatalogDocument(val schemaVersion: Int, val entries: List<Achievement>)

object AchievementCatalog {
    val entries: List<Achievement> by lazy {
        val text = requireNotNull(javaClass.getResourceAsStream("/achievements.json"))
            .bufferedReader().use { it.readText() }
        Json { ignoreUnknownKeys = true }.decodeFromString<AchievementCatalogDocument>(text).also {
            require(it.schemaVersion == 1)
        }.entries.also { entries ->
            require(entries.size >= 100 && entries.all { it.isValid() })
            require(entries.map { it.id }.distinct().size == entries.size)
        }
    }

    fun find(id: String?): Achievement? = entries.firstOrNull { it.id == id }
}
