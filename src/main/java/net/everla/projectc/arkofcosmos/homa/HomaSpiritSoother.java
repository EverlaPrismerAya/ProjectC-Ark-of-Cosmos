package net.everla.projectc.arkofcosmos.homa;

import net.everla.projectc.arkofcosmos.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

public final class HomaSpiritSoother {

    public static boolean cast(Player player) {
        if (!(player.level() instanceof ServerLevel level) || !player.isAlive() || player.isSpectator()
                || !player.getMainHandItem().is(HomaContent.HOMA_STAFF.get())
                || HomaAttacks.cooldown(player, HomaRules.BURST) > 0 || HomaAttacks.energy(player) < 60) return false;
        // Reserve the cooldown before invoking damage hooks, which may re-enter item logic.
        player.getPersistentData().putInt(HomaRules.ENERGY, 0);
        player.getPersistentData().putInt(HomaRules.BURST, 300);
        player.displayClientMessage(Component.empty(), true);
        HomaCombat.updateAttributes(player);
        boolean low = player.getHealth() <= player.getMaxHealth() * .3;
        float damage = (float)Math.min(Float.MAX_VALUE, player.getAttributeValue(Attributes.ATTACK_DAMAGE) * (low ? 6.17 : 4.94));
        float heal = player.getMaxHealth() * (low ? .136f : .102f);
        var at = player.position();
        double reach = HomaRules.RANGE_SCALE, radius = 5 * reach;
        var bounds = new AABB(at.x - radius, at.y - 1.2 * reach, at.z - radius, at.x + radius, at.y + 3.1 * reach, at.z + radius);
        int hits = 0;
        for (var target : level.getEntitiesOfClass(LivingEntity.class, bounds, entity -> HomaCombat.canHit(player, entity))) {
            double dx = target.getX() - at.x, dz = target.getZ() - at.z;
            if (dx * dx + dz * dz <= radius * radius && target.hurt(level.damageSources().playerAttack(player), damage)) {
                hits++;
                HomaCombat.applyBlossom(player, target, 200);
            }
        }
        if (hits > 0) player.heal(heal * hits);
        level.playSound(null, player.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 1.2f, .7f);
        // One emitter packet; the client's particle engine owns the expanding ring and butterflies.
        level.sendParticles(HomaContent.SPIRIT_SOOTHER.get(), at.x, at.y + .1, at.z, 1, 0, 0, 0, 0);
        return true;
    }

    private HomaSpiritSoother() {}
}
