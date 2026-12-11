# VoxelShift Lite development

- Target Minecraft 1.12.2, Cleanroom 0.7.17-alpha, and Java 25. The reference machine is a Ryzen 7 7735HS and Radeon 680M running Debian 13 and GNOME Wayland.
- Preserve the `voxelshift` mod ID, DarkHunter's MIT license, original creature gameplay, and American English assets.
- Keep comparable changes in one batch. Compile and test locally, then publish a new stable version through the repository workflow. Keep `mod_version` and the matching changelog heading in sync.
- Keep registry discovery lazy and avoid retaining worlds or live world entities in common caches. Keep gameplay and registry validation on the server. Client render objects stay detached from the world.
- Keep gameplay samples free of external services, telemetry, update checks, profile-guided optimization, and graphics quality reductions.
- Update the README, changelog, roadmap, and relevant development notes as behavior and validation change.
