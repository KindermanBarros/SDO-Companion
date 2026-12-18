package com.kinderman.sdo.data.local

import com.kinderman.sdo.domain.model.Ability
import com.kinderman.sdo.domain.model.AbilityCatalogId
import com.kinderman.sdo.domain.model.ActiveModifier
import com.kinderman.sdo.domain.model.AuditableChoice
import com.kinderman.sdo.domain.model.BodyState
import com.kinderman.sdo.domain.model.CatalogEntryId
import com.kinderman.sdo.domain.model.CatalogReference
import com.kinderman.sdo.domain.model.CharacterDivineAscension
import com.kinderman.sdo.domain.model.CharacterDivineRuntime
import com.kinderman.sdo.domain.model.CharacterProgression
import com.kinderman.sdo.domain.model.ChoiceKind
import com.kinderman.sdo.domain.model.ConditionInstance
import com.kinderman.sdo.domain.model.EntityId
import com.kinderman.sdo.domain.model.ItemCatalogId
import com.kinderman.sdo.domain.model.ItemState
import com.kinderman.sdo.domain.model.ScopedItemDefinition
import com.kinderman.sdo.domain.model.SourceRef
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

internal object CharacterPayloadCodec {
    private val canonicalJson = Json { encodeDefaults = true; ignoreUnknownKeys = true }

    @Serializable
    private data class ChoicePayload(
        val id: String,
        val kind: String,
        val optionType: String,
        val optionId: String,
        val optionRevision: Int,
        val source: SourceRef,
        val grantedEntityIds: List<String>,
        val chosenAt: Long,
    )

    fun isCanonicalAbilitiesPayloadValid(value: String): Boolean = value.isBlank() ||
        runCatching { canonicalJson.decodeFromString(ListSerializer(Ability.serializer()), value) }.isSuccess

    fun isCanonicalBodyPayloadValid(value: String): Boolean = value.isBlank() ||
        runCatching { canonicalJson.decodeFromString(BodyState.serializer(), value) }.isSuccess

    fun isCanonicalConditionsPayloadValid(value: String): Boolean = value.isBlank() ||
        runCatching { canonicalJson.decodeFromString(ListSerializer(ConditionInstance.serializer()), value) }.isSuccess

    fun isActiveModifiersPayloadValid(value: String): Boolean = value.isBlank() ||
        runCatching { canonicalJson.decodeFromString(ListSerializer(ActiveModifier.serializer()), value) }.isSuccess

    fun isCanonicalItemsPayloadValid(value: String): Boolean = value.isBlank() ||
        runCatching { canonicalJson.decodeFromString(ListSerializer(ItemState.serializer()), value) }.isSuccess

    fun scopedItemCatalogToString(value: List<ScopedItemDefinition>): String =
        canonicalJson.encodeToString(ListSerializer(ScopedItemDefinition.serializer()), value)

    fun stringToScopedItemCatalog(value: String): List<ScopedItemDefinition> = value.takeIf(String::isNotBlank)
        ?.let { runCatching { canonicalJson.decodeFromString(ListSerializer(ScopedItemDefinition.serializer()), it) }.getOrDefault(emptyList()) }
        .orEmpty()

    fun isScopedItemCatalogPayloadValid(value: String): Boolean = value.isBlank() ||
        runCatching { canonicalJson.decodeFromString(ListSerializer(ScopedItemDefinition.serializer()), value) }.isSuccess

    fun divineAscensionToString(value: CharacterDivineAscension): String =
        if (value == CharacterDivineAscension()) {
            ""
        } else {
            canonicalJson.encodeToString(CharacterDivineAscension.serializer(), value)
        }

    fun stringToDivineAscension(value: String): CharacterDivineAscension =
        value.takeIf(String::isNotBlank)
            ?.let { runCatching { canonicalJson.decodeFromString(CharacterDivineAscension.serializer(), it) }.getOrNull() }
            ?: CharacterDivineAscension()

    fun divineRuntimeToString(value: CharacterDivineRuntime): String =
        if (value == CharacterDivineRuntime()) {
            ""
        } else {
            canonicalJson.encodeToString(CharacterDivineRuntime.serializer(), value)
        }

    fun stringToDivineRuntime(value: String): CharacterDivineRuntime =
        value.takeIf(String::isNotBlank)
            ?.let { runCatching { canonicalJson.decodeFromString(CharacterDivineRuntime.serializer(), it) }.getOrNull() }
            ?: CharacterDivineRuntime()

    fun progressionToString(value: CharacterProgression): String = canonicalJson.encodeToString(
        ListSerializer(ChoicePayload.serializer()),
        value.choices.map { choice ->
            val (type, id) = when (val optionId = choice.option.id) {
                is AbilityCatalogId -> "ability" to optionId.value
                is ItemCatalogId -> "item" to optionId.value
                is CatalogEntryId -> "catalog" to optionId.value
                is EntityId -> "entity" to optionId.value
                else -> "entity" to optionId.toString()
            }
            ChoicePayload(
                choice.id.value,
                choice.kind.name,
                type,
                id,
                choice.option.revision,
                choice.source,
                choice.grantedEntityIds.map(EntityId::value),
                choice.chosenAt,
            )
        },
    )

    fun stringToCanonicalProgression(value: String): CharacterProgression = value.takeIf(String::isNotBlank)?.let { payload ->
        runCatching {
            CharacterProgression(
                canonicalJson.decodeFromString(ListSerializer(ChoicePayload.serializer()), payload).map { choice ->
                    val option = when (choice.optionType) {
                        "ability" -> CatalogReference(AbilityCatalogId(choice.optionId), choice.optionRevision)
                        "item" -> CatalogReference(ItemCatalogId(choice.optionId), choice.optionRevision)
                        "catalog" -> CatalogReference(CatalogEntryId(choice.optionId), choice.optionRevision)
                        else -> CatalogReference(EntityId(choice.optionId), choice.optionRevision)
                    }
                    AuditableChoice(
                        EntityId(choice.id),
                        ChoiceKind.valueOf(choice.kind),
                        option,
                        choice.source,
                        choice.grantedEntityIds.map(::EntityId),
                        choice.chosenAt,
                    )
                },
            )
        }.getOrDefault(CharacterProgression())
    } ?: CharacterProgression()

    fun isProgressionPayloadValid(value: String): Boolean = value.isBlank() || runCatching {
        canonicalJson.decodeFromString(ListSerializer(ChoicePayload.serializer()), value)
    }.isSuccess
}
