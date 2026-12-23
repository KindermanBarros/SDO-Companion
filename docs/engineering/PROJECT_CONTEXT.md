# PROJECT_CONTEXT — SDO Companion

Current source snapshot; [ARCHITECTURE](ARCHITECTURE.md) governs its baseline. Product context: [README](../../README.md).

## Sheet editing and recovery

```mermaid
flowchart TD
    Editor[Sheet editor] -->|Explicit edit| Repository[SyncedCharacterRepository]
    Repository -->|Save locally| Room[(Room projections and pending intents)]
    Room -->|Observe| Editor
    Room -->|Pending fields| Engine[SparkFirestoreSyncEngine]
    Engine -->|Grouped field writes| Cloud[Firestore]
    Cloud -->|Receipts and changes| Engine
    Engine -->|Rebase or recover snapshot| Room
    Room -->|Open conflicts or denied drafts| Review[Review dialog]
    Review -->|User decision| Repository
```

## Modules

| Module | Type / runs on | Responsibility | Depends on |
|---|---|---|---|
| `build-logic` | Included Gradle build | Convention plugins (`sdo.android.library`, `sdo.android.feature`) sharing Android/Compose/Detekt/Ktlint config | None |
| `:app` | Android application, API 30+ | Thin shell (`MainActivity`, `SdoApplication`, `SdoApp`, `AppViewModel`, field conflict and denied draft dialogs, Hilt wiring) | `:core:*`, `:feature:*` |
| `:core:domain` | Pure Kotlin/JVM library | Domain models, rules, catalogs, progression, policies, use cases, repository contracts, `AppDispatchers`, `AppEnvironment`, `AchievementCodec` | None |
| `:core:designsystem` | Android Compose library | `SdoTheme`, `Sdo*` controls, Standard & Cybergrunge tokens, fonts, avatar & filter primitives (zero domain/data deps) | None |
| `:core:ui` | Android Compose library | Shared domain-aware UI (`CharacterFields`, `CollaborativeSheetField`, `DeityDetailDialog`, `CompendiumDetails`, `AchievementEmblem`, `AchievementSvgParser`, shared strings) | `:core:designsystem`, `:core:domain` |
| `:core:data` | Android library | Room `AppDatabase` (`schemas/`), DAOs, migrations, Spark Firestore v2 sync engine, repositories, Firebase Auth, Hilt DI modules | `:core:domain` |
| `:feature:*` (8 modules) | Android Compose libraries | Independent vertical slices: `settings`, `auth`, `journal`, `library`, `session`, `historian`, `dashboard`, `character` (incl. achievements) | `:core:domain`, `:core:designsystem`, `:core:ui` |

Confirmed target hardware: smartphone (owner confirmation). Specific models and physical-device acceptance: Pending. Responsive layouts do not establish physical-device acceptance.

## Communication

- MainActivity hosts SdoApp through Compose.
- SdoApp collects ViewModel flows with lifecycle-aware collection and sends callbacks.
- ViewModels coordinate domain contracts; data repositories implement them using Room DAOs and Firebase SDKs.
- Credential Manager supplies Google credentials to Firebase authentication.
- Repositories exchange Firestore documents during synchronization; [contract](Architecture/firebase_contract.md).

## Long-running flows

1. SdoApplication creates repositories and starts migration/catalog refresh in a process-lifetime IO scope.
2. Auth session observation uses callbackFlow with listener removal on close.
3. ViewModel scopes own observations and local autosave. Foreground and background signals request synchronization from the engine.
4. SdoApp retains surface selection and screen state with rememberSaveable and a saveable state holder.

`LocalSheetSaves` holds the current account's unsaved sheet edits. The sheet repository commits edits to Room's outbox. `AppSyncCoordinator` requests a drain once the current drafts are stored. The engine coalesces queued reads and schedules uploads by account and sheet. WorkManager wakes the same engine for durable recovery.

## Where new code goes

Paths below are relative to app/src/main/java/com/kinderman/sdo/.

| Change | Existing location |
|---|---|
| Screens | `feature/*/src/main/kotlin/com/kinderman/sdo/presentation/` |
| State and coordination | `app/.../AppViewModel.kt`, `feature/auth/.../AuthViewModel.kt`, `feature/journal/.../JournalViewModel.kt`, `feature/library/.../LibraryViewModel.kt` |
| Surface navigation | `app/.../presentation/SdoApp.kt` |
| Business rules and repository contracts | `core/domain/src/main/kotlin/com/kinderman/sdo/domain/` |
| Unified inventory & creation item modal | `feature/character/src/main/kotlin/com/kinderman/sdo/presentation/character/InventoryItemModal.kt` |
| Database, auth and persistence integrations | `core/data/src/main/kotlin/com/kinderman/sdo/data/` (`SparkWireCodec.kt`, `SparkFirestoreSyncEngine.kt`) |
| Shared controls and themes | `core/designsystem/src/main/kotlin/com/kinderman/sdo/ui/` and `core/ui/src/main/kotlin/com/kinderman/sdo/` |
| Tests | Domain regression cases, Room upgrade and reopen under Robolectric, and isolated Firestore rule checks. See [Validation](VALIDATION.md). |

## Current limitations

| Observation | Implication |
|---|---|
| Custom surface navigation | Do not document Jetpack Navigation `NavHost` as implemented |
| Several independent state flows in `AppViewModel` | Do not claim a single global `UiState` contract |
| Existing onboarding reports failing quality/coverage gates | Full onboarding acceptance remains unverified |
| Legacy script gates removed by owner | Use current CI catalog and distinguish test execution from evidence review |

The baseline survey found 41 JVM-test Kotlin files and 5 instrumented files; no local.properties or local libs artifacts.
Existing product/onboarding records remain historical evidence. Operational instructions: [Project contract](../../.agents/gates/project-contract.md).
