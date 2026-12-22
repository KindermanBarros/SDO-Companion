# Synchronization & Connectivity

**Capability ID**: `synchronization` — see [Backlog](../product.md#product-backlog), [Firebase boundary](../../engineering/Architecture/firebase_contract.md), and [Memory](../../MEMORY.md).

## Planned changes

### SYNC-PLAN-006 - Spark Firestore Protocol v2

Active architecture (`protocolVersion = 2`, `schemaVersion = 2`) running 100% on the Firebase Spark tier (no Cloud Functions, Cloud Storage, or RTDB sheet mirrors):

| Area | Spark v2 Contract |
|---|---|
| **Authority & Wire Layout** | Firestore `characters/{id}` root (18 metadata keys) + `fields/{fieldKey}` + `items/{itemId}` (`inv_`, `istate_`, `abil_`, `pow_`, `mys_`, `cond_`, `lcond_`, `note_`, `attr_`) + `items/{id}/fields/{key}` + immutable `operations/{opId}` receipts (`<=10` Rules accesses/rule, `<=20`/tx). |
| **Offline-First Outbox** | Account-scoped Room tables (`account_sheets`, `sheet_intents`, `sheet_conflicts`) persist completed edits (commit-on-blur / flush on sheet text inputs, coalesced `PENDING` `PATCH_FIELDS` batches) and drain via debounced `SparkFirestoreSyncEngine` + `ExistingWorkPolicy.REPLACE` WorkManager. |
| **Convergence & Conflicts** | Independent fields/items merge monotonically; identical-value stale edits and idempotent item `CREATE`s auto-converge; multi-target conflicts surface 3-way (`base`/`local`/`remote`) resolution with transitive topological rebasing of dependent chains. |
| **Legacy Compatibility** | `LegacyFirestoreNormalizer` + `CharacterMigrationManager` normalize `protocolVersion < 2` monolithic docs and mixed numeric/Timestamp dates while preserving unknown keys in `unrecognizedFieldsPayload`. |
| **Presence, Media & Grid** | Firestore `presence/{uid}_{connId}` (`<=120s` TTL); local full-res `localPhotoUri` + optional `<=64 KiB` `media/avatar` thumbnail; isolated RTDB `grid/{campaignId}/{gridId}` with RTDB-only `acl/{uid}`. |

Deployment and migration procedures: [Firebase deploy](../../firebase-deploy.md).

Opening a sheet observes its operation receipts for the lifetime of the sheet screen. Opening or closing an untouched sheet performs no edit. When edits and pulls overlap, newer revisions take precedence over delayed acknowledgements. Inventory, ability, power and mystic edits preserve packed metadata until individual fields override it. A failed sheet download is reported after other downloads finish.

Closing a sheet after losing connectivity still attempts to store edits that were already accepted. If the local write fails, the draft remains available for a retry in the current session. Manual synchronization waits for replacement drafts that arrive during the local write and checks for pending drafts again before sending sheet changes.

**Deity data (BACKLOG-025)**. Ascension and scene runtime use independent Spark fields. Ascension changes require administrator or campaign GM access. Room v38 (`MIGRATION_37_38`) stores the GM lore cache by viewer, campaign and deity alongside Room v37 (`achievementsPayload`).

## Achievement state and Session ceiling repair (`BACKLOG-027`, `BACKLOG-028`)

`fields/achievementsPayload` stores optional version-compatible achievement state with existing field revisions and owner/GM permissions. Empty or invalid payloads decode safely; writes are bounded below the Rules string limit.
Session resource commands retain deltas when the stored ceiling matches the computed maximum. A stale or zero ceiling is repaired together with the current value using a revision-checked field SET, so valid recovery is accepted and concurrent updates surface a conflict. Spending, bounds, ownership, archive and lock policies remain enforced.

## Phase 1 manual baseline

Use a disposable authorized dev sheet. Capture time-bounded Logcat output with `adb logcat -v time SDO_SYNC:D '*:S'`. Enable `adb shell setprop log.tag.SDO_SYNC VERBOSE` only for estimated outgoing transaction payload size. Restore the prior setting afterward. Never attach sheet data or account IDs.

| Scenario | Record and inspect |
|---|---|
| Open, idle 60 seconds, close | Count discovery, head and full reads, listener callbacks and unexpected writes. No idle rotation. |
| Ten rapid adjustments | Sum transaction attempts, requested reads/writes and estimated bytes. Record final value and compare against phase 8 later. |
| Offline save, force stop, reopen | Check authorized edits survive, no active spinner and no offline retry consumption. |
| Reconnect and interrupt an acknowledgement | Correlate hashed operation and sheet tags, verify receipt lookup and a single applied adjustment. Check the second device remains independent. |
| Persistent unavailability | Observe five retry deadlines, then Requer atenção. Tap sync for manual recovery. WorkManager may run later than the minimum delays. |
| Denied collaborator | Confirm no automatic denial loop. Verify draft recovery after access restoration and preservation of unrelated edits. |

Compare only equivalent initial states. Each transaction callback is an attempt. Counts are requested document operations, including aborted attempts. Snapshot counts describe returned documents. Payload size estimates exclude transport overhead. These diagnostics do not measure provider billing.
