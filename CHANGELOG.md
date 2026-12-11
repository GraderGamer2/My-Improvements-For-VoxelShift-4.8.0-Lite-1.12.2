# Changelog

## 4.8.2

- Adds a Settings button to Universal Morph Studio and an explicit Forge Mods configuration screen.
- Saves changes to the existing voxelshift.cfg on Done and invalidates the client catalog so the next view reflects the settings.
- Allows the disguise nameplate setting during gameplay. Registry exclusions and extra vehicle adapters are editable outside a world to preserve server authority and matching client/server configuration.

## 4.8.1

- Adds the Universal Morph Studio with creature, block, item, object, and persistent Favorites catalogs.
- Adds baked block props, item props, detached vanilla object renderers, variant selection, crosshair targets, held-item morphs, and stationary disguises.
- Keeps creature abilities and replaces repeated mob sampling with world-scoped profile caching.
- Saves morphs and cooldowns to player data. Adds collision checks, server-owned typed packets, per-player action limits, and ownership tracking for morph flight and step height.
- Targets Cleanroom and Java 25. Releases include a single tested, reobfuscated JAR with American English resources.
