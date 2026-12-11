package com.darkhunter.voxelshift.morph;

import com.darkhunter.voxelshift.VoxelShiftMod;
import net.minecraftforge.common.config.Config;

@Config(modid = VoxelShiftMod.MOD_ID)
public final class MorphConfig {
    @Config.RequiresWorldRestart
    @Config.LangKey("config.voxelshift.excluded")
    @Config.Comment("Registry IDs to exclude across all categories. Edit outside a world. Example: examplemod:broken_model")
    public static String[] excluded = {};

    @Config.RequiresWorldRestart
    @Config.LangKey("config.voxelshift.extraVehicles")
    @Config.Comment("Opt in to tested modded boat or minecart subclasses by registry ID. Edit outside a world. Requires matching client and server config.")
    public static String[] extraVehicles = {};

    @Config.LangKey("config.voxelshift.hideDisguiseNameplate")
    @Config.Comment("Hide the player nameplate while an object disguise is active.")
    public static boolean hideDisguiseNameplate = true;

    @Config.LangKey("config.voxelshift.pixelTransitions")
    @Config.Comment("Show pixel pieces that scatter and re-form when changing morphs.")
    public static boolean pixelTransitions = true;

    private MorphConfig() {}
}
