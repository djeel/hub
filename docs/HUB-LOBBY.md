# Hub — lobby commun Gangui

Le hub est le point d'entrée unique du réseau : Velocity y envoie chaque joueur
(`try = ["hub"]`, voir `network/velocity.toml` dans rush), et le hub ne fait que
router — aucune logique de match ne vit ici. Les backends restent isolés dans
leur processus (hg sur 25566, rush sur 25567) ; le hub (25568) transfère le
joueur vers le bon serveur, soit via le message legacy `BungeeCord/Connect`
(compris par Velocity sans plugin proxy), soit via l'injection `GameConnector`
décrite ci-dessous quand le lobby et le jeu partagent un processus.

## Contrats : GameMenu et SettingsMenu

`HubModule.install(commands, events, config, connectors, dataDir)` câble tout :
`/menu` ouvre le `GameMenu`, `/settings` ouvre le `SettingsMenu`. Le `GameMenu`
affiche une entrée par `HubConfig.GameEntry` (aujourd'hui `rush` + `hg` via
`ganguiConfig()`, labels français) ; le comportement de jonction est injecté par
`Map<String, GameMenu.GameConnector>` — un `Consumer<Player>` par id de jeu —
donc le hub ne connaît ni les adresses ni le protocole de transfert, le projet
réseau fournit ses propres connecteurs. Chaque contrôle du `SettingsMenu`
(langue, annonces, file auto, densité de particules) persiste immédiatement dans
le `SettingsStore` (fichiers sous `dataDir/settings/`, clé = UUID joueur) et
s'applique à la prochaine interaction avec le hub.

## Consommation par rush et hunger-games via Velocity

Les repos sont séparés et sans `includeBuild` possible (le hub se publie comme
tout backend Minestom), donc l'intégration passe par le réseau, pas par Gradle :
rush embarque son propre lobby-pad (`:hub` + `HubPortal`, pads émeraude/redstone
qui envoient `Connect hg|rush`) derrière le même `velocity.toml` de référence,
et hunger-games reste inchangé jusqu'à la bascule — son unique changement requis
est documenté dans `docs/NETWORK.md` de rush. Pour converger vers ce lobby
commun, un backend remplace ses connecteurs : au lieu de téléporter en local,
le `GameConnector` de chaque jeu envoie le joueur vers son serveur Velocity
(`hg`, `rush`), et `/server hub|hg|rush` reste disponible pour le staff.

## Langues : LangSync + hotbar

Le hub porte le même mécanisme que combats (`eu.gangui.hub.text.LangSync`) :
poll 30 s (jamais sous 15 s) sur `hub/fr.properties` et `hub/en.properties`
dans `djeel/gangui-lang` (branche `main`, dossier `hub/`), ETag/304 par
fichier, token via `LANG_GITHUB_TOKEN`, fallback embarqué, backoff 5 min sur
429/403. Config par env : `HUB_LANG_REPO_URL` (défaut gangui-lang, vide =
désactivé), `HUB_LANG_BRANCH` (défaut `main`), `HUB_LANG_INTERVAL_SECONDS`
(défaut 30). `/lang fr|en` change la langue (persistée, board + pseudo +
hotbar repeints), `/lang reload|status` est réservé aux admins (console
autorisée). Au premier join sans réglages, la locale client décide (`en` →
EN, sinon FR).

Hotbar lobby : boussole slot 0 (ouvre `/menu`), comparateur dernier slot
(slot 8, ouvre les réglages). Les deux items sont nommés dans la langue du
joueur, protégés contre le drop, et actifs uniquement sur l'instance hub.
