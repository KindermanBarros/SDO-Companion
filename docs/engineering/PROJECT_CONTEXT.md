# PROJECT_CONTEXT — SDO Companion

Current source snapshot; [ARCHITECTURE](ARCHITECTURE.md) governs its baseline. Product context: [README](../../README.md).

## Modules

| Module | Type / runs on | Responsibility | Depends on |
|---|---|---|---|
| `:app` | Android application, API 30+ | Compose screens, ViewModels, `SdoApp` shell, Hilt app wiring, manifest, Konsist architecture tests | `:core:domain`, `:core:designsystem`, `:core:ui`, `:core:data` |
| `:core:domain` | Pure Kotlin/JVM library | Domain models, rules, catalogs, progression, policies, use cases, repository contracts, `AppDispatchers`, `AchievementCodec` | None |
| `:core:designsystem` | Android Compose library | `SdoTheme`, `Sdo*` controls, Standard & Cybergrunge tokens, fonts, avatar & filter primitives (zero domain/data deps) | None |
| `:core:ui` | Android Compose library | Domain-aware shared UI (`AchievementEmblem`, `AchievementSvgParser`) | `:core:designsystem`, `:core:domain` |
| `:core:data` | Android library | Room `AppDatabase` (`schemas/`), DAOs, migrations, Spark Firestore v2 sync engine, repositories, Firebase Auth, Hilt DI modules | `:core:domain` |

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
3. ViewModel scopes own observations, autosave and sync; foreground/background events trigger existing sync policy.
4. SdoApp retains surface selection and screen state with rememberSaveable and a saveable state holder.

## Where new code goes

Paths below are relative to app/src/main/java/com/kinderman/sdo/.

| Change | Existing location |
|---|---|
| Screens | presentation/ feature folders |
| State and coordination | presentation/AppViewModel.kt, AuthViewModel.kt |
| Surface navigation | presentation/SdoApp.kt |
| Business rules and repository contracts | `core/domain/src/main/kotlin/com/kinderman/sdo/domain/` |
| Unified inventory & creation item modal | `presentation/character/InventoryItemModal.kt` |
| Database, auth and persistence integrations | `core/data/src/main/kotlin/com/kinderman/sdo/data/` (`SparkWireCodec.kt`, `SparkFirestoreSyncEngine.kt`) |
| Shared controls and themes | `core/designsystem/src/main/kotlin/com/kinderman/sdo/ui/` and `core/ui/src/main/kotlin/com/kinderman/sdo/ui/` |
| Tests | Per-module `src/test/kotlin` (`:core:domain`, `:core:designsystem`, `:core:ui`, `:core:data`) and `app/src/{test,androidTest}/java` |

## Current limitations

| Observation | Implication |
|---|---|
| Custom surface navigation | Do not document Jetpack Navigation `NavHost` as implemented |
| Several independent state flows in `AppViewModel` | Do not claim a single global `UiState` contract |
| Existing onboarding reports failing quality/coverage gates | Full onboarding acceptance remains unverified |
| Legacy script gates removed by owner | Use current CI catalog and distinguish test execution from evidence review |

The baseline survey found 41 JVM-test Kotlin files and 5 instrumented files; no local.properties or local libs artifacts.
Existing product/onboarding records remain historical evidence. Operational instructions: [Project contract](../../.agents/gates/project-contract.md).
