# Product simplification · Target behavior

[Roadmap](../simplification.md) · [Current character sheets](character-sheets.md) · [Campaigns](campaigns.md) · [Codex](codex.md)

Focus on a digital sheet, resource and equipment management, a searchable reference and a shared campaign workspace. Retain the existing visual identity, Android stack, offline access, journal, sharing, undo and redo. Defer unrelated new features.

## Classify each behavior separately

| Class | Question | Implementation |
|---|---|---|
| A · Calculation | Can inputs determine the result? | Derive totals locally, show contributions |
| B · Managed change | Does an explicit edit imply a deterministic dependency? | Maintain it automatically with the edit |
| C · Assisted action | Does the user choose when to apply it? | Offer an explicit, reversible action |
| D · Advice | Is this a recommended gameplay limit? | Explain the difference inline and allow override |
| E · Table decision | Does the outcome depend on a scene or interpretation? | Record the chosen outcome manually |
| F · Integrity | Would this violate authorization or corrupt storage? | Enforce in the relevant data boundary |

An operation can contain several classes. Separate its effects before deciding what to delete. Avoid repetitive confirmations. For each gameplay block, identify the actual risk and allow safe exceptions.

| Area | Automatic A/B | Explicit C | Advice D or table E |
|---|---|---|---|
| Attributes and progression | Modifiers, totals, point balance, skill bonuses | Edit base, level up, apply exception | Overspending and unusual builds |
| Body and equipment | Occupied slots, regional protection, active bonuses | Wear, wield, store, replace or damage | Gameplay prerequisites and injury outcome |
| Inventory | Weight, carried load, remaining quantity after consumption | Acquire, consume, transfer | Overload, acquisition eligibility |
| Resources | Maximum, capacity, recovery amount | Damage, healing, rest, reset charges | Overflow, depletion, defeat |
| Abilities | Cost preview and deterministic active modifiers | Roll, spend, apply or dismiss effect independently | Success and exceptional prerequisites |
| Conditions | Add/remove contributions with active state | Apply, remove, record duration | Expiry by scene and narrative consequences |
| Divine | Pillar contributions, load, excess, active benefits | Adjust, pay, activate or disconnect | Weakening, link loss, vessel viability, fate |
| Compendium | Resolve structured bonuses and cost data | Add reference to sheet | Narrative rules stay readable guidance |

## Equipment and dependent values

Reuse [EquipmentOperations](../../../core/domain/src/main/kotlin/com/kinderman/sdo/domain/model/EquipmentOperations.kt) for Inventory, Body and quick controls. Review wearItem, wieldItem, wearShieldOnBack, moveToStorage, setRegionWornEquipment, damageItem and reconcile together.

1. Resolve the item by stable ID and the selected region, left/right hand, two-handed grip or back slot. Keep references consistent. Surface ambiguous replacement choices.
2. Apply the loadout change and remove displaced contributions exactly once. Recalculate protection, attack, weight, modifiers and maxima through shared functions.
3. Keep base, active contributions and manual adjustments distinct. Base 10, gear +2, passive +1, condition −2 and manual +3 yield 14. Unequipping yields 12. Undo restores 14.
4. Preserve current resources when a maximum changes. Flag overflow, track temporary grants separately and retain manual adjustments after reloading. Review stored ceilings before changing the wire format.
5. Group the explicit edit as one history action. Recompute derived values during undo. Preserve later collaborator changes and surface an incompatible reversal.

## Divine operations

Keep tactical sheets for mortals, heralds, avatars and demigods, and divine sheets for lesser and greater deities. Retain Aspecto, Domínio, Santuário, Presença, powers, links, passives and existing resource ranges. Display current, maximum, modifiers, capacity used and excess. Keep legacy scene data readable.

| [DivinePowerOperations](../../../core/domain/src/main/kotlin/com/kinderman/sdo/domain/model/DivinePowerOperations.kt) | Target |
|---|---|
| settleDivineLinks | Calculate load and recommended cost without mutation. Offer payment separately. Remove reverse-order deactivation and implicit scene charges. |
| castDivineDomainAct | Preview cost and offer an independent deduction. Leave success to the table. |
| withDivineLink and withRemovedDivineLink | Manage links explicitly. Apply benefits only for the selected active state. |
| suppressDivinePillar, restoreDivinePillar, changePermanentDivinePillar | Edit directly and recalculate. Warn on recommended limits. |
| withVesselActive | Present eligibility guidance. Keep activation and deactivation explicit. |
| Passive editors | Preserve editing, valid identities and deterministic contributions. |
| withDivineFate and eraseLesserDeity | Record a manual outcome. Never cascade a destructive mutation to another character. |

Example: capacity falls from 10 to 8 with 10 occupied. Show excess 2. Keep all links and Destino unchanged. If a payment is requested, record it once. Reopening or switching screens must not repeat it.

## Shared navigation and authorization

| Destination | Actions |
|---|---|
| Fichas | Owned and shared sheets, creation, editing, compact Session controls, favorites, resource actions |
| Campanhas | Members, invites, shared sheets, journal, party overview and authorized Historian controls |
| Compêndio | Search, filter, deity category, public lore, authorized private lore and sheet integration |
| Configurações | Account, appearance, preferences, synchronization and recovery |

- Replace role-specific entry points with canView, canEdit, canManageSharing and canDelete. Reuse existing screens and routes. Preserve deep links and selection when changing campaigns.
- Map [CharacterAccessPolicy](../../../core/domain/src/main/kotlin/com/kinderman/sdo/domain/policy/CharacterAccessPolicy.kt) to actual grants. Keep server-enforced locks, membership, transfer and administration separate. A historian's edit permission alone cannot grant deletion.
- Review canChangeAscension, validateAscensionChangeLocked and canWriteAscension together. Allow ordinary gameplay edits only when client and security rules agree. Retain protected fields until the change is compatible.
- Restrict GM-only lore to verified GM/Admin access. Show both sections to authorized readers. Ordinary users receive only public text, including search, preview, offline cache and exports. Clear restricted projections on logout or revocation.
- Validate IDs, references, numeric formats, safe bounds, schemas and ownership. Keep structural failures distinct from advisory gameplay limits.

## Automation inventory

The linked tables separate observed behavior at f60cc65 from the intended A–F policy. Each operation can have more than one classification. A helper with no direct caller is a cleanup candidate, not evidence of a user-visible flow.

| Phase | Read before implementation | First decision to preserve |
|---|---|---|
| 3 | [Divine controls](divine-automation.md#controls-and-operations) | Break implicit settlement on link and pillar edits. Keep current PD, unrelated links and manual vessel recovery. |
| 4 | [Sheet editors](character-sheets.md#sheet-automation-inventory) and [Session actions](campaigns.md#session-automation-inventory) | Separate optional spending, effects and narrative outcomes. Do not silently refill a returning character or destroy a body region. |
| 5 | [Values and equipment](character-sheets.md#values-inventory-and-body) | Retain placement, source-linked bonuses and calculated maxima. Remove incidental resource truncation. |
| 6 | [Collaboration](campaigns.md#collaboration-and-access) and [Compendium](codex.md#reference-automation-inventory) | Keep server authorization and campaign-scoped spoiler access when unifying controls. |
| 7–10 | [Write routes](synchronization.md#automation-write-routes) and [cross-layer constraints](synchronization.md#constraints-that-cross-layers) | Verify every intended effect is represented in the chosen operation and can be replayed once. |

For each change inspect the editor and shortcut, pure operation, projection after restart, wire targets and rule checks. Preserve prior data until migration is proven. During phases 3–10 use manual evidence. Reserve automated regression cases for phase 11.
