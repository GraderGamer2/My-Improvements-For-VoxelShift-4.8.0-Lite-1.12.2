package com.darkhunter.voxelshift.morph;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.AxisAlignedBB;

public final class PlayerDimensions {
    private record Size(float width, float height) {}

    private static Size size(EntityPlayer player, MorphData form, MorphTraits.Profile profile, MorphTargets.Dimensions propSize) {
        float width = 0.6F;
        float height = player.isElytraFlying() ? 0.6F : player.isSneaking() ? 1.65F : 1.8F;
        if (profile != null) {
            width = profile.width(form.baby());
            height = profile.height(form.baby());
        } else if (propSize != null) {
            width = propSize.width();
            height = propSize.height();
        }
        return new Size(Math.clamp(width * form.scale(), 0.12F, 12.0F),
                Math.clamp(height * form.scale(), 0.15F, 24.0F));
    }

    private static AxisAlignedBB bounds(EntityPlayer player, Size size) {
        double radius = size.width / 2.0;
        return new AxisAlignedBB(player.posX - radius, player.posY, player.posZ - radius,
                player.posX + radius, player.posY + size.height, player.posZ + radius);
    }

    private static boolean grows(EntityPlayer player, Size size) {
        return size.width > player.width || size.height > player.height;
    }

    static boolean fits(EntityPlayer player, MorphData form, MorphTraits.Profile profile, MorphTargets.Dimensions propSize) {
        if (player.isPlayerSleeping()) {
            return true;
        }
        Size target = size(player, form, profile, propSize);
        return !grows(player, target) || fits(player, bounds(player, target));
    }

    static boolean fits(EntityPlayer player, AxisAlignedBB box) {
        return player.world.getWorldBorder().contains(box) && player.world.getCollisionBoxes(player, box).isEmpty();
    }

    static void refresh(EntityPlayer player, PlayerMorph state, boolean checkCollision) {
        if (player.isPlayerSleeping()) {
            state.ownsSize = false;
            return;
        }
        Size target = size(player, state.form, state.profile, state.propSize);
        if (player.width != target.width || player.height != target.height) {
            AxisAlignedBB box = bounds(player, target);
            if (checkCollision && grows(player, target) && !fits(player, box)) {
                return;
            }
            player.width = target.width;
            player.height = target.height;
            player.setEntityBoundingBox(box);
        }
        state.ownsSize = !state.form.isDefaultHuman();
    }

    public static void updateIfMorphed(EntityPlayer player) {
        PlayerMorph state = PlayerMorph.of(player);
        if (state == null || state.form.isDefaultHuman() || player.isPlayerSleeping()) {
            if (state != null) {
                state.ownsSize = false;
            }
            return;
        }
        refresh(player, state, true);
    }

    public static boolean controlsSize(EntityPlayer player) {
        PlayerMorph state = PlayerMorph.of(player);
        return state != null && !state.form.isDefaultHuman() && !player.isPlayerSleeping();
    }

    public static float eyeHeight(EntityPlayer player, float vanilla) {
        PlayerMorph state = PlayerMorph.of(player);
        if (state == null || !state.ownsSize || player.isPlayerSleeping()) {
            return vanilla;
        }
        float height = player.height;
        float eye = state.form.isHuman()
                ? vanilla * state.form.scale()
                : height * (player.isSneaking() ? 0.80F : 0.85F);
        return Math.clamp(eye, 0.08F, Math.max(0.08F, height - 0.06F));
    }
}
