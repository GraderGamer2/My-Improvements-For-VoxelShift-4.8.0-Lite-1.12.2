package com.darkhunter.voxelshift.morph;

import net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MorphSkillTest {
    @Test
    void vanillaSpecialsAndCreatureMovementHaveDistinctAbilities() {
        assertEquals(MorphSkill.SEISMIC_SLAM, skill("minecraft:villager_golem", false, false, true, false));
        assertEquals(MorphSkill.CHARGE, skill("mocreatures:big_golem", false, false, true, true));
        assertEquals(MorphSkill.SWIM_DASH, skill("minecraft:squid", true, false, false, false));
        assertEquals(MorphSkill.WINGBEAT, skill("minecraft:bat", false, true, false, false));
        assertEquals(MorphSkill.QUICK_STEP, skill("minecraft:cow", false, false, false, false));
        assertEquals(MorphSkill.PREDATOR_LEAP, skill("minecraft:zombie", false, false, false, true));
    }

    @Test
    void aSkillBecomesReadyEachTimeItsCooldownExpires() {
        var player = new PlayerMorph();
        for (int cast = 0; cast < 3; cast++) {
            player.cooldown = MorphSkill.SEISMIC_SLAM.cooldown();
            for (int tick = 1; tick < MorphSkill.SEISMIC_SLAM.cooldown(); tick++) {
                assertFalse(player.tickCooldown());
            }
            assertTrue(player.tickCooldown());
            assertEquals(0, player.cooldown());
            assertFalse(player.tickCooldown());
        }
    }

    private static MorphSkill skill(String id, boolean swims, boolean flies, boolean heavy, boolean hostile) {
        return MorphSkill.forForm(new ResourceLocation(id), swims, flies, false, false, heavy, hostile);
    }
}
