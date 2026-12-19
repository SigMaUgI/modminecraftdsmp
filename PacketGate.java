package com.paymod;

/**
 * While the build game runs, movement / building / inventory packets are NOT sent to the server,
 * so the server still thinks you are standing where you were. Everything in the game is client-side only.
 */
public final class PacketGate {
    /** True while packets are being held back. */
    public static volatile boolean block = false;
    /** Becomes true the first time the hook sees a packet. The build game refuses to start unless this is true. */
    public static volatile boolean hooked = false;

    private static final String[] BLOCKED = {
        "ServerboundMovePlayerPacket", "ServerboundMoveVehiclePacket", "ServerboundUseItem", "ServerboundPlayerAction",
        "ServerboundPlayerCommand", "ServerboundPlayerInput", "ServerboundPlayerAbilities", "ServerboundSwing",
        "ServerboundSetCarriedItem", "ServerboundContainerClick", "ServerboundSetCreativeModeSlot",
        "ServerboundPickItem", "ServerboundInteract"
    };

    private PacketGate() {}

    public static boolean blocked(Object packet) {
        String n = packet.getClass().getName();
        for (String b : BLOCKED) if (n.contains(b)) return true;
        return false;
    }
}
