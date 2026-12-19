package com.paymod;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;

/** Reads blocks around the player from the client's loaded world. No interaction, nothing sent to the server. */
public final class Scan {
    public static final class Result {
        public final Map<String, int[]> census = new HashMap<>(); // id -> {count, mature}
        public final List<String> containers = new ArrayList<>();
        public int dryFarmland, farmland, crops, matureCrops;
        public String where = "";

        public String text() {
            StringBuilder sb = new StringBuilder("Scan around " + where + "\n");
            sb.append("farmland: ").append(farmland).append(" (dry: ").append(dryFarmland).append("), crops with an age: ")
              .append(crops).append(" (fully grown: ").append(matureCrops).append(")\n");
            sb.append("blocks (count[/fully grown]):\n");
            census.entrySet().stream().sorted((a, b) -> b.getValue()[0] - a.getValue()[0]).limit(40).forEach(e -> {
                sb.append("  ").append(e.getKey()).append(": ").append(e.getValue()[0]);
                if (e.getValue()[1] > 0) sb.append(" / ").append(e.getValue()[1]).append(" grown");
                sb.append('\n');
            });
            sb.append("containers you can open (x y z id):\n");
            containers.stream().limit(40).forEach(c -> sb.append("  ").append(c).append('\n'));
            return sb.toString();
        }
    }

    private static final Set<String> BORING = Set.of("air", "cave_air", "void_air", "stone", "deepslate", "dirt", "grass_block",
        "netherrack", "cobblestone", "short_grass", "tall_grass", "bedrock", "andesite", "diorite", "granite", "gravel", "sand", "tuff");

    private Scan() {}

    public static Result run(int radius) {
        Minecraft mc = Minecraft.getInstance();
        Result r = new Result();
        var p = mc.player;
        var lvl = mc.level;
        if (p == null || lvl == null) return r;
        int rad = Math.max(4, Math.min(24, radius));
        int ry = Math.min(rad, 12);
        BlockPos c = p.blockPosition();
        r.where = c.getX() + " " + c.getY() + " " + c.getZ() + " radius " + rad;
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        for (int dx = -rad; dx <= rad; dx++)
            for (int dy = -ry; dy <= ry; dy++)
                for (int dz = -rad; dz <= rad; dz++) {
                    mp.set(c.getX() + dx, c.getY() + dy, c.getZ() + dz);
                    BlockState st = lvl.getBlockState(mp);
                    if (st.isAir()) continue;
                    String id = BuiltInRegistries.BLOCK.getKey(st.getBlock()).getPath();
                    if (BORING.contains(id)) continue;
                    int[] e = r.census.computeIfAbsent(id, k -> new int[2]);
                    e[0]++;
                    for (Property<?> prop : st.getProperties()) {
                        if (!(prop instanceof IntegerProperty ip)) continue;
                        if (ip.getName().equals("age") && !id.equals("fire")) {
                            int max = Collections.max(ip.getPossibleValues());
                            r.crops++;
                            if (st.getValue(ip) >= max) { e[1]++; r.matureCrops++; }
                        } else if (ip.getName().equals("moisture")) {
                            r.farmland++;
                            if (st.getValue(ip) == 0) r.dryFarmland++;
                        }
                    }
                    if (id.contains("chest") || id.equals("barrel") || id.endsWith("shulker_box"))
                        r.containers.add(mp.getX() + " " + mp.getY() + " " + mp.getZ() + " " + id);
                }
        return r;
    }
}
