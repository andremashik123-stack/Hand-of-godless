package dev.godless;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.common.Tags;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** All client-side visuals: real Sun/Moon removal, void shadows, omniscience overlay, held body, player scaling. */
@Mod.EventBusSubscriber(modid = GodlessMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ClientRender {
    public record Decal(String dim, ResourceLocation type, double x, double y, double z, float yaw, int nx, int ny, int nz) { }

    static final ResourceLocation SUN = new ResourceLocation("textures/environment/sun.png");
    static final ResourceLocation MOON = new ResourceLocation("textures/environment/moon_phases.png");
    static final ResourceLocation HELD_SUN = new ResourceLocation(GodlessMod.MODID, "textures/misc/held_sun.png");
    static final ResourceLocation HELD_MOON = new ResourceLocation(GodlessMod.MODID, "textures/misc/held_moon.png");

    static final List<Decal> DECALS = new ArrayList<>();
    static final Map<ResourceLocation, Entity> CACHE = new HashMap<>();
    static final List<BlockPos> ORES = new ArrayList<>();
    public static List<int[]> structures = List.of();
    static int appliedSky = 0;

    // ------------------------------------------------------------ decal storage

    public static void addDecal(Decal d) {
        DECALS.add(d);
        if (DECALS.size() > 500) DECALS.remove(0);
        saveDecals();
    }

    private static Path decalFile() {
        Minecraft mc = Minecraft.getInstance();
        String key = "world";
        if (mc.getSingleplayerServer() != null) key = mc.getSingleplayerServer().getWorldData().getLevelName();
        else if (mc.getCurrentServer() != null) key = mc.getCurrentServer().ip;
        return FMLPaths.GAMEDIR.get().resolve("godless_shadows_" + key.replaceAll("[^a-zA-Z0-9._-]", "_") + ".json");
    }

    private static void saveDecals() {
        try {
            JsonArray arr = new JsonArray();
            for (Decal d : DECALS) {
                JsonObject o = new JsonObject();
                o.addProperty("dim", d.dim()); o.addProperty("type", d.type().toString());
                o.addProperty("x", d.x()); o.addProperty("y", d.y()); o.addProperty("z", d.z());
                o.addProperty("yaw", d.yaw()); o.addProperty("nx", d.nx()); o.addProperty("ny", d.ny()); o.addProperty("nz", d.nz());
                arr.add(o);
            }
            Files.writeString(decalFile(), arr.toString());
        } catch (Exception ignored) { }
    }

    private static void loadDecals() {
        DECALS.clear();
        try {
            Path f = decalFile();
            if (!Files.exists(f)) return;
            for (var el : JsonParser.parseString(Files.readString(f)).getAsJsonArray()) {
                JsonObject o = el.getAsJsonObject();
                DECALS.add(new Decal(o.get("dim").getAsString(), new ResourceLocation(o.get("type").getAsString()),
                        o.get("x").getAsDouble(), o.get("y").getAsDouble(), o.get("z").getAsDouble(), o.get("yaw").getAsFloat(),
                        o.get("nx").getAsInt(), o.get("ny").getAsInt(), o.get("nz").getAsInt()));
            }
        } catch (Exception ignored) { }
    }

    @SubscribeEvent
    public static void loggedIn(ClientPlayerNetworkEvent.LoggingIn e) { loadDecals(); }

    @SubscribeEvent
    public static void loggedOut(ClientPlayerNetworkEvent.LoggingOut e) {
        DECALS.clear(); CACHE.clear(); ORES.clear(); FxClient.ITEMS.clear();
        ClientState.reset();
        setSky(0);
    }

    // ------------------------------------------------------------ tick: sky + omni scan

    /** Swaps the vanilla sun/moon textures for transparent ones, so the body really disappears from the sky. */
    static void setSky(int c) {
        appliedSky = c;
        TextureManager tm = Minecraft.getInstance().getTextureManager();
        tm.register(SUN, c == 1 ? new DynamicTexture(new NativeImage(NativeImage.Format.RGBA, 32, 32, true)) : new SimpleTexture(SUN));
        tm.register(MOON, c == 2 ? new DynamicTexture(new NativeImage(NativeImage.Format.RGBA, 128, 64, true)) : new SimpleTexture(MOON));
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (ClientState.cel != appliedSky) setSky(ClientState.cel);
        if (ClientState.cel != 0) mc.level.setDayTime(18000L); // sky goes dark while the body is in your hand
        if (ClientState.omniTicks > 0) {
            ClientState.omniTicks--;
            if (mc.level.getGameTime() % 20 == 0) scanOres(mc);
        } else if (!ORES.isEmpty()) { ORES.clear(); structures = List.of(); }
    }

    private static void scanOres(Minecraft mc) {
        ORES.clear();
        BlockPos o = mc.player.blockPosition();
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        int r = 24;
        for (int x = -r; x <= r; x++) for (int y = -r; y <= r; y++) for (int z = -r; z <= r; z++) {
            mp.set(o.getX() + x, o.getY() + y, o.getZ() + z);
            BlockState s = mc.level.getBlockState(mp);
            if (!s.isAir() && s.is(Tags.Blocks.ORES)) {
                ORES.add(mp.immutable());
                if (ORES.size() > 800) return;
            }
        }
    }

    // ------------------------------------------------------------ world rendering

    @SubscribeEvent
    public static void renderLevel(RenderLevelStageEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        // Stage is a class (not an enum) in Forge 1.20.1, so compare instances
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) renderDecals(e, mc);
        else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) { renderOmni(e, mc); renderHeld(e); FxClient.render(e.getPoseStack(), e.getCamera(), e.getPartialTick()); }
    }

    /** Burnt black silhouette of the erased mob: its real model, flattened onto the wall/floor and drawn pure black. */
    private static void renderDecals(RenderLevelStageEvent e, Minecraft mc) {
        if (DECALS.isEmpty()) return;
        String dim = mc.level.dimension().location().toString();
        PoseStack ps = e.getPoseStack();
        Vec3 cam = e.getCamera().getPosition();
        EntityRenderDispatcher ed = mc.getEntityRenderDispatcher();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        MultiBufferSource black = rt -> new BlackVC(buf.getBuffer(rt));
        ed.setRenderShadow(false);
        for (Decal d : DECALS) {
            if (!d.dim().equals(dim)) continue;
            double dx = d.x() - cam.x, dy = d.y() - cam.y, dz = d.z() - cam.z;
            if (dx * dx + dy * dy + dz * dz > 64 * 64) continue;
            Entity ent = CACHE.computeIfAbsent(d.type(), k -> {
                EntityType<?> t = ForgeRegistries.ENTITY_TYPES.getValue(k);
                return t == null ? null : t.create(mc.level);
            });
            if (ent == null) continue;
            float yaw = d.ny() == 1 ? d.yaw() : (float) (Mth.atan2(-d.nx(), d.nz()) * 57.29578);
            ent.setYRot(yaw); ent.yRotO = yaw; ent.setXRot(0); ent.xRotO = 0;
            if (ent instanceof LivingEntity le) { le.yBodyRot = yaw; le.yBodyRotO = yaw; le.yHeadRot = yaw; le.yHeadRotO = yaw; }
            ps.pushPose();
            if (d.ny() == 1) {
                ps.translate(dx, dy, dz);
                ps.scale(1f, 0.02f, 1f);
                ps.mulPose(Axis.XP.rotationDegrees(-90f)); // lie on the floor, face up
            } else {
                ps.translate(dx + d.nx() * 0.03, dy, dz + d.nz() * 0.03);
                ps.scale(d.nx() != 0 ? 0.02f : 1f, 1f, d.nz() != 0 ? 0.02f : 1f); // flatten along the wall normal
            }
            try { ed.render(ent, 0, 0, 0, yaw, 0f, ps, black, 0xF000F0); } catch (Exception ignored) { }
            ps.popPose();
        }
        buf.endBatch();
        ed.setRenderShadow(true);
    }

    private static void renderOmni(RenderLevelStageEvent e, Minecraft mc) {
        if (ClientState.omniTicks <= 0) return;
        PoseStack ps = e.getPoseStack();
        Vec3 cam = e.getCamera().getPosition();
        MultiBufferSource.BufferSource bs = mc.renderBuffers().bufferSource();
        VertexConsumer vc = bs.getBuffer(RenderType.lines());
        RenderSystem.disableDepthTest(); // see through walls
        for (BlockPos bp : ORES)
            LevelRenderer.renderLineBox(ps, vc, new AABB(bp).move(-cam.x, -cam.y, -cam.z), 0.2f, 1f, 1f, 1f);
        for (int[] b : structures)
            LevelRenderer.renderLineBox(ps, vc, new AABB(b[0], b[1], b[2], b[3] + 1, b[4] + 1, b[5] + 1).move(-cam.x, -cam.y, -cam.z), 1f, 0.2f, 1f, 1f);
        bs.endBatch(RenderType.lines());
        RenderSystem.enableDepthTest();
    }

    /** The Sun / Moon floating in your hand. */
    private static void renderHeld(RenderLevelStageEvent e) {
        if (ClientState.cel == 0) return;
        Camera cam = e.getCamera();
        Vector3f look = cam.getLookVector(), left = cam.getLeftVector(), up = cam.getUpVector();
        float cx = look.x * 1.3f - left.x * 0.55f - up.x * 0.45f;
        float cy = look.y * 1.3f - left.y * 0.55f - up.y * 0.45f;
        float cz = look.z * 1.3f - left.z * 0.55f - up.z * 0.45f;
        float s = 0.3f;
        Matrix4f m = e.getPoseStack().last().pose();
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, ClientState.cel == 1 ? HELD_SUN : HELD_MOON);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        float[][] c = {{-1, -1, 0, 1}, {1, -1, 1, 1}, {1, 1, 1, 0}, {-1, 1, 0, 0}};
        for (float[] k : c)
            bb.vertex(m, cx + left.x * s * k[0] + up.x * s * k[1], cy + left.y * s * k[0] + up.y * s * k[1],
                    cz + left.z * s * k[0] + up.z * s * k[1]).uv(k[2], k[3]).endVertex();
        BufferUploader.drawWithShader(bb.end());
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    // ------------------------------------------------------------ player scale (model)

    @SubscribeEvent
    public static void scalePre(RenderPlayerEvent.Pre e) {
        float s = ScaleState.get(e.getEntity());
        if (s != 1f) { e.getPoseStack().pushPose(); e.getPoseStack().scale(s, s, s); }
    }

    @SubscribeEvent
    public static void scalePost(RenderPlayerEvent.Post e) {
        if (ScaleState.get(e.getEntity()) != 1f) e.getPoseStack().popPose();
    }

    /** Forces every vertex colour to black, keeping alpha and the model's shape. */
    private static final class BlackVC implements VertexConsumer {
        private final VertexConsumer v;
        BlackVC(VertexConsumer v) { this.v = v; }
        @Override public VertexConsumer vertex(double x, double y, double z) { v.vertex(x, y, z); return this; }
        @Override public VertexConsumer color(int r, int g, int b, int a) { v.color(0, 0, 0, a); return this; }
        @Override public VertexConsumer uv(float u, float w) { v.uv(u, w); return this; }
        @Override public VertexConsumer overlayCoords(int u, int w) { v.overlayCoords(u, w); return this; }
        @Override public VertexConsumer uv2(int u, int w) { v.uv2(u, w); return this; }
        @Override public VertexConsumer normal(float x, float y, float z) { v.normal(x, y, z); return this; }
        @Override public void endVertex() { v.endVertex(); }
        @Override public void defaultColor(int r, int g, int b, int a) { v.defaultColor(0, 0, 0, a); }
        @Override public void unsetDefaultColor() { v.unsetDefaultColor(); }
    }
}
