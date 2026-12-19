package com.paymod;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Claudity's body in the real world: a client-side-only Allay (a little glowing spirit) that floats next to you.
 * Nobody else on the server can see it and the server never hears about it.
 * Everything that touches the game's internals goes through reflection so a mismatch can never crash the game:
 * if it can't be built, the on-screen version of Claudity is used instead.
 */
public final class PetBody {
    private static Entity e;
    private static Object levelOf;
    private static boolean failed;
    private static int tries, idCounter;
    private static double fx, fy, fz;   // smoothed follow position
    private static boolean inited;
    private static boolean glowOn;

    private PetBody() {}

    public static boolean working() { return e != null && !e.isRemoved(); }

    private static Object invoke(Object target, String name, Object... args) throws Exception {
        for (Method m : target.getClass().getMethods()) {
            if (!m.getName().equals(name) || m.getParameterCount() != args.length) continue;
            Class<?>[] pt = m.getParameterTypes();
            boolean ok = true;
            for (int i = 0; i < pt.length; i++) {
                if (args[i] == null) continue;
                Class<?> want = pt[i];
                if (want.isPrimitive()) continue;
                if (!want.isInstance(args[i])) { ok = false; break; }
            }
            if (ok) { m.setAccessible(true); return m.invoke(target, args); }
        }
        throw new NoSuchMethodException(name);
    }

    private static void setField(Object o, String name, Object v) {
        try {
            for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass()) {
                try {
                    Field f = c.getDeclaredField(name);
                    f.setAccessible(true);
                    f.set(o, v);
                    return;
                } catch (NoSuchFieldException ignored) {}
            }
        } catch (Exception ignored) {}
    }

    /** Finds an entity type by name through the game's registry (all reflection, so it can never fail to compile). */
    private static Object findType(String path) throws Exception {
        Class<?> reg = Class.forName("net.minecraft.core.registries.BuiltInRegistries");
        Object registry = reg.getField("ENTITY_TYPE").get(null);
        Method getKey = null;
        for (Method m : registry.getClass().getMethods())
            if (m.getName().equals("getKey") && m.getParameterCount() == 1) { getKey = m; break; }
        if (getKey == null) throw new IllegalStateException("registry has no getKey");
        for (Object t : (Iterable<?>) registry) {
            Object id = getKey.invoke(registry, t);
            if (id != null && id.toString().endsWith(":" + path)) return t;
        }
        throw new IllegalStateException("entity type not found: " + path);
    }

    private static Entity create(Minecraft mc) throws Exception {
        Object type = findType("allay");
        Object level = mc.level;
        for (Method m : type.getClass().getMethods()) {
            if (!m.getName().equals("create")) continue;
            Class<?>[] pt = m.getParameterTypes();
            try {
                if (pt.length == 2 && pt[0].isInstance(level) && pt[1].isEnum()) {
                    Object reason = null;
                    for (Object c : pt[1].getEnumConstants()) if (c.toString().equals("COMMAND")) reason = c;
                    if (reason == null) reason = pt[1].getEnumConstants()[0];
                    Object r = m.invoke(type, level, reason);
                    if (r instanceof Entity en) return en;
                }
                if (pt.length == 1 && pt[0].isInstance(level)) {
                    Object r = m.invoke(type, level);
                    if (r instanceof Entity en) return en;
                }
            } catch (Exception ignored) {}
        }
        throw new IllegalStateException("could not create the entity");
    }

    private static void spawn(Minecraft mc) throws Exception {
        Entity en = create(mc);
        en.setNoGravity(true);
        en.noPhysics = true;
        en.setSilent(true);
        en.setId(-1_000_000 - (idCounter++ % 1000));
        en.setCustomName(Component.literal("Claudity").withStyle(net.minecraft.ChatFormatting.AQUA));
        en.setCustomNameVisible(true);
        Vec3 p = mc.player.position();
        en.setPos(p.x + 1, p.y + 1.6, p.z);
        // add to the client world
        boolean added = false;
        for (String n : new String[] {"addEntity", "addFreshEntity"}) {
            try { invoke(mc.level, n, en); added = true; break; } catch (NoSuchMethodException ignored) {}
        }
        if (!added) throw new IllegalStateException("no way to add the entity to the level");
        e = en;
        levelOf = mc.level;
        inited = false;
        Dbg.log("Claudity body spawned");
    }

    private static void remove() {
        if (e != null) { try { e.discard(); } catch (Throwable ignored) {} }
        e = null;
        inited = false;
    }

    public static void reset() { remove(); failed = false; tries = 0; }

    /** Every client tick. */
    public static void tick(Minecraft mc) {
        if (!Config.d.claudityOn || !Config.d.petVisible || !Config.d.petFollows || mc.player == null || mc.level == null) {
            if (e != null) remove();
            return;
        }
        if (e != null && (levelOf != mc.level || e.isRemoved())) remove();   // changed world / got removed
        if (e == null) {
            if (failed || tries > 3) return;
            try { spawn(mc); }
            catch (Throwable t) {
                tries++;
                Dbg.log("Claudity body failed: " + t);
                if (tries > 3) { failed = true; Dbg.chat("§7[Utilities] Claudity's 3D body isn't available on this version, so he stays on your screen instead."); }
                return;
            }
        }
        try { follow(mc); }
        catch (Throwable t) { Dbg.log("follow failed: " + t); remove(); failed = true; }
    }

    private static void follow(Minecraft mc) {
        var pl = mc.player;
        double t = System.currentTimeMillis() / 1000.0;
        double yaw = Math.toRadians(pl.getYRot());
        // to the right of the player and a bit behind, floating up and down
        double rx = -Math.cos(yaw), rz = -Math.sin(yaw);       // player's right
        double fxv = -Math.sin(yaw), fzv = Math.cos(yaw);      // player's forward
        double hop = Pet.hop() * 0.9;
        double tx = pl.getX() + rx * 1.15 - fxv * 0.35;
        double ty = pl.getY() + pl.getBbHeight() * 0.95 + Math.sin(t * 2.1) * 0.12 + hop;
        double tz = pl.getZ() + rz * 1.15 - fzv * 0.35;
        if (!inited) { fx = tx; fy = ty; fz = tz; inited = true; }
        double d = Math.sqrt((tx - fx) * (tx - fx) + (ty - fy) * (ty - fy) + (tz - fz) * (tz - fz));
        if (d > 12) { fx = tx; fy = ty; fz = tz; }                       // you teleported (pay games!): snap with you
        else { double k = 0.22; fx += (tx - fx) * k; fy += (ty - fy) * k; fz += (tz - fz) * k; }

        e.xo = e.getX(); e.yo = e.getY(); e.zo = e.getZ();
        e.setPos(fx, fy, fz);
        float yawDeg = pl.getYRot();
        e.setYRot(yawDeg);
        e.yRotO = yawDeg;
        e.setXRot(pl.getXRot() * 0.5f);
        e.xRotO = pl.getXRot() * 0.5f;
        try { e.setYHeadRot(yawDeg); } catch (Throwable ignored) {}
        setField(e, "yBodyRot", yawDeg);
        setField(e, "yBodyRotO", yawDeg);
        setField(e, "yHeadRotO", yawDeg);

        boolean glow = Pet.transformed();
        if (glow != glowOn) { glowOn = glow; try { e.setGlowingTag(glow); } catch (Throwable ignored) {} }
    }
}
