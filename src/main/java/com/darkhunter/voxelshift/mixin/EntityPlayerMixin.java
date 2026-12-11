package com.darkhunter.voxelshift.mixin;

import com.darkhunter.voxelshift.morph.PlayerDimensions;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityPlayer.class)
abstract class EntityPlayerMixin {
    @Inject(method = "updateSize", at = @At("HEAD"))
    private void voxelshift$updateSize(CallbackInfo callback) {
        PlayerDimensions.updateIfMorphed((EntityPlayer) (Object) this);
    }

    // Cleanroom posts Forge's player END tick after its vanilla size check.
    @WrapOperation(method = "updateSize", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/World;collidesWithAnyBlock(Lnet/minecraft/util/math/AxisAlignedBB;)Z"))
    private boolean voxelshift$preserveMorphSize(World world, AxisAlignedBB vanillaBounds, Operation<Boolean> original) {
        return PlayerDimensions.controlsSize((EntityPlayer) (Object) this) || original.call(world, vanillaBounds);
    }

    @Inject(method = "getEyeHeight", at = @At("RETURN"), cancellable = true)
    private void voxelshift$eyeHeight(CallbackInfoReturnable<Float> callback) {
        float vanilla = callback.getReturnValueF();
        float morphed = PlayerDimensions.eyeHeight((EntityPlayer) (Object) this, vanilla);
        if (vanilla != morphed) {
            callback.setReturnValue(morphed);
        }
    }
}
