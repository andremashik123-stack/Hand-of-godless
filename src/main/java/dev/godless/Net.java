package dev.godless;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

public final class Net {
    private static final String V = "2";
    /** acceptMissingOr: a client with this mod can still join servers that do not have it. */
    public static final SimpleChannel CH = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(GodlessMod.MODID, "main"), () -> V,
            NetworkRegistry.acceptMissingOr(V), NetworkRegistry.acceptMissingOr(V));

    public static void register() {
        int i = 0;
        CH.registerMessage(i++, Action.class, Action::write, Action::read, Action::handle);
        CH.registerMessage(i++, Sync.class, Sync::write, Sync::read, Sync::handle);
        CH.registerMessage(i++, ShadowPkt.class, ShadowPkt::write, ShadowPkt::read, ShadowPkt::handle);
        CH.registerMessage(i++, OmniPkt.class, OmniPkt::write, OmniPkt::read, OmniPkt::handle);
        CH.registerMessage(i++, ScalePkt.class, ScalePkt::write, ScalePkt::read, ScalePkt::handle);
        CH.registerMessage(i++, FxPkt.class, FxPkt::write, FxPkt::read, FxPkt::handle);
    }

    /** type 0 = key state (a = key 0..2), 1 = select (a = power), 2 = unlock, 3 = upgrade rank */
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
                    case 3 -> PowerHandler.upgrade(p, m.a);
                    default -> { }
                }
            });
            c.get().setPacketHandled(true);
        }
    }

    public record Sync(int mask, int sel, float energy, float max, boolean op, int cel, boolean phase, long ranks, boolean imm) {
        static void write(Sync m, FriendlyByteBuf b) {
            b.writeInt(m.mask); b.writeInt(m.sel); b.writeFloat(m.energy); b.writeFloat(m.max);
            b.writeBoolean(m.op); b.writeInt(m.cel); b.writeBoolean(m.phase); b.writeLong(m.ranks); b.writeBoolean(m.imm);
        }
        static Sync read(FriendlyByteBuf b) {
            return new Sync(b.readInt(), b.readInt(), b.readFloat(), b.readFloat(), b.readBoolean(), b.readInt(), b.readBoolean(), b.readLong(), b.readBoolean());
        }
        static void handle(Sync m, Supplier<NetworkEvent.Context> c) {
            c.get().enqueueWork(() -> {
                ClientState.mask = m.mask; ClientState.sel = m.sel; ClientState.energy = m.energy; ClientState.max = m.max;
                ClientState.op = m.op; ClientState.cel = m.cel; ClientState.phase = m.phase; ClientState.ranks = m.ranks; ClientState.imm = m.imm;
            });
            c.get().setPacketHandled(true);
        }
    }

    /** A burnt silhouette of an erased mob. nx/nz = wall normal, ny = 1 for a floor decal. */
    public record ShadowPkt(String dim, ResourceLocation type, double x, double y, double z, float yaw, int nx, int ny, int nz) {
        static void write(ShadowPkt m, FriendlyByteBuf b) {
            b.writeUtf(m.dim); b.writeResourceLocation(m.type);
            b.writeDouble(m.x); b.writeDouble(m.y); b.writeDouble(m.z); b.writeFloat(m.yaw);
            b.writeInt(m.nx); b.writeInt(m.ny); b.writeInt(m.nz);
        }
        static ShadowPkt read(FriendlyByteBuf b) {
            return new ShadowPkt(b.readUtf(), b.readResourceLocation(), b.readDouble(), b.readDouble(), b.readDouble(),
                    b.readFloat(), b.readInt(), b.readInt(), b.readInt());
        }
        static void handle(ShadowPkt m, Supplier<NetworkEvent.Context> c) {
            c.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHooks.shadow(m)));
            c.get().setPacketHandled(true);
        }
    }

    /** Omniscience: ticks to show + structure bounding boxes {minX,minY,minZ,maxX,maxY,maxZ}. */
    public record OmniPkt(int ticks, List<int[]> boxes) {
        static void write(OmniPkt m, FriendlyByteBuf b) {
            b.writeInt(m.ticks); b.writeInt(m.boxes.size());
            for (int[] a : m.boxes) for (int v : a) b.writeInt(v);
        }
        static OmniPkt read(FriendlyByteBuf b) {
            int t = b.readInt(), n = b.readInt();
            List<int[]> l = new ArrayList<>();
            for (int i = 0; i < n; i++) { int[] a = new int[6]; for (int j = 0; j < 6; j++) a[j] = b.readInt(); l.add(a); }
            return new OmniPkt(t, l);
        }
        static void handle(OmniPkt m, Supplier<NetworkEvent.Context> c) {
            c.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHooks.omni(m)));
            c.get().setPacketHandled(true);
        }
    }

    public record ScalePkt(UUID id, float scale) {
        static void write(ScalePkt m, FriendlyByteBuf b) { b.writeUUID(m.id); b.writeFloat(m.scale); }
        static ScalePkt read(FriendlyByteBuf b) { return new ScalePkt(b.readUUID(), b.readFloat()); }
        static void handle(ScalePkt m, Supplier<NetworkEvent.Context> c) {
            c.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHooks.scale(m)));
            c.get().setPacketHandled(true);
        }
    }

    /** Visual effect request (see Fx). a = first point, b = second point / extra params. */
    public record FxPkt(int type, double x, double y, double z, double x2, double y2, double z2, int rgb, float size, int life) {
        static void write(FxPkt m, FriendlyByteBuf b) {
            b.writeInt(m.type); b.writeDouble(m.x); b.writeDouble(m.y); b.writeDouble(m.z);
            b.writeDouble(m.x2); b.writeDouble(m.y2); b.writeDouble(m.z2); b.writeInt(m.rgb); b.writeFloat(m.size); b.writeInt(m.life);
        }
        static FxPkt read(FriendlyByteBuf b) {
            return new FxPkt(b.readInt(), b.readDouble(), b.readDouble(), b.readDouble(), b.readDouble(), b.readDouble(), b.readDouble(),
                    b.readInt(), b.readFloat(), b.readInt());
        }
        static void handle(FxPkt m, Supplier<NetworkEvent.Context> c) {
            c.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHooks.fx(m)));
            c.get().setPacketHandled(true);
        }
    }
}
