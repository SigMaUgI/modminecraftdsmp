package com.paymod.mixin;

import com.paymod.JumpGame;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Blocks mouse-look for the local player while the jumping jack game is running. */
@Mixin(Entity.class)
public class EntityMixin {
    @Inject(method = "turn", at = @At("HEAD"), cancellable = true)
    private void paymod$lockCamera(double yaw, double pitch, CallbackInfo ci) {
        if (JumpGame.active && (Object) this == Minecraft.getInstance().player) ci.cancel();
    }
}
