package com.darkhunter.voxelshift.morph;

import com.darkhunter.voxelshift.VoxelShiftMod;
import net.minecraftforge.common.config.Config;

@Config(modid = VoxelShiftMod.MOD_ID)
public final class MorphConfig {
    @Config.Comment("Registry IDs to exclude across all categories. Example: examplemod:broken_model")
    public static String[] excluded = {};

    @Config.Comment("Opt in to tested modded boat or minecart subclasses by registry ID. Requires matching client and server config.")
    public static String[] extraVehicles = {};

    @Config.Comment("Hide the player nameplate while an object disguise is active.")
    public static boolean hideDisguiseNameplate = true;

    private MorphConfig() {}
}
