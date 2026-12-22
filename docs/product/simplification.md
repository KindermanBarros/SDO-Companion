# SDO Companion · Simplification roadmap

> The sheet calculates, records and assists. The people at the table decide what happens.

Start with phase 0 on `refactor/product-simplification`, based on [8699ee4](https://github.com/KindermanBarros/SDO-Companion/commit/8699ee4a6fa8847d03eeaf83e35ffc2e6c5d3b43). Keep the integration branch isolated from releases. The [backlog](product.md#product-backlog) owns ordering and [Memory](../MEMORY.md) owns status, evidence and handoff.

Read the [product and automation decisions](requirements/simplification-product.md) and [sync and recovery contract](requirements/simplification-sync.md) before editing their respective areas. Existing requirements describe the baseline until each change lands.

## Working agreement

- Execute one phase at a time. Use a scoped commit or a focused PR targeting the integration branch. Record changed files, evidence, gaps and the next phase in Memory. Preserve unrelated work.
- The owner's sequencing decision applies throughout this initiative. Remove all existing application tests first. During phases 0–10 do not write, port, maintain or run automated tests. Rebuild the suite only in phase 11. Never treat skipped checks as passing.
- For intermediate changes use Kotlin compilation through `./gradlew :app:assembleDebug`, applicable module Detekt, ktlintCheck and lintDebug tasks, scoped diff review and manual verification. Inspect the [CI catalog](../../.agents/gates/ci-checks.md). Use isolated data. Record unavailable checks.
- Keep changes reversible. If data integrity is uncertain, retain the existing path and reproduce with synthetic data. Do not reset storage, publish builds or deploy rules during the refactor.
- Start instruction for a future session: read the backlog and latest Memory entry, confirm the integration head, execute only the next authorized phase, and report its exit evidence.

## Execution sequence

### Phase 0 Remove existing automated tests and adapt CI

Inventory all modules, Gradle convention plugins, version catalogs, Firebase scripts, CI workflows, harness gates and coverage jobs. Record the pre-removal SHA. Delete unit, instrumentation, Compose, Konsist, integration and Firestore Rules suites plus exclusive fixtures, fakes, mocks, runners, reports and dependencies. Preserve production resources, rules, emulators needed for manual checks, Room schemas, migrations, preview data and recovery tooling.

**Exit.** Remove dangling workflow dependencies, test-only compilation and coverage requirements on the integration line. Keep build and static failures visible. Inspect the diff for production deletions. Verify no suite remains and no removed task is invoked. Record remaining branch protection requirements without weakening main.

### Phase 1 Correct synchronization feedback and retries

Trace AppSyncCoordinator, SdoApp, CharacterSheetScreen, SheetSyncStatus and SparkSyncHelpers. Measure an idle sheet, rapid edits, offline save, reconnect and denied access. Separate transfer state from dirty flags, queued work and cloud activity pulses. Classify retryable errors and bound retries.

**Exit.** A queued edit survives restart without animating. Every transfer ends visibly. Record reads, writes, transactions, retries and triggers per scenario as the comparison baseline.

### Phase 2 Classify all automation

[Source-linked inventory and handoffs](requirements/simplification-product.md#automation-inventory)

Follow each editor and Session shortcut through domain operations, repositories, serialization and Firestore Rules. For each behavior record the input, source of truth, category A–F, derived outputs, writes, side effects and planned treatment in the owning requirement. Include import, restore, undo and remote projection.

**Exit.** Every restriction has an explicit disposition. Identify shared technical and gameplay checks before changing code.

### Phase 3 Simplify divine mechanics

Split calculation, payment and link changes in DivinePowerOperations. Update deity editors, vessel actions and Session shortcuts together. Preserve historical payloads and account for ascension authorization in phase 6.

**Exit.** Lower a pillar while over capacity. Capacity and warnings change, links, payments, vessel and fate remain untouched until requested. Reopen the sheet.

### Phase 4 Remove excessive gameplay restrictions

Apply the classification across progression, aptitudes, knowledge, inventory, abilities, conditions, body and combat. Separate spending, effects and dice. Preserve structural validation and reversible user actions.

**Exit.** Use an ability with insufficient energy, make an exceptional build and reach zero life. Each remains editable and no unrequested consequence occurs.

### Phase 5 Unify calculations and managed values

Reuse EquipmentOperations and shared modifier rules. Trace body regions, hand slots, armor, shields, effects and manual adjustments. Identify stored ceilings needed by the wire protocol before removing duplicate outputs.

**Exit.** Equip, replace, unequip and undo a two-handed item. Verify both hands, body protection, bonuses and resource overflow after reopening.

### Phase 6 Unify navigation and capabilities

Move Session shortcuts into sheets and Historian controls into campaigns. Wire capabilities through SdoApp, editors, CharacterAccessPolicy, SparkSheetMutationCoordinator and firebase/firestore.rules. Preserve lock, sharing, deletion, ownership and restricted-content boundaries.

**Exit.** Review owner, read-only, historian, unrelated and admin paths. Verify permissions in an isolated environment. Restricted data must stay out of unauthorized responses and caches.

### Phase 7 Consolidate synchronization ownership

Make SparkFirestoreSyncEngine responsible for scheduling, draining, reconciliation and retry decisions. Reduce AppSyncCoordinator to lifecycle and connectivity signals. Deduplicate foreground, listener and WorkManager triggers by account and sheet.

**Exit.** Open and close an untouched sheet, reconnect during upload, then sign out. No echo uploads, parallel duplicate drains or cross-account work.

### Phase 8 Optimize field batches

Extend safe coalescing in SparkSyncHelpers and SparkWireBatchBuilder. Preserve dependencies, revisions, target budgets, tombstones and operation receipts. Distinguish absolute writes from relative commands.

**Exit.** Compare ten taps against phase 1. Verify delayed acknowledgements, duplicate delivery, cross-device damage and an absolute assignment interleaved with a delta.

### Phase 9 Fetch remote changes incrementally

Use receipt coverage and field revisions to narrow SparkRemotePullCoordinator reads through FirestoreSparkRemoteGateway. Keep full recovery for missing history, deletion ambiguity, incompatible data and new installations.

**Exit.** Compare incremental and fresh projections on representative sheets. Record reads and bytes. Exercise missing receipts, partial item properties and pending local changes.

### Phase 10 Remove obsolete paths and reconcile documentation

Delete redundant coordinators, duplicated calculations, obsolete screens, dead dependencies and superseded rules only after auditing callers and supported older clients. Update capability docs, module map and diagrams. Keep recovery and compatibility paths still in use.

**Exit.** Review the complete diff against the starting point and rerun applicable static checks and manual flows. Freeze behavior and schema before creating tests.

### Phase 11 Build the new automated suite

Create focused tests for the final behaviors in the verification matrix. Restore required test dependencies, CI jobs, emulator isolation and meaningful failure reporting. Keep fixtures synthetic and scoped.

**Exit.** Run the new suites and verify a failing assertion fails CI. Remove temporary diagnostic edits. Document coverage gaps.

### Phase 12 Validate integration and release readiness

Exercise upgrades, fresh installs, two devices, offline transitions, permissions, restore and rollback. Compare operation counts with phase 1, inspect CI, review data compatibility and list residual risks.

**Exit.** Record evidence and unresolved risks in Memory. Return for owner review. Merging, publishing and production rule deployment are separate actions.

## Verification matrix for phases 11 and 12

| Boundary | Required evidence |
|---|---|
| Domain | Deterministic equipment contributions, manual adjustments, overflow, optional costs, divine capacity with no narrative cascade |
| Room and migration | Restart and upgrade with pending edits, legacy packed properties, ownership, tombstones and account isolation |
| Collaboration | Independent fields, same-field conflicts, combined deltas, delayed ACK, repeated delivery and collaborative undo |
| Recovery | Empty store, missing receipt, partial metadata, interruption and repeated pull without uploads |
| Authorization | Owner, historian, admin, stranger, locks, revocation, transfer and spoiler isolation in Firestore Emulator |
| UI and lifecycle | Shared navigation, quick controls, stuck indicators, rotation, backgrounding and reconnect on two devices |
| Cost | Same data and event sequence as phase 1. Compare transactions, documents read/written, bytes and duplicate work separately |

The earlier 34–62 engineering-day estimate predates the test reset. Re-estimate after phase 2 using actual test inventory and baseline measurements.
