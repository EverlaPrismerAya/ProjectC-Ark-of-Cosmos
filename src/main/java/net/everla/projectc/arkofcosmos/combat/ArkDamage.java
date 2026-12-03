package net.everla.projectc.arkofcosmos.combat;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import cpw.mods.modlauncher.api.INameMappingService;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.stats.Stats;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.everla.projectc.arkofcosmos.ArkOfCosmos;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;

/** A synchronized health authority shared by every living target hit by the Ark. */
public final class ArkDamage {
    private static final ResourceLocation SEAGULL = ResourceLocation.fromNamespaceAndPath("alexsmobs", "seagull");
    private static final EntityDataAccessor<Float> HEALTH = SynchedEntityData.defineId(LivingEntity.class, EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Float> HOMA_CAPACITY=SynchedEntityData.defineId(LivingEntity.class,EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Float> HOMA_MAX_CAPACITY=SynchedEntityData.defineId(LivingEntity.class,EntityDataSerializers.FLOAT);
    public static final EntityDataAccessor<Integer> HOMA_TIME=SynchedEntityData.defineId(LivingEntity.class,EntityDataSerializers.INT);
    public static final EntityDataAccessor<Integer> HOMA_COOLDOWN=SynchedEntityData.defineId(LivingEntity.class,EntityDataSerializers.INT);
    public static final EntityDataAccessor<Integer> HOMA_HIT=SynchedEntityData.defineId(LivingEntity.class,EntityDataSerializers.INT);
    static final EntityDataAccessor<Float> SIRIUS_CAPACITY=SynchedEntityData.defineId(LivingEntity.class,EntityDataSerializers.FLOAT);
    static final EntityDataAccessor<Integer> SIRIUS_TIME=SynchedEntityData.defineId(LivingEntity.class,EntityDataSerializers.INT);
    static final EntityDataAccessor<Integer> SIRIUS_COOLDOWN=SynchedEntityData.defineId(LivingEntity.class,EntityDataSerializers.INT);
    static final EntityDataAccessor<Integer> SIRIUS_HIT=SynchedEntityData.defineId(LivingEntity.class,EntityDataSerializers.INT);
    static final EntityDataAccessor<Float> SIRIUS_MAX_CAPACITY=SynchedEntityData.defineId(LivingEntity.class,EntityDataSerializers.FLOAT);
    private static final MethodHandle DIE = method(LivingEntity.class, "m_6667_", DamageSource.class, true);
    private static final MethodHandle PLAYER_DIE = method(ServerPlayer.class, "m_6667_", DamageSource.class, true);
    private static final MethodHandle REMOVE = method(Entity.class, "m_142687_", Entity.RemovalReason.class, true);
    private static final MethodHandle BASE_LOOT = method(LivingEntity.class, "m_6668_", DamageSource.class, true);
    private static final MethodHandle NORMAL_LOOT = method(LivingEntity.class, "m_6668_", DamageSource.class, false);
    private static final ThreadLocal<LivingEntity> FINISHING = new ThreadLocal<>();
    private record Context(LivingEntity target, Context previous) {
        boolean contains(LivingEntity entity) {
            for (Context context = this; context != null; context = context.previous)
                if (context.target == entity) return true;
            return false;
        }
    }
    private static final ThreadLocal<Context> HITS = new ThreadLocal<>();
    private static final ThreadLocal<Context> DEATH_EVENTS = new ThreadLocal<>();
    private static final ThreadLocal<LivingEvent> COMPATIBILITY_EVENT = new ThreadLocal<>();
    private static final java.util.Map<LivingEntity,Long> NEXT_INTERVAL_HIT = new java.util.WeakHashMap<>();
    private static final TagKey<EntityType<?>> IGNORE_DEATH_REMOVE = TagKey.create(Registries.ENTITY_TYPE,
            new ResourceLocation(ArkOfCosmos.MOD_ID, "ignore_death_remove"));
    private static final TagKey<EntityType<?>> IGNORE_SPECIAL_DAMAGE = TagKey.create(Registries.ENTITY_TYPE,
            new ResourceLocation(ArkOfCosmos.MOD_ID, "ignore_special_damage"));

    private ArkDamage() {}
    public static void bootstrap() {}

    public static boolean protectedPlayer(Object entity) {
        // LivingEntity initializes health before ServerPlayer initializes its game mode.
        if (entity instanceof Player player && player.getAbilities() == null) return false;
        if (entity instanceof ServerPlayer player && player.gameMode == null) return false;
        return entity instanceof Player player && (player.isCreative() || player.isSpectator());
    }

    public static void define(LivingEntity entity) { entity.getEntityData().define(HEALTH, -1f); SiriusShield.define(entity); net.everla.projectc.arkofcosmos.homa.HomaShield.define(entity); }
    public static boolean isHealthData(EntityDataAccessor<?> key){return key.equals(HEALTH)||key.equals(LivingEntity.DATA_HEALTH_ID);}
    public static boolean authoritative(LivingEntity target){
        return target.getEntityData().hasItem(HEALTH)&&target.getEntityData().get(HEALTH)>=0
                &&!protectedPlayer(target)&&!ordinaryTarget(target);
    }
    public static boolean activeHealthData(LivingEntity target,EntityDataAccessor<?> key){
        return key.equals(authoritative(target)?HEALTH:LivingEntity.DATA_HEALTH_ID);
    }
    public static void syncHealingLock(LivingEntity target){
        if(target.getEntityData().hasItem(HEALTH)&&target.getEntityData().get(HEALTH)>=0)BossHealingLock.synced(target,HEALTH);
    }

    public static void restore(LivingEntity entity, float health) {
        if (entity.getEntityData().hasItem(HEALTH) && !protectedPlayer(entity) && !ordinaryTarget(entity) && Float.isFinite(health) && health >= 0)
            entity.getEntityData().set(HEALTH, Math.min(health, entity.getMaxHealth()));
    }

    // Object signatures keep the launch plugin independent of game class loading.
    public static float health(Object object) {
        if (net.everla.projectc.arkofcosmos.antiMobBattle.OrphanObliterator.terminated(object)) return 0;
        // Constructor callbacks may arrive before LivingEntity defines our health data.
        if (!(object instanceof LivingEntity entity) || !entity.getEntityData().hasItem(HEALTH)) return -1;
        if(object instanceof net.everla.projectc.arkofcosmos.entity.FourthCalamityEntity boss&&boss.protectingDefeat()&&!boss.level().isClientSide)return 1;
        float locked=BossHealingLock.health(object);if(locked>=0)return locked;
        if(object instanceof ProtectedBoss boss&&!entity.level().isClientSide)
            return boss.combatVitality();
        Float value = entity.getEntityData().get(HEALTH);
        return value == null || value < 0 || protectedPlayer(entity) || ordinaryTarget(entity) ? -1 : value;
    }

    public static int alive(Object object) {
        float value = health(object);
        // Dragons deliberately keep their zero-health, harvestable model alive.
        // Let their override run, while getHealth/isDeadOrDying still drive tickDeath.
        if (value == 0 && object instanceof LivingEntity target && harvestableDragon(target)
                && !net.everla.projectc.arkofcosmos.antiMobBattle.OrphanObliterator.terminated(object)) return -1;
        return value < 0 ? -1 : value > 0 && !((Entity)object).isRemoved() ? 1 : 0;
    }

    public static int dead(Object object) {
        float value = health(object);
        return value < 0 ? -1 : value <= 0 ? 1 : 0;
    }

    public static boolean setHealth(Object object, float value) {
        if (net.everla.projectc.arkofcosmos.antiMobBattle.OrphanObliterator.terminated(object)) return true;
        if (!(object instanceof LivingEntity entity) || !entity.getEntityData().hasItem(HEALTH)) return false;
        if(object instanceof net.everla.projectc.arkofcosmos.entity.FourthCalamityEntity boss)return boss.protectDeathHealthWrite(value);
        if(BossHealingLock.blockWrite(object,value))return true;
        if(object instanceof ProtectedBoss boss)
            return boss.redirectHealthWrite(value)||boss.blocksHealthWrite(value);
        // A temporary healing ceiling must not activate a second health store on a native target.
        if (!authoritative(entity)) return false;
        // Death remains final after die() returns: tick-based revival also uses this setter.
        if (finishing(object) || health(object) == 0) return true;
        if (Float.isFinite(value)) {
            entity.getEntityData().set(HEALTH, Math.max(0, Math.min(value, entity.getMaxHealth())));
        }
        return true;
    }

    public static boolean finishing(Object object) { return FINISHING.get() == object; }

    /** Only the exact synthetic event skips our manual bookkeeping; nested native hits do not. */
    public static boolean compatibilityEvent(LivingEvent event) { return COMPATIBILITY_EVENT.get() == event; }

    public static boolean notifyingDeath(LivingEntity target) {
        Context context = DEATH_EVENTS.get();
        return context != null && context.contains(target);
    }

    /** Notify ordinary kill listeners even though they cannot cancel an Ark execution. */
    public static void notifyForcedDeath(LivingEntity target, DamageSource source) {
        // Administrator erasure retains its previous event-free, non-player-kill semantics.
        if (net.everla.projectc.arkofcosmos.antiMobBattle.OrphanObliterator.terminated(target)
                || ((net.everla.projectc.arkofcosmos.antiMobBattle.mixin.LivingDeathAccess)target).antiMobBattle$dead()) return;
        Context previous = DEATH_EVENTS.get();
        DEATH_EVENTS.set(new Context(target, previous));
        try { MinecraftForge.EVENT_BUS.post(new LivingDeathEvent(target, source)); }
        finally {
            if (previous == null) DEATH_EVENTS.remove();
            else DEATH_EVENTS.set(previous);
        }
    }

    /** Administrator erasure uses the existing death context without damage/tag/creative gates. */
    public static void finishObliteration(LivingEntity target) {
        if (!net.everla.projectc.arkofcosmos.antiMobBattle.OrphanObliterator.terminated(target))
            throw new IllegalStateException("Target must be terminated before forced death");
        if (target.getEntityData().hasItem(HEALTH)) target.getEntityData().set(HEALTH, 0f);
        if (((net.everla.projectc.arkofcosmos.antiMobBattle.mixin.LivingDeathAccess)target).antiMobBattle$dead()) return;
        LivingEntity previous = FINISHING.get();
        FINISHING.set(target);
        try {
            (target instanceof ServerPlayer ? PLAYER_DIE : DIE).invoke(target, target.damageSources().genericKill());
        } catch (Throwable failure) {
            throw new IllegalStateException("Could not finish obliteration", failure);
        } finally {
            if (previous == null) FINISHING.remove();
            else FINISHING.set(previous);
        }
    }

    /** Immediate removal cannot wait for a subclass's delayed death-loot dispatcher. */
    public static void deathLoot(LivingEntity target, DamageSource source) {
        try {
            (finishing(target) ? BASE_LOOT : NORMAL_LOOT).invoke(target, source);
        } catch (Throwable failure) {
            throw new IllegalStateException("Could not drop death loot", failure);
        }
    }

    private static boolean ordinaryTarget(LivingEntity target) {
        // Our boss owns staged health/recovery; keep its native callbacks instead of a second health authority.
        return target instanceof net.everla.projectc.arkofcosmos.entity.MahouInfernumSummonEntity || target instanceof ProtectedBoss || target instanceof ApollyonCompatTarget apollyon && apollyon.arkofcosmos$isNetherApollyon()
                || target instanceof net.everla.projectc.arkofcosmos.entity.MahouTsukaiEntity
                || target instanceof net.everla.projectc.arkofcosmos.entity.FourthCalamityEntity
                || target instanceof net.everla.projectc.arkofcosmos.entity.WitchCurseEntity
                || target instanceof net.everla.projectc.arkofcosmos.entity.BrimstoneWitchEntity
                || target instanceof net.everla.projectc.arkofcosmos.entity.CalamitasMinionEntity
                || target instanceof net.everla.projectc.arkofcosmos.entity.CalamitasBrotherEntity
                || target instanceof net.everla.projectc.arkofcosmos.entity.SupremeCalamitasEntity
                || target instanceof net.everla.projectc.arkofcosmos.entity.CalamitasSepulcherEntity
                || !seagull(target) && target.getType().is(IGNORE_SPECIAL_DAMAGE);
    }

    public static boolean netherApollyon(LivingEntity target) {
        return target instanceof ApollyonCompatTarget apollyon && apollyon.arkofcosmos$isNetherApollyon();
    }


    private static boolean seagull(LivingEntity target) {
        return SEAGULL.equals(net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getKey(target.getType()));
    }

    private static boolean harvestableDragon(LivingEntity target) {
        ResourceLocation id = net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getKey(target.getType());
        return id != null && id.getNamespace().equals("iceandfire")
                && (id.getPath().equals("fire_dragon") || id.getPath().equals("ice_dragon") || id.getPath().equals("lightning_dragon"));
    }

    private static float compatibilityDamage(LivingEvent event, float before) {
        LivingEvent previous = COMPATIBILITY_EVENT.get();
        COMPATIBILITY_EVENT.set(event);
        try {
            boolean cancelled = MinecraftForge.EVENT_BUS.post(event);
            float amount = event instanceof LivingHurtEvent hurt ? hurt.getAmount() : ((LivingDamageEvent)event).getAmount();
            return !cancelled && Float.isFinite(amount) && amount > 0 ? amount : before;
        } finally {
            if (previous == null) COMPATIBILITY_EVENT.remove();
            else COMPATIBILITY_EVENT.set(previous);
        }
    }


    private static float reducedDamage(LivingEntity target, float amount, boolean floor) {
        float reduced = CombatRules.getDamageAfterAbsorb(amount, target.getArmorValue(),
                (float)target.getAttributeValue(Attributes.ARMOR_TOUGHNESS));
        var resistance = target.getEffect(MobEffects.DAMAGE_RESISTANCE);
        if (resistance != null) reduced *= Math.max(0, 1 - (resistance.getAmplifier() + 1) * .2f);
        return floor ? Math.max(amount * .35f, reduced) : reduced;
    }

    /** Vanilla totem semantics, without calling the extensible mod revival dispatcher. */
    private static boolean useTotem(LivingEntity target, DamageSource source) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        for (InteractionHand hand : InteractionHand.values()) {
            var stack = target.getItemInHand(hand);
            if (!stack.is(Items.TOTEM_OF_UNDYING)
                    || !net.minecraftforge.common.ForgeHooks.onLivingUseTotem(target, source, stack, hand)) continue;
            var used = stack.copy();
            stack.shrink(1);
            if (target instanceof ServerPlayer player) {
                player.awardStat(Stats.ITEM_USED.get(Items.TOTEM_OF_UNDYING), 1);
                CriteriaTriggers.USED_TOTEM.trigger(player, used);
            }
            // Write directly because zero health is terminal for ordinary setters.
            target.getEntityData().set(HEALTH, 1f);
            target.removeAllEffects();
            target.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 900, 1));
            target.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 100, 1));
            target.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 800, 0));
            target.level().broadcastEntityEvent(target, (byte)35);
            return true;
        }
        return false;
    }

    public static boolean hurt(LivingEntity target, DamageSource source, float amount) {
        return hurt(target,source,amount,false);
    }

    /** A shared per-target minimum interval, independent of damage amount and attacker. */
    public static boolean hurtAtInterval(LivingEntity target,int ticks,java.util.function.BooleanSupplier hit){
        if(target.level().isClientSide)return false;
        long now=target.level().getGameTime();
        Long previous=NEXT_INTERVAL_HIT.get(target);
        if(previous!=null&&now<previous)return false;
        NEXT_INTERVAL_HIT.put(target,now+ticks);
        boolean success=false;
        try {success=hit.getAsBoolean();return success;}
        finally {
            if(!success){
                if(previous==null)NEXT_INTERVAL_HIT.remove(target);
                else NEXT_INTERVAL_HIT.put(target,previous);
            }
        }
    }

    /** Retain vanilla's hurt window while the actual hit bypasses foreign hurt/health cooldowns. */
    public static boolean hurtWithVanillaCooldown(LivingEntity target,DamageSource source,float amount){
        if(!validHit(target,amount))return false;
        boolean cooling=target.invulnerableTime>target.invulnerableDuration/2;
        if(cooling&&amount<=target.lastHurt)return false;
        float applied=cooling?amount-target.lastHurt:amount;
        if(!hurt(target,source,applied))return false;
        target.lastHurt=amount;
        if(!cooling)target.invulnerableTime=target.invulnerableDuration;
        return true;
    }

    /** Old One uses the same authority and tag fallbacks, without armor/resistance reduction. */
    public static boolean hurtUnmitigated(LivingEntity target, DamageSource source, float amount) {
        return hurt(target,source,amount,true);
    }

    private static boolean hurt(LivingEntity target, DamageSource source, float amount, boolean unmitigated) {
        if (BossDamage.owns(source)) return BossDamage.hurt(target, source, amount);
        boolean hurt = hurtTarget(target, source, amount, unmitigated);
        if (hurt && !target.isAlive() && source.getEntity() instanceof ServerPlayer player
                && ResourceLocation.fromNamespaceAndPath("alexsmobs", "fly").equals(
                        net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getKey(target.getType()))) {
            var advancement = player.server.getAdvancements().getAdvancement(
                    ResourceLocation.fromNamespaceAndPath(ArkOfCosmos.MOD_ID, "adventure/fly_swatter"));
            if (advancement != null) player.getAdvancements().award(advancement, "kill_fly");
        }
        return hurt;
    }

    static boolean validHit(LivingEntity target, float amount) {
        return !target.level().isClientSide && !protectedPlayer(target) && !target.isRemoved()
                && Float.isFinite(amount) && amount > 0 && target.isAlive()
                && health(target) != 0 && !notifyingDeath(target);
    }

    static boolean nativeTarget(LivingEntity target) { return ordinaryTarget(target); }

    private static boolean hurtTarget(LivingEntity target, DamageSource source, float amount, boolean unmitigated) {
        if (!validHit(target, amount)) return false;
        if (ordinaryTarget(target)) return WeaponDamage.handling(target,source)
                ? target.hurt(source,amount) : WeaponDamage.hurt(target, source, amount);
        Context previous = HITS.get();
        if (previous != null && previous.contains(target)) return false;
        HITS.set(new Context(target, previous));
        try {
            amount = net.everla.projectc.arkofcosmos.enchant.CurseCombat.modify(target,source,amount);
            amount = net.everla.projectc.arkofcosmos.calamity.CalamitasHexEffect.outgoing(source, amount);
            if (!Float.isFinite(amount) || amount <= 0) return false;
            amount = compatibilityDamage(new LivingHurtEvent(target, source, amount), amount);
            if (!unmitigated) amount = reducedDamage(target, amount, true);
            amount = compatibilityDamage(new LivingDamageEvent(target, source, amount), amount);
            return applyDamage(target, source, amount, false);
        } finally {
            if (previous == null) HITS.remove();
            else HITS.set(previous);
        }
    }

    /** Shared health bookkeeping only; callers supply already-mitigated damage and death policy. */
    static boolean applyDamage(LivingEntity target, DamageSource source, float amount, boolean bossDamage) {
        if (net.everla.projectc.arkofcosmos.homa.HomaAttacks.invulnerable(target,source)) return false;
        if (!Float.isFinite(amount) || amount <= 0) return false;
        float before = target.getHealth();
        if (!Float.isFinite(before) || before <= 0) return false;
        if (target instanceof net.minecraft.world.entity.boss.wither.WitherBoss && CalamityVariants.variant(target)) amount *= .75f;
        boolean seagull = seagull(target);
        if (seagull) amount = Float.MAX_VALUE;
        if(target instanceof Player player)amount=net.everla.projectc.arkofcosmos.enchant.CurseCombat.incoming(player,amount);
        amount=net.everla.projectc.arkofcosmos.item.ProcedureSwordItem.guardDamage(target,source,amount);
        amount=SiriusShield.absorb(target,amount);
        amount=net.everla.projectc.arkofcosmos.homa.HomaShield.absorb(target,amount);
        if(amount<=0)return true;
        float after = Math.max(0, before - amount);
        target.getEntityData().set(HEALTH, after);
        if (target instanceof Player player && after < before)
            net.everla.projectc.arkofcosmos.revengeance.AdrenalineSystemHandler.handleAdrenalineLossOnHurt(player, before - after);
        net.everla.projectc.arkofcosmos.revengeance.RageSystemHandler.recordDamage(target,source,before-after);
        target.getCombatTracker().recordDamage(source, Math.min(before, amount));
        net.everla.projectc.arkofcosmos.enchant.CurseCombat.hit(target,source,Math.min(before,amount));
        if (source.getEntity() instanceof LivingEntity attacker) target.setLastHurtByMob(attacker);
        if (source.getEntity() instanceof Player attacker) {
            target.setLastHurtByPlayer(attacker);
            target.lastHurtByPlayerTime = 100;
        }
        target.hurtTime = target.hurtDuration = 10;
        target.level().broadcastDamageEvent(target, source);
        if (after == 0) {
            if (!seagull && useTotem(target, source)) return true;
            net.everla.projectc.arkofcosmos.enchant.WitchFlames.clear(target);
            // Vanilla plays this in hurt(), which the authoritative damage path bypasses.
            var sounds = (net.everla.projectc.arkofcosmos.mixin.entity.combat.LivingEntitySoundInvoker) target;
            var deathSound = sounds.arkofcosmos$getDeathSound();
            if (deathSound != null) target.playSound(deathSound, sounds.arkofcosmos$getSoundVolume(), target.getVoicePitch());
            // Let animated bosses dispatch their own death, delayed loot and eventual removal.

            if (bossDamage ? !(target instanceof Player) : target.getType().is(IGNORE_DEATH_REMOVE)) {
                target.die(source);
                return true;
            }
            LivingEntity previous = FINISHING.get();
            FINISHING.set(target);
            try {
                // Invoke the vanilla implementations, without dispatching to subclass death/removal guards.
                if (target instanceof ServerPlayer) PLAYER_DIE.invoke(target, source);
                else DIE.invoke(target, source);
                if (!(target instanceof Player)) {
                    target.getEntityData().set(HEALTH, 0f);
                    REMOVE.invoke(target, Entity.RemovalReason.KILLED);
                }
            } catch (Throwable failure) {
                throw new IllegalStateException("Could not finish Ark damage", failure);
            } finally {
                if (previous == null) FINISHING.remove();
                else FINISHING.set(previous);
            }
        }
        return true;
    }

    private static MethodHandle method(Class<?> owner, String srgName, Class<?> argument, boolean exact) {
        try {
            String name = ObfuscationReflectionHelper.remapName(INameMappingService.Domain.METHOD, srgName);
            var lookup = MethodHandles.privateLookupIn(owner, MethodHandles.lookup());
            var type = MethodType.methodType(void.class, argument);
            return exact ? lookup.findSpecial(owner, name, type, owner) : lookup.findVirtual(owner, name, type);
        } catch (ReflectiveOperationException failure) {
            throw new ExceptionInInitializerError(failure);
        }
    }
}
