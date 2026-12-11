package com.darkhunter.voxelshift.mixin;

import com.darkhunter.voxelshift.morph.PlayerDimensions;
import net.minecraft.entity.player.EntityPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityPlayer.class)
abstract class EntityPlayerMixin {
    @Inject(method = "updateSize", at = @At("HEAD"), cancellable = true)
    private void voxelshift$updateSize(CallbackInfo callback) {
        if (PlayerDimensions.updateIfMorphed((EntityPlayer) (Object) this)) {
            callback.cancel();
        }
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
