package net.everla.projectc.arkofcosmos.client;

import java.util.*;
import net.everla.projectc.arkofcosmos.ArkOfCosmos;
import net.everla.projectc.arkofcosmos.client.render.NativeSprites;
import net.everla.projectc.arkofcosmos.util.AttackFrame;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import static net.everla.projectc.arkofcosmos.entity.ElementsEntity.vector;

/** Source SparkleParticle, AltSparkParticle, LineParticle and no-gravity hit dust, at 60 Hz. */
@Mod.EventBusSubscriber(modid=ArkOfCosmos.MOD_ID,value=Dist.CLIENT)
public final class MurasamaParticles {
    private MurasamaParticles(){}
    private static final Random RANDOM=new Random();
    private static final List<Particle> LIVE=new ArrayList<>();
    private static Object world;
    private static final float[] WHITE={1,1,1,1},RED={1,0,0,1};
    private static final class Particle {
        int kind,age,life,owner,dust;String texture;Vec3 at,previous,velocity;AttackFrame plane;
        double scale,oldScale,rotation;float[] color;double bloom;
    }
    private static double random(double min,double max){return min+RANDOM.nextDouble()*(max-min);}
    private static float[] rgb(int r,int g,int b){return new float[]{r/255f,g/255f,b/255f,1};}
    private static float[] fade(float[] c,double alpha){return new float[]{c[0],c[1],c[2],(float)alpha};}
    private static Vec3 disk(AttackFrame plane,double x,double y){double a=random(0,Math.PI*2),r=Math.sqrt(random(0,1));return plane.forward().scale(Math.cos(a)*r*x).add(plane.right().scale(Math.sin(a)*r*y));}
    private static void add(int kind,CompoundTag s,Vec3 at,Vec3 velocity,double scale,int life,float[] color,double bloom,int dust){
        var p=new Particle();p.kind=kind;p.at=p.previous=at;p.velocity=velocity;p.scale=p.oldScale=scale;p.life=life;p.color=color;p.bloom=bloom;p.dust=dust;
        p.plane=new AttackFrame(vector(s,"F"),vector(s,"R"));p.owner=s.getInt("Owner");p.rotation=random(0,Math.PI*2);
        p.texture=kind==1?"fx/murasama_spark":kind==2?"fx/murasama_line":dust==182?"fx/calamitas_dust_182":"fx/murasama_dust_"+dust+"_"+RANDOM.nextInt(3);
        LIVE.add(p);
    }
    public static void receive(CompoundTag s){
        var level=Minecraft.getInstance().level;if(level==null)return;if(world!=level){LIVE.clear();world=level;}
        boolean big=s.getInt("Frame")==6;int hits=s.getInt("Hits");var plane=new AttackFrame(vector(s,"F"),vector(s,"R"));
        Vec3 center=vector(s,"Target");double width=s.getFloat("Width"),height=s.getFloat("Height");
        for(int i=0;i<3;i++){
            float[] color=big?(RANDOM.nextInt(3)==0?rgb(240,128,128):WHITE):(RANDOM.nextInt(4)==0?rgb(240,128,128):rgb(220,20,60));double scale=random(1,1.75);
            if(big)add(0,s,center.add(disk(plane,width*.75,height*.75)),Vec3.ZERO,scale*1.2,8,WHITE,4.5,0);
            add(0,s,center.add(disk(plane,width*.75,height*.75)),Vec3.ZERO,scale,8,color,2.5,0);
        }
        double angle=s.getInt("Frame")==0?-.45:s.getInt("Frame")==10?.45:0;
        int count=Math.max(0,big?18-hits*3:5-hits*2);
        for(int i=0;i<count;i++){
            Vec3 velocity=plane.direction(angle+random(-.35,.35)).scale(24d/48*random(.5,1.8));int life=23+RANDOM.nextInt(12);double scale=random(.95,1.8);
            float[] color=big?(RANDOM.nextInt(3)==0?RED:rgb(205,92,92)):(RANDOM.nextBoolean()?RED:rgb(178,34,34));
            boolean spark=RANDOM.nextBoolean();
            // The source line branch tests frame 7; damage only occurs on 10/0/6, so its factor stays .65.
            add(spark?1:2,s,center.add(disk(plane,width*.5,height*.5)).add(plane.forward().scale(24*1.2/48)),velocity.scale(spark&&big?1:.65),
                scale*(spark&&big?1.4:1),(int)(life*(spark&&big?1.2:1)),spark?color:(RANDOM.nextBoolean()?RED:rgb(178,34,34)),0,0);
        }
        count=Math.max(0,big?25-hits*3:12-hits*2);
        for(int i=0;i<=count;i++){
            int type=RANDOM.nextInt(3)==0?182:RANDOM.nextBoolean()?(big?309:296):90;
            add(3,s,center.add(disk(plane,width*.5,height*.5)),plane.direction(angle+random(-.55,.55)).scale(24d/48*random(.3,1.1)),random(.9,2.4),120,WHITE,0,type);
        }
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e){
        if(e.phase!=TickEvent.Phase.END)return;var mc=Minecraft.getInstance();if(mc.level!=world){world=mc.level;LIVE.clear();}if(mc.isPaused())return;
        for(var it=LIVE.iterator();it.hasNext();){var p=it.next();p.previous=p.at;p.oldScale=p.scale;
            for(int sub=0;sub<3;sub++){
                p.at=p.at.add(p.velocity);p.age++;
                if(p.kind==0)p.velocity=p.velocity.scale(.95);
                else if(p.kind<3){p.velocity=p.velocity.scale(.95);p.scale*=.95;}
                else {
                    if(p.dust==309)p.scale*=.97;
                    p.velocity=p.velocity.multiply(.99,1,.99);p.rotation+=p.velocity.dot(p.plane.forward())*48;
                    if(p.dust==182)p.rotation+=1;
                    p.scale-=.01;p.velocity=p.velocity.scale(.92);p.scale-=.04;
                }
            }
            if(p.age>=p.life||p.scale<.1)it.remove();
        }
    }
    @SubscribeEvent public static void render(RenderLevelStageEvent e){
        if(e.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES||LIVE.isEmpty())return;
        var buffers=Minecraft.getInstance().renderBuffers().bufferSource();var face=NativeSprites.billboard();double partial=e.getPartialTick();
        for(var p:LIVE){
            var draw=new NativeSprites.Draw(e.getPoseStack(),buffers,e.getCamera().getPosition(),p.owner);Vec3 at=p.previous.lerp(p.at,partial);
            double scale=(p.oldScale+(p.scale-p.oldScale)*partial)/3,progress=Math.min(1,(p.age-3+partial*3)/(double)p.life);
            if(p.kind==0){
                double alpha=Math.max(0,Math.sin(progress*Math.PI));double ratio=(double)NativeSprites.height("fx/murasama_sparkle")/NativeSprites.height("fx/bloomcircle");
                draw.centered("fx/bloomcircle",at,face,0,scale*p.bloom*ratio,scale*p.bloom*ratio,fade(RED,alpha*.5),true);
                draw.centered("fx/murasama_sparkle",at,face,p.rotation+Math.PI/4,scale*.75,scale*.75,fade(p.color,alpha*.5),true);
                draw.centered("fx/murasama_sparkle",at,face,p.rotation,scale,scale,fade(p.color,alpha),true);
            }else if(p.kind<3){
                double rotation=face.angle(p.velocity)+Math.PI/2,alpha=1-Math.pow(progress,3);
                draw.centered(p.texture,at,face,rotation,scale*.5,scale*1.6,fade(p.color,alpha),p.kind==2);
                draw.centered(p.texture,at,face,rotation,scale*.5*.45,scale*1.6,fade(p.color,alpha),p.kind==2);
            }else draw.centered(p.texture,at,face,p.rotation,scale,scale,WHITE,true);
        }
        buffers.endBatch();
    }
}
