package com.kinderman.sdo.data.sync

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import com.kinderman.sdo.data.local.CharacterConverters
import com.kinderman.sdo.data.local.CharacterRecord
import com.kinderman.sdo.domain.model.AttributeValue
import com.kinderman.sdo.domain.model.ItemQuality
import com.kinderman.sdo.domain.model.MAX_SPARK_ITEM_FIELD_TARGETS_PER_OPERATION
import com.kinderman.sdo.domain.model.MAX_SPARK_TARGETS_PER_OPERATION
import com.kinderman.sdo.domain.model.OperationType
import com.kinderman.sdo.domain.model.ResourceValue
import com.kinderman.sdo.domain.model.SkillValue
import com.kinderman.sdo.domain.model.SparkTargetSpec
import com.kinderman.sdo.domain.model.defaultAttributes
import com.kinderman.sdo.domain.model.isWithinSparkTransactionBudget
import kotlinx.serialization.json.Json

data class SparkItemBundle(
    val document: Map<String, Any?>,
    val fields: Map<String, Map<String, Any?>>,
)

data class SparkSheetDocuments(
    val root: Map<String, Any?>,
    val fields: Map<String, Map<String, Any?>>,
    val items: Map<String, SparkItemBundle>,
    val mediaAvatar: Map<String, Any?>? = null,
    val localPhotoUri: String = "",
)

data class SparkTargetWrite(
    val target: SparkTargetSpec,
    val documentData: Map<String, Any?>,
    val isMedia: Boolean = false,
)

data class SparkOperationBatch(
    val operationId: String,
    val type: OperationType,
    val targets: List<SparkTargetSpec>,
    val writes: List<SparkTargetWrite>,
    val payloadHash: String,
) {
    init {
        require(isWithinSparkTransactionBudget(targets)) {
            "Spark operation batch exceeds budget (targets=${targets.size}, " +
                "max=$MAX_SPARK_TARGETS_PER_OPERATION or $MAX_SPARK_ITEM_FIELD_TARGETS_PER_OPERATION with ITEM_FIELD)."
        }
    }
}

internal data class EncodedAvatar(
    val preset: String,
    val mediaDoc: Map<String, Any?>?,
    val localPhotoUri: String,
)

/**
 * Lossless Spark v2 wire codec converting [CharacterRecord] to/from Firestore protocol v2 documents
 * (characters root, fields, items, granular item fields, and media/avatar) and chunking
 * mutations into bounded batches within Spark's Rules access budget.
 */
object SparkWireCodec {
    const val PROTOCOL_VERSION = 2
    const val SCHEMA_VERSION = 2
    const val MAX_AVATAR_THUMBNAIL_BYTES = 65_536
    const val MAX_AVATAR_DIMENSION_PX = 256

    internal val gson: Gson = GsonBuilder().serializeNulls().create()
    private val itemQualityDeserializer = JsonDeserializer { json, _, _ ->
        val raw = json?.takeIf { it.isJsonPrimitive }?.asString?.trim().orEmpty()
        ItemQuality.entries.firstOrNull {
            it.name.equals(raw, ignoreCase = true) || it.label.equals(raw, ignoreCase = true)
        } ?: ItemQuality.COMMON
    }
    internal val plainGson: Gson = GsonBuilder()
        .registerTypeAdapter(ItemQuality::class.java, itemQualityDeserializer)
        .create()
    internal val converters = CharacterConverters()
    internal val canonicalJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun toSparkDocuments(
        record: CharacterRecord,
        revision: Long = 1L,
        fieldRevisions: Map<String, Long> = emptyMap(),
        lastOperationId: String = "seed",
        updatedBy: String = record.lastEditedBy.ifBlank { record.ownerId },
        updatedAt: Long = record.updatedAt,
        authorizedCampaignId: String = "",
    ): SparkSheetDocuments = encodeSparkDocuments(
        record = record,
        meta = WireEncodeMeta(
            revision = revision,
            fieldRevisions = fieldRevisions,
            lastOperationId = lastOperationId,
            updatedBy = updatedBy,
            updatedAt = updatedAt,
            authorizedCampaignId = authorizedCampaignId,
        ),
    )

    fun fromSparkDocuments(docs: SparkSheetDocuments): CharacterRecord = decodeSparkDocuments(docs)

    /**
     * Produces bounded operation batches satisfying Spark's Rules access budget
     * (at most 5 targets when any ITEM_FIELD is included, otherwise at most 7 targets).
     */
    fun buildOperationBatches(
        before: CharacterRecord?,
        after: CharacterRecord,
        operationIdPrefix: String,
        actorUid: String,
        existingRevisions: Map<String, Long> = emptyMap(),
        sheetRevision: Long = 0L,
        updatedAt: Long = after.updatedAt,
        authorizedCampaignId: String = "",
        skipDefaultFieldsOnCreate: Boolean = false,
        tombstonedItemIds: Set<String> = emptySet(),
    ): List<SparkOperationBatch> = buildSparkOperationBatches(
        before = before,
        after = after,
        actors = BatchBuildActors(
            operationIdPrefix = operationIdPrefix,
            actorUid = actorUid,
            updatedAt = updatedAt,
            authorizedCampaignId = authorizedCampaignId,
        ),
        state = BatchBuildState(
            existingRevisions = existingRevisions,
            sheetRevision = sheetRevision,
            skipDefaultFieldsOnCreate = skipDefaultFieldsOnCreate,
            tombstonedItemIds = tombstonedItemIds,
        ),
    )

    fun isPresetAvatar(photoUri: String): Boolean =
        photoUri.startsWith("preset:", ignoreCase = true)

    fun isLocalOnlyPhotoUri(photoUri: String): Boolean {
        if (photoUri.isBlank() || isPresetAvatar(photoUri)) return false
        if (photoUri.startsWith("data:image/", ignoreCase = true)) {
            return photoUri.toByteArray(Charsets.UTF_8).size > MAX_AVATAR_THUMBNAIL_BYTES
        }
        return true
    }

    internal fun encodeAvatar(photoUri: String, updatedBy: String, updatedAt: Long): EncodedAvatar {
        if (photoUri.isBlank()) return EncodedAvatar("", null, "")
        if (isPresetAvatar(photoUri)) return EncodedAvatar(photoUri, null, "")
        if (photoUri.startsWith("data:image/", ignoreCase = true)) {
            val byteSize = photoUri.toByteArray(Charsets.UTF_8).size
            if (byteSize <= MAX_AVATAR_THUMBNAIL_BYTES) {
                val mimeType = photoUri.substringAfter("data:", "image/jpeg").substringBefore(';').ifBlank { "image/jpeg" }
                val mediaDoc = linkedMapOf<String, Any?>(
                    "dataUri" to photoUri,
                    "mimeType" to mimeType,
                    "width" to MAX_AVATAR_DIMENSION_PX,
                    "height" to MAX_AVATAR_DIMENSION_PX,
                    "updatedBy" to updatedBy,
                    "updatedAt" to updatedAt,
                )
                return EncodedAvatar("", mediaDoc, photoUri)
            }
        }
        return EncodedAvatar("", null, photoUri)
    }

    internal fun resourceMap(value: ResourceValue): Map<String, Any?> = linkedMapOf(
        "current" to value.current.coerceAtLeast(0),
        "maximum" to value.maximum.coerceAtLeast(0),
        "adjustment" to value.adjustment,
    )

    internal fun decodeResource(raw: Any?, default: ResourceValue = ResourceValue()): ResourceValue {
        val map = asMap(raw)
        if (map.isEmpty()) return default
        return ResourceValue(
            current = asInt(map["current"]) ?: default.current,
            maximum = asInt(map["maximum"]) ?: default.maximum,
            adjustment = asInt(map["adjustment"]) ?: default.adjustment,
        )
    }

    internal fun decodeStringList(raw: Any?): List<String> =
        (raw as? List<*>)?.mapNotNull { it?.toString() }.orEmpty()

    internal fun decodeIntMap(raw: Any?): Map<String, Int> =
        asMap(raw).mapNotNull { (k, v) -> asInt(v)?.let { k to it } }.toMap(linkedMapOf())

    internal inline fun <reified T> decodeTypedList(raw: Any?): List<T> {
        val list = raw as? List<*> ?: return emptyList()
        val type = TypeToken.getParameterized(List::class.java, T::class.java).type
        return runCatching { plainGson.fromJson<List<T>>(plainGson.toJson(list), type) }.getOrDefault(emptyList())
    }

    internal fun toPlainList(value: List<*>): List<Any?> =
        plain(JsonParser.parseString(plainGson.toJson(value))) as? List<*> ?: emptyList()

    internal fun toPlainMap(value: Any): Map<String, Any?> =
        objectMap(JsonParser.parseString(plainGson.toJson(value)).asJsonObject)

    /** Accept pre-cutover Gson ID wrappers as well as canonical migration scalar IDs. */
    internal fun normalizeItemStateIds(value: Any?, key: String = ""): Any? = when {
        key in setOf("id", "ammoTypeId") && value is Map<*, *> &&
            value.keys == setOf("value") -> value["value"]
        value is Map<*, *> -> value.entries.associate {
            it.key.toString() to normalizeItemStateIds(it.value, it.key.toString())
        }
        value is List<*> -> value.map {
            normalizeItemStateIds(it, if (key == "containedItemIds") "id" else "")
        }
        else -> value
    }

    internal fun <T> fromPlainMap(map: Map<String, Any?>, clazz: Class<T>): T =
        plainGson.fromJson(plainGson.toJson(map), clazz)

    internal fun objectMap(value: JsonObject): Map<String, Any?> =
        value.entrySet().associate { it.key to plain(it.value) }

    internal fun plain(value: JsonElement?): Any? = when {
        value == null || value.isJsonNull -> null
        value.isJsonObject -> objectMap(value.asJsonObject)
        value.isJsonArray -> value.asJsonArray.map(::plain)
        value.asJsonPrimitive.isBoolean -> value.asBoolean
        value.asJsonPrimitive.isNumber -> value.asString.toLongOrNull() ?: value.asDouble
        else -> value.asString
    }

    internal fun asMap(raw: Any?): Map<String, Any?> =
        (raw as? Map<*, *>)?.entries?.associate { it.key.toString() to it.value } ?: emptyMap()

    internal fun asLong(raw: Any?): Long? = when (raw) {
        is Long -> raw
        is Int -> raw.toLong()
        is Number -> raw.toLong()
        is String -> raw.toLongOrNull()
        else -> null
    }

    internal fun asInt(raw: Any?): Int? = asLong(raw)?.toInt()

    internal fun orderSkillsDeterministically(acronym: String, skills: List<SkillValue>): List<SkillValue> {
        val defaultSkills = defaultAttributes()
            .firstOrNull { it.acronym.equals(acronym, ignoreCase = true) }
            ?.skills
            .orEmpty()
        val byName = LinkedHashMap<String, SkillValue>()
        defaultSkills.forEach { byName[it.name] = it }
        skills.forEach { byName[it.name] = it }
        val defaultOrder = defaultSkills.mapIndexed { idx, s -> s.name to idx }.toMap()
        return byName.values.sortedWith(compareBy({ defaultOrder[it.name] ?: Int.MAX_VALUE }, { it.name }))
    }

    internal fun orderAttributesDeterministically(attributes: List<AttributeValue>): List<AttributeValue> {
        val defaults = defaultAttributes()
        val byAcronym = LinkedHashMap<String, AttributeValue>()
        defaults.forEach { byAcronym[it.acronym] = it }
        attributes.forEach { attr ->
            val fallback = byAcronym[attr.acronym]
            byAcronym[attr.acronym] = attr.copy(
                name = attr.name.ifBlank { fallback?.name.orEmpty() },
                skills = orderSkillsDeterministically(attr.acronym, attr.skills),
            )
        }
        val defaultOrder = defaults.mapIndexed { idx, attr -> attr.acronym to idx }.toMap()
        return byAcronym.values.sortedWith(compareBy({ defaultOrder[it.acronym] ?: Int.MAX_VALUE }, { it.acronym }))
    }
}
