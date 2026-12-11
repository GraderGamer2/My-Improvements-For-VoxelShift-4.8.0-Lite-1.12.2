# Development handoff

The destination repository contains an exact source import of DarkHunter's Minecraft 1.12.2 branch. The upstream commit is `0bc71878b10322cfa532b11073f7eb3eb977465c`. Its Git tree is `c0da38038a32284d715131f8c0cd2bf91a3439f3`.

CleanroomGradle 0.22.0 and Gradle 9.8.1 build for Temurin or another Java 25 JDK. CI runs one `build` task for each unreleased version on `main` and publishes its reobfuscated JAR. Use `./gradlew runClient` or `./gradlew runServer` for development launches. The hardware target uses Mesa RadeonSI, Celeritas, a custom Java 25 runtime with ZGC and compact object headers, and an 8 GB fixed heap.

`MorphTarget` identifies a typed registry entry and metadata variant. `MorphData` carries scalar and cosmetic state. `MorphTargets` validates targets and selects safe object adapters. `PlayerMorph` is a Forge capability copied on respawn; its transient state tracks cooldown synchronization, request limits, and movement changes. `EntityPlayerMixin` keeps the custom size through vanilla's pose updates. `RenderPlayerMixin` scopes the scaled-human renderer around the normal Forge events.

`MorphTraits` samples a creature only when first needed in a world. Client rendering owns a bounded model and dummy cache. The server owns transformation decisions. Protocol 2 carries registry IDs and bounded metadata, and the saved descriptor uses schema 1. An untyped saved creature descriptor can still be read.

For future work, profile a representative survival world with the same seed, settings, view distance, and mod set. Use a repeatable camera route with an unscaled human, a known creature, a translucent block, a custom item, and a boat. Record frame time percentiles, integrated-server tick time, allocation rate, and profile construction counts.

## 4.8.2 settings

`VoxelShiftGuiFactory` uses the Cleanroom 0.7.17-alpha `GuiConfig` annotation constructor and serves both the explicit Mods menu factory and Studio button. `VoxelShiftClient.onConfigChanged` filters by mod ID, calls `ConfigManager.sync` on Done, and invalidates the lazy catalog. Studio initialization clears the variant cache before refiltering. Existing config keys and defaults are unchanged. Registry restrictions use `@Config.RequiresWorldRestart`; nameplate visibility remains live. Server config stays authoritative and no new packet is introduced. Validate both entry points, Done/Esc, restarting the game, list edits outside a world, and live nameplate toggling in the target client. CI compile/test is not an in-game GUI test.
