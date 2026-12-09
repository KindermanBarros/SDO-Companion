package com.kinderman.sdo.data.local

import com.kinderman.sdo.domain.model.CharacterAchievements
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object AchievementCodec {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; encodeDefaults = true }
    fun encode(value: CharacterAchievements): String = json.encodeToString(value).also {
        require(it.toByteArray(Charsets.UTF_8).size <= 240_000)
    }
    fun decode(value: String): CharacterAchievements {
        if (value.isBlank() || value.toByteArray(Charsets.UTF_8).size > 240_000) return CharacterAchievements()
        return runCatching {
            json.decodeFromString<CharacterAchievements>(value).also { state ->
                require(state.custom.size <= 100 && state.custom.all { it.isValid() })
                require(state.awards.size <= 200 && state.awards.map { it.achievementId }.distinct().size == state.awards.size)
                require(state.custom.map { it.id }.distinct().size == state.custom.size)
                require(state.featuredId == null || state.awards.any { it.achievementId == state.featuredId })
            }
        }.getOrDefault(CharacterAchievements())
    }
}
