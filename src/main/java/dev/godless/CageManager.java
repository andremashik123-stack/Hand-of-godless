package dev.godless;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashSet;
import java.util.Set;

/** Temporary unbreakable iron cages (Hell Chains on players). Original blocks are saved and restored. */
public final class CageManager extends SavedData {
    private final ListTag cages = new ListTag();
    private final Set<Long> prot = new HashSet<>();
    private boolean built;

    public static CageManager get(ServerLevel lv) {
        return lv.getDataStorage().computeIfAbsent(CageManager::load, CageManager::new, "godless_cages");
    }

    public static CageManager load(CompoundTag t) {
        CageManager c = new CageManager();
        c.cages.addAll(t.getList("cages", 10));
        return c;
    }

    @Override
    public CompoundTag save(CompoundTag t) { t.put("cages", cages); return t; }

    private void rebuild() {
        prot.clear();
        for (Tag x : cages) for (Tag b : ((CompoundTag) x).getList("blocks", 10)) prot.add(((CompoundTag) b).getLong("pos"));
        built = true;
    }

    public boolean isProtected(BlockPos p) {
        if (!built) rebuild();
        return prot.contains(p.asLong());
    }

    public void create(ServerLevel lv, BlockPos c, long expire) {
        ListTag blocks = new ListTag();
        for (int dx = -2; dx <= 2; dx++) for (int dy = -1; dy <= 3; dy++) for (int dz = -2; dz <= 2; dz++) {
            boolean shell = Math.abs(dx) == 2 || Math.abs(dz) == 2 || dy == -1 || dy == 3;
            if (!shell) continue;
            BlockPos bp = c.offset(dx, dy, dz);
            BlockState old = lv.getBlockState(bp);
            if (old.getDestroySpeed(lv, bp) < 0 || lv.getBlockEntity(bp) != null) continue;
            boolean floor = dy == -1;
            if (floor && old.isFaceSturdy(lv, bp, Direction.UP)) continue;
            CompoundTag e = new CompoundTag();
            e.putLong("pos", bp.asLong());
            e.put("state", NbtUtils.writeBlockState(old));
            blocks.add(e);
            lv.setBlock(bp, floor ? Blocks.IRON_BLOCK.defaultBlockState() : Blocks.IRON_BARS.defaultBlockState(), 3);
        }
        CompoundTag cg = new CompoundTag();
        cg.putLong("expire", expire);
        cg.put("blocks", blocks);
        cages.add(cg);
        rebuild();
        setDirty();
    }

    private void restore(ServerLevel lv, CompoundTag cg) {
        for (Tag b : cg.getList("blocks", 10)) {
            CompoundTag e = (CompoundTag) b;
            lv.setBlock(BlockPos.of(e.getLong("pos")),
                    NbtUtils.readBlockState(lv.holderLookup(Registries.BLOCK), e.getCompound("state")), 3);
        }
    }

    public void tick(ServerLevel lv) {
        long now = lv.getGameTime();
        boolean changed = false;
        for (int i = cages.size() - 1; i >= 0; i--) {
            CompoundTag cg = cages.getCompound(i);
            if (cg.getLong("expire") <= now) { restore(lv, cg); cages.remove(i); changed = true; }
        }
        if (changed) { rebuild(); setDirty(); }
    }

    public void releaseAll(ServerLevel lv) {
        for (int i = 0; i < cages.size(); i++) restore(lv, cages.getCompound(i));
        cages.clear();
        rebuild();
        setDirty();
    }
}
