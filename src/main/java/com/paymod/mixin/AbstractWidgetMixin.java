package com.paymod.mixin;

import com.paymod.MenuScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.sounds.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The J menu plays its own click sound once; the hidden vanilla buttons inside it stay silent. */
@Mixin(AbstractWidget.class)
public class AbstractWidgetMixin {
    @Inject(method = "playDownSound", at = @At("HEAD"), cancellable = true, require = 0)
    private void paymod$quiet(SoundManager sounds, CallbackInfo ci) {
        if (Minecraft.getInstance().gui.screen() instanceof MenuScreen) ci.cancel();
    }
}
