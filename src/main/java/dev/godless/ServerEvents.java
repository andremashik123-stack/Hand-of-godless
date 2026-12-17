package dev.godless;

import com.mojang.brigadier.arguments.BoolArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityEvent;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.server.ServerLifecycleHooks;

@Mod.EventBusSubscriber(modid = GodlessMod.MODID)
public final class ServerEvents {
    private static int ticks;

    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent e) {
        if (e.phase == TickEvent.Phase.END && e.player instanceof ServerPlayer p) PowerHandler.playerTick(p);
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || ++ticks % 20 != 0 || ServerLifecycleHooks.getCurrentServer() == null) return;
        AllyManager.tick(ServerLifecycleHooks.getCurrentServer());
        for (ServerLevel l : ServerLifecycleHooks.getCurrentServer().getAllLevels()) CageManager.get(l).tick(l);
    }

    /** Phasing: noPhysics must be set after Player.tick() resets it and before movement is applied. */
    @SubscribeEvent
    public static void livingTick(LivingEvent.LivingTickEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        if (p.level().isClientSide) {
            if (ClientState.phase && p.isControlledByLocalInstance()) p.noPhysics = true;
        } else if (PowerData.tag(p).getBoolean("phase")) p.noPhysics = true;
    }

    /** Real hitbox/eye-height scaling for Scale. */
    @SubscribeEvent
    public static void size(EntityEvent.Size e) {
        if (e.getEntity() instanceof Player p) {
            float s = ScaleState.get(p);
            if (s != 1f) {
                e.setNewSize(e.getNewSize().scale(s));
                e.setNewEyeHeight(e.getNewEyeHeight() * s);
            }
        }
    }

    @SubscribeEvent
    public static void track(PlayerEvent.StartTracking e) {
        if (e.getTarget() instanceof ServerPlayer target && e.getEntity() instanceof ServerPlayer viewer)
            Net.CH.send(PacketDistributor.PLAYER.with(() -> viewer), new Net.ScalePkt(target.getUUID(), ScaleState.get(target)));
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            PowerHandler.disablePhase(p);
            PowerHandler.applyScale(p, ScaleState.get(p));
            PowerData.sync(p);
        }
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) PowerHandler.forget(p);
    }

    @SubscribeEvent
    public static void clone(PlayerEvent.Clone e) {
        CompoundTag old = e.getOriginal().getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).copy();
        CompoundTag g = old.getCompound("godless");
        for (String k : new String[]{"cel", "elec", "dive", "phase", "sonic", "scale", "frost", "ginv"}) g.remove(k);
        e.getEntity().getPersistentData().put(Player.PERSISTED_NBT_TAG, old);
    }

    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            PowerData.sync(p);
            PowerHandler.broadcastScale(p);
        }
    }

    @SubscribeEvent
    public static void death(LivingDeathEvent e) {
        if (e.getEntity() instanceof ServerPlayer ip && PowerHandler.immortal(ip)) {
            e.setCanceled(true);
            ip.setHealth(ip.getMaxHealth());
            return;
        }
        if (e.getEntity() instanceof ServerPlayer p && PowerData.unlocked(p, Power.TIME)
                && PowerData.tag(p).contains("mark") && PowerHandler.rewind(p)) {
            e.setCanceled(true);
            return;
        }
        if (e.getEntity() instanceof TamableAnimal ta && ta.isTame()) PowerHandler.recordPet(ta);
    }

    @SubscribeEvent
    public static void retarget(LivingChangeTargetEvent e) {
        AllyManager.AllyInfo a = AllyManager.ALLIES.get(e.getEntity().getUUID());
        LivingEntity n = e.getNewTarget();
        if (a != null && n != null && (n.getUUID().equals(a.owner()) || AllyManager.ALLIES.containsKey(n.getUUID())))
            e.setCanceled(true);
    }

    @SubscribeEvent
    public static void teleport(EntityTeleportEvent e) {
        if (e.getEntity().getTags().contains(PowerHandler.PRISONER_TAG)) e.setCanceled(true);
    }

    /** While anything is cuffed by Shackles, its owner cannot be hurt at all. */
    @SubscribeEvent
    public static void attack(LivingAttackEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && PowerHandler.immortal(p)) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void breakBlock(BlockEvent.BreakEvent e) {
        if (!(e.getLevel() instanceof ServerLevel lv)) return;
        if (CageManager.get(lv).isProtected(e.getPos())) e.setCanceled(true);
        else if (lv.dimension() == PowerHandler.PRISON_DIM && !PowerData.free(e.getPlayer())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void placeBlock(BlockEvent.EntityPlaceEvent e) {
        if (e.getLevel() instanceof ServerLevel lv && lv.dimension() == PowerHandler.PRISON_DIM
                && !(e.getEntity() instanceof Player p && PowerData.free(p))) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void explosion(ExplosionEvent.Detonate e) {
        if (e.getLevel() instanceof ServerLevel lv) {
            CageManager cm = CageManager.get(lv);
            e.getAffectedBlocks().removeIf(cm::isProtected);
            if (lv.dimension() == PowerHandler.PRISON_DIM) e.getAffectedBlocks().clear();
        }
    }

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("godless")
                .then(Commands.literal("op").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("value", BoolArgumentType.bool()).executes(c -> {
                            ServerPlayer p = c.getSource().getPlayerOrException();
                            PowerData.tag(p).putBoolean("op", BoolArgumentType.getBool(c, "value"));
                            PowerData.sync(p);
                            return 1;
                        })))
                .then(Commands.literal("pocket").executes(c -> {
                    PowerHandler.pocket(c.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(Commands.literal("free").requires(s -> s.hasPermission(2)).executes(c -> {
                    for (ServerPlayer sp : c.getSource().getServer().getPlayerList().getPlayers())
                        if (sp.getTags().contains(PowerHandler.PRISONER_TAG)) PowerHandler.freePlayer(sp);
                    for (ServerLevel l : c.getSource().getServer().getAllLevels()) CageManager.get(l).releaseAll(l);
                    return 1;
                })));
    }
}
