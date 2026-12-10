# Character Sheets

**Capability ID**: `character-sheets` — see [Backlog](../product.md#product-backlog) and [Memory](../../MEMORY.md).

## Delivered Scope

- **Creation & Management**: guided `CharacterCreationWizard` (Heritage Points budget, race/path presets, attributes/skills) and 16-section `CharacterSheetScreen` (`Identity`, `Attributes`, `Resources`, `Protections`, `Body/Organs`, `Inventory`, `Powers`, `Mystic`, `Conditions`, `Transport`, `Familiars`, `Notes`, `Narrative`).
- **Unified Inventory Modal (`InventoryItemModal`)**: separate catalog and custom-item entry points shared by Creation and Sheet, with catalog multi-select and saved custom drafts.
- **Profile Avatars (`SHEET-PLAN-001`)**: preset portraits plus local photo picker with 1:1 `AvatarCropDialog` for non-square images and optional `<= 64 KiB` / `<= 256px` `media/avatar` cloud thumbnail.
- **Canonical Persistence**: Room `v37` (`CharacterRecord`) + `LegacyFirestoreNormalizer` + `CharacterMigrationManager` preserving unrecognized fields (`unrecognizedFieldsJson`).

- **Divine profile, guided ascension wizard, structured passives & Receptáculo (`BACKLOG-025`, `BACKLOG-026`)**:
  - **Tactical tiers (`Mortal`, `Avatar`, `Semideus`)**: keep the standard tactical sheet with an embedded `Ascensão Divina` card in `PROFILE` (hidden from players while `Mortal`). GMs can unlock `LESSER_GOD` (`8` Pillars) or `GREATER_GOD` (`+4` Pillars) directly from the **GM Dashboard**, making `DivineAscensionWizard` the first screen shown when the player opens the sheet.
  - **Conceptual Deities (`Deus Menor`, `Deus Maior`)**: distinct **magenta + gold** card on the Dashboard; sheet opens in **Deity Mode** (`01 ESSÊNCIA DIVINA` with Pillar/PD/Corruption/Presence bars + 3-layer action rules + Receptáculo tab visibility toggle → `02 ATOS E VÍNCULOS` with Domain Acts, Links, Pillar suppression/fate, and physical Receptáculo activation/deactivation → `03 PASSIVAS DIVINAS` with structured passives, 24 Nobilis-inspired presets, and manual editing). Physical **Receptáculo** tabs (`RECEPTÁCULO // ...`) appear only while the physical body is alive (`PV > 0`, `ACTIVE`) and enabled; `ANOTAÇÕES` and `HISTÓRIA` always remain available as entity tabs.
  - **Quick Panels**: Session Mode and GM Dashboard surface Deity PD, Pillars, Corruption, Presence capacity, Tabu state, Receptáculo status, and guard physical Damage/Heal actions when the Receptáculo is inactive.

## Planned changes

BACKLOG-026 adds current divine strength, Presence capacity and links, vulnerability suppression and recovery, and permanent growth/loss controls. Confirmed deity and inventory review fixes are included in the same delivery.
