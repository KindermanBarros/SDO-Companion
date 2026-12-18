package com.kinderman.sdo.presentation.sync

import com.kinderman.sdo.domain.model.SheetConflictItem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

/** Small typed editor boundary; complex game structures remain editable on the sheet. */
internal data class ManualConflictValue(
    val kind: Kind,
    val initialValues: List<String>,
    private val fieldKey: String,
) {
    enum class Kind { TEXT, INTEGER, DECIMAL, BOOLEAN, RESOURCE }

    fun encode(values: List<String>): String? {
        if (values.size != initialValues.size) return null
        return when (kind) {
            Kind.TEXT -> JsonPrimitive(values.single()).toString()
            Kind.BOOLEAN -> values.single().toBooleanStrictOrNull()?.let { JsonPrimitive(it).toString() }
            Kind.INTEGER -> encodeInteger(values.single())
            Kind.DECIMAL -> values.single().toDoubleOrNull()?.takeIf(Double::isFinite)
                ?.let { JsonPrimitive(it).toString() }
            Kind.RESOURCE -> encodeResource(values)
        }
    }

    private fun encodeInteger(raw: String): String? =
        raw.toIntOrNull()?.takeIf(::isValidIntegerForField)?.let { JsonPrimitive(it).toString() }

    private fun isValidIntegerForField(number: Int): Boolean = when (fieldKey) {
        "level", "creationStep" -> number in 1..20
        "creationRulesVersion" -> number >= 1
        "money", "quantity", "containerCapacity" -> number >= 0
        else -> true
    }

    private fun encodeResource(values: List<String>): String? {
        val numbers = values.map { it.toIntOrNull() ?: return null }
        if (!isValidResourceNumbers(numbers)) return null
        val pairs = RESOURCE_KEYS.zip(numbers).associate { it.first to JsonPrimitive(it.second) }
        return JsonObject(pairs).toString()
    }

    private fun isValidResourceNumbers(numbers: List<Int>): Boolean {
        val nonNegative = numbers[0] >= 0 && numbers[1] >= 0
        val withinCorruptionBound = fieldKey != "corruption" || numbers[0] <= 100
        return nonNegative && withinCorruptionBound
    }

    companion object {
        private val RESOURCE_KEYS = listOf("current", "maximum", "adjustment")
        private val RESOURCE_KEY_SET = RESOURCE_KEYS.toSet()
        private val NON_MANUAL_KEYS = setOf("itemCreationDraft", "definition", "meta")

        fun from(conflict: SheetConflictItem): ManualConflictValue? {
            val key = extractEditableFieldKey(conflict.targetKey) ?: return null
            val local = parseJsonOrNull(conflict.localPayloadJson) ?: return null
            val remote = parseJsonOrNull(conflict.remotePayloadJson) ?: return null
            return parseResourceConflict(local, remote, key)
                ?: parsePrimitiveConflict(local, remote, key)
        }

        private fun extractEditableFieldKey(targetKey: String): String? {
            if (!targetKey.startsWith("field:") && "/field:" !in targetKey) return null
            val key = targetKey.substringAfterLast("field:")
            return key.takeUnless { it.endsWith("Payload") || it in NON_MANUAL_KEYS }
        }

        private fun parseJsonOrNull(payload: String) =
            runCatching { Json.parseToJsonElement(payload) }.getOrNull()

        private fun parseResourceConflict(
            local: kotlinx.serialization.json.JsonElement,
            remote: kotlinx.serialization.json.JsonElement,
            key: String,
        ): ManualConflictValue? {
            if (local !is JsonObject || remote !is JsonObject) return null
            if (!isValidResourceObject(local) || !isValidResourceObject(remote)) return null
            val values = RESOURCE_KEYS.map { local.getValue(it).jsonPrimitive.content }
            return ManualConflictValue(Kind.RESOURCE, values, key)
        }

        private fun isValidResourceObject(obj: JsonObject): Boolean =
            obj.keys == RESOURCE_KEY_SET && obj.values.all { it is JsonPrimitive && !it.isString && it.intOrNull != null }

        private fun parsePrimitiveConflict(
            local: kotlinx.serialization.json.JsonElement,
            remote: kotlinx.serialization.json.JsonElement,
            key: String,
        ): ManualConflictValue? {
            if (local !is JsonPrimitive || remote !is JsonPrimitive) return null
            val kind = resolvePrimitiveKind(local, remote) ?: return null
            return ManualConflictValue(kind, listOf(local.content), key)
        }

        private fun resolvePrimitiveKind(local: JsonPrimitive, remote: JsonPrimitive): Kind? = when {
            local.isString && remote.isString -> Kind.TEXT
            local.booleanOrNull != null && remote.booleanOrNull != null -> Kind.BOOLEAN
            local.intOrNull != null && remote.intOrNull != null -> Kind.INTEGER
            local.doubleOrNull?.isFinite() == true && remote.doubleOrNull?.isFinite() == true -> Kind.DECIMAL
            else -> null
        }
    }
}
