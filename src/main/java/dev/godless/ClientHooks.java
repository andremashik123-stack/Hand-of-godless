package dev.godless;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.world.entity.player.Player;

/** Client-only entry points. Never referenced directly from common code. */
public final class ClientHooks {
    public static void shadow(Net.ShadowPkt m) {
        ClientRender.addDecal(new ClientRender.Decal(m.dim(), m.type(), m.x(), m.y(), m.z(), m.yaw(), m.nx(), m.ny(), m.nz()));
    }

    public static void fx(Net.FxPkt m) { FxClient.add(m); }

    public static void omni(Net.OmniPkt m) {
        ClientState.omniTicks = m.ticks();
        ClientRender.structures = m.boxes();
    }

    public static void scale(Net.ScalePkt m) {
        if (m.scale() == 1f) ClientState.SCALES.remove(m.id()); else ClientState.SCALES.put(m.id(), m.scale());
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            Player pl = mc.level.getPlayerByUUID(m.id());
            if (pl != null) pl.refreshDimensions();
        }
    }

    /** Sends only if the other side has the mod (always true in singleplayer). */
    public static void send(Net.Action a) {
        ClientPacketListener cp = Minecraft.getInstance().getConnection();
        if (cp != null && Net.CH.isRemotePresent(cp.getConnection())) Net.CH.sendToServer(a);
    }
}
