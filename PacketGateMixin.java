package com.paymod.mixin;

import com.paymod.PacketGate;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientCommonPacketListenerImpl.class)
public class PacketGateMixin {
    @Inject(method = "send(Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void paymod$gate(Packet<?> packet, CallbackInfo ci) {
        PacketGate.hooked = true;
        if (PacketGate.block && PacketGate.blocked(packet)) ci.cancel();
    }
}
