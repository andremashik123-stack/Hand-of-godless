package dev.godless;

import com.mojang.brigadier.arguments.BoolArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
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
        if (e.phase == TickEvent.Phase.END && ++ticks % 20 == 0 && ServerLifecycleHooks.getCurrentServer() != null)
            AllyManager.tick(ServerLifecycleHooks.getCurrentServer());
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            PowerHandler.disablePhase(p);
            CompoundTag t = PowerData.tag(p);
            if (t.getBoolean("giant")) PowerHandler.setGiant(p, true);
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
        // transient states do not survive death
        CompoundTag g = old.getCompound("godless");
        for (String k : new String[]{"cel", "elec", "dive", "phase", "sonic", "giant", "frost", "ginv"}) g.remove(k);
        e.getEntity().getPersistentData().put(Player.PERSISTED_NBT_TAG, old);
    }

    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) PowerData.sync(p);
    }

    /** Auto-rewind: dying with an active time mark turns time back instead. */
    @SubscribeEvent
    public static void death(LivingDeathEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && PowerData.unlocked(p, Power.TIME)
                && PowerData.tag(p).contains("mark") && PowerHandler.rewind(p)) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void retarget(LivingChangeTargetEvent e) {
        AllyManager.AllyInfo a = AllyManager.ALLIES.get(e.getEntity().getUUID());
        LivingEntity n = e.getNewTarget();
        if (a != null && n != null && (n.getUUID().equals(a.owner()) || AllyManager.ALLIES.containsKey(n.getUUID())))
            e.setCanceled(true);
    }

    /** Prisoners can't ender-pearl / chorus / /tp out of the cell. */
    @SubscribeEvent
    public static void teleport(EntityTeleportEvent e) {
        if (e.getEntity().getTags().contains(PowerHandler.PRISONER_TAG)) e.setCanceled(true);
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
                .then(Commands.literal("free").requires(s -> s.hasPermission(2)).executes(c -> {
                    for (ServerPlayer sp : c.getSource().getServer().getPlayerList().getPlayers())
                        if (sp.getTags().contains(PowerHandler.PRISONER_TAG)) PowerHandler.freePlayer(sp);
                    return 1;
                })));
    }
}
