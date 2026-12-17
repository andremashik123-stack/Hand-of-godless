package dev.godless;

import net.minecraft.advancements.Advancement;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.enchantment.FrostWalkerEnchantment;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Vector3f;

import java.util.*;

/** Infrastructure + hold-powers + passive states. The 3 abilities of every power live in Abilities. */
public final class PowerHandler {
    static final Map<UUID, boolean[]> HELD = new HashMap<>();
    static final boolean[] NONE = new boolean[3];
    static final Map<UUID, UUID> GRABBED = new HashMap<>();
    static final Map<UUID, Long> PORTAL_CD = new HashMap<>();
    static final Map<UUID, List<UUID>> CUFFED = new HashMap<>();
    static final UUID GIANT = UUID.fromString("5f1c1b1e-3c1d-4a62-9d0f-0a3b4c5d6e7f");
    static final List<ResourceKey<Biome>> BIOMES = List.of(Biomes.DESERT, Biomes.SNOWY_PLAINS, Biomes.JUNGLE,
            Biomes.NETHER_WASTES, Biomes.THE_END, Biomes.MUSHROOM_FIELDS, Biomes.DEEP_DARK, Biomes.PLAINS);
    public static final String PRISONER_TAG = "godless_prisoner";
    public static final ResourceKey<Level> PRISON_DIM = ResourceKey.create(Registries.DIMENSION, new ResourceLocation(GodlessMod.MODID, "prison"));

    // ------------------------------------------------------------------ plumbing

    public static void forget(ServerPlayer p) { HELD.remove(p.getUUID()); GRABBED.remove(p.getUUID()); releaseCuffs(p); }

    public static void select(ServerPlayer p, int idx) {
        if (idx < 0 || idx >= Power.values().length) return;
        if (!PowerData.unlocked(p, Power.values()[idx])) return;
        PowerData.tag(p).putInt("sel", idx);
        PowerData.sync(p);
    }

    public static void tryUnlock(ServerPlayer p, int idx) {
        if (idx < 0 || idx >= Power.values().length) return;
        Power pw = Power.values()[idx];
        if (PowerData.unlocked(p, pw)) return;
        int cost = GodlessConfig.UNLOCK_LEVELS.get();
        if (p.experienceLevel < cost) {
            p.displayClientMessage(Component.translatable("msg.godless.need_levels", cost), true);
            return;
        }
        p.giveExperienceLevels(-cost);
        PowerData.unlock(p, pw);
        grant(p, "root");
        grant(p, pw.id());
        if (PowerData.mask(p) == (1 << Power.values().length) - 1) grant(p, "master");
        PowerData.tag(p).putInt("sel", idx);
        PowerData.sync(p);
    }

    public static void upgrade(ServerPlayer p, int idx) {
        if (idx < 0 || idx >= Power.values().length) return;
        Power pw = Power.values()[idx];
        if (!PowerData.unlocked(p, pw)) return;
        int r = PowerData.rank(p, pw);
        if (r >= 3) return;
        int cost = GodlessConfig.UNLOCK_LEVELS.get() * r;
        if (!PowerData.free(p)) {
            if (p.experienceLevel < cost) { p.displayClientMessage(Component.translatable("msg.godless.need_levels", cost), true); return; }
            p.giveExperienceLevels(-cost);
        }
        PowerData.setRank(p, pw, r + 1);
        PowerData.sync(p);
    }

    static void grant(ServerPlayer p, String path) {
        Advancement adv = p.server.getAdvancements().getAdvancement(new ResourceLocation(GodlessMod.MODID, path));
        if (adv != null) p.getAdvancements().award(adv, "x");
    }

    static boolean canUse(ServerPlayer p, Power pw) {
        return pw != null && PowerData.unlocked(p, pw) && !GodlessConfig.DISABLED.get().contains(pw.id());
    }

    static boolean spend(ServerPlayer p, float amt) {
        if (PowerData.free(p)) return true;
        float e = PowerData.energy(p);
        if (e < amt) return false;
        PowerData.setEnergy(p, e - amt);
        return true;
    }

    /** Spend energy and play the generic cast sigil under the caster. */
    static boolean use(ServerPlayer p, float cost) {
        if (!spend(p, cost)) return false;
        cast(p, PowerData.selected(p));
        return true;
    }

    /** Power-specific cast signature (see FxPresets). */
    static void cast(ServerPlayer p, Power pw) {
        if (pw != null) FxPresets.cast(p.serverLevel(), pw, p.position(), 1f);
    }

    /** Rank multiplier: x1.0 / x1.5 / x2.0 */
    static double m(ServerPlayer p, Power pw) { return 1.0 + 0.5 * (PowerData.rank(p, pw) - 1); }

    public static void setHeld(ServerPlayer p, int key, boolean down) {
        if (key < 0 || key > 2) return;
        boolean[] h = HELD.computeIfAbsent(p.getUUID(), k -> new boolean[3]);
        boolean was = h[key];
        h[key] = down;
        if (down && !was) {
            Power pw = PowerData.selected(p);
            if (canUse(p, pw)) PowerAbilities.run(p, pw, key);
        }
    }

    // ------------------------------------------------------------------ helpers

    static LivingEntity target(ServerPlayer p, double range) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle(), end = eye.add(look.scale(range));
        AABB box = p.getBoundingBox().expandTowards(look.scale(range)).inflate(1);
        EntityHitResult r = ProjectileUtil.getEntityHitResult(p.level(), p, eye, end, box,
                e -> e instanceof LivingEntity && e.isPickable() && !e.isSpectator());
        if (r == null) return null;
        LivingEntity le = (LivingEntity) r.getEntity();
        if (le instanceof Player && !GodlessConfig.ALLOW_ON_PLAYERS.get()) return null;
        return le;
    }

    static BlockHitResult look(ServerPlayer p, double range) {
        Vec3 eye = p.getEyePosition();
        return p.level().clip(new ClipContext(eye, eye.add(p.getLookAngle().scale(range)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
    }

    static Vec3 aim(ServerPlayer p, double range) {
        BlockHitResult h = look(p, range);
        return h.getType() == HitResult.Type.BLOCK ? h.getLocation() : p.getEyePosition().add(p.getLookAngle().scale(range));
    }

    static void particles(ServerLevel lv, ParticleOptions o, Vec3 at, int n, double spread, double speed) {
        lv.sendParticles(o, at.x, at.y, at.z, n, spread, spread, spread, speed);
    }

    static void sound(ServerLevel lv, Vec3 at, SoundEvent s, float vol, float pitch) {
        lv.playSound(null, at.x, at.y, at.z, s, SoundSource.PLAYERS, vol, pitch);
    }

    static void ring(ServerLevel lv, ParticleOptions o, Vec3 c, double r, int n) {
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n;
            lv.sendParticles(o, c.x + Math.cos(a) * r, c.y, c.z + Math.sin(a) * r, 1, 0, 0, 0, 0);
        }
    }

    static void spiral(ServerLevel lv, ParticleOptions o, Vec3 c, double r, double h, int turns, int n) {
        for (int i = 0; i < n; i++) {
            double t = i / (double) n, a = t * turns * Math.PI * 2, rr = r * (1 - t * 0.6);
            lv.sendParticles(o, c.x + Math.cos(a) * rr, c.y + t * h, c.z + Math.sin(a) * rr, 1, 0, 0, 0, 0);
        }
    }

    static void knock(Entity e, Vec3 from, double strength, double up) {
        Vec3 d = e.position().subtract(from);
        d = new Vec3(d.x, 0, d.z);
        if (d.lengthSqr() < 1e-4) d = new Vec3(0, 0, 1);
        d = d.normalize().scale(strength);
        e.setDeltaMovement(d.x, up, d.z);
        e.hurtMarked = true;
    }

    static void erase(ServerLevel lv, LivingEntity e) {
        if (e instanceof Player) e.hurt(lv.damageSources().genericKill(), Float.MAX_VALUE);
        else e.discard();
    }

    static void matterFx(ServerLevel lv, LivingEntity e) {
        Vec3 c = e.position().add(0, e.getBbHeight() / 2, 0);
        lv.sendParticles(ParticleTypes.ASH, c.x, c.y, c.z, 120, e.getBbWidth() / 2, e.getBbHeight() / 2, e.getBbWidth() / 2, 0.08);
        lv.sendParticles(ParticleTypes.POOF, c.x, c.y, c.z, 25, e.getBbWidth() / 2, e.getBbHeight() / 2, e.getBbWidth() / 2, 0.05);
        sound(lv, c, SoundEvents.SOUL_ESCAPE, 1f, 0.8f);
    }

    static boolean world() { return GodlessConfig.MODIFY_WORLD.get(); }

    /** Teleport any entity (also across dimensions). Returns the new instance, or null on failure. */
    static Entity tp(Entity e, ServerLevel to, Vec3 pos) {
        if (e instanceof ServerPlayer sp) {
            sp.teleportTo(to, pos.x, pos.y, pos.z, sp.getYRot(), sp.getXRot());
            sound(to, pos, SoundEvents.ENDERMAN_TELEPORT, 0.7f, 1f);
            return sp;
        }
        Entity r = e;
        if (e.level() != to) {
            r = e.changeDimension(to);
            if (r == null) return null;
        }
        r.moveTo(pos.x, pos.y, pos.z);
        r.setDeltaMovement(Vec3.ZERO);
        return r;
    }

    static void bolt(ServerLevel lv, Vec3 pos, ServerPlayer cause) {
        LightningBolt b = EntityType.LIGHTNING_BOLT.create(lv);
        if (b == null) return;
        b.moveTo(pos);
        b.setCause(cause);
        lv.addFreshEntity(b);
    }

    static void setFly(ServerPlayer p, boolean on) {
        if (p.isCreative() || p.isSpectator()) return;
        Abilities a = p.getAbilities();
        boolean changed = a.mayfly != on;
        a.mayfly = on;
        if (!on && a.flying) { a.flying = false; changed = true; }
        if (changed) p.onUpdateAbilities();
    }

    // ------------------------------------------------------------------ per-tick

    public static void playerTick(ServerPlayer p) {
        CompoundTag t = PowerData.tag(p);
        float max = GodlessConfig.MAX_ENERGY.get();
        float en = PowerData.energy(p);
        if (en < max) PowerData.setEnergy(p, Math.min(max, en + GodlessConfig.REGEN.get().floatValue()));

        ServerLevel lv = p.serverLevel();
        Power sel = PowerData.selected(p);
        boolean[] h = HELD.getOrDefault(p.getUUID(), NONE);
        if (canUse(p, sel)) {
            switch (sel) {
                case TIME -> { if (h[0] && spend(p, 1)) timeHold(p, lv); }
                case SUPERSPEED -> { if (h[0] && spend(p, 1)) superspeed(p, lv); }
                case HEAT -> { if (h[0] && spend(p, 2)) beam(p, lv); }
                case GRAVITY -> { if (h[0] && spend(p, 2)) gravity(p, lv, t); }
                case SONIC -> { if (h[0] && spend(p, 1.5f)) sonic(p, lv, t); }
                default -> { }
            }
        }
        passive(p, lv, t, sel, h);
        if (p.tickCount % 10 == 0) PowerData.sync(p);
    }

    private static void passive(ServerPlayer p, ServerLevel lv, CompoundTag t, Power sel, boolean[] h) {
        if (t.getInt("sonic") > 0 && !(sel == Power.SONIC && h[0])) {
            t.putInt("sonic", 0);
            if (!t.getBoolean("elec") && !t.getBoolean("phase")) setFly(p, false);
        }
        if (t.getBoolean("elec")) {
            if (!spend(p, 0.3f)) { t.putBoolean("elec", false); setFly(p, false); }
            else if (p.tickCount % 3 == 0) particles(lv, ParticleTypes.ELECTRIC_SPARK, p.position().add(0, 1, 0), 4, 0.4, 0.1);
        }
        if (t.getBoolean("dive")) {
            p.fallDistance = 0;
            if (p.onGround() || p.isInWater()) {
                t.putBoolean("dive", false);
                Vec3 at = p.position();
                bolt(lv, at, p);
                Fx.ring(lv, at.add(0, 0.1, 0), PowerStyle.color(Power.ELECTRO.ordinal()), 9f, 18);
                Fx.sphere(lv, at.add(0, 1, 0), PowerStyle.color(Power.ELECTRO.ordinal()), 5f, 12);
                Fx.shake(lv, at, 2f, 16);
            }
        }
        if (t.getBoolean("phase")) {
            p.fallDistance = 0;
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 10, 4, false, false, false));
            if (p.tickCount % 4 == 0) particles(lv, ParticleTypes.SOUL, p.position().add(0, 1, 0), 2, 0.3, 0.02);
            if (!spend(p, 0.5f)) disablePhase(p);
        }
        float sc = ScaleState.get(p);
        if (sc != 1f) {
            AttributeInstance ai = p.getAttribute(Attributes.ATTACK_DAMAGE);
            if (sc > 1f && ai != null && ai.getModifier(GIANT) == null) applyScale(p, sc);
            if (!spend(p, 0.2f)) applyScale(p, 1f);
            else if (sc > 1f && p.tickCount % 10 == 0) p.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 30, 9, false, false, false));
        }
        if (t.getBoolean("frost")) {
            if (spend(p, 0.2f)) {
                FrostWalkerEnchantment.onEntityMoved(p, lv, p.blockPosition(), 2);
                if (p.tickCount % 3 == 0) particles(lv, ParticleTypes.SNOWFLAKE, p.position().add(0, 0.2, 0), 3, 0.4, 0.02);
            } else t.putBoolean("frost", false);
        }
        Entity g = grabbed(p);
        if (g != null) {
            Vec3 dest = p.getEyePosition().add(p.getLookAngle().scale(4));
            g.setDeltaMovement(dest.subtract(g.position().add(0, g.getBbHeight() / 2, 0)).scale(0.4));
            g.hurtMarked = true;
            g.fallDistance = 0;
            if (p.tickCount % 3 == 0) {
                Vec3 c = g.position().add(0, g.getBbHeight() / 2, 0);
                particles(lv, new DustParticleOptions(new Vector3f(1f, 0.1f, 0.2f), 1.3f), c, 8, 0.5, 0);
                if (p.tickCount % 6 == 0) Fx.beam(lv, p.getEyePosition().add(0, -0.45, 0), c, PowerStyle.color(Power.TELEKINESIS.ordinal()), 0.6f, 7);
            }
        }
        cuffTick(p, lv);
        if (p.tickCount % 5 == 0 && t.contains("pa") && t.contains("pb")
                && t.getString("pdim").equals(lv.dimension().location().toString())) portals(p, lv, t);
    }

    // ------------------------------------------------------------------ hold powers

    private static void timeHold(ServerPlayer p, ServerLevel lv) {
        lv.setDayTime(lv.getDayTime() + 80);
        int col = PowerStyle.color(Power.TIME.ordinal());
        if (p.tickCount % 3 == 0) spiral(lv, ParticleTypes.END_ROD, p.position(), 1.4, 2.2, 2, 16);
        if (p.tickCount % 12 == 0) {
            Fx.ring(lv, p.position().add(0, 0.1, 0), col, 4f, 14);
            sound(lv, p.position(), SoundEvents.AMETHYST_BLOCK_CHIME, 0.6f, 0.5f + (p.tickCount % 36) / 36f);
        }
    }

    private static void superspeed(ServerPlayer p, ServerLevel lv) {
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 5, 9, false, false, false));
        particles(lv, ParticleTypes.CLOUD, p.position().add(0, 0.1, 0), 3, 0.25, 0.02);
        particles(lv, ParticleTypes.ELECTRIC_SPARK, p.position().add(0, 1, 0), 3, 0.4, 0.1);
        if (p.tickCount % 2 == 0) {
            Vec3 back = p.position().add(0, 1, 0).subtract(p.getLookAngle().scale(3));
            Fx.beam(lv, back, p.position().add(0, 1, 0), PowerStyle.color(Power.SUPERSPEED.ordinal()), 0.6f, 5);
        }
        for (LivingEntity e : lv.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(24),
                x -> x != p && !(x instanceof Player)))
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 5, 6, false, false, false));
    }

    private static void beam(ServerPlayer p, ServerLevel lv) {
        Vec3 eye = p.getEyePosition().add(0, -0.1, 0), look = p.getLookAngle();
        Set<LivingEntity> hit = new HashSet<>();
        double len = 40 * m(p, Power.HEAT);
        Vec3 endPt = eye.add(look.scale(len));
        for (double d = 1; d <= len; d += 0.5) {
            Vec3 pt = eye.add(look.scale(d));
            BlockPos bp = BlockPos.containing(pt);
            BlockState bs = lv.getBlockState(bp);
            hit.addAll(lv.getEntitiesOfClass(LivingEntity.class, new AABB(pt, pt).inflate(0.6),
                    x -> x != p && !(x instanceof Player && !GodlessConfig.ALLOW_ON_PLAYERS.get())));
            if (bs.is(BlockTags.LOGS) || bs.is(BlockTags.LEAVES)) {
                if (world()) lv.destroyBlock(bp, true);
            } else if (!bs.getCollisionShape(lv, bp).isEmpty()) { endPt = pt; break; }
        }
        Vec3 start = eye.add(look.scale(0.5)).add(0, -0.18, 0);
        if (p.tickCount % 2 == 0) Fx.beam(lv, start, endPt, PowerStyle.color(Power.HEAT.ordinal()), 1.0f, 3);
        particles(lv, ParticleTypes.FLAME, endPt, 6, 0.15, 0.05);
        particles(lv, ParticleTypes.LAVA, endPt, 1, 0.1, 0);
        if (p.tickCount % 8 == 0) sound(lv, p.position(), SoundEvents.BLAZE_SHOOT, 0.4f, 1.8f);
        for (LivingEntity e : hit) { e.hurt(lv.damageSources().playerAttack(p), 6f * (float) m(p, Power.HEAT)); e.setSecondsOnFire(4); }
    }

    private static void gravity(ServerPlayer p, ServerLevel lv, CompoundTag t) {
        Vec3 c = aim(p, 25);
        boolean inv = t.getBoolean("ginv");
        int col = PowerStyle.color(Power.GRAVITY.ordinal());
        spiral(lv, inv ? ParticleTypes.END_ROD : ParticleTypes.PORTAL, c, 3.0, 1.5, 2, 24);
        particles(lv, ParticleTypes.LARGE_SMOKE, c, 3, 0.2, 0.01);
        if (p.tickCount % 10 == 0) { Fx.sphere(lv, c, col, 2.4f, 12); Fx.sigil(lv, c.add(0, -0.9, 0), col, 3.5f, 14); }
        if (p.tickCount % 20 == 0) sound(lv, c, SoundEvents.PORTAL_AMBIENT, 0.8f, 0.6f);
        for (Entity e : lv.getEntitiesOfClass(Entity.class, new AABB(c, c).inflate(12 * m(p, Power.GRAVITY)),
                x -> x != p && !x.isSpectator() && (x instanceof ItemEntity || (x instanceof LivingEntity
                        && !(x instanceof Player && !GodlessConfig.ALLOW_ON_PLAYERS.get()))))) {
            if (inv && e instanceof LivingEntity le) {
                le.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 20, 3, false, false, false));
            } else {
                Vec3 dir = c.subtract(e.position()).normalize().scale(0.25);
                e.setDeltaMovement(e.getDeltaMovement().scale(0.8).add(dir));
                e.hurtMarked = true;
                if (e instanceof LivingEntity && e.distanceToSqr(c) < 4 && p.tickCount % 10 == 0)
                    e.hurt(lv.damageSources().magic(), 3f);
            }
        }
    }

    private static void sonic(ServerPlayer p, ServerLevel lv, CompoundTag t) {
        int n = t.getInt("sonic") + 1;
        t.putInt("sonic", n);
        setFly(p, true);
        p.setDeltaMovement(p.getLookAngle().scale(n > 40 ? 5.0 : 1.6));
        p.hurtMarked = true;
        p.fallDistance = 0;
        int col = PowerStyle.color(Power.SONIC.ordinal());
        if (n == 41) {
            particles(lv, ParticleTypes.SONIC_BOOM, p.position().add(0, 1, 0), 1, 0, 0);
            ring(lv, ParticleTypes.CLOUD, p.position().add(0, 1, 0), 3, 60);
            Fx.sphere(lv, p.position().add(0, 1, 0), col, 7f, 16);
            Fx.ring(lv, p.position().add(0, 1, 0), col, 10f, 20);
            Fx.flash(lv, p.position(), 0xFFFFFF, 0.6f, 10);
            Fx.shake(lv, p.position(), 1.5f, 14);
            sound(lv, p.position(), SoundEvents.WARDEN_SONIC_BOOM, 2f, 1f);
        }
        if (n > 40) {
            particles(lv, ParticleTypes.CLOUD, p.position().add(0, 1, 0), 3, 0.3, 0.02);
            if (n % 2 == 0) Fx.beam(lv, p.position().add(0, 1, 0).subtract(p.getLookAngle().scale(5)), p.position().add(0, 1, 0), col, 0.9f, 5);
        }
    }

    // ------------------------------------------------------------------ time rewind / biome / phase

    /** Also used by the death handler for the auto-rewind. */
    public static boolean rewind(ServerPlayer p) {
        CompoundTag t = PowerData.tag(p);
        if (!t.contains("mark")) return false;
        CompoundTag m = t.getCompound("mark");
        ServerLevel dl = p.server.getLevel(ResourceKey.create(Registries.DIMENSION, new ResourceLocation(m.getString("dim"))));
        if (dl == null) return false;
        t.remove("mark");
        p.teleportTo(dl, m.getDouble("x"), m.getDouble("y"), m.getDouble("z"), p.getYRot(), p.getXRot());
        p.setHealth(Math.max(4f, m.getFloat("hp")));
        p.clearFire();
        p.fallDistance = 0;
        dl.setDayTime(m.getLong("time"));
        spiral(dl, ParticleTypes.REVERSE_PORTAL, p.position(), 1.5, 2.5, 3, 60);
        return true;
    }

    @SuppressWarnings("unchecked")
    static void setBiome(ServerLevel lv, BlockPos c, int radiusChunks, ResourceKey<Biome> key) {
        Holder<Biome> h = lv.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(key);
        List<ChunkAccess> list = new ArrayList<>();
        int cx = c.getX() >> 4, cz = c.getZ() >> 4;
        for (int dx = -radiusChunks; dx <= radiusChunks; dx++)
            for (int dz = -radiusChunks; dz <= radiusChunks; dz++) {
                LevelChunk ch = lv.getChunk(cx + dx, cz + dz);
                for (LevelChunkSection s : ch.getSections()) {
                    PalettedContainer<Holder<Biome>> pc = (PalettedContainer<Holder<Biome>>) s.getBiomes();
                    for (int x = 0; x < 4; x++) for (int y = 0; y < 4; y++) for (int z = 0; z < 4; z++)
                        pc.getAndSetUnchecked(x, y, z, h);
                }
                ch.setUnsaved(true);
                list.add(ch);
            }
        lv.getChunkSource().chunkMap.resendBiomesForChunks(list);
    }

    static Entity grabbed(ServerPlayer p) {
        UUID u = GRABBED.get(p.getUUID());
        if (u == null) return null;
        Entity e = p.serverLevel().getEntity(u);
        if (e == null || !e.isAlive()) { GRABBED.remove(p.getUUID()); return null; }
        return e;
    }

    static void togglePhase(ServerPlayer p, CompoundTag t, int col) {
        if (t.getBoolean("phase")) { disablePhase(p); return; }
        if (!use(p, 10)) return;
        t.putBoolean("phase", true);
        setFly(p, true);
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
        ServerLevel lv = p.serverLevel();
        Fx.sphere(lv, p.position().add(0, 1, 0), col, 3f, 14);
        ring(lv, ParticleTypes.SOUL_FIRE_FLAME, p.position().add(0, 1, 0), 1.2, 30);
        sound(lv, p.position(), SoundEvents.SOUL_ESCAPE, 1f, 0.7f);
        PowerData.sync(p); // client sets noPhysics for real noclip
    }

    public static void disablePhase(ServerPlayer p) {
        CompoundTag t = PowerData.tag(p);
        if (!t.getBoolean("phase")) return;
        t.putBoolean("phase", false);
        p.noPhysics = false;
        if (!t.getBoolean("elec")) setFly(p, false);
        ServerLevel lv = p.serverLevel();
        if (!lv.noCollision(p)) {
            double y = lv.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getBlockX(), p.getBlockZ());
            tp(p, lv, new Vec3(p.getX(), y, p.getZ()));
        }
        Fx.sphere(lv, p.position().add(0, 1, 0), PowerStyle.color(Power.PHASE.ordinal()), 3f, 12);
        PowerData.sync(p);
    }

    private static void portals(ServerPlayer p, ServerLevel lv, CompoundTag t) {
        Vec3 a = Vec3.atBottomCenterOf(BlockPos.of(t.getLong("pa"))), b = Vec3.atBottomCenterOf(BlockPos.of(t.getLong("pb")));
        int col = PowerStyle.color(Power.RIFT.ordinal());
        particles(lv, ParticleTypes.PORTAL, a.add(0, 1, 0), 8, 0.4, 0.3);
        particles(lv, ParticleTypes.END_ROD, b.add(0, 1, 0), 4, 0.4, 0.05);
        if (p.tickCount % 20 == 0) { Fx.sigil(lv, a.add(0, 0.05, 0), col, 1.4f, 24); Fx.sigil(lv, b.add(0, 0.05, 0), 0xFFFFFF, 1.4f, 24); }
        long now = lv.getGameTime();
        for (int i = 0; i < 2; i++) {
            Vec3 from = i == 0 ? a : b, to = i == 0 ? b : a;
            for (Entity e : lv.getEntitiesOfClass(Entity.class, new AABB(from, from).inflate(0.8, 0, 0.8).expandTowards(0, 2, 0),
                    x -> x instanceof LivingEntity || x instanceof ItemEntity)) {
                if (PORTAL_CD.getOrDefault(e.getUUID(), 0L) > now) continue;
                PORTAL_CD.put(e.getUUID(), now + 40);
                Fx.beam(lv, from.add(0, 1, 0), to.add(0, 1, 0), col, 0.8f, 10);
                tp(e, lv, to);
            }
        }
        if (PORTAL_CD.size() > 500) PORTAL_CD.values().removeIf(v -> v < now);
    }

    // ------------------------------------------------------------------ scale

    static void scaleAbility(ServerPlayer p, int a) {
        float cur = ScaleState.get(p);
        if (cur == 1f && a != 2 && !use(p, 15)) return;
        if (a == 0) applyScale(p, cur > 1f ? 1f : 3f);
        else if (a == 1) applyScale(p, cur < 1f ? 1f : 0.25f);
        else applyScale(p, 1f);
    }

    /** Real scaling: hitbox + eye height through EntityEvent.Size, model through RenderPlayerEvent (client). */
    public static void applyScale(ServerPlayer p, float s) {
        PowerData.tag(p).putFloat("scale", s);
        boolean big = s > 1f;
        mod(p, ForgeMod.BLOCK_REACH.get(), big, 4);
        mod(p, ForgeMod.ENTITY_REACH.get(), big, 4);
        mod(p, Attributes.ATTACK_DAMAGE, big, 8);
        mod(p, ForgeMod.STEP_HEIGHT_ADDITION.get(), big, 2.0);
        p.refreshDimensions();
        broadcastScale(p);
    }

    public static void broadcastScale(ServerPlayer p) {
        Net.CH.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> p), new Net.ScalePkt(p.getUUID(), ScaleState.get(p)));
    }

    private static void mod(ServerPlayer p, Attribute a, boolean on, double v) {
        AttributeInstance i = p.getAttribute(a);
        if (i == null) return;
        i.removeModifier(GIANT);
        if (on) i.addTransientModifier(new AttributeModifier(GIANT, "godless_giant", v, AttributeModifier.Operation.ADDITION));
    }

    // ------------------------------------------------------------------ shackles (cuffed mobs orbit you; you are immortal meanwhile)

    static List<UUID> cuffs(ServerPlayer p) { return CUFFED.computeIfAbsent(p.getUUID(), k -> new ArrayList<>()); }

    public static boolean immortal(ServerPlayer p) {
        List<UUID> l = CUFFED.get(p.getUUID());
        return l != null && !l.isEmpty();
    }

    static void releaseCuffs(ServerPlayer p) {
        List<UUID> l = CUFFED.remove(p.getUUID());
        if (l == null) return;
        ServerLevel lv = p.serverLevel();
        for (UUID u : l) { Entity e = lv.getEntity(u); if (e != null) e.setNoGravity(false); }
    }

    private static void cuffTick(ServerPlayer p, ServerLevel lv) {
        List<UUID> l = CUFFED.get(p.getUUID());
        if (l == null || l.isEmpty()) return;
        int col = PowerStyle.color(Power.SHACKLES.ordinal());
        Iterator<UUID> it = l.iterator();
        int n = l.size(), i = 0;
        double time = p.tickCount;
        while (it.hasNext()) {
            Entity e = lv.getEntity(it.next());
            if (e == null || !e.isAlive()) { it.remove(); continue; }
            double ang = time * 0.06 + i * Math.PI * 2 / n;
            Vec3 dest = p.position().add(Math.cos(ang) * 3.4, 1.3 + Math.sin(time * 0.1 + i) * 0.4, Math.sin(ang) * 3.4);
            Vec3 cur = e.position();
            Vec3 nw = cur.add(dest.subtract(cur).scale(0.25));
            e.setPos(nw.x, nw.y, nw.z);
            e.setDeltaMovement(Vec3.ZERO);
            e.fallDistance = 0;
            e.setNoGravity(true);
            if (e instanceof Mob mob) { mob.setTarget(null); mob.getNavigation().stop(); }
            if (p.tickCount % 4 == 0) {
                Vec3 c = e.position().add(0, e.getBbHeight() / 2, 0);
                Fx.beam(lv, p.getEyePosition().add(0, -0.45, 0), c, col, 0.55f, 6);
                lv.sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 3, 0.3, 0.3, 0.3, 0.05);
                if (p.tickCount % 12 == 0) Fx.ring(lv, c, col, 1.1f, 12);
            }
            i++;
        }
        if (p.tickCount % 4 == 0) ring(lv, ParticleTypes.END_ROD, p.position().add(0, 0.2 + (p.tickCount % 40) / 20.0, 0), 0.9, 10);
        if (p.tickCount % 20 == 0) { p.getFoodData().setFoodLevel(20); p.setHealth(p.getMaxHealth()); }
    }

    // ------------------------------------------------------------------ void shadow

    static void voidErase(ServerPlayer p, ServerLevel lv, int col) {
        LivingEntity e = target(p, 40);
        if (e == null || !use(p, 30)) return;
        ResourceLocation type = ForgeRegistries.ENTITY_TYPES.getKey(e.getType());
        Vec3 c = e.position().add(0, e.getBbHeight() / 2, 0);
        BlockHitResult h = lv.clip(new ClipContext(c, c.add(p.getLookAngle().scale(8)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e));
        double x = 0, y = 0, z = 0;
        int nx = 0, ny = 0, nz = 0;
        boolean ok = false;
        if (h.getType() == HitResult.Type.BLOCK && h.getDirection().getAxis().isHorizontal()) {
            Direction d = h.getDirection();
            x = h.getLocation().x; z = h.getLocation().z; y = e.getY();
            nx = d.getStepX(); nz = d.getStepZ(); ok = true;
        } else {
            BlockHitResult fl = lv.clip(new ClipContext(e.position().add(0, 0.5, 0), e.position().add(0, -3, 0),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e));
            if (fl.getType() == HitResult.Type.BLOCK) { x = e.getX(); y = fl.getLocation().y + 0.01; z = e.getZ(); ny = 1; ok = true; }
        }
        if (ok && type != null) {
            final double fx = x, fy = y, fz = z;
            Net.CH.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(fx, fy, fz, 128, lv.dimension())),
                    new Net.ShadowPkt(lv.dimension().location().toString(), type, x, y, z, e.getYRot(), nx, ny, nz));
        }
        Fx.sphere(lv, c, col, 3.5f, 14);
        Fx.arc(lv, p.getEyePosition().add(0, -0.4, 0), c, col, 10);
        ring(lv, ParticleTypes.REVERSE_PORTAL, c, 1.2, 36);
        particles(lv, ParticleTypes.SQUID_INK, c, 40, 0.4, 0.05);
        sound(lv, c, SoundEvents.ENDERMAN_TELEPORT, 1f, 0.5f);
        erase(lv, e);
    }

    // ------------------------------------------------------------------ pets, pocket dimension, prison release

    private record Pet(CompoundTag nbt, long time) { }
    private static final Map<UUID, List<Pet>> DEAD_PETS = new HashMap<>();

    public static void recordPet(TamableAnimal ta) {
        if (ta.getOwnerUUID() == null || ta.level().isClientSide) return;
        CompoundTag n = new CompoundTag();
        if (ta.saveAsPassenger(n))
            DEAD_PETS.computeIfAbsent(ta.getOwnerUUID(), k -> new ArrayList<>()).add(new Pet(n, ta.level().getGameTime()));
    }

    static int revivePets(ServerPlayer p, ServerLevel lv) {
        List<Pet> l = DEAD_PETS.get(p.getUUID());
        if (l == null) return 0;
        long now = lv.getGameTime();
        int count = 0;
        for (Pet pet : l) {
            if (now - pet.time() > 6000) continue;
            CompoundTag n = pet.nbt().copy();
            n.putFloat("Health", 20f);
            n.putShort("DeathTime", (short) 0);
            n.remove("UUID");
            Optional<Entity> oe = EntityType.create(n, lv);
            if (oe.isPresent()) {
                Entity en = oe.get();
                en.moveTo(p.getX(), p.getY(), p.getZ());
                if (en instanceof LivingEntity le) le.setHealth(le.getMaxHealth());
                lv.addFreshEntity(en);
                particles(lv, ParticleTypes.TOTEM_OF_UNDYING, en.position().add(0, 1, 0), 30, 0.4, 0.3);
                count++;
            }
        }
        l.clear();
        return count;
    }

    public static void pocket(ServerPlayer p) {
        ServerLevel pl = p.server.getLevel(ResourceKey.create(Registries.DIMENSION, new ResourceLocation(GodlessMod.MODID, "pocket")));
        if (pl == null) return;
        CompoundTag t = PowerData.tag(p);
        if (p.level() == pl && t.contains("pocketBack")) {
            CompoundTag b = t.getCompound("pocketBack");
            ServerLevel bl = p.server.getLevel(ResourceKey.create(Registries.DIMENSION, new ResourceLocation(b.getString("dim"))));
            t.remove("pocketBack");
            if (bl != null) tp(p, bl, new Vec3(b.getDouble("x"), b.getDouble("y"), b.getDouble("z")));
            return;
        }
        if (p.level() == pl) return;
        CompoundTag b = new CompoundTag();
        b.putString("dim", p.level().dimension().location().toString());
        b.putDouble("x", p.getX()); b.putDouble("y", p.getY()); b.putDouble("z", p.getZ());
        t.put("pocketBack", b);
        int h = p.getUUID().hashCode();
        BlockPos o = new BlockPos((h & 0xFF) * 128, 64, ((h >> 8) & 0xFF) * 128);
        if (!pl.getBlockState(o.below()).is(Blocks.POLISHED_BLACKSTONE_BRICKS)) {
            for (int x = -10; x <= 10; x++) for (int z = -10; z <= 10; z++)
                pl.setBlock(o.offset(x, -1, z), Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(), 2);
            for (int sx = -1; sx <= 1; sx += 2) for (int sz = -1; sz <= 1; sz += 2)
                pl.setBlock(o.offset(10 * sx, -1, 10 * sz), Blocks.SEA_LANTERN.defaultBlockState(), 2);
        }
        tp(p, pl, new Vec3(o.getX() + 0.5, o.getY(), o.getZ() + 0.5));
    }

    public static void freePlayer(ServerPlayer sp) {
        sp.removeTag(PRISONER_TAG);
        sp.getPersistentData().remove("godless_jailer");
        CompoundTag st = PowerData.tag(sp);
        if (st.contains("pret")) {
            CompoundTag b = st.getCompound("pret");
            ServerLevel l = sp.server.getLevel(ResourceKey.create(Registries.DIMENSION, new ResourceLocation(b.getString("dim"))));
            st.remove("pret");
            if (l != null) { tp(sp, l, new Vec3(b.getDouble("x"), b.getDouble("y"), b.getDouble("z"))); return; }
        }
        ServerLevel o = sp.server.overworld();
        tp(sp, o, Vec3.atBottomCenterOf(o.getSharedSpawnPos()));
    }
}
