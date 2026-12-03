package net.everla.projectc.arkofcosmos.client.homa;

import net.everla.projectc.arkofcosmos.ArkOfCosmos;
import net.everla.projectc.arkofcosmos.homa.*;
import net.everla.projectc.arkofcosmos.client.render.*;
import net.everla.projectc.arkofcosmos.calamity.client.ArkEffects;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid=ArkOfCosmos.MOD_ID,value=Dist.CLIENT)
public final class HomaAstralClient {
    private static final float[] CYAN=ArkEffects.rgb(90,220,255),PURPLE=ArkEffects.rgb(160,70,245),EDGE=ArkEffects.rgb(225,155,255);
    @SubscribeEvent public static void render(RenderLevelStageEvent e) {
        var mc=Minecraft.getInstance();
        if(e.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES||mc.level==null)return;
        ArkFxDraw.matrix=e.getPoseStack().last().pose();ArkFxDraw.camera=e.getCamera().getPosition();
        var billboard=NativeSprites.billboard();
        try {for(var p:mc.level.players()) {
            if(!p.isAlive()||p.isInvisible()||p.isSpectator())continue;
            ArkFxDraw.ownerView(p.getId(),net.minecraft.world.phys.Vec3.ZERO);
            if(HomaAttacks.holding(p)) {
                var at=HomaCompanion.position(p,e.getPartialTick());double time=(p.tickCount+e.getPartialTick())/20d;
                ArkFxDraw.batchSprites(()->{
                    ArkFxDraw.centered("bloomcircle",at,billboard,0,.11,.11,ArkEffects.mul(CYAN,.35),ArkFxDraw.Blend.ADDITIVE);
                    ArkFxDraw.centered("old_one/orb",at,billboard,time*.3,.45,.45,CYAN,ArkFxDraw.Blend.ALPHA);
                    ArkFxDraw.centered("galaxia/bloomring",at,billboard,.35,.10,.025,ArkEffects.mul(CYAN,.8),ArkFxDraw.Blend.ADDITIVE);
                    ArkFxDraw.centered("sparkle",at,billboard,-time,.17,.17,ArkEffects.mul(ArkEffects.WHITE,.65),ArkFxDraw.Blend.ADDITIVE);
                });
            }
            if(HomaShield.active(p)&&ArkFxDraw.forcefieldShader!=null
                    &&!(p==mc.getCameraEntity()&&mc.options.getCameraType().isFirstPerson())) {
                ArkFxDraw.fadeEye=null;
                ArkFxDraw.forcefield(p.getPosition(e.getPartialTick()).add(0,p.getBbHeight()/2,0),billboard,1,1,.75f,
                        (p.tickCount+e.getPartialTick())/20f,HomaShield.flash(p)>0,1.4,PURPLE,EDGE);
            }
        }} finally {ArkFxDraw.fadeEye=null;}
    }
    @SubscribeEvent public static void overlay(RenderGuiEvent.Post e) {
        var mc=Minecraft.getInstance();var p=mc.player;
        if(p==null||mc.getCameraEntity()!=p||!mc.options.getCameraType().isFirstPerson()||mc.options.hideGui||!HomaShield.active(p)&&HomaShield.flash(p)<=0)return;
        int w=e.getGuiGraphics().guiWidth(),h=e.getGuiGraphics().guiHeight(),edge=Math.max(12,Math.min(w,h)/10);
        for(int i=0;i<edge;i++) {
            int alpha=(int)((HomaShield.flash(p)>0?100:65)*Math.pow(1-i/(double)edge,2)),color=alpha<<24|0x9A45EE;
            var g=e.getGuiGraphics();g.fill(i,i,w-i,i+1,color);g.fill(i,h-i-1,w-i,h-i,color);
            g.fill(i,i+1,i+1,h-i-1,color);g.fill(w-i-1,i+1,w-i,h-i-1,color);
        }
    }
    private HomaAstralClient() {}
}
