package com.kinderman.sdo.data.repository

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.Transaction
import com.google.firebase.firestore.firestore
import com.kinderman.sdo.domain.model.Campaign
import com.kinderman.sdo.domain.model.CampaignJournalDraft
import com.kinderman.sdo.domain.model.CampaignJournalEntry
import com.kinderman.sdo.domain.model.CampaignJournalPolicy
import com.kinderman.sdo.domain.model.CampaignState
import com.kinderman.sdo.domain.model.JournalSaveResult
import com.kinderman.sdo.domain.model.JournalSnapshot
import com.kinderman.sdo.domain.model.JournalSyncState
import com.kinderman.sdo.domain.model.UserSession
import com.kinderman.sdo.domain.repository.CampaignJournalRepository
import javax.inject.Inject
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class FirestoreCampaignJournalRepository @Inject constructor() : CampaignJournalRepository {
    private val cache = ConcurrentHashMap<String, List<CampaignJournalEntry>>()

    override fun observe(session: UserSession, campaign: Campaign): Flow<JournalSnapshot> = callbackFlow {
        val key = cacheKey(session.uid, campaign.id)
        if (campaign.isDeleted) {
            cache.remove(key)
            trySend(JournalSnapshot(emptyList(), JournalSyncState.ACCESS_REVOKED))
            close()
            return@callbackFlow
        }
        trySend(JournalSnapshot(cache[key].orEmpty(), JournalSyncState.LOADING))
        val registration = runCatching {
            Firebase.firestore
                .collection(FirestoreCollections.CAMPAIGN_JOURNAL)
                .whereEqualTo("campaignId", campaign.id)
                .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                    resolveSnapshotUpdate(key, campaign, snapshot, error)?.let(::trySend)
                }
        }.getOrElse { failure ->
            Log.w(TAG, "Journal listener setup failed type=${failure::class.simpleName}")
            trySend(JournalSnapshot(cache[key].orEmpty(), JournalSyncState.UNAVAILABLE_OFFLINE))
            null
        }
        awaitClose { registration?.remove() }
    }

    override suspend fun save(
        session: UserSession,
        campaign: Campaign,
        draft: CampaignJournalDraft,
        expectedRevision: Long?,
    ): JournalSaveResult {
        val trimmedTitle = draft.title.trim()
        val trimmedBody = draft.body.trim()
        CampaignJournalPolicy.validateDraft(trimmedTitle, trimmedBody)?.let { message ->
            return JournalSaveResult.ValidationError(message)
        }
        if (campaign.state != CampaignState.ACTIVE) {
            return JournalSaveResult.PermissionDenied("Campanha arquivada ou removida.")
        }
        val context = journalMutationContext(session, campaign.id, draft.entryId)
        val saveSpec = JournalSaveSpec(
            campaignId = campaign.id,
            draft = draft,
            trimmedTitle = trimmedTitle,
            trimmedBody = trimmedBody,
            expectedRevision = expectedRevision,
        )
        return runJournalMutation(
            spec = JournalMutationErrorSpec(
                entryId = draft.entryId,
                operationId = draft.operationId,
                offlineMessage = "Sem conexão. Seu rascunho está preservado. Reconecte-se para salvar.",
                uncertainMessage = "Não foi possível confirmar o salvamento. Seu rascunho está preservado.",
                actionLabel = "save",
            ),
        ) {
            context.db.runTransaction { tx ->
                executeSaveTransaction(tx, context, saveSpec)
            }.await()
        }
    }

    override suspend fun delete(
        session: UserSession,
        campaign: Campaign,
        entry: CampaignJournalEntry,
        operationId: String,
    ): JournalSaveResult {
        if (campaign.state != CampaignState.ACTIVE) {
            return JournalSaveResult.PermissionDenied("Campanha arquivada ou removida.")
        }
        val context = journalMutationContext(session, campaign.id, entry.id)
        return runJournalMutation(
            spec = JournalMutationErrorSpec(
                entryId = entry.id,
                operationId = operationId,
                offlineMessage = "Sem conexão. Reconecte-se para excluir.",
                uncertainMessage = "Não foi possível confirmar a exclusão.",
                actionLabel = "delete",
            ),
        ) {
            context.db.runTransaction { tx ->
                executeDeleteTransaction(tx, context, operationId)
            }.await()
        }
    }

    private fun resolveSnapshotUpdate(
        key: String,
        campaign: Campaign,
        snapshot: QuerySnapshot?,
        error: FirebaseFirestoreException?,
    ): JournalSnapshot? {
        if (error != null) return handleSnapshotError(key, error)
        if (snapshot == null || snapshot.metadata.hasPendingWrites()) return null
        return handleSnapshotData(key, campaign, snapshot)
    }

    private fun handleSnapshotError(key: String, error: FirebaseFirestoreException): JournalSnapshot {
        Log.w(TAG, "Journal listener error code=${error.code}")
        if (error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
            cache.remove(key)
            return JournalSnapshot(emptyList(), JournalSyncState.ACCESS_REVOKED)
        }
        val cached = cache[key].orEmpty()
        val state = when {
            cached.isNotEmpty() -> JournalSyncState.CACHED_OFFLINE
            error.code == FirebaseFirestoreException.Code.UNAVAILABLE -> JournalSyncState.UNAVAILABLE_OFFLINE
            else -> JournalSyncState.ERROR
        }
        return JournalSnapshot(cached, state, error.message)
    }

    private fun handleSnapshotData(
        key: String,
        campaign: Campaign,
        snapshot: QuerySnapshot,
    ): JournalSnapshot {
        val entries = snapshot.documents
            .mapNotNull(::toJournalEntryOrNull)
            .filterNot(CampaignJournalEntry::deleted)
            .sortedWith(compareByDescending<CampaignJournalEntry> { it.createdAt }.thenByDescending { it.id })

        if (!snapshot.metadata.isFromCache) {
            cache[key] = entries
            val state = if (campaign.isArchived) JournalSyncState.ARCHIVED else JournalSyncState.LIVE
            return JournalSnapshot(entries, state)
        }
        val cached = entries.ifEmpty { cache[key].orEmpty() }
        val state = when {
            campaign.isArchived && cached.isNotEmpty() -> JournalSyncState.ARCHIVED
            cached.isNotEmpty() -> JournalSyncState.CACHED_OFFLINE
            else -> JournalSyncState.UNAVAILABLE_OFFLINE
        }
        return JournalSnapshot(cached, state)
    }

    private fun journalMutationContext(
        session: UserSession,
        campaignId: String,
        entryId: String,
    ): JournalMutationContext {
        val db = Firebase.firestore
        val campaignRef = db.collection(FirestoreCollections.CAMPAIGNS).document(campaignId)
        val memberRef = campaignRef
            .collection(FirestoreCollections.CAMPAIGN_MEMBERS_SUBCOLLECTION)
            .document(session.uid)
        val entryRef = db.collection(FirestoreCollections.CAMPAIGN_JOURNAL).document(entryId)
        val actorName = session.displayName.trim().ifBlank { session.email.substringBefore('@').ifBlank { "Participante" } }
        return JournalMutationContext(db, session, campaignRef, memberRef, entryRef, actorName)
    }

    private suspend fun runJournalMutation(
        spec: JournalMutationErrorSpec,
        block: suspend () -> CampaignJournalEntry,
    ): JournalSaveResult = runCatching {
        JournalSaveResult.Confirmed(block())
    }.getOrElse { failure ->
        if (failure is CancellationException) throw failure
        mapJournalFailure(failure, spec)
    }

    private fun mapJournalFailure(
        failure: Throwable,
        spec: JournalMutationErrorSpec,
    ): JournalSaveResult = when (failure) {
        is JournalConflictException -> JournalSaveResult.Conflict(failure.serverEntry)
        is JournalPermissionException -> JournalSaveResult.PermissionDenied(failure.message ?: "Sem permissão.")
        is FirebaseFirestoreException -> mapFirestoreFailure(failure, spec)
        else -> {
            Log.w(TAG, "Journal ${spec.actionLabel} uncertain type=${failure::class.simpleName}")
            JournalSaveResult.Uncertain(spec.entryId, spec.operationId, spec.uncertainMessage)
        }
    }

    private fun mapFirestoreFailure(
        failure: FirebaseFirestoreException,
        spec: JournalMutationErrorSpec,
    ): JournalSaveResult {
        Log.w(TAG, "Journal ${spec.actionLabel} failed code=${failure.code}")
        return when (failure.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                JournalSaveResult.PermissionDenied("Você não tem mais acesso a este diário.")
            FirebaseFirestoreException.Code.UNAVAILABLE ->
                JournalSaveResult.Offline(spec.offlineMessage)
            else ->
                JournalSaveResult.Uncertain(spec.entryId, spec.operationId, spec.uncertainMessage)
        }
    }

    private fun requireJournalPermission(condition: Boolean, message: String) {
        if (!condition) throw JournalPermissionException(message)
    }

    private fun verifyCampaignMembership(
        tx: Transaction,
        context: JournalMutationContext,
        inactiveMessage: String,
    ): Boolean {
        val campaignDoc = tx.get(context.campaignRef)
        requireJournalPermission(
            campaignDoc.exists() && campaignDoc.getString("state") == CampaignState.ACTIVE.name,
            inactiveMessage,
        )
        val ownerId = campaignDoc.getString("ownerId").orEmpty()
        val isModerator = context.session.isAdmin || ownerId == context.session.uid
        if (!isModerator) {
            val memberDoc = tx.get(context.memberRef)
            requireJournalPermission(
                memberDoc.exists() && memberDoc.getString("state") == "ACTIVE",
                "Você não participa mais desta campanha.",
            )
        }
        return isModerator
    }

    private fun executeSaveTransaction(
        tx: Transaction,
        context: JournalMutationContext,
        spec: JournalSaveSpec,
    ): CampaignJournalEntry {
        val isModerator = verifyCampaignMembership(tx, context, "Campanha indisponível para edição.")
        val existingDoc = tx.get(context.entryRef)
        val now = System.currentTimeMillis()
        return if (!existingDoc.exists()) {
            createNewJournalEntry(tx, context, spec, now)
        } else {
            updateExistingJournalEntry(tx, context, spec, existingDoc, isModerator)
        }
    }

    private fun createNewJournalEntry(
        tx: Transaction,
        context: JournalMutationContext,
        spec: JournalSaveSpec,
        now: Long,
    ): CampaignJournalEntry {
        val entry = CampaignJournalEntry(
            id = spec.draft.entryId,
            campaignId = spec.campaignId,
            authorId = context.session.uid,
            authorName = context.actorName,
            title = spec.trimmedTitle,
            body = spec.trimmedBody,
            createdAt = now,
            updatedAt = now,
            revision = 1L,
            lastEditorId = context.session.uid,
            lastEditorName = context.actorName,
            operationId = spec.draft.operationId,
            deleted = false,
            deletedAt = null,
        )
        tx.set(context.entryRef, newEntryPayload(entry))
        return entry
    }

    private fun newEntryPayload(entry: CampaignJournalEntry): Map<String, Any?> = mapOf(
        "id" to entry.id,
        "campaignId" to entry.campaignId,
        "authorId" to entry.authorId,
        "authorName" to entry.authorName,
        "title" to entry.title,
        "body" to entry.body,
        "createdAt" to entry.createdAt,
        "updatedAt" to entry.updatedAt,
        "revision" to entry.revision,
        "lastEditorId" to entry.lastEditorId,
        "lastEditorName" to entry.lastEditorName,
        "operationId" to entry.operationId,
        "deleted" to entry.deleted,
        "deletedAt" to entry.deletedAt,
    )

    private fun updateExistingJournalEntry(
        tx: Transaction,
        context: JournalMutationContext,
        spec: JournalSaveSpec,
        existingDoc: DocumentSnapshot,
        isModerator: Boolean,
    ): CampaignJournalEntry {
        val existing = toJournalEntryOrNull(existingDoc)
        requireJournalPermission(existing != null, "Registro inválido.")
        val current = requireNotNull(existing)
        if (current.operationId == spec.draft.operationId && !current.deleted) return current
        requireJournalPermission(current.campaignId == spec.campaignId, "Registro pertence a outra campanha.")
        requireJournalPermission(isModerator || current.authorId == context.session.uid, "Sem permissão para editar este registro.")
        val hasConflict = spec.expectedRevision != null &&
            current.revision != spec.expectedRevision &&
            current.lastEditorId != context.session.uid
        if (hasConflict) throw JournalConflictException(current)

        val now = System.currentTimeMillis()
        val nextRevision = current.revision + 1L
        tx.update(
            context.entryRef,
            mapOf(
                "title" to spec.trimmedTitle,
                "body" to spec.trimmedBody,
                "updatedAt" to now,
                "revision" to nextRevision,
                "lastEditorId" to context.session.uid,
                "lastEditorName" to context.actorName,
                "operationId" to spec.draft.operationId,
                "deleted" to false,
                "deletedAt" to null,
            ),
        )
        return current.copy(
            title = spec.trimmedTitle,
            body = spec.trimmedBody,
            updatedAt = now,
            revision = nextRevision,
            lastEditorId = context.session.uid,
            lastEditorName = context.actorName,
            operationId = spec.draft.operationId,
            deleted = false,
            deletedAt = null,
        )
    }

    private fun executeDeleteTransaction(
        tx: Transaction,
        context: JournalMutationContext,
        operationId: String,
    ): CampaignJournalEntry {
        val isModerator = verifyCampaignMembership(tx, context, "Campanha indisponível.")
        val existing = toJournalEntryOrNull(tx.get(context.entryRef))
        requireJournalPermission(existing != null, "Registro não encontrado.")
        val current = requireNotNull(existing)
        if (current.deleted) return current
        requireJournalPermission(isModerator || current.authorId == context.session.uid, "Sem permissão para excluir este registro.")
        val now = System.currentTimeMillis()
        val nextRevision = current.revision + 1L
        tx.update(
            context.entryRef,
            mapOf(
                "deleted" to true,
                "deletedAt" to now,
                "updatedAt" to now,
                "revision" to nextRevision,
                "lastEditorId" to context.session.uid,
                "lastEditorName" to context.actorName,
                "operationId" to operationId,
            ),
        )
        return current.copy(
            deleted = true,
            deletedAt = now,
            updatedAt = now,
            revision = nextRevision,
            lastEditorId = context.session.uid,
            lastEditorName = context.actorName,
            operationId = operationId,
        )
    }

    private data class JournalMutationContext(
        val db: FirebaseFirestore,
        val session: UserSession,
        val campaignRef: DocumentReference,
        val memberRef: DocumentReference,
        val entryRef: DocumentReference,
        val actorName: String,
    )

    private data class JournalSaveSpec(
        val campaignId: String,
        val draft: CampaignJournalDraft,
        val trimmedTitle: String,
        val trimmedBody: String,
        val expectedRevision: Long?,
    )

    private data class JournalMutationErrorSpec(
        val entryId: String,
        val operationId: String,
        val offlineMessage: String,
        val uncertainMessage: String,
        val actionLabel: String,
    )

    override suspend fun verifyOperation(
        session: UserSession,
        campaignId: String,
        entryId: String,
        operationId: String,
    ): CampaignJournalEntry? {
        val doc = runCatching {
            Firebase.firestore
                .collection(FirestoreCollections.CAMPAIGN_JOURNAL)
                .document(entryId)
                .get(Source.SERVER)
                .await()
        }.getOrNull() ?: return null
        val entry = toJournalEntryOrNull(doc) ?: return null
        return if (entry.campaignId == campaignId && entry.operationId == operationId) entry else null
    }

    override fun clearAccountCache(uid: String) {
        val prefix = "$uid::"
        cache.keys.filter { it.startsWith(prefix) }.forEach(cache::remove)
    }

    private fun cacheKey(uid: String, campaignId: String): String = "$uid::$campaignId"

    private fun toJournalEntryOrNull(doc: DocumentSnapshot): CampaignJournalEntry? {
        if (!doc.exists()) return null
        val campaignId = doc.getString("campaignId")?.trim().orEmpty()
        val authorId = doc.getString("authorId")?.trim().orEmpty()
        if (campaignId.isEmpty() || authorId.isEmpty()) return null
        val rawAuthorName = doc.getString("authorName").orEmpty()
        val rawLastEditor = doc.getString("lastEditorName").orEmpty()
        return CampaignJournalEntry(
            id = doc.getString("id")?.takeIf { it.isNotBlank() } ?: doc.id,
            campaignId = campaignId,
            authorId = authorId,
            authorName = CampaignJournalPolicy.displayAuthor(rawAuthorName, isActiveMemberOrOwner = true),
            title = doc.getString("title").orEmpty(),
            body = doc.getString("body").orEmpty(),
            createdAt = doc.getLong("createdAt") ?: 0L,
            updatedAt = doc.getLong("updatedAt") ?: 0L,
            revision = (doc.getLong("revision") ?: 1L).coerceAtLeast(1L),
            lastEditorId = doc.getString("lastEditorId").orEmpty(),
            lastEditorName = CampaignJournalPolicy.displayAuthor(rawLastEditor.ifBlank { rawAuthorName }, isActiveMemberOrOwner = true),
            operationId = doc.getString("operationId").orEmpty(),
            deleted = doc.getBoolean("deleted") ?: false,
            deletedAt = doc.getLong("deletedAt"),
        )
    }

    private class JournalPermissionException(message: String) : RuntimeException(message)
    private class JournalConflictException(val serverEntry: CampaignJournalEntry) : RuntimeException()

    private companion object {
        const val TAG = "SDO_JOURNAL"
    }
}
