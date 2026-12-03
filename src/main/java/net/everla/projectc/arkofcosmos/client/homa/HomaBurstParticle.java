package net.everla.projectc.arkofcosmos.client.homa;

import net.everla.projectc.arkofcosmos.HomaContent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.NoRenderParticle;
import net.minecraft.core.particles.ParticleTypes;

/** One synchronized emitter expands to the actual hit radius over twelve ticks. */
public final class HomaBurstParticle extends NoRenderParticle {
    public HomaBurstParticle(ClientLevel level, double x, double y, double z) {
        super(level, x, y, z, 0, 0, 0);
        lifetime = 12;
    }

    @Override public void tick() {
        if (age++ >= lifetime) { remove(); return; }
        double progress = age / (double)lifetime;
        double radius = 5 * net.everla.projectc.arkofcosmos.homa.HomaRules.RANGE_SCALE * (1 - Math.pow(1 - progress, 2));
        for (int i = 0; i < 16; i++) {
            double angle = Math.PI * 2 * (i / 16d + age / 96d);
            double dx = Math.cos(angle), dz = Math.sin(angle);
            level.addParticle(ParticleTypes.FLAME, x + dx * radius, y + .12 * Math.sin(angle * 3), z + dz * radius,
                    dx * .025, .015, dz * .025);
            if (i % 4 == 0) {
                level.addParticle(age % 2 == 0 ? HomaContent.GOLD_BUTTERFLY.get() : HomaContent.FIRE_BUTTERFLY.get(),
                        x + dx * radius * .7, y + .3 + progress * 1.3, z + dz * radius * .7,
                        dx * .035, .025, dz * .035);
            }
        }
    }
}
