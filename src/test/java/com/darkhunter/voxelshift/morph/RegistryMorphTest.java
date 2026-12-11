package com.darkhunter.voxelshift.morph;

import net.minecraft.init.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class RegistryMorphTest {
    @BeforeAll
    static void loadMinecraftRegistries() {
        Bootstrap.register();
    }

    @Test
    void supportsExpectedVanillaForms() {
        assertSupports(MorphTarget.Kind.LIVING, "zombie", "cow", "bat", "ender_dragon");
        assertSupports(MorphTarget.Kind.BLOCK, "stone", "glass", "oak_stairs", "leaves", "chest", "furnace");
        assertSupports(MorphTarget.Kind.ITEM, "diamond", "diamond_sword", "apple", "diamond_chestplate");
        assertSupports(MorphTarget.Kind.OBJECT, "armor_stand", "boat", "minecart", "item_frame", "painting", "falling_block", "item");
    }

    @Test
    void validatesTypedVariantsAndExclusions() {
        assertEquals(MorphTargets.Support.UNSUPPORTED, support(MorphTarget.Kind.LIVING, "arrow", 0));
        assertEquals(MorphTargets.Support.UNSUPPORTED, support(MorphTarget.Kind.OBJECT, "arrow", 0));
        assertEquals(MorphTargets.Support.UNSUPPORTED, support(MorphTarget.Kind.OBJECT, "boat", 6));
        assertEquals(MorphTargets.Support.UNSUPPORTED, support(MorphTarget.Kind.ITEM, "diamond_sword", 4));
        assertEquals(MorphTargets.Support.UNSUPPORTED, support(MorphTarget.Kind.BLOCK, "stone", 15));
        assertEquals(MorphTargets.Support.SUPPORTED, support(MorphTarget.Kind.BLOCK, "oak_stairs", 3));
        assertEquals(MorphTargets.Support.SUPPORTED, support(MorphTarget.Kind.ITEM, "dye", 10));
    }

    private static void assertSupports(MorphTarget.Kind kind, String... ids) {
        for (String id : ids) {
            assertFalse(support(kind, id, 0) == MorphTargets.Support.UNSUPPORTED, kind + ":" + id);
        }
    }

    private static MorphTargets.Support support(MorphTarget.Kind kind, String id, int variant) {
        return MorphTargets.support(new MorphTarget(kind, MorphData.parseKey("minecraft:" + id), variant));
    }
}
