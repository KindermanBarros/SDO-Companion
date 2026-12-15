package com.kinderman.sdo.presentation.character

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import com.kinderman.sdo.ui.SdoIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import com.kinderman.sdo.ui.SdoTextButton
import com.kinderman.sdo.ui.SdoScreenMasthead
import com.kinderman.sdo.ui.AdaptiveSingleLineText
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kinderman.sdo.R
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.creation.CharacterCreation
import com.kinderman.sdo.domain.model.CharacterLock
import com.kinderman.sdo.domain.model.CatalogEntry
import com.kinderman.sdo.domain.model.UserSession
import com.kinderman.sdo.domain.policy.CharacterAccessPolicy
import com.kinderman.sdo.ui.Acid
import com.kinderman.sdo.ui.AcidCyan
import com.kinderman.sdo.ui.Barcode
import com.kinderman.sdo.ui.ComplianceMark
import com.kinderman.sdo.ui.CyberGrungeHeroFont
import com.kinderman.sdo.ui.HudBackground
import com.kinderman.sdo.ui.Ice
import com.kinderman.sdo.ui.Muted
import com.kinderman.sdo.ui.Signal
import com.kinderman.sdo.ui.TechPanel
import com.kinderman.sdo.ui.TechInterfaceFont
import com.kinderman.sdo.ui.TelemetryTag
import com.kinderman.sdo.ui.Void
import com.kinderman.sdo.ui.LocalSdoPreferences
import com.kinderman.sdo.ui.SdoVisualMode
import kotlinx.coroutines.launch

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun CharacterSheetScreen(
    character: Character?,
    session: UserSession?,
    catalog: List<CatalogEntry>,
    readOnly: Boolean = false,
    saveError: String? = null,
    isCampaignHistorian: Boolean = false,
    isCampaignResponsible: Boolean = false,
    snackbarHost: @Composable () -> Unit,
    onBack: () -> Unit,
    onClose: (Character) -> Unit,
    onOpenSession: (String) -> Unit,
    onSave: (Character) -> Unit,
    onAutosave: (Character) -> Unit,
    onPlayerLock: (Character, Boolean) -> Unit,
    onHistorianLock: (Character, Boolean) -> Unit,
    onDelete: (Character) -> Unit,
    onOpenJournal: (() -> Unit)? = null,
    fieldPresence: Map<String, String> = emptyMap(),
    onFieldFocus: (String, Boolean) -> Unit = { _, _ -> },
    onImportAchievementIcon: (android.net.Uri, (com.kinderman.sdo.domain.model.AchievementIcon) -> Unit) -> Unit = { _, _ -> },
) {
    if (character == null || session == null) {
        MissingCharacterState(sessionAvailable = session != null, snackbarHost = snackbarHost, onBack = onBack)
        return
    }
    val draft = viewModel(key = "sheet-draft:${session.uid}:${character.id}") {
        CharacterSheetDraftViewModel(character)
    }
    val current by draft.current
    var confirmDelete by rememberSaveable(character.id) { mutableStateOf(false) }
    var confirmHeritageReset by rememberSaveable(character.id) { mutableStateOf(false) }
    var showPhotoPicker by rememberSaveable(character.id) { mutableStateOf(false) }
    val undoSnackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(character) {
        draft.accept(character)
    }
    val editable = !readOnly && CharacterAccessPolicy.canEdit(session, current, isCampaignHistorian)
    // Ownership survives campaign archive/locks: the owner can always remove their own sheet.
    val canDelete = CharacterAccessPolicy.canDelete(session, current, isCampaignHistorian)
    val canChangePlayerLock = !readOnly &&
        CharacterAccessPolicy.canChangePlayerLock(session, current, isCampaignHistorian)
    val commitRegistry = remember(character.id) { SheetFieldCommitRegistry() }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val flushFocusedEdits: () -> Unit = {
        commitRegistry.flushAll()
        focusManager.clearFocus()
    }
    val canLeaveCreation = !current.isInCreation || CharacterCreation.validateStep(1, current).isEmpty()
    val cybergrunge = LocalSdoPreferences.current.visualMode == SdoVisualMode.CYBERGRUNGE
    BackHandler {
        flushFocusedEdits()
        if (!current.isInCreation || CharacterCreation.validateStep(1, current).isEmpty()) {
            onClose(current)
        }
    }

    val rendered = current
    val changeCharacter: (Character) -> Unit = change@{ changed ->
        if (editable) {
            val before = current
            val draftState = draft.recordEdit(rendered, changed) ?: return@change
            val removedItems = before.inventory.filter { item -> draftState.inventory.none { it.id == item.id } }
            onAutosave(draftState)
            if (removedItems.isNotEmpty()) scope.launch {
                val result = undoSnackbar.showSnackbar(
                    message = if (removedItems.size == 1) "${removedItems.single().name.ifBlank { "Item" }} removido" else "Itens removidos",
                    actionLabel = "DESFAZER",
                    withDismissAction = true,
                    duration = SnackbarDuration.Long,
                )
                if (result == SnackbarResult.ActionPerformed) {
                    val latest = current
                    val restored = if (latest.updatedAt == draftState.updatedAt) {
                        before
                    } else {
                        latest.copy(inventory = (latest.inventory + removedItems).distinctBy { it.id })
                    }
                    draft.recordEdit(latest, restored)?.let(onAutosave)
                }
            }
        }
    }

    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("REMOVER PERSONAGEM") },
        text = { Text("A exclusão de ${current.name} será sincronizada com o Firebase e removida do cache local.") },
        confirmButton = {
            SdoTextButton(onClick = { confirmDelete = false; onDelete(current) }) { Text("REMOVER", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { SdoTextButton(onClick = { confirmDelete = false }) { Text("CANCELAR") } },
    )

    if (confirmHeritageReset) AlertDialog(
        onDismissRequest = { confirmHeritageReset = false },
        title = { Text("REABRIR 30 PH") },
        text = { Text("Os itens escolhidos anteriormente com Pontos de Herança serão removidos. A ficha voltará somente às etapas de Equipamento inicial e Revisão com 30 PH disponíveis.") },
        confirmButton = {
            SdoTextButton(onClick = {
                confirmHeritageReset = false
                changeCharacter(CharacterCreation.reopenHeritage(current))
            }) { Text("REABRIR HERANÇA", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { SdoTextButton(onClick = { confirmHeritageReset = false }) { Text("CANCELAR") } },
    )

    androidx.compose.runtime.CompositionLocalProvider(
        LocalSheetFieldCollaboration provides SheetFieldCollaboration(
            presence = fieldPresence,
            onFocus = onFieldFocus,
            commitRegistry = commitRegistry,
            isSheetContext = true,
            commitOnBlur = !current.isInCreation,
        ),
    ) {
        HudBackground {
            Scaffold(
                containerColor = Color.Transparent,
                snackbarHost = {
                    Box {
                        snackbarHost()
                        SnackbarHost(undoSnackbar)
                    }
                },
                topBar = {
                    TopAppBar(
                        title = {
                            Column {
                                AdaptiveSingleLineText(
                                    current.name.uppercase(),
                                    style = MaterialTheme.typography.titleMedium,
                                    minimumSize = 9.sp,
                                )
                                AdaptiveSingleLineText(
                                    text = when {
                                        readOnly -> "Campanha arquivada · somente leitura"
                                        session.isAdmin -> "Acesso administrativo"
                                        isCampaignHistorian -> "Acesso da Mestre"
                                        current.lockType == CharacterLock.HISTORIAN -> "Ficha bloqueada pela Mestre"
                                        current.lockType == CharacterLock.PLAYER -> "Ficha com bloqueio pessoal"
                                        else -> "Ficha editável"
                                    },
                                    color = if (readOnly || current.isLocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.labelSmall,
                                    minimumSize = 8.sp,
                                )
                            }
                        },
                        navigationIcon = {
                            SdoIconButton(
                                onClick = {
                                    flushFocusedEdits()
                                    if (!current.isInCreation || CharacterCreation.validateStep(1, current).isEmpty()) {
                                        onClose(current)
                                    }
                                },
                                enabled = canLeaveCreation,
                            ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar") }
                        },
                        actions = {
                            var overflowExpanded by remember { mutableStateOf(false) }
                            val hasAdminReset = session.isAdmin && !readOnly && !current.isInCreation
                            val hasHistorianLock = !readOnly && CharacterAccessPolicy.canChangeHistorianLock(session, isCampaignHistorian)
                            val journalInMenu = onOpenJournal?.takeIf { editable }
                            val hasOverflow = hasAdminReset || hasHistorianLock || canChangePlayerLock ||
                                canDelete || journalInMenu != null

                            SdoIconButton({
                                flushFocusedEdits()
                                onOpenSession(current.id)
                            }) {
                                Icon(Icons.Default.PlayCircle, "Abrir modo sessão", tint = MaterialTheme.colorScheme.secondary)
                            }
                            if (onOpenJournal != null && !editable) SdoIconButton({
                                flushFocusedEdits()
                                onOpenJournal()
                            }) {
                                Icon(Icons.AutoMirrored.Filled.MenuBook, stringResource(R.string.sheet_open_journal), tint = MaterialTheme.colorScheme.secondary)
                            }
                            if (editable) SdoIconButton(
                                onClick = {
                                    flushFocusedEdits()
                                    draft.undo()?.let(onAutosave)
                                },
                                enabled = draft.undoCount.value > 0,
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Undo,
                                    stringResource(R.string.sheet_undo, draft.undoCount.value),
                                    tint = if (draft.undoCount.value > 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline,
                                )
                            }
                            if (editable) SdoIconButton(
                                onClick = {
                                    flushFocusedEdits()
                                    draft.redo()?.let(onAutosave)
                                },
                                modifier = Modifier.testTag("sheet_redo"),
                                enabled = draft.redoCount.value > 0,
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Redo,
                                    stringResource(R.string.sheet_redo, draft.redoCount.value),
                                    tint = if (draft.redoCount.value > 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline,
                                )
                            }
                            if (editable) SdoIconButton({
                                flushFocusedEdits()
                                onSave(current)
                            }) {
                                Icon(Icons.Default.Save, "Salvar", tint = MaterialTheme.colorScheme.primary)
                            }
                            if (hasOverflow) {
                                Box {
                                    SdoIconButton({ overflowExpanded = true }) {
                                        Icon(Icons.Default.MoreVert, "Mais opções", tint = MaterialTheme.colorScheme.onSurface)
                                    }
                                    DropdownMenu(
                                        expanded = overflowExpanded,
                                        onDismissRequest = { overflowExpanded = false },
                                    ) {
                                        if (journalInMenu != null) {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.sheet_open_journal)) },
                                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.MenuBook, null) },
                                                onClick = {
                                                    overflowExpanded = false
                                                    flushFocusedEdits()
                                                    journalInMenu()
                                                },
                                            )
                                        }
                                        if (hasAdminReset) {
                                            DropdownMenuItem(
                                                text = { Text("Reabrir escolha secreta de 30 PH") },
                                                leadingIcon = { Icon(Icons.Default.Refresh, null, tint = MaterialTheme.colorScheme.secondary) },
                                                onClick = {
                                                    overflowExpanded = false
                                                    confirmHeritageReset = true
                                                },
                                            )
                                        }
                                        if (hasHistorianLock) {
                                            DropdownMenuItem(
                                                text = { Text(if (current.lockType == CharacterLock.HISTORIAN) "Remover bloqueio do historiador" else "Aplicar bloqueio do historiador") },
                                                leadingIcon = {
                                                    Icon(
                                                        if (current.lockType == CharacterLock.HISTORIAN) Icons.Default.LockOpen else Icons.Default.Lock,
                                                        null,
                                                        tint = if (current.lockType == CharacterLock.HISTORIAN) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                                    )
                                                },
                                                onClick = {
                                                    overflowExpanded = false
                                                    onHistorianLock(current, current.lockType != CharacterLock.HISTORIAN)
                                                },
                                            )
                                        } else if (canChangePlayerLock) {
                                            DropdownMenuItem(
                                                text = { Text(if (current.lockType == CharacterLock.PLAYER) "Remover meu bloqueio" else "Impedir que eu apague esta ficha") },
                                                leadingIcon = {
                                                    Icon(
                                                        if (current.lockType == CharacterLock.PLAYER) Icons.Default.LockOpen else Icons.Default.Lock,
                                                        null,
                                                        tint = if (current.lockType == CharacterLock.PLAYER) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                                    )
                                                },
                                                onClick = {
                                                    overflowExpanded = false
                                                    onPlayerLock(current, current.lockType != CharacterLock.PLAYER)
                                                },
                                            )
                                        }
                                        if (canDelete) {
                                            DropdownMenuItem(
                                                text = { Text("Remover personagem", color = MaterialTheme.colorScheme.error) },
                                                leadingIcon = { Icon(Icons.Default.DeleteForever, null, tint = MaterialTheme.colorScheme.error) },
                                                onClick = {
                                                    overflowExpanded = false
                                                    confirmDelete = true
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background,
                            titleContentColor = MaterialTheme.colorScheme.onBackground,
                            navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                        ),
                    )
                },
            ) { padding ->
                if (current.isInCreation) CharacterCreationWizard(
                    character = current,
                    catalog = catalog,
                    enabled = editable,
                    onChange = changeCharacter,
                    modifier = Modifier.padding(padding),
                    onOpenPhotoPicker = { if (editable) showPhotoPicker = true },
                ) else CharacterSheetPager(
                    character = current,
                    saveError = saveError,
                    session = session,
                    catalog = catalog,
                    editable = editable,
                    onChange = changeCharacter,
                    onOpenPhotoPicker = { if (editable) showPhotoPicker = true },
                    onImportAchievementIcon = onImportAchievementIcon,
                    modifier = Modifier.padding(padding).fillMaxSize(),
                )
            }
        }
    }
    if (showPhotoPicker && editable) {
        AlertDialog(
            onDismissRequest = { showPhotoPicker = false },
            title = { Text("IMAGEM DO PERSONAGEM") },
            text = {
                com.kinderman.sdo.ui.SdoCharacterPhotoPicker(
                    photoUri = current.photoUri,
                    name = current.name,
                    enabled = editable,
                    onPhotoChange = { changeCharacter(current.copy(photoUri = it)) },
                )
            },
            confirmButton = {
                SdoTextButton(onClick = { showPhotoPicker = false }) { Text("CONCLUIR") }
            },
        )
    }
}

internal fun shouldReplaceDraft(currentUpdatedAt: Long, incomingUpdatedAt: Long): Boolean =
    incomingUpdatedAt > currentUpdatedAt

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun MissingCharacterState(
    sessionAvailable: Boolean,
    snackbarHost: @Composable () -> Unit,
    onBack: () -> Unit,
) {
    HudBackground {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = snackbarHost,
            topBar = {
                TopAppBar(
                    title = { Text("FICHA INDISPONÍVEL") },
                    navigationIcon = { SdoIconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar ao painel") } },
                )
            },
        ) { padding ->
            Column(
                Modifier.padding(padding).padding(24.dp).fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(Icons.Default.ErrorOutline, null, tint = MaterialTheme.colorScheme.error)
                Text(if (sessionAvailable) "Esta ficha não existe mais ou ainda não foi sincronizada." else "A sessão não está disponível.")
                SdoTextButton(onClick = onBack) { Text("VOLTAR AO PAINEL") }
            }
        }
    }
}

@Composable
internal fun SheetHero(
    character: Character,
    session: UserSession,
    saveError: String? = null,
    editable: Boolean = false,
    onOpenPhotoPicker: () -> Unit = {},
) {
    val cybergrunge = LocalSdoPreferences.current.visualMode == SdoVisualMode.CYBERGRUNGE
    val heroNameStyle = MaterialTheme.typography.headlineLarge.let {
        if (cybergrunge) it.copy(fontFamily = CyberGrungeHeroFont) else it
    }
    TechPanel(accent = if (character.isLocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TelemetryTag(if (session.isAdmin) "OVERRIDE.ADMIN" else "ACCOUNT")
            TelemetryTag(
                when (character.lockType) {
                    CharacterLock.HISTORIAN -> "LOCK.H"
                    CharacterLock.PLAYER -> "LOCK.P"
                    CharacterLock.NONE -> "LV.${character.level}"
                },
                if (character.isLocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )
        }
        Text("ARQUIVO", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = if (editable) Modifier.clickable(onClick = onOpenPhotoPicker) else Modifier,
            ) {
                com.kinderman.sdo.ui.SdoCharacterAvatar(
                    photoUri = character.photoUri,
                    name = character.name,
                    size = 64.dp,
                    accent = if (character.isLocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    character.name.ifBlank { "FICHA SEM NOME" }.uppercase(),
                    color = MaterialTheme.colorScheme.onSurface,
                    style = heroNameStyle,
                )
                Text(
                    listOf(character.race, character.occupation).filter(String::isNotBlank).joinToString(" // ")
                        .ifBlank { "SEM RAÇA // SEM OCUPAÇÃO" },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
        Barcode("${character.id}-${character.name}")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            ComplianceMark()
            com.kinderman.sdo.ui.SdoRotatingSyncIcon(
                syncing = character.dirty && saveError == null,
                contentDescription = saveError ?: if (character.dirty) "Sincronizando alterações" else "Ficha sincronizada",
                tint = if (saveError == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
        }
    }
}
