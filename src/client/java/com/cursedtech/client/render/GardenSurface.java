package com.cursedtech.client.render;

import com.cursedtech.client.ClientUtil;
import com.cursedtech.domain.ShadowFloor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.lang.ref.WeakReference;
import java.util.Arrays;

/** Shared clipping for shader and fallback paths. No block scan while the scene is absent.
 * Keep the exact world-space origin for physics samples, camera-relative coordinates for vertices. */
public final class GardenSurface {
    private static final GardenSurface[] SLOTS = new GardenSurface[8];
    private static WeakReference<ClientWorld> lastWorld = new WeakReference<>(null);

    private final Vec3d center;
    private final GardenMask mask;
    private Vec3d visible;
    private long touched = Long.MIN_VALUE;

    private GardenSurface(Vec3d origin) {
        center = origin;
        mask = new GardenMask(center.x, center.z);
    }

    public static void prepare(Vec3d relative, Vec3d origin) {
        var client = MinecraftClient.getInstance();
        ClientWorld world = client.world;
        var player = client.player;
        if (world == null || player == null) return;
        if (world != lastWorld.get()) {
            Arrays.fill(SLOTS, null);
            lastWorld = new WeakReference<>(world);
        }
        long tick = world.getTime();
        GardenSurface surface = null;
        int available = -1;
        for (int i = 0; i < SLOTS.length; i++) {
            GardenSurface candidate = SLOTS[i];
            if (candidate == null || tick - candidate.touched > 2 || tick < candidate.touched) {
                available = i;
            } else if (candidate.center.equals(origin)) {
                surface = candidate;
                break;
            }
        }
        if (surface == null) {
            if (available < 0) return; // cosmetic cap; never evict a field still rendering this frame
            SLOTS[available] = surface = new GardenSurface(origin);
        }
        surface.visible = relative;
        if (surface.touched == tick) return;
        surface.touched = tick;
        surface.mask.update(tick, (x,z) -> ShadowFloor.surface(world, origin, x, z, player) - origin.y);
    }

    private static GardenMask find(Vec3d relative) {
        for (var surface : SLOTS)
            if (surface != null && relative.equals(surface.visible)) return surface.mask;
        return null;
    }

    public static double height(Vec3d relative, double x, double z) {
        var mask = find(relative);
        return mask == null ? Double.NaN : mask.at(x,z);
    }

    public static void draw(VertexConsumer vc, Matrix4f m, Vec3d relative, double radius,
                            float presence, float age, boolean shader) {
        var mask = find(relative);
        if (mask == null || !(radius > 0)) return;
        float r = (float)radius;
        int channel = (Math.round(Math.min(1, age / 24) * 255) << 16) | 255;
        for (int i = 0; i < mask.count; i++) {
            float a = Math.max(-r, mask.row[i]), b = Math.min(r, mask.row[i] + 1);
            if (a >= b) continue;
            float mid = (a + b) * .5f;
            float edge = (float)Math.sqrt(Math.max(0, r*r - mid*mid));
            float l = Math.max(-edge, mask.left[i]), h = Math.min(edge, mask.right[i]);
            if (l >= h) continue;
            float y = (float)relative.y + mask.height[i] + .038f;
            int color = shader ? ClientUtil.argb(channel, presence)
                : ClientUtil.argb(0x1B1031, (.77f + .07f * (float)Math.sin(age * .14 + mid * .72)) * presence);
            vertex(vc,m,relative,l,y,a,r,color,shader);
            vertex(vc,m,relative,l,y,b,r,color,shader);
            vertex(vc,m,relative,h,y,b,r,color,shader);
            vertex(vc,m,relative,h,y,a,r,color,shader);
        }
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, Vec3d c, float x, float y, float z,
                               float r, int color, boolean shader) {
        vc.vertex(m, (float)c.x + x, y, (float)c.z + z);
        // Keep mode 3 in the same UV space as the original single pool; never restart the ink per tile.
        if (shader) vc.texture(6.5f + .5f*x/r, .5f + .5f*z/r);
        vc.color(color);
    }
}
