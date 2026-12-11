# Source audit and compatibility

The imported Lite source constructed an entity each time it requested creature traits. The fork keeps immutable traits per world and registry ID, including failed samples, and drops each cache on world unload. An automated check makes 100,001 accesses to the same cached profile and observes one sample. This check measures constructor request count in the cache harness. Client FPS, server TPS, and memory use in the full modpack require a gameplay benchmark.

A headless comparison used the imported and forked profile implementations against the same Cleanroom world fixture. Zombie, cow, bat, and ender dragon returned the same maximum health. For 100,000 repeated lookups, the medians were 772.95 ms for upstream and 3.04 ms for the warm fork cache. Runs used Temurin 25.0.5.1 with ZGC and compact object headers, two warm-up passes, and seven timed passes per implementation. This measured profile lookup on a build machine. Gameplay frame times and tick times on the target hardware remain unmeasured.

The local `build` passed 12 tests and produced an installable Java 25 JAR. The Cleanroom dedicated-server launcher prepared the mixin configuration and reached Minecraft's EULA gate. A graphical client run requires a display.

The source uses Forge login, respawn, tracking, and player capability hooks. Only VoxelShift's five modifier IDs are changed. Step height is restored to the prior value if VoxelShift still owns the change. Flight already enabled when entering a flying form is preserved. The 1.12 Everlasting Abilities source at `e8bc7c3` records an active flight marker. VoxelShift defers releasing its flight grant while that marker is present. The shared Minecraft flight boolean does not expose ownership for providers that have no equivalent marker.

The 1.12.2 Celeritas upstream at `550ab505867ecf8ee2f8bb53e7157dd56eea3c68` and the user's fork at `1d219a7` were inspected. The upstream contains a GlStateManager texture-unit accessor and an EntityRenderer options mixin. The fork's patch set did not show a direct VoxelShift player-render hook conflict. The prop renderer uses the vanilla render layers and a private tessellator. The Celeritas combination requires a real client test.

Object rendering reads registry data and uses detached entities or baked models. The fork contains no external runtime contacts, update checks, or telemetry. Maven and asset downloads are part of development setup. The native Cleanroom and modpack rendering paths require separate testing.

## Deferred compatibility checks

- Visually check creature animations, glass and foliage, chest rendering, item tinting, and detached object models in first- and third-person views.
- Test custom renderers, modded machinery, and modded vehicle registrations with the installed resource packs.
- Check two-player synchronization through dimension changes and reconnects. Verify flight transitions with Everlasting Abilities, particularly flight acquired during a flying morph.
- Measure frame times and server ticks alongside Celeritas and Distant Horizons on the target Radeon 680M and Ryzen 7 7735HS.
