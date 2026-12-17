package dev.godless;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;

import java.util.*;

/** Mind-controlled mobs and shadow clones. */
public final class AllyManager {
    public record AllyInfo(UUID owner, long expire, boolean isClone) { }
    public static final Map<UUID, AllyInfo> ALLIES = new HashMap<>();
    /** Mobs frozen in time (NoAI) until the given game time. */
    public static final Map<UUID, Long> FROZEN = new HashMap<>();

    public static void tick(MinecraftServer s) {
        Iterator<Map.Entry<UUID, Long>> fi = FROZEN.entrySet().iterator();
        while (fi.hasNext()) {
            Map.Entry<UUID, Long> fe = fi.next();
            Entity fe2 = null;
            ServerLevel fl = null;
            for (ServerLevel l : s.getAllLevels()) {
                fe2 = l.getEntity(fe.getKey());
                if (fe2 != null) { fl = l; break; }
            }
            if (fe2 == null || !fe2.isAlive()) { fi.remove(); continue; }
            if (fl.getGameTime() >= fe.getValue()) { if (fe2 instanceof Mob fm) fm.setNoAi(false); fi.remove(); }
        }
        Iterator<Map.Entry<UUID, AllyInfo>> it = ALLIES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, AllyInfo> en = it.next();
            AllyInfo a = en.getValue();
            Entity e = null;
            ServerLevel where = null;
            for (ServerLevel l : s.getAllLevels()) {
                e = l.getEntity(en.getKey());
                if (e != null) { where = l; break; }
            }
            if (e == null || !e.isAlive()) { it.remove(); continue; }
            if (where.getGameTime() >= a.expire()) {
                if (a.isClone()) e.discard();
                it.remove();
                continue;
            }
            if (e instanceof Mob m) {
                LivingEntity cur = m.getTarget();
                if (cur != null && (cur.getUUID().equals(a.owner()) || ALLIES.containsKey(cur.getUUID()))) m.setTarget(null);
                if (m.getTarget() == null) {
                    Mob best = null;
                    double bd = Double.MAX_VALUE;
                    for (Mob c : where.getEntitiesOfClass(Mob.class, m.getBoundingBox().inflate(16),
                            x -> x != m && x instanceof Enemy && !ALLIES.containsKey(x.getUUID()))) {
                        double d = c.distanceToSqr(m);
                        if (d < bd) { bd = d; best = c; }
                    }
                    if (best != null) m.setTarget(best);
                }
            }
        }
    }
}
