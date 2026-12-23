# VALIDATION - SDO Companion
Select the smallest sufficient checks once before execution. The [CI catalog](../../.agents/gates/ci-checks.md) owns commands; it is not a requirement to run every command for every task.

## Selection
| Changed boundary | Relevant evidence |
|---|---|
| Documentation only | Links, anchors, line limits and scoped diff; no Android build/device suite |
| Harness/gate/hook | Structural gate plus regression fixtures for the changed validator |
| Small UI/copy/layout | Build and focused review/capture; reuse existing reference states |
| Behavioral defect | One relevant RED/GREEN regression, then related checks |
| Data/domain/API/security | Relevant unit/integration/security checks and triggered lint/coverage |
| Navigation/lifecycle/IME/platform | Actual changed runtime boundary; JVM/component tests cannot substitute |

An explicit owner instruction to use CI/build-only and manually verify runtime takes precedence for that task. Record the limitation; it does not grant merge/release acceptance.

## Simplification regression suite

The Android verification workflow runs the JVM suite and archives XML results even on test failure. The Firestore job uses Node 24, Java 21 and the local emulator only. Run the same install and emulator commands from the workflow in a clean checkout. The test refuses endpoints other than loopback and clears its dedicated demo project. Never supply production credentials.

Domain cases exercise optimistic replay, pending status, conflicts, dependent edits, receipts, equipment, resource ceilings, divine links, local authorization and inverse patches. Room opens a synthetic v37 export through the real migration to v38, then reopens it. Rules checks use privileged fixture replacement only to simulate changes in access. They verify subsequent read access, not the transfer operation itself.

Remaining device and integration checks include older packed records and tombstones, network interruption during recovery, authenticated transfer and lock writes, rotation and navigation, reconnect on two devices, rollback and measured cost against baseline. See the [verification matrix](../product/simplification.md#verification-matrix-for-phases-11-and-12).

## Commands
Windows from the repository root; POSIX uses ./gradlew.
| Check | Command |
|---|---|
| JVM | .\gradlew.bat :core:domain:test :core:data:testDebugUnitTest |
| Android | .\gradlew.bat :app:connectedDebugAndroidTest |
| Lint | .\gradlew.bat :app:lintDebug |
| Ktlint | .\gradlew.bat :app:ktlintCheck |
| Detekt | .\gradlew.bat :app:detekt |
| Coverage | .\gradlew.bat :app:koverXmlReportDebug |
| Build | .\gradlew.bat :app:assembleDebug |

Harness: powershell.exe -NoProfile -ExecutionPolicy RemoteSigned -File .agents/gates/validate-harness.ps1.
Run .agents/gates/tests/validate-harness-tests.ps1 when structural policy changes, and scratch-cleanup-tests.ps1 when cleanup enforcement changes. The structural gate enforces one docs root, canonical design paths and thin role adapters. Tests create fixtures only in .scratch and clean them in finally.

## Stop repeated work
- One verification plan, one result summary. A stage handoff does not invalidate a successful check.
- Reuse evidence only for unchanged source/config/command/runtime; identify the commit or receipt.
- Rerun the affected check after a relevant change/failure; broaden only for a concrete unresolved risk.
- Inspect concise failures/report excerpts, not entire logs. Raw logs/downloads/PR drafts stay in .scratch and are removed before commit.
- Record failed, skipped or unavailable checks honestly. Stop at an external blocker; do not repeat the same failed prerequisite.
- Use existing JUnit/AndroidX patterns and focused selectors; add no test dependency without approval.
- Coverage thresholds remain 80% overall and 90% for new ViewModels/use cases when applicable; report generation alone is not acceptance.
- UI screenshots and approved references are different artifacts. Missing runtime/pixel evidence is not PASS.
- Before commit remove .scratch entirely and run the pre-commit hook plus scoped git diff --check.
