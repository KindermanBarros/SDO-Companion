# SDO Companion — Product Overview

Android companion for creating and managing SDO RPG character sheets, running campaigns, and consulting the system codex. Active history and verification notes live in [Memory](../MEMORY.md).

## Capability Index

| Capability | Living requirements | Status |
|---|---|---|
| Character sheets | [Character sheets](requirements/character-sheets.md) | Active (`Room v37`, creation wizard, sheet sections 1–17) |
| Campaigns & play modes | [Campaigns](requirements/campaigns.md) | Active (campaigns, invites, journal, Session & GM modes) |
| RPG codex & rules | [Codex](requirements/codex.md) | Active (bundled catalogs + 1,893 atomic handbook rules) |
| Synchronization | [Synchronization](requirements/synchronization.md) | Active (100% Spark Firestore Protocol v2) |

## Product Backlog

[Integration roadmap](simplification.md) · [Automation](requirements/simplification-product.md) · [Sync](requirements/simplification-sync.md)

| Phase | Scope | Status |
|---|---|---|
| 0 | [Remove existing automated tests and adapt CI](simplification.md#phase-0-remove-existing-automated-tests-and-adapt-ci) | InDevReview |
| 1 | [Correct synchronization feedback and retries](simplification.md#phase-1-correct-synchronization-feedback-and-retries) | InDevReview · device baseline pending |
| 2 | [Classify all automation](simplification.md#phase-2-classify-all-automation) · [Inventory](requirements/simplification-product.md#automation-inventory) | InDevReview |
| 3 | [Simplify divine mechanics](simplification.md#phase-3-simplify-divine-mechanics) | InDevReview · device checks pending |
| 4 | [Remove excessive gameplay restrictions](simplification.md#phase-4-remove-excessive-gameplay-restrictions) | InDevReview · device checks pending |
| 5 | [Unify calculations and managed values](simplification.md#phase-5-unify-calculations-and-managed-values) | InDevReview · device checks pending |
| 6 | [Unify navigation and capabilities](simplification.md#phase-6-unify-navigation-and-capabilities) | InDevReview · device and isolated access checks pending |
| 7 | [Consolidate synchronization ownership](simplification.md#phase-7-consolidate-synchronization-ownership) | InDevReview · device checks pending |
| 8 | [Optimize field batches](simplification.md#phase-8-optimize-field-batches) | InDevReview · device metrics pending |
| 9 | [Fetch remote changes incrementally](simplification.md#phase-9-fetch-remote-changes-incrementally) | InDevReview · device comparison pending |
| 10 | [Remove obsolete paths and reconcile documentation](simplification.md#phase-10-remove-obsolete-paths-and-reconcile-documentation) | InDevReview · manual checks pending |
| 11 | [Build the new automated suite](simplification.md#phase-11-build-the-new-automated-suite) | InDevReview |
| 12 | [Validate integration and release readiness](simplification.md#phase-12-validate-integration-and-release-readiness) | InDevReview · device and cloud checks pending |

### Previous scope

Closed at owner request. Historical validation notes describe evidence at handoff. Closure does not assert runtime acceptance or delivery of deferred work.

| ID | Item | Requirements | Status |
|---|---|---|---|
| Owner production incident (2026-12-20) | Protect player sheet downloads on empty devices | [Synchronization](requirements/synchronization.md), [Memory](../MEMORY.md) | Closed by owner, shipped in v0.63.1 after production repair and JVM replay of all 9 active sheets |
| Owner equipment & body unification (2026-12-18) | Unify Inventory and Body equipment engine, differentiate left/right/2H hands and back-slung shields, add `(i)` guides, and decompose modal into unified custom item creator/editor | [Character sheets](requirements/character-sheets.md), [Memory](../MEMORY.md) | Closed by owner |
| Owner knowledge reward follow-up (2026-12-18) | Match milestone rewards to the governing attribute and require an attribute before increasing knowledge levels | [Character sheets](requirements/character-sheets.md), [Memory](../MEMORY.md) | Closed by owner |
| Owner Aptitudes bug report (2026-12-18) | Correct divine attribute ceilings, milestone reward crashes and compact phone layouts using shared info controls | [Character sheets](requirements/character-sheets.md), [Memory](../MEMORY.md) | Closed by owner; build/static checks passed, runtime acceptance pending |
| Owner Aptitudes review (2026-12-18) | Refactor Aptitudes editors and shared creation behaviors around focused responsibilities and reusable rules | [Character sheets](requirements/character-sheets.md), [Memory](../MEMORY.md) | Closed by owner |
| Owner ability-edit patch (2026-12-18) | Centralize canonical ability edits and skip Session favorite autosaves when the ability is absent | [Character sheets](requirements/character-sheets.md), [Memory](../MEMORY.md) | Closed by owner |
| Owner urgent bug request (2026-12-13) | Fix long personal note lists, add sheet redo, and repair player inventory and GM/player synchronization | [Character sheets](requirements/character-sheets.md), [Synchronization](requirements/synchronization.md), [Memory](../MEMORY.md) | Done in #169 |
| Owner architecture request (2026-12-14) | Integrate the sheet hotfix into #164, isolate sheet editing/local persistence, fix deity card layout/wizard UX, top bar/navigator wrapping, and remodel deity Acts & Links (Session Mode + Companion/NPC + Power/Spell grants) | [Synchronization](requirements/synchronization.md), [Character sheets](requirements/character-sheets.md), [Memory](../MEMORY.md) | Consolidated in PR #164 (`Closed by owner`). Remaining discovery and lifecycle work superseded by phases 7 and 9. |
| BACKLOG-029 | 13-module NiA architecture migration, PR CI static analysis gates (Detekt + Compose rules + Konsist), and zero-baseline Detekt & zero-warning Android Lint burn-down | [ARCHITECTURE](../engineering/ARCHITECTURE.md), [Memory](../MEMORY.md) | Done |
| BACKLOG-027 | Nulvara Achievements tab: 100 spoiler-free achievements, unlockable sheet-card adornments and phone SVG selection; award and removal per sheet, manual name/description/icon | [Character sheets](requirements/character-sheets.md), [Memory](../MEMORY.md) | Closed by owner |
| BACKLOG-028 | Repair player Session value edits with stale/zero persisted resource ceilings | [Synchronization](requirements/synchronization.md), [Memory](../MEMORY.md) | Closed by owner |
| Owner bug request (2026-11-28) | Fix player crash when expanding body regions | [Memory](../MEMORY.md) | Closed by owner; PR #165 merged, Android checks passed; signed release requested |
| BACKLOG-005 | Real-time shared battle grid in Session Mode | [Campaigns — CAMPAIGN-PLAN-004](requirements/campaigns.md#planned-changes) | Closed by owner, unimplemented |
| BACKLOG-022 | Curate & verify `player_handbook_rules.json` in Biblioteca against canonical SDO rulebook | [Codex](requirements/codex.md) | Closed by owner (1,853 atomic rules integrated) |
| BACKLOG-023 | Commit-on-blur debouncing, pending intent coalescing & transitive conflict resolution audit/fixes | [Synchronization](requirements/synchronization.md) | Closed by owner |
| BACKLOG-024 | Fix admin field-update `PERMISSION_DENIED` (`ACCESS_DENIED`) regressions, condition `cond_`/`lcond_` split & admin Rules ACLs | [Synchronization](requirements/synchronization.md) | Closed by owner |
| BACKLOG-025 | Deity system (16 vault sheets, spoiler ACLs, Pillars/Domain Acts/Marks/Ascension/Corruption), collapsible Pillar explanations, Domain Act execution in Session Mode, compact Library/Inventory filters & multi-select/category item fixes | [Codex](requirements/codex.md), [Character sheets](requirements/character-sheets.md), [Synchronization](requirements/synchronization.md) | Closed by owner |
| BACKLOG-026 | Resolve deity review findings and define Presence capacity, deity weakening, recovery, growth, defeat, and divine death mechanics | [Codex](requirements/codex.md), [Character sheets](requirements/character-sheets.md) | Closed by owner |
| BACKLOG-001..004, 006..010, 012..021 | Journal, Session/GM quick actions, avatars, Spark v2 sync, UI & spoiler-free lore upgrades | [Memory](../MEMORY.md) | Done (BACKLOG-011 superseded by BACKLOG-013) |

## Workflow Rules

- Select authorized work from this backlog, preserve unrelated priorities, and reconcile status (`ToDo` / `InProgress` / `InDevReview` / `Done`) at handoff.
- Only explicit owner approval transitions an item to `Done`.
