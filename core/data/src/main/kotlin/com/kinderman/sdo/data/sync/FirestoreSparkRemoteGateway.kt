package com.kinderman.sdo.data.sync

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.Transaction
import com.google.firebase.firestore.firestore
import com.kinderman.sdo.data.repository.FirestoreCollections
import com.kinderman.sdo.domain.model.CampaignState
import com.kinderman.sdo.domain.model.OperationReceipt
import com.kinderman.sdo.domain.model.SheetConflictItem
import com.kinderman.sdo.domain.model.SparkTargetSpec
import com.kinderman.sdo.domain.repository.RemoteSyncEvent
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class FirestoreSparkRemoteGateway(
    private val firestoreProvider: () -> FirebaseFirestore = { Firebase.firestore },
    private val clock: SparkClock = SystemSparkClock,
) : SparkRemoteGateway {

    override suspend fun <T> runTransaction(sheetId: String, block: (SparkTransactionContext) -> T): T {
        val store = firestoreProvider()
        return try {
            store.runTransaction { tx ->
                val context = FirestoreTransactionContext(store, tx, clock)
                try {
                    block(context)
                } finally {
                    context.logAttempt(sheetId)
                }
            }.await()
        } catch (error: FirebaseFirestoreException) {
            throw mapTransactionError(error)
        }
    }

    private fun mapTransactionError(error: FirebaseFirestoreException): Throwable = when (error.code) {
        FirebaseFirestoreException.Code.PERMISSION_DENIED,
        FirebaseFirestoreException.Code.UNAUTHENTICATED ->
            SparkPermissionDeniedException(error.message ?: "PermissÃ£o negada.", error)
        FirebaseFirestoreException.Code.UNAVAILABLE,
        FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,
        FirebaseFirestoreException.Code.ABORTED,
        FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED ->
            SparkTransientNetworkException(error.message ?: "Falha temporÃ¡ria de rede.", error)
        else -> error
    }

    override suspend fun fetchSheetDocuments(sheetId: String): SparkSheetDocuments? {
        if (sheetId.isBlank()) return null
        val charRef = firestoreProvider().collection(FirestoreCollections.CHARACTERS).document(sheetId)
        val rootSnap = fetchRootSnapshotOrNull(charRef) ?: return null
        val rootData = normalizeFirestoreMap(rootSnap.data.orEmpty())
        val protocolVersion = (rootData["protocolVersion"] as? Number)?.toInt() ?: 0
        if (protocolVersion < SparkWireCodec.PROTOCOL_VERSION) {
            return LegacyFirestoreNormalizer.normalizeToSparkDocuments(sheetId, rootData)
        }
        val (fieldsSnap, itemsSnap, avatarSnap) = fetchSheetSubcollections(charRef)
        val fields = fieldsSnap.documents.associateTo(linkedMapOf()) { doc ->
            doc.id to normalizeFirestoreMap(doc.data.orEmpty())
        }
        val items = fetchItemBundles(itemsSnap)
        logSheetRead(sheetId, "snapshot", buildList {
            add(rootData)
            addAll(fields.values)
            items.values.forEach { add(it.document); addAll(it.fields.values) }
            add(avatarSnap?.data)
        })
        val mediaAvatar = avatarSnap?.takeIf { it.exists() }?.data?.let(::normalizeFirestoreMap)
        return SparkSheetDocuments(
            root = rootData,
            fields = fields,
            items = items,
            mediaAvatar = mediaAvatar,
        )
    }

    private suspend fun fetchRootSnapshotOrNull(charRef: DocumentReference): DocumentSnapshot? {
        val snapshot = try {
            charRef.get(Source.SERVER).await()
        } catch (error: FirebaseFirestoreException) {
            if (error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                error.code == FirebaseFirestoreException.Code.NOT_FOUND
            ) {
                return null
            }
            throw error
        }
        return snapshot.takeIf { it.exists() }
    }

    private suspend fun fetchSheetSubcollections(
        charRef: DocumentReference,
    ): Triple<QuerySnapshot, QuerySnapshot, DocumentSnapshot?> = coroutineScope {
        val fieldsJob = async { charRef.collection(FirestoreCollections.CHARACTER_FIELDS).get(Source.SERVER).await() }
        val itemsJob = async { charRef.collection(FirestoreCollections.CHARACTER_ITEMS).get(Source.SERVER).await() }
        val avatarJob = async {
            runCatching {
                charRef.collection(FirestoreCollections.CHARACTER_MEDIA)
                    .document(FirestoreCollections.AVATAR_DOCUMENT)
                    .get(Source.SERVER)
                    .await()
            }.getOrNull()
        }
        Triple(fieldsJob.await(), itemsJob.await(), avatarJob.await())
    }

    private suspend fun fetchItemBundles(itemsSnap: QuerySnapshot): Map<String, SparkItemBundle> {
        val itemFieldMaps = coroutineScope {
            itemsSnap.documents.map { itemDoc ->
                async {
                    val itemData = normalizeFirestoreMap(itemDoc.data.orEmpty())
                    val itemFieldsSnap = itemDoc.reference
                        .collection(FirestoreCollections.CHARACTER_FIELDS)
                        .get(Source.SERVER)
                        .await()
                    val itemFields = itemFieldsSnap.documents.associateTo(linkedMapOf()) { fieldDoc ->
                        fieldDoc.id to normalizeFirestoreMap(fieldDoc.data.orEmpty())
                    }
                    itemDoc.id to SparkItemBundle(document = itemData, fields = itemFields)
                }
            }.awaitAll()
        }
        return itemFieldMaps.toMap(linkedMapOf())
    }

    private suspend fun pagedSheetIds(query: Query): Set<String> {
        val ids = linkedSetOf<String>()
        var cursor: DocumentSnapshot? = null
        do {
            val page = (cursor?.let { query.startAfter(it) } ?: query)
                .limit(ROOT_QUERY_LIMIT).get(Source.SERVER).await().documents
            ids += page.map(DocumentSnapshot::getId)
            cursor = page.lastOrNull()
        } while (page.size == ROOT_QUERY_LIMIT.toInt())
        return ids
    }

    override suspend fun fetchAccessibleSheetIds(
        uid: String,
        ownedActiveCampaignIds: Set<String>,
        isAdmin: Boolean,
    ): Set<String> {
        if (isInactiveAccount(uid)) return emptySet()
        val store = firestoreProvider()
        val characters = store.collection(FirestoreCollections.CHARACTERS)
        if (isAdmin) {
            // Never swallow listing failures here: an empty result would make sync() purge every
            // clean local sheet as "no longer accessible". Let the caller report the failure.
            return pagedSheetIds(characters)
        }
        val campaigns = store.collection(FirestoreCollections.CAMPAIGNS)
        val remoteOwnedCampaignIds = campaigns.whereEqualTo("ownerId", uid).get(Source.SERVER).await().documents
            .filter { it.getString("state") == CampaignState.ACTIVE.name }
            .mapTo(linkedSetOf(), DocumentSnapshot::getId)
        val effectiveCampaignIds = (ownedActiveCampaignIds + remoteOwnedCampaignIds)
            .filter(String::isNotBlank)
            .toSet()

        return coroutineScope {
            val ownJob = async {
                pagedSheetIds(characters.whereEqualTo("ownerId", uid))
            }
            val gmJobs = effectiveCampaignIds.map { cid ->
                async { campaignSheetIds(characters.whereEqualTo("campaignId", cid)) }
            }
            val result = linkedSetOf<String>()
            result += ownJob.await()
            gmJobs.awaitAll().forEach { result += it }
            result
        }
    }

    private suspend fun campaignSheetIds(query: Query): Set<String> = try {
        pagedSheetIds(query)
    } catch (error: FirebaseFirestoreException) {
        // A transport failure is not evidence that access was revoked.
        if (error.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) throw error
        emptySet()
    }

    override suspend fun writeMediaAvatar(sheetId: String, mediaDoc: Map<String, Any?>) {
        val store = firestoreProvider()
        val payload = linkedMapOf<String, Any?>().apply {
            putAll(mediaDoc)
            put("updatedAt", FieldValue.serverTimestamp())
        }
        store.collection(FirestoreCollections.CHARACTERS)
            .document(sheetId)
            .collection(FirestoreCollections.CHARACTER_MEDIA)
            .document(FirestoreCollections.AVATAR_DOCUMENT)
            .set(payload)
            .await()
    }

    override suspend fun deleteMediaAvatar(sheetId: String) {
        val store = firestoreProvider()
        runCatching {
            store.collection(FirestoreCollections.CHARACTERS)
                .document(sheetId)
                .collection(FirestoreCollections.CHARACTER_MEDIA)
                .document(FirestoreCollections.AVATAR_DOCUMENT)
                .delete()
                .await()
        }
    }

    override suspend fun writePresence(sheetId: String, presenceId: String, data: Map<String, Any?>) {
        val store = firestoreProvider()
        val payload = linkedMapOf<String, Any?>().apply {
            putAll(data)
            put("updatedAt", FieldValue.serverTimestamp())
        }
        store.collection(FirestoreCollections.CHARACTERS)
            .document(sheetId)
            .collection(FirestoreCollections.CHARACTER_PRESENCE)
            .document(presenceId)
            .set(payload)
            .await()
    }

    override suspend fun deletePresence(sheetId: String, presenceId: String) {
        val store = firestoreProvider()
        runCatching {
            store.collection(FirestoreCollections.CHARACTERS)
                .document(sheetId)
                .collection(FirestoreCollections.CHARACTER_PRESENCE)
                .document(presenceId)
                .delete()
                .await()
        }
    }

    override fun observePresence(
        sheetId: String,
        ownPresenceId: String,
        ownUid: String,
    ): Flow<Map<String, String>> = callbackFlow {
        val store = resolveObserverStore(sheetId, ownUid)
        if (store == null) {
            trySend(emptyMap())
            awaitClose {}
            return@callbackFlow
        }
        val registration = store.collection(FirestoreCollections.CHARACTERS)
            .document(sheetId)
            .collection(FirestoreCollections.CHARACTER_PRESENCE)
            .addSnapshotListener { snapshot, error ->
                val active = if (error != null || snapshot == null) {
                    emptyMap()
                } else {
                    extractActivePresence(snapshot.documents, ownPresenceId, ownUid)
                }
                trySend(active)
            }
        awaitClose { registration.remove() }
    }

    private fun extractActivePresence(
        documents: List<DocumentSnapshot>,
        ownPresenceId: String,
        ownUid: String,
    ): Map<String, String> {
        val now = clock.nowMillis()
        val active = linkedMapOf<String, String>()
        documents.forEach { doc ->
            resolvePresenceEntry(doc, ownPresenceId, ownUid, now)?.let { (fieldKey, label) ->
                active[fieldKey] = label
            }
        }
        return active
    }

    private fun resolvePresenceEntry(
        doc: DocumentSnapshot,
        ownPresenceId: String,
        ownUid: String,
        now: Long,
    ): Pair<String, String>? {
        if (doc.id == ownPresenceId) return null
        val expiresAtMs = doc.getTimestamp("expiresAt")?.toDate()?.time
            ?: doc.getLong("expiresAt")
            ?: 0L
        if (expiresAtMs <= now) return null
        val fieldKey = doc.getString("fieldKey").orEmpty()
        if (fieldKey.isBlank()) return null
        val label = if (doc.getString("uid").orEmpty() == ownUid) "Outro dispositivo" else "Outro participante"
        return fieldKey to label
    }

    override fun observeRemoteChanges(
        uid: String,
        ownedActiveCampaignIds: Set<String>,
        isAdmin: Boolean,
        isLocalOperation: (String) -> Boolean,
    ): Flow<RemoteSyncEvent> = callbackFlow {
        val store = if (isInactiveAccount(uid)) null else resolveFirestoreOrNull()
        if (store == null) {
            awaitClose {}
            return@callbackFlow
        }
        val campaignIds = ownedActiveCampaignIds.filter(String::isNotBlank).distinct()
        // Dashboard listeners are bounded, root-level only. Per-sheet receipt listeners are attached
        // exclusively for OPEN sheets through [observeSheetReceipts].
        val registrations = buildList {
            addAll(attachCharacterListeners(store, uid, campaignIds, isAdmin, isLocalOperation))
            addAll(attachCampaignAndAccountListeners(store, uid, campaignIds))
        }
        awaitClose {
            registrations.forEach(ListenerRegistration::remove)
        }
    }

    private fun ProducerScope<RemoteSyncEvent>.attachCharacterListeners(
        store: FirebaseFirestore,
        uid: String,
        campaignIds: List<String>,
        isAdmin: Boolean,
        isLocalOperation: (String) -> Boolean,
    ): List<ListenerRegistration> {
        val characters = store.collection(FirestoreCollections.CHARACTERS)
        if (isAdmin) {
            return listOf(
                attachCharactersQuery(
                    characters.orderBy("updatedAt", Query.Direction.DESCENDING),
                    isLocalOperation,
                ),
            )
        }
        // Strict Spark v2 ACL: listen ONLY to own sheets + active campaigns owned as GM.
        return buildList {
            add(attachCharactersQuery(characters.whereEqualTo("ownerId", uid), isLocalOperation))
            campaignIds.forEach { campaignId ->
                add(attachCharactersQuery(characters.whereEqualTo("campaignId", campaignId), isLocalOperation))
            }
        }
    }

    private fun ProducerScope<RemoteSyncEvent>.attachCampaignAndAccountListeners(
        store: FirebaseFirestore,
        uid: String,
        campaignIds: List<String>,
    ): List<ListenerRegistration> = buildList {
        campaignIds.forEach { campaignId ->
            add(
                attachCollectionListener(
                    store.collection(FirestoreCollections.CAMPAIGN_LIBRARY).whereEqualTo("campaignId", campaignId),
                ),
            )
            add(
                attachCollectionListener(
                    store.collection(FirestoreCollections.CAMPAIGN_AUDIT).whereEqualTo("campaignId", campaignId),
                ),
            )
        }
        add(
            attachCollectionListener(
                store.collectionGroup(FirestoreCollections.CAMPAIGN_MEMBERS_SUBCOLLECTION)
                    .whereEqualTo("userId", uid),
            ),
        )
        add(
            attachCollectionListener(
                store.collection(FirestoreCollections.CAMPAIGN_DELIVERIES)
                    .whereEqualTo("recipientId", uid),
            ),
        )
    }

    private fun ProducerScope<RemoteSyncEvent>.attachCharactersQuery(
        query: Query,
        isLocalOperation: (String) -> Boolean,
    ): ListenerRegistration {
        val initialized = AtomicBoolean(false)
        return query.limit(ROOT_QUERY_LIMIT).addSnapshotListener { snapshot, error ->
            if (!isServerSnapshotUpdate(snapshot, error, initialized)) return@addSnapshotListener
            val changedIds = extractRemoteChangedIds(requireNotNull(snapshot), isLocalOperation)
            if (changedIds.isNotEmpty()) {
                trySend(RemoteSyncEvent(fromCloud = true, characterIds = changedIds, fullSync = false))
            }
        }
    }

    private fun extractRemoteChangedIds(
        snapshot: QuerySnapshot,
        isLocalOperation: (String) -> Boolean,
    ): Set<String> = snapshot.documentChanges
        .filterNot { change ->
            val lastOpId = change.document.getString("lastOperationId")
            !lastOpId.isNullOrBlank() && isLocalOperation(lastOpId)
        }
        .mapTo(linkedSetOf()) { it.document.id }

    private fun ProducerScope<RemoteSyncEvent>.attachCollectionListener(query: Query): ListenerRegistration {
        val initialized = AtomicBoolean(false)
        return query.addSnapshotListener { snapshot, error ->
            if (!isServerSnapshotUpdate(snapshot, error, initialized)) return@addSnapshotListener
            if (requireNotNull(snapshot).documentChanges.isNotEmpty()) {
                trySend(RemoteSyncEvent(fromCloud = true, fullSync = true))
            }
        }
    }

    private fun isServerSnapshotUpdate(
        snapshot: QuerySnapshot?,
        error: FirebaseFirestoreException?,
        initialized: AtomicBoolean,
    ): Boolean {
        if (error != null || snapshot == null) return false
        if (snapshot.metadata.hasPendingWrites() || snapshot.metadata.isFromCache) {
            initialized.compareAndSet(false, true)
            return false
        }
        return !initialized.compareAndSet(false, true)
    }

    override suspend fun fetchSheetChanges(
        sheetId: String,
        previous: SparkSheetHead,
        head: SparkSheetHead,
        base: SparkSheetDocuments,
    ): SparkSheetDocuments? = firestoreProvider().collection(FirestoreCollections.CHARACTERS)
        .document(sheetId).readSheetChanges(previous, head, base)

    override suspend fun fetchSheetHead(sheetId: String): SparkSheetHead? {
        if (sheetId.isBlank()) return null
        val charRef = firestoreProvider().collection(FirestoreCollections.CHARACTERS).document(sheetId)
        val root = fetchRootSnapshotOrNull(charRef) ?: return null
        val latest = charRef.collection(FirestoreCollections.CHARACTER_OPERATIONS)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(1)
            .get(Source.SERVER)
            .await()
            .documents
            .firstOrNull()
        logSheetRead(sheetId, "head", listOf(root.data, latest?.data))
        val latestMs = asLong(normalizeFirestoreValue(latest?.get("createdAt"))) ?: 0L
        return SparkSheetHead(
            rootRevision = root.getLong("revision") ?: 0L,
            deleted = root.getBoolean("deleted") == true,
            latestOperationAtMs = latestMs,
            latestOperationId = latest?.id.orEmpty(),
            compatible = root.getLong("protocolVersion") == SparkWireCodec.PROTOCOL_VERSION.toLong() &&
                root.getLong("schemaVersion") == SparkWireCodec.SCHEMA_VERSION.toLong(),
        )
    }

    override fun observeSheetReceipts(
        sheetId: String,
        ownUid: String,
        isLocalOperation: (String) -> Boolean,
    ): Flow<RemoteSyncEvent> = callbackFlow {
        val store = resolveObserverStore(sheetId, ownUid)
        if (store == null) {
            awaitClose {}
            return@callbackFlow
        }
        var lastReceiptId = ""
        val registration = store.collection(FirestoreCollections.CHARACTERS)
            .document(sheetId)
            .collection(FirestoreCollections.CHARACTER_OPERATIONS)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(1)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) return@addSnapshotListener
                val receiptId = snapshot?.serverReceiptId() ?: return@addSnapshotListener
                if (receiptId == lastReceiptId || isLocalOperation(receiptId)) return@addSnapshotListener
                lastReceiptId = receiptId
                trySend(RemoteSyncEvent(fromCloud = true, characterIds = setOf(sheetId), fullSync = false))
            }
        awaitClose { registration.remove() }
    }

    private fun QuerySnapshot.serverReceiptId(): String? =
        if (metadata.isFromCache || metadata.hasPendingWrites()) null
        else documents.firstOrNull()?.id.orEmpty()

    private fun resolveObserverStore(sheetId: String, ownUid: String): FirebaseFirestore? {
        if (sheetId.isBlank() || isInactiveAccount(ownUid)) return null
        return resolveFirestoreOrNull()
    }

    private fun resolveFirestoreOrNull(): FirebaseFirestore? = runCatching { firestoreProvider() }.getOrNull()

    private fun isInactiveAccount(uid: String): Boolean = uid.isBlank() || uid == DEMO_ACCOUNT_ID

    private class FirestoreTransactionContext(
        private val store: FirebaseFirestore,
        private val tx: Transaction,
        private val clock: SparkClock,
    ) : SparkTransactionContext {
        private var reads = 0
        private var writes = 0
        private var estimatedBytes = 0L

        private fun readDocument(reference: DocumentReference): DocumentSnapshot {
            reads++
            return tx.get(reference)
        }

        private fun writeDocument(reference: DocumentReference, data: Map<String, Any?>) {
            writes++
            if (Log.isLoggable("SDO_SYNC", Log.VERBOSE)) {
                estimatedBytes += data.toString().toByteArray().size
            }
            tx.set(reference, data)
        }

        fun logAttempt(sheetId: String) {
            val size = if (Log.isLoggable("SDO_SYNC", Log.VERBOSE)) " estimatedBytes=$estimatedBytes" else ""
            Log.d("SDO_SYNC", "transaction sheet=${sheetId.hashCode()} reads=$reads writes=$writes$size")
        }

        private fun charRef(sheetId: String) = store.collection(FirestoreCollections.CHARACTERS).document(sheetId)

        override fun getRoot(sheetId: String): Map<String, Any?>? =
            readDocument(charRef(sheetId)).takeIf { it.exists() }?.data?.let(::normalizeFirestoreMap)

        override fun getField(sheetId: String, fieldKey: String): Map<String, Any?>? =
            readDocument(charRef(sheetId).collection(FirestoreCollections.CHARACTER_FIELDS).document(fieldKey))
                .takeIf { it.exists() }?.data?.let(::normalizeFirestoreMap)

        override fun getItem(sheetId: String, itemId: String): Map<String, Any?>? =
            readDocument(charRef(sheetId).collection(FirestoreCollections.CHARACTER_ITEMS).document(itemId))
                .takeIf { it.exists() }?.data?.let(::normalizeFirestoreMap)

        override fun getItemField(sheetId: String, itemId: String, fieldKey: String): Map<String, Any?>? =
            readDocument(
                charRef(sheetId)
                    .collection(FirestoreCollections.CHARACTER_ITEMS)
                    .document(itemId)
                    .collection(FirestoreCollections.CHARACTER_FIELDS)
                    .document(fieldKey),
            ).takeIf { it.exists() }?.data?.let(::normalizeFirestoreMap)

        override fun getOperation(sheetId: String, operationId: String): Map<String, Any?>? =
            readDocument(charRef(sheetId).collection(FirestoreCollections.CHARACTER_OPERATIONS).document(operationId))
                .takeIf { it.exists() }?.data?.let(::normalizeFirestoreMap)

        override fun getCampaign(campaignId: String): Map<String, Any?>? =
            readDocument(store.collection(FirestoreCollections.CAMPAIGNS).document(campaignId))
                .takeIf { it.exists() }?.data?.let(::normalizeFirestoreMap)

        override fun getMember(campaignId: String, uid: String): Map<String, Any?>? =
            readDocument(
                store.collection(FirestoreCollections.CAMPAIGNS)
                    .document(campaignId)
                    .collection(FirestoreCollections.CAMPAIGN_MEMBERS_SUBCOLLECTION)
                    .document(uid),
            ).takeIf { it.exists() }?.data?.let(::normalizeFirestoreMap)

        override fun getDelivery(deliveryId: String): Map<String, Any?>? =
            readDocument(store.collection(FirestoreCollections.CAMPAIGN_DELIVERIES).document(deliveryId))
                .takeIf { it.exists() }?.data?.let(::normalizeFirestoreMap)

        override fun setRoot(sheetId: String, data: Map<String, Any?>) {
            writeDocument(charRef(sheetId), data)
        }

        override fun setField(sheetId: String, fieldKey: String, data: Map<String, Any?>) {
            writeDocument(charRef(sheetId).collection(FirestoreCollections.CHARACTER_FIELDS).document(fieldKey), data)
        }

        override fun setItem(sheetId: String, itemId: String, data: Map<String, Any?>) {
            writeDocument(charRef(sheetId).collection(FirestoreCollections.CHARACTER_ITEMS).document(itemId), data)
        }

        override fun setItemField(sheetId: String, itemId: String, fieldKey: String, data: Map<String, Any?>) {
            writeDocument(
                charRef(sheetId)
                    .collection(FirestoreCollections.CHARACTER_ITEMS)
                    .document(itemId)
                    .collection(FirestoreCollections.CHARACTER_FIELDS)
                    .document(fieldKey),
                data,
            )
        }

        override fun setOperation(sheetId: String, operationId: String, data: Map<String, Any?>) {
            writeDocument(charRef(sheetId).collection(FirestoreCollections.CHARACTER_OPERATIONS).document(operationId), data)
        }

        override fun setMember(campaignId: String, uid: String, data: Map<String, Any?>) {
            writeDocument(
                store.collection(FirestoreCollections.CAMPAIGNS)
                    .document(campaignId)
                    .collection(FirestoreCollections.CAMPAIGN_MEMBERS_SUBCOLLECTION)
                    .document(uid),
                data,
            )
        }

        override fun setDelivery(deliveryId: String, data: Map<String, Any?>) {
            writeDocument(store.collection(FirestoreCollections.CAMPAIGN_DELIVERIES).document(deliveryId), data)
        }

        override fun serverTimestampToken(): Any = FieldValue.serverTimestamp()

        override fun currentTimestampMillis(): Long = clock.nowMillis()
    }
}

internal sealed interface DrainTxOutcome {
    data class Committed(
        val resolvedTargets: List<SparkTargetSpec>,
        val serverTimestamp: Long,
        val appliedDeliveryId: String? = null,
        val updatedRoot: Map<String, Any?>? = null,
    ) : DrainTxOutcome

    data class AlreadyCommitted(val receipt: OperationReceipt) : DrainTxOutcome
    data class IdempotencyMismatch(val reason: String) : DrainTxOutcome
    data class Tombstoned(val reason: String, val isSheet: Boolean, val itemId: String = "") : DrainTxOutcome
    data class Rejected(val reason: String) : DrainTxOutcome
    data class RevisionConflict(
        val conflicts: List<SheetConflictItem>,
        val remoteRoot: Map<String, Any?>?,
    ) : DrainTxOutcome
}
