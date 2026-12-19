package com.paymod;

import java.util.*;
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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * $100M = fill a 50-tall, 15-radius cone high in the sky with amethyst. 100% client side:
 * the server never hears about the movement or the blocks, so for the server you stay where you were.
 */
public final class BuildGame {
    public static boolean active = false;

    private static final int R = 15, H = 50, BASE_Y = 190;
    private static final BlockState AMETHYST = Blocks.AMETHYST_BLOCK.defaultBlockState();
    /** Purple glass if this version still has it under a known name, otherwise any glass. */
    private static final Block GLASS_BLOCK = findGlass();
    private static final BlockState GLASS = GLASS_BLOCK.defaultBlockState();

    private static Block findGlass() {
        for (String want : new String[] {"purple_stained_glass", "purple_glass", "glass"})
            for (Block b : BuiltInRegistries.BLOCK)
                if (BuiltInRegistries.BLOCK.getKey(b).getPath().equals(want)) return b;
        return Blocks.STONE;
    }

    private static long[] interior = new long[0], shell = new long[0];
    private static final Set<Long> interiorSet = new HashSet<>();
    private static int filled, total, cx, cz, tickN;
    private static double sx, sy, sz, lx, ly, lz;
    private static float syaw, spitch;
    private static ItemStack[] savedInv;
    private static long startAt, doneAt;
    private static String donor = "";
    private static long amount;

    private BuildGame() {}

    private static boolean at(boolean[][][] a, int y, int dx, int dz) {
        return y >= 0 && y < H && dx >= 0 && dx <= 2 * R && dz >= 0 && dz <= 2 * R && a[y][dx][dz];
    }

    /** Returns false if it could not start. */
    public static boolean begin(String user, long amt) {
        Minecraft mc = Minecraft.getInstance();
        var p = mc.player;
        var lvl = mc.level;
        if (p == null || lvl == null || active) return false;
        if (!PacketGate.hooked) {
            Pet.say("I can't start the build game safely (the movement block isn't active), so I skipped it. Tell Claude it's broken.", "sad");
            return false;
        }
        sx = p.getX(); sy = p.getY(); sz = p.getZ();
        syaw = p.getYRot(); spitch = p.getXRot();
        Inventory inv = p.getInventory();
        savedInv = new ItemStack[inv.getContainerSize()];
        for (int i = 0; i < savedInv.length; i++) savedInv[i] = inv.getItem(i).copy();
        cx = p.getBlockX();
        cz = p.getBlockZ();

        boolean[][][] in = new boolean[H][2 * R + 1][2 * R + 1];
        for (int y = 0; y < H; y++) {
            double r = R * (1.0 - y / (double) H);
            for (int dx = -R; dx <= R; dx++)
                for (int dz = -R; dz <= R; dz++) in[y][dx + R][dz + R] = dx * dx + dz * dz <= r * r;
        }
        List<Long> inter = new ArrayList<>(), sh = new ArrayList<>();
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        for (int y = 0; y < H; y++)
            for (int dx = -R; dx <= R; dx++)
                for (int dz = -R; dz <= R; dz++) {
                    int ix = dx + R, iz = dz + R;
                    if (!in[y][ix][iz]) continue;
                    boolean edge = !at(in, y - 1, ix, iz) || !at(in, y + 1, ix, iz) || !at(in, y, ix - 1, iz)
                        || !at(in, y, ix + 1, iz) || !at(in, y, ix, iz - 1) || !at(in, y, ix, iz + 1);
                    int wx = cx + dx, wy = BASE_Y + y, wz = cz + dz;
                    mp.set(wx, wy, wz);
                    boolean air = lvl.getBlockState(mp).isAir();
                    if (edge) {
                        if (air) { lvl.setBlock(mp, GLASS, 3); sh.add(BlockPos.asLong(wx, wy, wz)); }
                    } else if (air) inter.add(BlockPos.asLong(wx, wy, wz));
                }
        interior = inter.stream().mapToLong(Long::longValue).toArray();
        shell = sh.stream().mapToLong(Long::longValue).toArray();
        interiorSet.clear();
        interiorSet.addAll(inter);
        total = interior.length;
        filled = 0;

        // from here on the server hears nothing about where we are or what we do
        PacketGate.block = true;
        p.setPos(cx + 0.5, BASE_Y + 8, cz + 0.5);
        p.xo = p.getX(); p.yo = p.getY(); p.zo = p.getZ();
        p.setDeltaMovement(Vec3.ZERO);
        p.setNoGravity(true);
        p.noPhysics = true;
        p.resetFallDistance();
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.AMETHYST_BLOCK, 64));
        lx = p.getX(); ly = p.getY(); lz = p.getZ();

        donor = user;
        amount = amt;
        startAt = System.currentTimeMillis();
        doneAt = 0;
        tickN = 0;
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
            for (int dx = -R - 22; dx <= R + 22; dx++)
                for (int y = BASE_Y - 14; y <= BASE_Y + H + 26; y++)
                    for (int dz = -R - 22; dz <= R + 22; dz++) {
                        mp.set(cx + dx, y, cz + dz);
                        BlockState st = lvl.getBlockState(mp);
                        if (st.is(Blocks.AMETHYST_BLOCK) || st.is(GLASS_BLOCK))
                            lvl.setBlock(mp, Blocks.AIR.defaultBlockState(), 3);
                    }
        }
        if (p != null) {
            p.setNoGravity(false);
            p.noPhysics = false;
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
        interior = new long[0];
        shell = new long[0];
        interiorSet.clear();
        savedInv = null;
        if (success) {
            doneAt = System.currentTimeMillis();
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.PLAYER_LEVELUP, 1f));
        }
        PayGames.ended(success);
    }

    /** END of every client tick: flight, fast placing, progress. */
    public static void tick(Minecraft mc) {
        if (!active) return;
        var p = mc.player;
        var lvl = mc.level;
        if (p == null || lvl == null) { PacketGate.block = false; active = false; PayGames.ended(false); return; }
        if (p.distanceToSqr(lx, ly, lz) > 36) { end(false, false); return; } // the server moved us: give up safely

        var o = mc.options;
        // free flight
        double rad = Math.toRadians(p.getYRot());
        double fx = -Math.sin(rad), fz = Math.cos(rad);
        double mx = 0, mz = 0, my = 0;
        if (o.keyUp.isDown()) { mx += fx; mz += fz; }
        if (o.keyDown.isDown()) { mx -= fx; mz -= fz; }
        if (o.keyLeft.isDown()) { mx += fz; mz -= fx; }
        if (o.keyRight.isDown()) { mx -= fz; mz += fx; }
        if (o.keyJump.isDown()) my += 1;
        if (o.keyShift.isDown()) my -= 1;
        double len = Math.sqrt(mx * mx + mz * mz);
        if (len > 1e-4) { mx /= len; mz /= len; }
        double sp = o.keySprint.isDown() ? 1.4 : 0.6;
        p.setNoGravity(true);
        p.setDeltaMovement(mx * sp, my * sp * 0.8, mz * sp);
        p.resetFallDistance();

        // always have a full stack
        ItemStack held = p.getMainHandItem();
        if (!held.is(Items.AMETHYST_BLOCK) || held.getCount() < 32)
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.AMETHYST_BLOCK, 64));

        // stay near the cone
        double nx = Math.max(cx + 0.5 - (R + 12), Math.min(cx + 0.5 + (R + 12), p.getX()));
        double ny = Math.max(BASE_Y - 4, Math.min(BASE_Y + H + 12, p.getY()));
        double nz = Math.max(cz + 0.5 - (R + 12), Math.min(cz + 0.5 + (R + 12), p.getZ()));
        if (nx != p.getX() || ny != p.getY() || nz != p.getZ()) p.setPos(nx, ny, nz);

        // SUPER FAST PLACING: hold right click = a big paint ball (radius 4) fills everything where you look
        if (o.keyUse.isDown() && mc.gui.screen() == null) {
            Vec3 eye = p.getEyePosition();
            Vec3 look = p.getLookAngle();
            double dist = 9.0;
            for (double d = 1.0; d <= 9.0; d += 0.5) {
                Vec3 q = eye.add(look.scale(d));
                if (lvl.getBlockState(BlockPos.containing(q)).is(GLASS_BLOCK)) { dist = d; break; }
            }
            Vec3 c = eye.add(look.scale(dist));
            int bx = (int) Math.floor(c.x), by = (int) Math.floor(c.y), bz = (int) Math.floor(c.z);
            BlockPos.MutableBlockPos mp2 = new BlockPos.MutableBlockPos();
            int placed = 0;
            for (int dx = -4; dx <= 4; dx++)
                for (int dy = -4; dy <= 4; dy++)
                    for (int dz = -4; dz <= 4; dz++) {
                        if (dx * dx + dy * dy + dz * dz > 17) continue;
                        mp2.set(bx + dx, by + dy, bz + dz);
                        if (interiorSet.contains(mp2.asLong()) && lvl.getBlockState(mp2).isAir()) {
                            lvl.setBlock(mp2, AMETHYST, 3);
                            placed++;
                        }
                    }
            if (placed > 0 && tickN % 2 == 0)
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_PLACE, 0.9f + (tickN % 5) * 0.05f));
        }

        if (tickN++ % 5 == 0) {
            BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
            int n = 0;
            for (long k : interior) {
                mp.set(BlockPos.getX(k), BlockPos.getY(k), BlockPos.getZ(k));
                if (lvl.getBlockState(mp).is(Blocks.AMETHYST_BLOCK)) n++;
            }
            filled = n;
            if (total > 0 && filled * 100L >= total * 99L) { end(true, true); return; }
        }
        lx = p.getX(); ly = p.getY(); lz = p.getZ();
    }

    // ------------------------------------------------------------------ drawing

    private static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h, int border) {
        g.fill(x - 2, y - 2, x + w + 2, y + h + 2, border);
        g.fillGradient(x, y, x + w, y + h, 0xE0201838, 0xE00A0614);
        g.fill(x, y, x + w, y + 1, 0x40FFFFFF);
    }

    public static void drawIcon(GuiGraphicsExtractor g, int x, int y) {
        Font f = Minecraft.getInstance().font;
        panel(g, x, y, 128, 44, 0xFFB388FF);
        g.pose().pushMatrix();
        g.pose().translate(x + 8, y + 8);
        g.pose().scale(1.8f, 1.8f);
        g.item(new ItemStack(Items.AMETHYST_BLOCK), 0, 0);
        g.pose().popMatrix();
        Money.text(g, f, "$100M", x + 46, y + 7, 1.3f, Money.GREEN);
        g.text(f, "= fill the sky", x + 46, y + 21, 0xFFFFFFFF, true);
        g.text(f, "cone", x + 46, y + 31, 0xFFFFFFFF, true);
    }

    public static void render(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        Font f = mc.font;
        long now = System.currentTimeMillis();
        int W = g.guiWidth(), H2 = g.guiHeight();

        if (active) {
            int pw = 176, ph = 150, px = W - pw - 12, py = H2 / 2 - ph / 2;
            panel(g, px, py, pw, ph, 0xFFB388FF);
            Money.centered(g, f, "BUILD CHALLENGE", px + pw / 2, py + 8, 1.2f, 0xFFB388FF);
            g.pose().pushMatrix();
            g.pose().translate(px + pw / 2f - 24, py + 24);
            g.pose().scale(3f, 3f);
            g.item(new ItemStack(Items.AMETHYST_BLOCK), 0, 0);
            g.pose().popMatrix();
            int pct = total == 0 ? 0 : (int) Math.min(100, filled * 100L / total);
            int bw = pw - 20;
            g.fill(px + 10, py + 80, px + 10 + bw, py + 92, 0xFF222233);
            g.fillGradient(px + 10, py + 80, px + 10 + (int) (bw * Math.min(1.0, total == 0 ? 0 : filled / (double) total)), py + 92, 0xFFC9A6FF, 0xFF8A5CF5);
            Money.centered(g, f, pct + "%", px + pw / 2, py + 98, 1.6f, 0xFFFFFFFF);
            g.centeredText(f, String.format("%,d / %,d blocks", filled, total), px + pw / 2, py + 118, 0xFFCCCCDD);
            g.centeredText(f, "HOLD RIGHT CLICK = paint blocks fast", px + pw / 2, py + 130, 0xFFB388FF);
            g.centeredText(f, "WASD fly, Space up, Shift down, Ctrl fast", px + pw / 2, py + 140, 0xFF9999BB);

            long intro = now - startAt;
            if (intro < 3500) {
                int a = (int) (255 * Math.min(1.0, (3500 - intro) / 900.0));
                Money.centered(g, f, "BUILD CHALLENGE", W / 2, H2 / 4, 3f, (a << 24) | 0xB388FF);
                g.centeredText(f, donor + " paid you", W / 2, H2 / 4 + 32, (a << 24) | 0xFFFFFF);
                Money.drawCentered(g, f, amount, W / 2, H2 / 4 + 44, 2f, (a << 24) | 0xFFFFFF);
                g.centeredText(f, "You are inside the cone. Hold right click and fill it!", W / 2, H2 / 4 + 66, (a << 24) | 0xDDDDEE);
            }
        }
        if (doneAt != 0 && now - doneAt < 4000)
            Money.centered(g, f, "CONE FILLED!", W / 2, H2 / 3, 4f, 0xFFB388FF);
    }
}
