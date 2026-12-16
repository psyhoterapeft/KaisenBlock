package com.cursedtech.client.particle;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleFactory;
import net.minecraft.client.particle.ParticleTextureSheet;
import net.minecraft.client.particle.SpriteBillboardParticle;
import net.minecraft.client.particle.SpriteProvider;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.SimpleParticleType;

/** Small fullbright spark of cursed energy that falls and shrinks. */
public class SparkParticle extends SpriteBillboardParticle {
    private final SpriteProvider sprites;
    private final float baseScale;

    protected SparkParticle(ClientWorld world, double x, double y, double z, double vx, double vy, double vz, SpriteProvider sprites) {
        super(world, x, y, z);
        this.sprites = sprites;
        this.velocityX = vx * 1.5 + (random.nextDouble() - 0.5) * 0.1;
        this.velocityY = vy * 1.5 + random.nextDouble() * 0.08;
        this.velocityZ = vz * 1.5 + (random.nextDouble() - 0.5) * 0.1;
        this.velocityMultiplier = 0.88f;
        this.gravityStrength = 0.6f;
        this.maxAge = 8 + random.nextInt(8);
        this.scale = 0.07f + random.nextFloat() * 0.06f;
        this.baseScale = this.scale;
        float t = random.nextFloat();
        setColor(0.85f + 0.15f * t, 0.8f + 0.15f * t, 1f);
        setSpriteForAge(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        if (dead) return;
        setSpriteForAge(sprites);
        float f = age / (float) maxAge;
        scale = baseScale * (1f - f * 0.7f);
        alpha = 1f - f * f;
    }

    @Override
    public int getBrightness(float tint) {
        return 0xF000F0;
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
            return new SparkParticle(world, x, y, z, vx, vy, vz, sprites);
        }
    }
}
