<div align="center">

# hub

**Un lobby. Tous les jeux, à un clic.**

Le backend Minestom du lobby Gangui. Les joueurs arrivent ici, choisissent un jeu, règlent leurs options, et partent vers le bon serveur. La logique des matchs reste dans les backends de jeu, jamais ici.

![Java 25](https://img.shields.io/badge/Java-25-000000?style=flat-square&logo=openjdk&logoColor=white)
![Minestom](https://img.shields.io/badge/Minestom-2026.07.12-7C3AED?style=flat-square)
![Gradle](https://img.shields.io/badge/Gradle-fatJar-7C3AED?style=flat-square)
![Canvas](https://img.shields.io/badge/Canvas-menus%20dialogue-7C3AED?style=flat-square)

[Pourquoi hub](#pourquoi-hub) · [Ce que ça fait](#ce-que-ça-fait) · [Installation](#installation) · [Comment ça marche](#comment-ça-marche) · [Configuration](#configuration) · [Limites connues](#limites-connues)

[English](README.md) · **Français**

</div>

---

## Pourquoi hub

Un réseau a besoin d'une seule porte d'entrée. Velocity envoie chaque joueur ici d'abord, et le hub ne fait qu'une chose : router. Aucune logique de match, aucun état de jeu, juste des menus, des réglages et des transferts. Les backends de jeu restent isolés dans leur processus.

## Ce que ça fait

- **Menu des jeux** : `/menu` ouvre un dialogue Canvas avec une entrée par jeu, labels français inclus.
- **Réglages joueur** : `/settings` pour la langue, les annonces, la file auto et la densité de particules. Chaque changement persiste immédiatement, clé = UUID joueur.
- **Hotbar lobby** : boussole slot 0 pour le menu, comparateur slot 8 pour les réglages. Nommés dans la langue du joueur, protégés contre le drop, actifs uniquement sur l'instance hub.
- **Nametags et connecteurs de transfert** : le comportement de jonction est injecté par jeu, donc le hub ne connaît ni les adresses ni le protocole de transfert.
- **Langues en direct** : LangSync surveille le repo `gangui-lang` et repeint board, pseudo et hotbar sur `/lang fr|en`.

## Installation

JDK 25 requis. Le build composite attend les dépôts frères `gangui-common` et `universe` à côté de celui-ci (`includeBuild` dans `settings.gradle.kts`).

```bash
./gradlew test
./gradlew fatJar
```

> [!NOTE]
> Pour lancer le service, fournir le monde Anvil prévu. Ne jamais modifier ni committer ses données live.

## Comment ça marche

```
Velocity (try = ["hub"]) > hub (25568) > backend de jeu (hg 25566, rush 25567)
```

Les transferts passent par le message legacy `BungeeCord/Connect`, compris par Velocity sans plugin proxy, ou par un `GameConnector` injecté quand lobby et jeu partagent un processus. `HubModule.install(commands, events, config, connectors, dataDir)` câble tout.

Les contrats complets sont dans [`docs/HUB-LOBBY.md`](docs/HUB-LOBBY.md) : menu, transfert réseau et LangSync.

## Configuration

LangSync lit `hub/fr.properties` et `hub/en.properties` dans `djeel/gangui-lang` (branche `main`, dossier `hub/`), avec ETag/304 par fichier, token via `LANG_GITHUB_TOKEN`, fallback embarqué et backoff 5 min sur 429/403.

| Variable | Défaut | Rôle |
|---|---|---|
| `HUB_LANG_REPO_URL` | gangui-lang | URL du repo de langues, vide = désactivé |
| `HUB_LANG_BRANCH` | `main` | Branche surveillée |
| `HUB_LANG_INTERVAL_SECONDS` | `30` | Intervalle de poll, jamais sous 15 s |
| `HUB_WORLD` | `worlds/hub` | Monde Anvil pour le test de la map |

Les réglages vivent sous `dataDir/settings/`, un fichier par UUID joueur. Au premier join sans réglages, la locale client décide : `en` donne l'anglais, sinon le français. `/lang reload|status` est réservé aux admins, console autorisée.

## Limites connues

- Le test de la map exige le vrai monde Anvil du hub : `HUB_WORLD` d'abord, puis `worlds/hub`, puis l'ancien emplacement `../hunger-games/worlds/hub`.
- Les réglages s'appliquent à la prochaine interaction avec le hub, pas en pleine partie.
- Les backends convergent vers ce lobby commun en remplaçant leurs connecteurs, le côté réseau est documenté dans `docs/NETWORK.md` du repo `rush`.
