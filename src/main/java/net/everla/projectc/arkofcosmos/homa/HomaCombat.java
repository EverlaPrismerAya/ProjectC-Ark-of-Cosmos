package net.everla.projectc.arkofcosmos.homa;

import java.util.UUID;
import net.everla.projectc.arkofcosmos.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.*;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

@Mod.EventBusSubscriber(modid = ArkOfCosmos.MOD_ID)
public final class HomaCombat {
    static final UUID PASSIVE = UUID.fromString("adf66a02-4885-445a-bb8e-b4ef94928212");
    static final UUID ACTIVE = UUID.fromString("e7662715-fc4c-4ab8-8e59-1bb144ec956c");
    static final UUID CRIT = UUID.fromString("7b7c12ad-dddc-440c-a28c-325b64ae6a32");
    static final String BLOSSOM = "arkofcosmos:blood_blossom";

    public static void activate(Player player, ItemStack stack) {
        if (player.level().isClientSide || !player.isAlive() || HomaAttacks.cooldown(player, HomaRules.SKILL) > 0) return;
        // The source spends 30% of current health without killing the user.
        if (!player.isCreative()) player.setHealth(Math.max(1, player.getHealth() * .7f));
        player.addEffect(new MobEffectInstance(HomaContent.HOMA_ACTIVE.get(), 180, 0, false, false, true));
        updateAttributes(player);
        player.getPersistentData().putInt(HomaRules.SKILL, 320);
        player.level().playSound(null, player.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 1, 1);
    }

    static void modifier(AttributeInstance attribute, UUID id, String name, double amount) {
        if (attribute == null) return;
        var previous = attribute.getModifier(id);
        if (previous != null && previous.getAmount() == amount) return;
        attribute.removeModifier(id);
        if (amount != 0 && Double.isFinite(amount)) {
            attribute.addTransientModifier(new AttributeModifier(id, name, amount, AttributeModifier.Operation.ADDITION));
        }
    }

    static void updateAttributes(Player player) {
        boolean passive = player.hasEffect(HomaContent.HOMA_PASSIVE.get());
        double maxHealth = player.getMaxHealth();
        modifier(player.getAttribute(Attributes.ATTACK_DAMAGE), PASSIVE, "Homa Passive",
                passive ? maxHealth * (player.getHealth() <= maxHealth * .5 ? .34 : .16) : 0);
        modifier(player.getAttribute(Attributes.ATTACK_DAMAGE), ACTIVE, "Homa Active",
                player.hasEffect(HomaContent.HOMA_ACTIVE.get()) ? maxHealth * .626 : 0);
        Attribute crit = ForgeRegistries.ATTRIBUTES.getValue(ResourceLocation.fromNamespaceAndPath("attributeslib", "crit_damage"));
        if (crit != null) modifier(player.getAttribute(crit), CRIT, "Homa Crit Damage", passive ? .662 : 0);
    }

    public static boolean canHit(Player player, LivingEntity target) {
        return target != player && target.isAlive() && !target.isInvulnerable() && !player.isAlliedTo(target)
                && (!(target instanceof Player other) || player.canHarmPlayer(other));
    }

    public static void applyBlossom(Player player, LivingEntity target, int duration) {
        if (target.level().isClientSide || !canHit(player, target)) return;
        CompoundTag data = target.getPersistentData().getCompound(BLOSSOM);
        if (!target.hasEffect(HomaContent.BLOOD_BLOSSOM.get())) data.putLong("NextDamage", target.level().getGameTime() + 80);
        data.putUUID("Owner", player.getUUID());
        data.putDouble("Attack", player.getAttributeValue(Attributes.ATTACK_DAMAGE));
        data.putDouble("Health", player.getMaxHealth());
        target.addEffect(new MobEffectInstance(HomaContent.BLOOD_BLOSSOM.get(), duration, 0, false, false, true), player);
        // Vanilla re-applies modifiers when refreshing a duration; its removal callback clears the old snapshot.
        if (target.hasEffect(HomaContent.BLOOD_BLOSSOM.get())) target.getPersistentData().put(BLOSSOM, data);
    }

    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.LOWEST)
    public static void hit(LivingDamageEvent event) {
        if (!event.getEntity().level().isClientSide && event.getAmount() > 0
                && event.getSource().is(net.minecraft.world.damagesource.DamageTypes.PLAYER_ATTACK)
                && event.getSource().getDirectEntity() instanceof Player player
                && player.hasEffect(HomaContent.HOMA_ACTIVE.get())) {
            applyBlossom(player, event.getEntity(), 165);
        }
    }

    @SubscribeEvent public static void playerTick(net.minecraftforge.event.TickEvent.PlayerTickEvent event) {
        Player player = event.player;
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END || player.level().isClientSide) return;
        boolean holding = player.isAlive() && !player.isSpectator() && player.getMainHandItem().is(HomaContent.HOMA_STAFF.get());
        if (holding && !player.hasEffect(HomaContent.HOMA_PASSIVE.get())) {
            player.addEffect(new MobEffectInstance(HomaContent.HOMA_PASSIVE.get(), -1, 0, false, false, true));
        } else if (!holding && player.hasEffect(HomaContent.HOMA_PASSIVE.get())) {
            player.removeEffect(HomaContent.HOMA_PASSIVE.get());
        }
        updateAttributes(player);
    }

    @SubscribeEvent public static void tracking(net.minecraftforge.event.entity.player.PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player
                && event.getTarget() instanceof LivingEntity target) {
            // Vanilla does not send a mob's effects to ordinary observers. Reuse its effect packets, including late arrivals.
            for (var type : java.util.List.of(HomaContent.HOMA_ACTIVE.get(), HomaContent.BLOOD_BLOSSOM.get())) {
                var effect = target.getEffect(type);
                if (effect != null) player.connection.send(new net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket(target.getId(), effect));
            }
        }
    }

    static void tickBlossom(LivingEntity entity) {
        if (!(entity.level() instanceof ServerLevel level)) return;
        CompoundTag persistent = entity.getPersistentData();
        CompoundTag data = persistent.getCompound(BLOSSOM);
        if (!data.hasUUID("Owner")) return;
        long now = level.getGameTime();
        if (now < data.getLong("NextDamage")) return;
        data.putLong("NextDamage", now + 80);
        persistent.put(BLOSSOM, data);
        double damage = data.getDouble("Attack") * 1.15 + data.getDouble("Health");
        if (!Double.isFinite(damage) || damage <= 0) return;
        var owner = level.getEntity(data.getUUID("Owner"));
        if (owner instanceof Player player && !canHit(player, entity)) return;
        var source = owner instanceof Player player ? entity.damageSources().mobAttack(player) : entity.damageSources().generic();
        int invulnerability = entity.invulnerableTime;
        try {
            entity.invulnerableTime = 0;
            entity.hurt(source, (float)Math.min(damage, Float.MAX_VALUE));
        } finally {
            entity.invulnerableTime = invulnerability;
        }
    }
    private HomaCombat() {}
}
