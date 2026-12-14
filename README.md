# Gangui Hub

Backend Minestom du lobby Gangui. Il fournit le menu des jeux, les réglages
joueur, la hotbar, les nametags et les connecteurs de transfert ; la logique
des matchs reste dans les backends de jeu.

## Développement

JDK 25 requis. Le build composite attend les dépôts frères `gangui-common` et
`universe` (`includeBuild` dans `settings.gradle.kts`).

```bash
./gradlew test
./gradlew fatJar
```

Le test de la map accepte `HUB_WORLD`; sinon il cherche `worlds/hub` puis
l'ancien emplacement `../hunger-games/worlds/hub`. Pour lancer le service,
fournir le monde Anvil prévu sans modifier ni committer ses données live.

Voir [`docs/HUB-LOBBY.md`](docs/HUB-LOBBY.md) pour les contrats du menu, du
transfert réseau et de LangSync.
