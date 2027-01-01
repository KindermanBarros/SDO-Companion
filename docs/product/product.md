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

| ID | Item | Requirements | Status |
|---|---|---|---|
| Owner UI refactor (2026-12-31) | SDO Design v2 UI system refactor: consistent tokens/guides, Cybergrunge graduation out of Experimental, phone readability/flow fixes & native Tablet multi-pane layouts | [Design system](../design/design_system.md), [Memory](../MEMORY.md) | InDevReview |
| Owner production incident (2026-12-20) | Protect player sheet downloads on empty devices | [Synchronization](requirements/synchronization.md), [Memory](../MEMORY.md) | InDevReview, shipped in v0.63.1 after production repair and JVM replay of all 9 active sheets |
| Owner equipment & body unification (2026-12-18) | Unify Inventory and Body equipment engine, differentiate left/right/2H hands and back-slung shields, add `(i)` guides, and decompose modal into unified custom item creator/editor | [Character sheets](requirements/character-sheets.md), [Memory](../MEMORY.md) | InDevReview |
| Owner knowledge reward follow-up (2026-12-18) | Match milestone rewards to the governing attribute and require an attribute before increasing knowledge levels | [Character sheets](requirements/character-sheets.md), [Memory](../MEMORY.md) | InDevReview |
| Owner Aptitudes bug report (2026-12-18) | Correct divine attribute ceilings, milestone reward crashes and compact phone layouts using shared info controls | [Character sheets](requirements/character-sheets.md), [Memory](../MEMORY.md) | InDevReview; build/static checks passed, runtime acceptance pending |
| Owner Aptitudes review (2026-12-18) | Refactor Aptitudes editors and shared creation behaviors around focused responsibilities and reusable rules | [Character sheets](requirements/character-sheets.md), [Memory](../MEMORY.md) | InDevReview |
| Owner ability-edit patch (2026-12-18) | Centralize canonical ability edits and skip Session favorite autosaves when the ability is absent | [Character sheets](requirements/character-sheets.md), [Memory](../MEMORY.md) | InDevReview |
| Owner urgent bug request (2026-12-13) | Fix long personal note lists, add sheet redo, and repair player inventory and GM/player synchronization | [Character sheets](requirements/character-sheets.md), [Synchronization](requirements/synchronization.md), [Memory](../MEMORY.md) | Done in #169 |
| Owner architecture request (2026-12-14) | Integrate the sheet hotfix into #164, isolate sheet editing/local persistence, fix deity card layout/wizard UX, top bar/navigator wrapping, and remodel deity Acts & Links (Session Mode + Companion/NPC + Power/Spell grants) | [Synchronization](requirements/synchronization.md), [Character sheets](requirements/character-sheets.md), [Memory](../MEMORY.md) | Consolidated in PR #164 (`InDevReview`). Remote discovery and lifecycle ToDo. |
| BACKLOG-029 | 13-module NiA architecture migration, PR CI static analysis gates (Detekt + Compose rules + Konsist), and zero-baseline Detekt & zero-warning Android Lint burn-down | [ARCHITECTURE](../engineering/ARCHITECTURE.md), [Memory](../MEMORY.md) | Done |
| BACKLOG-027 | Nulvara Achievements tab: 100 spoiler-free achievements, unlockable sheet-card adornments and phone SVG selection; award and removal per sheet, manual name/description/icon | [Character sheets](requirements/character-sheets.md), [Memory](../MEMORY.md) | InDevReview |
| BACKLOG-028 | Repair player Session value edits with stale/zero persisted resource ceilings | [Synchronization](requirements/synchronization.md), [Memory](../MEMORY.md) | InDevReview |
| Owner bug request (2026-11-28) | Fix player crash when expanding body regions | [Memory](../MEMORY.md) | InDevReview; PR #165 merged, Android checks passed; signed release requested |
| BACKLOG-005 | Real-time shared battle grid in Session Mode | [Campaigns — CAMPAIGN-PLAN-004](requirements/campaigns.md#planned-changes) | ToDo |
| BACKLOG-022 | Curate & verify `player_handbook_rules.json` in Biblioteca against canonical SDO rulebook | [Codex](requirements/codex.md) | InDevReview (1,853 atomic rules integrated) |
| BACKLOG-023 | Commit-on-blur debouncing, pending intent coalescing & transitive conflict resolution audit/fixes | [Synchronization](requirements/synchronization.md) | InDevReview |
| BACKLOG-024 | Fix admin field-update `PERMISSION_DENIED` (`ACCESS_DENIED`) regressions, condition `cond_`/`lcond_` split & admin Rules ACLs | [Synchronization](requirements/synchronization.md) | InDevReview |
| BACKLOG-025 | Deity system (16 vault sheets, spoiler ACLs, Pillars/Domain Acts/Marks/Ascension/Corruption), collapsible Pillar explanations, Domain Act execution in Session Mode, compact Library/Inventory filters & multi-select/category item fixes | [Codex](requirements/codex.md), [Character sheets](requirements/character-sheets.md), [Synchronization](requirements/synchronization.md) | InDevReview |
| BACKLOG-026 | Resolve deity review findings and define Presence capacity, deity weakening, recovery, growth, defeat, and divine death mechanics | [Codex](requirements/codex.md), [Character sheets](requirements/character-sheets.md) | InDevReview |
| BACKLOG-001..004, 006..010, 012..021 | Journal, Session/GM quick actions, avatars, Spark v2 sync, UI & spoiler-free lore upgrades | [Memory](../MEMORY.md) | Done (BACKLOG-011 superseded by BACKLOG-013) |

## Workflow Rules

- Select authorized work from this backlog, preserve unrelated priorities, and reconcile status (`ToDo` / `InProgress` / `InDevReview` / `Done`) at handoff.
- Only explicit owner approval transitions an item to `Done`.
