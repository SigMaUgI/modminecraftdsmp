package com.paymod.mixin;

import com.paymod.JumpGame;
import java.lang.reflect.Field;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The REAL jumping jack: while the game is on, your own player model throws its arms up and kicks its feet out
 * every time you leave the ground. Only your own model is changed.
 */
@Mixin(HumanoidModel.class)
public abstract class HumanoidModelMixin {
    @Shadow @Final public ModelPart rightArm;
    @Shadow @Final public ModelPart leftArm;
    @Shadow @Final public ModelPart rightLeg;
    @Shadow @Final public ModelPart leftLeg;

    private static Field idField;
    private static boolean idLookedUp;

    private static boolean isMe(Object state) {
        try {
            if (!idLookedUp) {
                idLookedUp = true;
                for (Class<?> c = state.getClass(); c != null && idField == null; c = c.getSuperclass()) {
                    try { idField = c.getDeclaredField("id"); idField.setAccessible(true); } catch (NoSuchFieldException ignored) {}
                }
            }
            var me = Minecraft.getInstance().player;
            if (idField == null || me == null) return true;       // can't tell: animate (only while the game runs)
            return idField.getInt(state) == me.getId();
        } catch (Throwable t) { return true; }
    }

    @Inject(method = "setupAnim", at = @At("TAIL"), require = 0)
    private void paymod$jumpingJack(@Coerce Object state, CallbackInfo ci) {
        if (!JumpGame.active || !isMe(state)) return;
        float o = JumpGame.open();
        float armUp = 2.95f * o;
        rightArm.xRot = 0; rightArm.yRot = 0; rightArm.zRot = armUp;
        leftArm.xRot = 0; leftArm.yRot = 0; leftArm.zRot = -armUp;
        float legOut = 0.42f * o;
        rightLeg.xRot = 0; rightLeg.yRot = 0; rightLeg.zRot = legOut;
        leftLeg.xRot = 0; leftLeg.yRot = 0; leftLeg.zRot = -legOut;
    }
}
