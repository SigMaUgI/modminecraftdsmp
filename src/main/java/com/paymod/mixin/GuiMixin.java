package com.paymod.mixin;

import com.paymod.Claudity;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While Claudity is checking a menu (auction house, chest...), the menu is never shown on your screen. */
@Mixin(Gui.class)
public class GuiMixin {
    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void paymod$hideForClaudity(Screen screen, CallbackInfo ci) {
        if (screen instanceof AbstractContainerScreen<?> && Claudity.hiding()) {
            Claudity.hiddenTitle = screen.getTitle().getString();
            ci.cancel();
        }
    }
}
