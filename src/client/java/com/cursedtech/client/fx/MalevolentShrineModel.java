package com.cursedtech.client.fx;

import com.cursedtech.CursedTech;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.gl.VertexBuffer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

public final class MalevolentShrineModel {
    private static final Identifier ASSET = CursedTech.id("models/domain/malevolent_shrine.glb");
    private static ShrineGeometry.Model pending;
    private static VertexBuffer pavilion, jaw;

    private MalevolentShrineModel() {}

    public static void init() {
        ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override public Identifier getFabricId() { return CursedTech.id("shrine_model"); }
            @Override public void reload(ResourceManager resources) {
                try (var stream = resources.open(ASSET)) {
                    pending = ShrineGeometry.read(stream.readAllBytes());
                } catch (Exception error) {
                    CursedTech.LOGGER.error("Could not read Malevolent Shrine mesh", error);
                }
            }
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> close());
    }

    private static VertexBuffer upload(ShrineGeometry.Part part) {
        VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
        try (var allocator = new BufferAllocator(part.triangles().length * 24)) {
            var builder = new BufferBuilder(allocator, VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_TEXTURE_COLOR);
            for (int index : part.triangles()) {
                int p = index * 3;
                float[] pos = part.position();
                builder.vertex(pos[p], pos[p + 1], pos[p + 2]).texture(part.uv()[index * 2], part.uv()[index * 2 + 1])
                    .color(part.color()[index]);
            }
            buffer.bind();
            buffer.upload(builder.end());
            return buffer;
        } catch (RuntimeException error) {
            buffer.close();
            throw error;
        } finally {
            VertexBuffer.unbind();
        }
    }

    private static void close() {
        if (pavilion != null) pavilion.close();
        if (jaw != null) jaw.close();
        pavilion = jaw = null;
    }

    static boolean isVisible(DomainScenes.Frame scene, Vec3d camera, Frustum frustum) {
        if (frustum == null) return true;
        // Conservative bounds of the existing GLB, including ShrinePose's reveal and jaw travel.
        double heading = Math.toRadians(scene.heading());
        Vec3d center = camera.add(scene.center()).add(13 * Math.sin(heading), 3.2, -13 * Math.cos(heading));
        return frustum.isVisible(Box.of(center, 21, 19.2, 21));
    }

    static void draw(DomainScenes.Frame scene, Matrix4f view) {
        if (scene.presence() < .025f) return;
        if (pending != null) {
            VertexBuffer next = upload(pending.pavilion());
            try {
                VertexBuffer nextJaw = upload(pending.mandible());
                close();
                pavilion = next;
                jaw = nextJaw;
            } catch (RuntimeException error) {
                next.close();
                throw error;
            }
            pending = null;
        }
        if (pavilion == null) return;
        var c = scene.center();
        var center = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(view).translate((float)c.x, (float)c.y, (float)c.z);
        var model = ShrinePose.pavilion(center, scene.heading(), scene.presence());
        FxLayers.SHRINE_MODEL.startDrawing();
        try {
            var shader = RenderSystem.getShader();
            var projection = RenderSystem.getProjectionMatrix();
            pavilion.bind();
            pavilion.draw(model, projection, shader);
            jaw.bind();
            jaw.draw(ShrinePose.mandible(model, scene.wave()), projection, shader);
        } finally {
            VertexBuffer.unbind();
            FxLayers.SHRINE_MODEL.endDrawing();
        }
    }
}
