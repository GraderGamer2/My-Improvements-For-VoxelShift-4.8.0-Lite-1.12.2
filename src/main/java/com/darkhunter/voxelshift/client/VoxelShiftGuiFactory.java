package com.darkhunter.voxelshift.client;

import com.darkhunter.voxelshift.VoxelShiftMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraftforge.fml.client.IModGuiFactory;
import net.minecraftforge.fml.client.config.GuiConfig;

import java.util.Set;

/** Both the Forge Mods menu and the Studio use the same annotated config. */
public final class VoxelShiftGuiFactory implements IModGuiFactory {
    @Override
    public void initialize(Minecraft minecraftInstance) {}

    @Override
    public boolean hasConfigGui() {
        return true;
    }

    @Override
    public GuiScreen createConfigGui(GuiScreen parentScreen) {
        return settings(parentScreen);
    }

    public static GuiScreen settings(GuiScreen parentScreen) {
        GuiConfig screen = new GuiConfig(parentScreen, VoxelShiftMod.MOD_ID, "VoxelShift Settings");
        screen.titleLine2 = screen.isWorldRunning
                ? "Registry lists: edit outside a world"
                : "Changes are saved to config/voxelshift.cfg on Done";
        return screen;
    }

    @Override
    public Set<RuntimeOptionCategoryElement> runtimeGuiCategories() {
        return Set.of();
    }
}
