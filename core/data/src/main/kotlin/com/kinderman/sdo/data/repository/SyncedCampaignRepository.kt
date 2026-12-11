package com.kinderman.sdo.data.repository

import com.google.firebase.Firebase
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.firestore
import com.kinderman.sdo.data.local.CampaignDao
import com.kinderman.sdo.data.local.CampaignInviteRecord
import com.kinderman.sdo.data.local.CampaignMemberRecord
import com.kinderman.sdo.data.local.CampaignRecord
import com.kinderman.sdo.data.local.CharacterDao
import com.kinderman.sdo.data.local.toDomain
import com.kinderman.sdo.data.local.toRecord
import com.kinderman.sdo.data.sync.SparkFirestoreSyncEngine
import com.kinderman.sdo.domain.model.AppDispatchers
import com.kinderman.sdo.domain.model.Campaign
import com.kinderman.sdo.domain.model.CampaignInvite
import com.kinderman.sdo.domain.model.CampaignInvitePreview
import com.kinderman.sdo.domain.model.CampaignMember
import com.kinderman.sdo.domain.model.CampaignMemberState
import com.kinderman.sdo.domain.model.CampaignRole
import com.kinderman.sdo.domain.model.CampaignState
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.UserSession
import com.kinderman.sdo.domain.model.normalizeCampaignId
import com.kinderman.sdo.domain.repository.CampaignRepository
import java.security.SecureRandom
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await

class SyncedCampaignRepository(
    private val dao: CampaignDao,
    private val characterDao: CharacterDao,
    private val syncEngine: SparkFirestoreSyncEngine? = null,
    private val dispatchers: AppDispatchers? = null,
) : CampaignRepository {
    private val syncMutex = Mutex()
    private val random = SecureRandom()
    private val syncCoordinator = CampaignSyncCoordinator(dao, characterDao, syncEngine)

    private fun <T> Flow<T>.applyDefaultDispatcher(): Flow<T> =
        dispatchers?.default?.let(::flowOn) ?: this

    override fun observe(session: UserSession): Flow<List<Campaign>> =
        (if (session.isAdmin) dao.observeAll() else dao.observeForUser(session.uid))
            .map { values -> values.map(CampaignRecord::toDomain).filterNot(Campaign::isDeleted) }
            .distinctUntilChanged().applyDefaultDispatcher()

    override fun observeMembers(campaignId: String): Flow<List<CampaignMember>> =
        dao.observeMembers(campaignId).map { values -> values.map(CampaignMemberRecord::toDomain) }
            .distinctUntilChanged().applyDefaultDispatcher()

    override fun observeMemberships(session: UserSession): Flow<List<CampaignMember>> =
        dao.observeMemberships(session.uid).map { values -> values.map(CampaignMemberRecord::toDomain) }
            .distinctUntilChanged().applyDefaultDispatcher()

    override fun observeInvites(campaignId: String): Flow<List<CampaignInvite>> =
        dao.observeInvites(campaignId).map { values -> values.map(CampaignInviteRecord::toDomain) }
            .distinctUntilChanged().applyDefaultDispatcher()

    override fun observeAllInvites(): Flow<List<CampaignInvite>> =
        dao.observeAllInvites().map { values -> values.map(CampaignInviteRecord::toDomain) }
            .distinctUntilChanged().applyDefaultDispatcher()

    override suspend fun create(session: UserSession, name: String, description: String): Campaign {
        val now = System.currentTimeMillis()
        val campaign = Campaign(
            name = name.trim().ifBlank { "Nova campanha" },
            description = description.trim(),
            ownerId = session.uid,
            createdAt = now,
            updatedAt = now,
            dirty = true,
        )
        dao.upsertCampaign(campaign.toRecord())
        dao.upsertMember(
            CampaignMember(
                campaignId = campaign.id,
                userId = session.uid,
                role = CampaignRole.PLAYER,
                state = CampaignMemberState.ACTIVE,
                joinedAt = now,
                updatedAt = now,
                dirty = true,
            ).toRecord(),
        )
        createStaticInvite(session, campaign, now)
        return campaign
    }

    override suspend fun update(session: UserSession, campaign: Campaign) {
        requireOwner(session, campaign)
        val existing = requireActiveCampaign(campaign.id)
        dao.upsertCampaign(
            campaign.copy(
                ownerId = existing.ownerId,
                state = existing.state,
                archivedAt = existing.archivedAt,
                createdAt = existing.createdAt,
                updatedAt = System.currentTimeMillis(),
                dirty = true,
            ).toRecord(),
        )
    }

    override suspend fun archive(session: UserSession, campaign: Campaign, archived: Boolean) {
        requireOwner(session, campaign)
        val existing = requireCampaign(campaign.id)
        check(!existing.isDeleted) { "Campanhas excluídas não podem ser restauradas." }
        val now = System.currentTimeMillis()
        dao.upsertCampaign(
            existing.copy(
                state = if (archived) CampaignState.ARCHIVED else CampaignState.ACTIVE,
                archivedAt = if (archived) now else null,
                updatedAt = now,
                dirty = true,
            ).toRecord(),
        )
    }

    override suspend fun delete(session: UserSession, campaign: Campaign) = syncMutex.withLock {
        requireOwner(session, requireCampaign(campaign.id))
        val store = Firebase.firestore
        val reference = store.collection(FirestoreCollections.CAMPAIGNS).document(campaign.id)
        val remote = reference.get(Source.SERVER).await()
        check(remote.exists()) { "Sincronize a campanha antes de excluí-la." }
        check(session.isAdmin || remote.getString("ownerId") == session.uid) { "Sem permissão para excluir." }
        val characters = store.collection(FirestoreCollections.CHARACTERS)
            .whereEqualTo("campaignId", campaign.id)
            .get(Source.SERVER)
            .await()
            .documents
        check(characters.size <= MAX_DELETE_BATCH_CHARACTERS) {
            "Desvincule algumas fichas antes de excluir: o limite seguro por operação é de 200 fichas."
        }
        val now = System.currentTimeMillis()
        val batch = store.batch()
        batch.update(reference, mapOf("state" to CampaignState.DELETED.name, "updatedAt" to now))
        characters.forEach { charSnap ->
            CampaignFirestorePayloads.appendDeleteUnlinkToBatch(batch, charSnap, session.uid)
        }
        batch.commit().await()
        detachLocalCampaignCharacters(session, campaign.id)
        dao.upsertCampaign(
            requireCampaign(campaign.id).copy(
                state = CampaignState.DELETED,
                updatedAt = now,
                dirty = false,
                lastSyncedAt = now,
            ).toRecord(),
        )
    }

    override suspend fun leave(session: UserSession, campaign: Campaign) {
        val existing = requireActiveCampaign(campaign.id)
        check(existing.ownerId != session.uid) { "A Mestre que criou a campanha não pode sair dela." }
        val member = dao.member(existing.id, session.uid)?.toDomain()
            ?: error("Você não participa desta campanha.")
        val now = System.currentTimeMillis()
        detachMemberCharacters(session, member, existing.id)
        dao.upsertMember(
            member.copy(
                state = CampaignMemberState.LEFT,
                characterIds = emptyList(),
                updatedAt = now,
                dirty = true,
            ).toRecord(),
        )
    }

    override suspend fun removeMember(session: UserSession, campaign: Campaign, userId: String) {
        requireOwner(session, campaign)
        val existing = requireActiveCampaign(campaign.id)
        check(userId != existing.ownerId) { "A Mestre principal não pode ser removida." }
        val member = dao.member(existing.id, userId)?.toDomain() ?: return
        val now = System.currentTimeMillis()
        detachMemberCharacters(session, member, existing.id)
        dao.upsertMember(
            member.copy(
                state = CampaignMemberState.REMOVED,
                characterIds = emptyList(),
                updatedAt = now,
                dirty = true,
            ).toRecord(),
        )
    }

    override suspend fun createInvite(session: UserSession, campaign: Campaign): CampaignInvite {
        requireOwner(session, campaign)
        val existing = requireActiveCampaign(campaign.id)
        return dao.canonicalInvite(existing.id)?.toDomain()?.takeIf { it.isUsable() }
            ?: createStaticInvite(session, existing, System.currentTimeMillis())
    }

    override suspend fun previewInvite(session: UserSession, code: String): CampaignInvitePreview? {
        val normalized = normalizeCode(code)
        if (normalized.isBlank()) return null
        val invite = findUsableInvite(normalized) ?: return null
        if (invite.recipientUid.isNotBlank() && invite.recipientUid != session.uid) return null

        val campaign = resolveCampaignForInvite(invite)
        if (campaign.isArchived || campaign.isDeleted) return null
        return CampaignInvitePreview(
            campaign = campaign,
            invite = invite,
            alreadyMember = dao.member(campaign.id, session.uid)?.toDomain()?.isActive == true,
        )
    }

    override suspend fun joinByCode(session: UserSession, code: String): Campaign = syncMutex.withLock {
        val preview = previewInvite(session, code) ?: error("Convite inválido, revogado ou expirado.")
        val store = Firebase.firestore
        val campaignRef = store.collection(FirestoreCollections.CAMPAIGNS).document(preview.campaign.id)
        val refs = JoinCampaignTxRefs(
            inviteRef = campaignRef.collection(FirestoreCollections.CAMPAIGN_INVITES_SUBCOLLECTION).document(preview.invite.id),
            memberRef = campaignRef.collection(FirestoreCollections.CAMPAIGN_MEMBERS_SUBCOLLECTION).document(session.uid),
        )
        val (membership, consumedInvite) = store.runTransaction { tx ->
            CampaignFirestorePayloads.executeJoinByCodeTransaction(tx, refs, session, preview.campaign.id)
        }.await()

        dao.upsertCampaign(preview.campaign.copy(dirty = false).toRecord())
        dao.upsertInvite(consumedInvite.toRecord())
        dao.upsertMember(membership.toRecord())
        preview.campaign
    }

    /**
     * Owner pre-authorizes a GM link on [character] by setting `authorizedCampaignId = campaignId`
     * via an atomic Spark v2 `LINK_CAMPAIGN` transaction.
     */
    suspend fun authorizeCampaignLink(
        session: UserSession,
        character: Character,
        campaignId: String,
    ) = syncMutex.withLock {
        val targetCid = normalizeCampaignId(campaignId)
        check(targetCid.isNotBlank()) { "Campanha inválida." }
        check(character.ownerId == session.uid) { "Somente o dono pode autorizar a vinculação da ficha." }
        syncEngine?.drain(session.uid)
        val store = Firebase.firestore
        val sheetRef = store.collection(FirestoreCollections.CHARACTERS).document(character.id)
        store.runTransaction { tx ->
            CampaignFirestorePayloads.executeAuthorizeLinkTransaction(tx, sheetRef, session, character.id, targetCid)
        }.await()
    }

    override suspend fun linkCharacter(
        session: UserSession,
        character: Character,
        campaign: Campaign,
    ): Character = syncMutex.withLock {
        val existing = requireActiveCampaign(campaign.id)
        val isGm = existing.ownerId == session.uid
        val isOwner = character.ownerId == session.uid
        check(isGm || isOwner || session.isAdmin) {
            "Somente o dono ou a Mestre da campanha pode vincular esta ficha."
        }
        if (isOwner) syncEngine?.drain(session.uid)

        val store = Firebase.firestore
        val campaignRef = store.collection(FirestoreCollections.CAMPAIGNS).document(existing.id)
        val request = LinkCharacterTxRequest(
            session = session,
            character = character,
            campaignId = existing.id,
            isOwner = isOwner,
            campaignRef = campaignRef,
            sheetRef = store.collection(FirestoreCollections.CHARACTERS).document(character.id),
            memberRef = campaignRef.collection(FirestoreCollections.CAMPAIGN_MEMBERS_SUBCOLLECTION).document(character.ownerId),
        )
        val (nextRev, membership) = store.runTransaction { tx ->
            CampaignFirestorePayloads.executeLinkCharacterTransaction(tx, request)
        }.await()

        dao.upsertMember(membership.toRecord())
        val updatedChar = character.copy(campaignId = existing.id, dirty = false)
        syncEngine?.recordConfirmedSheetLinkUpdate(session.uid, character.id, existing.id, nextRev, updatedChar)
        val linked = characterDao.get(character.id)?.toDomain() ?: updatedChar
        linked.copy(editingBase = linked)
    }

    override suspend fun unlinkCharacter(session: UserSession, character: Character): Character = syncMutex.withLock {
        val campaignId = normalizeCampaignId(character.campaignId)
        if (campaignId.isBlank()) return@withLock character.copy(campaignId = "")
        val localCampaign = dao.campaign(campaignId)?.toDomain()
        val isOwner = character.ownerId == session.uid
        val isGm = localCampaign?.ownerId == session.uid
        check(session.isAdmin || isOwner || isGm) {
            "Somente o dono da ficha ou a Mestre da campanha pode desvincular esta ficha."
        }
        if (!isOwner && !session.isAdmin && localCampaign?.isArchived == true) {
            error("Campanha arquivada: somente o dono pode desvincular a ficha.")
        }

        val store = Firebase.firestore
        val campaignRef = store.collection(FirestoreCollections.CAMPAIGNS).document(campaignId)
        val request = UnlinkCharacterTxRequest(
            session = session,
            character = character,
            campaignId = campaignId,
            isOwner = isOwner,
            campaignRef = campaignRef,
            sheetRef = store.collection(FirestoreCollections.CHARACTERS).document(character.id),
            memberRef = campaignRef.collection(FirestoreCollections.CAMPAIGN_MEMBERS_SUBCOLLECTION).document(character.ownerId),
        )
        val (nextRev, updatedMember) = store.runTransaction { tx ->
            CampaignFirestorePayloads.executeUnlinkCharacterTransaction(tx, request)
        }.await()

        if (updatedMember != null) dao.upsertMember(updatedMember.toRecord())
        val unlinked = character.copy(campaignId = "", dirty = false)
        if (isOwner || session.isAdmin) {
            syncEngine?.recordConfirmedSheetLinkUpdate(session.uid, character.id, "", nextRev, unlinked)
        } else {
            // Immediately revoke GM's local access and projection.
            syncEngine?.purgeSheetForNonOwner(session.uid, character.id)
        }
        unlinked
    }

    override suspend fun sync(session: UserSession) = syncMutex.withLock {
        syncCoordinator.sync(session)
    }

    private suspend fun findUsableInvite(normalizedCode: String): CampaignInvite? {
        val local = dao.inviteByCode(normalizedCode)?.toDomain()?.takeIf { it.isUsable() }
        val invite = local ?: run {
            val snapshot = Firebase.firestore
                .collectionGroup(FirestoreCollections.CAMPAIGN_INVITES_SUBCOLLECTION)
                .whereEqualTo("code", normalizedCode)
                .limit(1)
                .get()
                .await()
            snapshot.documents.firstOrNull()?.let(CampaignFirestorePayloads::snapshotToInvite)
        }
        return invite?.takeIf { it.isUsable() }
    }

    private suspend fun resolveCampaignForInvite(invite: CampaignInvite): Campaign =
        dao.campaign(invite.campaignId)?.toDomain() ?: run {
            val doc = runCatching {
                Firebase.firestore.collection(FirestoreCollections.CAMPAIGNS)
                    .document(invite.campaignId)
                    .get()
                    .await()
            }.getOrNull()
            doc?.toObject(CampaignRecord::class.java)?.copy(id = doc.id)?.toDomain()
        } ?: Campaign(
            id = invite.campaignId,
            name = invite.campaignName.ifBlank { "Campanha" },
            description = invite.campaignDescription,
            ownerId = invite.createdBy,
            state = CampaignState.ACTIVE,
            dirty = false,
        )

    private suspend fun detachLocalCampaignCharacters(session: UserSession, campaignId: String) {
        characterDao.all().filter { it.campaignId == campaignId }.forEach { record ->
            if (record.ownerId == session.uid) {
                syncEngine?.recordConfirmedSheetLinkUpdate(session.uid, record.id, "", 1L)
            } else {
                syncEngine?.purgeSheetForNonOwner(session.uid, record.id)
            }
        }
    }

    private suspend fun detachMemberCharacters(session: UserSession, member: CampaignMember, campaignId: String) {
        member.characterIds.forEach { characterId ->
            val record = characterDao.get(characterId) ?: return@forEach
            if (normalizeCampaignId(record.campaignId) == campaignId) {
                runCatching { unlinkCharacter(session, record.toDomain()) }
            }
        }
    }

    private suspend fun requireCampaign(id: String): Campaign =
        dao.campaign(id)?.toDomain() ?: error("Campanha não encontrada no cache local.")

    private suspend fun requireActiveCampaign(id: String): Campaign = requireCampaign(id).also {
        check(!it.isArchived) { "Campanhas arquivadas ou excluídas não podem ser alteradas." }
    }

    private fun requireOwner(session: UserSession, campaign: Campaign) {
        check(session.isAdmin || campaign.ownerId == session.uid) {
            "Somente a responsável principal pode executar esta operação."
        }
    }

    private fun generateCode(): String = buildString(CODE_LENGTH) {
        repeat(CODE_LENGTH) { append(CODE_ALPHABET[random.nextInt(CODE_ALPHABET.length)]) }
    }

    private fun normalizeCode(value: String): String = value.trim().uppercase().filter { it in CODE_ALPHABET }

    private suspend fun createStaticInvite(
        session: UserSession,
        campaign: Campaign,
        createdAt: Long,
    ): CampaignInvite {
        val code = generateCode()
        return CampaignInvite(
            id = code,
            campaignId = campaign.id,
            campaignName = campaign.name,
            campaignDescription = campaign.description,
            code = code,
            createdBy = session.uid,
            createdAt = createdAt,
            generation = 1,
            recipientUid = "",
            state = "PENDING",
            consumedBy = null,
            consumedAt = null,
            dirty = true,
        ).also { dao.upsertInvite(it.toRecord()) }
    }

    companion object {
        private const val CODE_LENGTH = 8
        private const val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        private const val MAX_DELETE_BATCH_CHARACTERS = 200
    }
}
