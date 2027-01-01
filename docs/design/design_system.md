# SDO Companion design system (SDO Design v2)

Canonical entry point for the Standard and Cybergrunge production identities. Both modes are first-class production visual systems sharing one adaptive layout and accessibility contract.

## Ownership and precedence

| Topic | Owner |
|---|---|
| Shared interaction, accessibility, responsive and text rules | This document |
| Standard identity, geometry, typography and motion | [Standard](standard.md) |
| Standard theme/palette and resource mapping | [Standard tokens](standard_tokens.md) |
| Cybergrunge identity, effects and mode-specific feedback | [Cybergrunge](cybergrunge.md) |
| Implemented token/component values | [UI core](../../core/designsystem/src/main/kotlin/com/kinderman/sdo/ui/SdoTheme.kt), shared and mode-specific component sources |
| Approved visual references | Stitch SDO Design v2 project and linked task contracts |

Shared rules apply to both modes; explicit mode-specific rules apply only to that mode.
An approved task contract can refine scoped states without replacing the established identity. A design change requires explicit owner authorization.
If source, approved contract and guide disagree, record the exact discrepancy and resolve it before changing visual direction. Source observation alone is not design approval.
Historical plans and screenshots are evidence, not an additional rule owner. See [Memory](../MEMORY.md) for deliveries and acceptance.

## Shared rules

- Keep complete functional text: no ellipsis, clipping, automatic hyphenation or character-level wrapping. Reflow/widen components or wrap complete words; preserve explicit user newlines. Autosize single-word Cybergrunge card headings without making them illegible.
- Preserve at least 48dp touch targets, system text scaling, semantic labels, focus/selection and non-color status indicators.
- Normal text targets 4.5:1 contrast; large text targets 3:1. Use high-contrast `#FCFCFD` foreground on magenta error/lock badges. Decoration must not hide essential data or actions.
- Avoid nested-border clutter: use at most one dominant bordered frame per logical panel (`TechPanel`), with tonal surface contrast and subdued borders inside (`SdoInsetCard`).
- Never occlude cards or status badges with floating action buttons; place primary creation actions inline in the header/action bar (`+ NOVA FICHA`, `+ CAMPANHA`).
- Use semantic theme roles and shared `Sdo*` contracts. Do not substitute generic rounded Material cards, pills or arbitrary colors for the approved identity.
- Primary, secondary, destructive and disabled states remain distinct. Theme/mode changes do not change permissions, content or RPG rules.
- Tap feedback belongs to the smallest complete action. A card and checkbox representing one selection share one toggle handler; nested actions must not trigger their parent.
- Decorative icons are not independent actions. Interactive non-text controls have accessible descriptions; empty/error/offline states preserve a clear next action without fabricated data.
- Editable fields and primary actions stay reachable above the IME; dismiss obstructing bottom navigation. Input sheets remain open above the keyboard with the platform drag handle.
- Use safe-content insets over a full-window themed background. Preserve route, entity, filter, draft and scroll state across supported configuration changes.
- Read code/resource implementation rules in [Code standards](../engineering/CODE_STANDARDS.md#ui) and [Compose rules](../../.agents/rules/compose-rules.md); do not maintain another copy here.

## Responsive & tablet layouts (`SdoResponsive`)

- **Compact (`<600dp` smartphone)**: single-column primary flow; 2-column grids reserved for short numeric tiles. Bottom navigation (`SdoNavigationBar`) on top-level tabs; hidden inside Character Sheet, Journal and Wizards. Character Sheet provides 1-tap group jumps (`NÚCLEO` / `MUNDO` / `CRÔNICA` or `DIVINO` / `RECEPTÁCULO` / `CRÔNICA`) above the page navigator.
- **Medium (`600–839dp`)**: side `SdoNavigationRail` (when height `>=480dp`), bounded single-column/grid flow.
- **Expanded (`>=840dp` tablet landscape)**: `SdoNavigationRail` plus native multi-pane workspaces via `SdoTwoPaneLayout` (`maxContentWidth = 1280dp`): Dashboard Master-Detail inspector, Character Sheet persistent left Section Index Rail, 2-Pane Session Mode (pinned Vitals/Conditions + Tactical Deck), and 2-column Historian Command Grid.

## Feedback by mode

Standard operational controls retain visible Material ripple/indication, contained within the action bounds.
Cybergrunge intentionally replaces Material ripple with bounded compression/signal displacement; accessible feedback and usable targets remain mandatory. This is a mode-specific exception, not permission to remove feedback globally.

## Design and verification

Map represented components to actual source geometry, typography and semantic roles. Inspect representative frames per affected mode across phone and tablet widths.
Select proportional checks through [Validation](../engineering/VALIDATION.md). Responsive layouts do not establish physical tablet acceptance until verified on target hardware.
