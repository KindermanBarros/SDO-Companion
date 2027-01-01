package com.kinderman.sdo.presentation.character

import androidx.activity.compose.BackHandler
import com.kinderman.sdo.ui.sdoClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kinderman.sdo.domain.model.DeityDetailView
import com.kinderman.sdo.domain.model.DivineTier
import com.kinderman.sdo.domain.model.isConceptualDeity
import com.kinderman.sdo.domain.model.normalizeCampaignId
import com.kinderman.sdo.domain.creation.CharacterCreation
import com.kinderman.sdo.domain.creation.DivineAscensionCreation
import com.kinderman.sdo.domain.creation.DivineAscensionCreation.hasPendingDivinePromotion
import com.kinderman.sdo.domain.model.CatalogEntry
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.feature.character.R
import com.kinderman.sdo.domain.model.CharacterLock
import com.kinderman.sdo.domain.model.ResourceValue
import com.kinderman.sdo.domain.model.UserRole
import com.kinderman.sdo.domain.model.UserSession
import com.kinderman.sdo.domain.policy.CharacterAccessPolicy
import com.kinderman.sdo.ui.AdaptiveSingleLineText
import com.kinderman.sdo.ui.CyberGrungeHeroFont
import com.kinderman.sdo.ui.HudBackground
import com.kinderman.sdo.ui.LocalSdoPreferences
import com.kinderman.sdo.ui.SdoIconButton
import com.kinderman.sdo.ui.SdoPreferences
import com.kinderman.sdo.ui.SdoResourceBar
import com.kinderman.sdo.ui.SdoTextButton
import com.kinderman.sdo.ui.SdoTheme
import com.kinderman.sdo.ui.SdoThemeVariant
import com.kinderman.sdo.ui.SdoVisualMode
import com.kinderman.sdo.ui.TechPanel
import com.kinderman.sdo.ui.TelemetryTag
import kotlinx.coroutines.launch

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun CharacterSheetScreen(
    character: Character?,
    session: UserSession?,
    catalog: List<CatalogEntry>,
    snackbarHost: @Composable () -> Unit,
    onBack: () -> Unit,
    onClose: (Character) -> Unit,
    onOpenSession: (String) -> Unit,
    onSave: (Character) -> Unit,
    onAutosave: (Character) -> Unit,
    onPlayerLock: (Character, Boolean) -> Unit,
    onHistorianLock: (Character, Boolean) -> Unit,
    onDelete: (Character) -> Unit,
    modifier: Modifier = Modifier,
    characters: List<Character> = emptyList(),
    loadDeityDetail: suspend (String, String?) -> DeityDetailView? = { _, _ -> null },
    readOnly: Boolean = false,
    accessBadgeHandledByShell: Boolean = false,
    saveError: String? = null,
    isCampaignHistorian: Boolean = false,
    isCampaignResponsible: Boolean = false,
    onOpenJournal: (() -> Unit)? = null,
    fieldPresence: Map<String, String> = emptyMap(),
    onFieldFocus: (String, Boolean) -> Unit = { _, _ -> },
    onImportAchievementIcon: (android.net.Uri, (com.kinderman.sdo.domain.model.AchievementIcon) -> Unit) -> Unit = { _, _ -> },
) {
    if (character == null || session == null) {
        MissingCharacterState(
            sessionAvailable = session != null,
            snackbarHost = snackbarHost,
            onBack = onBack,
            modifier = modifier,
        )
        return
    }
    CharacterSheetContent(
        character = character,
        session = session,
        catalog = catalog,
        snackbarHost = snackbarHost,
        onClose = onClose,
        onOpenSession = onOpenSession,
        onSave = onSave,
        onAutosave = onAutosave,
        onPlayerLock = onPlayerLock,
        onHistorianLock = onHistorianLock,
        onDelete = onDelete,
        modifier = modifier,
        characters = characters,
        loadDeityDetail = loadDeityDetail,
        readOnly = readOnly,
        accessBadgeHandledByShell = accessBadgeHandledByShell,
        saveError = saveError,
        isCampaignHistorian = isCampaignHistorian,
        isCampaignResponsible = isCampaignResponsible,
        onOpenJournal = onOpenJournal,
        fieldPresence = fieldPresence,
        onFieldFocus = onFieldFocus,
        onImportAchievementIcon = onImportAchievementIcon,
    )
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun CharacterSheetContent(
    character: Character,
    session: UserSession,
    catalog: List<CatalogEntry>,
    snackbarHost: @Composable () -> Unit,
    onClose: (Character) -> Unit,
    onOpenSession: (String) -> Unit,
    onSave: (Character) -> Unit,
    onAutosave: (Character) -> Unit,
    onPlayerLock: (Character, Boolean) -> Unit,
    onHistorianLock: (Character, Boolean) -> Unit,
    onDelete: (Character) -> Unit,
    modifier: Modifier = Modifier,
    characters: List<Character> = emptyList(),
    loadDeityDetail: suspend (String, String?) -> DeityDetailView? = { _, _ -> null },
    readOnly: Boolean = false,
    accessBadgeHandledByShell: Boolean = false,
    saveError: String? = null,
    isCampaignHistorian: Boolean = false,
    isCampaignResponsible: Boolean = false,
    onOpenJournal: (() -> Unit)? = null,
    fieldPresence: Map<String, String> = emptyMap(),
    onFieldFocus: (String, Boolean) -> Unit = { _, _ -> },
    onImportAchievementIcon: (android.net.Uri, (com.kinderman.sdo.domain.model.AchievementIcon) -> Unit) -> Unit = { _, _ -> },
    draft: CharacterSheetDraftViewModel = viewModel(key = "sheet-draft:${session.uid}:${character.id}") {
        CharacterSheetDraftViewModel(character)
    },
) {
    val current by draft.current
    val patronPresenca = rememberPatronPresence(
        current = current,
        session = session,
        isCampaignResponsible = isCampaignResponsible,
        characters = characters,
        loadDeityDetail = loadDeityDetail,
    )
    var confirmDelete by rememberSaveable(character.id) { mutableStateOf(false) }
    var confirmHeritageReset by rememberSaveable(character.id) { mutableStateOf(false) }
    var showPhotoPicker by rememberSaveable(character.id) { mutableStateOf(false) }
    val undoSnackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(character) { draft.accept(character) }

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
    val closeIfAllowed: () -> Unit = {
        flushFocusedEdits()
        if (canLeaveCreation) onClose(current)
    }
    BackHandler(onBack = closeIfAllowed)

    val changeCharacter = createCharacterChangeHandler(
        editable = editable,
        rendered = current,
        draft = draft,
        undoSnackbar = undoSnackbar,
        scope = scope,
        onAutosave = onAutosave,
    )

    if (confirmDelete) {
        DeleteCharacterDialog(
            characterName = current.name,
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                onDelete(current)
            },
        )
    }
    if (confirmHeritageReset) {
        ReopenHeritageDialog(
            onDismiss = { confirmHeritageReset = false },
            onConfirm = {
                confirmHeritageReset = false
                changeCharacter(CharacterCreation.reopenHeritage(current))
            },
        )
    }
    if (showPhotoPicker && editable) {
        CharacterPhotoPickerDialog(
            character = current,
            enabled = editable,
            onPhotoChange = { changeCharacter(current.copy(photoUri = it)) },
            onDismiss = { showPhotoPicker = false },
        )
    }

    androidx.compose.runtime.CompositionLocalProvider(
        LocalSheetFieldCollaboration provides SheetFieldCollaboration(
            presence = fieldPresence,
            onFocus = onFieldFocus,
            commitRegistry = commitRegistry,
            isSheetContext = true,
            commitOnBlur = !current.isInCreation,
        ),
    ) {
        HudBackground(modifier = modifier) {
            Scaffold(
                containerColor = Color.Transparent,
                snackbarHost = {
                    Box {
                        snackbarHost()
                        SnackbarHost(undoSnackbar)
                    }
                },
                topBar = {
                    CharacterSheetTopBar(
                        current = current,
                        session = session,
                        readOnly = readOnly,
                        accessBadgeHandledByShell = accessBadgeHandledByShell,
                        editable = editable,
                        isCampaignHistorian = isCampaignHistorian,
                        canDelete = canDelete,
                        canChangePlayerLock = canChangePlayerLock,
                        canLeaveCreation = canLeaveCreation,
                        undoCount = draft.undoCount.value,
                        redoCount = draft.redoCount.value,
                        onNavigateBack = closeIfAllowed,
                        onOpenSession = {
                            flushFocusedEdits()
                            onOpenSession(current.id)
                        },
                        onOpenJournal = onOpenJournal?.let { open ->
                            {
                                flushFocusedEdits()
                                open()
                            }
                        },
                        onUndo = {
                            flushFocusedEdits()
                            draft.undo()?.let(onAutosave)
                        },
                        onRedo = {
                            flushFocusedEdits()
                            draft.redo()?.let(onAutosave)
                        },
                        onSave = {
                            flushFocusedEdits()
                            onSave(current)
                        },
                        onReopenHeritage = { confirmHeritageReset = true },
                        onHistorianLock = { onHistorianLock(current, current.lockType != CharacterLock.HISTORIAN) },
                        onPlayerLock = { onPlayerLock(current, current.lockType != CharacterLock.PLAYER) },
                        onRequestDelete = { confirmDelete = true },
                    )
                },
            ) { padding ->
                CharacterSheetBody(
                    current = current,
                    session = session,
                    catalog = catalog,
                    characters = characters,
                    patronPresenca = patronPresenca,
                    saveError = saveError,
                    editable = editable,
                    isCampaignResponsible = isCampaignResponsible,
                    onChange = changeCharacter,
                    onOpenPhotoPicker = { if (editable) showPhotoPicker = true },
                    onImportAchievementIcon = onImportAchievementIcon,
                    modifier = Modifier.padding(padding).fillMaxSize(),
                )
            }
        }
    }
}

private fun createCharacterChangeHandler(
    editable: Boolean,
    rendered: Character,
    draft: CharacterSheetDraftViewModel,
    undoSnackbar: SnackbarHostState,
    scope: kotlinx.coroutines.CoroutineScope,
    onAutosave: (Character) -> Unit,
): (Character) -> Unit = change@{ changed ->
    if (!editable) return@change
    val before = draft.current.value
    val draftState = draft.recordEdit(rendered, changed) ?: return@change
    onAutosave(draftState)
    val removedItems = findRemovedInventoryItems(before, draftState)
    if (removedItems.isNotEmpty()) {
        scope.launch {
            val restored = promptUndoInventoryRemoval(
                snackbarHostState = undoSnackbar,
                removedItems = removedItems,
                before = before,
                draftState = draftState,
                latestCharacter = { draft.current.value },
            )
            if (restored != null) {
                draft.recordEdit(draft.current.value, restored)?.let(onAutosave)
            }
        }
    }
}

private fun Character.withNextEditTimestamp(previousUpdatedAt: Long): Character =
    copy(updatedAt = maxOf(System.currentTimeMillis(), previousUpdatedAt + 1), dirty = true)

private fun findRemovedInventoryItems(
    before: Character,
    after: Character,
): List<com.kinderman.sdo.domain.model.InventoryItem> =
    before.inventory.filter { previous -> after.inventory.none { it.id == previous.id } }

private suspend fun promptUndoInventoryRemoval(
    snackbarHostState: SnackbarHostState,
    removedItems: List<com.kinderman.sdo.domain.model.InventoryItem>,
    before: Character,
    draftState: Character,
    latestCharacter: () -> Character,
): Character? {
    val message = if (removedItems.size == 1) {
        "${removedItems.single().name.ifBlank { "Item" }} removido"
    } else {
        "Itens removidos"
    }
    val result = snackbarHostState.showSnackbar(
        message = message,
        actionLabel = "DESFAZER",
        withDismissAction = true,
        duration = SnackbarDuration.Long,
    )
    if (result != SnackbarResult.ActionPerformed) return null
    val latest = latestCharacter()
    val restored = if (latest.updatedAt == draftState.updatedAt) {
        before
    } else {
        latest.copy(inventory = (latest.inventory + removedItems).distinctBy { it.id })
    }
    return restored.withNextEditTimestamp(latest.updatedAt)
}

fun sheetAccessSubtitle(
    current: Character,
    session: UserSession,
    readOnly: Boolean,
    isCampaignHistorian: Boolean,
): String = when {
    readOnly -> "Campanha arquivada · somente leitura"
    session.isAdmin -> "Acesso administrativo"
    isCampaignHistorian -> "Acesso da Mestre"
    current.lockType == CharacterLock.HISTORIAN -> "Ficha bloqueada pela Mestre"
    current.lockType == CharacterLock.PLAYER -> "Ficha com bloqueio pessoal"
    else -> "Ficha editável"
}

@Composable
private fun CharacterSheetInlineAccessBanner(
    subtitle: String,
    restricted: Boolean,
) {
    Text(
        text = subtitle,
        color = if (restricted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.labelSmall,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
    )
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun CharacterSheetTopBar(
    current: Character,
    session: UserSession,
    readOnly: Boolean,
    accessBadgeHandledByShell: Boolean,
    editable: Boolean,
    isCampaignHistorian: Boolean,
    canDelete: Boolean,
    canChangePlayerLock: Boolean,
    canLeaveCreation: Boolean,
    undoCount: Int,
    redoCount: Int,
    onNavigateBack: () -> Unit,
    onOpenSession: () -> Unit,
    onOpenJournal: (() -> Unit)?,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSave: () -> Unit,
    onReopenHeritage: () -> Unit,
    onHistorianLock: () -> Unit,
    onPlayerLock: () -> Unit,
    onRequestDelete: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        if (!accessBadgeHandledByShell) {
            CharacterSheetInlineAccessBanner(
                subtitle = sheetAccessSubtitle(current, session, readOnly, isCampaignHistorian),
                restricted = readOnly || current.isLocked,
            )
        }
        TopAppBar(
            windowInsets = WindowInsets(0),
            title = {
                AdaptiveSingleLineText(
                    current.name.uppercase(),
                    style = MaterialTheme.typography.titleMedium,
                    minimumSize = 9.sp,
                )
            },
            navigationIcon = {
                SdoIconButton(onClick = onNavigateBack, enabled = canLeaveCreation) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar")
                }
            },
            actions = {
                CharacterSheetTopBarActions(
                    current = current,
                    session = session,
                    readOnly = readOnly,
                    editable = editable,
                    isCampaignHistorian = isCampaignHistorian,
                    canDelete = canDelete,
                    canChangePlayerLock = canChangePlayerLock,
                    undoCount = undoCount,
                    redoCount = redoCount,
                    onOpenSession = onOpenSession,
                    onOpenJournal = onOpenJournal,
                    onUndo = onUndo,
                    onRedo = onRedo,
                    onSave = onSave,
                    onReopenHeritage = onReopenHeritage,
                    onHistorianLock = onHistorianLock,
                    onPlayerLock = onPlayerLock,
                    onRequestDelete = onRequestDelete,
                )
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background,
                titleContentColor = MaterialTheme.colorScheme.onBackground,
                navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
            ),
        )
    }
}

@Composable
private fun CharacterSheetTopBarActions(
    current: Character,
    session: UserSession,
    readOnly: Boolean,
    editable: Boolean,
    isCampaignHistorian: Boolean,
    canDelete: Boolean,
    canChangePlayerLock: Boolean,
    undoCount: Int,
    redoCount: Int,
    onOpenSession: () -> Unit,
    onOpenJournal: (() -> Unit)?,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSave: () -> Unit,
    onReopenHeritage: () -> Unit,
    onHistorianLock: () -> Unit,
    onPlayerLock: () -> Unit,
    onRequestDelete: () -> Unit,
) {
    val hasAdminReset = session.isAdmin && !readOnly && !current.isInCreation
    val hasHistorianLock = !readOnly && CharacterAccessPolicy.canChangeHistorianLock(session, isCampaignHistorian)
    val journalInMenu = onOpenJournal?.takeIf { editable }
    val hasOverflow = hasAdminReset || hasHistorianLock || canChangePlayerLock || canDelete || journalInMenu != null

    Row(verticalAlignment = Alignment.CenterVertically) {
        SdoIconButton(onOpenSession) {
            Icon(Icons.Default.PlayCircle, "Abrir modo sessão", tint = MaterialTheme.colorScheme.secondary)
        }
        if (onOpenJournal != null && !editable) {
            SdoIconButton(onOpenJournal) {
                Icon(Icons.AutoMirrored.Filled.MenuBook, stringResource(R.string.sheet_open_journal), tint = MaterialTheme.colorScheme.secondary)
            }
        }
        if (editable) {
            SheetHistoryActions(undoCount, redoCount, onUndo, onRedo)
            SdoIconButton(onSave) {
                Icon(Icons.Default.Save, "Salvar", tint = MaterialTheme.colorScheme.primary)
            }
        }
        if (hasOverflow) {
            CharacterSheetOverflowMenu(
                lockType = current.lockType,
                hasAdminReset = hasAdminReset,
                hasHistorianLock = hasHistorianLock,
                canChangePlayerLock = canChangePlayerLock,
                canDelete = canDelete,
                onReopenHeritage = onReopenHeritage,
                onHistorianLock = onHistorianLock,
                onPlayerLock = onPlayerLock,
                onRequestDelete = onRequestDelete,
                onOpenJournal = journalInMenu,
            )
        }
    }
}

@Composable
private fun SheetHistoryActions(undoCount: Int, redoCount: Int, onUndo: () -> Unit, onRedo: () -> Unit) {
    SdoIconButton(onClick = onUndo, enabled = undoCount > 0) {
        Icon(
            Icons.AutoMirrored.Filled.Undo,
            stringResource(R.string.sheet_undo, undoCount),
            tint = if (undoCount > 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline,
        )
    }
    SdoIconButton(
        onClick = onRedo,
        modifier = Modifier.testTag("sheet_redo"),
        enabled = redoCount > 0,
    ) {
        Icon(
            Icons.AutoMirrored.Filled.Redo,
            stringResource(R.string.sheet_redo, redoCount),
            tint = if (redoCount > 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline,
        )
    }
}

@Composable
private fun CharacterSheetOverflowMenu(
    lockType: CharacterLock,
    hasAdminReset: Boolean,
    hasHistorianLock: Boolean,
    canChangePlayerLock: Boolean,
    canDelete: Boolean,
    onReopenHeritage: () -> Unit,
    onHistorianLock: () -> Unit,
    onPlayerLock: () -> Unit,
    onRequestDelete: () -> Unit,
    onOpenJournal: (() -> Unit)?,
) {
    var overflowExpanded by remember { mutableStateOf(false) }
    Box {
        SdoIconButton({ overflowExpanded = true }) {
            Icon(Icons.Default.MoreVert, "Mais opções", tint = MaterialTheme.colorScheme.onSurface)
        }
        DropdownMenu(
            expanded = overflowExpanded,
            onDismissRequest = { overflowExpanded = false },
        ) {
            if (onOpenJournal != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.sheet_open_journal)) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null) },
                    onClick = {
                        overflowExpanded = false
                        onOpenJournal()
                    },
                )
            }
            if (hasAdminReset) {
                DropdownMenuItem(
                    text = { Text("Reabrir escolha secreta de 30 PH") },
                    leadingIcon = { Icon(Icons.Default.Refresh, null, tint = MaterialTheme.colorScheme.secondary) },
                    onClick = {
                        overflowExpanded = false
                        onReopenHeritage()
                    },
                )
            }
            if (hasHistorianLock) {
                LockDropdownMenuItem(
                    locked = lockType == CharacterLock.HISTORIAN,
                    lockedLabel = "Remover bloqueio do historiador",
                    unlockedLabel = "Aplicar bloqueio do historiador",
                    onClick = {
                        overflowExpanded = false
                        onHistorianLock()
                    },
                )
            } else if (canChangePlayerLock) {
                LockDropdownMenuItem(
                    locked = lockType == CharacterLock.PLAYER,
                    lockedLabel = "Remover meu bloqueio",
                    unlockedLabel = "Impedir que eu apague esta ficha",
                    onClick = {
                        overflowExpanded = false
                        onPlayerLock()
                    },
                )
            }
            if (canDelete) {
                DropdownMenuItem(
                    text = { Text("Remover personagem", color = MaterialTheme.colorScheme.error) },
                    leadingIcon = { Icon(Icons.Default.DeleteForever, null, tint = MaterialTheme.colorScheme.error) },
                    onClick = {
                        overflowExpanded = false
                        onRequestDelete()
                    },
                )
            }
        }
    }
}

@Composable
private fun LockDropdownMenuItem(
    locked: Boolean,
    lockedLabel: String,
    unlockedLabel: String,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(if (locked) lockedLabel else unlockedLabel) },
        leadingIcon = {
            Icon(
                if (locked) Icons.Default.LockOpen else Icons.Default.Lock,
                null,
                tint = if (locked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
        },
        onClick = onClick,
    )
}

@Composable
private fun CharacterSheetBody(
    current: Character,
    session: UserSession,
    catalog: List<CatalogEntry>,
    characters: List<Character>,
    patronPresenca: Int?,
    saveError: String?,
    editable: Boolean,
    isCampaignResponsible: Boolean,
    onChange: (Character) -> Unit,
    onOpenPhotoPicker: () -> Unit,
    onImportAchievementIcon: (android.net.Uri, (com.kinderman.sdo.domain.model.AchievementIcon) -> Unit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val canChangeAscension = editable && CharacterAccessPolicy.canChangeAscension(session, isCampaignResponsible)
    val canUseAscensionWizard = editable && (current.ownerId == session.uid || canChangeAscension)
    when {
        current.isInCreation -> CharacterCreationWizard(
            character = current,
            catalog = catalog,
            enabled = editable,
            onChange = onChange,
            modifier = modifier,
            onOpenPhotoPicker = onOpenPhotoPicker,
        )
        current.hasPendingDivinePromotion && canUseAscensionWizard -> DivineAscensionWizard(
            character = current,
            enabled = editable,
            canCancelPromotion = canChangeAscension,
            onChange = onChange,
            modifier = modifier,
        )
        else -> CharacterSheetPager(
            patronPresenca = patronPresenca,
            character = current,
            characters = characters,
            saveError = saveError,
            canChangeAscension = canChangeAscension,
            session = session,
            catalog = catalog,
            editable = editable,
            onChange = onChange,
            onOpenPhotoPicker = onOpenPhotoPicker,
            onImportAchievementIcon = onImportAchievementIcon,
            modifier = modifier,
        )
    }
}

@Composable
private fun CharacterPhotoPickerDialog(
    character: Character,
    enabled: Boolean,
    onPhotoChange: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("IMAGEM DO PERSONAGEM") },
        text = {
            com.kinderman.sdo.ui.SdoCharacterPhotoPicker(
                photoUri = character.photoUri,
                name = character.name,
                enabled = enabled,
                onPhotoChange = onPhotoChange,
            )
        },
        confirmButton = {
            SdoTextButton(onClick = onDismiss) { Text("CONCLUIR") }
        },
    )
}

internal fun shouldReplaceDraft(currentUpdatedAt: Long, incomingUpdatedAt: Long): Boolean =
    incomingUpdatedAt > currentUpdatedAt

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun MissingCharacterState(
    sessionAvailable: Boolean,
    snackbarHost: @Composable () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    HudBackground(modifier = modifier) {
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
    val accent = if (character.isLocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    TechPanel(accent = accent) {
        SheetHeroStatusRow(character = character, session = session, saveError = saveError, accent = accent)
        SheetHeroIdentityRow(
            character = character,
            accent = accent,
            editable = editable,
            onOpenPhotoPicker = onOpenPhotoPicker,
        )
        SheetHeroVitalSummary(character = character, accent = accent)
    }
}

@Composable
private fun SheetHeroStatusRow(
    character: Character,
    session: UserSession,
    saveError: String?,
    accent: Color,
) {
    val lockLabel = when (character.lockType) {
        CharacterLock.HISTORIAN -> "LOCK.H"
        CharacterLock.PLAYER -> "LOCK.P"
        CharacterLock.NONE -> "LV.${character.level}"
    }
    val syncDescription = saveError ?: if (character.dirty) "Sincronizando alterações" else "Ficha sincronizada"
    val syncTint = if (saveError == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            TelemetryTag(if (session.isAdmin) "OVERRIDE.ADMIN" else "ACCOUNT")
            TelemetryTag(lockLabel, accent)
        }
        com.kinderman.sdo.ui.SdoRotatingSyncIcon(
            syncing = character.dirty && saveError == null,
            contentDescription = syncDescription,
            tint = syncTint,
        )
    }
}

@Composable
private fun SheetHeroIdentityRow(
    character: Character,
    accent: Color,
    editable: Boolean,
    onOpenPhotoPicker: () -> Unit,
) {
    val cybergrunge = LocalSdoPreferences.current.visualMode == SdoVisualMode.CYBERGRUNGE
    val heroNameStyle = MaterialTheme.typography.headlineLarge.let {
        if (cybergrunge) it.copy(fontFamily = CyberGrungeHeroFont) else it
    }
    val subtitle = listOf(character.race, character.occupation)
        .filter(String::isNotBlank)
        .joinToString(" // ")
        .ifBlank { "SEM RAÇA // SEM OCUPAÇÃO" }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = if (editable) Modifier.sdoClickable(onClick = onOpenPhotoPicker) else Modifier) {
            com.kinderman.sdo.ui.SdoCharacterAvatar(
                photoUri = character.photoUri,
                name = character.name,
                size = 56.dp,
                accent = accent,
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                character.name.ifBlank { "FICHA SEM NOME" }.uppercase(),
                color = MaterialTheme.colorScheme.onSurface,
                style = heroNameStyle,
            )
            Text(
                subtitle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun SheetHeroVitalSummary(character: Character, accent: Color) {
    val isDeity = character.isConceptualDeity()
    val current = if (isDeity) character.destiny.current else character.life.current
    val maximum = if (isDeity) character.destinyMaximum else character.lifeMaximum
    val primaryLabel = if (isDeity) "PD $current/$maximum" else "VIDA $current/$maximum"
    val secondaryLabel = if (isDeity) {
        "CORRUPÇÃO ${character.corruption.current}%"
    } else {
        "SAN ${character.sanity.current}/${character.sanityMaximum} · ARC ${character.arcane.current}/${character.arcaneMaximum} · EN ${character.energy.current}/${character.energyMaximum}"
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(primaryLabel, color = accent, style = MaterialTheme.typography.labelSmall)
            Text(secondaryLabel, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
        }
        SdoResourceBar(current = current, maximum = maximum, accent = accent, height = 6.dp)
    }
}

@PreviewLightDark
@Composable
private fun CharacterSheetScreenPreview() {
    SdoTheme(preferences = SdoPreferences(theme = SdoThemeVariant.SYSTEM)) {
        CharacterSheetScreen(
            character = Character(
                id = "char-1",
                name = "Kaelen Vance",
                race = "Humano",
                occupation = "Infiltrador",
                level = 3,
                life = ResourceValue(current = 18, maximum = 24),
                arcane = ResourceValue(current = 10, maximum = 14),
            ),
            session = UserSession(
                uid = "user-1",
                displayName = "Jogador",
                email = "player@sdo.app",
                role = UserRole.ADMIN
            ),
            catalog = emptyList(),
            snackbarHost = {},
            onBack = {},
            onClose = {},
            onOpenSession = {},
            onSave = {},
            onAutosave = {},
            onPlayerLock = { _, _ -> },
            onHistorianLock = { _, _ -> },
            onDelete = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun CharacterSheetScreenMissingPreview() {
    SdoTheme(preferences = SdoPreferences(theme = SdoThemeVariant.SYSTEM)) {
        CharacterSheetScreen(
            character = null,
            session = null,
            catalog = emptyList(),
            snackbarHost = {},
            onBack = {},
            onClose = {},
            onOpenSession = {},
            onSave = {},
            onAutosave = {},
            onPlayerLock = { _, _ -> },
            onHistorianLock = { _, _ -> },
            onDelete = {},
        )
    }
}

@Composable
private fun rememberPatronPresence(
    current: Character,
    session: UserSession,
    isCampaignResponsible: Boolean,
    characters: List<Character>,
    loadDeityDetail: suspend (String, String?) -> DeityDetailView?,
): Int? {
    val patronId = current.divineAscension.patronDeityId
    val campaignId = normalizeCampaignId(current.campaignId).takeIf { it.isNotBlank() }
    val canReadPatronPresence = CharacterAccessPolicy.canChangeAscension(session, isCampaignResponsible)
    val divineTier = current.divineAscension.tier
    var patronPresenca by remember(current.id, patronId, campaignId, session, canReadPatronPresence, divineTier) {
        mutableStateOf<Int?>(null)
    }
    val currentLoadDeityDetail by rememberUpdatedState(loadDeityDetail)
    LaunchedEffect(current.id, patronId, campaignId, session, canReadPatronPresence, divineTier, characters) {
        patronPresenca = when {
            divineTier != DivineTier.AVATAR || patronId.isBlank() -> null
            patronId.startsWith("sheet:") -> {
                val sheetId = patronId.removePrefix("sheet:")
                val patronSheet = characters.firstOrNull {
                    it.id == sheetId && normalizeCampaignId(it.campaignId) == (campaignId ?: "")
                }
                patronSheet?.let {
                    it.divineAscension.pillars.presenca -
                        (it.divineRuntime.pillarSuppression.presenca + it.divineRuntime.scenePillarSuppression.presenca)
                            .coerceAtMost(2)
                }?.coerceAtLeast(0)
            }
            canReadPatronPresence -> try {
                currentLoadDeityDetail(patronId, campaignId)?.gmContent?.pillars?.presenca
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            }
            else -> null
        }
    }
    return patronPresenca
}

@Composable
private fun DeleteCharacterDialog(
    characterName: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("REMOVER PERSONAGEM") },
        text = { Text("A exclusão de $characterName será sincronizada com o Firebase e removida do cache local.") },
        confirmButton = {
            SdoTextButton(onClick = onConfirm) { Text("REMOVER", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { SdoTextButton(onClick = onDismiss) { Text("CANCELAR") } },
    )
}

@Composable
private fun ReopenHeritageDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("REABRIR 30 PH") },
        text = { Text("Os itens escolhidos anteriormente com Pontos de Herança serão removidos. A ficha voltará somente às etapas de Equipamento inicial e Revisão com 30 PH disponíveis.") },
        confirmButton = {
            SdoTextButton(onClick = onConfirm) { Text("REABRIR HERANÇA", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { SdoTextButton(onClick = onDismiss) { Text("CANCELAR") } },
    )
}
