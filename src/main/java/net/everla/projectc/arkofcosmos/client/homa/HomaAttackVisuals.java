package net.everla.projectc.arkofcosmos.client.homa;

import java.util.*;
import net.everla.projectc.arkofcosmos.*;
import net.everla.projectc.arkofcosmos.calamity.client.ArkEffects;
import net.everla.projectc.arkofcosmos.calamity.client.CalamityTrail;
import net.everla.projectc.arkofcosmos.calamity.util.ArkCurves;
import net.everla.projectc.arkofcosmos.client.render.ArkFxDraw;
import net.everla.projectc.arkofcosmos.homa.HomaRules;
import net.everla.projectc.arkofcosmos.homa.HomaVisualState;
import net.everla.projectc.arkofcosmos.util.AttackFrame;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** The Ark's blade clock, sprite/primitive passes and real particle simulation, with a staff silhouette. */
@Mod.EventBusSubscriber(modid=ArkOfCosmos.MOD_ID,value=Dist.CLIENT)
public final class HomaAttackVisuals {
    private static final String STAFF="item/homa_staff";
    private static final Map<Long,HomaVisualState> ACTIONS=new LinkedHashMap<>();
    private static final float[] GOLD=ArkEffects.rgb(255,208,112),AMBER=ArkEffects.rgb(194,114,38),
            FIRE=ArkEffects.rgb(255,80,20),RED=ArkEffects.rgb(133,19,36),IVORY=ArkEffects.rgb(255,240,195);
    private static final ArkEffects.CloudColors NORMAL=new ArkEffects.CloudColors(GOLD,AMBER,AMBER,GOLD,IVORY,GOLD,GOLD,5,0);
    private static final ArkEffects.CloudColors ACTIVE=new ArkEffects.CloudColors(FIRE,RED,RED,FIRE,IVORY,FIRE,FIRE,2,0);
    private static Object world;
    private static void world() {
        Object current=Minecraft.getInstance().level;
        if(world!=current) { world=current;ACTIONS.clear(); }
    }
    private static void stop(int owner) {
        ACTIONS.values().removeIf(s->s.owner==owner);
        ArkEffects.clearWeaponParticles(owner);
    }
    public static void receive(CompoundTag tag) {
        world();var mc=Minecraft.getInstance();if(mc.level==null||mc.player==null)return;
        String event=tag.getString("Event");
        if(event.equals("homa_nebula")) {
            ArkEffects.weaponNebula(tag.getInt("Owner"),vector(tag,""));return;
        }
        if(event.equals("homa_state")) {
            for(String key:List.of(HomaRules.ENERGY,HomaRules.SKILL,HomaRules.BURST))
                mc.player.getPersistentData().putInt(key,tag.getInt(key.equals(HomaRules.ENERGY)?"Energy":key.equals(HomaRules.SKILL)?"Skill":"Burst"));
            return;
        }
        int owner=tag.getInt("Owner");
        if(event.equals("homa_stop")) { stop(owner);return; }
        if(!event.equals("homa_attack"))return;
        ACTIONS.values().removeIf(s->s.owner==owner&&s.kind==9);
        long action=tag.getLong("Action");
        HomaVisualState state=ACTIONS.get(action);
        boolean created=state==null;
        if(created) {
            state=new HomaVisualState(owner,action,tag.getInt("Kind"),tag.getLong("StartTick"),tag.getInt("Duration"),
                    vector(tag,""),new AttackFrame(vector(tag,"F"),vector(tag,"R")),tag.getDouble("Radius"),tag.getBoolean("Fire"));
            ACTIONS.put(action,state);
            if(ACTIONS.size()>256)ACTIONS.remove(ACTIONS.keySet().iterator().next());
        }
        if(created&&state.kind==8)ArkEffects.weaponImpact(owner,state.at,state.frame,state.radius,state.fire?ACTIVE:NORMAL);
        if(state.kind==6)state.append(action,tag.getLong("SampleTick"),vector(tag,""),vector(tag,"End"),tag.getInt("Phase")==2);
        if(created&&state.fire)for(int i=0;i<6;i++) {
            Vec3 at=state.at.add(state.frame.direction(i*Math.PI/3).scale(Math.max(.3,state.radius*.7)));
            mc.level.addParticle(HomaContent.FIRE_BUTTERFLY.get(),at.x,at.y,at.z,0,.025,0);
        }
    }
    private static Vec3 vector(CompoundTag tag,String prefix) { return new Vec3(tag.getDouble(prefix+"X"),tag.getDouble(prefix+"Y"),tag.getDouble(prefix+"Z")); }

    /** Called inside ArkEffects' 60 Hz simulation, two blade samples per particle phase. */
    public static void tickPhase(double time) {
        world();var level=Minecraft.getInstance().level;if(level==null)return;
        Set<Integer> interrupted=new HashSet<>();
        for(HomaVisualState s:ACTIONS.values()) {
            var entity=level.getEntity(s.owner);
            if(!(entity instanceof LivingEntity owner)||!owner.isAlive()||!owner.getMainHandItem().is(HomaContent.HOMA_STAFF.get())) {
                if(entity!=null||time>s.start+2)interrupted.add(s.owner);
                continue;
            }
            s.timeout(time);
            if(s.kind==9)continue;
            s.advanceTo(time,sample->{
                if(s.kind==6||s.kind==1) {
                    // Needle emissions run at 60 Hz, while the weapon/trajectory retains six samples per tick.
                    if(Math.round((sample.time()-s.start)*6)%2!=0)return;
                    Vec3 velocity=s.frame.forward().scale(s.kind==6?(s.fire?7d:5d)/18:.2);
                    ArkEffects.weaponCloud(s.owner,s.frame,HomaVisualState.tip(sample,s.frame),velocity,0,
                            s.fire?.8:.5,false,1,s.fire?ACTIVE:NORMAL,true,1);
                } else {
                    double spatial=s.radius*16/(78*(s.swirl()?2.6:1.8));
                    double intensity=s.swirl()?ArkEffects.clamp(Math.sin((ArkCurves.swirl((float)sample.progress())-.2)*Math.PI)):.7;
                    ArkEffects.weaponCloud(s.owner,s.frame,s.origin(),owner.getDeltaMovement().scale(1d/6),sample.rotation(),sample.bladeScale()*spatial,
                            s.swirl(),intensity*(s.fire?1:.45),s.fire?ACTIVE:NORMAL,false,spatial);
                }
            });
        }
        interrupted.forEach(HomaAttackVisuals::stop);
        ACTIONS.values().removeIf(s->s.expired(time));
    }
    private static HomaVisualState action(LivingEntity owner,double time) {
        HomaVisualState result=null;
        for(HomaVisualState s:ACTIONS.values())if(s.owner==owner.getId()&&s.kind!=8&&!s.expired(time)
                &&(s.kind==6?s.recovery(time)<1:time<s.end())&&(result==null||s.action>result.action))result=s;
        return result;
    }
    public static boolean animating(LivingEntity owner) { world();return action(owner,owner.level().getGameTime()+Minecraft.getInstance().getFrameTime())!=null; }

    private static double spriteScale(double length) {
        int[] size=ArkFxDraw.size(STAFF);return length*16/Math.hypot(size[0],size[1]);
    }
    private static void staff(Vec3 at,AttackFrame frame,double angle,double length,float[] color,boolean solid) {
        int[] size=ArkFxDraw.size(STAFF);double scale=spriteScale(length);
        if(solid)ArkFxDraw.extrudedBlade(STAFF,at,frame,angle+Math.PI/4,scale,size[0]/2d,size[1]/2d,color,null);
        else ArkFxDraw.sprite(STAFF,at,frame,angle+Math.PI/4,scale,scale,size[0]/2d,size[1]/2d,color,ArkFxDraw.Blend.ALPHA);
    }
    /** One physical staff per owner. Residual action clouds and trails never draw another physical staff. */
    private static void weapon(LivingEntity owner,double time,float partial) {
        if(!owner.isAlive()||!owner.getMainHandItem().is(HomaContent.HOMA_STAFF.get()))return;
        HomaVisualState s=action(owner,time);if(s==null)return;
        AttackFrame view=AttackFrame.capture(owner);
        HomaVisualState.Sample sample=s.pose(time);
        AttackFrame frame=s.frame;
        Vec3 at=sample.center();double angle=sample.rotation(),length=sample.length();
        if(s.kind==9) {
            frame=new AttackFrame(new Vec3(0,-1,0),view.right());
            at=owner.getPosition(partial).add(0,.3,0).add(view.forward().multiply(1,0,1).scale(.65));
        } else if(s.kind==6) {
            Vec3 idle=owner.getPosition(partial).add(0,1.15,0).add(view.right().scale(.7));
            double recover=s.recovery(time);recover=recover*recover*(3-2*recover);
            at=at.lerp(idle,recover);length=length+(2.5-length)*recover;
            frame=new AttackFrame(s.frame.forward().lerp(new Vec3(0,1,0),recover).normalize(),s.frame.right());
        }
        staff(at,frame,angle,length,ArkEffects.WHITE,true);
    }
    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        world();var mc=Minecraft.getInstance();
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES||mc.level==null)return;
        ArkFxDraw.matrix=event.getPoseStack().last().pose();ArkFxDraw.camera=event.getCamera().getPosition();
        double time=mc.level.getGameTime()+event.getPartialTick();
        try {
            for(var owner:mc.level.players()) {
                ArkFxDraw.ownerView(owner.getId(),Vec3.ZERO);
                ArkFxDraw.batchSprites(()->weapon(owner,time,event.getPartialTick()));
            }
            for(HomaVisualState s:ACTIONS.values()) {
                if(s.kind==9)continue;
                ArkFxDraw.ownerView(s.owner,Vec3.ZERO);
                if(s.kind==6) {
                    float fade=(float)(1-s.recovery(time));
                    CalamityTrail.trail(s.trail(time),s.frame,event.getPoseStack(),s.fire?.35f:.25f,true,Vec3.ZERO,
                            event.getCamera().getPosition(),s.fire?FIRE:GOLD,s.fire?RED:AMBER,fade);
                }
                ArkFxDraw.batchSprites(()->draw(s,time));
            }
        } finally { ArkFxDraw.fadeEye=null; }
    }
    private static void draw(HomaVisualState s,double time) {
        HomaVisualState.Sample sample=s.pose(time);double t=sample.progress();
        if(s.kind==6||s.kind==1) {
            if(s.kind==6&&s.finished()&&time>=s.end()||t>=1)return;
            ArkEffects.needleHead(HomaVisualState.tip(sample,s.frame),s.frame,time/20,s.fire?.65:.45,s.fire?FIRE:GOLD);
            return;
        }
        if(t>=1)return;
        float[] color=s.fire?FIRE:GOLD;
        if((time-s.start)*6>10&&s.kind!=8) {
            var history=s.rotations(time);
            for(int i=1;i<history.size();i++) {
                var old=history.get(i);
                staff(old.center(),s.frame,old.rotation(),Math.max(.1,old.length()-.2*i/10),
                        ArkEffects.mul(ArkEffects.mix(color,IVORY,i/10d*.1),s.fire?.15:.05),false);
            }
        }
        if(s.swirl()) {
            double spatial=s.radius*32/(ArkFxDraw.size("circularsmearsmokey")[0]*3.5);
            ArkEffects.swirlSmear(s.origin(),s.frame,t,sample.rotation(),0,spatial,s.fire?RED:AMBER);
        } else {
            double spatial=s.radius*32/(ArkFxDraw.size("trientcircularsmear")[0]*1.8*2.3);
            double sourceRotation=Math.PI*3/8-Math.PI*3/4*ArkCurves.swing((float)t);
            ArkEffects.swingSmear(s.origin(),s.frame,t,sample.bladeScale()*spatial,color,sample.rotation()-sourceRotation);
        }
    }
    @Mod.EventBusSubscriber(modid=ArkOfCosmos.MOD_ID,value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        @SubscribeEvent public static void bars(RegisterItemDecorationsEvent e) {
            e.register(HomaContent.HOMA_STAFF.get(),(g,font,stack,x,y)->{
                var p=Minecraft.getInstance().player;if(p==null)return false;
                int shield=net.everla.projectc.arkofcosmos.homa.HomaShield.cooldown(p);
                if(shield>0) {g.fill(x+2,y+10,x+15,y+12,0xFF000000);g.fill(x+2,y+10,x+2+Math.min(13,Math.round(13f*shield/300)),y+11,0xFFAA66FF);}
                int burst=p.getPersistentData().getInt(HomaRules.BURST);
                int[] widths={Math.round(13f*p.getPersistentData().getInt(HomaRules.SKILL)/320),Math.round(13f*(burst>0?burst/300f:p.getPersistentData().getInt(HomaRules.ENERGY)/60f))};
                for(int i=0;i<2;i++) {
                    int row=y+12+i*2;g.fill(x+2,row,x+15,row+2,0xFF000000);
                    g.fill(x+2,row,x+2+Math.max(0,Math.min(13,widths[i])),row+1,i==0?0xFFFFFFFF:burst>0?0xFF888888:0xFFFF9A2E);
                }
                return false;
            });
        }
    }
    private HomaAttackVisuals() {}
}
