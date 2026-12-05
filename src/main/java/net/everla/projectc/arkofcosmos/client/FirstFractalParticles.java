package net.everla.projectc.arkofcosmos.client;

import java.util.*;
import net.everla.projectc.arkofcosmos.ArkOfCosmos;
import net.everla.projectc.arkofcosmos.entity.FirstFractalEntity;
import net.everla.projectc.arkofcosmos.entity.ZenithEntity;
import net.everla.projectc.arkofcosmos.util.AttackFrame;
import net.everla.projectc.arkofcosmos.client.render.NativeSprites;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import static net.everla.projectc.arkofcosmos.entity.ElementsEntity.vector;

/** Source Dust 278; independent lifetime so particles survive the sword's removal. */
@Mod.EventBusSubscriber(modid=ArkOfCosmos.MOD_ID,value=Dist.CLIENT)
public final class FirstFractalParticles {
    private FirstFractalParticles(){}
    private static final Random RANDOM=new Random();
    private static final Map<UUID,Integer> SEEN=new HashMap<>();
    private static final List<Dust> LIVE=new ArrayList<>();
    private static Object world;
    private static final class Dust {
        Vec3 at,previous,velocity;double scale=.7,oldScale=.7,rotation,oldRotation,fadeIn;int variant,owner;float[] color;
    }
    private static void zenithDust(CompoundTag s,CompoundTag sample) {
        double time=sample.getDouble("Time");if(time>=60)return;
        var frame=new AttackFrame(vector(s,"F"),vector(s,"R"));double angle=sample.getDouble("Angle");
        float[] color=ZenithSwordPool.select(s.getInt("Sequence"),s.getInt("Seed")).color();
        double progress=time/60;
        int attempts=Math.max(1,(int)((1+(int)(s.getDouble("Distance")*16/100))*Math.min(1,progress*2)*Math.min(1,(1-progress)*2)));
        for(int attempt=0;attempt<attempts;attempt++)if(RANDOM.nextInt(9)==0) {
            Vec3 at=vector(sample,"Position").add(frame.direction(angle).scale(43d/16*(.5+RANDOM.nextDouble()*.5)));
            int count=1+RANDOM.nextInt(3);
            for(int i=0;i<count;i++) {
                var p=new Dust();p.at=p.previous=at;p.owner=s.getInt("Owner");p.variant=RANDOM.nextInt(3);
                p.scale=p.oldScale=.4;p.fadeIn=.4+RANDOM.nextDouble()*.3;
                p.velocity=frame.direction(angle+Math.PI/2*s.getInt("DustDirection")).scale((3+RANDOM.nextDouble()*4)/16)
                        .add(frame.forward().scale((RANDOM.nextInt(41)-20)*.1/32)).add(frame.right().scale((RANDOM.nextInt(41)-20)*.1/32));
                p.color=new float[]{color[0],color[1],color[2],1};float whiten=RANDOM.nextFloat()*.3f;
                for(int c=0;c<3;c++)p.color[c]+=(1-p.color[c])*whiten;
                LIVE.add(p);
            }
        }
    }
    private static void emit(CompoundTag s){
        var p=new Dust();p.at=p.previous=vector(s,"Position");p.owner=s.getInt("Owner");p.variant=RANDOM.nextInt(3);
        // The source random drift is spread spatially at the same speed magnitude.
        double vx=(RANDOM.nextInt(41)-20)*.1,vy=(RANDOM.nextInt(41)-20)*.1;
        double z=RANDOM.nextDouble()*2-1,angle=RANDOM.nextDouble()*Math.PI*2,r=Math.sqrt(1-z*z);
        p.velocity=new Vec3(r*Math.cos(angle),z,r*Math.sin(angle)).scale(Math.hypot(vx,vy)/32).add(vector(s,"Velocity").scale(2));
        p.color=FirstFractalRenderer.color(s.getFloat("Hue"),1);float whiten=RANDOM.nextFloat()*.3f;
        for(int i=0;i<3;i++)p.color[i]+=(1-p.color[i])*whiten;
        LIVE.add(p);
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e){
        if(e.phase!=TickEvent.Phase.END)return;var level=Minecraft.getInstance().level;
        if(level!=world){world=level;LIVE.clear();SEEN.clear();}if(level==null)return;
        for(var it=LIVE.iterator();it.hasNext();){
            var p=it.next();p.previous=p.at;p.oldScale=p.scale;p.oldRotation=p.rotation;
            for(int source=0;source<3;source++){
                p.at=p.at.add(p.velocity);p.velocity=p.velocity.multiply(.99,1,.99);
                // Common Dust.UpdateDust rotation and fade before the type-specific tail.
                p.rotation+=p.velocity.x*8;
                if(p.fadeIn>0){p.scale+=.03;if(p.scale>p.fadeIn)p.fadeIn=0;}else p.scale-=.01;
                p.velocity=p.velocity.scale(.93);if(p.fadeIn==0)p.scale+=.0025;
            }
            if(p.scale<.1)it.remove();
        }
        Set<UUID> active=new HashSet<>();
        for(var entity:level.entitiesForRendering())if(entity instanceof FirstFractalEntity sword){
            active.add(sword.getUUID());int seen=SEEN.getOrDefault(sword.getUUID(),-1);var s=sword.view();
            var samples=s.getList("Samples",10);
            for(int i=0;i<samples.size();i++){var sample=samples.getCompound(i);if(sample.getInt("Age")>seen&&sample.getBoolean("Dust"))emit(sample);}
            SEEN.put(sword.getUUID(),s.getInt("Age"));
        }else if(entity instanceof ZenithEntity sword){
            active.add(sword.getUUID());int seen=SEEN.getOrDefault(sword.getUUID(),-1);var s=sword.view();
            var samples=s.getList("Samples",10);
            for(int i=0;i<samples.size();i++){var sample=samples.getCompound(i);if(sample.getInt("Step")>seen)zenithDust(s,sample);}
            SEEN.put(sword.getUUID(),s.getInt("Step"));
        }
        SEEN.keySet().retainAll(active);
    }
    @SubscribeEvent public static void render(RenderLevelStageEvent e){
        if(e.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES||LIVE.isEmpty())return;
        var buffers=Minecraft.getInstance().renderBuffers().bufferSource();var frame=NativeSprites.billboard();
        float partial=e.getPartialTick();
        for(var p:LIVE){
            var draw=new NativeSprites.Draw(e.getPoseStack(),buffers,e.getCamera().getPosition(),p.owner);
            double scale=p.oldScale+(p.scale-p.oldScale)*partial;
            // Source GetAlpha uses alpha=25 with bright RGB, represented as an additive native draw.
            draw.region("fx/first_fractal_dust",p.previous.lerp(p.at,partial),frame,p.oldRotation+(p.rotation-p.oldRotation)*partial,scale,4,4,p.color,0,p.variant*10,8,8,true,15728880);
        }
        buffers.endBatch();
    }
}
