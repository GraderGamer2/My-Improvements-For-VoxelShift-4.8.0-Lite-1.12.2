package com.darkhunter.voxelshift.morph;

import net.minecraft.entity.player.PlayerCapabilities;
import net.minecraft.nbt.NBTTagCompound;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayerMorphTest {
    @Test
    void persistsEachMorphCategoryAndCooldownAcrossPlayerReplacement() {
        for (var kind : MorphTarget.Kind.values()) {
            var source = new PlayerMorph();
            var target = new MorphTarget(kind, MorphData.parseKey("minecraft:test"), 0);
            source.form = new MorphData(target, 0.5F, kind == MorphTarget.Kind.LIVING, kind != MorphTarget.Kind.LIVING);
            source.cooldown = 35;
            var reloaded = new PlayerMorph();
            reloaded.deserializeNBT(source.serializeNBT());
            var cloned = new PlayerMorph();
            cloned.copyFrom(reloaded);
            assertEquals(source.form, cloned.form);
            assertEquals(35, cloned.cooldown);
        }
    }

    @Test
    void readsUntypedCreatureStateAndNormalizesInvalidSaves() {
        var tag = new NBTTagCompound();
        tag.setString("Entity", "minecraft:zombie");
        tag.setBoolean("Baby", true);
        tag.setFloat("Scale", Float.POSITIVE_INFINITY);
        tag.setInteger("Cooldown", Integer.MAX_VALUE);
        var player = new PlayerMorph();
        player.deserializeNBT(tag);
        assertEquals(MorphTarget.Kind.LIVING, player.form.target().kind());
        assertTrue(player.form.baby());
        assertEquals(1.0F, player.form.scale());
        assertEquals(MorphTraits.MAX_SKILL_COOLDOWN, player.cooldown);

        tag.setInteger("Version", 100);
        player.deserializeNBT(tag);
        assertEquals(MorphData.HUMAN, player.form);
    }

    @Test
    void rejectsMalformedKeysAndInapplicableFormFlags() {
        assertNull(MorphData.parseKey(":zombie"));
        assertNull(MorphData.parseKey("a:b:c"));
        assertNull(MorphData.parseKey("a".repeat(129)));
        var stone = new MorphTarget(MorphTarget.Kind.BLOCK, MorphData.parseKey("minecraft:stone"), 0);
        var form = new MorphData(stone, 32.0F, true, true);
        assertFalse(form.baby());
        assertTrue(form.disguise());
        assertEquals(16.0F, form.scale());
    }

    @Test
    void preservesExistingFlightAndWaitsForExternalFlightToEnd() {
        var player = new PlayerMorph();
        var abilities = new PlayerCapabilities();
        abilities.allowFlying = true;
        assertFalse(player.updateFlight(abilities, false, true, false));
        assertFalse(player.updateFlight(abilities, false, false, false));
        assertTrue(abilities.allowFlying);

        abilities.allowFlying = false;
        assertTrue(player.updateFlight(abilities, false, true, false));
        abilities.isFlying = true;
        assertFalse(player.updateFlight(abilities, false, false, true));
        assertTrue(abilities.isFlying);
        assertTrue(player.updateFlight(abilities, false, false, false));
        assertFalse(abilities.isFlying);
        assertFalse(abilities.allowFlying);
    }

    @Test
    void capsQueuedActionsAndReleasesCapacity() {
        var player = new PlayerMorph();
        for (int index = 0; index < 8; index++) assertTrue(player.queueAction());
        assertFalse(player.queueAction());
        assertFalse(player.queueAction());
        player.finishAction();
        assertTrue(player.queueAction());

        for (int index = 0; index < 8; index++) assertTrue(player.allowAction(0));
        assertFalse(player.allowAction(19));
        assertTrue(player.allowAction(20));
    }
}
