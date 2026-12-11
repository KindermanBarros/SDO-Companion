package com.kinderman.sdo.data.sync

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import com.kinderman.sdo.data.local.CharacterConverters
import com.kinderman.sdo.domain.model.AttributeValue
import com.kinderman.sdo.domain.model.ItemQuality
import com.kinderman.sdo.domain.model.ResourceValue
import com.kinderman.sdo.domain.model.SkillValue
import com.kinderman.sdo.domain.model.defaultAttributes
import kotlinx.serialization.json.Json

internal object SparkWireJsonSupport {
    val gson: Gson = GsonBuilder().serializeNulls().create()

    private val itemQualityDeserializer = JsonDeserializer { json, _, _ ->
        val raw = json?.takeIf { it.isJsonPrimitive }?.asString?.trim().orEmpty()
        ItemQuality.entries.firstOrNull {
            it.name.equals(raw, ignoreCase = true) || it.label.equals(raw, ignoreCase = true)
        } ?: ItemQuality.COMMON
    }

    val plainGson: Gson = GsonBuilder()
        .registerTypeAdapter(ItemQuality::class.java, itemQualityDeserializer)
        .create()

    val converters: CharacterConverters = CharacterConverters()

    val canonicalJson: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun resourceMap(value: ResourceValue): Map<String, Any?> = linkedMapOf(
        "current" to value.current.coerceAtLeast(0),
        "maximum" to value.maximum.coerceAtLeast(0),
        "adjustment" to value.adjustment,
    )

    fun decodeResource(raw: Any?, default: ResourceValue = ResourceValue()): ResourceValue {
        val map = asMap(raw)
        if (map.isEmpty()) return default
        return ResourceValue(
            current = asInt(map["current"]) ?: default.current,
            maximum = asInt(map["maximum"]) ?: default.maximum,
            adjustment = asInt(map["adjustment"]) ?: default.adjustment,
        )
    }

    fun decodeStringList(raw: Any?): List<String> =
        (raw as? List<*>)?.mapNotNull { it?.toString() }.orEmpty()

    fun decodeIntMap(raw: Any?): Map<String, Int> =
        asMap(raw).mapNotNull { (k, v) -> asInt(v)?.let { k to it } }.toMap(linkedMapOf())

    inline fun <reified T> decodeTypedList(raw: Any?): List<T> {
        val list = raw as? List<*> ?: return emptyList()
        val type = TypeToken.getParameterized(List::class.java, T::class.java).type
        return runCatching {
            plainGson.fromJson<List<T>>(plainGson.toJson(list), type)
        }.getOrDefault(emptyList())
    }

    fun toPlainList(value: List<*>): List<Any?> =
        plain(JsonParser.parseString(plainGson.toJson(value))) as? List<*> ?: emptyList()

    fun toPlainMap(value: Any): Map<String, Any?> =
        objectMap(JsonParser.parseString(plainGson.toJson(value)).asJsonObject)

    /** Accept pre-cutover Gson ID wrappers as well as canonical migration scalar IDs. */
    fun normalizeItemStateIds(value: Any?, key: String = ""): Any? = when {
        key in setOf("id", "ammoTypeId") && value is Map<*, *> && value.keys == setOf("value") ->
            value["value"]
        value is Map<*, *> -> value.entries.associate {
            it.key.toString() to normalizeItemStateIds(it.value, it.key.toString())
        }
        value is List<*> -> value.map {
            normalizeItemStateIds(it, if (key == "containedItemIds") "id" else "")
        }
        else -> value
    }

    fun <T> fromPlainMap(map: Map<String, Any?>, clazz: Class<T>): T =
        plainGson.fromJson(plainGson.toJson(map), clazz)

    fun objectMap(value: JsonObject): Map<String, Any?> =
        value.entrySet().associate { it.key to plain(it.value) }

    fun plain(value: JsonElement?): Any? = when {
        value == null || value.isJsonNull -> null
        value.isJsonObject -> objectMap(value.asJsonObject)
        value.isJsonArray -> value.asJsonArray.map(::plain)
        value.asJsonPrimitive.isBoolean -> value.asBoolean
        value.asJsonPrimitive.isNumber -> value.asString.toLongOrNull() ?: value.asDouble
        else -> value.asString
    }

    fun asMap(raw: Any?): Map<String, Any?> =
        (raw as? Map<*, *>)?.entries?.associate { it.key.toString() to it.value } ?: emptyMap()

    fun asLong(raw: Any?): Long? = when (raw) {
        is Long -> raw
        is Int -> raw.toLong()
        is Number -> raw.toLong()
        is String -> raw.toLongOrNull()
        else -> null
    }

    fun asInt(raw: Any?): Int? = asLong(raw)?.toInt()

    fun orderSkillsDeterministically(acronym: String, skills: List<SkillValue>): List<SkillValue> {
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

    fun orderAttributesDeterministically(attributes: List<AttributeValue>): List<AttributeValue> {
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
