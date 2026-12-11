package com.darkhunter.voxelshift.morph;

import net.minecraftforge.common.config.Config;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MorphConfigTest {
    @Test
    void registryRulesRequireWorldRestartButNameplateDoesNot() throws Exception {
        assertTrue(MorphConfig.class.getField("excluded").isAnnotationPresent(Config.RequiresWorldRestart.class));
        assertTrue(MorphConfig.class.getField("extraVehicles").isAnnotationPresent(Config.RequiresWorldRestart.class));
        assertFalse(MorphConfig.class.getField("hideDisguiseNameplate").isAnnotationPresent(Config.RequiresWorldRestart.class));
    }
}
