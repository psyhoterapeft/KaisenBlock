package com.cursedtech.client.render;

import com.cursedtech.CursedTech;
import com.cursedtech.client.ClientUtil;
import com.cursedtech.client.fx.FxDraw;
import com.cursedtech.client.fx.FxLayers;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.resource.ResourceFactory;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

/** Transparent spherical shell, drawn with depth testing and with the camera on either side. */
public final class SimpleDomainRenderEngine {
    private static final String NAME = "cursedtech_simple_domain";
    private static final boolean IRIS = FabricLoader.getInstance().isModLoaded("iris");
    private static final Vec3d UP = new Vec3d(0, 1, 0);
    private static final Mesh DISTANT = new Mesh(8, 16);
    private static final Mesh MEDIUM = new Mesh(12, 24);
    private static final Mesh HIGH = new Mesh(16, 32);
    private static final Mesh ULTRA = new Mesh(20, 40);
    private static ShaderProgram shader;
    private static boolean attempted;
    private static volatile boolean reload;

    private SimpleDomainRenderEngine() {}

    public static void init() {
        ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override public Identifier getFabricId() { return CursedTech.id("simple_domain_render_reload"); }
            @Override public void reload(ResourceManager manager) { reload = true; }
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> close());
    }

    private static void close() {
        if (shader != null) {
            shader.close();
            shader = null;
        }
    }

    private static boolean ready(RenderQuality quality) {
        if (!RenderSystem.isOnRenderThread() || IRIS || quality == RenderQuality.LOW) return false;
        if (reload) {
            reload = false;
            close();
            attempted = false;
        }
        if (!attempted) {
            attempted = true;
            try {
                ResourceManager manager = MinecraftClient.getInstance().getResourceManager();
                ResourceFactory assets = id -> id.getPath().startsWith("shaders/core/" + NAME)
                    ? manager.getResource(CursedTech.id(id.getPath())) : manager.getResource(id);
                shader = new ShaderProgram(assets, NAME, VertexFormats.POSITION_TEXTURE_COLOR);
                CursedTech.LOGGER.info("Cursed Render Engine: Simple Domain shader loaded");
            } catch (Exception | LinkageError error) {
                close();
                CursedTech.LOGGER.warn("Simple Domain shader unavailable; using mesh effects", error);
            }
        }
        return shader != null;
    }

    static ShaderProgram program() {
        if (shader != null) {
            var quality = shader.getUniform("SimpleDomainQuality");
            if (quality != null) quality.set(RenderQuality.current().ordinal());
        }
        return shader;
    }

    public static void draw(VertexConsumerProvider buffers, Matrix4f matrix, Vec3d center, double radius,
                            float age, float ripple, float alpha, double distanceSq) {
        if (alpha <= .003f) return;
        RenderQuality quality = RenderQuality.current();
        boolean distant = distanceSq > 32 * 32;
        if (ready(quality)) {
            Mesh mesh = distant ? DISTANT : quality == RenderQuality.ULTRA ? ULTRA
                : quality == RenderQuality.HIGH ? HIGH : MEDIUM;
            mesh.draw(buffers.getBuffer(CursedRenderLayers.SIMPLE_DOMAIN), matrix, center, radius, age, ripple, alpha, distanceSq);
            return;
        }
        drawFallback(buffers.getBuffer(FxLayers.SHADE), matrix, center, radius, ripple, alpha, distant);
    }

    private static void drawFallback(VertexConsumer vertices, Matrix4f matrix, Vec3d center, double radius,
                                     float ripple, float alpha, boolean distant) {
        int segments = distant ? 16 : 28;
        FxDraw.sphereFresnel(vertices, matrix, center, radius, 0xA8DCFF, .012f * alpha, .085f * alpha,
            2, Vec3d.ZERO, distant ? 8 : 12, segments, -Math.PI / 2);
        FxDraw.ring(vertices, matrix, center.add(0, .045, 0), radius * .986, radius,
            ClientUtil.argb(0x8ACCFF, .03f * alpha), ClientUtil.argb(0xDAF5FF, .36f * alpha), segments);
        if (ripple < 1f) {
            double angle = Math.acos(.06 + .88 * ripple);
            int edge = ClientUtil.argb(0xECFAFF, .33f * alpha * (1f - ripple));
            int clear = ClientUtil.argb(0x8ACCFF, 0);
            FxDraw.capRing(vertices, matrix, center, radius * 1.003, UP, angle, angle + .055, edge, clear, segments);
            FxDraw.capRing(vertices, matrix, center, radius * 1.003, UP, Math.PI - angle, Math.PI - angle - .055, edge, clear, segments);
        }
    }

    private static final class Mesh {
        private final int latitudes;
        private final int longitudes;
        private final Vec3d[] normals;
        private final int[] colors;

        private Mesh(int latitudes, int longitudes) {
            this.latitudes = latitudes;
            this.longitudes = longitudes;
            normals = new Vec3d[(latitudes + 1) * (longitudes + 1)];
            colors = new int[normals.length];
            int index = 0;
            for (int lat = 0; lat <= latitudes; lat++) {
                double elevation = Math.PI * ((double) lat / latitudes - .5);
                for (int lon = 0; lon <= longitudes; lon++) {
                    double theta = Math.PI * 2 * lon / longitudes;
                    normals[index++] = new Vec3d(Math.cos(elevation) * Math.cos(theta), Math.sin(elevation),
                        Math.cos(elevation) * Math.sin(theta));
                }
            }
        }

        private void draw(VertexConsumer vertices, Matrix4f matrix, Vec3d center, double radius,
                          float age, float ripple, float alpha, double distanceSq) {
            int shaderData = (Math.round(age * 255) << 16) | (Math.round(ripple * 255) << 8);
            for (int i = 0; i < normals.length; i++) {
                double offset = center.dotProduct(normals[i]);
                double rayLength = Math.sqrt(Math.max(1e-8, distanceSq + radius * radius + 2 * radius * offset));
                double facing = Math.min(1, Math.abs((offset + radius) / rayLength));
                colors[i] = ClientUtil.argb(shaderData | (int) Math.round((1 - facing) * 255), alpha);
            }
            for (int lat = 0; lat < latitudes; lat++) {
                for (int lon = 0; lon < longitudes; lon++) {
                    vertex(vertices, matrix, center, radius, lat, lon);
                    vertex(vertices, matrix, center, radius, lat, lon + 1);
                    vertex(vertices, matrix, center, radius, lat + 1, lon + 1);
                    vertex(vertices, matrix, center, radius, lat + 1, lon);
                }
            }
        }

        private void vertex(VertexConsumer vertices, Matrix4f matrix, Vec3d center, double radius, int lat, int lon) {
            int index = lat * (longitudes + 1) + lon;
            Vec3d normal = normals[index];
            vertices.vertex(matrix, (float) (center.x + normal.x * radius), (float) (center.y + normal.y * radius),
                (float) (center.z + normal.z * radius)).texture((float) lon / longitudes, (float) lat / latitudes).color(colors[index]);
        }
    }
}
