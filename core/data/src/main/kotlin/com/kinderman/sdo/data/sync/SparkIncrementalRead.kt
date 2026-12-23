package com.kinderman.sdo.data.sync

import android.util.Log
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.kinderman.sdo.data.repository.FirestoreCollections
import com.kinderman.sdo.domain.model.SparkTargetSpec
import com.kinderman.sdo.domain.model.TargetKind
import com.kinderman.sdo.domain.model.TargetOp
import com.kinderman.sdo.domain.model.isWithinSparkTransactionBudget
import java.util.Date
import kotlinx.coroutines.tasks.await

private const val HISTORY_LIMIT = 17L
private const val TARGET_LIMIT = 12
private val segment = Regex("[A-Za-z0-9_.:=-]{1,128}")

/** Only replay a complete, server-ordered interval ending at the head we observed. */
internal suspend fun DocumentReference.readSheetChanges(
    previous: SparkSheetHead,
    head: SparkSheetHead,
    base: SparkSheetDocuments,
): SparkSheetDocuments? {
    val history = collection(FirestoreCollections.CHARACTER_OPERATIONS)
        .whereGreaterThanOrEqualTo("createdAt", Timestamp(Date(previous.latestOperationAtMs)))
        .orderBy("createdAt", Query.Direction.DESCENDING)
        .limit(HISTORY_LIMIT)
        .get(Source.SERVER).await()
    if (history.metadata.hasPendingWrites()) return null
    val docs = history.documents
    logSheetRead(id, "history", docs.map { it.data })
    val anchor = docs.indexOfFirst { it.id == previous.latestOperationId }
    if (anchor <= 0 || docs.first().id != head.latestOperationId) return null
    val changes = changedFields(docs.take(anchor).asReversed(), base) ?: return null
    return mergeChangedFields(base, changes)
}

private suspend fun DocumentReference.mergeChangedFields(
    base: SparkSheetDocuments,
    changes: Collection<Pair<SparkTargetSpec, String>>,
): SparkSheetDocuments? {
    val fields = base.fields.toMutableMap()
    val items = base.items.toMutableMap()
    val fetched = mutableListOf<Map<String, Any?>>()
    for ((target, operation) in changes) {
        val parent = if (target.kind == TargetKind.FIELD) this
        else collection(FirestoreCollections.CHARACTER_ITEMS).document(target.itemId)
        val field = parent.readChangedField(target, operation) ?: return null
        fetched += field
        if (target.kind == TargetKind.FIELD) {
            fields[target.key] = field
        } else {
            val item = items[target.itemId] ?: return null
            items[target.itemId] = item.copy(fields = item.fields + (target.key to field))
        }
    }
    logSheetRead(id, "incremental", fetched)
    return base.copy(fields = fields, items = items)
}

private suspend fun DocumentReference.readChangedField(
    target: SparkTargetSpec,
    operation: String,
): Map<String, Any?>? {
    val snap = collection(FirestoreCollections.CHARACTER_FIELDS).document(target.key).get(Source.SERVER).await()
    if (snap.metadata.hasPendingWrites()) return null
    val data = snap.data ?: return null
    if (data["lastOperationId"] != operation || asLong(data["revision"]) != target.nextRevision) return null
    if (data["key"] != target.key || "value" !in data) return null
    return normalizeFirestoreMap(data)
}

private fun changedFields(
    receipts: List<DocumentSnapshot>,
    base: SparkSheetDocuments,
): Collection<Pair<SparkTargetSpec, String>>? {
    val latest = linkedMapOf<String, Pair<SparkTargetSpec, String>>()
    for (doc in receipts) {
        val targets = doc.validFieldTargets() ?: return null
        for (target in targets) {
            val key = target.canonicalTargetKey()
            val revision = latest[key]?.first?.nextRevision ?: base.revisionOf(target)
            if (revision != target.expectedRevision) return null
            latest[key] = target to doc.id
        }
    }
    return latest.values.takeIf { it.size in 1..TARGET_LIMIT }
}

private fun DocumentSnapshot.validFieldTargets(): List<SparkTargetSpec>? {
    val raw = data ?: return null
    if (raw["id"] != id || raw["outcome"] != "COMMITTED" || asInt(raw["schemaVersion"]) != SparkWireCodec.SCHEMA_VERSION) return null
    val entries = raw["targets"] as? List<*> ?: return null
    if (!entries.all(::hasRevisionPair)) return null
    val targets = parseOperationReceipt(normalizeFirestoreMap(raw)).targets
    if (targets.size != entries.size || !isWithinSparkTransactionBudget(targets)) return null
    return targets.takeIf { list -> list.all { it.isFieldChange() } }
}

private fun hasRevisionPair(entry: Any?): Boolean =
    entry is Map<*, *> && entry["expectedRevision"] is Long && entry["nextRevision"] is Long

private fun SparkTargetSpec.isFieldChange(): Boolean {
    if (!segment.matches(key) || nextRevision != expectedRevision + 1L) return false
    if (op !in setOf(TargetOp.SET, TargetOp.CREATE, TargetOp.DELTA)) return false
    return when (kind) {
        TargetKind.FIELD -> itemId.isEmpty() && key != "avatarPreset"
        TargetKind.ITEM_FIELD -> segment.matches(itemId)
        else -> false
    }
}

private fun SparkSheetDocuments.revisionOf(target: SparkTargetSpec): Long? {
    val field = if (target.kind == TargetKind.FIELD) {
        fields[target.key]
    } else {
        val parent = items[target.itemId] ?: return null
        if (parent.document["deleted"] == true) return null
        parent.fields[target.key]
    }
    return if (field == null) 0L else asLong(field["revision"])
}

/** Diagnostic estimate of document content, excluding Firestore framing and billing overhead. */
internal fun logSheetRead(sheetId: String, kind: String, docs: List<Map<String, Any?>?>) {
    val tag = "SDO_SYNC"
    val count = "$kind sheet=${sheetId.hashCode()} docs=${docs.size}"
    if (Log.isLoggable(tag, Log.VERBOSE)) {
        val bytes = docs.sumOf { it?.toString()?.toByteArray()?.size?.toLong() ?: 0L }
        Log.v(tag, "$count estimatedBytes=$bytes")
    } else {
        Log.d(tag, count)
    }
}
