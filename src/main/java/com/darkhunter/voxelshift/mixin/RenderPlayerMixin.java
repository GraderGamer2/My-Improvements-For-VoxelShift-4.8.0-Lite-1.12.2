package com.darkhunter.voxelshift.mixin;

import com.darkhunter.voxelshift.client.VoxelShiftClient;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.RenderPlayer;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(RenderPlayer.class)
abstract class RenderPlayerMixin {
    @WrapMethod(method = "doRender(Lnet/minecraft/client/entity/AbstractClientPlayer;DDDFF)V")
    private void voxelshift$renderScaledPlayer(AbstractClientPlayer player, double x, double y, double z, float yaw,
                                                float partialTicks, Operation<Void> original) {
        VoxelShiftClient.renderScaledHuman(player, x, y, z, yaw, partialTicks, original);
    }
}
