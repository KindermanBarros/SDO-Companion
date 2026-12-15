# Character Sheets

**Capability ID**: `character-sheets` — see [Backlog](../product.md#product-backlog) and [Memory](../../MEMORY.md).

## Delivered Scope

- **Sheet editing**. Personal notes scroll as individual cards. Adding a note opens its editor. Undo and redo apply up to five local edits while incorporating other changes received during synchronization.

- **Creation & Management**: guided `CharacterCreationWizard` (Heritage Points budget, race/path presets, attributes/skills) and 16-section `CharacterSheetScreen` (`Identity`, `Attributes`, `Resources`, `Protections`, `Body/Organs`, `Inventory`, `Powers`, `Mystic`, `Conditions`, `Transport`, `Familiars`, `Notes`, `Narrative`).
- **Unified Inventory Modal (`InventoryItemModal`)**: full-screen catalog, custom builder, enhancements, and Ash tabs shared between Creation and Sheet.
- **Profile Avatars (`SHEET-PLAN-001`)**: preset portraits plus local photo picker with 1:1 `AvatarCropDialog` for non-square images and optional `<= 64 KiB` / `<= 256px` `media/avatar` cloud thumbnail.
- **Canonical Persistence**: Room `v36` (`CharacterRecord`) + `LegacyFirestoreNormalizer` + `CharacterMigrationManager` preserving unrecognized fields (`unrecognizedFieldsJson`).

## Achievements (`BACKLOG-027`)

- The Achievements tab selects an accessible sheet, searches the 100-entry spoiler-free Nulvara catalog and filters five rarities (20 entries each).
- The sheet owner, its active campaign GM or a verified admin may award achievements. Another player cannot change that sheet. Awards are explicit, idempotent and belong to the sheet.
- Earned icons can adorn the dashboard sheet card; one icon can be selected or removed. Custom achievements require name, description and a bundled or imported icon; their default rarity is Common.
- Local SVG import uses the Android document picker, requires a viewBox and monochrome paths, and rejects files larger than 32 KiB, entities, scripts, external references, transforms and unsupported shapes. Theme rendering uses local vector paths, without a WebView or network access.
- Achievement state is an optional `achievementsPayload` JSON field in Room and Spark, protected by existing revisions and sheet ACLs. Icons credit Lorc / Game-icons.net under CC BY 3.0; per-icon provenance is bundled.
- Contract and acceptance: [specification](../../current/achievements-spec.md). Runtime evidence and limitations belong to [Memory](../../MEMORY.md).

## Planned changes

No open character-sheet-only backlog items remain (`SHEET-PLAN-001` delivered).
