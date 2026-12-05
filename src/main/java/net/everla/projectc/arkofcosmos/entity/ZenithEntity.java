package net.everla.projectc.arkofcosmos.entity;

import java.util.*;
import net.everla.projectc.arkofcosmos.*;
import net.everla.projectc.arkofcosmos.combat.*;
import net.everla.projectc.arkofcosmos.util.AttackFrame;
import net.minecraft.nbt.*;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.minecraftforge.network.NetworkHooks;
import static net.everla.projectc.arkofcosmos.entity.ElementsEntity.vector;

/** Server-owned Zenith arc. Client sword selection never affects collision or damage. */
public final class ZenithEntity extends Entity implements OwnableEntity {
    private static final EntityDataAccessor<CompoundTag> VIEW=SynchedEntityData.defineId(ZenithEntity.class,EntityDataSerializers.COMPOUND_TAG);
    private final AttackRenderSnapshot render=new AttackRenderSnapshot();
    private final Map<UUID,Integer> hitUntil=new HashMap<>();
    private final List<ZenithMotion.Sample> history=new ArrayList<>();
    private UUID owner;
    private int ownerId,step,sequence,seed,delay,direction=1;
    private double time,distance,curve,angle;
    private AttackFrame frame=new AttackFrame(new Vec3(0,0,1),new Vec3(1,0,0));
    private Vec3 center=Vec3.ZERO;
    private ItemStack weapon=ItemStack.EMPTY,sourceItem=ItemStack.EMPTY;
    public ZenithEntity(EntityType<? extends ZenithEntity> type,Level level){super(type,level);noPhysics=true;setNoGravity(true);}
    @Override public UUID getOwnerUUID(){return owner;}
    @Override public Player getOwner(){return owner==null?null:level().getPlayerByUUID(owner);}
    public int ownerId(){return level().isClientSide?view().getInt("Owner"):ownerId;}
    public ItemStack weapon(){return weapon;}
    public static Vec3 aim(Player p) {
        var locked=ArkCombat.crosshairTarget(p,32);
        if(locked!=null)return locked.getBoundingBox().getCenter();
        Vec3 eye=p.getEyePosition();
        return p.level().clip(new ClipContext(eye,eye.add(p.getLookAngle().scale(32)),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p)).getLocation();
    }
    public static ZenithEntity launch(Player p,int sequence,int delay) {
        var sword=new ZenithEntity(ArkOfCosmos.ZENITH_ATTACK.get(),p.level());var random=p.getRandom();
        sword.owner=p.getUUID();sword.ownerId=p.getId();sword.sourceItem=p.getMainHandItem();sword.weapon=sword.sourceItem.copy();
        sword.sequence=sequence;sword.seed=random.nextInt();sword.delay=delay;
        sword.center=p.getBoundingBox().getCenter();Vec3 point=ZenithMotion.limit(sword.center,aim(p));
        boolean found=false;
        if(sequence>0) {
            LivingEntity nearest=null;double best=25*25;
            for(var candidate:p.level().getEntitiesOfClass(LivingEntity.class,new AABB(point,point).inflate(25),t->WeaponUser.enemy(p,t))) {
                double d=candidate.getBoundingBox().getCenter().distanceToSqr(point);
                if(d<best){best=d;nearest=candidate;}
            }
            if(nearest!=null){point=nearest.getBoundingBox().getCenter();found=true;}
        }
        var view=AttackFrame.capture(p);double roll=Math.toRadians(random.nextDouble()*70-35);
        sword.frame=ZenithMotion.plane(view,roll,point.subtract(sword.center));
        if(sequence==2||sequence==1&&!found) {
            double a=random.nextDouble()*Math.PI*2,r=Math.sqrt(random.nextDouble())*9.375;
            point=point.add(sword.frame.direction(a).scale(r));
        }
        point=ZenithMotion.limit(sword.center,point);
        Vec3 offset=point.subtract(sword.center);
        sword.frame=ZenithMotion.plane(view,roll,offset);
        sword.distance=offset.length();sword.curve=(random.nextInt(201)-100)/16d;
        // The new aim-aligned basis replaces Terraria's fixed screen axes. Curve sign retains both swing directions.
        var initial=ZenithMotion.sample(sword.center,sword.frame,sword.distance,sword.curve,sword.direction,0);
        sword.setPos(initial.position());sword.angle=initial.angle();
        sword.publish(new ListTag());p.level().addFreshEntity(sword);return sword;
    }
    @Override protected void defineSynchedData(){entityData.define(VIEW,new CompoundTag());}
    @Override protected void readAdditionalSaveData(CompoundTag tag){}
    @Override protected void addAdditionalSaveData(CompoundTag tag){}
    @Override public boolean shouldBeSaved(){return false;}
    @Override public Packet<ClientGamePacketListener> getAddEntityPacket(){return NetworkHooks.getEntitySpawningPacket(this);}
    @Override public boolean shouldRenderAtSqrDistance(double distance){return distance<256*256;}
    @Override public void lerpTo(double x,double y,double z,float yaw,float pitch,int steps,boolean teleport){}
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key){
        if(render!=null&&level().isClientSide&&key.equals(VIEW)&&!view().isEmpty()){setPos(vector(view(),"Position"));render.initialize(view());}
        super.onSyncedDataUpdated(key);
    }
    @Override public void tick() {
        super.tick();if(level().isClientSide){render.tick(view(),"Step");return;}
        Player player=getOwner();
        if(!WeaponUser.active(player)||player.getMainHandItem()!=sourceItem||!ZenithCombat.holding(player)){discard();return;}
        if(time>=120){discard();return;}
        Vec3 nextCenter=player.getBoundingBox().getCenter();
        // Translate the whole arc before sweeping its own motion; teleports must not create a world-spanning hit.
        setPos(position().add(nextCenter.subtract(center)));center=nextCenter;
        ListTag samples=new ListTag();samples.add(snapshot());
        for(int sub=0;sub<6;sub++) {
            if(delay>0){delay--;samples.add(snapshot());continue;}
            if(step==0)ArkOfCosmos.sound(this,"zenith_swing",1);
            Vec3 previous=position();
            time+=ZenithMotion.speed(distance);step++;
            if(time>=120){samples.add(snapshot());break;}
            var next=ZenithMotion.sample(center,frame,distance,curve,direction,time);
            setPos(next.position());angle=next.angle();
            hit(player,previous);
            history.add(0,new ZenithMotion.Sample(position().subtract(center),angle));
            if(history.size()>60)history.remove(60);
            samples.add(snapshot());
        }
        publish(samples);
    }
    private void hit(Player player,Vec3 previous) {
        AABB bounds=new AABB(previous,position()).inflate(3.125);
        for(int i=14;i<history.size();i+=15)if(ZenithMotion.historyActive(time,i))
            bounds=bounds.minmax(new AABB(history.get(i).position().add(center),history.get(i).position().add(center)).inflate(3.125));
        for(var target:level().getEntitiesOfClass(LivingEntity.class,bounds,t->WeaponUser.canHit(player,t))) {
            if(hitUntil.getOrDefault(target.getUUID(),-1)>step)continue;
            if(!collides(target.getBoundingBox(),previous))continue;
            float damage=PlayerWeaponDamage.scale(player,weapon,ProjectCCommonConfig.damage("zenith"))
                    +EnchantmentHelper.getDamageBonus(weapon,target.getMobType());
            if(!ArkDamage.hurt(target,WeaponUser.source(this,player),damage))continue;
            hitUntil.put(target.getUUID(),step+7);player.setLastHurtMob(target);
            int fire=weapon.getEnchantmentLevel(Enchantments.FIRE_ASPECT);if(fire>0)target.setSecondsOnFire(fire*4);
            EnchantmentHelper.doPostHurtEffects(target,player);
            InnateEnchantment.combatEnchantments(weapon).forEach((enchantment,level)->enchantment.doPostAttack(player,target,level));
            Vec3 movement=position().subtract(previous);
            target.knockback((6.5+weapon.getEnchantmentLevel(Enchantments.KNOCKBACK))*.1,-movement.x,-movement.z);
        }
    }
    public boolean collides(AABB box,Vec3 previous) {
        if(ZenithMotion.bladeHit(box,position(),frame,angle))return true;
        // Continuous body sweep bridges the discrete 120 Hz source samples in three dimensions.
        AABB swept=box.inflate(10d/16);
        if(swept.contains(previous)||swept.clip(previous,position()).isPresent())return true;
        for(int i=14;i<history.size();i+=15)if(ZenithMotion.historyActive(time,i)) {
            var old=history.get(i);
            if(ZenithMotion.bladeHit(box,center.add(old.position()),frame,old.angle()))return true;
        }
        return false;
    }
    private CompoundTag snapshot() {
        var s=new CompoundTag();s.putInt("Step",step);s.putDouble("Time",time);s.putDouble("Angle",angle);
        vector(s,"Position",position());return s;
    }
    private void publish(ListTag samples) {
        var s=snapshot();s.putInt("Owner",ownerId);s.putInt("Sequence",sequence);s.putInt("Seed",seed);
        s.putDouble("Distance",distance);s.putInt("DustDirection",curve<0?-1:1);
        vector(s,"F",frame.forward());vector(s,"R",frame.right());vector(s,"Center",center);
        var trail=new ListTag();
        for(var point:history){var tag=new CompoundTag();vector(tag,"Position",center.add(point.position()));tag.putDouble("Angle",point.angle());trail.add(tag);}
        s.put("Trail",trail);s.put("Samples",samples);entityData.set(VIEW,s);
    }
    public CompoundTag view(){return entityData.get(VIEW);}
    public CompoundTag renderState(float partial) {
        CompoundTag state=render.state().isEmpty()?view():render.state();var samples=state.getList("Samples",10);
        if(samples.size()<2)return state;
        double index=ZenithMotion.clamp(partial)*(samples.size()-1);int i=(int)index;double t=index-i;
        var a=samples.getCompound(i);var b=samples.getCompound(Math.min(i+1,samples.size()-1));var result=state.copy();
        vector(result,"Position",vector(a,"Position").lerp(vector(b,"Position"),t));
        result.putDouble("Time",a.getDouble("Time")+(b.getDouble("Time")-a.getDouble("Time"))*t);
        result.putDouble("Angle",a.getDouble("Angle")+(b.getDouble("Angle")-a.getDouble("Angle"))*t);
        return result;
    }
}
