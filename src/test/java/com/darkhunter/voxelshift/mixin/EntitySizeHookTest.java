package com.darkhunter.voxelshift.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.Inject;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EntitySizeHookTest {
    @Test
    void theHitboxHookCannotSkipCleanroomsTrailingForgePlayerTick() {
        var hooks = Arrays.stream(EntityPlayerMixin.class.getDeclaredMethods()).toList();
        var refresh = hooks.stream().filter(hook -> hook.getName().equals("voxelshift$updateSize")).findFirst().orElseThrow();
        assertFalse(refresh.getAnnotation(Inject.class).cancellable());
        var guard = hooks.stream().filter(hook -> hook.getName().equals("voxelshift$preserveMorphSize")).findFirst().orElseThrow();
        assertTrue(guard.getAnnotation(WrapOperation.class).at()[0].target().contains("World;collidesWithAnyBlock"));
    }
}
