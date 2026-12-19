package net.everla.projectc.arkofcosmos.entity;

import java.util.UUID;
import net.everla.projectc.arkofcosmos.mixin.compact.attributeslib.AttributesLibAttackStrengthAccessor;
import net.everla.projectc.arkofcosmos.*;
import net.everla.projectc.arkofcosmos.combat.*;
import net.everla.projectc.arkofcosmos.item.MurasamaItem;
import net.everla.projectc.arkofcosmos.util.AttackFrame;
import net.minecraft.nbt.*;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;
import net.minecraftforge.network.NetworkHooks;
import static net.everla.projectc.arkofcosmos.entity.ElementsEntity.vector;

public final class MurasamaEntity extends Entity implements OwnableEntity {
    private static final EntityDataAccessor<CompoundTag> VIEW=SynchedEntityData.defineId(MurasamaEntity.class,EntityDataSerializers.COMPOUND_TAG);
    private UUID owner;
    private int ownerId,step,slashFrame=10;
    private double reach=1,attackSpeed=1,sourceBudget;
    private ItemStack source=ItemStack.EMPTY,weapon=ItemStack.EMPTY;
    private AttackFrame plane=new AttackFrame(new Vec3(0,0,1),new Vec3(1,0,0));
    public MurasamaEntity(EntityType<? extends MurasamaEntity> type,Level level){super(type,level);noPhysics=true;setNoGravity(true);}
    @Override public UUID getOwnerUUID(){return owner;}
    @Override public Player getOwner(){return owner==null?null:level().getPlayerByUUID(owner);}
    public int ownerId(){return view().getInt("Owner");}
    public ItemStack weapon(){return weapon;}
    public static MurasamaEntity launch(ServerPlayer p){
        var a=new MurasamaEntity(ArkOfCosmos.MURASAMA_ATTACK.get(),p.level());a.owner=p.getUUID();a.ownerId=p.getId();
        a.source=p.getMainHandItem();MurasamaItem.updateProgress(a.source,p);a.weapon=a.source.copy();a.plane=MurasamaMotion.plane(AttackFrame.capture(p),10);
        a.reach=MurasamaMotion.reach(p,a.weapon);a.attackSpeed=MurasamaMotion.speed(p,a.weapon);a.locate(p);a.publish();p.level().addFreshEntity(a);return a;
    }
    @Override protected void defineSynchedData(){entityData.define(VIEW,new CompoundTag());}
    @Override protected void readAdditionalSaveData(CompoundTag tag){}
    @Override protected void addAdditionalSaveData(CompoundTag tag){}
    @Override public boolean shouldBeSaved(){return false;}
    @Override public Packet<ClientGamePacketListener> getAddEntityPacket(){return NetworkHooks.getEntitySpawningPacket(this);}
    @Override public boolean shouldRenderAtSqrDistance(double d){return d<128*128;}
    @Override public void lerpTo(double x,double y,double z,float yaw,float pitch,int count,boolean teleport){}
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key){
        if(level().isClientSide&&key.equals(VIEW)&&!view().isEmpty())setPos(vector(view(),"Position"));
        super.onSyncedDataUpdated(key);
    }
    private void locate(Player p){setPos(p.getBoundingBox().getCenter().add(plane.forward().scale(MurasamaMotion.CENTER_OFFSET*reach)));}
    @Override public void tick(){
        super.tick();if(level().isClientSide)return;
        if(!(getOwner() instanceof ServerPlayer p)||!WeaponUser.active(p)||p.getMainHandItem()!=source||!MurasamaCombat.unlocked(p)){
            if(getOwner() instanceof ServerPlayer p)MurasamaCombat.clear(p);discard();return;
        }
        MurasamaItem.updateProgress(weapon,p);
        reach=MurasamaMotion.reach(p,weapon);
        attackSpeed=MurasamaMotion.speed(p,weapon);
        for(int sub=0;sub<3;sub++){
            sourceBudget+=attackSpeed;
            while(sourceBudget>=1){
                sourceBudget-=1;
                slashFrame=MurasamaMotion.frame(step);
                if(MurasamaMotion.slashing(slashFrame)&&MurasamaCombat.canSlash(p,MurasamaCombat.time(p)+sub)){
                    plane=MurasamaMotion.plane(AttackFrame.capture(p),slashFrame);
                    if(step%3==0)sound(slashFrame==6?"murasama_big_swing":"murasama_swing",slashFrame==6?.25f:.2f,slashFrame==10?-.05f:slashFrame==0?-.1f:0);
                    locate(p);hit(p,MurasamaCombat.time(p)+sub);
                }else locate(p);
                step=(step+1)%42;
            }
        }
        if(MurasamaMotion.slashing(slashFrame)&&MurasamaCombat.canSlash(p,MurasamaCombat.time(p)+2))plane=MurasamaMotion.plane(AttackFrame.capture(p),slashFrame);
        locate(p);publish();
    }
    private void hit(ServerPlayer p,long now){
        double half=MurasamaMotion.halfSize(slashFrame)*reach;
        int hitIndex=0;
        for(var t:level().getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(Math.sqrt(2*half*half+.25)),target->WeaponUser.canHit(p,target))){
            if(!MurasamaCombat.canHit(t.getUUID(),now)||!MurasamaMotion.intersects(t.getBoundingBox(),position(),plane,slashFrame,reach))continue;
            float damage=PlayerWeaponDamage.scale(p,weapon,MurasamaMotion.damage(slashFrame,weapon))+EnchantmentHelper.getDamageBonus(weapon,t.getMobType());
            if(!(MurasamaItem.usesArkDamage(p)?ArkDamage.hurt(t,WeaponUser.source(this,p),damage):nativeHurt(t,WeaponUser.source(this,p),damage)))continue;
            MurasamaCombat.hit(t.getUUID(),now,attackSpeed);p.setLastHurtMob(t);
            int fire=weapon.getEnchantmentLevel(Enchantments.FIRE_ASPECT);if(fire>0)t.setSecondsOnFire(fire*4);
            EnchantmentHelper.doPostHurtEffects(t,p);
            InnateEnchantment.combatEnchantments(weapon).forEach((e,l)->e.doPostAttack(p,t,l));
            t.knockback((6.5+weapon.getEnchantmentLevel(Enchantments.KNOCKBACK))*.1,-plane.forward().x,-plane.forward().z);
            effects(t,hitIndex++);
        }
    }
    /** Only this call bypasses vanilla hurt frames; native mitigation and Forge cancellation remain intact. */
    public static boolean nativeHurt(LivingEntity target,net.minecraft.world.damagesource.DamageSource source,float amount){
        // Native melee attribution lets AttributesLib run its melee attributes and life steal.
        if(source.getDirectEntity() instanceof MurasamaEntity && source.getEntity() instanceof Player player)
            source=player.damageSources().playerAttack(player);
        int old=target.invulnerableTime;
        boolean attributesLib=net.minecraftforge.fml.ModList.get().isLoaded("attributeslib");
        float strength=attributesLib?AttributesLibAttackStrengthAccessor.murasama$getStrength():1;
        try{
            if(attributesLib)AttributesLibAttackStrengthAccessor.murasama$setStrength(1);
            target.invulnerableTime=0;return target.hurt(source,amount);
        }finally{
            target.invulnerableTime=Math.max(old,target.invulnerableTime);
            if(attributesLib)AttributesLibAttackStrengthAccessor.murasama$setStrength(strength);
        }
    }
    private void sound(String id,float volume,float pitch){level().playSound(null,getX(),getY(),getZ(),ArkOfCosmos.audio(id),net.minecraft.sounds.SoundSource.PLAYERS,volume,(float)Math.pow(2,pitch));}
    private void effects(LivingEntity target,int hitIndex){
        boolean organic=!(target instanceof net.minecraft.world.entity.monster.AbstractSkeleton||target instanceof net.minecraft.world.entity.animal.IronGolem||target instanceof net.minecraft.world.entity.monster.Blaze);
        sound(organic?"murasama_hit_organic":"murasama_hit_inorganic",organic?.45f:.55f,slashFrame==6?.1f:slashFrame==0?-.1f:-.15f);
        var tag=new CompoundTag();tag.putString("Event","murasama_hit");tag.putInt("Owner",ownerId);tag.putInt("Frame",slashFrame);tag.putInt("Hits",hitIndex);
        vector(tag,"Target",target.getBoundingBox().getCenter());vector(tag,"F",plane.forward());vector(tag,"R",plane.right());
        tag.putFloat("Width",target.getBbWidth());tag.putFloat("Height",target.getBbHeight());
        net.everla.projectc.arkofcosmos.network.ArkNetwork.effect(this,tag);
    }
    private void publish(){
        var tag=new CompoundTag();tag.putInt("Owner",ownerId);tag.putInt("Frame",slashFrame);tag.putInt("Step",step);tag.putDouble("Reach",reach);
        vector(tag,"F",plane.forward());vector(tag,"R",plane.right());vector(tag,"Position",position());entityData.set(VIEW,tag);
    }
    public CompoundTag view(){return entityData.get(VIEW);}
}
