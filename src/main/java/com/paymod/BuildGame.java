package com.paymod;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * $100M = a bedrock box high in the sky: 10 x 10 wide and 20 tall. You are teleported inside it and WALK like normal
 * (gravity, jumping, no flying). Fill the TOP layer (a block high up counts everything below it), only within your reach. Hold right click to build super fast.
 * Climb by jumping and placing blocks under your feet.
 * 100% client side: the server never hears about the movement or the blocks, so for the server you stay where you were.
 */
public final class BuildGame {
    public static boolean active = false;

    private static final int LO = -5, HI = 4, H = 20, BASE_Y = 190;   // inside: x,z cells -5..+4 = 10 wide, 20 tall
    private static final int SIZE = HI - LO + 1;
    private static final int WALL_EXTRA = 3;                     // walls stick up above the fill so you can't climb out
    private static final double REACH = 5.0;
    private static final BlockState BEDROCK = Blocks.BEDROCK.defaultBlockState();
    private static final BlockState AMETHYST = Blocks.AMETHYST_BLOCK.defaultBlockState();
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private static final Map<Long, BlockState> original = new HashMap<>();   // what was there before, restored at the end
    private static int filled, total, topLayer, cx, cz, tickN, placeCd;
    private static double sx, sy, sz, lx, ly, lz;
    private static float syaw, spitch;
    private static ItemStack[] savedInv;
    private static long startAt, doneAt;
    private static String donor = "";
    private static long amount;

    private BuildGame() {}

    private static boolean inside(int x, int y, int z) {
        return x - cx >= LO && x - cx <= HI && z - cz >= LO && z - cz <= HI && y >= BASE_Y && y < BASE_Y + H;
    }

    private static void put(net.minecraft.client.multiplayer.ClientLevel lvl, BlockPos.MutableBlockPos mp, int x, int y, int z, BlockState st) {
        mp.set(x, y, z);
        BlockState old = lvl.getBlockState(mp);
        if (!old.isAir()) original.putIfAbsent(BlockPos.asLong(x, y, z), old);
        lvl.setBlock(mp, st, 3);
    }

    /** Returns false if it could not start. */
    public static boolean begin(String user, long amt) {
        Minecraft mc = Minecraft.getInstance();
        var p = mc.player;
        var lvl = mc.level;
        if (p == null || lvl == null || active) return false;
        if (!PacketGate.hooked) {
            Pet.say("I can't start the build game safely, the movement block isn't active, so I skipped it.", "sad");
            Voice.speak("I can't start the build game safely, so I skipped it.", "sad");
            Dbg.chat("§c[Utilities] Build game skipped: the movement-block hook didn't load, so it can't be done safely. Send Claude the log.");
            return false;
        }
        sx = p.getX(); sy = p.getY(); sz = p.getZ();
        syaw = p.getYRot(); spitch = p.getXRot();
        Inventory inv = p.getInventory();
        savedInv = new ItemStack[inv.getContainerSize()];
        for (int i = 0; i < savedInv.length; i++) savedInv[i] = inv.getItem(i).copy();
        cx = p.getBlockX();
        cz = p.getBlockZ();
        original.clear();

        // build the box: bedrock floor + 4 bedrock walls. Open to the sky so it stays bright inside.
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        for (int dx = LO - 1; dx <= HI + 1; dx++)
            for (int dz = LO - 1; dz <= HI + 1; dz++) {
                boolean wall = dx == LO - 1 || dx == HI + 1 || dz == LO - 1 || dz == HI + 1;
                put(lvl, mp, cx + dx, BASE_Y - 1, cz + dz, BEDROCK);                    // floor (and wall foot)
                if (wall) for (int y = BASE_Y; y < BASE_Y + H + WALL_EXTRA; y++) put(lvl, mp, cx + dx, y, cz + dz, BEDROCK);
                else for (int y = BASE_Y; y < BASE_Y + H; y++) {                         // clear the inside
                    mp.set(cx + dx, y, cz + dz);
                    if (!lvl.getBlockState(mp).isAir()) put(lvl, mp, cx + dx, y, cz + dz, AIR);
                }
            }
        total = SIZE * SIZE * H;
        filled = 0;
        topLayer = 0;

        // from here on the server hears nothing about where we are or what we do
        PacketGate.block = true;
        p.setPos(cx, BASE_Y, cz);   // the exact middle of the 10x10 floor
        p.xo = p.getX(); p.yo = p.getY(); p.zo = p.getZ();
        p.setDeltaMovement(Vec3.ZERO);
        p.resetFallDistance();
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.AMETHYST_BLOCK, 64));
        lx = p.getX(); ly = p.getY(); lz = p.getZ();

        donor = user;
        amount = amt;
        startAt = System.currentTimeMillis();
        doneAt = 0;
        tickN = 0;
        placeCd = 0;
        active = true;
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1f));
        return true;
    }

    public static void abort() { if (active) end(false, true); }

    private static void end(boolean success, boolean restorePos) {
        Minecraft mc = Minecraft.getInstance();
        var p = mc.player;
        var lvl = mc.level;
        if (lvl != null) {
            BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
            for (int dx = LO - 1; dx <= HI + 1; dx++)
                for (int dz = LO - 1; dz <= HI + 1; dz++)
                    for (int y = BASE_Y - 1; y < BASE_Y + H + WALL_EXTRA; y++) {
                        mp.set(cx + dx, y, cz + dz);
                        BlockState was = original.get(BlockPos.asLong(cx + dx, y, cz + dz));
                        BlockState now = lvl.getBlockState(mp);
                        if (was != null) lvl.setBlock(mp, was, 3);
                        else if (now.is(Blocks.BEDROCK) || now.is(Blocks.AMETHYST_BLOCK)) lvl.setBlock(mp, AIR, 3);
                    }
        }
        original.clear();
        if (p != null) {
            p.setDeltaMovement(Vec3.ZERO);
            p.resetFallDistance();
            if (savedInv != null) {
                Inventory inv = p.getInventory();
                for (int i = 0; i < savedInv.length && i < inv.getContainerSize(); i++) inv.setItem(i, savedInv[i].copy());
            }
            if (restorePos) {
                p.setPos(sx, sy, sz);
                p.xo = sx; p.yo = sy; p.zo = sz;
                p.setYRot(syaw);
                p.setXRot(spitch);
            }
        }
        PacketGate.block = false;
        active = false;
        savedInv = null;
        if (success) {
            doneAt = System.currentTimeMillis();
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.PLAYER_LEVELUP, 1f));
        }
        PayGames.ended(success);
    }

    /** END of every client tick: block placing, keeping you inside, progress. */
    public static void tick(Minecraft mc) {
        if (!active) return;
        var p = mc.player;
        var lvl = mc.level;
        if (p == null || lvl == null) { PacketGate.block = false; active = false; original.clear(); PayGames.ended(false); return; }
        if (p.distanceToSqr(lx, ly, lz) > 100) { end(false, false); return; } // the server moved us: give up safely

        // keep you inside the box (walls normally do this; this is only a safety net)
        double nx = Math.max(cx + LO - 0.5, Math.min(cx + HI + 1 + 0.5, p.getX()));
        double nz = Math.max(cz + LO - 0.5, Math.min(cz + HI + 1 + 0.5, p.getZ()));
        double ny = Math.max(BASE_Y, p.getY());
        if (nx != p.getX() || nz != p.getZ() || ny != p.getY()) { p.setPos(nx, ny, nz); p.resetFallDistance(); }

        // always have a full stack of amethyst in hand
        ItemStack held = p.getMainHandItem();
        if (!held.is(Items.AMETHYST_BLOCK) || held.getCount() < 32)
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.AMETHYST_BLOCK, 64));

        // ONE block per placement, only inside your reach, only inside the box. Hold right click to keep placing.
        if (placeCd > 0) placeCd--;
        boolean use = mc.options.keyUse.isDown() && mc.gui.screen() == null;
        if (use && placeCd == 0) {
            Vec3 eye = p.getEyePosition();
            Vec3 look = p.getLookAngle();
            BlockPos prev = null, target = null;
            for (double d = 0.3; d <= REACH; d += 0.1) {
                BlockPos q = BlockPos.containing(eye.add(look.scale(d)));
                if (q.equals(prev)) continue;
                if (!lvl.getBlockState(q).isAir()) { target = prev; break; }
                prev = q;
            }
            if (target != null && inside(target.getX(), target.getY(), target.getZ()) && lvl.getBlockState(target).isAir()) {
                AABB me = p.getBoundingBox();
                boolean blocked = me.intersects(target.getX(), target.getY(), target.getZ(), target.getX() + 1, target.getY() + 1, target.getZ() + 1);
                if (!blocked) {
                    lvl.setBlock(target, AMETHYST, 3);
                    mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_PLACE, 0.9f + (tickN % 5) * 0.05f));
                    placeCd = 0;
                }
            }
        }

        if (tickN++ % 2 == 0) scan(lvl);
        if (total > 0 && filled >= total) { end(true, true); return; }
        lx = p.getX(); ly = p.getY(); lz = p.getZ();
    }

    /**
     * Counts progress by column: the highest amethyst in a column counts as if everything under it was placed.
     * The game is done when every column reaches the top layer. Anything above the ceiling is removed.
     */
    private static void scan(net.minecraft.client.multiplayer.ClientLevel lvl) {
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        int n = 0, top = 0;
        for (int dx = LO; dx <= HI; dx++)
            for (int dz = LO; dz <= HI; dz++) {
                for (int y = BASE_Y + H; y < BASE_Y + H + WALL_EXTRA; y++) {          // can't build above the box
                    mp.set(cx + dx, y, cz + dz);
                    if (lvl.getBlockState(mp).is(Blocks.AMETHYST_BLOCK)) lvl.setBlock(mp, AIR, 3);
                }
                int h = 0;
                for (int y = H - 1; y >= 0; y--) {
                    mp.set(cx + dx, BASE_Y + y, cz + dz);
                    if (lvl.getBlockState(mp).is(Blocks.AMETHYST_BLOCK)) { h = y + 1; break; }
                }
                n += h;
                if (h > top) top = h;
            }
        filled = n;
        topLayer = top;
    }

    // ------------------------------------------------------------------ drawing

    private static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h, int border) {
        g.fill(x - 2, y - 2, x + w + 2, y + h + 2, border);
        g.fillGradient(x, y, x + w, y + h, 0xE0201838, 0xE00A0614);
        g.fill(x, y, x + w, y + 1, 0x40FFFFFF);
    }

    /** Icon: YOU placing amethyst blocks. */
    public static void drawIcon(GuiGraphicsExtractor g, int x, int y) {
        Font f = Minecraft.getInstance().font;
        long now = System.currentTimeMillis();
        panel(g, x, y, 156, 44, 0xFFB388FF);
        // your own skin, reaching forward to place a block
        float reach = (float) ((Math.sin(now / 240.0) + 1) / 2);
        Doll.draw(g, x + 16, y + 4, 1.1f, 0.18f + reach * 0.12f);
        // the block pops in front of the hand, with little sparkles
        int bx = x + 30, by = y + 17 - (int) (reach * 3);
        g.pose().pushMatrix();
        g.pose().translate(bx, by);
        g.pose().scale(1.0f, 1.0f);
        g.item(new ItemStack(Items.AMETHYST_BLOCK), 0, 0);
        g.pose().popMatrix();
        if (reach > 0.6f) { g.fill(bx + 15, by - 1, bx + 17, by + 1, 0xFFFFFFFF); g.fill(bx + 17, by + 3, bx + 18, by + 4, 0xFFD9B8FF); }
        Money.text(g, f, "$100M", x + 56, y + 5, 1.3f, Money.GREEN);
        g.text(f, "FILL A MASSIVE", x + 56, y + 19, 0xFFFFFFFF, true);
        g.text(f, "AREA", x + 56, y + 31, 0xFFB388FF, true);
    }

    public static void render(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        Font f = mc.font;
        long now = System.currentTimeMillis();
        int W = g.guiWidth(), H2 = g.guiHeight();

        if (active) {
            int pw = 220, ph = 176, px = W - pw - 12, py = H2 / 2 - ph / 2;
            PayGames.payerChip(g, px - 2, py - 26, donor, amount);
            panel(g, px, py, pw, ph, 0xFFB388FF);
            Fx.sparkles(g, px, py, pw, ph, 6, now);
            Money.centered(g, f, "BUILD CHALLENGE", px + pw / 2, py + 8, 1.2f, 0xFFB388FF);

            // side view of the box: fills from the bottom up
            int bx = px + 12, by = py + 26, bw = 26, bh = 100;
            g.fill(bx - 1, by - 1, bx + bw + 1, by + bh + 1, 0xFF55505F);
            g.fill(bx, by, bx + bw, by + bh, 0xFF14101E);
            int fh = (int) (bh * Math.min(1.0, topLayer / (double) H));
            g.fillGradient(bx, by + bh - fh, bx + bw, by + bh, 0xFFC9A6FF, 0xFF7A4CE0);
            g.fill(bx, by + bh - 1, bx + bw, by + bh, 0xFF000000);   // bedrock floor

            int pct = total == 0 ? 0 : (int) Math.min(100, filled * 100L / total);
            Money.centered(g, f, pct + "%", px + 140, py + 34, 2.4f, 0xFFFFFFFF);
            Money.centered(g, f, "Height " + topLayer + " / " + H, px + 140, py + 62, 1.0f, 0xFFE0D0FF);
            Money.centered(g, f, String.format("%,d / %,d", filled, total), px + 140, py + 76, 1.0f, 0xFFFFFFFF);
            Money.centered(g, f, "counted", px + 140, py + 88, 1.0f, 0xFFE0D0FF);

            int bar = pw - 20;
            g.fill(px + 10, py + 134, px + 10 + bar, py + 144, 0xFF222233);
            g.fillGradient(px + 10, py + 134, px + 10 + (int) (bar * Math.min(1.0, total == 0 ? 0 : filled / (double) total)), py + 144, 0xFFC9A6FF, 0xFF8A5CF5);
            Money.centered(g, f, "HOLD RIGHT CLICK = build fast (reach 5)", px + pw / 2, py + 150, 1.0f, 0xFFB388FF);
            Money.centered(g, f, "Fill the top layer = done!", px + pw / 2, py + 161, 1.0f, 0xFFE0D0FF);

            long intro = now - startAt;
            if (intro < 3800) {
                int a = (int) (255 * Math.min(1.0, (3800 - intro) / 900.0));
                Money.centered(g, f, "BUILD CHALLENGE", W / 2, H2 / 4, 3f, (a << 24) | 0xB388FF);
                Money.centered(g, f, donor + " paid you", W / 2, H2 / 4 + 32, 1.0f, (a << 24) | 0xFFFFFF);
                Money.drawCentered(g, f, amount, W / 2, H2 / 4 + 44, 2f, (a << 24) | 0xFFFFFF);
                Money.centered(g, f, "Build up and fill the TOP layer. A high block counts everything under it!", W / 2, H2 / 4 + 66, 1.0f, (a << 24) | 0xDDDDEE);
            }
        }
        if (doneAt != 0 && now - doneAt < 4000) {
            Money.centered(g, f, "BOX FILLED!", W / 2, H2 / 3, 4f, 0xFFB388FF);
            Fx.confetti(g, 0, 0, W, H2, now - doneAt, 90);
        }
    }
}
