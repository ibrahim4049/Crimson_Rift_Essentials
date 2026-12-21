<div align="center">

# ✦ CrimsonEssentials ✦

**All-in-One, Ultra-Lightweight Essentials Suite for Crimson Rift**

`crimsonrift.enderman.cloud` • Paper `1.21.11` • Java `21`

[![Version](https://img.shields.io/badge/Version-2.8.0-FF1E42?style=for-the-badge&logo=github&logoColor=white)](https://github.com/ibrahim4049/Crimson_Rift_Essentials)
[![Paper](https://img.shields.io/badge/Paper-1.21.11-FF6B35?style=for-the-badge&logo=minecraft&logoColor=white)](https://papermc.io)
[![Java](https://img.shields.io/badge/Java-21-FFB800?style=for-the-badge&logo=openjdk&logoColor=white)](https://adoptium.net)
[![Commands](https://img.shields.io/badge/Commands-103-38D399?style=for-the-badge)](#command-reference)
[![Integrations](https://img.shields.io/badge/Vault%20%7C%20PAPI%20%7C%20SQL-Soft--Depend-A0A0B0?style=for-the-badge)](#integrations)

[Highlights](#-highlights) • [Architecture](#-architecture) • [Commands](#command-reference) • [Signs](#-interactive-signs) • [Placeholders](#integrations) • [Config](#configuration) • [Build](#-installation--build)

</div>

---

## ⚡ Highlights

| Feature | Details |
| :--- | :--- |
| **103 Built-in Commands** | Teleports, homes, warps, economy, kits, punishments, moderation, GUIs, mail, trading, and utilities in one JAR. |
| **Low-RAM Ready** | Async flat-file YAML by default (`data.yml`, `punishments.yml`, `economy.yml`, `kits.yml`, `auctions.yml`, `offline_invs.yml`) — built for lightweight Paper hosting. |
| **Optional SQL Backend** | Switch `storage.type` to `sqlite`, `mysql`, or `mariadb` anytime; falls back safely to YAML if a connection fails. |
| **Soft-Depend Hooks** | Automatic **Vault** economy provider and **PlaceholderAPI** expansion (`%crimsonessentials_*%`). Zero crash if absent. |
| **Proxy Ready** | Optional **BungeeCord / Velocity** plugin messaging channel for `/server <name>` and cross-server broadcasts. |
| **No Fragile NMS** | Offline `/invsee` & `/ecsee` use pure Paper API snapshots that apply admin edits automatically on next join. |
| **Safety & Polish** | Teleport warmup, PvP combat-tag, auto-AFK, per-rank home limits, anti-spam/ad/swear filter, alt-account alerts, Discord webhook logs. |

---

## 🧠 Architecture

```mermaid
flowchart LR
    P[Players & Staff] --> CE[CrimsonEssentials v2.8.0]
    CE --> Y[(Async YAML Store)]
    CE -. optional .-> S[(SQLite / MySQL / MariaDB)]
    CE -. softdepend .-> V[Vault Economy API]
    CE -. softdepend .-> PA[PlaceholderAPI]
    CE -. optional .-> PX[BungeeCord / Velocity]
    CE -. async webhook .-> D[Discord Alerts]
```

---

## <a id="command-reference"></a>📜 Command Reference (103 Commands)

<details>
<summary><b>Click to expand full command list by category</b></summary>

<br>

| Category | Count | Commands |
| :--- | :---: | :--- |
| **Teleport & Navigation** | 14 | `/tpa`, `/tpaccept` (`/tpyes`), `/tpdeny` (`/tpno`), `/tphere`, `/tp`, `/tpall`, `/rtp`, `/top`, `/jump`, `/near`, `/lobby` (`/hub`, `/l`), `/spawn`, `/setspawn`, `/back` |
| **Homes & Warps** | 9 | `/sethome`, `/home`, `/delhome`, `/homes`, `/warp`, `/setwarp`, `/delwarp`, `/warps`, `/warpsgui` |
| **Economy & Market** | 9 | `/bal` (`/balance`, `/money`), `/pay`, `/eco`, `/baltop`, `/baltopgui`, `/sell`, `/ah` (`/auction`), `/trade`, `/tradeaccept` |
| **Kits** | 5 | `/kit`, `/kits`, `/kitsgui`, `/createkit`, `/delkit` |
| **Moderation & Punishments** | 19 | `/kick`, `/ban`, `/tempban`, `/unban`, `/banip`, `/tempbanip`, `/unbanip`, `/mute`, `/tempmute`, `/unmute`, `/setjail`, `/jail`, `/unjail`, `/warn`, `/warnings`, `/clearwarnings`, `/freeze`, `/report`, `/reports` |
| **Chat & Social** | 10 | `/msg` (`/tell`, `/w`, `/m`), `/r`, `/mail`, `/ignore`, `/socialspy`, `/sc` (`/staffchat`), `/clearchat` (`/cc`), `/mutechat` (`/mc`), `/broadcast` (`/bc`), `/afk` |
| **Player & Staff Tools** | 21 | `/fly`, `/heal`, `/feed`, `/gm`, `/speed`, `/god`, `/vanish` (`/v`), `/invsee`, `/ecsee`, `/clear`, `/whois`, `/ext`, `/burn`, `/sudo`, `/give` (`/i`), `/skull`, `/enchant`, `/itemname`, `/lore`, `/fix` (`/repair`), `/nick` |
| **Menus & Utilities** | 16 | `/enderchest` (`/ec`), `/workbench` (`/craft`, `/wb`), `/anvil`, `/loom`, `/smithing`, `/trash` (`/disposal`), `/condense`, `/hat`, `/suicide`, `/ping`, `/playtime`, `/seen`, `/ptime`, `/pweather`, `/server`, `/ereload` |

</details>

---

## 🪧 Interactive Signs

Place a sign with one of these headers on **line 1** (requires `crimsonessentials.admin`):

```text
[Warp]        [Kit]         [Heal]        [Trash]       [Lobby]
<warpName>    <kitName>
```

---

## <a id="integrations"></a>🔌 Integrations & Placeholders

### Vault Economy
When **Vault** is installed, `CrimsonEssentials` automatically registers as the Economy provider (`ServicePriority.High`) so plugins like `DeluxeMenus` and `CrazyCrates` can read and charge player balances directly.

### PlaceholderAPI
When **PlaceholderAPI** is installed, these placeholders register automatically:

| Placeholder | Output | Example |
| :--- | :--- | :--- |
| `%crimsonessentials_balance%` | Raw numeric balance | `1250.50` |
| `%crimsonessentials_balance_formatted%` | Balance with currency symbol | `$1250.50` |
| `%crimsonessentials_playtime%` | Total playtime | `3h 12m` |
| `%crimsonessentials_afk%` | `AFK` if idle, otherwise blank | `AFK` |
| `%crimsonessentials_homes%` | Current saved home count | `2` |
| `%crimsonessentials_max_homes%` | Effective home limit | `5` |
| `%crimsonessentials_warnings%` | Active warning count | `0` |
| `%crimsonessentials_ping%` | Player latency in ms | `42` |

---

## 🔐 Permissions

| Permission | Description | Default |
| :--- | :--- | :---: |
| `crimsonessentials.use` | Access to standard player commands | `true` |
| `crimsonessentials.admin` | All staff, moderation, economy, and sign creation commands | `op` |
| `crimsonessentials.homes.<N>` | Per-rank home limit (falls back to `settings.max-homes`) | — |

---

## <a id="configuration"></a>⚙️ Configuration

<details>
<summary><b>View sample <code>config.yml</code></b></summary>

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

join-quit:
  enabled: true
  join-message: "&#38D399+ &7{player} &8joined Crimson Rift!"
  quit-message: "&#FF1E42- &7{player} &8left the server."
  death-message: "&#FF6B35☠ &7{death}"

first-join:
  enabled: true
  broadcast: "&#FFB800&l✦ &#38D399Welcome &#FFB800{player} &7to &#FF1E42Crimson Rift&7 for the first time!"
  kit: "starter"

discord-webhook:
  enabled: false
  url: ""
```

</details>

---

## 🚀 Installation & Build

### Option 1: GitHub Actions (Recommended)
1. Upload the repository files to `ibrahim4049/Crimson_Rift_Essentials`.
2. Open the **Actions** tab and confirm `.github/workflows/build.yml` is active.
3. Run the workflow (triggers automatically on pushes to `main` / `master` or tags `v*`).
4. Download the **`CrimsonEssentials-2.8.0`** artifact, unzip it, and place the `.jar` inside `plugins/`.
5. Restart your Paper server.

### Option 2: Local Build
```bash
mvn -B clean package
```
Output JAR will be created at `target/CrimsonEssentials-2.8.0.jar`.

---

## 🗂 Data Files

| File | Purpose |
| :--- | :--- |
| `config.yml` | Settings, storage, proxy, chat filter, sell prices, webhook, messages |
| `data.yml` | Spawn, jail, homes, warps, seen timestamps, mail, reports, IP alt history |
| `punishments.yml` | Bans, tempbans, IP-bans, temp IP-bans, mutes, jails, warnings |
| `economy.yml` | Player balances |
| `kits.yml` | Custom kits and cooldowns |
| `auctions.yml` | Active `/ah` listings |
| `offline_invs.yml` | Offline inventory & enderchest snapshots |

---

<div align="center">

Built for **[Crimson Rift](https://crimson-rift.vercel.app/)** (`crimsonrift.enderman.cloud`) • Private Server Plugin

</div>
