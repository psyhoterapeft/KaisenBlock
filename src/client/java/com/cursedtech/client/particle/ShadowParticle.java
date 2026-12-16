package com.cursedtech.client.particle;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleFactory;
import net.minecraft.client.particle.ParticleTextureSheet;
import net.minecraft.client.particle.SpriteBillboardParticle;
import net.minecraft.client.particle.SpriteProvider;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.SimpleParticleType;

/** Soft ink wisp that rises, swells and fades (Ten Shadows). */
public class ShadowParticle extends SpriteBillboardParticle {
    private final SpriteProvider sprites;
    private final float baseScale;
    private final float baseAlpha;

    protected ShadowParticle(ClientWorld world, double x, double y, double z, double vx, double vy, double vz, SpriteProvider sprites) {
        super(world, x, y, z);
        this.sprites = sprites;
        this.velocityX = vx + (random.nextDouble() - 0.5) * 0.01;
        this.velocityY = vy + 0.01 + random.nextDouble() * 0.015;
        this.velocityZ = vz + (random.nextDouble() - 0.5) * 0.01;
        this.velocityMultiplier = 0.9f;
        this.gravityStrength = -0.05f;
        this.collidesWithWorld = false;
        this.maxAge = 16 + random.nextInt(14);
        this.scale = 0.16f + random.nextFloat() * 0.16f;
        this.baseScale = this.scale;
        float g = 0.05f + random.nextFloat() * 0.05f;
        setColor(g * 1.3f, g * 0.8f, g * 2.0f);
        this.baseAlpha = 0.75f + random.nextFloat() * 0.2f;
        this.alpha = baseAlpha;
        this.angle = random.nextFloat() * 6.283f;
        this.prevAngle = this.angle;
        setSpriteForAge(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        if (dead) return;
        setSpriteForAge(sprites);
        float f = age / (float) maxAge;
        scale = baseScale * (1f + f * 1.3f);
        alpha = baseAlpha * (1f - f * f);
        prevAngle = angle;
        angle += 0.03f;
    }

    @Override
    public ParticleTextureSheet getType() {
        return ParticleTextureSheet.PARTICLE_SHEET_TRANSLUCENT;
    }

    public static final class Factory implements ParticleFactory<SimpleParticleType> {
        private final SpriteProvider sprites;

        public Factory(SpriteProvider sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientWorld world, double x, double y, double z, double vx, double vy, double vz) {
            return new ShadowParticle(world, x, y, z, vx, vy, vz, sprites);
        }
    }
}
