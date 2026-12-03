package net.everla.projectc.arkofcosmos.client.homa;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.*;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;

/** Smooth flutter, rather than a random walk; lifetime and world cleanup belong to the particle engine. */
public final class HomaButterflyParticle extends TextureSheetParticle {
    private final SpriteSet sprites;
    private final double driftX, driftZ, phase;
    private final float size;

    private HomaButterflyParticle(ClientLevel level, double x, double y, double z,
            double vx, double vy, double vz, SpriteSet sprites, boolean gold) {
        super(level, x, y, z);
        this.sprites = sprites;
        this.driftX = vx;
        this.driftZ = vz;
        this.phase = random.nextDouble() * Math.PI * 2;
        this.yd = vy + .012;
        this.size = gold ? .12f : .16f;
        this.lifetime = 28 + random.nextInt(17);
        this.hasPhysics = false;
        this.setSize(.02f, .02f);
        this.setSprite(sprites.get(0, 7));
        this.alpha = 0;
    }

    @Override public void tick() {
        xo = x; yo = y; zo = z; oRoll = roll;
        if (age++ >= lifetime) { remove(); return; }
        double flutter = phase + age * .24;
        move(driftX + Math.cos(flutter) * .022, yd + Math.sin(flutter * .7) * .009,
                driftZ + Math.sin(flutter) * .022);
        roll = (float)(Math.sin(flutter) * .35);
        float life = age / (float)lifetime;
        alpha = Math.min(1, age / 5f) * Mth.clamp((1 - life) * 4, 0, 1);
        quadSize = size * (.8f + .2f * Mth.sin(life * Mth.PI));
        setSprite(sprites.get(age % 8, 7));
    }

    @Override public int getLightColor(float partialTick) { return 15728880; }
    @Override public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT; }

    @Override public void render(com.mojang.blaze3d.vertex.VertexConsumer buffer, net.minecraft.client.Camera camera, float partialTick) {
        var eye = camera.getPosition();
        double dx = Mth.lerp(partialTick, xo, x) - eye.x;
        double dy = Mth.lerp(partialTick, yo, y) - eye.y;
        double dz = Mth.lerp(partialTick, zo, z) - eye.z;
        float opacity = alpha;
        alpha *= (float)net.everla.projectc.arkofcosmos.client.render.ArkFxDraw.nearOpacity(Math.sqrt(dx * dx + dy * dy + dz * dz));
        super.render(buffer, camera, partialTick);
        alpha = opacity;
    }

    public record Provider(SpriteSet sprites, boolean gold) implements ParticleProvider<SimpleParticleType> {
        @Override public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z,
                double vx, double vy, double vz) {
            return new HomaButterflyParticle(level, x, y, z, vx, vy, vz, sprites, gold);
        }
    }
}
