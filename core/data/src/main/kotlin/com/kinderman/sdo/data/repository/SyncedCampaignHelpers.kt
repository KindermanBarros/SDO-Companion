package com.kinderman.sdo.data.repository

import com.google.firebase.Firebase
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Transaction
import com.google.firebase.firestore.WriteBatch
import com.google.firebase.firestore.firestore
import com.kinderman.sdo.data.local.CampaignDao
import com.kinderman.sdo.data.local.CampaignMemberRecord
import com.kinderman.sdo.data.local.CampaignRecord
import com.kinderman.sdo.data.local.CharacterDao
import com.kinderman.sdo.data.local.toDomain
import com.kinderman.sdo.data.local.toRecord
import com.kinderman.sdo.data.sync.SparkFirestoreSyncEngine
import com.kinderman.sdo.data.sync.SparkWireCodec
import com.kinderman.sdo.data.sync.normalizeFirestoreMap
import com.kinderman.sdo.domain.model.CampaignInvite
import com.kinderman.sdo.domain.model.CampaignMember
import com.kinderman.sdo.domain.model.CampaignMemberState
import com.kinderman.sdo.domain.model.CampaignRole
import com.kinderman.sdo.domain.model.CampaignState
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.OperationType
import com.kinderman.sdo.domain.model.SparkTargetSpec
import com.kinderman.sdo.domain.model.TargetKind
import com.kinderman.sdo.domain.model.TargetOp
import com.kinderman.sdo.domain.model.UserSession
import com.kinderman.sdo.domain.model.computeCanonicalPayloadHash
import com.kinderman.sdo.domain.model.normalizeCampaignId
import java.util.UUID
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await

internal data class JoinCampaignTxRefs(
    val inviteRef: DocumentReference,
    val memberRef: DocumentReference,
)

internal data class LinkCharacterTxRequest(
    val session: UserSession,
    val character: Character,
    val campaignId: String,
    val isOwner: Boolean,
    val campaignRef: DocumentReference,
    val sheetRef: DocumentReference,
    val memberRef: DocumentReference,
)

internal data class UnlinkCharacterTxRequest(
    val session: UserSession,
    val character: Character,
    val campaignId: String,
    val isOwner: Boolean,
    val campaignRef: DocumentReference,
    val sheetRef: DocumentReference,
    val memberRef: DocumentReference,
)

internal data class SheetLinkOpSpec(
    val opId: String,
    val actorUid: String,
    val type: OperationType,
    val target: SparkTargetSpec,
    val payloadHash: String,
    val baseValue: Map<String, String>? = null,
    val desiredValue: Map<String, String>? = null,
    val preconditionCampaignId: String? = null,
)

internal object CampaignFirestorePayloads {
    fun memberToFirestoreMap(member: CampaignMember): Map<String, Any?> = linkedMapOf(
        "campaignId" to member.campaignId,
        "userId" to member.userId,
        "role" to CampaignRole.PLAYER.name,
        "state" to member.state.name,
        "characterIds" to member.characterIds,
        "joinedAt" to member.joinedAt,
        "updatedAt" to member.updatedAt,
        "joinedByInviteId" to member.joinedByInviteId,
    )

    fun inviteToFirestoreMap(invite: CampaignInvite): Map<String, Any?> = linkedMapOf(
        "id" to invite.id,
        "campaignId" to invite.campaignId,
        "code" to invite.code,
        "campaignName" to invite.campaignName,
        "campaignDescription" to invite.campaignDescription,
        "createdBy" to invite.createdBy,
        "recipientUid" to invite.recipientUid,
        "expiresAt" to invite.expiresAt,
        "state" to invite.state,
        "consumedBy" to (invite.consumedBy ?: ""),
        "consumedAt" to invite.consumedAt,
        "revokedAt" to invite.revokedAt,
        "createdAt" to invite.createdAt,
    )

    fun snapshotToInvite(doc: DocumentSnapshot): CampaignInvite? {
        if (!doc.exists()) return null
        val campaignId = doc.getString("campaignId")
            ?.takeIf { it.isNotBlank() }
            ?: doc.reference.parent.parent?.id
            ?: return null
        val consumedAtMs = doc.getTimestamp("consumedAt")?.toDate()?.time
            ?: doc.getLong("consumedAt")
        val consumedByRaw = doc.getString("consumedBy").orEmpty()
        return CampaignInvite(
            id = doc.getString("id") ?: doc.id,
            campaignId = campaignId,
            campaignName = doc.getString("campaignName").orEmpty(),
            campaignDescription = doc.getString("campaignDescription").orEmpty(),
            code = doc.getString("code").orEmpty(),
            createdBy = doc.getString("createdBy").orEmpty(),
            createdAt = doc.getLong("createdAt") ?: 0L,
            expiresAt = doc.getLong("expiresAt"),
            revokedAt = doc.getLong("revokedAt"),
            recipientUid = doc.getString("recipientUid").orEmpty(),
            state = doc.getString("state") ?: "PENDING",
            consumedBy = consumedByRaw.takeIf { it.isNotBlank() },
            consumedAt = consumedAtMs,
            dirty = false,
            lastSyncedAt = doc.getLong("createdAt") ?: 0L,
        )
    }

    fun appendDeleteUnlinkToBatch(batch: WriteBatch, charSnap: DocumentSnapshot, actorUid: String) {
        val data = normalizeFirestoreMap(charSnap.data.orEmpty())
        val prevRev = (data["revision"] as? Number)?.toLong() ?: 1L
        val nextRev = prevRev + 1L
        val opId = UUID.randomUUID().toString()
        val target = SparkTargetSpec(
            kind = TargetKind.SHEET,
            op = TargetOp.UNLINK,
            expectedRevision = prevRev,
            nextRevision = nextRev,
        )
        val payloadHash = computeCanonicalPayloadHash(
            sheetId = charSnap.id,
            type = OperationType.UNLINK_CAMPAIGN,
            targetKey = target.canonicalTargetKey(),
            targets = listOf(target),
        )
        val opRef = charSnap.reference.collection(FirestoreCollections.CHARACTER_OPERATIONS).document(opId)
        batch.set(
            opRef,
            buildSheetLinkOperation(
                SheetLinkOpSpec(opId, actorUid, OperationType.UNLINK_CAMPAIGN, target, payloadHash),
            ),
        )
        batch.set(
            charSnap.reference,
            buildUpdatedSheetRoot(charSnap.data.orEmpty(), SheetRootUpdate("", "", nextRev, opId, actorUid)),
        )
    }

    fun executeJoinByCodeTransaction(
        tx: Transaction,
        refs: JoinCampaignTxRefs,
        session: UserSession,
        campaignId: String,
    ): Pair<CampaignMember, CampaignInvite> {
        val invite = snapshotToInvite(tx.get(refs.inviteRef))
        val isMatchingUsable = invite != null && invite.isUsable() && invite.campaignId == campaignId
        val recipientAllowed = invite != null && (invite.recipientUid.isBlank() || invite.recipientUid == session.uid)
        check(isMatchingUsable && recipientAllowed) { "Convite inválido, revogado ou expirado." }
        val validInvite = requireNotNull(invite)

        val previous = readMember(tx, refs.memberRef)
        if (previous?.isActive == true) return previous to validInvite
        check(previous?.state != CampaignMemberState.REMOVED) {
            "Você foi removido desta campanha. Peça à Mestre para vincular sua ficha novamente."
        }

        val now = System.currentTimeMillis()
        val joined = (previous ?: CampaignMember(campaignId = campaignId, userId = session.uid, joinedAt = now)).copy(
            role = CampaignRole.PLAYER,
            state = CampaignMemberState.ACTIVE,
            joinedByInviteId = validInvite.id,
            updatedAt = now,
            dirty = false,
            lastSyncedAt = now,
        )
        // Atomic single-use PENDING -> CONSUMED coupled with member activation via Rules getAfter.
        tx.update(
            refs.inviteRef,
            mapOf("state" to "CONSUMED", "consumedBy" to session.uid, "consumedAt" to FieldValue.serverTimestamp()),
        )
        tx.set(refs.memberRef, memberToFirestoreMap(joined))
        return joined to validInvite.copy(state = "CONSUMED", consumedBy = session.uid, consumedAt = now, dirty = false)
    }

    fun executeAuthorizeLinkTransaction(
        tx: Transaction,
        sheetRef: DocumentReference,
        session: UserSession,
        characterId: String,
        targetCid: String,
    ) {
        val sheetSnap = tx.get(sheetRef)
        check(sheetSnap.exists()) { "Sincronize a ficha antes de autorizar o vínculo." }
        val rawRoot = sheetSnap.data.orEmpty()
        val prevRev = (rawRoot["revision"] as? Number)?.toLong() ?: 1L
        val nextRev = prevRev + 1L
        val opId = UUID.randomUUID().toString()
        val target = SparkTargetSpec(
            kind = TargetKind.SHEET,
            op = TargetOp.LINK,
            expectedRevision = prevRev,
            nextRevision = nextRev,
            valueJson = "{\"authorizedCampaignId\":\"$targetCid\"}",
        )
        val payloadHash = computeCanonicalPayloadHash(
            sheetId = characterId,
            type = OperationType.LINK_CAMPAIGN,
            targetKey = target.canonicalTargetKey(),
            targets = listOf(target),
        )
        val opRef = sheetRef.collection(FirestoreCollections.CHARACTER_OPERATIONS).document(opId)
        tx.set(
            opRef,
            buildSheetLinkOperation(
                SheetLinkOpSpec(
                    opId = opId,
                    actorUid = session.uid,
                    type = OperationType.LINK_CAMPAIGN,
                    target = target,
                    payloadHash = payloadHash,
                    desiredValue = mapOf("authorizedCampaignId" to targetCid),
                    preconditionCampaignId = targetCid,
                ),
            ),
        )
        tx.set(sheetRef, buildUpdatedSheetRoot(rawRoot, SheetRootUpdate("", targetCid, nextRev, opId, session.uid)))
    }

    fun executeLinkCharacterTransaction(
        tx: Transaction,
        request: LinkCharacterTxRequest,
    ): Pair<Long, CampaignMember> {
        val remoteCampaign = tx.get(request.campaignRef).toObject(CampaignRecord::class.java)
        check(remoteCampaign != null && remoteCampaign.state == CampaignState.ACTIVE.name) {
            "Esta campanha não está ativa."
        }
        val rawRoot = validateSheetForLink(tx.get(request.sheetRef), request, remoteCampaign.ownerId)
        val ownerMembership = readMember(tx, request.memberRef)
        if (request.isOwner && remoteCampaign.ownerId != request.session.uid) {
            check(ownerMembership?.isActive == true) { "Você não participa desta campanha." }
        }
        val activatedMembership = buildActivatedMembership(ownerMembership, request)
        val prevCid = normalizeCampaignId(rawRoot["campaignId"] as? String ?: "")
        val prevRev = (rawRoot["revision"] as? Number)?.toLong() ?: 1L
        val nextRev = prevRev + 1L
        val opId = UUID.randomUUID().toString()
        val target = SparkTargetSpec(
            kind = TargetKind.SHEET,
            op = TargetOp.LINK,
            expectedRevision = prevRev,
            nextRevision = nextRev,
            baseValueJson = "{\"campaignId\":\"$prevCid\"}",
            valueJson = "{\"campaignId\":\"${request.campaignId}\"}",
        )
        val payloadHash = computeCanonicalPayloadHash(
            sheetId = request.character.id,
            type = OperationType.LINK_CAMPAIGN,
            targetKey = target.canonicalTargetKey(),
            targets = listOf(target),
        )
        val opRef = request.sheetRef.collection(FirestoreCollections.CHARACTER_OPERATIONS).document(opId)
        tx.set(
            opRef,
            buildSheetLinkOperation(
                SheetLinkOpSpec(
                    opId = opId,
                    actorUid = request.session.uid,
                    type = OperationType.LINK_CAMPAIGN,
                    target = target,
                    payloadHash = payloadHash,
                    baseValue = mapOf("campaignId" to prevCid),
                    desiredValue = mapOf("campaignId" to request.campaignId),
                    preconditionCampaignId = request.campaignId,
                ),
            ),
        )
        // Atomic member activation + sheet root update preserving ownerId and clearing authorizedCampaignId.
        tx.set(request.memberRef, memberToFirestoreMap(activatedMembership))
        val nextRoot = buildUpdatedSheetRoot(
            rawRoot,
            SheetRootUpdate(request.campaignId, "", nextRev, opId, request.session.uid),
        )
        nextRoot["ownerId"] = rawRoot["ownerId"] as? String ?: ""
        tx.set(request.sheetRef, nextRoot)
        return nextRev to activatedMembership
    }

    fun executeUnlinkCharacterTransaction(
        tx: Transaction,
        request: UnlinkCharacterTxRequest,
    ): Pair<Long, CampaignMember?> {
        val campaignSnap = tx.get(request.campaignRef)
        val remoteCampOwner = campaignSnap.getString("ownerId").orEmpty()
        val remoteCampState = campaignSnap.getString("state").orEmpty()
        validateUnlinkPermissions(request, remoteCampOwner, remoteCampState)

        val sheetSnap = tx.get(request.sheetRef)
        check(sheetSnap.exists()) { "Ficha remota não encontrada." }
        val rawRoot = sheetSnap.data.orEmpty()
        val prevMember = readMember(tx, request.memberRef)

        val prevRev = (rawRoot["revision"] as? Number)?.toLong() ?: 1L
        val nextRev = prevRev + 1L
        val opId = UUID.randomUUID().toString()
        writeUnlinkOperation(tx, request, prevRev, nextRev, opId)
        tx.set(request.sheetRef, buildUpdatedSheetRoot(rawRoot, SheetRootUpdate("", "", nextRev, opId, request.session.uid)))

        val nextMember = buildDetachedMember(prevMember, request.character.id)
        val canUpdateMember = remoteCampState == CampaignState.ACTIVE.name ||
            remoteCampOwner == request.session.uid ||
            request.session.isAdmin
        if (nextMember != null && canUpdateMember) {
            tx.set(request.memberRef, memberToFirestoreMap(nextMember))
        }
        return nextRev to nextMember
    }

    private fun writeUnlinkOperation(
        tx: Transaction,
        request: UnlinkCharacterTxRequest,
        prevRev: Long,
        nextRev: Long,
        opId: String,
    ) {
        val target = SparkTargetSpec(
            kind = TargetKind.SHEET,
            op = TargetOp.UNLINK,
            expectedRevision = prevRev,
            nextRevision = nextRev,
            baseValueJson = "{\"campaignId\":\"${request.campaignId}\"}",
            valueJson = "{\"campaignId\":\"\"}",
        )
        val payloadHash = computeCanonicalPayloadHash(
            sheetId = request.character.id,
            type = OperationType.UNLINK_CAMPAIGN,
            targetKey = target.canonicalTargetKey(),
            targets = listOf(target),
        )
        val opRef = request.sheetRef.collection(FirestoreCollections.CHARACTER_OPERATIONS).document(opId)
        tx.set(
            opRef,
            buildSheetLinkOperation(
                SheetLinkOpSpec(
                    opId = opId,
                    actorUid = request.session.uid,
                    type = OperationType.UNLINK_CAMPAIGN,
                    target = target,
                    payloadHash = payloadHash,
                    baseValue = mapOf("campaignId" to request.campaignId),
                    desiredValue = mapOf("campaignId" to ""),
                ),
            ),
        )
    }

    private fun readMember(tx: Transaction, memberRef: DocumentReference): CampaignMember? {
        val snap = tx.get(memberRef)
        return if (snap.exists()) snap.toObject(CampaignMemberRecord::class.java)?.toDomain() else null
    }

    private fun validateSheetForLink(
        sheetSnap: DocumentSnapshot,
        request: LinkCharacterTxRequest,
        remoteCampaignOwnerId: String,
    ): Map<String, Any?> {
        check(sheetSnap.exists()) { "Sincronize a ficha antes de vinculá-la à campanha." }
        val rawRoot = sheetSnap.data.orEmpty()
        val remoteOwnerId = rawRoot["ownerId"] as? String ?: ""
        check(remoteOwnerId == request.character.ownerId) {
            "O dono da ficha mudou. Sincronize antes de vinculá-la."
        }
        check(rawRoot["deleted"] as? Boolean != true) {
            "A ficha foi excluída online e não pode ser vinculada."
        }
        val prevCid = normalizeCampaignId(rawRoot["campaignId"] as? String ?: "")
        check(prevCid.isBlank() || prevCid == request.campaignId) {
            "A ficha já está vinculada a outra campanha ativa."
        }
        val authorizedCid = normalizeCampaignId(rawRoot["authorizedCampaignId"] as? String ?: "")
        if (!request.isOwner && !request.session.isAdmin) {
            check(remoteCampaignOwnerId == request.session.uid) {
                "Somente o dono ou a Mestre da campanha pode vincular esta ficha."
            }
            check(prevCid == request.campaignId || authorizedCid == request.campaignId) {
                "O dono da ficha precisa autorizar o vínculo com esta campanha antes da Mestre vinculá-la."
            }
        }
        return rawRoot
    }

    private fun buildActivatedMembership(
        ownerMembership: CampaignMember?,
        request: LinkCharacterTxRequest,
    ): CampaignMember {
        val now = System.currentTimeMillis()
        val base = ownerMembership ?: CampaignMember(
            campaignId = request.campaignId,
            userId = request.character.ownerId,
            joinedAt = now,
        )
        return base.copy(
            role = CampaignRole.PLAYER,
            state = CampaignMemberState.ACTIVE,
            characterIds = (ownerMembership?.characterIds.orEmpty() + request.character.id).distinct(),
            updatedAt = now,
            dirty = false,
            lastSyncedAt = now,
        )
    }

    private fun validateUnlinkPermissions(
        request: UnlinkCharacterTxRequest,
        remoteCampOwner: String,
        remoteCampState: String,
    ) {
        check(request.session.isAdmin || request.isOwner || remoteCampOwner == request.session.uid) {
            "Somente o dono da ficha ou a Mestre da campanha pode desvincular esta ficha."
        }
        if (!request.isOwner && !request.session.isAdmin && remoteCampState != CampaignState.ACTIVE.name) {
            error("Campanha arquivada: somente o dono pode desvincular a ficha.")
        }
    }

    private fun buildDetachedMember(prevMember: CampaignMember?, characterId: String): CampaignMember? {
        if (prevMember == null || characterId !in prevMember.characterIds) return null
        val now = System.currentTimeMillis()
        return prevMember.copy(
            characterIds = prevMember.characterIds - characterId,
            updatedAt = now,
            dirty = false,
            lastSyncedAt = now,
        )
    }

    private fun buildSheetLinkOperation(spec: SheetLinkOpSpec): Map<String, Any?> {
        val targetMap = linkedMapOf<String, Any?>(
            "kind" to TargetKind.SHEET.name,
            "itemId" to "",
            "key" to "",
            "op" to spec.target.op.name,
            "expectedRevision" to spec.target.expectedRevision,
            "nextRevision" to spec.target.nextRevision,
        ).apply {
            spec.baseValue?.let { put("baseValue", it) }
            spec.desiredValue?.let { put("desiredValue", it) }
        }
        val preconditions = linkedMapOf<String, Any?>("payloadHash" to spec.payloadHash).apply {
            spec.preconditionCampaignId?.let { put("campaignId", it) }
        }
        return linkedMapOf(
            "id" to spec.opId,
            "actorUid" to spec.actorUid,
            "type" to spec.type.name,
            "outcome" to "COMMITTED",
            "schemaVersion" to SparkWireCodec.SCHEMA_VERSION,
            "createdAt" to FieldValue.serverTimestamp(),
            "targets" to listOf(targetMap),
            "preconditions" to preconditions,
        )
    }

    private data class SheetRootUpdate(
        val campaignId: String,
        val authorizedCampaignId: String,
        val nextRev: Long,
        val opId: String,
        val actorUid: String,
    )

    private fun buildUpdatedSheetRoot(
        rawRoot: Map<String, Any?>,
        update: SheetRootUpdate,
    ): LinkedHashMap<String, Any?> = LinkedHashMap<String, Any?>(rawRoot).apply {
        put("campaignId", update.campaignId)
        put("authorizedCampaignId", update.authorizedCampaignId)
        put("revision", update.nextRev)
        put("lastOperationId", update.opId)
        put("updatedBy", update.actorUid)
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

internal class CampaignSyncCoordinator(
    private val dao: CampaignDao,
    private val characterDao: CharacterDao,
    private val syncEngine: SparkFirestoreSyncEngine?,
) {
    suspend fun sync(session: UserSession) {
        val store = Firebase.firestore
        val campaigns = store.collection(FirestoreCollections.CAMPAIGNS)
        val deletedIds = dao.allCampaigns()
            .filter { it.state == CampaignState.DELETED.name }
            .map { it.id }
            .toSet()

        pushDirtyLocalState(session, campaigns, deletedIds)
        val (campaignIds, alreadyFetchedIds) = pullMembershipsAndOwned(session, store, campaigns)
        pullMissingMemberCampaigns(session, campaigns, campaignIds - alreadyFetchedIds)
        pullReadableMembersAndInvites(session, campaigns, campaignIds, deletedIds)
    }

    private suspend fun pushDirtyLocalState(
        session: UserSession,
        campaigns: CollectionReference,
        deletedIds: Set<String>,
    ) {
        val dirtyCampaigns = dao.dirtyCampaigns()
            .filterNot { it.id in deletedIds }
            .filter { session.isAdmin || it.ownerId == session.uid }
        val (newCampaigns, changedCampaigns) = dirtyCampaigns.partition { it.lastSyncedAt == 0L }

        pushCampaignRecords(newCampaigns, campaigns)
        pushDirtyMembers(session, campaigns, deletedIds)
        pushDirtyInvites(session, campaigns, deletedIds)
        pushCampaignRecords(changedCampaigns, campaigns)
    }

    private suspend fun pushCampaignRecords(records: List<CampaignRecord>, campaigns: CollectionReference) {
        records.forEach { local ->
            campaigns.document(local.id).set(local.copy(dirty = false), SetOptions.merge()).await()
            dao.markCampaignSynced(local.id, local.updatedAt)
        }
    }

    private suspend fun pushDirtyMembers(
        session: UserSession,
        campaigns: CollectionReference,
        deletedIds: Set<String>,
    ) {
        dao.dirtyMembers().filterNot { it.campaignId in deletedIds }.forEach { local ->
            val canPush = session.isAdmin ||
                local.userId == session.uid ||
                dao.campaign(local.campaignId)?.ownerId == session.uid
            if (canPush) {
                val memberRef = campaigns.document(local.campaignId)
                    .collection(FirestoreCollections.CAMPAIGN_MEMBERS_SUBCOLLECTION)
                    .document(local.userId)
                val payload = CampaignFirestorePayloads.memberToFirestoreMap(local.toDomain().copy(role = CampaignRole.PLAYER))
                memberRef.set(payload, SetOptions.merge()).await()
                dao.markMemberSynced(local.campaignId, local.userId, local.updatedAt)
            }
        }
    }

    private suspend fun pushDirtyInvites(
        session: UserSession,
        campaigns: CollectionReference,
        deletedIds: Set<String>,
    ) {
        dao.dirtyInvites().filterNot { it.campaignId in deletedIds }.forEach { local ->
            if (session.isAdmin || dao.campaign(local.campaignId)?.ownerId == session.uid) {
                val reference = campaigns.document(local.campaignId)
                    .collection(FirestoreCollections.CAMPAIGN_INVITES_SUBCOLLECTION)
                    .document(local.id)
                try {
                    reference.set(CampaignFirestorePayloads.inviteToFirestoreMap(local.toDomain())).await()
                } catch (error: FirebaseFirestoreException) {
                    verifyIdempotentInviteConflict(error, reference, local)
                }
                dao.markInviteSynced(local.id, local.createdAt)
            }
        }
    }

    private suspend fun verifyIdempotentInviteConflict(
        error: FirebaseFirestoreException,
        reference: DocumentReference,
        local: com.kinderman.sdo.data.local.CampaignInviteRecord,
    ) {
        if (error.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) throw error
        val existing = reference.get().await()
        val sameInvite = existing.exists() &&
            existing.getString("campaignId") == local.campaignId &&
            existing.getString("code") == local.code &&
            existing.getString("createdBy") == local.createdBy
        if (!sameInvite) throw error
    }

    private suspend fun pullMembershipsAndOwned(
        session: UserSession,
        store: FirebaseFirestore,
        campaigns: CollectionReference,
    ): Pair<MutableSet<String>, HashSet<String>> {
        val (membershipSnapshot, ownedCampaignSnapshot) = coroutineScope {
            val membershipsJob = async {
                store.collectionGroup(FirestoreCollections.CAMPAIGN_MEMBERS_SUBCOLLECTION)
                    .whereEqualTo("userId", session.uid)
                    .get()
                    .await()
            }
            val ownedJob = async {
                if (session.isAdmin) campaigns.get().await()
                else campaigns.whereEqualTo("ownerId", session.uid).get().await()
            }
            membershipsJob.await() to ownedJob.await()
        }

        val remoteMemberships = membershipSnapshot.documents.mapNotNull { it.toObject(CampaignMemberRecord::class.java) }
        remoteMemberships.forEach { dao.upsertMember(it.copy(dirty = false, lastSyncedAt = it.updatedAt)) }
        purgeStaleLocalMemberships(session, remoteMemberships)

        val campaignIds = remoteMemberships
            .filter { it.state == CampaignMemberState.ACTIVE.name }
            .mapTo(mutableSetOf()) { it.campaignId }
        val alreadyFetchedIds = hashSetOf<String>()
        ownedCampaignSnapshot.documents.mapNotNull { doc ->
            doc.toObject(CampaignRecord::class.java)?.copy(id = doc.id)
        }.forEach { campaign ->
            campaignIds += campaign.id
            alreadyFetchedIds += campaign.id
            dao.upsertCampaign(campaign.copy(dirty = false, lastSyncedAt = campaign.updatedAt))
        }
        return campaignIds to alreadyFetchedIds
    }

    private suspend fun purgeStaleLocalMemberships(
        session: UserSession,
        remoteMemberships: List<CampaignMemberRecord>,
    ) {
        if (session.isAdmin) return
        val activeRemoteCampaignIds = remoteMemberships
            .filter { it.userId == session.uid && it.state == CampaignMemberState.ACTIVE.name }
            .mapTo(hashSetOf()) { it.campaignId }
        dao.allMembers()
            .filter {
                it.userId == session.uid &&
                    it.state == CampaignMemberState.ACTIVE.name &&
                    it.campaignId !in activeRemoteCampaignIds
            }
            .forEach { stale -> dao.purgeMember(stale.campaignId, stale.userId) }
    }

    private suspend fun pullMissingMemberCampaigns(
        session: UserSession,
        campaigns: CollectionReference,
        missingIds: Set<String>,
    ) {
        val memberCampaignDocuments = coroutineScope {
            missingIds.map { campaignId -> async { campaigns.document(campaignId).get().await() } }.awaitAll()
        }
        memberCampaignDocuments.forEach { document ->
            val remote = document.toObject(CampaignRecord::class.java)?.copy(id = document.id) ?: return@forEach
            dao.upsertCampaign(remote.copy(dirty = false, lastSyncedAt = remote.updatedAt))
            if (remote.state == CampaignState.DELETED.name) {
                detachDeletedCampaignCharacters(session, remote.id)
            }
        }
    }

    private suspend fun detachDeletedCampaignCharacters(session: UserSession, campaignId: String) {
        characterDao.inCampaign(campaignId).forEach { record ->
            if (record.ownerId == session.uid) {
                syncEngine?.recordConfirmedSheetLinkUpdate(session.uid, record.id, "", 1L)
            } else {
                syncEngine?.purgeSheetForNonOwner(session.uid, record.id)
            }
        }
    }

    private suspend fun pullReadableMembersAndInvites(
        session: UserSession,
        campaigns: CollectionReference,
        campaignIds: Set<String>,
        deletedIds: Set<String>,
    ) {
        val readableIds = resolveReadableCampaignIds(session)
        val (readableMembersByCampaign, remoteInvites) = coroutineScope {
            val membersJob = readableIds.map { campaignId ->
                async { campaignId to fetchCampaignMembers(campaigns, campaignId) }
            }
            val invitesJob = (campaignIds - deletedIds).map { campaignId ->
                async { fetchCampaignInvites(campaigns, campaignId) }
            }
            membersJob.awaitAll() to invitesJob.awaitAll().flatten()
        }
        readableMembersByCampaign.forEach { (_, remoteMembers) ->
            remoteMembers.forEach { remote ->
                val normalized = if (remote.role != CampaignRole.PLAYER.name) {
                    remote.copy(role = CampaignRole.PLAYER.name)
                } else {
                    remote
                }
                dao.upsertMember(normalized.copy(dirty = false, lastSyncedAt = normalized.updatedAt))
            }
        }
        remoteInvites.forEach { dao.upsertInvite(it.copy(dirty = false, lastSyncedAt = it.createdAt).toRecord()) }
    }

    private suspend fun resolveReadableCampaignIds(session: UserSession): Set<String> =
        dao.allCampaigns()
            .filter { record ->
                val isActiveMember = dao.member(record.id, session.uid)?.state == CampaignMemberState.ACTIVE.name
                record.state != CampaignState.DELETED.name &&
                    (session.isAdmin || record.ownerId == session.uid || isActiveMember)
            }
            .mapTo(mutableSetOf()) { it.id }

    private suspend fun fetchCampaignMembers(
        campaigns: CollectionReference,
        campaignId: String,
    ): List<CampaignMemberRecord> = runCatching {
        campaigns.document(campaignId)
            .collection(FirestoreCollections.CAMPAIGN_MEMBERS_SUBCOLLECTION)
            .get()
            .await()
            .documents
            .mapNotNull { it.toObject(CampaignMemberRecord::class.java) }
    }.getOrDefault(emptyList())

    private suspend fun fetchCampaignInvites(
        campaigns: CollectionReference,
        campaignId: String,
    ): List<CampaignInvite> = runCatching {
        campaigns.document(campaignId)
            .collection(FirestoreCollections.CAMPAIGN_INVITES_SUBCOLLECTION)
            .get()
            .await()
            .documents
            .mapNotNull(CampaignFirestorePayloads::snapshotToInvite)
    }.getOrDefault(emptyList())
}
