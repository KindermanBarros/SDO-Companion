package com.kinderman.sdo.domain.model

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** Spark stores editable passives independently of the protected ascension profile. */
object DivineSheetPayloads {
    const val PASSIVES_FIELD = "divinePassivesPayload"
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
    private val passiveList = ListSerializer(DivinePassiveCapability.serializer())

    fun encodeAscension(ascension: CharacterDivineAscension): String {
        val protected = ascension.copy(passiveCapabilities = emptyList())
        if (protected == CharacterDivineAscension()) return ""
        val profile = json.encodeToJsonElement(CharacterDivineAscension.serializer(), protected).jsonObject
        return JsonObject(profile - "passiveCapabilities").toString()
    }

    fun encodePassives(passives: List<DivinePassiveCapability>): String =
        json.encodeToString(passiveList, passives)

    fun decodePassives(payload: String): List<DivinePassiveCapability>? {
        if (payload.isBlank()) return null
        return runCatching { json.decodeFromString(passiveList, payload) }.getOrNull()
    }

    fun applyAscension(payload: String, current: CharacterDivineAscension): CharacterDivineAscension {
        if (payload.isBlank()) return CharacterDivineAscension(passiveCapabilities = current.passiveCapabilities)
        return runCatching {
            val profile = json.parseToJsonElement(payload).jsonObject
            val ascension = json.decodeFromJsonElement(CharacterDivineAscension.serializer(), profile)
            if ("passiveCapabilities" in profile) ascension
            else ascension.copy(passiveCapabilities = current.passiveCapabilities)
        }.getOrDefault(current)
    }
}
