package com.kinderman.sdo.presentation

import android.content.Context
import android.net.Uri
import com.kinderman.sdo.domain.catalog.AchievementCatalog
import com.kinderman.sdo.domain.model.Achievement
import com.kinderman.sdo.domain.model.AchievementCodec
import com.kinderman.sdo.domain.model.AchievementIcon
import com.kinderman.sdo.domain.model.AppDispatchers
import com.kinderman.sdo.domain.model.Campaign
import com.kinderman.sdo.domain.model.CampaignAlertSettings
import com.kinderman.sdo.domain.model.CampaignDelivery
import com.kinderman.sdo.domain.model.CampaignInvitePreview
import com.kinderman.sdo.domain.model.CampaignLibraryEntry
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.CharacterAchievements
import com.kinderman.sdo.domain.model.CharacterSyncConflict
import com.kinderman.sdo.domain.model.InventoryState
import com.kinderman.sdo.domain.model.UserProfile
import com.kinderman.sdo.domain.model.UserSession
import com.kinderman.sdo.domain.model.validInventoryStates
import com.kinderman.sdo.domain.model.withItemInventoryState
import com.kinderman.sdo.domain.policy.CharacterAccessPolicy
import com.kinderman.sdo.domain.repository.CampaignRepository
import com.kinderman.sdo.domain.repository.CharacterRepository
import com.kinderman.sdo.domain.repository.OperationsRepository
import com.kinderman.sdo.domain.usecase.SetHistorianLock
import com.kinderman.sdo.domain.usecase.SetPlayerLock
import com.kinderman.sdo.domain.usecase.TransferCharacterOwner
import java.util.UUID
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AppOperationsCoordinator internal constructor(
    private val scope: CoroutineScope,
    private val repository: CharacterRepository,
    private val campaignRepository: CampaignRepository,
    private val operationsRepository: OperationsRepository,
    private val dispatchers: AppDispatchers?,
    private val currentSession: StateFlow<UserSession?>,
    private val characters: StateFlow<List<Character>>,
    private val campaigns: StateFlow<List<Campaign>>,
    private val conflicts: MutableStateFlow<List<CharacterSyncConflict>>,
    private val invitePreview: MutableStateFlow<CampaignInvitePreview?>,
    private val message: MutableStateFlow<String?>,
    private val ensureOnlineForMutation: () -> Boolean,
    private val ensureSheetMutation: (Character) -> Boolean,
    private val onSaveCharacter: (Character) -> Unit,
    private val runAction: (String?, suspend (UserSession) -> Unit) -> Unit,
    private val runCharacterAction: (String?, suspend (UserSession) -> String) -> Unit,
    private val isAutomaticSync: () -> Boolean,
    private val triggerFullSync: () -> Unit,
    private val triggerCharacterSync: (String) -> Unit,
) {
    private val setPlayerLock = SetPlayerLock(repository)
    private val setHistorianLock = SetHistorianLock(repository)
    private val transferCharacterOwner = TransferCharacterOwner(repository)

    fun add() = runCharacterAction(null) { session -> repository.create(session).id }

    fun addToCampaign(campaign: Campaign, ownerId: String) =
        runCharacterAction("Ficha criada na campanha") { session ->
            repository.create(session, ownerId = ownerId, campaignId = campaign.id).id
        }

    fun changeItemState(character: Character, itemId: String, state: InventoryState) {
        if (!ensureSheetMutation(character)) return
        val item = character.inventory.firstOrNull { it.id == itemId } ?: return
        if (state !in character.validInventoryStates(item)) return
        onSaveCharacter(character.withItemInventoryState(itemId, state))
    }

    fun awardAchievement(character: Character, id: String) = updateAchievements(character) { state, actor ->
        require(AchievementCatalog.find(id) != null || state.custom.any { it.id == id })
        state.award(id, actor, System.currentTimeMillis())
    }

    fun featureAchievement(character: Character, id: String?) = updateAchievements(character) { state, _ ->
        state.feature(id)
    }

    fun createAchievement(character: Character, name: String, description: String, icon: AchievementIcon) =
        updateAchievements(character) { state, _ ->
            state.create(
                Achievement(
                    id = "custom-${UUID.randomUUID()}",
                    name = name.trim(),
                    description = description.trim(),
                    icon = icon,
                    credit = AchievementCatalog.entries.firstOrNull { it.icon == icon }?.credit.orEmpty(),
                ),
            )
        }

    fun importAchievementIcon(context: Context, uri: Uri, onImported: (AchievementIcon) -> Unit) {
        scope.launch {
            runCatching {
                val ioContext = dispatchers?.io ?: EmptyCoroutineContext
                withContext(ioContext) { readAndParseAchievementSvg(context, uri) }
            }.onSuccess(onImported).onFailure { error ->
                if (error is CancellationException) throw error
                message.value = context.getString(com.kinderman.sdo.core.ui.R.string.achievement_svg_error)
            }
        }
    }

    fun saveLibrary(entry: CampaignLibraryEntry) =
        runAction("Biblioteca atualizada") { operationsRepository.saveLibrary(it, entry) }

    fun duplicateLibrary(entry: CampaignLibraryEntry) =
        runAction("Modelo duplicado") { operationsRepository.duplicateLibrary(it, entry) }

    fun archiveLibrary(entry: CampaignLibraryEntry, archived: Boolean) =
        runAction(if (archived) "Modelo arquivado" else "Modelo restaurado") {
            operationsRepository.archiveLibrary(it, entry, archived)
        }

    fun deliverLibrary(entry: CampaignLibraryEntry, recipients: List<Character>, mappings: Map<String, String>) =
        runAction("Entrega enviada") { operationsRepository.deliver(it, entry, recipients, mappings) }

    fun respondDelivery(delivery: CampaignDelivery, accept: Boolean) =
        runAction(if (accept) "Conteúdo aceito" else "Conteúdo recusado") {
            operationsRepository.respondToDelivery(it, delivery, accept)
        }

    fun saveAlertSettings(settings: CampaignAlertSettings) {
        if (!ensureOnlineForMutation()) return
        scope.launch { operationsRepository.saveAlertSettings(settings) }
    }

    fun archiveCampaign(campaign: Campaign, archived: Boolean) = runAction(
        if (archived) "Campanha arquivada" else "Campanha restaurada",
    ) { session -> campaignRepository.archive(session, campaign, archived) }

    fun deleteCampaign(campaign: Campaign) = runAction("Campanha excluída; fichas preservadas") { session ->
        campaignRepository.delete(session, campaign)
    }

    fun leaveCampaign(campaign: Campaign) =
        runAction("Você saiu da campanha; suas fichas foram preservadas") { session ->
            campaignRepository.leave(session, campaign)
        }

    fun removeCampaignMember(campaign: Campaign, userId: String) =
        runAction("Participante removido; fichas preservadas") { session ->
            campaignRepository.removeMember(session, campaign, userId)
        }

    fun createCampaignInvite(campaign: Campaign) {
        if (!ensureOnlineForMutation()) return
        val session = currentSession.value ?: return
        scope.launch {
            runCatching { campaignRepository.createInvite(session, campaign) }
                .onSuccess { invite ->
                    message.value = "Código de convite: ${invite.code}"
                    if (isAutomaticSync()) triggerFullSync()
                }
                .onFailure { message.value = formatAppUserMessage(it, "Falha ao criar convite") }
        }
    }

    fun previewCampaignInvite(code: String) {
        if (!ensureOnlineForMutation()) return
        val session = currentSession.value ?: return
        scope.launch {
            runCatching { campaignRepository.previewInvite(session, code) }
                .onSuccess { preview ->
                    invitePreview.value = preview
                    if (preview == null) message.value = "Convite inválido, revogado ou expirado"
                }
                .onFailure { message.value = formatAppUserMessage(it, "Falha ao consultar convite") }
        }
    }

    fun dismissInvitePreview() {
        invitePreview.value = null
    }

    fun setPlayerLocked(character: Character, locked: Boolean) = runCharacterAction(
        if (locked) "Bloqueio pessoal ativado" else "Bloqueio pessoal removido",
    ) { session ->
        setPlayerLock(session, character, locked)
        character.id
    }

    fun setHistorianLocked(character: Character, locked: Boolean) = runCharacterAction(
        if (locked) "Bloqueio do historiador ativado" else "Bloqueio do historiador removido",
    ) { session ->
        setHistorianLock(session, character, locked)
        character.id
    }

    fun transferOwner(character: Character, owner: UserProfile) = runCharacterAction(
        "Owner transferido para ${owner.firstName}",
    ) { session ->
        transferCharacterOwner(session, character, owner)
        character.id
    }

    fun resolveConflict(conflict: CharacterSyncConflict, remoteFieldIds: Set<String>) {
        if (!ensureOnlineForMutation()) return
        val session = currentSession.value ?: return
        scope.launch {
            runCatching { repository.resolveConflict(session, conflict, remoteFieldIds) }
                .onSuccess {
                    conflicts.value = conflicts.value.filterNot {
                        it.local.id == conflict.local.id && it.remoteUpdatedAt == conflict.remoteUpdatedAt
                    }
                    message.value = "Conflito resolvido"
                    if (conflicts.value.isEmpty() && isAutomaticSync()) triggerCharacterSync(conflict.local.id)
                }
                .onFailure { message.value = formatAppUserMessage(it, "Falha ao resolver conflito") }
        }
    }

    private fun updateAchievements(
        character: Character,
        update: (CharacterAchievements, String) -> CharacterAchievements,
    ) {
        val session = currentSession.value ?: return
        val latest = characters.value.firstOrNull { it.id == character.id } ?: return
        runCatching {
            val gm = campaigns.value.any { it.id == latest.campaignId && it.ownerId == session.uid }
            require(CharacterAccessPolicy.canEdit(session, latest, gm))
            val next = update(latest.achievements, session.uid)
            AchievementCodec.encode(next)
            latest.copy(achievements = next)
        }.onSuccess(onSaveCharacter).onFailure { message.value = formatAppUserMessage(it, "Falha ao salvar conquista") }
    }
}
