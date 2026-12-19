package com.paymod;


import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import java.util.function.Supplier;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

public class PayModClient implements ClientModInitializer {
    /** If true, "X paid you ..." typed by other players in public chat also counts (people could fake it!). */
    private static final boolean ALSO_PLAYER_CHAT = false;

    private static Supplier<Screen> pending;

    @Override
    public void onInitializeClient() {
        Donations.load();
        TextStore.load();

        ClientReceiveMessageEvents.GAME.register((msg, overlay) -> {
            if (!overlay) Donations.onMessage(msg.getString());
        });
        if (ALSO_PLAYER_CHAT) {
            ClientReceiveMessageEvents.CHAT.register((msg, signed, sender, params, ts) -> Donations.onMessage(msg.getString()));
        }

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("paymod", "hud"), (g, dt) -> {
            TextStore.render(g);
            Toasts.render(g);
            JumpGame.render(g);
        });

        ClientTickEvents.START_CLIENT_TICK.register(JumpGame::tick);
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (pending != null && mc.gui.screen() == null) {
                Screen s = pending.get();
                pending = null;
                mc.gui.setScreen(s);
            }
        });

        // right-click one of your texts while chat is open to delete it
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen instanceof ChatScreen) {
                ScreenMouseEvents.allowMouseClick(screen).register((s, click) ->
                    !(click.button() == 1 && TextStore.removeAt(click.x(), click.y())));
            }
        });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, ctx) -> {
            for (String n : new String[] {"topdonate", "Topdonate"})
                dispatcher.register(LiteralArgumentBuilder.<FabricClientCommandSource>literal(n).executes(c -> { pending = PodiumScreen::new; return 1; }));
            for (String n : new String[] {"texts", "Texts"})
                dispatcher.register(LiteralArgumentBuilder.<FabricClientCommandSource>literal(n).executes(c -> { pending = TextsScreen::new; return 1; }));
            for (String n : new String[] {"paygames", "Paygames"})
                dispatcher.register(LiteralArgumentBuilder.<FabricClientCommandSource>literal(n).executes(c -> {
                    JumpGame.enabled = !JumpGame.enabled;
                    c.getSource().sendFeedback(Component.literal("Pay games " + (JumpGame.enabled ? "ON" : "OFF")));
                    return 1;
                }));
            // test without real payments:  /paytest Steve 25000000
            dispatcher.register(LiteralArgumentBuilder.<FabricClientCommandSource>literal("paytest")
                .then(RequiredArgumentBuilder.<FabricClientCommandSource, String>argument("user", StringArgumentType.word())
                    .then(RequiredArgumentBuilder.<FabricClientCommandSource, Long>argument("amount", LongArgumentType.longArg(1))
                        .executes(c -> {
                            Donations.handle(StringArgumentType.getString(c, "user"), LongArgumentType.getLong(c, "amount"));
                            return 1;
                        }))));
        });
    }
}
