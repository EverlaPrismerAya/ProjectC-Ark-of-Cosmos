package net.everla.projectc.arkofcosmos.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.everla.projectc.arkofcosmos.ArkOfCosmos;
import net.everla.projectc.arkofcosmos.combat.MurasamaMotion;
import net.everla.projectc.arkofcosmos.client.render.NativeSprites;
import net.everla.projectc.arkofcosmos.entity.MurasamaEntity;
import net.everla.projectc.arkofcosmos.util.AttackFrame;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import static net.everla.projectc.arkofcosmos.entity.ElementsEntity.vector;

public final class MurasamaRenderer extends EntityRenderer<MurasamaEntity> {
    public static boolean unlocked;
    private static final java.util.Map<java.util.UUID,Boolean> UNLOCKED=new java.util.HashMap<>();
    public static void unlock(net.minecraft.nbt.CompoundTag data){
        if(!data.hasUUID("Player"))return;
        var id=data.getUUID("Player");boolean value=data.getBoolean("Unlocked");UNLOCKED.put(id,value);
        var player=net.minecraft.client.Minecraft.getInstance().player;
        if(player!=null&&player.getUUID().equals(id))unlocked=value;
    }
    public MurasamaRenderer(EntityRendererProvider.Context context){super(context);shadowRadius=0;}
    @Override public ResourceLocation getTextureLocation(MurasamaEntity e){return NativeSprites.texture("fx/murasama_slash");}
    @Override public boolean shouldRender(MurasamaEntity e,net.minecraft.client.renderer.culling.Frustum f,double x,double y,double z){return e.shouldRenderAtSqrDistance(e.distanceToSqr(x,y,z));}
    @Override public void render(MurasamaEntity e,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        var s=e.view();if(s.isEmpty()||!s.contains("Reach"))return;
        var frame=new AttackFrame(vector(s,"F"),vector(s,"R"));
        double reach=s.getDouble("Reach"),scale=16/MurasamaMotion.PIXELS_PER_BLOCK*reach;
        // Keep sprite size and offset aligned with the server hit plane.
        var at=vector(s,"Position").add(frame.forward().scale(24*.3/MurasamaMotion.PIXELS_PER_BLOCK*reach)).subtract(frame.right().scale(32/MurasamaMotion.PIXELS_PER_BLOCK*reach));
        var draw=new NativeSprites.Draw(pose,buffers,e.position(),e.ownerId());
        draw.region("fx/murasama_slash",at,frame,0,scale,scale,
            192,135,new float[]{1,1,1,1},0,s.getInt("Frame")*270,384,270,false,15728880,true);
        // Two additive emissive passes brighten the red trail without depending on world light.
        for(int glow=0;glow<2;glow++)draw.region("fx/murasama_slash",at,frame,0,scale,scale,
            192,135,new float[]{1,.45f,.45f,.85f},0,s.getInt("Frame")*270,384,270,true,15728880,true);
    }
    @Mod.EventBusSubscriber(modid=ArkOfCosmos.MOD_ID,value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.MOD)
    public static final class MurasamaRegistration {
        @SubscribeEvent public static void renderer(net.minecraftforge.client.event.EntityRenderersEvent.RegisterRenderers e){e.registerEntityRenderer(ArkOfCosmos.MURASAMA_ATTACK.get(),MurasamaRenderer::new);}
        @SubscribeEvent public static void setup(net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent e){e.enqueueWork(()->{
            net.minecraft.client.renderer.item.ItemProperties.register(ArkOfCosmos.MURASAMA.get(),ResourceLocation.fromNamespaceAndPath(ArkOfCosmos.MOD_ID,"unlocked"),(stack,level,entity,seed)->(entity==null?unlocked:UNLOCKED.getOrDefault(entity.getUUID(),false))?1:0);
            net.minecraft.client.renderer.item.ItemProperties.register(ArkOfCosmos.MURASAMA.get(),ResourceLocation.fromNamespaceAndPath(ArkOfCosmos.MOD_ID,"active"),
                (stack,level,entity,seed)->entity!=null&&entity.level().getEntitiesOfClass(MurasamaEntity.class,entity.getBoundingBox().inflate(16),a->a.ownerId()==entity.getId()).size()>0?1:0);
        });}
    }
    @Mod.EventBusSubscriber(modid=ArkOfCosmos.MOD_ID,value=Dist.CLIENT)
    public static final class MurasamaConnection {
        @SubscribeEvent public static void logout(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut e){unlocked=false;UNLOCKED.clear();}
    }
}
