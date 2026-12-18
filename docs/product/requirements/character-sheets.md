# Character Sheets

**Capability ID**: `character-sheets` — see [Backlog](../product.md#product-backlog) and [Memory](../../MEMORY.md).

## Delivered Scope

- **Aptitude values**. Attribute selectors display permanent values including the racial bonus, and store only the allocated base. Avatars have a permanent attribute ceiling of 5; all other categories, including mortals, have a ceiling of 10 (owner decision, 2026-12-18). Creation retains its 10-point base budget. Equipment and temporary effects contribute separately to calculated totals. Special knowledge levels respect their permanent governing attribute and the level-5 ceiling before requesting milestone rewards.
- **Knowledge rewards**. Level-3/5 selection state is scoped to each pending milestone. Validation failures stay in the dialog, preserving the pending choice. Catalog and specialization dialogs adapt to usable window height and keyboard insets, with scrolling content, reflowing actions, whole-word text, and the shared information control for explanations. Runtime acceptance remains pending in [Memory](../../MEMORY.md).
- **Governing attribute**. Manual knowledge requires an explicit attribute selection before increasing its level. The editor and domain progression enforce the permanent attribute limit. Milestone rewards match that attribute directly or through the reward's source knowledge, including for custom knowledge names; entries without an identifiable attribute are excluded. Reward kinds remain determined by the knowledge category. Legacy category lookup uses the sheet's knowledge collection.
- **Sheet editing**. Personal notes scroll as individual cards. Adding a note opens its editor. Undo and redo apply up to five local edits while incorporating other changes received during synchronization.
- **Owner access**. On an editable sheet, players can configure their own divine passives, adjust gameplay resources and links, and complete an unlocked ascension. Promotion authorization, cancellation, rollback, and adjudication of divine suppression, milestones, or fate are restricted to authorized campaign owners and verified administrators.
- **Creation & Management**: guided `CharacterCreationWizard` (Heritage Points budget, race/path presets, attributes/skills) and 16-section `CharacterSheetScreen` (`Identity`, `Attributes`, `Resources`, `Protections`, `Body/Organs`, `Inventory`, `Powers`, `Mystic`, `Conditions`, `Transport`, `Familiars`, `Notes`, `Narrative`).
- **Unified Inventory Modal (`InventoryItemModal`)**: separate catalog and custom-item entry points shared by Creation and Sheet, with catalog multi-select and saved custom drafts.
- **Profile Avatars (`SHEET-PLAN-001`)**: preset portraits plus local photo picker with 1:1 `AvatarCropDialog` for non-square images and optional `<= 64 KiB` / `<= 256px` `media/avatar` cloud thumbnail.
- **Canonical Persistence**: Room `v37` (`CharacterRecord`) + `LegacyFirestoreNormalizer` + `CharacterMigrationManager` preserving unrecognized fields (`unrecognizedFieldsJson`).

- **Divine profile, guided ascension wizard, structured passives & Receptáculo (`BACKLOG-025`, `BACKLOG-026`)**:
  - **Tactical tiers (`Mortal`, `Avatar`, `Semideus`)**: keep the standard tactical sheet with an embedded `Ascensão Divina` card in `PROFILE` (hidden from players while `Mortal`). GMs can unlock `LESSER_GOD` (`8` Pillars) or `GREATER_GOD` (`+4` Pillars) directly from the **GM Dashboard**, making `DivineAscensionWizard` the first screen shown when the player opens the sheet.
  - **Conceptual Deities (`Deus Menor`, `Deus Maior`)**: distinct **magenta + gold** card on the Dashboard; sheet opens in **Deity Mode** (`01 ESSÊNCIA DIVINA` with Pillar/PD/Corruption/Presence bars + 3-layer action rules + Receptáculo tab visibility toggle → `02 ATOS E VÍNCULOS` with Domain Acts, Links, Pillar suppression/fate, and physical Receptáculo activation/deactivation → `03 PASSIVAS DIVINAS` with structured passives, 24 Nobilis-inspired presets, and manual editing). Physical **Receptáculo** tabs (`RECEPTÁCULO // ...`) appear only while the physical body is alive (`PV > 0`, `ACTIVE`) and enabled; `ANOTAÇÕES` and `HISTÓRIA` always remain available as entity tabs.
  - **Quick Panels**: Session Mode and GM Dashboard surface Deity PD, Pillars, Corruption, Presence capacity, Tabu state, Receptáculo status, and guard physical Damage/Heal actions when the Receptáculo is inactive.
  - **Deity controls**: Authorized sheet editors execute Domain Acts in Session Mode. The sheet lists and configures acts. Destiny and Corruption can be edited in Divine Essence with the Receptáculo inactive. Tabu can be consulted, with adjudication at the table. Each wizard Pillar starts with its explanation collapsed and its point controls visible.

## Achievements (`BACKLOG-027`)

- The Achievements tab selects an accessible sheet, searches the 100-entry spoiler-free Nulvara catalog and filters five rarities (20 entries each).
- The sheet owner, its active campaign GM or a verified admin may award and remove achievements, subject to the sheet's edit permissions. Removal revokes the award and clears its adornment if equipped. Removing a custom achievement also deletes its definition from the sheet.
- Earned icons can adorn the dashboard sheet card; one icon can be selected or removed. Custom achievements require name, description and a bundled or imported icon; their default rarity is Common.
- Local SVG import uses the Android document picker, requires a viewBox and monochrome paths, and rejects files larger than 32 KiB, entities, scripts, external references, transforms and unsupported shapes. Theme rendering uses local vector paths, without a WebView or network access.
- Achievement state is an optional `achievementsPayload` JSON field in Room and Spark, protected by existing revisions and sheet ACLs. Icons credit Lorc / Game-icons.net under CC BY 3.0; per-icon provenance is bundled.
- Contract and acceptance: [specification](../../current/achievements-spec.md). Runtime evidence and limitations belong to [Memory](../../MEMORY.md).

## Planned changes

BACKLOG-026 adds current divine strength, Presence capacity and links, vulnerability suppression and recovery, and permanent growth/loss controls. Confirmed deity and inventory review fixes are included in the same delivery.
