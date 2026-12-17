package dev.godless;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.LargeFireball;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;

import java.util.*;

import static dev.godless.PowerHandler.*;

/** The three abilities (R / G / H = 0 / 1 / 2) of every power. */
final class PowerAbilities {
    private PowerAbilities() { }

    static void run(ServerPlayer p, Power pw, int a) {
        ServerLevel lv = p.serverLevel();
        CompoundTag t = PowerData.tag(p);
        int col = PowerStyle.color(pw.ordinal());
        boolean free = (a == 0 && (pw == Power.TIME || pw == Power.SUPERSPEED || pw == Power.HEAT || pw == Power.SONIC || pw == Power.GRAVITY))
                || (a == 1 && (pw == Power.GRAVITY || pw == Power.CRYO)) || (a == 2 && pw == Power.CLONES);
        if (free) PowerHandler.cast(p, pw);
        switch (pw) {
            case CELESTIAL -> cel(p, lv, t, a, col);
            case TIME -> tim(p, lv, t, a, col);
            case REALITY -> rea(p, lv, t, a, col);
            case MATTER -> mat(p, lv, a, col);
            case TELEKINESIS -> tel(p, lv, a, col);
            case SUPERSPEED -> spd(p, lv, a, col);
            case HEAT -> hea(p, lv, a, col);
            case VOID -> voi(p, lv, a, col);
            case ELECTRO -> ele(p, lv, t, a, col);
            case SONIC -> son(p, lv, a, col);
            case CHAINS -> cha(p, lv, a, col);
            case GRAVITY -> gra(p, lv, t, a, col);
            case PHASE -> pha(p, lv, t, a, col);
            case RIFT -> rif(p, lv, t, a, col);
            case WEATHER -> wea(p, lv, t, a, col);
            case TERRA -> ter(p, lv, a, col);
            case CRYO -> cry(p, lv, t, a, col);
            case MIND -> min(p, lv, a, col);
            case CLONES -> clo(p, lv, a, col);
            case LIFE -> lif(p, lv, a, col);
            case OMNI -> omn(p, lv, a, col);
            case SCALE -> sca(p, lv, a, col);
            case APOCALYPSE -> apo(p, lv, a, col);
            case PRISON -> pri(p, lv, t, a, col);
            case SHACKLES -> sha(p, lv, a, col);
            default -> { }
        }
    }

    private static Vec3 center(Entity e) { return e.position().add(0, e.getBbHeight() / 2, 0); }

    // ------------------------------------------------------------ CELESTIAL: take body / throw it / supernova
    private static void cel(ServerPlayer p, ServerLevel lv, CompoundTag t, int a, int col) {
        Vec3 eye = p.getEyePosition();
        double mu = PowerHandler.m(p, Power.CELESTIAL);
        if (a == 0) {
            if (t.getInt("cel") != 0 || !use(p, 50)) return;
            t.putInt("cel", (lv.getDayTime() % 24000) < 12000 ? 1 : 2);
            Fx.pillar(lv, p.position(), col, 40, 3f, 40);
            Fx.sphere(lv, eye, col, 3.5f, 16);
            Fx.flash(lv, eye, 0xFFE08A, 0.55f, 14);
            sound(lv, p.position(), SoundEvents.BEACON_POWER_SELECT, 1.5f, 0.7f);
            PowerData.sync(p);
        } else if (a == 1) {
            if (t.getInt("cel") == 0) return;
            Vec3 at = aim(p, 200);
            lv.explode(p, at.x, at.y, at.z, (float) (14 * mu), world() ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.NONE);
            Fx.beam(lv, at.add(0, 90, 0), at, col, 4f, 22);
            Fx.sphere(lv, at, 0xFFAA33, (float) (20 * mu), 28);
            Fx.ring(lv, at.add(0, 0.2, 0), col, (float) (26 * mu), 34);
            Fx.pillar(lv, at, 0xFFE9A0, 70, 5f, 30);
            Fx.flash(lv, at, 0xFFFFFF, 0.95f, 20);
            Fx.shake(lv, at, 3f, 36);
            sound(lv, at, SoundEvents.GENERIC_EXPLODE, 3f, 0.6f);
            t.putInt("cel", 0);
            PowerData.sync(p);
        } else {
            if (!use(p, 100)) return;
            Vec3 c = p.position();
            double r = 12 * mu;
            Fx.sphere(lv, c.add(0, 1, 0), 0xFFD24A, (float) r, 20);
            Fx.ring(lv, c.add(0, 0.1, 0), col, (float) r, 26);
            Fx.flash(lv, eye, 0xFFE9A0, 0.6f, 10);
            Fx.shake(lv, c, 1.8f, 20);
            for (LivingEntity e : lv.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(r), x -> x != p)) {
                e.hurt(lv.damageSources().magic(), 10f);
                knock(e, c, 1.6, 0.5);
            }
            sound(lv, c, SoundEvents.GENERIC_EXPLODE, 1.2f, 1.4f);
        }
    }

    // ------------------------------------------------------------ TIME: hold-accelerate / mark / rewind
    private static void tim(ServerPlayer p, ServerLevel lv, CompoundTag t, int a, int col) {
        if (a == 0) {
            Fx.sigil(lv, p.position().add(0, 0.05, 0), col, 3f, 30);
            sound(lv, p.position(), SoundEvents.AMETHYST_BLOCK_CHIME, 1f, 0.5f);
        } else if (a == 1) {
            if (!use(p, 10)) return;
            CompoundTag m = new CompoundTag();
            m.putString("dim", lv.dimension().location().toString());
            m.putDouble("x", p.getX()); m.putDouble("y", p.getY()); m.putDouble("z", p.getZ());
            m.putFloat("hp", p.getHealth());
            m.putLong("time", lv.getDayTime());
            t.put("mark", m);
            Fx.pillar(lv, p.position(), col, 6, 1.2f, 30);
            Fx.ring(lv, p.position().add(0, 0.1, 0), col, 3f, 24);
            sound(lv, p.position(), SoundEvents.BELL_BLOCK, 1f, 1.4f);
        } else {
            if (!t.contains("mark") || !use(p, 20)) return;
            Vec3 from = p.position();
            if (PowerHandler.rewind(p)) {
                Fx.beam(lv, from.add(0, 1, 0), p.position().add(0, 1, 0), col, 1.5f, 20);
                Fx.flash(lv, p.position(), 0xFFE9A0, 0.5f, 12);
                Fx.sphere(lv, p.position().add(0, 1, 0), col, 5f, 18);
                sound(lv, p.position(), SoundEvents.BEACON_DEACTIVATE, 1.2f, 1.5f);
            }
        }
    }

    // ------------------------------------------------------------ REALITY: biome swap / day cycle / glitch shuffle
    private static void rea(ServerPlayer p, ServerLevel lv, CompoundTag t, int a, int col) {
        double mu = PowerHandler.m(p, Power.REALITY);
        if (a == 0) {
            if (!use(p, 80)) return;
            int i = t.getInt("bio");
            t.putInt("bio", i + 1);
            setBiome(lv, p.blockPosition(), 3, BIOMES.get(i % BIOMES.size()));
            Fx.sphere(lv, p.position().add(0, 1, 0), col, 40f, 40);
            Fx.ring(lv, p.position().add(0, 0.1, 0), col, 50f, 44);
            Fx.flash(lv, p.position(), col, 0.5f, 16);
            Fx.shake(lv, p.position(), 1.2f, 24);
            particles(lv, ParticleTypes.ENCHANT, p.position().add(0, 1, 0), 120, 3, 0.5);
            sound(lv, p.position(), SoundEvents.BEACON_ACTIVATE, 1.5f, 0.8f);
        } else if (a == 1) {
            if (!use(p, 40)) return;
            long dt = lv.getDayTime(), base = dt - dt % 24000;
            int i = t.getInt("tod");
            t.putInt("tod", i + 1);
            long[] times = {0, 6000, 12000, 18000};
            lv.setDayTime(base + times[i % 4]);
            Fx.pillar(lv, p.position(), 0xFFE08A, 50, 6f, 30);
            Fx.flash(lv, p.position(), 0xFFE9A0, 0.4f, 12);
            sound(lv, p.position(), SoundEvents.AMETHYST_BLOCK_CHIME, 1.5f, 0.6f);
        } else {
            if (!use(p, 60)) return;
            List<LivingEntity> l = lv.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(16 * mu),
                    x -> x != p && !(x instanceof Player));
            if (l.size() > 12) l = l.subList(0, 12);
            int n = l.size();
            if (n < 2) return;
            Vec3[] pos = new Vec3[n];
            for (int i = 0; i < n; i++) pos[i] = l.get(i).position();
            for (int i = 0; i < n; i++) {
                Vec3 to = pos[(i + 1) % n];
                Fx.arc(lv, pos[i].add(0, 1, 0), to.add(0, 1, 0), col, 10);
                particles(lv, ParticleTypes.REVERSE_PORTAL, pos[i].add(0, 1, 0), 15, 0.4, 0.2);
                tp(l.get(i), lv, to);
            }
            Fx.flash(lv, p.position(), col, 0.3f, 8);
        }
    }

    // ------------------------------------------------------------ MATTER: dust target / dust everything / atomize blocks
    private static void mat(ServerPlayer p, ServerLevel lv, int a, int col) {
        double mu = PowerHandler.m(p, Power.MATTER);
        if (a == 0) {
            LivingEntity e = target(p, 40);
            if (e == null || !use(p, 15)) return;
            Fx.sphere(lv, center(e), col, 2.5f, 12);
            matterFx(lv, e);
            erase(lv, e);
        } else if (a == 1) {
            if (!use(p, 60)) return;
            double r = 10 * mu;
            for (LivingEntity e : lv.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(r),
                    x -> x != p && !(x instanceof Player))) { matterFx(lv, e); erase(lv, e); }
            Fx.sphere(lv, p.position().add(0, 1, 0), col, (float) r, 18);
            Fx.ring(lv, p.position().add(0, 0.1, 0), col, (float) r, 22);
            Fx.shake(lv, p.position(), 1.2f, 16);
        } else {
            if (!world() || !use(p, 50)) return;
            Vec3 at = aim(p, 40);
            BlockPos c = BlockPos.containing(at);
            int r = (int) Math.ceil(3 * mu);
            for (int dx = -r; dx <= r; dx++) for (int dy = -r; dy <= r; dy++) for (int dz = -r; dz <= r; dz++) {
                if (dx * dx + dy * dy + dz * dz > r * r) continue;
                BlockPos bp = c.offset(dx, dy, dz);
                BlockState bs = lv.getBlockState(bp);
                if (!bs.isAir() && bs.getDestroySpeed(lv, bp) >= 0) lv.destroyBlock(bp, false);
            }
            Fx.sphere(lv, at, col, r + 1f, 16);
            particles(lv, ParticleTypes.ASH, at, 200, r, 0.1);
            sound(lv, at, SoundEvents.SOUL_ESCAPE, 1.2f, 0.6f);
        }
    }

    // ------------------------------------------------------------ TELEKINESIS: grab / throw / crush
    private static void tel(ServerPlayer p, ServerLevel lv, int a, int col) {
        Entity g = grabbed(p);
        if (a == 0) {
            if (g != null) { GRABBED.remove(p.getUUID()); return; }
            LivingEntity e = target(p, 30);
            if (e != null && use(p, 10)) {
                GRABBED.put(p.getUUID(), e.getUUID());
                Fx.arc(lv, p.getEyePosition().add(0, -0.4, 0), center(e), col, 12);
                Fx.sphere(lv, center(e), col, 1.8f, 12);
                sound(lv, center(e), SoundEvents.ENCHANTMENT_TABLE_USE, 1f, 1.2f);
            }
        } else if (a == 1) {
            if (g == null || !use(p, 10)) return;
            GRABBED.remove(p.getUUID());
            Vec3 look = p.getLookAngle();
            g.setDeltaMovement(look.scale(3.5));
            g.hurtMarked = true;
            Fx.beam(lv, center(g), center(g).add(look.scale(14)), col, 1.2f, 10);
            sound(lv, center(g), SoundEvents.FIRECHARGE_USE, 1f, 0.8f);
        } else {
            if (g == null || !use(p, 25)) return;
            GRABBED.remove(p.getUUID());
            Vec3 c = center(g);
            Fx.sphere(lv, c, col, 4f, 14);
            Fx.ring(lv, c, col, 4f, 14);
            Fx.flash(lv, c, col, 0.35f, 8);
            Fx.shake(lv, c, 1.2f, 12);
            ring(lv, ParticleTypes.REVERSE_PORTAL, c, 1.0, 40);
            sound(lv, c, SoundEvents.GENERIC_EXPLODE, 1f, 1.6f);
            g.hurt(lv.damageSources().magic(), 40f);
        }
    }

    // ------------------------------------------------------------ SUPERSPEED: hold / dash / local time freeze
    private static void spd(ServerPlayer p, ServerLevel lv, int a, int col) {
        double mu = PowerHandler.m(p, Power.SUPERSPEED);
        if (a == 0) {
            Fx.sigil(lv, p.position().add(0, 0.05, 0), col, 2.5f, 20);
        } else if (a == 1) {
            if (!use(p, 30)) return;
            Vec3 look = p.getLookAngle(), from = p.position();
            p.setDeltaMovement(look.x * 3.5, Math.max(look.y * 1.2, 0.15), look.z * 3.5);
            p.hurtMarked = true;
            AABB box = p.getBoundingBox().expandTowards(look.scale(12)).inflate(1.2);
            for (LivingEntity e : lv.getEntitiesOfClass(LivingEntity.class, box, x -> x != p)) {
                e.hurt(lv.damageSources().playerAttack(p), (float) (8 * mu));
                knock(e, from, 1.0, 0.3);
            }
            Fx.beam(lv, from.add(0, 1, 0), from.add(look.scale(12)).add(0, 1, 0), col, 1.4f, 14);
            Fx.ring(lv, from.add(0, 0.1, 0), col, 4f, 14);
            sound(lv, from, SoundEvents.ELYTRA_FLYING, 1.5f, 1.5f);
        } else {
            if (!use(p, 60)) return;
            double r = 20 * mu;
            long until = lv.getGameTime() + (long) (100 * mu);
            for (Mob m : lv.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(r))) {
                m.setNoAi(true);
                AllyManager.FROZEN.put(m.getUUID(), until);
                particles(lv, ParticleTypes.SNOWFLAKE, center(m), 10, 0.4, 0.02);
            }
            Fx.sphere(lv, p.position().add(0, 1, 0), col, (float) r, 30);
            Fx.flash(lv, p.position(), 0xFFFFFF, 0.5f, 12);
            sound(lv, p.position(), SoundEvents.AMETHYST_BLOCK_CHIME, 2f, 0.5f);
        }
    }

    // ------------------------------------------------------------ HEAT: hold laser / pulse / mega beam
    private static void hea(ServerPlayer p, ServerLevel lv, int a, int col) {
        double mu = PowerHandler.m(p, Power.HEAT);
        if (a == 0) {
            Fx.sigil(lv, p.position().add(0, 0.05, 0), col, 2f, 16);
        } else if (a == 1) {
            if (!use(p, 40)) return;
            double r = 9 * mu;
            Vec3 c = p.position().add(0, 1, 0);
            for (LivingEntity e : lv.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(r), x -> x != p)) {
                e.hurt(lv.damageSources().playerAttack(p), (float) (7 * mu));
                e.setSecondsOnFire(6);
                Fx.arc(lv, c, center(e), col, 8);
            }
            Fx.ring(lv, p.position().add(0, 0.1, 0), col, (float) r, 20);
            Fx.sphere(lv, c, 0xFFAA33, (float) (r * 0.7), 14);
            Fx.flash(lv, c, 0xFF6A33, 0.35f, 8);
            sound(lv, p.position(), SoundEvents.BLAZE_SHOOT, 1.5f, 0.7f);
        } else {
            if (!use(p, 120)) return;
            Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
            BlockHitResult h = look(p, 80);
            Vec3 end = h.getType() == HitResult.Type.BLOCK ? h.getLocation() : eye.add(look.scale(80));
            Fx.beam(lv, eye.add(look.scale(0.5)).add(0, -0.18, 0), end, col, 4f, 18);
            double len = end.distanceTo(eye);
            Set<LivingEntity> hit = new HashSet<>();
            for (double d = 1; d <= len; d += 1) {
                Vec3 pt = eye.add(look.scale(d));
                hit.addAll(lv.getEntitiesOfClass(LivingEntity.class, new AABB(pt, pt).inflate(1.2), x -> x != p));
            }
            for (LivingEntity e : hit) { e.hurt(lv.damageSources().playerAttack(p), (float) (25 * mu)); e.setSecondsOnFire(8); }
            lv.explode(p, end.x, end.y, end.z, (float) (4 * mu), world() ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.NONE);
            Fx.sphere(lv, end, col, 8f, 20);
            Fx.flash(lv, end, 0xFFAA66, 0.7f, 14);
            Fx.shake(lv, end, 2.2f, 24);
            sound(lv, p.position(), SoundEvents.GENERIC_EXPLODE, 2f, 0.7f);
        }
    }

    // ------------------------------------------------------------ VOID: erase target / erase area / void shroud
    private static void voi(ServerPlayer p, ServerLevel lv, int a, int col) {
        double mu = PowerHandler.m(p, Power.VOID);
        if (a == 0) {
            voidErase(p, lv, col);
        } else if (a == 1) {
            if (!use(p, 70)) return;
            double r = 6 * mu;
            for (LivingEntity e : lv.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(r),
                    x -> x != p && !(x instanceof Player))) {
                particles(lv, ParticleTypes.SQUID_INK, center(e), 40, 0.4, 0.05);
                Fx.arc(lv, p.getEyePosition().add(0, -0.4, 0), center(e), col, 8);
                erase(lv, e);
            }
            Fx.sphere(lv, p.position().add(0, 1, 0), col, (float) r, 18);
            Fx.ring(lv, p.position().add(0, 0.1, 0), col, (float) r, 20);
            sound(lv, p.position(), SoundEvents.ENDERMAN_TELEPORT, 1.5f, 0.4f);
        } else {
            if (!use(p, 50)) return;
            double r = 12 * mu;
            for (LivingEntity e : lv.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(r), x -> x != p)) {
                e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 200, 0));
                e.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 200, 0));
                e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 200, 2));
            }
            Fx.sphere(lv, p.position().add(0, 1, 0), 0x3A1C6B, (float) r, 36);
            Fx.sigil(lv, p.position().add(0, 0.05, 0), col, (float) (r * 0.5), 40);
            Fx.shake(lv, p.position(), 1f, 20);
            sound(lv, p.position(), SoundEvents.WARDEN_SONIC_CHARGE, 1.5f, 0.6f);
        }
    }

    // ------------------------------------------------------------ ELECTRO: flight / lightning / thunder dive
    private static void ele(ServerPlayer p, ServerLevel lv, CompoundTag t, int a, int col) {
        if (a == 0) {
            boolean on = !t.getBoolean("elec");
            if (on && !use(p, 10)) return;
            t.putBoolean("elec", on);
            if (on) {
                setFly(p, true);
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
                Fx.pillar(lv, p.position(), col, 12, 1.5f, 16);
                Fx.sphere(lv, p.position().add(0, 1, 0), col, 3f, 12);
            } else setFly(p, false);
        } else if (a == 1) {
            if (!use(p, 20)) return;
            Vec3 at = aim(p, 120);
            bolt(lv, at, p);
            Fx.arc(lv, at.add(0, 70, 0), at, col, 14);
            Fx.arc(lv, at.add(3, 60, 1), at, 0xFFFFFF, 10);
            Fx.sphere(lv, at, col, 4f, 10);
            Fx.flash(lv, at, 0xCFFFFF, 0.5f, 6);
            Fx.shake(lv, at, 1.5f, 12);
        } else {
            if (!use(p, 25)) return;
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            p.setDeltaMovement(0, -4, 0);
            p.hurtMarked = true;
            t.putBoolean("dive", true);
            Fx.beam(lv, p.position().add(0, 25, 0), p.position(), col, 1.5f, 12);
        }
    }

    // ------------------------------------------------------------ SONIC: hold flight / shockwave / dash
    private static void son(ServerPlayer p, ServerLevel lv, int a, int col) {
        double mu = PowerHandler.m(p, Power.SONIC);
        if (a == 0) {
            Fx.sigil(lv, p.position().add(0, 0.05, 0), col, 2f, 16);
        } else if (a == 1) {
            if (!use(p, 40)) return;
            double r = 14 * mu;
            Vec3 c = p.position();
            for (LivingEntity e : lv.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(r), x -> x != p)) {
                e.hurt(lv.damageSources().sonicBoom(p), 6f);
                knock(e, c, 2.2, 0.6);
            }
            Fx.ring(lv, c.add(0, 0.2, 0), col, (float) r, 20);
            Fx.ring(lv, c.add(0, 1.2, 0), 0xFFFFFF, (float) (r * 0.7), 16);
            Fx.sphere(lv, c.add(0, 1, 0), col, (float) (r * 0.6), 14);
            Fx.shake(lv, c, 2f, 18);
            ring(lv, ParticleTypes.CLOUD, c.add(0, 1, 0), 3, 60);
            particles(lv, ParticleTypes.SONIC_BOOM, c.add(0, 1, 0), 1, 0, 0);
            sound(lv, c, SoundEvents.WARDEN_SONIC_BOOM, 2f, 1f);
        } else {
            if (!use(p, 35)) return;
            Vec3 look = p.getLookAngle(), from = p.position();
            p.setDeltaMovement(look.scale(5.0));
            p.hurtMarked = true;
            for (LivingEntity e : lv.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().expandTowards(look.scale(14)).inflate(1.5), x -> x != p)) {
                e.hurt(lv.damageSources().sonicBoom(p), (float) (8 * mu));
                knock(e, from, 1.4, 0.4);
            }
            Fx.beam(lv, from.add(0, 1, 0), from.add(look.scale(14)).add(0, 1, 0), col, 2f, 12);
            Fx.ring(lv, from.add(0, 1, 0), col, 5f, 12);
            particles(lv, ParticleTypes.SONIC_BOOM, from.add(0, 1, 0), 1, 0, 0);
            sound(lv, from, SoundEvents.WARDEN_SONIC_BOOM, 1.5f, 1.3f);
        }
    }

    // ------------------------------------------------------------ CHAINS: chain / inferno / pull
    private static void cha(ServerPlayer p, ServerLevel lv, int a, int col) {
        double mu = PowerHandler.m(p, Power.CHAINS);
        if (a == 0) {
            LivingEntity e = target(p, 30);
            if (e == null || !use(p, 40)) return;
            Vec3 c = center(e);
            Fx.arc(lv, p.getEyePosition().add(0, -0.4, 0), c, col, 12);
            Fx.pillar(lv, e.position(), col, 12, 1.2f, 24);
            Fx.sphere(lv, c, col, 3f, 14);
            ring(lv, ParticleTypes.FLAME, c, 1.0, 40);
            sound(lv, c, SoundEvents.CHAIN_PLACE, 1.5f, 0.6f);
            if (e instanceof Player) {
                ServerLevel el = (ServerLevel) e.level();
                CageManager.get(el).create(el, e.blockPosition(), el.getGameTime() + 6000); // 5 min iron cage
            } else {
                e.setSecondsOnFire(30);
                BlockPos bp = e.blockPosition();
                if (world() && lv.getBlockState(bp).isAir()) lv.setBlockAndUpdate(bp, Blocks.FIRE.defaultBlockState());
                e.hurt(lv.damageSources().inFire(), 4f);
            }
        } else if (a == 1) {
            if (!use(p, 60)) return;
            double r = 8 * mu;
            Vec3 c = p.position();
            for (LivingEntity e : lv.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(r), x -> x != p)) {
                e.setSecondsOnFire(8);
                e.hurt(lv.damageSources().inFire(), 4f);
            }
            Random rnd = new Random();
            for (int i = 0; i < 25 && world(); i++) {
                BlockPos fp = lv.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        p.blockPosition().offset(rnd.nextInt((int) (2 * r) + 1) - (int) r, 0, rnd.nextInt((int) (2 * r) + 1) - (int) r));
                if (lv.getBlockState(fp).isAir() && !lv.getBlockState(fp.below()).isAir()) lv.setBlockAndUpdate(fp, Blocks.FIRE.defaultBlockState());
            }
            for (int k = 1; k <= 3; k++) Fx.ring(lv, c.add(0, 0.1 * k, 0), col, (float) (r * k / 3.0), 14 + k * 6);
            Fx.pillar(lv, c, col, 16, 2f, 26);
            Fx.sphere(lv, c.add(0, 1, 0), 0xFFAA33, (float) r, 18);
            Fx.shake(lv, c, 1.2f, 16);
            sound(lv, c, SoundEvents.BLAZE_SHOOT, 2f, 0.5f);
        } else {
            LivingEntity e = target(p, 40);
            if (e == null || !use(p, 30)) return;
            Vec3 d = p.position().subtract(e.position()).normalize().scale(2.2);
            e.setDeltaMovement(d.x, 0.4, d.z);
            e.hurtMarked = true;
            e.hurt(lv.damageSources().inFire(), 3f);
            e.setSecondsOnFire(5);
            Fx.beam(lv, p.getEyePosition().add(0, -0.4, 0), center(e), col, 1.2f, 14);
            sound(lv, center(e), SoundEvents.CHAIN_PLACE, 1.5f, 1.2f);
        }
    }

    // ------------------------------------------------------------ GRAVITY: hold black hole / invert / slam
    private static void gra(ServerPlayer p, ServerLevel lv, CompoundTag t, int a, int col) {
        double mu = PowerHandler.m(p, Power.GRAVITY);
        if (a == 0) {
            Vec3 c = aim(p, 25);
            Fx.sphere(lv, c, col, 3f, 14);
            sound(lv, c, SoundEvents.PORTAL_TRIGGER, 0.6f, 1.5f);
        } else if (a == 1) {
            boolean inv = !t.getBoolean("ginv");
            t.putBoolean("ginv", inv);
            Fx.ring(lv, p.position().add(0, 0.2, 0), inv ? 0xFFFFFF : col, 4f, 14);
            p.displayClientMessage(Component.translatable(inv ? "msg.godless.gravity_inv" : "msg.godless.gravity_pull"), true);
        } else {
            if (!use(p, 50)) return;
            double r = 10 * mu;
            Vec3 c = p.position();
            for (LivingEntity e : lv.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(r), x -> x != p)) {
                e.hurt(lv.damageSources().magic(), 8f);
                e.setDeltaMovement(e.getDeltaMovement().add(0, -3, 0));
                e.hurtMarked = true;
            }
            Fx.sphere(lv, c.add(0, 1, 0), col, (float) r, 16);
            Fx.ring(lv, c.add(0, 0.1, 0), col, (float) r, 20);
            Fx.sigil(lv, c.add(0, 0.05, 0), col, (float) (r * 0.6), 30);
            Fx.shake(lv, c, 2.2f, 20);
            sound(lv, c, SoundEvents.GENERIC_EXPLODE, 1.5f, 0.5f);
        }
    }

    // ------------------------------------------------------------ PHASE: noclip / phase strike / ghost
    private static void pha(ServerPlayer p, ServerLevel lv, CompoundTag t, int a, int col) {
        double mu = PowerHandler.m(p, Power.PHASE);
        if (a == 0) {
            togglePhase(p, t, col);
        } else if (a == 1) {
            LivingEntity e = target(p, 25);
            if (e == null || !use(p, 40)) return;
            Vec3 dir = e.position().subtract(p.position());
            dir = new Vec3(dir.x, 0, dir.z).normalize();
            Vec3 from = p.position(), dest = e.position().add(dir.scale(1.6));
            tp(p, lv, dest);
            e.hurt(lv.damageSources().playerAttack(p), (float) (12 * mu));
            Fx.beam(lv, from.add(0, 1, 0), dest.add(0, 1, 0), col, 1.5f, 12);
            Fx.sphere(lv, from.add(0, 1, 0), col, 2.5f, 12);
            Fx.sphere(lv, dest.add(0, 1, 0), col, 2.5f, 12);
        } else {
            if (!use(p, 30)) return;
            p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 300, 0));
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 300, 1));
            Fx.sphere(lv, p.position().add(0, 1, 0), col, 3.5f, 16);
            Fx.ring(lv, p.position().add(0, 0.1, 0), col, 4f, 16);
            sound(lv, p.position(), SoundEvents.SOUL_ESCAPE, 1f, 1.2f);
        }
    }

    // ------------------------------------------------------------ RIFT: blink / portals A-B / swap places
    private static void rif(ServerPlayer p, ServerLevel lv, CompoundTag t, int a, int col) {
        double mu = PowerHandler.m(p, Power.RIFT);
        if (a == 0) {
            if (!use(p, 20)) return;
            BlockHitResult h = look(p, 64 * mu);
            Vec3 dest;
            if (h.getType() == HitResult.Type.BLOCK) {
                dest = h.getLocation().add(Vec3.atLowerCornerOf(h.getDirection().getNormal()).scale(0.6));
                if (h.getDirection() == Direction.DOWN) dest = dest.add(0, -1.8, 0);
            } else dest = p.getEyePosition().add(p.getLookAngle().scale(64 * mu));
            Vec3 from = p.position();
            ring(lv, ParticleTypes.PORTAL, from.add(0, 1, 0), 1, 40);
            tp(p, lv, dest);
            ring(lv, ParticleTypes.PORTAL, dest.add(0, 1, 0), 1, 40);
            Fx.beam(lv, from.add(0, 1, 0), dest.add(0, 1, 0), col, 1.2f, 12);
            Fx.sphere(lv, dest.add(0, 1, 0), col, 3f, 12);
        } else if (a == 1) {
            if (!use(p, 15)) return;
            String dim = lv.dimension().location().toString();
            int n = t.getInt("pn");
            if (!dim.equals(t.getString("pdim"))) { t.remove("pa"); t.remove("pb"); n = 0; }
            t.putString("pdim", dim);
            t.putLong(n % 2 == 0 ? "pa" : "pb", p.blockPosition().asLong());
            t.putInt("pn", n + 1);
            Fx.pillar(lv, p.position(), n % 2 == 0 ? col : 0xFFFFFF, 6, 1f, 24);
            sound(lv, p.position(), SoundEvents.PORTAL_TRIGGER, 0.8f, 1.6f);
        } else {
            LivingEntity e = target(p, 40);
            if (e == null || !use(p, 30)) return;
            Vec3 pe = e.position(), pp = p.position();
            Fx.arc(lv, pp.add(0, 1, 0), pe.add(0, 1, 0), col, 10);
            tp(p, lv, pe);
            tp(e, lv, pp);
            spiral(lv, ParticleTypes.PORTAL, pe, 1, 2, 2, 30);
            spiral(lv, ParticleTypes.PORTAL, pp, 1, 2, 2, 30);
            Fx.sphere(lv, pe.add(0, 1, 0), col, 2.5f, 12);
            Fx.sphere(lv, pp.add(0, 1, 0), col, 2.5f, 12);
        }
    }

    // ------------------------------------------------------------ WEATHER: cycle / tornado / lightning storm
    private static void wea(ServerPlayer p, ServerLevel lv, CompoundTag t, int a, int col) {
        double mu = PowerHandler.m(p, Power.WEATHER);
        if (a == 0) {
            if (!use(p, 60)) return;
            int i = t.getInt("wx") % 3;
            t.putInt("wx", i + 1);
            switch (i) {
                case 0 -> lv.setWeatherParameters(6000, 0, false, false);
                case 1 -> lv.setWeatherParameters(0, 6000, true, false);
                default -> lv.setWeatherParameters(0, 6000, true, true);
            }
            Fx.pillar(lv, p.position(), col, 60, 5f, 40);
            Fx.flash(lv, p.position(), 0xCFE3FF, 0.3f, 10);
            sound(lv, p.position(), SoundEvents.LIGHTNING_BOLT_THUNDER, 1.2f, 1f);
        } else if (a == 1) {
            if (!use(p, 60)) return;
            Vec3 c = aim(p, 30);
            Random r = new Random();
            for (LivingEntity e : lv.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(8 * mu), x -> x != p)) {
                e.setDeltaMovement((r.nextDouble() - 0.5) * 2, 1.4, (r.nextDouble() - 0.5) * 2);
                e.hurtMarked = true;
            }
            Fx.pillar(lv, c, 0xB8C8E0, 28, 4f, 50);
            Fx.pillar(lv, c, 0xFFFFFF, 28, 1.6f, 50);
            Fx.ring(lv, c.add(0, 0.2, 0), col, 9f, 30);
            for (int k = 0; k < 6; k++) spiral(lv, ParticleTypes.CLOUD, c.add(0, k * 3, 0), 3.5 - k * 0.3, 3, 2, 40);
            Fx.shake(lv, c, 1.5f, 30);
            sound(lv, c, SoundEvents.ELYTRA_FLYING, 2f, 0.5f);
        } else {
            if (!use(p, 80)) return;
            Vec3 c = aim(p, 60);
            Random r = new Random();
            int n = (int) (6 * mu);
            for (int i = 0; i < n; i++) {
                Vec3 at = c.add(r.nextInt(21) - 10, 0, r.nextInt(21) - 10);
                bolt(lv, at, p);
                Fx.arc(lv, at.add(0, 60, 0), at, col, 12);
            }
            Fx.flash(lv, c, 0xDDEEFF, 0.7f, 12);
            Fx.shake(lv, c, 2f, 24);
            lv.setWeatherParameters(0, 6000, true, true);
        }
    }

    // ------------------------------------------------------------ TERRA: pillar / earthquake / wall
    private static void ter(ServerPlayer p, ServerLevel lv, int a, int col) {
        double mu = PowerHandler.m(p, Power.TERRA);
        if (a == 0) {
            BlockHitResult h = look(p, 40);
            if (h.getType() != HitResult.Type.BLOCK || !world() || !use(p, 40)) return;
            BlockPos base = h.getBlockPos();
            BlockState st = lv.getBlockState(base);
            if (st.getDestroySpeed(lv, base) < 0) st = Blocks.STONE.defaultBlockState();
            int hgt = (int) (6 * mu);
            for (int i = 1; i <= hgt; i++) {
                BlockPos bp = base.above(i);
                if (lv.getBlockState(bp).canBeReplaced()) lv.setBlockAndUpdate(bp, st);
            }
            for (Entity e : lv.getEntitiesOfClass(Entity.class, new AABB(base.above()).expandTowards(0, hgt, 0))) {
                e.setDeltaMovement(e.getDeltaMovement().add(0, 1.3, 0));
                e.hurtMarked = true;
            }
            Vec3 b = Vec3.atBottomCenterOf(base.above());
            Fx.ring(lv, b, col, 4f, 14);
            Fx.shake(lv, b, 1f, 12);
            particles(lv, ParticleTypes.POOF, b, 40, 0.6, 0.15);
            sound(lv, b, SoundEvents.GENERIC_EXPLODE, 0.8f, 0.6f);
        } else if (a == 1) {
            if (!use(p, 100)) return;
            Random r = new Random();
            for (int i = 0; i < 60 && world(); i++) {
                BlockPos top = lv.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        p.blockPosition().offset(r.nextInt(21) - 10, 0, r.nextInt(21) - 10)).below();
                if (lv.getBlockState(top).getDestroySpeed(lv, top) >= 0) lv.destroyBlock(top, false);
            }
            for (LivingEntity e : lv.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(12 * mu), x -> x != p)) {
                e.hurt(lv.damageSources().magic(), 4f);
                e.setDeltaMovement(e.getDeltaMovement().add(0, 0.6, 0));
                e.hurtMarked = true;
            }
            Fx.ring(lv, p.position().add(0, 0.1, 0), col, 14f, 24);
            Fx.ring(lv, p.position().add(0, 0.1, 0), col, 8f, 18);
            Fx.shake(lv, p.position(), 3f, 40);
            particles(lv, ParticleTypes.POOF, p.position(), 150, 6, 0.1);
            sound(lv, p.position(), SoundEvents.GENERIC_EXPLODE, 1.5f, 0.4f);
        } else {
            if (!world() || !use(p, 60)) return;
            Direction fd = p.getDirection();
            BlockPos base = p.blockPosition().relative(fd, 4);
            Direction side = fd.getClockWise();
            int hgt = (int) (4 * mu);
            for (int w = -4; w <= 4; w++) for (int y = 0; y < hgt; y++) {
                BlockPos bp = base.relative(side, w).above(y);
                if (lv.getBlockState(bp).canBeReplaced()) lv.setBlockAndUpdate(bp, Blocks.STONE_BRICKS.defaultBlockState());
            }
            Vec3 b = Vec3.atBottomCenterOf(base);
            Fx.ring(lv, b, col, 6f, 16);
            Fx.shake(lv, b, 1.2f, 14);
            particles(lv, ParticleTypes.POOF, b.add(0, 1, 0), 80, 3, 0.1);
            sound(lv, b, SoundEvents.GENERIC_EXPLODE, 1f, 0.7f);
        }
    }

    // ------------------------------------------------------------ CRYO: freeze area / frost walk / blizzard
    private static void cry(ServerPlayer p, ServerLevel lv, CompoundTag t, int a, int col) {
        double mu = PowerHandler.m(p, Power.CRYO);
        if (a == 0) {
            if (!use(p, 50)) return;
            int cr = (int) (6 * mu);
            if (world()) {
                BlockPos o = p.blockPosition();
                for (BlockPos bp : BlockPos.betweenClosed(o.offset(-cr, -3, -cr), o.offset(cr, 3, cr))) {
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
            Fx.sphere(lv, p.position().add(0, 1, 0), col, cr + 2f, 20);
            Fx.ring(lv, p.position().add(0, 0.1, 0), col, cr + 3f, 22);
            Fx.flash(lv, p.position(), 0xDDF6FF, 0.35f, 10);
            particles(lv, ParticleTypes.SNOWFLAKE, p.position().add(0, 1, 0), 200, 4, 0.1);
            sound(lv, p.position(), SoundEvents.GLASS_BREAK, 1.5f, 0.6f);
        } else if (a == 1) {
            boolean on = !t.getBoolean("frost");
            t.putBoolean("frost", on);
            Fx.sigil(lv, p.position().add(0, 0.05, 0), col, 2.5f, 24);
            sound(lv, p.position(), SoundEvents.POWDER_SNOW_STEP, 1.5f, 0.8f);
        } else {
            if (!use(p, 70)) return;
            Vec3 look = p.getLookAngle(), eye = p.getEyePosition();
            double range = 16 * mu;
            for (LivingEntity e : lv.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(range), x -> x != p)) {
                Vec3 to = center(e).subtract(eye);
                if (to.length() > range || to.normalize().dot(look) < 0.82) continue;
                e.hurt(lv.damageSources().freeze(), 6f);
                e.setTicksFrozen(e.getTicksRequiredToFreeze() + 200);
                e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 3));
            }
            Random r = new Random();
            for (int i = 0; i < 260; i++) {
                double d = r.nextDouble() * range, sp = d * 0.22;
                Vec3 pt = eye.add(look.scale(d)).add((r.nextDouble() - 0.5) * sp, (r.nextDouble() - 0.5) * sp, (r.nextDouble() - 0.5) * sp);
                lv.sendParticles(ParticleTypes.SNOWFLAKE, pt.x, pt.y, pt.z, 1, 0, 0, 0, 0.02);
            }
            Fx.beam(lv, eye.add(look.scale(0.6)).add(0, -0.2, 0), eye.add(look.scale(range)), col, 3.5f, 14);
            Fx.flash(lv, eye, 0xDDF6FF, 0.25f, 8);
            sound(lv, p.position(), SoundEvents.POWDER_SNOW_BREAK, 2f, 0.5f);
        }
    }

    // ------------------------------------------------------------ MIND: enslave / villager hero / mass charm
    private static void min(ServerPlayer p, ServerLevel lv, int a, int col) {
        double mu = PowerHandler.m(p, Power.MIND);
        if (a == 0) {
            LivingEntity e = target(p, 30);
            if (e instanceof Mob m && m instanceof Enemy && use(p, 60)) {
                AllyManager.ALLIES.put(m.getUUID(), new AllyManager.AllyInfo(p.getUUID(), lv.getGameTime() + (long) (2400 * mu), false));
                m.setTarget(null);
                Fx.arc(lv, p.getEyePosition().add(0, -0.4, 0), center(m), col, 12);
                Fx.sphere(lv, center(m), col, 2.2f, 14);
                particles(lv, ParticleTypes.HEART, m.position().add(0, m.getBbHeight() + 0.3, 0), 8, 0.4, 0.1);
                sound(lv, center(m), SoundEvents.ENCHANTMENT_TABLE_USE, 1f, 0.8f);
            }
        } else if (a == 1) {
            LivingEntity e = target(p, 30);
            if (e instanceof Villager && use(p, 30)) {
                p.addEffect(new MobEffectInstance(MobEffects.HERO_OF_THE_VILLAGE, 6000, 2));
                Fx.arc(lv, p.getEyePosition().add(0, -0.4, 0), center(e), 0x59E36B, 10);
                particles(lv, ParticleTypes.HAPPY_VILLAGER, e.position().add(0, 1.5, 0), 15, 0.4, 0.1);
            }
        } else {
            if (!use(p, 150)) return;
            double r = 12 * mu;
            int n = 0;
            for (Mob m : lv.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(r), x -> x instanceof Enemy)) {
                if (AllyManager.ALLIES.containsKey(m.getUUID())) continue;
                AllyManager.ALLIES.put(m.getUUID(), new AllyManager.AllyInfo(p.getUUID(), lv.getGameTime() + (long) (1800 * mu), false));
                m.setTarget(null);
                Fx.arc(lv, p.getEyePosition(), center(m), col, 10);
                particles(lv, ParticleTypes.HEART, m.position().add(0, m.getBbHeight() + 0.3, 0), 4, 0.3, 0.1);
                if (++n >= 20) break;
            }
            Fx.sphere(lv, p.position().add(0, 1, 0), col, (float) r, 24);
            Fx.sigil(lv, p.position().add(0, 0.05, 0), col, 5f, 40);
            sound(lv, p.position(), SoundEvents.BEACON_POWER_SELECT, 1.5f, 1.4f);
        }
    }

    // ------------------------------------------------------------ CLONES: summon / order attack / dismiss
    private static List<Entity> myClones(ServerPlayer p, ServerLevel lv) {
        List<Entity> l = new ArrayList<>();
        for (Map.Entry<UUID, AllyManager.AllyInfo> en : AllyManager.ALLIES.entrySet()) {
            if (!en.getValue().isClone() || !en.getValue().owner().equals(p.getUUID())) continue;
            Entity e = lv.getEntity(en.getKey());
            if (e != null) l.add(e);
        }
        return l;
    }

    private static void clo(ServerPlayer p, ServerLevel lv, int a, int col) {
        if (a == 0) {
            if (!use(p, 120)) return;
            int n = 2 + PowerData.rank(p, Power.CLONES);
            long dur = (long) (600 * PowerHandler.m(p, Power.CLONES));
            for (int i = 0; i < n; i++) {
                Husk h = EntityType.HUSK.create(lv);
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
                Fx.pillar(lv, h.position(), col, 5, 0.8f, 20);
            }
            Fx.sigil(lv, p.position().add(0, 0.05, 0), col, 3.5f, 30);
            sound(lv, p.position(), SoundEvents.ILLUSIONER_MIRROR_MOVE, 1.5f, 1f);
        } else if (a == 1) {
            LivingEntity e = target(p, 40);
            if (e == null || !use(p, 15)) return;
            for (Entity c : myClones(p, lv)) {
                if (c instanceof Mob m) m.setTarget(e);
                Fx.beam(lv, center(c), center(e), col, 0.6f, 10);
            }
            Fx.sphere(lv, center(e), col, 2f, 12);
        } else {
            for (Entity c : myClones(p, lv)) {
                particles(lv, ParticleTypes.POOF, center(c), 30, 0.4, 0.05);
                Fx.sphere(lv, center(c), col, 2f, 10);
                AllyManager.ALLIES.remove(c.getUUID());
                c.discard();
            }
            sound(lv, p.position(), SoundEvents.ILLUSIONER_MIRROR_MOVE, 1f, 0.6f);
        }
    }

    // ------------------------------------------------------------ LIFE: heal+grow / revive pets / regeneration aura
    private static void lif(ServerPlayer p, ServerLevel lv, int a, int col) {
        double mu = PowerHandler.m(p, Power.LIFE);
        if (a == 0) {
            if (!use(p, 70)) return;
            for (LivingEntity e : lv.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(8),
                    x -> x instanceof Player || (x instanceof TamableAnimal ta && ta.isTame()))) e.heal((float) (10 * mu));
            BlockPos o = p.blockPosition();
            ItemStack bone = new ItemStack(Items.BONE_MEAL, 64);
            for (BlockPos bp : BlockPos.betweenClosed(o.offset(-8, -2, -8), o.offset(8, 3, 8)))
                BoneMealItem.applyBonemeal(bone, lv, bp.immutable(), p);
            Fx.pillar(lv, p.position(), col, 12, 2f, 30);
            Fx.ring(lv, p.position().add(0, 0.1, 0), col, 9f, 22);
            spiral(lv, ParticleTypes.HAPPY_VILLAGER, p.position(), 3, 3, 3, 80);
            sound(lv, p.position(), SoundEvents.AMETHYST_BLOCK_CHIME, 1.5f, 1.4f);
        } else if (a == 1) {
            if (!use(p, 80)) return;
            int n = revivePets(p, lv);
            Fx.pillar(lv, p.position(), col, 14, 1.6f, 30);
            sound(lv, p.position(), SoundEvents.TOTEM_USE, 0.8f, 1.2f);
            p.displayClientMessage(Component.translatable("msg.godless.pets", n), true);
        } else {
            if (!use(p, 80)) return;
            double r = 12 * mu;
            for (LivingEntity e : lv.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(r),
                    x -> x instanceof Player || (x instanceof TamableAnimal ta && ta.isTame()))) {
                e.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 300, 2));
                e.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 600, 3));
                Fx.beam(lv, p.position().add(0, 1, 0), center(e), col, 0.6f, 10);
            }
            Fx.sphere(lv, p.position().add(0, 1, 0), col, (float) r, 24);
            Fx.sigil(lv, p.position().add(0, 0.05, 0), col, 5f, 40);
            sound(lv, p.position(), SoundEvents.BEACON_ACTIVATE, 1.2f, 1.5f);
        }
    }

    // ------------------------------------------------------------ OMNI: reveal / foresight / doom mark
    private static void omn(ServerPlayer p, ServerLevel lv, int a, int col) {
        double mu = PowerHandler.m(p, Power.OMNI);
        if (a == 0) {
            if (!use(p, 40)) return;
            double r = 64 * mu;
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
            Net.CH.send(PacketDistributor.PLAYER.with(() -> p), new Net.OmniPkt(400, boxes));
            for (int k = 1; k <= 3; k++) Fx.ring(lv, p.position().add(0, 0.1, 0), col, 14f * k, 20 + k * 8);
            Fx.sphere(lv, p.position().add(0, 1, 0), col, 20f, 30);
            Fx.flash(lv, p.position(), col, 0.3f, 10);
            sound(lv, p.position(), SoundEvents.SCULK_CLICKING, 2f, 0.8f);
        } else if (a == 1) {
            if (!use(p, 40)) return;
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 200, 2));
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 200, 1));
            Fx.sphere(lv, p.position().add(0, 1, 0), col, 3.5f, 16);
            Fx.pillar(lv, p.position(), col, 8, 1.2f, 24);
            sound(lv, p.position(), SoundEvents.BEACON_POWER_SELECT, 1f, 1.5f);
        } else {
            LivingEntity e = target(p, 50);
            if (e == null || !use(p, 40)) return;
            e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 600, 0));
            e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 600, 2));
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 200, 1));
            e.addEffect(new MobEffectInstance(MobEffects.WITHER, 100, 0));
            Fx.arc(lv, p.getEyePosition().add(0, -0.4, 0), center(e), 0xFF3355, 12);
            Fx.pillar(lv, e.position(), 0xFF3355, 10, 1f, 30);
            Fx.sigil(lv, e.position().add(0, 0.05, 0), 0xFF3355, 2f, 40);
        }
    }

    // ------------------------------------------------------------ SCALE: giant / tiny / reset
    private static void sca(ServerPlayer p, ServerLevel lv, int a, int col) {
        Fx.sphere(lv, p.position().add(0, 1, 0), col, 4f, 14);
        Fx.ring(lv, p.position().add(0, 0.1, 0), col, 4f, 14);
        sound(lv, p.position(), SoundEvents.BEACON_POWER_SELECT, 1f, a == 1 ? 1.8f : 0.6f);
        scaleAbility(p, a);
    }

    // ------------------------------------------------------------ APOCALYPSE: meteor shower / nuke / fire rain
    private static void apo(ServerPlayer p, ServerLevel lv, int a, int col) {
        double mu = PowerHandler.m(p, Power.APOCALYPSE);
        Random r = new Random();
        if (a == 0) {
            if (!use(p, 250)) return;
            Vec3 c = aim(p, 120);
            for (int i = 0; i < (int) (30 * mu); i++) {
                LargeFireball f = new LargeFireball(lv, p, 0, -1, 0, 1);
                f.moveTo(c.x + r.nextInt(41) - 20, c.y + 40 + r.nextInt(30), c.z + r.nextInt(41) - 20);
                lv.addFreshEntity(f);
            }
            Fx.pillar(lv, c, col, 80, 6f, 60);
            Fx.sigil(lv, c.add(0, 0.05, 0), col, 20f, 80);
            Fx.shake(lv, c, 1f, 60);
            sound(lv, p.position(), SoundEvents.ENDER_DRAGON_GROWL, 2f, 0.6f);
        } else if (a == 1) {
            if (!use(p, 300)) return;
            Vec3 at = aim(p, 200);
            lv.explode(p, at.x, at.y, at.z, (float) (20 * mu), world() ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.NONE);
            Fx.beam(lv, at.add(0, 140, 0), at, col, 6f, 26);
            Fx.sphere(lv, at, 0xFFAA33, (float) (34 * mu), 34);
            Fx.ring(lv, at.add(0, 0.3, 0), col, (float) (48 * mu), 40);
            Fx.pillar(lv, at, 0xFFE9A0, 120, 8f, 40);
            Fx.flash(lv, at, 0xFFFFFF, 1f, 26);
            Fx.shake(lv, at, 4f, 50);
            sound(lv, at, SoundEvents.GENERIC_EXPLODE, 4f, 0.5f);
        } else {
            if (!use(p, 150)) return;
            p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 160, 0));
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 160, 3));
            Vec3 c = p.position();
            for (int i = 0; i < (int) (40 * mu); i++) {
                LargeFireball f = new LargeFireball(lv, p, 0, -1, 0, 1);
                f.moveTo(c.x + r.nextInt(31) - 15, c.y + 30 + r.nextInt(20), c.z + r.nextInt(31) - 15);
                lv.addFreshEntity(f);
            }
            Fx.ring(lv, c.add(0, 0.2, 0), col, 15f, 30);
            Fx.sphere(lv, c.add(0, 1, 0), col, 6f, 20);
            sound(lv, c, SoundEvents.ENDER_DRAGON_GROWL, 2f, 1f);
        }
    }

    // ------------------------------------------------------------ PRISON: go / send target / release mine
    private static void pri(ServerPlayer p, ServerLevel lv, CompoundTag t, int a, int col) {
        ServerLevel pl = p.server.getLevel(PRISON_DIM);
        if (pl == null) { p.displayClientMessage(Component.translatable("msg.godless.no_prison"), false); return; }
        if (a == 0) {
            boolean inside = p.level() == pl;
            if (inside) {
                if (!t.contains("pback")) return;
                CompoundTag b = t.getCompound("pback");
                ServerLevel bl = p.server.getLevel(ResourceKey.create(Registries.DIMENSION, new ResourceLocation(b.getString("dim"))));
                t.remove("pback");
                if (bl != null) tp(p, bl, new Vec3(b.getDouble("x"), b.getDouble("y"), b.getDouble("z")));
            } else {
                if (!use(p, 25)) return;
                PrisonBuilder.ensure(pl);
                CompoundTag b = new CompoundTag();
                b.putString("dim", lv.dimension().location().toString());
                b.putDouble("x", p.getX()); b.putDouble("y", p.getY()); b.putDouble("z", p.getZ());
                t.put("pback", b);
                Fx.sphere(lv, p.position().add(0, 1, 0), col, 4f, 14);
                tp(p, pl, PrisonBuilder.dais());
                Fx.sphere(pl, PrisonBuilder.dais().add(0, 1, 0), col, 5f, 16);
                Fx.pillar(pl, PrisonBuilder.dais(), col, 20, 1.5f, 30);
            }
        } else if (a == 1) {
            LivingEntity e = target(p, 50);
            if (e == null || !use(p, 25)) return;
            PrisonBuilder.ensure(pl);
            Vec3 cell = PrisonBuilder.freeCell(pl);
            if (e instanceof ServerPlayer sp) {
                CompoundTag st = PowerData.tag(sp);
                if (!sp.getTags().contains(PRISONER_TAG)) {
                    CompoundTag ret = new CompoundTag();
                    ret.putString("dim", sp.serverLevel().dimension().location().toString());
                    ret.putDouble("x", sp.getX()); ret.putDouble("y", sp.getY()); ret.putDouble("z", sp.getZ());
                    st.put("pret", ret);
                }
                sp.addTag(PRISONER_TAG);
                sp.getPersistentData().putUUID("godless_jailer", p.getUUID());
                sp.displayClientMessage(Component.translatable("msg.godless.imprisoned"), false);
            } else {
                e.getPersistentData().putUUID("godless_jailer", p.getUUID());
            }
            Vec3 c = center(e);
            Fx.arc(lv, p.getEyePosition().add(0, -0.4, 0), c, col, 12);
            Fx.sphere(lv, c, col, 3f, 14);
            particles(lv, ParticleTypes.PORTAL, c, 60, 0.4, 0.5);
            Entity moved = tp(e, pl, cell);
            if (moved == null) {
                e.getPersistentData().remove("godless_jailer");
                p.displayClientMessage(Component.translatable("msg.godless.cant_prison"), true);
                return;
            }
            moved.getPersistentData().putUUID("godless_jailer", p.getUUID());
            if (moved instanceof Mob m) m.setPersistenceRequired();
            Fx.pillar(pl, cell, col, 8, 1f, 24);
            Fx.sphere(pl, cell.add(0, 1, 0), col, 3f, 16);
            Fx.vring(pl, cell.add(0, 1, 0), new Vec3(0, 1, 0), col, 2.5f, 20);
        } else {
            List<Entity> list = new ArrayList<>();
            for (Entity e : pl.getAllEntities()) {
                if (e instanceof LivingEntity && e.getPersistentData().hasUUID("godless_jailer")
                        && e.getPersistentData().getUUID("godless_jailer").equals(p.getUUID())) list.add(e);
            }
            if (list.isEmpty() || !use(p, 20)) return;
            for (Entity e : list) {
                if (e instanceof ServerPlayer sp) freePlayer(sp);
                else {
                    e.getPersistentData().remove("godless_jailer");
                    tp(e, lv, p.position().add(p.getLookAngle().scale(2)));
                }
            }
            Fx.sphere(lv, p.position().add(0, 1, 0), col, 5f, 16);
            sound(lv, p.position(), SoundEvents.IRON_DOOR_OPEN, 1.5f, 0.8f);
        }
    }

    // ------------------------------------------------------------ SHACKLES: cuff (you become immortal) / hurl / crush
    private static void sha(ServerPlayer p, ServerLevel lv, int a, int col) {
        List<UUID> l = cuffs(p);
        if (a == 0) {
            LivingEntity e = target(p, 45);
            if (e == null || e instanceof Player) return;
            if (l.contains(e.getUUID())) {
                l.remove(e.getUUID());
                e.setNoGravity(false);
                Fx.sphere(lv, center(e), col, 2.5f, 12);
                return;
            }
            int cap = 3 + 2 * (PowerData.rank(p, Power.SHACKLES) - 1);
            if (l.size() >= cap) { p.displayClientMessage(Component.translatable("msg.godless.cuff_max", cap), true); return; }
            if (!use(p, 30)) return;
            l.add(e.getUUID());
            e.setNoGravity(true);
            Vec3 c = center(e);
            Fx.arc(lv, p.getEyePosition().add(0, -0.4, 0), c, col, 14);
            Fx.sphere(lv, c, col, 2.4f, 14);
            Fx.ring(lv, c, col, 1.6f, 16);
            Fx.pillar(lv, e.position(), col, 6, 0.9f, 24);
            Fx.flash(lv, p.getEyePosition(), col, 0.3f, 8);
            sound(lv, c, SoundEvents.CHAIN_PLACE, 1.5f, 0.7f);
            sound(lv, c, SoundEvents.ANVIL_LAND, 0.7f, 1.4f);
        } else if (a == 1) {
            if (l.isEmpty() || !use(p, 25)) return;
            Vec3 look = p.getLookAngle();
            for (UUID u : new ArrayList<>(l)) {
                Entity e = lv.getEntity(u);
                if (e == null) continue;
                e.setNoGravity(false);
                e.setDeltaMovement(look.scale(3.2));
                e.hurtMarked = true;
                e.fallDistance = 25f;
                Fx.beam(lv, center(e), center(e).add(look.scale(18)), col, 1.2f, 12);
            }
            l.clear();
            sound(lv, p.position(), SoundEvents.FIRECHARGE_USE, 1.5f, 0.7f);
        } else {
            if (l.isEmpty() || !use(p, 40)) return;
            for (UUID u : new ArrayList<>(l)) {
                Entity e = lv.getEntity(u);
                if (e == null) continue;
                e.setNoGravity(false);
                Vec3 c = center(e);
                Fx.sphere(lv, c, col, 3.5f, 14);
                Fx.arc(lv, p.getEyePosition().add(0, -0.4, 0), c, 0xFFFFFF, 10);
                ring(lv, ParticleTypes.REVERSE_PORTAL, c, 1.0, 40);
                e.hurt(lv.damageSources().magic(), 200f);
            }
            l.clear();
            Fx.flash(lv, p.getEyePosition(), col, 0.5f, 12);
            Fx.shake(lv, p.position(), 1.5f, 16);
            sound(lv, p.position(), SoundEvents.GENERIC_EXPLODE, 1.2f, 1.5f);
        }
    }
}
