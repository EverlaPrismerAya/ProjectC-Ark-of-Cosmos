package net.everla.projectc.arkofcosmos.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.everla.projectc.arkofcosmos.ArkOfCosmos;
import net.everla.projectc.arkofcosmos.client.render.NativeSprites;
import net.everla.projectc.arkofcosmos.combat.*;
import net.everla.projectc.arkofcosmos.entity.ZenithEntity;
import net.everla.projectc.arkofcosmos.util.AttackFrame;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import static net.everla.projectc.arkofcosmos.entity.ElementsEntity.vector;

public final class ZenithRenderer extends EntityRenderer<ZenithEntity> {
    public ZenithRenderer(EntityRendererProvider.Context context){super(context);shadowRadius=0;}
    @Override public ResourceLocation getTextureLocation(ZenithEntity e){return NativeSprites.texture("item/zenith");}
    @Override public boolean shouldRender(ZenithEntity e,net.minecraft.client.renderer.culling.Frustum f,double x,double y,double z){return e.shouldRenderAtSqrDistance(e.distanceToSqr(x,y,z));}
    private static float[] tint(float[] rgb,double alpha){return new float[]{rgb[0],rgb[1],rgb[2],(float)alpha};}
    @Override public void render(ZenithEntity e,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        CompoundTag state=e.renderState(partial);double time=state.getDouble("Time"),opacity=ZenithMotion.opacity(time);
        if(opacity<=0)return;
        var appearance=ZenithSwordPool.select(state.getInt("Sequence"),state.getInt("Seed"));
        var frame=new AttackFrame(vector(state,"F"),vector(state,"R"));
        var draw=new NativeSprites.Draw(pose,buffers,e.position(),e.ownerId());
        var trail=state.getList("Trail",10);double width=43d/16;
        for(int i=0;i<trail.size()-1;i++) {
            var a=trail.getCompound(i);var b=trail.getCompound(i+1);
            double fade=1-ZenithMotion.clamp(i/(60*.98));
            double fadeNext=1-ZenithMotion.clamp((i+1)/(60*.98));
            draw.ribbon("fx/zenith_trail",vector(a,"Position"),vector(b,"Position"),
                    frame.direction(a.getDouble("Angle")).scale(width),frame.direction(b.getDouble("Angle")).scale(width),frame.normal(),
                    tint(appearance.color(),fade*opacity*.5),tint(appearance.color(),fadeNext*opacity*.5),i/60f,(i+1)/60f);
        }
        for(int i=14;i<trail.size();i+=15)if(ZenithMotion.historyActive(time,i)) {
            var old=trail.getCompound(i);
            sword(draw,appearance,vector(old,"Position"),frame,old.getDouble("Angle"),opacity*ZenithMotion.swordOpacity(time-i)*(1-i/60d)*.6);
        }
        sword(draw,appearance,vector(state,"Position"),frame,state.getDouble("Angle"),opacity*ZenithMotion.swordOpacity(time));
        // Terraria's crossed Extra_98 flare at the blade edge, in addition to free Dust 278 sparks.
        double flare=ZenithMotion.clamp((time-15)/15)*ZenithMotion.clamp((45-time)/15);
        double alpha=opacity*ZenithMotion.swordOpacity(time)*flare*.5;
        Vec3 tip=vector(state,"Position").add(frame.direction(state.getDouble("Angle")).scale(43d/16));
        for(int i=0;i<2;i++) {
            double angle=i*Math.PI/2,sy=(i==0?5:2)*flare;
            draw.sprite("fx/first_fractal_star",tip,NativeSprites.billboard(),angle,.5*flare,sy,36,36,tint(appearance.color(),alpha),true,false,15728880);
            draw.sprite("fx/first_fractal_star",tip,NativeSprites.billboard(),angle,.3*flare,sy*.6,36,36,new float[]{1,1,1,(float)alpha},true,false,15728880);
        }
    }
    private static void sword(NativeSprites.Draw draw,ZenithSwordPool.Appearance appearance,Vec3 at,AttackFrame frame,double angle,double alpha) {
        int layer=0;
        for(var sprite:appearance.layers())draw.atlas(sprite,at.add(frame.normal().scale(layer++*.001)),frame,angle+Math.PI/4,86d/16,new float[]{1,1,1,(float)alpha});
    }
    @Mod.EventBusSubscriber(modid=ArkOfCosmos.MOD_ID,value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        @SubscribeEvent public static void renderer(net.minecraftforge.client.event.EntityRenderersEvent.RegisterRenderers e){e.registerEntityRenderer(ArkOfCosmos.ZENITH_ATTACK.get(),ZenithRenderer::new);}
        @SubscribeEvent public static void setup(net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent e){
            e.enqueueWork(()->net.minecraft.client.renderer.item.ItemProperties.register(ArkOfCosmos.ZENITH.get(),ResourceLocation.fromNamespaceAndPath(ArkOfCosmos.MOD_ID,"active"),
                    (stack,level,entity,seed)->entity instanceof net.minecraft.world.entity.player.Player p&&ZenithCombat.active(p)?1:0));
        }
    }
}
