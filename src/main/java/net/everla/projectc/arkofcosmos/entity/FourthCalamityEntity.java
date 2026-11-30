package net.everla.projectc.arkofcosmos.entity;

import net.everla.projectc.arkofcosmos.combat.FourthCalamityAI;
import net.everla.projectc.arkofcosmos.combat.FourthCalamityActions;
import net.everla.projectc.arkofcosmos.network.ArkNetwork;
import net.everla.projectc.arkofcosmos.ArkOfCosmos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.util.Mth;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraftforge.network.NetworkHooks;

/** Ordinary vanilla vitality; the 44 bars are a presentation of one health pool. */
public final class FourthCalamityEntity extends Monster {
    private static final EntityDataAccessor<Boolean> GLIDING=SynchedEntityData.defineId(FourthCalamityEntity.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> MACE_WINDUP=SynchedEntityData.defineId(FourthCalamityEntity.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DEFEAT_TICKS=SynchedEntityData.defineId(FourthCalamityEntity.class,EntityDataSerializers.INT);
    public static final int DEFEAT_DURATION=100;
    private final ServerBossEvent bar=new ServerBossEvent(Component.translatable("boss.arkofcosmos.the_player"),BossEvent.BossBarColor.RED,BossEvent.BossBarOverlay.PROGRESS);
    public final FourthCalamityAI combat=new FourthCalamityAI(this);
    public final FourthCalamityActions actions=new FourthCalamityActions(this);
    private int lastBars=-1,lastPhase=-1;
    private Defense defense;
    private long nonPlayerInvulnerableUntil;
    private DamageSource defeatSource;
    private java.util.UUID defeatPlayer;
    private boolean annihilationEmberDropped;
    private boolean finishingDefeat;
    private int healthWriteDepth;
    public static final int MIN_COMBAT_TICKS=net.everla.projectc.arkofcosmos.combat.BossDamageBudget.MIN_COMBAT_TICKS;
    private final net.everla.projectc.arkofcosmos.combat.BossDamageBudget damageBudget=new net.everla.projectc.arkofcosmos.combat.BossDamageBudget();

    public void attackDialogue() {
        if(level().isClientSide||defeated())return;
        if(combat.selfDefending())say("dialogue.arkofcosmos.fourth.kill_aura");
        else if(random.nextFloat()<.05f)say(random.nextBoolean()
                ?"dialogue.arkofcosmos.fourth.yeeeart":"dialogue.arkofcosmos.fourth.washooooi");
    }

    private void say(String key) {
        if(!(level() instanceof ServerLevel server))return;
        Component message=Component.empty().append(Component.translatable("dialogue.arkofcosmos.fourth.name")).append(" ").append(Component.translatable(key));
        for(ServerPlayer player:server.players())if(distanceToSqr(player)<=128*128)player.sendSystemMessage(message);
    }

    /** One native hurt transaction, including event handlers which write health directly. */
    private final class Defense {
        final float armor=getArmorValue(),toughness=(float)getAttributeValue(Attributes.ARMOR_TOUGHNESS);
        final float resistance=.8f;
        final float absorption=getAbsorptionAmount();
        final float phaseMultiplier=phase()==3?.25f:1;
        final float typeMultiplier;
        final int protection;
        float limit;
        Defense(DamageSource source,float amount) {
            typeMultiplier=typeMultiplier(source);
            DamageSource calculation=new DamageSource(source.typeHolder(),source.getDirectEntity(),source.getEntity(),source.getSourcePosition()) {
                @Override public boolean is(TagKey<DamageType> tag) {
                    if(tag==DamageTypeTags.BYPASSES_ARMOR||tag==DamageTypeTags.BYPASSES_ENCHANTMENTS
                        ||tag==DamageTypeTags.BYPASSES_EFFECTS||tag==DamageTypeTags.BYPASSES_RESISTANCE
                        ||tag==DamageTypeTags.BYPASSES_INVULNERABILITY)return false;
                    return typeHolder().is(tag);
                }
            };
            protection=Mth.clamp(EnchantmentHelper.getDamageProtection(getArmorSlots(),calculation),0,20);
            budget(amount);
        }
        float armor(float amount) {
            float effective=Mth.clamp(armor-amount/(2+toughness/4),armor*.2f,20);
            return amount*(1-effective/25);
        }
        float magic(float amount) { return amount*resistance*(1-protection/25f)*phaseMultiplier*typeMultiplier; }
        void budget(float raw) { limit=Math.max(0,magic(armor(raw))-absorption); }
    }
    private static float typeMultiplier(DamageSource source) {
        return (source.is(DamageTypeTags.IS_EXPLOSION)?.5f:1)*(source.is(DamageTypeTags.IS_FALL)?.05f:1);
    }
    private boolean defend(DamageSource source) {
        if(mahouAttack(source))return false;
        if(source.getEntity()!=null||source.getDirectEntity()!=null)return true;
        var key=source.typeHolder().unwrapKey();
        if(key.isEmpty()||!key.get().location().getNamespace().equals("minecraft"))return true;
        // Preserve native environmental damage; reject runtime flags added to an otherwise ordinary source.
        for(var tag:java.util.List.of(DamageTypeTags.BYPASSES_ARMOR,DamageTypeTags.BYPASSES_ENCHANTMENTS,
            DamageTypeTags.BYPASSES_EFFECTS,DamageTypeTags.BYPASSES_RESISTANCE,DamageTypeTags.BYPASSES_INVULNERABILITY))
            if(source.is(tag)!=source.typeHolder().is(tag))return true;
        return false;
    }
    @Override protected float getDamageAfterArmorAbsorb(DamageSource source,float amount) {
        if(mahouAttack(source))return amount;
        if(defense==null)return super.getDamageAfterArmorAbsorb(source,amount);
        defense.budget(amount);return defense.armor(amount);
    }
    @Override protected float getDamageAfterMagicAbsorb(DamageSource source,float amount) {
        if(mahouAttack(source))return amount;
        if(defense==null) {
            if(!source.is(DamageTypeTags.BYPASSES_EFFECTS)&&!source.is(DamageTypeTags.BYPASSES_RESISTANCE)
                &&!source.is(DamageTypeTags.BYPASSES_INVULNERABILITY))amount*=.8f;
            return super.getDamageAfterMagicAbsorb(source,amount)*(phase()==3?.25f:1)*typeMultiplier(source);
        }
        float resisted=amount*(1-defense.resistance);
        if(resisted>0&&resisted<Float.MAX_VALUE&&source.getEntity() instanceof ServerPlayer player)
            player.awardStat(net.minecraft.stats.Stats.DAMAGE_DEALT_RESISTED,Math.round(resisted*10));
        return defense.magic(amount);
    }
    @Override protected void actuallyHurt(DamageSource source,float amount) {
        if(amount>0&&blocksNonPlayerDamage(source))return;
        float before=getHealth();
        Defense previous=defense;
        if(defense==null&&defend(source))defense=new Defense(source,amount);
        try {
            super.actuallyHurt(source,amount);
            if(getHealth()<before&&!net.everla.projectc.arkofcosmos.combat.WeaponUser.playerOwnedDamage(source))
                nonPlayerInvulnerableUntil=level().getGameTime()+10;
        }
        finally { defense=previous; }
    }
    @Override public void setHealth(float health) {
        if(protectDeathHealthWrite(health))return;
        if(defeated()){super.setHealth(1);return;}
        // Event callbacks must not apply damage before cancellation, i-frames or totem checks.
        if(defense!=null&&health<getHealth())return;
        super.setHealth(health);
    }
    /** Only terminal external writes are redirected; ordinary damage still owns its original rules. */
    public boolean protectDeathHealthWrite(float health) {
        if(level().isClientSide||!entityData.hasItem(DEFEAT_TICKS)||healthWriteDepth>0||finishingDefeat)return false;
        if(defeated())return health!=1;
        if(defense!=null&&health<getHealth())return true;
        if(health<=0||Float.isNaN(health)) { beginDefeat(deathSource());return true; }
        return false;
    }
    private DamageSource deathSource() { return getLastDamageSource()!=null?getLastDamageSource():damageSources().generic(); }
    public boolean protectingDefeat() { return defeated()&&!finishingDefeat; }
    private void writeHealth(float health) {
        healthWriteDepth++;
        try { super.setHealth(health); }
        finally { healthWriteDepth--; }
    }
    /** Called only from vanilla actuallyHurt's health commit, after Forge damage events. */
    public void commitDamageHealth(DamageSource source,float health) {
        if(defeated())return;
        if(defense!=null&&health<getHealth())health=getHealth()-Math.min(getHealth()-health,defense.limit);
        if(health<getHealth())health=damageBudget.limit(level().getGameTime(),getHealth(),health,getMaxHealth());
        if(health<=0){beginDefeat(source);return;}
        writeHealth(health);
    }
    public boolean defeated() { return entityData.hasItem(DEFEAT_TICKS)&&entityData.get(DEFEAT_TICKS)>=0; }
    public int defeatTicks() { return defeated()?entityData.get(DEFEAT_TICKS):0; }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        if(key.equals(DATA_HEALTH_ID)&&healthWriteDepth==0&&entityData.hasItem(DEFEAT_TICKS)&&!level().isClientSide&&!finishingDefeat) {
            if(protectDeathHealthWrite(entityData.get(DATA_HEALTH_ID))||defeated())writeHealth(1);
        }
        super.onSyncedDataUpdated(key);
        if(key==DEFEAT_TICKS&&defeated()&&getBbHeight()>.4f)refreshDimensions();
    }
    private void beginDefeat(DamageSource source) {
        beginDefeat(source,true);
    }
    private void beginDefeat(DamageSource source,boolean announce) {
        if(defeated())return;
        writeHealth(1);defeatSource=source;entityData.set(DEFEAT_TICKS,0);
        var killer=source.getEntity() instanceof net.minecraft.world.entity.player.Player player?player:getKillCredit();
        if(killer instanceof net.minecraft.world.entity.player.Player player)defeatPlayer=player.getUUID();
        // The defeat state gates combat/death callbacks; cleanup mods must see a living entity.
        dead=false;deathTime=0;
        // Keep vanilla travel/gravity active; customServerAiStep gates all combat while defeated.
        clearCombat();setTarget(null);setNoAi(false);stopRiding();removeAllEffects();
        setXxa(0);setYya(0);setZza(0);getMoveControl().setWantedPosition(getX(),getY(),getZ(),0);
        setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        setItemSlot(EquipmentSlot.MAINHAND,ItemStack.EMPTY);setItemSlot(EquipmentSlot.OFFHAND,ItemStack.EMPTY);
        refreshDimensions();
        if(announce&&!level().isClientSide) {
            ArkOfCosmos.sound(this,"wilhelm_scream",1);
            say("dialogue.arkofcosmos.fourth.defeat");
        }
        if(!level().isClientSide&&source.getEntity() instanceof MahouTsukaiEntity mahou)mahou.discard();
    }

    public FourthCalamityEntity(EntityType<? extends FourthCalamityEntity> type,Level level) {
        super(type,level);setPersistenceRequired();getNavigation().setCanFloat(true);
        equip(EquipmentSlot.HEAD,Items.NETHERITE_HELMET);
        equip(EquipmentSlot.CHEST,Items.NETHERITE_CHESTPLATE);
        equip(EquipmentSlot.LEGS,Items.NETHERITE_LEGGINGS);
        equip(EquipmentSlot.FEET,Items.NETHERITE_BOOTS);
        actions.hold(net.everla.projectc.arkofcosmos.combat.vanilla.VanillaCombat.SPEARS.get("netherite").get());
        for(EquipmentSlot slot:EquipmentSlot.values())setDropChance(slot,0);
        xpReward=0;
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(ArkOfCosmos.FOURTH_MAX_HEALTH.get(),880d).add(Attributes.ATTACK_DAMAGE,2)
            .add(Attributes.MOVEMENT_SPEED,.36).add(Attributes.FOLLOW_RANGE,128).add(Attributes.ATTACK_KNOCKBACK,1).add(Attributes.KNOCKBACK_RESISTANCE,1);
    }
    public void applyConfiguredHealth() {
        var attribute=getAttribute(Attributes.MAX_HEALTH);
        double maximum=net.everla.projectc.arkofcosmos.ProjectCCommonConfig.fourthHealth();
        if(attribute==null||attribute.getBaseValue()==maximum)return;
        float ratio=getHealth()/getMaxHealth();attribute.setBaseValue(maximum);
        writeHealth(defeated()?1:ratio*getMaxHealth());
        lastBars=-1;
    }
    @Override public void knockback(double strength,double x,double z) {}
    @Override public void push(double x,double y,double z) {}
    @Override public boolean isPushable() { return false; }
    public void setRiptideTicks(int ticks) {
        autoSpinAttackTicks=ticks;
        if(!level().isClientSide)setLivingEntityFlag(4,ticks>0);
    }
    @Override protected void doAutoAttackOnTouch(LivingEntity target) {
        if(!level().isClientSide&&!defeated()&&target.isAlive()&&!isAlliedTo(target)
            &&!(target instanceof FourthCalamityEntity)
            &&(!(target instanceof net.minecraft.world.entity.player.Player player)||!player.isCreative()&&!player.isSpectator())
            &&actions.attackBudget())doHurtTarget(target);
    }
    // Vanilla's global max-health attribute is capped at 1024. Use a native, synced attribute only for this boss.
    @Override public double getAttributeValue(Attribute attribute) { return super.getAttributeValue(attribute==Attributes.MAX_HEALTH?ArkOfCosmos.FOURTH_MAX_HEALTH.get():attribute); }
    @Override public AttributeInstance getAttribute(Attribute attribute) { return super.getAttribute(attribute==Attributes.MAX_HEALTH?ArkOfCosmos.FOURTH_MAX_HEALTH.get():attribute); }
    @Override public double getAttributeBaseValue(Attribute attribute) { return super.getAttributeBaseValue(attribute==Attributes.MAX_HEALTH?ArkOfCosmos.FOURTH_MAX_HEALTH.get():attribute); }
    private void equip(EquipmentSlot slot,Item item) {
        ItemStack stack=new ItemStack(item);stack.enchant(Enchantments.ALL_DAMAGE_PROTECTION,4);
        stack.getOrCreateTag().putBoolean("Unbreakable",true);setItemSlot(slot,stack);
        getAttributes().addTransientAttributeModifiers(stack.getAttributeModifiers(slot));
    }
    @Override public boolean canBeAffected(MobEffectInstance effect) { return false; }
    @Override public boolean fireImmune() { return true; }
    private void clearStatusEffects() {
        for(MobEffectInstance effect:java.util.List.copyOf(getActiveEffects())) {
            removeEffectNoUpdate(effect.getEffect());
            onEffectRemoved(effect);
        }
    }
    @Override protected void tickEffects() {
        clearStatusEffects();
        super.tickEffects();
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(5,new net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal(this,.6) {
            @Override public boolean canUse() { return getTarget()==null&&!defeated()&&super.canUse(); }
            @Override public boolean canContinueToUse() { return getTarget()==null&&!defeated()&&super.canContinueToUse(); }
        });
    }
    @Override protected void defineSynchedData() { super.defineSynchedData();entityData.define(GLIDING,false);entityData.define(MACE_WINDUP,false);entityData.define(DEFEAT_TICKS,-1); }
    public boolean maceWindup() { return entityData.get(MACE_WINDUP); }
    public void setMaceWindup(boolean value) { entityData.set(MACE_WINDUP,value); }
    public int bars() { return Math.max(0,(int)Math.ceil(getHealth()/(getMaxHealth()/(double)net.everla.projectc.arkofcosmos.ProjectCCommonConfig.bars()))); }
    public int phase() { return bars()<=1?3:getHealth()/getMaxHealth()<=480f/880?2:1; }
    public float barProgress() { int count=bars();return count==0?0:(getHealth()-(count-1)*getMaxHealth()/net.everla.projectc.arkofcosmos.ProjectCCommonConfig.bars())/(getMaxHealth()/net.everla.projectc.arkofcosmos.ProjectCCommonConfig.bars()); }
    public boolean gliding() { return entityData.get(GLIDING); }
    public void setGliding(boolean value) { entityData.set(GLIDING,value);updateGlidingFlag(); }
    public void updateGlidingFlag() {
        boolean flying=gliding()&&!onGround()&&!isPassenger()&&!hasEffect(MobEffects.LEVITATION);
        setSharedFlag(7,flying);setPose(flying?Pose.FALL_FLYING:Pose.STANDING);
    }
    @Override public EntityDimensions getDimensions(Pose pose) { return defeated()?EntityDimensions.scalable(.6f,.35f):pose==Pose.FALL_FLYING?EntityDimensions.scalable(.6f,.6f):super.getDimensions(pose); }
    @Override protected float getStandingEyeHeight(Pose pose,EntityDimensions size) { return defeated()?.2f:pose==Pose.FALL_FLYING?.4f:1.62f; }
    @Override public void teleportTo(double x,double y,double z) {
        super.teleportTo(x,y,z);net.everla.projectc.arkofcosmos.combat.vanilla.SpearCombat.resetMotion(this);
    }
    @Override protected void customServerAiStep() { if(isAlive()&&!defeated())combat.tick(); }
    @Override public void tick() {
        if(!level().isClientSide&&!defeated()&&getHealth()<=0)beginDefeat(deathSource());
        if(!level().isClientSide&&protectingDefeat()) { writeHealth(1);dead=false;deathTime=0; }
        super.tick();
        if(!level().isClientSide) {
            if(defeated()) {
                setDeltaMovement(0,Math.min(0,getDeltaMovement().y),0);
                int elapsed=defeatTicks()+1;entityData.set(DEFEAT_TICKS,elapsed);
                if(elapsed>=DEFEAT_DURATION) {
                    dropAnnihilationEmbers();
                    finishingDefeat=true;
                    try {
                        DamageSource source=finalDefeatSource();
                        dead=false;writeHealth(0);super.die(source);
                        remove(RemovalReason.KILLED);
                    } finally { finishingDefeat=false; }
                }
                return;
            }
            bar.setProgress(barProgress());
            bar.setVisible(isAlive());
            if(lastBars!=bars()||lastPhase!=phase()) {
                lastBars=bars();lastPhase=phase();
                bar.setColor(phase()==1?BossEvent.BossBarColor.RED:phase()==2?BossEvent.BossBarColor.PURPLE:BossEvent.BossBarColor.WHITE);
                for(ServerPlayer player:bar.getPlayers())syncBar(player,true);
            }
        }
    }
    private void syncBar(ServerPlayer player,boolean present) { ArkNetwork.fourthBossBar(player,bar.getId(),present?phase():0,present?bars():0); }
    @Override public void startSeenByPlayer(ServerPlayer player) { super.startSeenByPlayer(player);if(!defeated()){syncBar(player,true);bar.addPlayer(player);} }
    @Override public void stopSeenByPlayer(ServerPlayer player) { super.stopSeenByPlayer(player);bar.removePlayer(player);syncBar(player,false); }
    public boolean blocksNonPlayerDamage(DamageSource source) {
        return !mahouAttack(source)&&!net.everla.projectc.arkofcosmos.combat.WeaponUser.playerOwnedDamage(source)&&level().getGameTime()<nonPlayerInvulnerableUntil;
    }
    private static boolean mahouAttack(DamageSource source) { return source.getEntity() instanceof MahouTsukaiEntity; }
    @Override public boolean hurt(DamageSource source,float amount) {
        if(source.is(DamageTypeTags.IS_FIRE))return false;
        if(defeated()||amount>0&&blocksNonPlayerDamage(source))return false;
        boolean mahou=mahouAttack(source);
        int previousCooldown=invulnerableTime;
        float previousAbsorption=getAbsorptionAmount();
        if(mahou) {
            // Preserve attribution and native hurt/death events while bypassing this Boss's defenses.
            source=new DamageSource(source.typeHolder(),source.getDirectEntity(),source.getEntity(),source.getSourcePosition()) {
                @Override public boolean is(TagKey<DamageType> tag) {
                    return tag==DamageTypeTags.BYPASSES_ARMOR||tag==DamageTypeTags.BYPASSES_ENCHANTMENTS
                        ||tag==DamageTypeTags.BYPASSES_EFFECTS||tag==DamageTypeTags.BYPASSES_RESISTANCE
                        ||tag==DamageTypeTags.BYPASSES_INVULNERABILITY||tag==DamageTypeTags.BYPASSES_SHIELD||super.is(tag);
                }
            };
            invulnerableTime=0;setAbsorptionAmount(0);
        }
        Defense previous=defense;
        defense=defend(source)?new Defense(source,amount):null;
        try {
            float before=getHealth();boolean hit=super.hurt(source,amount);
            if(hit&&combat!=null&&!defeated())combat.damaged(Math.max(0,before-getHealth()));return hit;
        } finally {
            defense=previous;
            if(mahou){invulnerableTime=Math.max(previousCooldown,invulnerableTime);setAbsorptionAmount(previousAbsorption);}
        }
    }
    private DamageSource finalDefeatSource() {
        DamageSource source=defeatSource!=null?defeatSource:damageSources().generic();
        if(defeatPlayer!=null&&level() instanceof ServerLevel server) {
            var player=server.getServer().getPlayerList().getPlayer(defeatPlayer);
            if(player!=null) {
                setLastHurtByPlayer(player);lastHurtByPlayerTime=100;setLastHurtByMob(player);
                return new DamageSource(source.typeHolder(),source.getDirectEntity()==source.getEntity()?player:source.getDirectEntity(),player,source.getSourcePosition());
            }
        }
        return source;
    }
    @Override public void die(DamageSource source) {
        if(defeated())return;
        if(!level().isClientSide&&!finishingDefeat) { beginDefeat(source);return; }
        super.die(source);clearCombat();
        if(!level().isClientSide&&dead&&source.getEntity() instanceof MahouTsukaiEntity mahou)mahou.discard();
        if (!level().isClientSide) {
            dropAnnihilationEmbers();
        }
    }
    private void dropAnnihilationEmbers() {
        if (annihilationEmberDropped || level().isClientSide) return;
        annihilationEmberDropped = true;
        int count = 3 + random.nextInt(3);
        var drop = spawnAtLocation(new ItemStack(ArkOfCosmos.ANNIHILATION_EMBER.get(), count), 0.4f);
        if (drop != null) drop.setGlowingTag(true);
    }
    @Override public boolean isAttackable() { return !defeated()&&super.isAttackable(); }
    private void clearCombat() {
        if(combat!=null)combat.stop();
        if(actions!=null)actions.cleanup();
        if(bar!=null){for(ServerPlayer player:bar.getPlayers())syncBar(player,false);bar.removeAllPlayers();}
    }
    public void removeByPlayerCommand() {
        finishingDefeat = true;
        try { discard(); }
        finally { finishingDefeat = false; }
    }

    @Override public void remove(RemovalReason reason) {
        if(protectRemoval(reason))return;
        if(!level().isClientSide) {
            if(!isRemoved()&&reason==RemovalReason.KILLED)ArkOfCosmos.sound(this,"fourth_calamity_death",1);
            clearCombat();
        }
        super.remove(reason);
    }
    /** Destructive lifecycle calls must wait for this entity's own final death commit. */
    public boolean protectRemoval(RemovalReason reason) {
        if(level().isClientSide||isRemoved()||finishingDefeat||!reason.shouldDestroy())return false;
        if(!defeated())beginDefeat(deathSource());
        return true;
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("NonPlayerInvulnerabilityTicks",(int)Math.max(0,nonPlayerInvulnerableUntil-level().getGameTime()));
        super.addAdditionalSaveData(tag);if(defeated())tag.putInt("FourthDefeatTicks",defeatTicks());
        if(defeatPlayer!=null)tag.putUUID("FourthDefeatPlayer",defeatPlayer);
        if(defeatSource!=null)defeatSource.typeHolder().unwrapKey().ifPresent(key->tag.putString("FourthDefeatDamageType",key.location().toString()));
        tag.put("CombatDamageBudget",damageBudget.save(level().getGameTime()));
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);clearStatusEffects();setGliding(false);combat.stop();
        nonPlayerInvulnerableUntil=level().getGameTime()+Mth.clamp(tag.getInt("NonPlayerInvulnerabilityTicks"),0,10);
        damageBudget.load(level().getGameTime(),tag.getCompound("CombatDamageBudget"));
        if(tag.contains("FourthDefeatTicks")) {
            DamageSource source=damageSources().generic();
            var id=net.minecraft.resources.ResourceLocation.tryParse(tag.getString("FourthDefeatDamageType"));
            if(id!=null) {
                var key=net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DAMAGE_TYPE,id);
                var holder=level().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE).getHolder(key);
                if(holder.isPresent())source=new DamageSource(holder.get());
            }
            beginDefeat(source,false);
            defeatPlayer=tag.hasUUID("FourthDefeatPlayer")?tag.getUUID("FourthDefeatPlayer"):null;
            entityData.set(DEFEAT_TICKS,Mth.clamp(tag.getInt("FourthDefeatTicks"),0,DEFEAT_DURATION-1));
        }
    }
    @Override public Packet<ClientGamePacketListener> getAddEntityPacket() { return NetworkHooks.getEntitySpawningPacket(this); }
}
