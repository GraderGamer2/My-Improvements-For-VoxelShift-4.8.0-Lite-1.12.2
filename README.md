# VoxelShift Lite for Cleanroom

Transform into creatures, blocks, items, and supported decorative objects in Minecraft 1.12.2. The player retains their inventory and controls in every form. Creature forms retain their original skills and traits. Object forms are render-only representations.

**Requirements:** Cleanroom 0.7.17-alpha and Java 25. Install the JAR from [GitHub Releases](https://github.com/GraderGamer2/My-Improvements-For-VoxelShift-4.8.0-Lite-1.12.2/releases/latest) in the client and server `mods` directories. Use the same version on both ends of a multiplayer connection.

## Controls

| Default | Action |
| --- | --- |
| M | Open the Universal Morph Studio |
| B | Morph into the entity or block under the crosshair. Aim at empty space to return to human. |
| Shift + B | Morph into the main-hand item |
| Z | Use the current creature skill |
| [ and ] | Shrink or grow |
| V | Toggle the current creature's baby form |
| K | Ride or dismount a targeted creature |
| Right Alt | Toggle the HUD |

All bindings are configurable in Minecraft's Controls menu. Separate bindings for held-item morphing and disguise start unassigned. The Studio supports search by name, registry ID, and mod. Use the mod filter and variant dropdown to narrow the list, drag the scale slider, and click **Morph** to apply the draft. Release the slider with the active form selected to resize that form immediately. You can scroll the catalog with the wheel, drag the thumb, or click its track. Favorites persist per Minecraft instance.

Open **Settings** at the top of the Studio (`M`) or **Mods → VoxelShift Lite → Config** from the main menu. Both open the same Forge settings screen. Click **Done** to save to `config/voxelshift.cfg`, or press Esc to cancel. Hide disguise nameplate can be edited during play. Edit excluded registry IDs and additional modded vehicle IDs outside an active world; multiplayer servers still control their own configuration and need matching client/server lists.

Changing forms scatters pixel pieces and brings them together around the new form. Toggle **Morph Pixel Effect** in Studio **Settings**. The Studio preview uses its own framebuffer. Enable Minecraft's framebuffer support to see the model preview.

The optional disguise setting snaps a stationary block form to the grid at 1× and snaps stationary object yaw. The player can move normally. The `hideDisguiseNameplate` option controls the nameplate while disguised.

### Commands

```text
/vs morph minecraft:bat
/vs morph block minecraft:glass
/vs morph block minecraft:oak_stairs 3
/vs morph item minecraft:diamond_sword
/vs morph object minecraft:boat 1
/vs scale 0.5
/vs baby
/vs random
/vs disguise
/vs unmorph
```

## Compatibility

- Blocks use their baked model and render layers. Selected vanilla special renderers use the corresponding inventory model. Machinery displays its available static appearance.
- Item forms use registry metadata. Durability, enchantments, custom names, inventory contents, and arbitrary item NBT are excluded from a form.
- Vanilla object adapters cover armor stands, boats, supported minecarts, item frames, paintings, falling-block appearances, and a dropped-item appearance. Use `extraVehicles` in `config/voxelshift.cfg` to enable a tested modded boat or minecart by registry ID. `excluded` blocks known problematic entries by ID.
- Size remains 0.05×–16×. Player width is limited to 0.12–12 blocks and height to 0.15–24 blocks. Growth requires clearance.
- The compatibility and validation notes describe runtime coverage and current renderer and ability limits. [Compatibility and source audit](docs/SOURCE-AUDIT.md)

## Development

Run `./gradlew build` with a Java 25 JDK. CleanroomGradle produces the installable `build/libs/voxelshift-<version>.jar`. A new version on `main` triggers one Actions build and publishes that JAR in a tagged stable GitHub Release.

Based on DarkHunter's VoxelShift 4.8.0 Lite for Forge 1.12.2. The original MIT license and attribution are included in the repository and the JAR. [Upstream source](https://github.com/kingevil-ace/voxelshift/tree/0bc71878b10322cfa532b11073f7eb3eb977465c)
