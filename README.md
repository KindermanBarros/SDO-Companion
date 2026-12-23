# SDO Companion

Android companion (API 30+, target/compile SDK 37) for SDO RPG character sheets, campaigns, shared navigation and permission-based campaign actions, and the system codex, featuring Standard and Cybergrunge visual modes, offline-first Room persistence, and Firebase Spark synchronization.

## Key Capabilities

- **Character Sheets**: guided creation wizard (with Heritage Points budget), full sheet management with undo and redo (attributes, skills, body/organs, inventory, powers, mystic abilities, conditions, transports, familiars, notes), and 1:1 cropped profile avatars.
- **Calculation details** include progression, equipment and active bonuses. Lowering a maximum preserves the current balance.
- **Session abilities** can be recorded with optional payment and individually selected effects. Enter table results for rolled damage or healing.
- **Divine sheets** show effective pillars and capacity. Edit suppression, fate and vessel state independently. Sheet and Session offer optional PD payments without suspending links.
- **Achievements**: 100 spoiler-free Nulvara achievements (20 per rarity), per-sheet awards and removals for authorized editors, unlockable card adornments, and custom achievements with bundled icons or phone SVG imports.
- **Campaigns & Play Modes**: invites, active membership, shared campaign journal, compact Session Mode from a sheet, and authorized management actions inside Campanhas.
- **Codex & Rules**: spoiler-free compendium catalogs plus 1,853 structured atomic rules from the Player's Handbook.
- **Spark Synchronization**: 100% Firebase Spark Firestore Protocol v2 (`protocolVersion = 2`) with offline local intents, per-field/item revisions, and explicit 3-way conflict resolution. Deployment procedure: [Firebase deploy](docs/firebase-deploy.md).

## Build

```powershell
.\gradlew.bat :app:assembleDevDebug
```

See [TECH_STACK](docs/engineering/TECH_STACK.md) for SDK/dependency versions and [VALIDATION](docs/engineering/VALIDATION.md) for test selection.

## Permissions

- `android.permission.INTERNET` and `android.permission.ACCESS_NETWORK_STATE` (no dangerous runtime permissions).

## Documentation

- [Documentation index](docs/README.md)
- [Agent workflow](AGENTS.md) and [ownership map](.agents/README.md)
- [Product backlog](docs/product/product.md) and [Memory](docs/MEMORY.md)
- [Architecture](docs/engineering/ARCHITECTURE.md) and [Operational gates](.agents/gates/project-contract.md)
