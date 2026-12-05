package net.everla.projectc.arkofcosmos.homa;

import java.util.*;
import net.everla.projectc.arkofcosmos.ArkOfCosmos;
import net.everla.projectc.arkofcosmos.HomaContent;
import net.everla.projectc.arkofcosmos.combat.ArkDamage;
import net.everla.projectc.arkofcosmos.combat.OldOneEffects;
import net.everla.projectc.arkofcosmos.network.ArkNetwork;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.*;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid=ArkOfCosmos.MOD_ID)
public final class HomaReactions {
    private record Reaction(Player owner,DamageSource source,boolean moon) {}
    private record Burst(Player owner,ServerLevel level,Vec3 at,float damage) {}
    private static final Map<LivingEntity,Reaction> PENDING=new WeakHashMap<>();
    private static final List<Burst> BURSTS=new ArrayList<>();
    private static final ThreadLocal<Boolean> SUPPRESS=ThreadLocal.withInitial(()->false);
    public static boolean strike(Player p,LivingEntity t,float damage,boolean opener) {
        boolean previous=SUPPRESS.get();SUPPRESS.set(previous||opener);
        try {return ArkDamage.hurt(t,p.damageSources().playerAttack(p),damage);}
        finally {SUPPRESS.set(previous);PENDING.remove(t);}
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void amplify(LivingHurtEvent e) {
        var t=e.getEntity();if(t.level().isClientSide)return;
        PENDING.remove(t);
        if(SUPPRESS.get()||e.getAmount()<=0||!Float.isFinite(e.getAmount())
                ||!(e.getSource().getEntity() instanceof Player p)||!e.getSource().is(DamageTypes.PLAYER_ATTACK)
                ||e.getSource().getDirectEntity()!=p||!p.isAlive()||!HomaAttacks.holding(p)
                ||!p.hasEffect(HomaContent.HOMA_ACTIVE.get())||!HomaCombat.canHit(p,t))return;
        boolean moon=HomaShield.active(p);
        boolean wet=p.getPersistentData().getInt("HomaVaporCooldown")<=0
                &&p.getPersistentData().getLong("HomaVaporNext")<=p.level().getGameTime()
                &&(t.hasEffect(OldOneEffects.Status.WET.effect())
                    ||!t.canBeAffected(new net.minecraft.world.effect.MobEffectInstance(OldOneEffects.Status.WET.effect(),200))
                    ||t.getPersistentData().getLong("HomaWetImmuneUntil")>t.level().getGameTime());
        if(!moon&&!wet)return;
        e.setAmount((float)Math.min(Float.MAX_VALUE,e.getAmount()*3d));
        PENDING.put(t,new Reaction(p,e.getSource(),moon));
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void hit(LivingDamageEvent e) {
        if(e.getEntity().level().isClientSide)return;
        Reaction reaction=PENDING.remove(e.getEntity());
        if(reaction==null||reaction.source!=e.getSource()||e.getAmount()<=0||!Float.isFinite(e.getAmount()))return;
        var p=reaction.owner;
        if(!HomaAttacks.holding(p))return;
        if(reaction.moon) {
            // Defer until the triggering hit has committed, avoiding nested damage overwriting its health result.
            BURSTS.add(new Burst(p,(ServerLevel)e.getEntity().level(),e.getEntity().getBoundingBox().getCenter(),e.getAmount()*.225f));
        } else {
            e.getEntity().removeEffect(OldOneEffects.Status.WET.effect());
            p.getPersistentData().putInt("HomaVaporCooldown",20);
            p.getPersistentData().putLong("HomaVaporNext",p.level().getGameTime()+20);
        }
    }
    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent e) {
        if(e.phase!=TickEvent.Phase.END)return;
        var ready=new ArrayList<>(BURSTS);BURSTS.clear();PENDING.clear();
        boolean previous=SUPPRESS.get();SUPPRESS.set(true);
        try {for(Burst b:ready) {
            if(b.owner.level()!=b.level||!HomaAttacks.holding(b.owner))continue;
            CompoundTag tag=new CompoundTag();tag.putString("Event","homa_nebula");tag.putInt("Owner",b.owner.getId());
            tag.putDouble("X",b.at.x);tag.putDouble("Y",b.at.y);tag.putDouble("Z",b.at.z);ArkNetwork.effect(b.owner,tag);
            for(var t:b.level.getEntitiesOfClass(LivingEntity.class,new AABB(b.at,b.at).inflate(3),t->HomaCombat.canHit(b.owner,t))) {
                AABB box=t.getBoundingBox();Vec3 closest=new Vec3(Math.max(box.minX,Math.min(box.maxX,b.at.x)),Math.max(box.minY,Math.min(box.maxY,b.at.y)),Math.max(box.minZ,Math.min(box.maxZ,b.at.z)));
                if(closest.distanceToSqr(b.at)>9||b.level.clip(new ClipContext(b.at,box.getCenter(),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,b.owner)).getType()!=HitResult.Type.MISS)continue;
                ArkDamage.hurt(t,t.damageSources().indirectMagic(b.owner,b.owner),b.damage);
            }
        }} finally {SUPPRESS.set(previous);}
    }
    @SubscribeEvent public static void stopped(net.minecraftforge.event.server.ServerStoppedEvent e) {
        PENDING.clear();BURSTS.clear();SUPPRESS.remove();
    }
    private HomaReactions() {}
}
