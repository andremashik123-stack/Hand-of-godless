package dev.godless;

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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.enchantment.FrostWalkerEnchantment;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.LargeFireball;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import org.joml.Vector3f;

import net.minecraft.advancements.Advancement;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.*;

/** Server-side logic of every power. Keys: 0 = R, 1 = G, 2 = H (press / hold). */
public final class PowerHandler {
    private static final Map<UUID, boolean[]> HELD = new HashMap<>();
    private static final boolean[] NONE = new boolean[3];
    private static final Map<UUID, UUID> GRABBED = new HashMap<>();
    private static final Map<UUID, Long> PORTAL_CD = new HashMap<>();
    private static final UUID GIANT = UUID.fromString("5f1c1b1e-3c1d-4a62-9d0f-0a3b4c5d6e7f");
    private static final List<ResourceKey<Biome>> BIOMES = List.of(Biomes.DESERT, Biomes.SNOWY_PLAINS, Biomes.JUNGLE,
            Biomes.NETHER_WASTES, Biomes.THE_END, Biomes.MUSHROOM_FIELDS, Biomes.DEEP_DARK, Biomes.PLAINS);
    public static final String PRISONER_TAG = "godless_prisoner";

    // ------------------------------------------------------------------ plumbing

    public static void forget(ServerPlayer p) { HELD.remove(p.getUUID()); GRABBED.remove(p.getUUID()); }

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

    public static void setHeld(ServerPlayer p, int key, boolean down) {
        if (key < 0 || key > 2) return;
        boolean[] h = HELD.computeIfAbsent(p.getUUID(), k -> new boolean[3]);
        boolean was = h[key];
        h[key] = down;
        if (down && !was) press(p, key);
    }

    // ------------------------------------------------------------------ helpers

    private static LivingEntity target(ServerPlayer p, double range) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle(), end = eye.add(look.scale(range));
        AABB box = p.getBoundingBox().expandTowards(look.scale(range)).inflate(1);
        EntityHitResult r = ProjectileUtil.getEntityHitResult(p.level(), p, eye, end, box,
                e -> e instanceof LivingEntity && e.isPickable() && !e.isSpectator());
        if (r == null) return null;
        LivingEntity le = (LivingEntity) r.getEntity();
        if (le instanceof Player && !GodlessConfig.ALLOW_ON_PLAYERS.get()) return null;
        return le;
    }

    private static BlockHitResult look(ServerPlayer p, double range) {
        Vec3 eye = p.getEyePosition();
        return p.level().clip(new ClipContext(eye, eye.add(p.getLookAngle().scale(range)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
    }

    private static Vec3 aim(ServerPlayer p, double range) {
        BlockHitResult h = look(p, range);
        return h.getType() == HitResult.Type.BLOCK ? h.getLocation() : p.getEyePosition().add(p.getLookAngle().scale(range));
    }

    private static void particles(ServerLevel lv, ParticleOptions o, Vec3 at, int n, double spread, double speed) {
        lv.sendParticles(o, at.x, at.y, at.z, n, spread, spread, spread, speed);
    }

    private static void erase(ServerLevel lv, LivingEntity e) {
        if (e instanceof Player) e.hurt(lv.damageSources().genericKill(), Float.MAX_VALUE);
        else e.discard();
    }

    private static boolean world() { return GodlessConfig.MODIFY_WORLD.get(); }

    /** Teleport any entity (also across dimensions). Returns the new instance, or null on failure. */
    static Entity tp(Entity e, ServerLevel to, Vec3 pos) {
        if (e instanceof ServerPlayer sp) {
            sp.teleportTo(to, pos.x, pos.y, pos.z, sp.getYRot(), sp.getXRot());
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

    private static void bolt(ServerLevel lv, Vec3 pos, ServerPlayer cause) {
        LightningBolt b = EntityType.LIGHTNING_BOLT.create(lv);
        if (b == null) return;
        b.moveTo(pos);
        b.setCause(cause);
        lv.addFreshEntity(b);
    }

    private static void setFly(ServerPlayer p, boolean on) {
        if (p.isCreative() || p.isSpectator()) return;
        Abilities a = p.getAbilities();
        boolean changed = a.mayfly != on;
        a.mayfly = on;
        if (!on && a.flying) { a.flying = false; changed = true; }
        if (changed) p.onUpdateAbilities();
    }

    // ------------------------------------------------------------------ press dispatch

    private static void press(ServerPlayer p, int a) {
        Power pw = PowerData.selected(p);
        if (!canUse(p, pw)) return;
        ServerLevel lv = p.serverLevel();
        CompoundTag t = PowerData.tag(p);
        switch (pw) {
            case CELESTIAL -> celestial(p, lv, t, a);
            case TIME -> time(p, lv, t, a);
            case REALITY -> { if (a == 0 && spend(p, 80)) reality(p, lv, t); }
            case MATTER -> { if (a == 0) { LivingEntity e = target(p, 40); if (e != null && spend(p, 15)) { particles(lv, ParticleTypes.ASH, e.position().add(0, 1, 0), 80, 0.5, 0.05); erase(lv, e); } } }
            case TELEKINESIS -> telekinesis(p, lv, a);
            case VOID -> { if (a == 0) voidErase(p, lv); }
            case ELECTRO -> electro(p, lv, t, a);
            case CHAINS -> { if (a == 0) chains(p, lv); }
            case GRAVITY -> { if (a == 1) { t.putBoolean("ginv", !t.getBoolean("ginv")); } }
            case PHASE -> { if (a == 0) togglePhase(p, t); }
            case RIFT -> rift(p, lv, t, a);
            case WEATHER -> weather(p, lv, t, a);
            case TERRA -> terra(p, lv, a);
            case CRYO -> cryo(p, lv, t, a);
            case MIND -> mind(p, lv, a);
            case CLONES -> { if (a == 0 && spend(p, 120)) clones(p, lv); }
            case LIFE -> { if (a == 0 && spend(p, 70)) life(p, lv); }
            case OMNI -> { if (a == 0 && spend(p, 40)) omni(p, lv); }
            case SCALE -> scale(p, a);
            case APOCALYPSE -> { if (a == 0 && spend(p, 250)) apocalypse(p, lv); }
            case PRISON -> prison(p, lv, t, a);
            default -> { }
        }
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
                case TIME -> { if (h[0] && spend(p, 1)) lv.setDayTime(lv.getDayTime() + 80); }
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
        // Sonic release
        if (t.getInt("sonic") > 0 && !(sel == Power.SONIC && h[0])) {
            t.putInt("sonic", 0);
            if (!t.getBoolean("elec") && !t.getBoolean("phase")) setFly(p, false);
        }
        // Electrokinesis flight
        if (t.getBoolean("elec")) {
            if (!spend(p, 0.3f)) { t.putBoolean("elec", false); setFly(p, false); }
            else if (p.tickCount % 3 == 0) particles(lv, ParticleTypes.ELECTRIC_SPARK, p.position().add(0, 1, 0), 4, 0.4, 0.1);
        }
        if (t.getBoolean("dive")) {
            p.fallDistance = 0;
            if (p.onGround() || p.isInWater()) {
                t.putBoolean("dive", false);
                bolt(lv, p.position(), p);
            }
        }
        if (t.getBoolean("phase")) {
            p.fallDistance = 0;
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 10, 4, false, false, false));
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
            if (spend(p, 0.2f)) FrostWalkerEnchantment.onEntityMoved(p, lv, p.blockPosition(), 2);
            else t.putBoolean("frost", false);
        }
        // Telekinesis hold
        Entity g = grabbed(p);
        if (g != null) {
            Vec3 dest = p.getEyePosition().add(p.getLookAngle().scale(4));
            g.setDeltaMovement(dest.subtract(g.position().add(0, g.getBbHeight() / 2, 0)).scale(0.4));
            g.hurtMarked = true;
            g.fallDistance = 0;
            if (p.tickCount % 3 == 0)
                particles(lv, new DustParticleOptions(new Vector3f(1f, 0.1f, 0.2f), 1.3f), g.position().add(0, g.getBbHeight() / 2, 0), 8, 0.5, 0);
        }
        // Rift portals
        if (p.tickCount % 5 == 0 && t.contains("pa") && t.contains("pb")
                && t.getString("pdim").equals(lv.dimension().location().toString())) portals(p, lv, t);
    }

    // ------------------------------------------------------------------ powers

    private static void celestial(ServerPlayer p, ServerLevel lv, CompoundTag t, int a) {
        if (a == 0) {
            if (t.getInt("cel") != 0 || !spend(p, 50)) return;
            t.putInt("cel", (lv.getDayTime() % 24000) < 12000 ? 1 : 2); // 1 = Sun in hand, 2 = Moon in hand (client hides it and darkens the sky)
            particles(lv, ParticleTypes.END_ROD, p.getEyePosition().add(p.getLookAngle()), 40, 0.4, 0.05);
            PowerData.sync(p);
        } else if (a == 1 && t.getInt("cel") != 0) {
            Vec3 at = aim(p, 200);
            lv.explode(p, at.x, at.y, at.z, (float) (14 * m(p, Power.CELESTIAL)),
                    world() ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.NONE);
            particles(lv, ParticleTypes.EXPLOSION_EMITTER, at, 3, 4, 0);
            t.putInt("cel", 0);
            PowerData.sync(p);
        }
    }

    private static void time(ServerPlayer p, ServerLevel lv, CompoundTag t, int a) {
        if (a == 1 && spend(p, 10)) {
            CompoundTag m = new CompoundTag();
            m.putString("dim", lv.dimension().location().toString());
            m.putDouble("x", p.getX()); m.putDouble("y", p.getY()); m.putDouble("z", p.getZ());
            m.putFloat("hp", p.getHealth());
            m.putLong("time", lv.getDayTime());
            t.put("mark", m);
            particles(lv, ParticleTypes.REVERSE_PORTAL, p.position().add(0, 1, 0), 30, 0.4, 0.1);
        } else if (a == 2 && t.contains("mark") && spend(p, 20)) rewind(p);
    }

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
        particles(dl, ParticleTypes.REVERSE_PORTAL, p.position().add(0, 1, 0), 60, 0.5, 0.2);
        return true;
    }

    private static void reality(ServerPlayer p, ServerLevel lv, CompoundTag t) {
        int i = t.getInt("bio");
        t.putInt("bio", i + 1);
        setBiome(lv, p.blockPosition(), 3, BIOMES.get(i % BIOMES.size()));
        particles(lv, ParticleTypes.ENCHANT, p.position().add(0, 1, 0), 120, 3, 0.5);
    }

    @SuppressWarnings("unchecked")
    private static void setBiome(ServerLevel lv, BlockPos c, int radiusChunks, ResourceKey<Biome> key) {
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

    private static Entity grabbed(ServerPlayer p) {
        UUID u = GRABBED.get(p.getUUID());
        if (u == null) return null;
        Entity e = p.serverLevel().getEntity(u);
        if (e == null || !e.isAlive()) { GRABBED.remove(p.getUUID()); return null; }
        return e;
    }

    private static void telekinesis(ServerPlayer p, ServerLevel lv, int a) {
        Entity g = grabbed(p);
        if (a == 0) {
            if (g != null) { GRABBED.remove(p.getUUID()); return; }
            LivingEntity e = target(p, 30);
            if (e != null && spend(p, 10)) GRABBED.put(p.getUUID(), e.getUUID());
        } else if (g != null && a == 1 && spend(p, 10)) {
            GRABBED.remove(p.getUUID());
            g.setDeltaMovement(p.getLookAngle().scale(3.5));
            g.hurtMarked = true;
        } else if (g != null && a == 2 && spend(p, 25)) {
            GRABBED.remove(p.getUUID());
            particles(lv, ParticleTypes.REVERSE_PORTAL, g.position().add(0, g.getBbHeight() / 2, 0), 60, 0.4, 0.3);
            g.hurt(lv.damageSources().magic(), 40f);
        }
    }

    private static void superspeed(ServerPlayer p, ServerLevel lv) {
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 5, 9, false, false, false));
        for (LivingEntity e : lv.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(24),
                x -> x != p && !(x instanceof Player)))
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 5, 6, false, false, false));
    }

    private static void beam(ServerPlayer p, ServerLevel lv) {
        Vec3 eye = p.getEyePosition().add(0, -0.1, 0), look = p.getLookAngle();
        Set<LivingEntity> hit = new HashSet<>();
        DustParticleOptions red = new DustParticleOptions(new Vector3f(1f, 0.05f, 0.05f), 0.8f);
        double len = 40 * m(p, Power.HEAT);
        for (double d = 1; d <= len; d += 0.5) {
            Vec3 pt = eye.add(look.scale(d));
            BlockPos bp = BlockPos.containing(pt);
            BlockState bs = lv.getBlockState(bp);
            if (((int) (d * 2)) % 2 == 0) particles(lv, red, pt, 1, 0, 0);
            hit.addAll(lv.getEntitiesOfClass(LivingEntity.class, new AABB(pt, pt).inflate(0.6),
                    x -> x != p && !(x instanceof Player && !GodlessConfig.ALLOW_ON_PLAYERS.get())));
            if (bs.is(BlockTags.LOGS) || bs.is(BlockTags.LEAVES)) {
                if (world()) lv.destroyBlock(bp, true);
            } else if (!bs.getCollisionShape(lv, bp).isEmpty()) break;
        }
        for (LivingEntity e : hit) { e.hurt(lv.damageSources().playerAttack(p), 6f * (float) m(p, Power.HEAT)); e.setSecondsOnFire(4); }
    }

    private static void voidErase(ServerPlayer p, ServerLevel lv) {
        LivingEntity e = target(p, 40);
        if (e == null || !spend(p, 30)) return;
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
        particles(lv, ParticleTypes.SQUID_INK, e.position().add(0, 1, 0), 40, 0.4, 0.05);
        erase(lv, e);
    }

    private static void electro(ServerPlayer p, ServerLevel lv, CompoundTag t, int a) {
        if (a == 0) {
            boolean on = !t.getBoolean("elec");
            if (on && !spend(p, 10)) return;
            t.putBoolean("elec", on);
            if (on) {
                setFly(p, true);
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
            } else setFly(p, false);
        } else if (a == 1 && spend(p, 20)) {
            bolt(lv, aim(p, 120), p);
        } else if (a == 2 && spend(p, 25)) {
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            p.setDeltaMovement(0, -4, 0);
            p.hurtMarked = true;
            t.putBoolean("dive", true);
        }
    }

    private static void sonic(ServerPlayer p, ServerLevel lv, CompoundTag t) {
        int n = t.getInt("sonic") + 1;
        t.putInt("sonic", n);
        setFly(p, true);
        p.setDeltaMovement(p.getLookAngle().scale(n > 40 ? 5.0 : 1.6));
        p.hurtMarked = true;
        p.fallDistance = 0;
        if (n == 41) {
            particles(lv, ParticleTypes.SONIC_BOOM, p.position().add(0, 1, 0), 1, 0, 0);
            lv.playSound(null, p.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 2f, 1f);
        }
        if (n > 40) particles(lv, ParticleTypes.CLOUD, p.position().add(0, 1, 0), 3, 0.3, 0.02);
    }

    private static void chains(ServerPlayer p, ServerLevel lv) {
        LivingEntity e = target(p, 30);
        if (e == null || !spend(p, 40)) return;
        particles(lv, ParticleTypes.FLAME, e.position().add(0, 1, 0), 60, 0.5, 0.1);
        if (e instanceof Player) {
            ServerLevel el = (ServerLevel) e.level();
            CageManager.get(el).create(el, e.blockPosition(), el.getGameTime() + 6000); // 5 min iron cage
        } else {
            e.setSecondsOnFire(30);
            BlockPos bp = e.blockPosition();
            if (world() && lv.getBlockState(bp).isAir()) lv.setBlockAndUpdate(bp, Blocks.FIRE.defaultBlockState());
            e.hurt(lv.damageSources().inFire(), 4f);
        }
    }

    private static void gravity(ServerPlayer p, ServerLevel lv, CompoundTag t) {
        Vec3 c = aim(p, 25);
        boolean inv = t.getBoolean("ginv");
        particles(lv, inv ? ParticleTypes.END_ROD : ParticleTypes.PORTAL, c, 20, 0.6, 0.2);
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

    private static void togglePhase(ServerPlayer p, CompoundTag t) {
        if (t.getBoolean("phase")) { disablePhase(p); return; }
        if (!spend(p, 10)) return;
        t.putBoolean("phase", true);
        setFly(p, true);
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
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
        PowerData.sync(p);
    }

    private static void rift(ServerPlayer p, ServerLevel lv, CompoundTag t, int a) {
        if (a == 0 && spend(p, 20)) {
            BlockHitResult h = look(p, 64 * m(p, Power.RIFT));
            Vec3 dest;
            if (h.getType() == HitResult.Type.BLOCK) {
                dest = h.getLocation().add(Vec3.atLowerCornerOf(h.getDirection().getNormal()).scale(0.6));
                if (h.getDirection() == Direction.DOWN) dest = dest.add(0, -1.8, 0);
            } else dest = p.getEyePosition().add(p.getLookAngle().scale(64));
            particles(lv, ParticleTypes.PORTAL, p.position().add(0, 1, 0), 50, 0.4, 0.5);
            tp(p, lv, dest);
            particles(lv, ParticleTypes.PORTAL, dest.add(0, 1, 0), 50, 0.4, 0.5);
        } else if (a == 1 && spend(p, 15)) {
            String dim = lv.dimension().location().toString();
            int n = t.getInt("pn");
            if (!dim.equals(t.getString("pdim"))) { t.remove("pa"); t.remove("pb"); n = 0; }
            t.putString("pdim", dim);
            t.putLong(n % 2 == 0 ? "pa" : "pb", p.blockPosition().asLong());
            t.putInt("pn", n + 1);
        }
    }

    private static void portals(ServerPlayer p, ServerLevel lv, CompoundTag t) {
        Vec3 a = Vec3.atBottomCenterOf(BlockPos.of(t.getLong("pa"))), b = Vec3.atBottomCenterOf(BlockPos.of(t.getLong("pb")));
        particles(lv, ParticleTypes.PORTAL, a.add(0, 1, 0), 8, 0.4, 0.3);
        particles(lv, ParticleTypes.END_ROD, b.add(0, 1, 0), 4, 0.4, 0.05);
        long now = lv.getGameTime();
        for (int i = 0; i < 2; i++) {
            Vec3 from = i == 0 ? a : b, to = i == 0 ? b : a;
            for (Entity e : lv.getEntitiesOfClass(Entity.class, new AABB(from, from).inflate(0.8, 0, 0.8).expandTowards(0, 2, 0),
                    x -> x instanceof LivingEntity || x instanceof ItemEntity)) {
                if (PORTAL_CD.getOrDefault(e.getUUID(), 0L) > now) continue;
                PORTAL_CD.put(e.getUUID(), now + 40);
                tp(e, lv, to);
            }
        }
        if (PORTAL_CD.size() > 500) PORTAL_CD.values().removeIf(v -> v < now);
    }

    private static void weather(ServerPlayer p, ServerLevel lv, CompoundTag t, int a) {
        if (a == 0 && spend(p, 60)) {
            int i = t.getInt("wx") % 3;
            t.putInt("wx", i + 1);
            switch (i) {
                case 0 -> lv.setWeatherParameters(6000, 0, false, false);
                case 1 -> lv.setWeatherParameters(0, 6000, true, false);
                default -> lv.setWeatherParameters(0, 6000, true, true);
            }
        } else if (a == 1 && spend(p, 60)) {
            Vec3 c = aim(p, 30);
            Random r = new Random();
            for (LivingEntity e : lv.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(8 * m(p, Power.WEATHER)), x -> x != p)) {
                e.setDeltaMovement((r.nextDouble() - 0.5) * 2, 1.4, (r.nextDouble() - 0.5) * 2);
                e.hurtMarked = true;
            }
            particles(lv, ParticleTypes.CLOUD, c.add(0, 2, 0), 200, 2.5, 0.3);
        }
    }

    private static void terra(ServerPlayer p, ServerLevel lv, int a) {
        if (a == 0) {
            BlockHitResult h = look(p, 40);
            if (h.getType() != HitResult.Type.BLOCK || !world() || !spend(p, 40)) return;
            BlockPos base = h.getBlockPos();
            BlockState st = lv.getBlockState(base);
            if (st.getDestroySpeed(lv, base) < 0) st = Blocks.STONE.defaultBlockState();
            int hgt = (int) (6 * m(p, Power.TERRA));
            for (int i = 1; i <= hgt; i++) {
                BlockPos bp = base.above(i);
                if (lv.getBlockState(bp).canBeReplaced()) lv.setBlockAndUpdate(bp, st);
            }
            for (Entity e : lv.getEntitiesOfClass(Entity.class, new AABB(base.above()).expandTowards(0, 6, 0)))
                { e.setDeltaMovement(e.getDeltaMovement().add(0, 1.3, 0)); e.hurtMarked = true; }
        } else if (a == 1 && spend(p, 100)) {
            Random r = new Random();
            for (int i = 0; i < 60 && world(); i++) {
                BlockPos top = lv.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        p.blockPosition().offset(r.nextInt(21) - 10, 0, r.nextInt(21) - 10)).below();
                if (lv.getBlockState(top).getDestroySpeed(lv, top) >= 0) lv.destroyBlock(top, false);
            }
            for (LivingEntity e : lv.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(12), x -> x != p)) {
                e.hurt(lv.damageSources().magic(), 4f);
                e.setDeltaMovement(e.getDeltaMovement().add(0, 0.6, 0));
                e.hurtMarked = true;
            }
            particles(lv, ParticleTypes.POOF, p.position(), 150, 6, 0.1);
            lv.playSound(null, p.blockPosition(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 1f, 0.5f);
        }
    }

    private static void cryo(ServerPlayer p, ServerLevel lv, CompoundTag t, int a) {
        if (a == 0 && spend(p, 50)) {
            if (world()) {
                BlockPos o = p.blockPosition();
                for (BlockPos bp : BlockPos.betweenClosed(o.offset(-(int) (6 * m(p, Power.CRYO)), -3, -(int) (6 * m(p, Power.CRYO))), o.offset((int) (6 * m(p, Power.CRYO)), 3, (int) (6 * m(p, Power.CRYO))))) {
                    BlockState bs = lv.getBlockState(bp);
                    if (bs.is(Blocks.WATER)) lv.setBlockAndUpdate(bp, Blocks.ICE.defaultBlockState());
                    else if (bs.is(Blocks.LAVA)) lv.setBlockAndUpdate(bp, Blocks.OBSIDIAN.defaultBlockState());
                }
            }
            for (LivingEntity e : lv.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(8),
                    x -> x != p && !(x instanceof Player))) {
                e.setTicksFrozen(e.getTicksRequiredToFreeze() + 200);
                e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 200, 10));
            }
            particles(lv, ParticleTypes.SNOWFLAKE, p.position().add(0, 1, 0), 200, 4, 0.1);
        } else if (a == 1) t.putBoolean("frost", !t.getBoolean("frost"));
    }

    private static void mind(ServerPlayer p, ServerLevel lv, int a) {
        LivingEntity e = target(p, 30);
        if (e == null) return;
        if (a == 0 && e instanceof Mob m && m instanceof Enemy && spend(p, 60)) {
            AllyManager.ALLIES.put(m.getUUID(), new AllyManager.AllyInfo(p.getUUID(), lv.getGameTime() + (long) (2400 * m(p, Power.MIND)), false));
            m.setTarget(null);
            particles(lv, ParticleTypes.HEART, m.position().add(0, m.getBbHeight() + 0.3, 0), 8, 0.4, 0.1);
        } else if (a == 1 && e instanceof Villager && spend(p, 30)) {
            p.addEffect(new MobEffectInstance(MobEffects.HERO_OF_THE_VILLAGE, 6000, 2));
            particles(lv, ParticleTypes.HAPPY_VILLAGER, e.position().add(0, 1.5, 0), 15, 0.4, 0.1);
        }
    }

    private static void clones(ServerPlayer p, ServerLevel lv) {
        int n = 2 + PowerData.rank(p, Power.CLONES);
        long dur = (long) (600 * m(p, Power.CLONES));
        for (int i = 0; i < n; i++) {
            Husk h = EntityType.HUSK.create(lv); // husks don't burn in daylight
            if (h == null) continue;
            double ang = i * (Math.PI * 2 / n);
            h.moveTo(p.getX() + Math.cos(ang) * 2, p.getY(), p.getZ() + Math.sin(ang) * 2);
            for (EquipmentSlot s : EquipmentSlot.values()) {
                h.setItemSlot(s, p.getItemBySlot(s).copy());
                h.setDropChance(s, 0f);
            }
            h.setCustomName(p.getName());
            h.setPersistenceRequired();
            lv.addFreshEntity(h);
            AllyManager.ALLIES.put(h.getUUID(), new AllyManager.AllyInfo(p.getUUID(), lv.getGameTime() + dur, true));
            particles(lv, ParticleTypes.SMOKE, h.position().add(0, 1, 0), 20, 0.3, 0.05);
        }
    }

    private static void life(ServerPlayer p, ServerLevel lv) {
        revivePets(p, lv);
        for (LivingEntity e : lv.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(8),
                x -> x instanceof Player || (x instanceof TamableAnimal ta && ta.isTame()))) e.heal(10f * (float) m(p, Power.LIFE));
        BlockPos o = p.blockPosition();
        ItemStack bone = new ItemStack(Items.BONE_MEAL, 64);
        for (BlockPos bp : BlockPos.betweenClosed(o.offset(-8, -2, -8), o.offset(8, 3, 8)))
            BoneMealItem.applyBonemeal(bone, lv, bp.immutable(), p);
        particles(lv, ParticleTypes.HAPPY_VILLAGER, p.position().add(0, 1, 0), 80, 4, 0.1);
    }

    private static void omni(ServerPlayer p, ServerLevel lv) {
        double r = 64 * m(p, Power.OMNI);
        for (LivingEntity e : lv.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(r), x -> x != p))
            e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 400, 0, false, false, false));
        p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 400, 0, false, false, false));
        List<int[]> boxes = new ArrayList<>();
        int cx = p.getBlockX() >> 4, cz = p.getBlockZ() >> 4;
        for (int dx = -8; dx <= 8; dx++) for (int dz = -8; dz <= 8; dz++) {
            LevelChunk ch = lv.getChunkSource().getChunkNow(cx + dx, cz + dz);
            if (ch == null) continue;
            for (StructureStart st : ch.getAllStarts().values()) {
                if (!st.isValid()) continue;
                BoundingBox b = st.getBoundingBox();
                boxes.add(new int[]{b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ()});
            }
        }
        Net.CH.send(PacketDistributor.PLAYER.with(() -> p), new Net.OmniPkt(400, boxes)); // client also highlights ores
    }

    private static void scale(ServerPlayer p, int a) {
        float cur = ScaleState.get(p);
        if (cur == 1f && !spend(p, 15)) return;
        if (a == 0) applyScale(p, cur > 1f ? 1f : 3f);       // giant
        else if (a == 1) applyScale(p, cur < 1f ? 1f : 0.25f); // tiny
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

    private static void apocalypse(ServerPlayer p, ServerLevel lv) {
        Vec3 c = aim(p, 120);
        Random r = new Random();
        for (int i = 0; i < (int) (30 * m(p, Power.APOCALYPSE)); i++) {
            LargeFireball f = new LargeFireball(lv, p, 0, -1, 0, 1);
            f.moveTo(c.x + r.nextInt(41) - 20, c.y + 40 + r.nextInt(30), c.z + r.nextInt(41) - 20);
            lv.addFreshEntity(f);
        }
    }

    // ------------------------------------------------------------------ PRISON

    record Cell(ServerLevel lv, BlockPos o) {
        Vec3 spawn() { return new Vec3(o.getX() + 0.5, o.getY(), o.getZ() + 0.5); }
    }

    /** 7x7x6 bedrock cell with iron-bar windows and a sea lantern. Interior is 5x5x4. */
    private static void build(ServerLevel lv, BlockPos o) {
        for (int x = -3; x <= 3; x++) for (int y = -1; y <= 4; y++) for (int z = -3; z <= 3; z++) {
            if (!(Math.abs(x) == 3 || Math.abs(z) == 3 || y == -1 || y == 4)) continue;
            BlockState s = Blocks.BEDROCK.defaultBlockState();
            if (y >= 1 && y <= 2 && ((Math.abs(x) == 3 && z == 0) || (Math.abs(z) == 3 && x == 0))) s = Blocks.IRON_BARS.defaultBlockState();
            if (y == 4 && x == 0 && z == 0) s = Blocks.SEA_LANTERN.defaultBlockState();
            BlockPos bp = o.offset(x, y, z);
            if (!lv.getBlockState(bp).is(s.getBlock())) lv.setBlock(bp, s, 2);
        }
    }

    private static Cell cell(ServerPlayer p) {
        CompoundTag t = PowerData.tag(p);
        if (t.contains("prison")) {
            CompoundTag c = t.getCompound("prison");
            ServerLevel l = p.server.getLevel(ResourceKey.create(Registries.DIMENSION, new ResourceLocation(c.getString("dim"))));
            if (l != null) {
                BlockPos o = new BlockPos(c.getInt("x"), c.getInt("y"), c.getInt("z"));
                build(l, o);
                return new Cell(l, o);
            }
        }
        ServerLevel l = p.serverLevel();
        BlockPos o = new BlockPos(p.getBlockX(), l.getMaxBuildHeight() - 14, p.getBlockZ()); // floating cell in the sky
        CompoundTag c = new CompoundTag();
        c.putString("dim", l.dimension().location().toString());
        c.putInt("x", o.getX()); c.putInt("y", o.getY()); c.putInt("z", o.getZ());
        t.put("prison", c);
        build(l, o);
        return new Cell(l, o);
    }

    private static void prison(ServerPlayer p, ServerLevel lv, CompoundTag t, int a) {
        if (a == 0) { // go to the prison / come back
            Cell c = cell(p);
            boolean inside = p.level() == c.lv() && p.blockPosition().distSqr(c.o()) < 64;
            if (inside && t.contains("pback")) {
                CompoundTag b = t.getCompound("pback");
                ServerLevel bl = p.server.getLevel(ResourceKey.create(Registries.DIMENSION, new ResourceLocation(b.getString("dim"))));
                t.remove("pback");
                if (bl != null) tp(p, bl, new Vec3(b.getDouble("x"), b.getDouble("y"), b.getDouble("z")));
            } else if (!inside && spend(p, 25)) {
                CompoundTag b = new CompoundTag();
                b.putString("dim", lv.dimension().location().toString());
                b.putDouble("x", p.getX()); b.putDouble("y", p.getY()); b.putDouble("z", p.getZ());
                t.put("pback", b);
                tp(p, c.lv(), c.spawn());
            }
        } else if (a == 1) { // send the target in
            LivingEntity e = target(p, 50);
            if (e == null || !spend(p, 25)) return;
            Cell c = cell(p);
            Random r = new Random();
            Vec3 at = c.spawn().add(r.nextInt(5) - 2, 0, r.nextInt(5) - 2);
            if (e instanceof ServerPlayer sp) {
                CompoundTag st = PowerData.tag(sp);
                CompoundTag ret = new CompoundTag();
                ret.putString("dim", sp.serverLevel().dimension().location().toString());
                ret.putDouble("x", sp.getX()); ret.putDouble("y", sp.getY()); ret.putDouble("z", sp.getZ());
                if (!sp.getTags().contains(PRISONER_TAG)) st.put("pret", ret);
                sp.addTag(PRISONER_TAG);
                sp.displayClientMessage(Component.translatable("msg.godless.imprisoned"), false);
            }
            particles(lv, ParticleTypes.PORTAL, e.position().add(0, 1, 0), 60, 0.4, 0.5);
            Entity moved = tp(e, c.lv(), at);
            if (moved instanceof Mob m) m.setPersistenceRequired();
        } else if (a == 2) { // release everyone in the cell
            Cell c = cell(p);
            AABB box = new AABB(c.o().offset(-3, -1, -3), c.o().offset(4, 5, 4));
            for (LivingEntity e : c.lv().getEntitiesOfClass(LivingEntity.class, box, x -> x != p)) {
                if (e instanceof ServerPlayer sp) freePlayer(sp);
                else tp(e, lv, p.position().add(p.getLookAngle().scale(2)));
            }
        }
    }

    public static void freePlayer(ServerPlayer sp) {
        sp.removeTag(PRISONER_TAG);
        CompoundTag st = PowerData.tag(sp);
        if (st.contains("pret")) {
            CompoundTag b = st.getCompound("pret");
            ServerLevel l = sp.server.getLevel(ResourceKey.create(Registries.DIMENSION, new ResourceLocation(b.getString("dim"))));
            st.remove("pret");
            if (l != null) { tp(sp, l, new Vec3(b.getDouble("x"), b.getDouble("y"), b.getDouble("z"))); return; }
        }
        ServerLevel o = sp.server.overworld();
        BlockPos s = o.getSharedSpawnPos();
        tp(sp, o, Vec3.atBottomCenterOf(s));
    }

    // ------------------------------------------------------------------ ranks, achievements, pets, pocket dimension

    /** Rank multiplier: x1.0 / x1.5 / x2.0 */
    static double m(ServerPlayer p, Power pw) { return 1.0 + 0.5 * (PowerData.rank(p, pw) - 1); }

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

    private record Pet(CompoundTag nbt, long time) { }
    private static final Map<UUID, List<Pet>> DEAD_PETS = new HashMap<>();

    public static void recordPet(TamableAnimal ta) {
        if (ta.getOwnerUUID() == null || ta.level().isClientSide) return;
        CompoundTag n = new CompoundTag();
        if (ta.saveAsPassenger(n))
            DEAD_PETS.computeIfAbsent(ta.getOwnerUUID(), k -> new ArrayList<>()).add(new Pet(n, ta.level().getGameTime()));
    }

    private static void revivePets(ServerPlayer p, ServerLevel lv) {
        List<Pet> l = DEAD_PETS.get(p.getUUID());
        if (l == null) return;
        long now = lv.getGameTime();
        for (Pet pet : l) {
            if (now - pet.time() > 6000) continue; // died within the last 5 minutes
            CompoundTag n = pet.nbt().copy();
            n.putFloat("Health", 20f);
            n.putShort("DeathTime", (short) 0);
            n.remove("UUID");
            EntityType.create(n, lv).ifPresent(en -> {
                en.moveTo(p.getX(), p.getY(), p.getZ());
                if (en instanceof LivingEntity le) le.setHealth(le.getMaxHealth());
                lv.addFreshEntity(en);
                particles(lv, ParticleTypes.TOTEM_OF_UNDYING, en.position().add(0, 1, 0), 30, 0.4, 0.3);
            });
        }
        l.clear();
    }

    /** Personal pocket dimension (godless:pocket, defined by the mod's datapack). /godless pocket toggles in/out. */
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
}
