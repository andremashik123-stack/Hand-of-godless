package dev.godless;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

public final class Net {
    private static final String V = "1";
    public static final SimpleChannel CH = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(GodlessMod.MODID, "main"), () -> V, V::equals, V::equals);

    public static void register() {
        int i = 0;
        CH.registerMessage(i++, Action.class, Action::write, Action::read, Action::handle);
        CH.registerMessage(i++, Sync.class, Sync::write, Sync::read, Sync::handle);
    }

    /** type 0 = key state (a = key index 0..2, down), 1 = select power (a = ordinal), 2 = unlock power (a = ordinal) */
    public record Action(int type, int a, boolean down) {
        static void write(Action m, FriendlyByteBuf b) { b.writeInt(m.type); b.writeInt(m.a); b.writeBoolean(m.down); }
        static Action read(FriendlyByteBuf b) { return new Action(b.readInt(), b.readInt(), b.readBoolean()); }
        static void handle(Action m, Supplier<NetworkEvent.Context> c) {
            c.get().enqueueWork(() -> {
                ServerPlayer p = c.get().getSender();
                if (p == null) return;
                switch (m.type) {
                    case 0 -> PowerHandler.setHeld(p, m.a, m.down);
                    case 1 -> PowerHandler.select(p, m.a);
                    case 2 -> PowerHandler.tryUnlock(p, m.a);
                    default -> { }
                }
            });
            c.get().setPacketHandled(true);
        }
    }

    public record Sync(int mask, int sel, float energy, float max, boolean op) {
        static void write(Sync m, FriendlyByteBuf b) {
            b.writeInt(m.mask); b.writeInt(m.sel); b.writeFloat(m.energy); b.writeFloat(m.max); b.writeBoolean(m.op);
        }
        static Sync read(FriendlyByteBuf b) {
            return new Sync(b.readInt(), b.readInt(), b.readFloat(), b.readFloat(), b.readBoolean());
        }
        static void handle(Sync m, Supplier<NetworkEvent.Context> c) {
            c.get().enqueueWork(() -> {
                ClientState.mask = m.mask; ClientState.sel = m.sel;
                ClientState.energy = m.energy; ClientState.max = m.max; ClientState.op = m.op;
            });
            c.get().setPacketHandled(true);
        }
    }
}
