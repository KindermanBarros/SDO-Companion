# Field synchronization and recovery

[Roadmap](../simplification.md) · [Existing requirements](synchronization.md) · [Wire contract](../../engineering/Architecture/firebase_contract.md) · [Security rules](../../../firebase/firestore.rules)

Retain Kotlin, Compose, Room, StateFlow, Hilt, Firestore Spark and WorkManager. Keep the domain independent of Firebase. Reuse the existing field protocol. No mandatory paid services or new backend.

## Boundaries

| Owner | Responsibility |
|---|---|
| Sheet editor | Apply explicit actions and deterministic management. Commit focused text on blur/flush and protect drafts through lifecycle changes. |
| Room repository | Persist projected values and pending changes atomically by account in account_sheets, sheet_intents and sheet_conflicts. Observe Room for UI. |
| AppSyncCoordinator | Forward lifecycle, manual, connectivity and cloud events. Preserve automatic sync preferences. |
| SparkFirestoreSyncEngine | Own scheduling, per-sheet serialization, bounded cross-sheet parallelism, acknowledgements and retries. |
| SparkSheetMutationCoordinator | Compare authoritative inputs and enqueue safe changes. Retain authorization checks. |
| SparkWireBatchBuilder and SparkSyncHelpers | Consolidate compatible pending edits and respect operation budgets. |
| SparkIntentTransactionExecutor | Protect revision checks, receipts, conflict detection and idempotent application. |
| SparkRemotePullCoordinator and FirestoreSparkRemoteGateway | Discover changes, fetch affected documents and recover incomplete projections. |
| WorkManager | Resume eligible durable work through the same engine. Avoid a second independent sender. |

## Phase 1 diagnosis

Inspect [SdoApp](../../../app/src/main/java/com/kinderman/sdo/presentation/SdoApp.kt#L643-L650), [CharacterSheetScreen](../../../feature/character/src/main/kotlin/com/kinderman/sdo/presentation/character/CharacterSheetScreen.kt#L877) and [AppSyncCoordinator](../../../app/src/main/java/com/kinderman/sdo/presentation/AppSyncCoordinator.kt#L158-L177) at the baseline commit. Pending counts, dirty flags and cloud pulses can animate without network activity. A network loop remains unverified.

Trace trigger, anonymized sheet identifier, operation ID, enqueue/start/end time, attempts, result, requested reads, writes, bytes and listener callbacks. Exclude sheet contents and account secrets. Distinguish app estimates from provider usage.

| State | Rule |
|---|---|
| Salvo | Local commit succeeded and required cloud changes are acknowledged |
| Salvo no dispositivo | Durable edits await upload or retry |
| Sincronizando | Animate only during an actual transfer attempt. Clear on success, failure, cancellation, disconnect and timeout. |
| Offline | Connectivity unavailable. Show pending count separately and preserve authorized offline editing via offlineEditableIds. |
| Requer atenção | Persistent rejection, unresolved conflict, denied access or exhausted retries. Offer appropriate recovery. |

Local persistence failure overrides success messages. Show a separate save error and preserve the unsaved edit. Keep conflicts visible even when another sheet is transferring.

- Wait for connectivity offline. Retry transient failures with jitter, initially 5 s, 15 s, 1 min, 5 min and 15 min subject to scheduler limits. Persist attempts across restarts. Stop after the budget. Manual retry resumes eligible work.
- For timeout with unknown outcome, check the receipt before resubmission. Pause access failures until authorization changes. Never loop on invalid data or conflicts.
- Combine duplicate requests and schedule a further pass only for newer work. A cache echo, local acknowledgement or remote projection must never create a new edit. Scope listeners to account and active sheet. Cancel cleanly on logout.

## Outgoing field updates

1. Keep stable entity IDs, base revisions, operation ID, ordering, dependencies, timestamps and status. Reuse current intents. Persist before delaying network work.
2. Synchronize base attributes, explicit adjustments, current resources, equipment references, item properties, effects, links and pillar inputs. Derive totals locally only when all supported clients can reproduce them. Keep stored ceilings required by resource commands.
3. Start with 300–500 ms for equipment, 500–1,000 ms for resources and attributes, 1–2 s for text or bulk edits. Cap continuous deferral, flush on explicit sync and schedule background recovery. Tune from measurements.
4. Consolidate compatible unsent PATCH_FIELDS assignments without dependents. A → B → C becomes C. Elide a return to acknowledged state only when no intervening operation relies on it. Preserve in-flight changes.
5. Combine relative deltas only if identity, target, ceiling, order, rounding, clamping and receipts permit equivalent results. Keep SET and ADJUST distinct. Preserve revision-checked ceiling repairs and existing create/delete ordering.
6. Keep target budgeting in sync with validTargets in Firestore Rules. The current upper bound is seven with tighter restrictions for some kinds. One batch can still incur several billed document writes. Retain atomic receipts and preconditions. Use a simpler write only if equivalent guarantees are demonstrated.
7. Acknowledge only the sent version. If 35 is being uploaded and the local value becomes 30, keep 30 pending. Never replay an acknowledged adjustment.

## Inbound changes and concurrency

- Preserve bounded dashboard listeners and receipt observation for open sheets. Reuse the latest known head. Gather all changed targets since the confirmed revision, including tombstones, parent records, dependencies and item fields.
- Check continuity and authorization. Read only needed documents when complete. Merge revisions monotonically in Room, overlay newer pending edits and advance the cursor only after successful persistence.
- Fall back to full fetch for first load, missing history, incompatible schemas, uncertain deletion or inconsistent snapshots. Never replace a complete property map with a partial fragment. Distinguish explicit removal from an absent key.
- Merge unrelated fields and distinct inventory IDs independently. Deduplicate identical assignments. Preserve both versions for divergent text, conflicting slots, deletion versus editing and ambiguous SET versus ADJUST.
- From 40 life, independent −5 and −3 adjustments yield 32. Undo the first adjustment to obtain 37. A retry must leave the result unchanged. If a later absolute edit intervenes, request resolution.
- Retain conflict recovery, operation history and original IDs. Never interpret denied access as consent to erase pending work. Isolate revoked records from unauthorized display.

## Compatibility and cost checks

Use the [production recovery record](../../MEMORY.md) as a failure model. Recreate missing ability names and costs with synthetic data. Verify packed property completeness, effect documents, null defaults, ownership, campaign links, locks and restricted information after upgrade and empty-store recovery.

| Scenario | Target |
|---|---|
| Untouched sheet opened then closed | Zero edit writes or self-triggered transfers |
| Ten compatible rapid taps | Aim for one or two consolidated operations. Count documents and retries separately. |
| One small remote edit | Avoid full fetch when receipt coverage permits |
| Offline → restart → reconnect → offline | Preserve all pending edits and account isolation |
| Repeated pull of unchanged data | No uploads and no duplicate effects |

Compare against phase 1 before removing compatibility paths. Keep production unchanged during evaluation. If an upgrade fails, stop rollout, preserve pending data and restore a compatible reader before resuming. Never use a destructive database reset.

## Phase 7 scheduling and manual checks

The engine owns sheet upload timers, serialized drains, queued refreshes and retry decisions. A waiting upload may be replaced for the same account and sheet. A running transaction is allowed to finish. A full pass includes campaign, owner and operations refresh through the caller's session-bound callback. A later notification can queue one follow-up read per key. Receipt and root events for a sheet request reads only. A wave admits at most six independent sheets and one operation per sheet.

WorkManager keeps one connected job per account with a 15-second initial delay. It reopens the same Room queue and respects the existing per-intent retry deadlines. The delay is a minimum. A stopped worker or logout must leave durable intents recoverable.

Verify with two disposable accounts and the transfer log in an isolated project.

- Open and close an untouched sheet. Check that no edit or upload appears. Verify that a second device using the same account can still deliver edits.
- Edit twice while reconnecting. Trigger foreground refresh and the worker during upload. Compare operation IDs, receipts and final fields. Check that acknowledging a local edit causes no echo upload.
- Pause automatic synchronization, edit and reconnect. Verify the draft persists locally and that manual synchronization resumes it. Check persistent failure and recovery across a restart.
- Sign out during a delayed upload and during a transfer. Log in as the other account. Verify no original-account writes or status updates under the new session, then sign back in and verify recovery.

## Phase 8 outgoing batches and manual comparison

After Room commits an ordinary edit, the first pending edit starts a fixed window per account and sheet. Equipment state uses 400 ms, resources and attributes use 800 ms, and remaining edits use 1,600 ms. Explicit sync can drain earlier. Later edits do not restart the timer. A bounded in-memory set identifies newly created ordinary edits eligible for merging. Restart or eviction keeps the old payload immutable. Pending edits remain in Room.

Only merge compatible consecutive assignments with matching values and revisions, no dependent operations and no previous upload attempt. Keep an initial field CREATE when editing an omitted default. Separate patches with distinct predecessors. Keep session command IDs and deltas independent. Selection and marking SENDING occupy one local transaction, followed by network work outside Room.

Compare phase 1 and phase 8 on the same isolated sheet and device. Capture operation IDs, attempts, transaction count, document writes and final values separately. These are expected outcomes, pending device measurement.

- Enter ten absolute values for one existing resource in under 800 ms without a manual flush. Expect one pending assignment to the final value before upload. Repeat with an omitted field and with a return to the acknowledged value.
- Fill five ordinary fields, then add two independent fields. The old append limit required another operation. The shared seven-target budget allows one. Repeat with an item subfield and verify the five-target limit.
- Delay acknowledgement of 35, edit to 30, restart and redeliver the first receipt. Confirm 30 remains pending until acknowledged. Repeat while offline.
- Compare independent damage commands from two devices and an intervening absolute assignment. Verify one receipt per command and revision conflict handling. Check that restoring and deleting an item stay separate.

## Phase 9 incremental reads and manual comparison

A head check compares root revision, deletion, receipt ID and server time. Older time-only markers get a full refresh. Room stores the receipt marker with the projected snapshot in the existing revision map. The engine retains up to eight complete remote document sets in memory, keyed by account and sheet. It clears them on account activation and logout. An unchanged head can skip a download without an in-memory copy.

For a changed sheet, require the previous receipt in a server query bounded to 17 documents including the anchor. Replay revisions in server order, then read the newest version of each distinct field or item field, up to 12 targets. Check the operation ID and revision on every result. Overlay those documents on the complete remote property maps before decoding. The existing Room transaction merges revisions and replays local intents. Structural changes, unknown parents, absent history, revision gaps, unsupported versions, avatar changes and cache misses use full recovery. Transport failures must not prune clean sheets.

On disposable accounts, compare a warm incremental pull with a fresh full pull after changing life, a packed ability and two inventory items. Compare values, all properties, revisions and tombstones. Repeat with an outstanding local edit, a missing anchor, a new item, a deleted item, a restart and two receipts within one millisecond. Check account switching and denied reads. Capture SDO_SYNC head, history, incremental and snapshot counts. Verbose estimatedBytes counts approximate document content, excluding framing. These are client diagnostics, not provider billing. Device measurements are pending.

## Phase 12 release rehearsal

Run [Compare pending sheet operations](../../../.github/workflows/queue-comparison.yml) to compare the phase 1 planner at f60cc65 with the candidate. A disposable checkout supplies the test dependency and adapts the earlier function signature. Both versions receive the same five pending fields and a second batch. The fixture asserts ordered target equality and counts distinct operation IDs after applying planned updates and deletions.

| Synthetic input before any upload | Phase 1 operations | Candidate operations |
|---|---:|---:|
| Five sheet fields then two independent sheet fields | 2 | 1 |
| Five sheet fields then one inventory subfield | 2 | 2 |

[Comparison run](https://github.com/KindermanBarros/SDO-Companion/actions/runs/51458122581). These are planner counts. They exclude transactions, acknowledgments, retries, reads, writes, payload sizes and billing. No phase 1 device trace is available. Capture both versions under the same conditions before making a cost claim.

[Local Android release rehearsal](../../../.github/workflows/simplification-readiness.yml) uses fresh isolated emulators and dev variants with the same disposable debug key. Each emulator runs independently. Inspect the XML and screenshots for each stage and the crash buffer. The database fixture is a pending row belonging to an inactive synthetic account. Raw SQLite restoration in a stopped debug process checks file compatibility only. It does not validate a supported user backup flow, production signing, store downgrade or an authenticated outbox drain.

Before release, use isolated authenticated accounts to exercise the phase 8 and 9 scenarios above, including access revocation and recovery. Compare final values and tombstones on both devices and after a fresh pull. Verify migration of packed legacy fields and restore a backup on a separate installation. Keep the prior build and a verified backup available. Stop rollout on missing data, repeated charges, cross-account disclosure or an unrecoverable pending edit.
