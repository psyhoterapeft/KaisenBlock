package com.cursedtech.client.render;

import com.cursedtech.vfx.EffectProfile;

import com.cursedtech.client.ClientUtil;
import com.cursedtech.client.fx.FxDraw;
import com.cursedtech.entity.TechniqueProjectileEntity;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

public class TechniqueProjectileRenderer extends EntityRenderer<TechniqueProjectileEntity> {
    private static final Identifier TEX = Identifier.of("minecraft", "textures/block/white_concrete.png");

    public TechniqueProjectileRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(TechniqueProjectileEntity e, float yaw, float tickDelta, MatrixStack ms, VertexConsumerProvider vcp, int light) {
        Matrix4f m = ms.peek().getPositionMatrix();
        if (!com.cursedtech.client.fx.FxManager.deferProjectile(e,tickDelta,m)) {
            drawVisual(e,tickDelta,m,vcp);
        }
        super.render(e, yaw, tickDelta, ms, vcp, light);
    }

    public static void drawVisual(TechniqueProjectileEntity e, float tickDelta, Matrix4f m, VertexConsumerProvider vcp) {
        float t = e.age + tickDelta;
        float s = e.getFxScale();
        Vec3d c = Vec3d.ZERO;
        Vec3d vel = e.getVelocity();
        if (vel.lengthSquared() < 1.0E-6) vel = new Vec3d(0, 0, 1);
        double pulse = 1 + 0.1 * Math.sin(t * 0.9);
        switch (e.getKind()) {
            case TechniqueProjectileEntity.RED -> {
                double distance = e.getPos().distanceTo(net.minecraft.client.MinecraftClient.getInstance().gameRenderer.getCamera().getPos());
                if (CursedRenderEngine.orb(vcp,m,c,EffectProfile.RED,s*pulse,0xFF2A3A,1f,distance)) {
                    CursedRenderEngine.redTrail(vcp,m,vel,s,t,distance);
                    break;
                }
                orb(vcp, m, c, s * pulse, 0xFF2A3A, 0xFFD0D0);
                var vc = vcp.getBuffer(RenderLayer.getLightning());
                FxDraw.beam(vc, m, c, vel.multiply(-1), 3.5 * s, 0.5 * s, 0.02, ClientUtil.argb(0xFF2A3A, 0.5f), ClientUtil.argb(0xFF2A3A, 0f));
                trail(vc, m, vel, 4.5 * s, 0.8 * s, t * 0.6, 0xFF4B55);
            }
            case TechniqueProjectileEntity.PURPLE -> {
                double distance = e.getPos().distanceTo(net.minecraft.client.MinecraftClient.getInstance().gameRenderer.getCamera().getPos());
                if (CursedRenderEngine.orb(vcp,m,c,EffectProfile.PURPLE,s*pulse,0xA040FF,1f,distance)) {
                    CursedRenderEngine.purpleTrail(vcp,m,vel,s,t,distance);
                    break;
                }
                FxDraw.sphere(vcp.getBuffer(RenderLayer.getDebugQuads()), m, c, s * 0.55, ClientUtil.argb(0x10001A, 0.9f), 8, 14, -Math.PI / 2, false);
                orb(vcp, m, c, s * pulse, 0xA040FF, 0xF0D8FF);
                var vc = vcp.getBuffer(RenderLayer.getLightning());
                for (int i = 0; i < 3; i++) {
                    Vec3d axis = new Vec3d(Math.cos(t * 0.2 + i * 2.1), Math.sin(t * 0.13 + i), Math.sin(t * 0.2 + i * 2.1)).normalize();
                    FxDraw.slash(vc, m, c, axis, s * 1.6, s * 0.3, t * 0.4 + i, 1.0, ClientUtil.argb(0xA040FF, 0f), ClientUtil.argb(0xE0B0FF, 0.6f));
                }
                FxDraw.beam(vc, m, c, vel.multiply(-1), 6 * s, s, 0.05, ClientUtil.argb(0xA040FF, 0.35f), ClientUtil.argb(0xA040FF, 0f));
                trail(vc, m, vel, 6 * s, 0.9 * s, t * 0.3, 0x8166FF);
                trail(vc, m, vel, 5 * s, 0.65 * s, -t * 0.36, 0xF74095);
            }
            case TechniqueProjectileEntity.SLASH -> {
                if(!SlashRenderEngine.dismantle(vcp,m,vel,s,t,e.getId()))
                    slash(vcp,m,vel,s,0xE0303A,t);
            }
            case TechniqueProjectileEntity.KATANA -> slash(vcp, m, vel, s, 0xCFE8FF, t);
            case TechniqueProjectileEntity.FIRE_ARROW -> {
                double distance=e.getPos().distanceTo(net.minecraft.client.MinecraftClient.getInstance().gameRenderer.getCamera().getPos());
                if(FireRenderEngine.arrow(vcp,m,c,vel,s,t,distance)) break;
                var vc = vcp.getBuffer(RenderLayer.getLightning());
                FxDraw.beam(vc, m, c.add(vel.normalize().multiply(1.2 * s)), vel.multiply(-1), 4.5 * s, 0.35 * s, 0.02, ClientUtil.argb(0xFFF0A0, 0.95f), ClientUtil.argb(0xFF5A00, 0.1f));
                FxDraw.beam(vc, m, c.add(vel.normalize().multiply(1.2 * s)), vel.multiply(-1), 5.5 * s, 0.9 * s, 0.1, ClientUtil.argb(0xFF7A1A, 0.5f), ClientUtil.argb(0xFF2A00, 0f));
                trail(vc, m, vel, 6.5 * s, 0.6 * s, t * 0.78, 0xFFC055);
                orb(vcp, m, c, 0.6 * s * pulse, 0xFF7A1A, 0xFFF0C0);
            }
            case TechniqueProjectileEntity.FIRE -> orb(vcp, m, c, 0.5 * s * pulse, 0xFF7A1A, 0xFFE080);
            default -> orb(vcp, m, c, 0.4, 0xFFFFFF, 0xFFFFFF);
        }
    }

    private static void orb(VertexConsumerProvider vcp, Matrix4f m, Vec3d c, double r, int color, int core) {
        var vc = vcp.getBuffer(RenderLayer.getLightning());
        FxDraw.sphere(vc, m, c, r * 0.45, ClientUtil.argb(core, 0.95f), 8, 12, -Math.PI / 2, true);
        FxDraw.sphere(vc, m, c, r, ClientUtil.argb(color, 0.5f), 10, 16, -Math.PI / 2, true);
        FxDraw.sphere(vc, m, c, r * 1.6, ClientUtil.argb(color, 0.15f), 10, 16, -Math.PI / 2, true);
    }

    private static void trail(VertexConsumer vertices, Matrix4f matrix,
                              Vec3d velocity, double length, double radius, double phase, int color) {
        Vec3d backwards = velocity.normalize().negate();
        Vec3d side = FxDraw.perp(backwards);
        Vec3d up = backwards.crossProduct(side);
        for (int ribbon = 0; ribbon < 2; ribbon++) {
            Vec3d previous = Vec3d.ZERO;
            for (int segment = 1; segment <= 8; segment++) {
                double f = segment / 8.0;
                double angle = phase + ribbon * Math.PI + f * 4.5;
                double stretch = radius * Math.sin(Math.PI * f) * (1 - f * 0.35);
                Vec3d point = backwards.multiply(length * f)
                    .add(side.multiply(stretch * Math.cos(angle)))
                    .add(up.multiply(stretch * Math.sin(angle)));
                Vec3d span = point.subtract(previous);
                float alpha = (float) (0.7 * (1 - f));
                FxDraw.beam(vertices, matrix, previous, span, span.length(),
                    radius * (0.16 - 0.1 * f), radius * (0.14 - 0.1 * f),
                    ClientUtil.argb(color, Math.min(1f, alpha + 0.1f)), ClientUtil.argb(color, alpha));
                previous = point;
            }
        }
    }

    private static void slash(VertexConsumerProvider vcp, Matrix4f m, Vec3d vel, float s, int color, float t) {
        int white = ClientUtil.mix(color, 0xFFFFFF, 0.7f);
        var vc = vcp.getBuffer(RenderLayer.getLightning());
        double roll = Math.PI / 2 + 0.3 + Math.sin(t * 0.42) * 0.18;
        double sweep = Math.min(1, 0.6 + t * 0.16);
        FxDraw.slash(vc, m, Vec3d.ZERO, vel, s, s * 0.3, roll, sweep,
            ClientUtil.argb(white, 0.95f), ClientUtil.argb(color, 0.25f));
        Vec3d backwards = vel.normalize().negate();
        for (int i = 1; i <= 3; i++) {
            FxDraw.slash(vc, m, backwards.multiply(i * s * 0.44), vel, s * (1 - i * 0.1), s * 0.25,
                roll - i * 0.1, sweep, ClientUtil.argb(color, 0.65f / i), ClientUtil.argb(color, 0f));
        }
    }

    @Override
    public Identifier getTexture(TechniqueProjectileEntity entity) {
        return TEX;
    }
}
