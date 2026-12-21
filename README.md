# CrimsonEssentials v2.8.0

All-in-one, ultra-lightweight Essentials suite built for **Crimson Rift** (`crimsonrift.enderman.cloud`) running **Paper 1.21.11** and **Java 21**.

![Version](https://img.shields.io/badge/version-2.8.0-FF1E42?style=for-the-badge)
![Paper](https://img.shields.io/badge/Paper-1.21.11-FF6B35?style=for-the-badge)
![Java](https://img.shields.io/badge/Java-21-FFB800?style=for-the-badge)
![Commands](https://img.shields.io/badge/Commands-103-38D399?style=for-the-badge)

## Highlights

- **103 Commands** across teleportation, homes, warps, economy, kits, punishments, moderation, GUIs, mail, trading, and utilities.
- **Lightweight by Default:** Async flat-file YAML storage (`data.yml`, `punishments.yml`, `economy.yml`, `kits.yml`, `auctions.yml`, `offline_invs.yml`) tuned for low-RAM servers.
- **Optional SQL Backend:** Switch `storage.type` to `sqlite`, `mysql`, or `mariadb` anytime with automatic YAML fallback if a database is unreachable.
- **Soft-Depend Integrations:** Automatic hooks for **Vault** (economy provider) and **PlaceholderAPI** (`%crimsonessentials_*%`) — zero crash if either plugin is absent.
- **Proxy Ready:** Optional **BungeeCord / Velocity** plugin messaging channel for `/server <name>` and cross-server broadcasts.
- **No Fragile NMS:** Offline `/invsee` and `/ecsee` use pure Paper API snapshots that apply edits automatically on next join.

## Architecture

```mermaid
flowchart LR
    A[Player / Staff] --> B[CrimsonEssentials v2.8.0]
    B --> C[Async YAML Store]
    B -. optional .-> D[SQLite / MySQL / MariaDB]
    B -. softdepend .-> E[Vault Economy API]
    B -. softdepend .-> F[PlaceholderAPI]
    B -. optional .-> G[BungeeCord / Velocity]
    B -. webhook .-> H[Discord Logger]
```

## Command Overview (103 Commands)

| Category | Commands |
| --- | --- |
| **Teleport & Navigation** | `/tpa`, `/tpaccept` (`/tpyes`), `/tpdeny` (`/tpno`), `/tphere`, `/tp`, `/tpall`, `/rtp`, `/top`, `/jump`, `/near`, `/lobby` (`/hub`, `/l`), `/spawn`, `/setspawn`, `/back` |
| **Homes & Warps** | `/sethome`, `/home`, `/delhome`, `/homes`, `/warp`, `/setwarp`, `/delwarp`, `/warps`, `/warpsgui` |
| **Economy & Market** | `/bal` (`/balance`, `/money`), `/pay`, `/eco`, `/baltop`, `/baltopgui`, `/sell`, `/ah` (`/auction`), `/trade`, `/tradeaccept` |
| **Kits** | `/kit`, `/kits`, `/kitsgui`, `/createkit`, `/delkit` |
| **Moderation & Punishments** | `/kick`, `/ban`, `/tempban`, `/unban`, `/banip`, `/tempbanip`, `/unbanip`, `/mute`, `/tempmute`, `/unmute`, `/setjail`, `/jail`, `/unjail`, `/warn`, `/warnings`, `/clearwarnings`, `/freeze`, `/report`, `/reports` |
| **Chat & Social** | `/msg` (`/tell`, `/w`, `/m`), `/r`, `/mail`, `/ignore`, `/socialspy`, `/sc` (`/staffchat`), `/clearchat` (`/cc`), `/mutechat` (`/mc`), `/broadcast` (`/bc`), `/afk` |
| **Player & Staff Tools** | `/fly`, `/heal`, `/feed`, `/gm`, `/speed`, `/god`, `/vanish` (`/v`), `/invsee`, `/ecsee`, `/clear`, `/whois`, `/ext`, `/burn`, `/sudo`, `/give` (`/i`), `/skull`, `/enchant`, `/itemname`, `/lore`, `/fix` (`/repair`), `/nick` |
| **Menus & Utilities** | `/enderchest` (`/ec`), `/workbench` (`/craft`, `/wb`), `/anvil`, `/loom`, `/smithing`, `/trash` (`/disposal`), `/condense`, `/hat`, `/suicide`, `/ping`, `/playtime`, `/seen`, `/ptime`, `/pweather`, `/server`, `/ereload` |

## Interactive Signs

Place a sign with one of these headers on line 1 (requires `crimsonessentials.admin`):

```text
[Warp]
<warpName>

[Kit]
<kitName>

[Heal]

[Trash]

[Lobby]
```

## PlaceholderAPI Placeholders

Requires `PlaceholderAPI` installed (auto-registers on startup):

| Placeholder | Output |
| --- | --- |
| `%crimsonessentials_balance%` | Raw balance (e.g. `1250.50`) |
| `%crimsonessentials_balance_formatted%` | Formatted balance with symbol (e.g. `$1250.50`) |
| `%crimsonessentials_playtime%` | Session/total playtime (e.g. `3h 12m`) |
| `%crimsonessentials_afk%` | `AFK` if AFK, otherwise empty |
| `%crimsonessentials_homes%` | Current saved home count |
| `%crimsonessentials_max_homes%` | Player's max home limit |
| `%crimsonessentials_warnings%` | Active warning count |
| `%crimsonessentials_ping%` | Player latency in ms |

## Permissions

| Permission | Description | Default |
| --- | --- | --- |
| `crimsonessentials.use` | Standard player commands | `true` |
| `crimsonessentials.admin` | All staff, moderation, economy, and sign-creation tools | `op` |
| `crimsonessentials.homes.<N>` | Per-rank home limit (falls back to `settings.max-homes`) | — |

## Key Configuration (`config.yml`)

```yaml
storage:
  type: "yaml"                   # yaml | sqlite | mysql | mariadb
  sqlite-file: "crimsonessentials.db"
  mysql:
    host: "localhost"
    port: 3306
    database: "crimsonessentials"
    username: "root"
    password: ""

proxy:
  enabled: false                 # Set true on BungeeCord / Velocity networks

settings:
  lobby-world: "lobby"
  max-homes: 3
  teleport-warmup-seconds: 3
  combat-tag-seconds: 10
  afk-timeout-minutes: 5
  rtp-world: "survival"
  rtp-max-radius: 2500
  rtp-cooldown-seconds: 60

auction:
  max-listings-per-player: 5

chat:
  slowmode-seconds: 2
  anti-spam-duplicate: true
  anti-ad: true
  anti-swear: true
```

## Build with GitHub Actions

1. Push this repository to GitHub (`ibrahim4049/Crimson_Rift_Essentials`).
2. Ensure `.github/workflows/build.yml` is present in the **Actions** tab.
3. Run the workflow (triggers automatically on push to `main`/`master` or tags `v*`).
4. Download the **`CrimsonEssentials-2.8.0`** artifact, unzip it, and place the `.jar` inside your Paper server's `plugins/` folder.

```bash
# Optional local Maven build (Java 21 required)
mvn -B clean package
```

## License

Private server plugin created for **Crimson Rift** (`crimsonrift.enderman.cloud`).
# CrimsonEssentials v2.8.0

All-in-one, ultra-lightweight Essentials suite built for **Crimson Rift** (`crimsonrift.enderman.cloud`) running **Paper 1.21.11** and **Java 21**.

![Version](https://img.shields.io/badge/version-2.8.0-FF1E42?style=for-the-badge)
![Paper](https://img.shields.io/badge/Paper-1.21.11-FF6B35?style=for-the-badge)
![Java](https://img.shields.io/badge/Java-21-FFB800?style=for-the-badge)
![Commands](https://img.shields.io/badge/Commands-103-38D399?style=for-the-badge)

## Highlights

- **103 Commands** across teleportation, homes, warps, economy, kits, punishments, moderation, GUIs, mail, trading, and utilities.
- **Lightweight by Default:** Async flat-file YAML storage (`data.yml`, `punishments.yml`, `economy.yml`, `kits.yml`, `auctions.yml`, `offline_invs.yml`) tuned for low-RAM servers.
- **Optional SQL Backend:** Switch `storage.type` to `sqlite`, `mysql`, or `mariadb` anytime with automatic YAML fallback if a database is unreachable.
- **Soft-Depend Integrations:** Automatic hooks for **Vault** (economy provider) and **PlaceholderAPI** (`%crimsonessentials_*%`) — zero crash if either plugin is absent.
- **Proxy Ready:** Optional **BungeeCord / Velocity** plugin messaging channel for `/server <name>` and cross-server broadcasts.
- **No Fragile NMS:** Offline `/invsee` and `/ecsee` use pure Paper API snapshots that apply edits automatically on next join.

## Architecture

```mermaid
flowchart LR
    A[Player / Staff] --> B[CrimsonEssentials v2.8.0]
    B --> C[Async YAML Store]
    B -. optional .-> D[SQLite / MySQL / MariaDB]
    B -. softdepend .-> E[Vault Economy API]
    B -. softdepend .-> F[PlaceholderAPI]
    B -. optional .-> G[BungeeCord / Velocity]
    B -. webhook .-> H[Discord Logger]
```

## Command Overview (103 Commands)

| Category | Commands |
| --- | --- |
| **Teleport & Navigation** | `/tpa`, `/tpaccept` (`/tpyes`), `/tpdeny` (`/tpno`), `/tphere`, `/tp`, `/tpall`, `/rtp`, `/top`, `/jump`, `/near`, `/lobby` (`/hub`, `/l`), `/spawn`, `/setspawn`, `/back` |
| **Homes & Warps** | `/sethome`, `/home`, `/delhome`, `/homes`, `/warp`, `/setwarp`, `/delwarp`, `/warps`, `/warpsgui` |
| **Economy & Market** | `/bal` (`/balance`, `/money`), `/pay`, `/eco`, `/baltop`, `/baltopgui`, `/sell`, `/ah` (`/auction`), `/trade`, `/tradeaccept` |
| **Kits** | `/kit`, `/kits`, `/kitsgui`, `/createkit`, `/delkit` |
| **Moderation & Punishments** | `/kick`, `/ban`, `/tempban`, `/unban`, `/banip`, `/tempbanip`, `/unbanip`, `/mute`, `/tempmute`, `/unmute`, `/setjail`, `/jail`, `/unjail`, `/warn`, `/warnings`, `/clearwarnings`, `/freeze`, `/report`, `/reports` |
| **Chat & Social** | `/msg` (`/tell`, `/w`, `/m`), `/r`, `/mail`, `/ignore`, `/socialspy`, `/sc` (`/staffchat`), `/clearchat` (`/cc`), `/mutechat` (`/mc`), `/broadcast` (`/bc`), `/afk` |
| **Player & Staff Tools** | `/fly`, `/heal`, `/feed`, `/gm`, `/speed`, `/god`, `/vanish` (`/v`), `/invsee`, `/ecsee`, `/clear`, `/whois`, `/ext`, `/burn`, `/sudo`, `/give` (`/i`), `/skull`, `/enchant`, `/itemname`, `/lore`, `/fix` (`/repair`), `/nick` |
| **Menus & Utilities** | `/enderchest` (`/ec`), `/workbench` (`/craft`, `/wb`), `/anvil`, `/loom`, `/smithing`, `/trash` (`/disposal`), `/condense`, `/hat`, `/suicide`, `/ping`, `/playtime`, `/seen`, `/ptime`, `/pweather`, `/server`, `/ereload` |

## Interactive Signs

Place a sign with one of these headers on line 1 (requires `crimsonessentials.admin`):

```text
[Warp]
<warpName>

[Kit]
<kitName>

[Heal]

[Trash]

[Lobby]
```

## PlaceholderAPI Placeholders

Requires `PlaceholderAPI` installed (auto-registers on startup):

| Placeholder | Output |
| --- | --- |
| `%crimsonessentials_balance%` | Raw balance (e.g. `1250.50`) |
| `%crimsonessentials_balance_formatted%` | Formatted balance with symbol (e.g. `$1250.50`) |
| `%crimsonessentials_playtime%` | Session/total playtime (e.g. `3h 12m`) |
| `%crimsonessentials_afk%` | `AFK` if AFK, otherwise empty |
| `%crimsonessentials_homes%` | Current saved home count |
| `%crimsonessentials_max_homes%` | Player's max home limit |
| `%crimsonessentials_warnings%` | Active warning count |
| `%crimsonessentials_ping%` | Player latency in ms |

## Permissions

| Permission | Description | Default |
| --- | --- | --- |
| `crimsonessentials.use` | Standard player commands | `true` |
| `crimsonessentials.admin` | All staff, moderation, economy, and sign-creation tools | `op` |
| `crimsonessentials.homes.<N>` | Per-rank home limit (falls back to `settings.max-homes`) | — |

## Key Configuration (`config.yml`)

```yaml
storage:
  type: "yaml"                   # yaml | sqlite | mysql | mariadb
  sqlite-file: "crimsonessentials.db"
  mysql:
    host: "localhost"
    port: 3306
    database: "crimsonessentials"
    username: "root"
    password: ""

proxy:
  enabled: false                 # Set true on BungeeCord / Velocity networks

settings:
  lobby-world: "lobby"
  max-homes: 3
  teleport-warmup-seconds: 3
  combat-tag-seconds: 10
  afk-timeout-minutes: 5
  rtp-world: "survival"
  rtp-max-radius: 2500
  rtp-cooldown-seconds: 60

auction:
  max-listings-per-player: 5

chat:
  slowmode-seconds: 2
  anti-spam-duplicate: true
  anti-ad: true
  anti-swear: true
```

## Build with GitHub Actions

1. Push this repository to GitHub (`ibrahim4049/Crimson_Rift_Essentials`).
2. Ensure `.github/workflows/build.yml` is present in the **Actions** tab.
3. Run the workflow (triggers automatically on push to `main`/`master` or tags `v*`).
4. Download the **`CrimsonEssentials-2.8.0`** artifact, unzip it, and place the `.jar` inside your Paper server's `plugins/` folder.

```bash
# Optional local Maven build (Java 21 required)
mvn -B clean package
```

## License

Private server plugin created for **Crimson Rift** (`crimsonrift.enderman.cloud`).
