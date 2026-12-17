package dev.godless;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The Godless Penitentiary: a 53x53, three-tier prison with 60 cells around a huge atrium,
 * built once (procedurally) inside the godless:prison dimension. Unbreakable for non-admins (see ServerEvents).
 */
public final class PrisonBuilder {
    public static final BlockPos ORIGIN = new BlockPos(0, 64, 0);
    private static final int H = 26;

    public static Vec3 dais() { return new Vec3(ORIGIN.getX() + 0.5, ORIGIN.getY() + 3, ORIGIN.getZ() + 0.5); }

    /** idx 0..59: tier (3) x side (4) x cell (5). */
    private static int[] cellXZ(int idx) {
        int tier = idx / 20, side = (idx % 20) / 5, cell = idx % 5;
        int s = -12 + 6 * cell, d = 22;
        int x, z;
        switch (side) {
            case 0 -> { x = s; z = d; }
            case 1 -> { x = s; z = -d; }
            case 2 -> { x = d; z = s; }
            default -> { x = -d; z = s; }
        }
        return new int[]{x, z, tier};
    }

    public static Vec3 cellCenter(int idx) {
        int[] c = cellXZ(idx);
        return new Vec3(ORIGIN.getX() + c[0] + 0.5, ORIGIN.getY() + 8 * c[2], ORIGIN.getZ() + c[1] + 0.5);
    }

    /** First empty cell, or a random one when all 60 are taken. */
    public static Vec3 freeCell(ServerLevel pl) {
        for (int i = 0; i < 60; i++) {
            Vec3 c = cellCenter(i);
            AABB box = new AABB(c.x - 2, c.y, c.z - 2, c.x + 2, c.y + 5, c.z + 2);
            if (pl.getEntitiesOfClass(LivingEntity.class, box).isEmpty()) return c;
        }
        return cellCenter(pl.random.nextInt(60));
    }

    public static void ensure(ServerLevel pl) {
        // keep the whole prison loaded so you can jail things from ANY dimension and prisoners never unload/vanish
        for (int cx = -2; cx <= 1; cx++) for (int cz = -2; cz <= 1; cz++) pl.setChunkForced(cx, cz, true);
        if (pl.getBlockState(ORIGIN.offset(0, -1, 0)).is(Blocks.CHISELED_POLISHED_BLACKSTONE)) return;
        build(pl);
    }

    private static void set(ServerLevel lv, int x, int y, int z, BlockState st) {
        lv.setBlock(ORIGIN.offset(x, y, z), st, 18); // 2 (sync) | 16 (no neighbour updates)
    }

    private static void build(ServerLevel lv) {
        BlockState wall = Blocks.DEEPSLATE_BRICKS.defaultBlockState();
        BlockState wall2 = Blocks.CRACKED_DEEPSLATE_BRICKS.defaultBlockState();
        BlockState floorA = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        BlockState floorB = Blocks.BLACKSTONE.defaultBlockState();
        BlockState roof = Blocks.DEEPSLATE_TILES.defaultBlockState();
        BlockState bars = Blocks.IRON_BARS.defaultBlockState();
        BlockState lamp = Blocks.SEA_LANTERN.defaultBlockState();
        BlockState hang = Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);
        BlockState hang2 = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);
        BlockState air = Blocks.AIR.defaultBlockState();
        int[] tierBase = {0, 8, 16};

        // floors, roof
        for (int x = -H; x <= H; x++) for (int z = -H; z <= H; z++) {
            boolean atrium = Math.abs(x) <= 15 && Math.abs(z) <= 15;
            set(lv, x, -1, z, ((x + z) & 1) == 0 ? floorA : floorB);
            if (!atrium) { set(lv, x, 7, z, floorA); set(lv, x, 15, z, floorA); }
            set(lv, x, 23, z, roof);
        }
        // outer walls
        for (int y = 0; y <= 22; y++) for (int i = -H; i <= H; i++) {
            BlockState w = ((i * 31 + y * 17) & 7) == 0 ? wall2 : wall;
            set(lv, H, y, i, w); set(lv, -H, y, i, w); set(lv, i, y, H, w); set(lv, i, y, -H, w);
        }
        // corner towers (solid)
        for (int sx = -1; sx <= 1; sx += 2) for (int sz = -1; sz <= 1; sz += 2)
            for (int a = 19; a <= 25; a++) for (int b = 19; b <= 25; b++) for (int y = 0; y <= 22; y++)
                set(lv, sx * a, y, sz * b, wall);

        // walkway railings (tiers 2 and 3)
        for (int t = 1; t < 3; t++) {
            int yb = tierBase[t];
            for (int i = -16; i <= 16; i++) for (int y = yb; y <= yb + 1; y++) {
                set(lv, i, y, 16, bars); set(lv, i, y, -16, bars); set(lv, 16, y, i, bars); set(lv, -16, y, i, bars);
            }
        }

        // cells: 4 sides x 3 tiers x 5 cells
        for (int tier = 0; tier < 3; tier++) {
            int yb = tierBase[tier];
            for (int side = 0; side < 4; side++) {
                for (int s = -15; s <= 15; s++) {
                    boolean divider = (s + 15) % 6 == 0;
                    for (int d = 19; d <= 25; d++) for (int y = yb; y <= yb + 6; y++) {
                        BlockState st = null;
                        if (divider || d == 25) st = wall;
                        else if (d == 19) st = bars;
                        if (st == null) continue;
                        int x, z;
                        switch (side) {
                            case 0 -> { x = s; z = d; }
                            case 1 -> { x = s; z = -d; }
                            case 2 -> { x = d; z = s; }
                            default -> { x = -d; z = s; }
                        }
                        set(lv, x, y, z, st);
                    }
                }
            }
            // lights in the cells
            for (int i = 0; i < 20; i++) {
                int[] c = cellXZ(tier * 20 + i);
                set(lv, c[0], yb + 6, c[1], hang);
                set(lv, c[0], yb, c[1], Blocks.GRAY_CARPET.defaultBlockState());
            }
            // walkway lanterns
            for (int s = -16; s <= 16; s += 4) {
                set(lv, s, yb + 6, 17, hang2); set(lv, s, yb + 6, -17, hang2);
                set(lv, 17, yb + 6, s, hang2); set(lv, -17, yb + 6, s, hang2);
            }
        }

        // atrium: dais, pillars, chandelier, ceiling lights
        for (int layer = 0; layer < 3; layer++) {
            int r = 4 - layer;
            for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++)
                set(lv, x, layer, z, layer == 2 ? Blocks.POLISHED_BLACKSTONE.defaultBlockState() : floorA);
        }
        for (int sx = -1; sx <= 1; sx += 2) for (int sz = -1; sz <= 1; sz += 2)
            for (int y = 0; y <= 22; y++) set(lv, sx * 8, y, sz * 8, y % 6 == 5 ? lamp : Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState());
        for (int y = 12; y <= 22; y++) set(lv, 0, y, 0, Blocks.CHAIN.defaultBlockState());
        set(lv, 0, 11, 0, hang);
        for (int x = -12; x <= 12; x += 6) for (int z = -12; z <= 12; z += 6) set(lv, x, 23, z, lamp);
        // keep the dais clear of the chain
        set(lv, 0, 3, 0, air);
        set(lv, 0, -1, 0, Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState()); // "already built" marker
    }
}
