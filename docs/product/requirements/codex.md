# RPG Codex & Rules

**Capability ID**: `codex` — see [Backlog](../product.md#product-backlog) and [Memory](../../MEMORY.md).

## Delivered & Active Scope

- **Compendium**: spoiler-free built-in catalogs (`BuiltInCatalog`, `catalogs/*.json`), campaign-scoped library entries (`CampaignLibraryEntry`), and GM session additions.
- **Player's Handbook Rules (`BACKLOG-022`, `BACKLOG-026`, closed by owner)**: `app/src/main/assets/player_handbook_rules.json` (1,902 atomic rules across 192 topics parsed by `GameRulesGuide.kt`, including 8 topics in the `Deidades & Divino` category and `#DEIDADES` keyword) with search, theme chips, and `#KEYWORD` filters in `LibraryScreen.kt`.
- **Deities (BACKLOG-025)**. The Compendium bundles public lore for 16 deities. Library and Historian detail views load GM lore only for a verified administrator or the owner of the relevant campaign.

- **Divine rules (BACKLOG-026)**. Canonical rules define a shared Presence capacity for living Anchors and Avatars, suppression and recovery of current Pillars, milestone growth and permanent losses, and prepared vulnerability requirements for sealing and divine death. Structured GM records expose acts, Pillars, gifts, passives, hooks, and mysteries under the existing spoiler policy.

## Reference automation inventory

| Input and route | Classification and disposition |
|---|---|
| Search, category, favorites and reference text | A show matching entries and descriptions. E keep narrative conditions, prerequisites and scene outcomes as reference. Reading alone must not create a sheet intent. |
| [StructuredPowers L55](https://github.com/KindermanBarros/SDO-Companion/blob/f60cc65e7ac34827b22863227e2549b09d42ac6f/core/domain/src/main/kotlin/com/kinderman/sdo/domain/catalog/StructuredPowers.kt#L55) and [ItemCreationRules L529](https://github.com/KindermanBarros/SDO-Companion/blob/f60cc65e7ac34827b22863227e2549b09d42ac6f/core/domain/src/main/kotlin/com/kinderman/sdo/domain/catalog/ItemCreationRules.kt#L529) · add catalog entry | C import a selected template through its editor. B maintain catalog ID, source and linked properties. D recommended requirements. F validate supported kind before conversion. |
| [StructuredRules L1105](https://github.com/KindermanBarros/SDO-Companion/blob/f60cc65e7ac34827b22863227e2549b09d42ac6f/core/domain/src/main/kotlin/com/kinderman/sdo/domain/model/StructuredRules.kt#L1105) · structured ability, execution, range, duration, source, costs and effects | F retain valid references, consistent discriminators, meaningful numeric structure and supported effect types. D move recommended cost choices and gameplay restrictions to editor guidance. Preserve unknown legacy text for review. |
| [StructuredRules L1277](https://github.com/KindermanBarros/SDO-Companion/blob/f60cc65e7ac34827b22863227e2549b09d42ac6f/core/domain/src/main/kotlin/com/kinderman/sdo/domain/model/StructuredRules.kt#L1277) · publication and catalog revisions | F retain revision and reference integrity. B refresh only linked contributions. Do not grant an unrelated ability or overwrite custom edits during catalog refresh. |
| [DeityAccessPolicy L18](https://github.com/KindermanBarros/SDO-Companion/blob/f60cc65e7ac34827b22863227e2549b09d42ac6f/core/domain/src/main/kotlin/com/kinderman/sdo/domain/policy/DeityAccessPolicy.kt#L18) → [SecuredDeityRepository L171](https://github.com/KindermanBarros/SDO-Companion/blob/f60cc65e7ac34827b22863227e2549b09d42ac6f/core/data/src/main/kotlin/com/kinderman/sdo/data/repository/SecuredDeityRepository.kt#L171) | F separate public deity text from GM payload. Only an admin or the relevant non-deleted campaign owner may read restricted content. In mixed memberships use explicit campaign context. Clear unauthorized caches on logout or context change. No implicit access from a role label or sheet edit grant. |
| [AppOperationsCoordinator L100](https://github.com/KindermanBarros/SDO-Companion/blob/f60cc65e7ac34827b22863227e2549b09d42ac6f/app/src/main/java/com/kinderman/sdo/presentation/AppOperationsCoordinator.kt#L100) → [Achievement L12](https://github.com/KindermanBarros/SDO-Companion/blob/f60cc65e7ac34827b22863227e2549b09d42ac6f/core/domain/src/main/kotlin/com/kinderman/sdo/domain/model/Achievement.kt#L12) · custom icon | C choose a document. F limit SVG structure and path data and retain the constrained icon representation. Keep campaign permissions independent from icon selection. |

See the [sheet inventory](character-sheets.md#sheet-automation-inventory) for acquisition and the [campaign inventory](campaigns.md#collaboration-and-access) for sharing.
