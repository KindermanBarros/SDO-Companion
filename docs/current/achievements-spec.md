# Nulvara achievements and Session resource repair

Owner authorization: direct request, clarified per-sheet ownership, self/GM awards and manual name/description/icon; implementation authorized by “Faça isso”. Delivery is independent of deity PR #164.

## Requirements and acceptance
- FR-001 / AC-001: Add an Achievements destination reachable from app navigation; select an accessible sheet, browse/search 100 spoiler-free entries, 20 per rarity, preserving all 50 owner entries.
- FR-002 / AC-002: The sheet owner or its campaign GM/admin can award an achievement once; another account cannot mutate that sheet. Awards persist locally and through Spark sync.
- FR-003 / AC-003: An earned icon can be selected as the sheet-card adornment or removed. Locked icons cannot be equipped.
- FR-004 / AC-004: Manual creation requires name, description and icon; choose a bundled icon or import a local SVG. Creation adds a custom achievement, which can then be awarded. Custom rarity defaults to Common; no additional mandatory field.
- FR-005 / AC-005: Reject oversized/unsafe/unsupported SVGs with visible feedback and preserve the draft. Imported icons use a monochrome path-only SVG subset; no scripts, network references, entities, transforms or embedded images.
- FR-006 / AC-006: Existing sheets default to no achievements. Invalid payloads fail safely; one sheet never inherits another sheet’s awards.
- FR-007 / AC-007: Players can adjust their Session resources even when the stored ceiling is zero or stale; persist the actual computed ceiling with revision protection, retain bounds and insufficient-resource rejection.

## UI and persistence
Reuse existing Sdo controls, cards, theme roles and responsive wrapping in both modes. States: no sheet (selector/empty guidance), catalog/search with locked/earned labels, manual draft, importing/error, read-only archive/offline context. Back returns through AppSurface. One featured icon per card. Award is explicit, not inferred from narrative play.
Typed domain state maps to a versioned optional JSON field in Room and Spark. Catalog and imported icons are bundled path data rendered without WebView or external requests. SVG attribution is retained in catalog and shown in the app.

## Rule applicability
| Rule | Decision | Evidence |
|---|---|---|
| ARCH | Required | Domain model, data mapping, presentation callbacks |
| IMPL | Required | Reachable navigation and persisted actions |
| TEST | Required | Domain, sync, input and Rules regressions; build/runtime |
| SUI | Required | Existing Sdo controls and semantic labels |
| L10N | Required | Portuguese resources/catalog copy |
| NAV | Required | AppSurface route and Back |
| API | Required | Optional payload + explicit Room migration |
| OBS | Required | Existing mutation/error feedback; import errors |
| ANL | Not applicable — analytics: none | No tracking changes |
| SEC | Required | SVG bounded parsing; existing sheet ACL, Rules tests |

## Validation
Select domain tests, Dev/Prod JVM sync/codec tests, Dev build, Prod lint, Firestore Rules tests and harness gate. Capture device navigation/import/card state if a usable device exists; record unavailable runtime honestly. No production deployment is implicit.
