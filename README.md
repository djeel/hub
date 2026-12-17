<div align="center">

# hub

**One lobby. Every game, one click away.**

The Minestom lobby backend for the Gangui network. Players land here, pick a game, tweak their settings, and get routed to the right server. Match logic stays in the game backends, never here.

![Java 25](https://img.shields.io/badge/Java-25-000000?style=flat-square&logo=openjdk&logoColor=white)
![Minestom](https://img.shields.io/badge/Minestom-2026.07.12-7C3AED?style=flat-square)
![Gradle](https://img.shields.io/badge/Gradle-fatJar-7C3AED?style=flat-square)
![Canvas](https://img.shields.io/badge/Canvas-dialog%20menus-7C3AED?style=flat-square)

[Why hub](#why-hub) · [What it does](#what-it-does) · [Install](#install) · [How it works](#how-it-works) · [Configuration](#configuration) · [Known limits](#known-limits)

**English** · [Français](README.fr.md)

</div>

---

## Why hub

A network needs one front door. Velocity sends every player here first, and the hub does exactly one job: route them. No match logic, no game state, just menus, settings and transfers. Game backends stay isolated in their own processes.

## What it does

- **Game menu**: `/menu` opens a Canvas dialog with one entry per game, French labels included.
- **Player settings**: `/settings` for language, announcements, auto-queue and particle density. Every change persists immediately, keyed by player UUID.
- **Lobby hotbar**: compass in slot 0 opens the menu, comparator in slot 8 opens settings. Named in the player's language, drop-protected, active only on the hub instance.
- **Nametags and transfer connectors**: join behaviour is injected per game, so the hub knows neither server addresses nor the transfer protocol.
- **Live languages**: LangSync polls the `gangui-lang` repo and repaints board, name and hotbar on `/lang fr|en`.

## Install

JDK 25 required. The composite build expects the sibling repos `gangui-common` and `universe` next to this one (`includeBuild` in `settings.gradle.kts`).

```bash
./gradlew test
./gradlew fatJar
```

> [!NOTE]
> To run the service, provide the intended Anvil world. Never modify or commit its live data.

## How it works

```
Velocity (try = ["hub"]) > hub (25568) > game backend (hg 25566, rush 25567)
```

Transfers go through the legacy `BungeeCord/Connect` message, understood by Velocity with no proxy plugin, or through an injected `GameConnector` when lobby and game share one process. `HubModule.install(commands, events, config, connectors, dataDir)` wires everything up.

Full contracts live in [`docs/HUB-LOBBY.md`](docs/HUB-LOBBY.md): menu, network transfer and LangSync.

## Configuration

LangSync reads `hub/fr.properties` and `hub/en.properties` from `djeel/gangui-lang` (branch `main`, folder `hub/`), with ETag/304 per file, a token via `LANG_GITHUB_TOKEN`, an embedded fallback and a 5 minute backoff on 429/403.

| Variable | Default | Meaning |
|---|---|---|
| `HUB_LANG_REPO_URL` | gangui-lang | Language repo URL, empty disables sync |
| `HUB_LANG_BRANCH` | `main` | Branch to poll |
| `HUB_LANG_INTERVAL_SECONDS` | `30` | Poll interval, never below 15 s |
| `HUB_WORLD` | `worlds/hub` | Anvil world for the map test |

Settings files live under `dataDir/settings/`, one per player UUID. On first join with no settings, the client locale decides: `en` gets English, anything else gets French. `/lang reload|status` is admin only, console allowed.

## Known limits

- The map test needs the real Anvil hub world: `HUB_WORLD` first, then `worlds/hub`, then the legacy `../hunger-games/worlds/hub` fallback.
- Settings apply at the next hub interaction, not mid-game.
- Backends converge on this shared lobby by swapping their connectors, the network side is documented in `docs/NETWORK.md` in the `rush` repo.
