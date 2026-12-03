package net.everla.projectc.arkofcosmos.homa;

import java.util.List;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.registries.ForgeRegistries;

/** Effect-owned modifiers are removed by vanilla on expiry, death and explicit removal. */
public final class HomaEffect extends MobEffect {
    public enum Kind { PASSIVE, ACTIVE, BLOSSOM }
    private final Kind kind;

    public HomaEffect(Kind kind) {
        super(kind == Kind.BLOSSOM ? MobEffectCategory.HARMFUL : MobEffectCategory.BENEFICIAL,
                switch (kind) { case PASSIVE -> 0xE9A249; case ACTIVE -> 0xF06A31; case BLOSSOM -> 0xD93855; });
        this.kind = kind;
        if (kind == Kind.PASSIVE) addAttributeModifier(Attributes.MAX_HEALTH,
                "53b4828c-6e78-4c6d-aac0-508aa8c8ac98", .4, AttributeModifier.Operation.MULTIPLY_BASE);
    }

    @Override public boolean isDurationEffectTick(int duration, int amplifier) { return kind == Kind.BLOSSOM; }
    @Override public void applyEffectTick(LivingEntity entity, int amplifier) { HomaCombat.tickBlossom(entity); }

    @Override public void addAttributeModifiers(LivingEntity entity, AttributeMap attributes, int amplifier) {
        super.addAttributeModifiers(entity, attributes, amplifier);
        if (!entity.level().isClientSide && entity instanceof Player player) HomaCombat.updateAttributes(player);
        if (!entity.level().isClientSide && kind != Kind.PASSIVE && entity.getEffect(this) != null) {
            net.minecraftforge.network.PacketDistributor.TRACKING_ENTITY.with(() -> entity).send(
                    new net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket(entity.getId(), entity.getEffect(this)));
        }
    }

    @Override public void removeAttributeModifiers(LivingEntity entity, AttributeMap attributes, int amplifier) {
        super.removeAttributeModifiers(entity, attributes, amplifier);
        if (!entity.level().isClientSide && kind != Kind.PASSIVE) {
            net.minecraftforge.network.PacketDistributor.TRACKING_ENTITY.with(() -> entity).send(
                    new net.minecraft.network.protocol.game.ClientboundRemoveMobEffectPacket(entity.getId(), this));
        }
        if (kind == Kind.BLOSSOM) {
            entity.getPersistentData().remove(HomaCombat.BLOSSOM);
        } else {
            var attack = entity.getAttribute(Attributes.ATTACK_DAMAGE);
            if (attack != null) attack.removeModifier(kind == Kind.PASSIVE ? HomaCombat.PASSIVE : HomaCombat.ACTIVE);
            if (kind == Kind.PASSIVE) {
                var crit = ForgeRegistries.ATTRIBUTES.getValue(ResourceLocation.fromNamespaceAndPath("attributeslib", "crit_damage"));
                if (crit != null && entity.getAttribute(crit) != null) entity.getAttribute(crit).removeModifier(HomaCombat.CRIT);
                if (entity.getHealth() > entity.getMaxHealth()) entity.setHealth(entity.getMaxHealth());
            }
        }
    }

    @Override public List<ItemStack> getCurativeItems() { return List.of(); }
}
