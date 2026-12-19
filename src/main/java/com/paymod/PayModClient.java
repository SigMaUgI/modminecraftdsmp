package com.paymod;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import java.util.function.Supplier;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;

public class PayModClient implements ClientModInitializer {
    /** If true, "X paid you ..." typed by other players in public chat also counts (people could fake it!). */
    private static final boolean ALSO_PLAYER_CHAT = false;

    private static Supplier<Screen> pending;
    private static boolean pendingForce;
    private static int farmTimer;
    private static Object lastLevel;
    private static KeyMapping menuKey;

    @Override
    public void onInitializeClient() {
        Config.load();
        Donations.load();
        TextStore.load();

        menuKey = KeyMappingHelper.registerKeyMapping(
            new KeyMapping("key.paymod.menu", InputConstants.KEY_J, KeyMapping.Category.MISC));

        if (Config.d.micOn && Config.d.claudityOn) Voice.startMic();

        ClientReceiveMessageEvents.MODIFY_GAME.register((msg, overlay) -> {
            if (overlay || !Config.d.payButtons) return msg;
            Donations.Pay p = Donations.match(msg.getString());
            if (p == null) return msg;
            MutableComponent out = msg.copy();
            out.append(Component.literal(" "));
            out.append(payButton("[2X]", 0xFFAA00, "/paymodpay 2 " + p.user() + " " + p.amount(),
                "Pay " + p.user() + " DOUBLE: $" + Donations.fmt(p.amount() * 2) + " (asks you to confirm first)"));
            out.append(Component.literal(" "));
            out.append(payButton("[PB]", 0x55FF55, "/paymodpay 1 " + p.user() + " " + p.amount(),
                "Pay back $" + Donations.fmt(p.amount()) + " to " + p.user() + " (asks you to confirm first)"));
            return out;
        });

        ClientReceiveMessageEvents.GAME.register((msg, overlay) -> {
            if (overlay) return;
            String s = msg.getString();
            Donations.onMessage(s);
            Claudity.onGameMessage(s);
            Giveaway.onMessage(s);
        });
        if (ALSO_PLAYER_CHAT) {
            ClientReceiveMessageEvents.CHAT.register((msg, signed, sender, params, ts) -> Donations.onMessage(msg.getString()));
        }

        // "hey claude ..." stays private: it is not sent to the server
        ClientSendMessageEvents.ALLOW_CHAT.register(msg -> !Claudity.handleOutgoing(msg));

        // every /pay goes through the confirmation window
        ClientSendMessageEvents.ALLOW_COMMAND.register(cmd -> {
            if (!Config.d.confirmPay || ConfirmPayScreen.bypass) return true;
            String c = cmd.trim();
            String[] t = c.split("\\s+");
            if (t.length >= 1 && t[0].equalsIgnoreCase("pay")) {
                String user = t.length > 1 ? t[1] : "?";
                String raw = t.length > 2 ? t[2] : "?";
                long amt = t.length > 2 ? Donations.parseAmount(raw) : -1;
                pending = () -> new ConfirmPayScreen(user, amt, raw, c, null);
                return false;
            }
            return true;
        });

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("paymod", "hud"), (g, dt) -> {
            TextStore.render(g);
            Toasts.render(g);
            JumpGame.render(g);
            BuildGame.render(g);
            PayGames.render(g);
            Giveaway.render(g);
            Pet.render(g);
        });

        ClientTickEvents.START_CLIENT_TICK.register(mc -> { JumpGame.tick(mc); PayGames.tick(); });
        ClientTickEvents.END_CLIENT_TICK.register(BuildGame::tick);
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            JumpGame.lockCamera(mc);
            Giveaway.tick(mc);
            TpActions.tick(mc);
            PetBody.tick(mc);
            if (mc.level != lastLevel) { lastLevel = mc.level; if (mc.level != null) TextStore.reloadIfEmpty(); }
            while (menuKey.consumeClick()) {
                if (mc.gui.screen() == null) pending = MenuScreen::new;
            }
            if (pending != null && (mc.gui.screen() == null || (pendingForce && mc.gui.screen() instanceof ChatScreen))) {
                Screen s = pending.get();
                pending = null;
                pendingForce = false;
                mc.gui.setScreen(s);
            }
            if (++farmTimer >= 600) { farmTimer = 0; Claudity.farmTick(mc); }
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
                dispatcher.register(LiteralArgumentBuilder.<FabricClientCommandSource>literal(n)
                    .executes(c -> {
                        Config.d.payIcon = !Config.d.payIcon;
                        Config.save();
                        c.getSource().sendFeedback(Component.literal("Pay games " + (Config.d.payIcon ? "ON" : "OFF")));
                        return 1;
                    })
                    .then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("stop").executes(c -> { PayGames.stopAll(); return 1; }))
                    .then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("test")
                        .then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("jump").executes(c -> { PayGames.offer("jump", "Test", 25_000_000L, true); return 1; }))
                        .then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("build").executes(c -> { PayGames.offer("build", "Test", 100_000_000L, true); return 1; }))));
            for (String n : new String[] {"giveaway", "giveaways"})
                dispatcher.register(LiteralArgumentBuilder.<FabricClientCommandSource>literal(n).executes(c -> { MenuScreen.showTab(3); pending = MenuScreen::new; return 1; }));
            for (String n : new String[] {"menu", "payshow", "utilities"})
                dispatcher.register(LiteralArgumentBuilder.<FabricClientCommandSource>literal(n).executes(c -> { pending = MenuScreen::new; return 1; }));

            // /claudity  (summon) | /claudity key <apikey> | /claudity model <name>
            dispatcher.register(LiteralArgumentBuilder.<FabricClientCommandSource>literal("claudity")
                .executes(c -> {
                    Config.d.claudityOn = true;
                    Config.d.petVisible = true;
                    Config.save();
                    PetBody.reset();
                    String hi = Config.d.apiKey.isBlank()
                        ? "What's good! I'm Claudity. I still need your API key, type slash claudity key, then your key."
                        : "What's good! I'm Claudity. Just talk to me, say hey claude, and I'll answer.";
                    Pet.say(hi, "happy");
                    Voice.speak(hi, "happy");
                    if (Config.d.micOn) Voice.startMic();
                    return 1;
                })
                .then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("key")
                    .executes(c -> { pending = KeyScreen::new; return 1; })
                    .then(RequiredArgumentBuilder.<FabricClientCommandSource, String>argument("key", StringArgumentType.greedyString())
                        .executes(c -> {
                            Config.d.apiKey = StringArgumentType.getString(c, "key").trim();
                            Config.save();
                            c.getSource().sendFeedback(Component.literal("Claudity API key saved."));
                            Pet.say("Key saved. Say hey claude and talk to me!", "happy");
                            Voice.speak("Key saved. Say hey claude and talk to me!", "happy");
                            return 1;
                        })))
                .then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("voices")
                    .executes(c -> {
                        Voice.listVoices(line -> Minecraft.getInstance().execute(() -> {
                            if (Minecraft.getInstance().player != null)
                                Minecraft.getInstance().player.sendSystemMessage(Component.literal("§6[voice] §f" + line));
                        }));
                        return 1;
                    }))
                .then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("voice")
                    .then(RequiredArgumentBuilder.<FabricClientCommandSource, String>argument("name", StringArgumentType.greedyString())
                        .executes(c -> {
                            String n = StringArgumentType.getString(c, "name").trim();
                            Config.d.voice = n.equalsIgnoreCase("default") ? "en-US-AndrewNeural" : n;
                            Config.save();
                            c.getSource().sendFeedback(Component.literal("Claudity voice: " + Config.d.voice));
                            Voice.speak("What's good, this is my new voice. How do I sound?", "happy");
                            return 1;
                        })))
                .then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("say")
                    .then(RequiredArgumentBuilder.<FabricClientCommandSource, String>argument("text", StringArgumentType.greedyString())
                        .executes(c -> { Claudity.hear(StringArgumentType.getString(c, "text")); return 1; })))
                .then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("test")
                    .executes(c -> {
                        Pet.say("What's good gang, can you hear me? If you can, say hey claude and talk to me.", "happy");
                        Voice.speak("What's good gang, can you hear me? If you can, say hey claude and talk to me.", "happy");
                        c.getSource().sendFeedback(Component.literal("Voice engine: " + Voice.engine() + "   Mic: " + (Voice.micRunning() ? "ON" : "off")));
                        return 1;
                    }))
                .then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("mic")
                    .then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("on").executes(c -> { Config.d.micOn = true; Config.save(); Voice.startMic(); return 1; }))
                    .then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("off").executes(c -> { Config.d.micOn = false; Config.save(); Voice.stopMic(); return 1; })))
                .then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("model")
                    .then(RequiredArgumentBuilder.<FabricClientCommandSource, String>argument("model", StringArgumentType.word())
                        .executes(c -> {
                            Config.d.model = StringArgumentType.getString(c, "model");
                            Config.save();
                            c.getSource().sendFeedback(Component.literal("Claudity model: " + Config.d.model));
                            return 1;
                        }))));

            // /utilitiesdebug : prints what the mod is doing in chat
            dispatcher.register(LiteralArgumentBuilder.<FabricClientCommandSource>literal("utilitiesdebug").executes(c -> {
                Config.d.debug = !Config.d.debug;
                Config.save();
                c.getSource().sendFeedback(Component.literal("Utilities debug " + (Config.d.debug ? "ON" : "OFF")
                    + "  | voice: " + Voice.engine() + " | mic: " + (Voice.micRunning() ? "on" : "off")
                    + " | pet body: " + (PetBody.working() ? "in world" : "screen only")
                    + " | movement hook: " + (PacketGate.hooked ? "ok" : "not seen yet")));
                return 1;
            }));

            // used by the [2X] / [PB] chat buttons: /paymodpay <multiplier> <user> <amount>
            dispatcher.register(LiteralArgumentBuilder.<FabricClientCommandSource>literal("paymodpay")
                .then(RequiredArgumentBuilder.<FabricClientCommandSource, Integer>argument("mult", IntegerArgumentType.integer(1, 10))
                    .then(RequiredArgumentBuilder.<FabricClientCommandSource, String>argument("user", StringArgumentType.word())
                        .then(RequiredArgumentBuilder.<FabricClientCommandSource, Long>argument("amount", LongArgumentType.longArg(1))
                            .executes(c -> {
                                int mult = IntegerArgumentType.getInteger(c, "mult");
                                String user = StringArgumentType.getString(c, "user");
                                long total = LongArgumentType.getLong(c, "amount") * mult;
                                pending = () -> new ConfirmPayScreen(user, total, String.valueOf(total), "pay " + user + " " + total, mult == 1 ? "PAY BACK" : mult + "X");
                                pendingForce = true;
                                return 1;
                            })))));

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

    private static Component payButton(String label, int rgb, String command, String tip) {
        return Component.literal(label).withStyle(Style.EMPTY
            .withColor(TextColor.fromRgb(rgb))
            .withBold(true)
            .withClickEvent(new ClickEvent.RunCommand(command))
            .withHoverEvent(new HoverEvent.ShowText(Component.literal(tip))));
    }
}
