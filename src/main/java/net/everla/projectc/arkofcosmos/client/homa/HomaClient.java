package net.everla.projectc.arkofcosmos.client.homa;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.systems.RenderSystem;
import org.lwjgl.opengl.GL11;
import net.everla.projectc.arkofcosmos.*;
import net.everla.projectc.arkofcosmos.client.render.NativeSprites;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = ArkOfCosmos.MOD_ID, value = Dist.CLIENT)
public final class HomaClient {
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        var mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.level == null || mc.player == null || mc.isPaused()) return;
        for (var entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || !living.isAlive() || living.distanceToSqr(mc.player) > 32 * 32
                    || (living.tickCount + living.getId()) % 4 != 0) continue;
            boolean active = living.hasEffect(HomaContent.HOMA_ACTIVE.get());
            boolean blossom = living.hasEffect(HomaContent.BLOOD_BLOSSOM.get());
            if (!active && !blossom) continue;
            double angle = living.tickCount * .16 + living.getId(), radius = living.getBbWidth() * .65 + .15;
            for (int i = 0; i < 2; i++) {
                double a = angle + i * Math.PI;
                mc.level.addParticle(active && i == 0 ? HomaContent.GOLD_BUTTERFLY.get() : HomaContent.FIRE_BUTTERFLY.get(),
                        living.getX() + Math.cos(a) * radius,
                        living.getY() + living.getBbHeight() * (.35 + .25 * Math.sin(a * .5)),
                        living.getZ() + Math.sin(a) * radius, -Math.sin(a) * .015, .006, Math.cos(a) * .015);
            }
        }
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        var mc = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || mc.level == null || mc.player == null) return;
        var targets = mc.level.getEntitiesOfClass(LivingEntity.class, mc.player.getBoundingBox().inflate(10),
                entity -> entity != mc.player && entity.isAlive() && entity.distanceToSqr(mc.player) <= 100
                        && entity.hasEffect(HomaContent.BLOOD_BLOSSOM.get()));
        targets.sort(java.util.Comparator.comparingDouble(entity -> entity.distanceToSqr(mc.player)));
        if (targets.isEmpty()) return;
        var buffers = mc.renderBuffers().bufferSource();
        var frame = NativeSprites.billboard();
        for (var entity : targets.subList(0, Math.min(10, targets.size()))) {
            Vec3 at = entity.getBoundingBox().getCenter()
                    .add(entity.getPosition(event.getPartialTick()).subtract(entity.position()));
            double rotation = (entity.tickCount + event.getPartialTick()) * .025;
            var draw = new NativeSprites.Draw(event.getPoseStack(), ignored -> buffers.getBuffer(MarkerLayer.TYPE), event.getCamera().getPosition(), -1);
            draw.centered("particle/blood_blossom", at, frame, rotation, .8, .8, new float[]{1, 1, 1, 1}, false);
        }
        boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        RenderSystem.disableDepthTest();
        try {
            buffers.endBatch(MarkerLayer.TYPE);
        } finally {
            if (depth) RenderSystem.enableDepthTest();
        }
    }

    /** Emissive overlay: the marked entity cannot hide its own blossom. */
    private static final class MarkerLayer extends RenderType {
        private static final RenderType TYPE = create("homa_blossom", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, true,
                CompositeState.builder().setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                        .setTextureState(new TextureStateShard(NativeSprites.texture("particle/blood_blossom"), false, false))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY).setCullState(NO_CULL)
                        .setDepthTestState(NO_DEPTH_TEST).setWriteMaskState(COLOR_WRITE).createCompositeState(false));
        private MarkerLayer() { super("homa_blossom", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, true, () -> {}, () -> {}); }
    }

    @Mod.EventBusSubscriber(modid = ArkOfCosmos.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Providers {
        @SubscribeEvent public static void register(RegisterParticleProvidersEvent event) {
            event.registerSpriteSet(HomaContent.FIRE_BUTTERFLY.get(), sprites -> new HomaButterflyParticle.Provider(sprites, false));
            event.registerSpriteSet(HomaContent.GOLD_BUTTERFLY.get(), sprites -> new HomaButterflyParticle.Provider(sprites, true));
            event.registerSpecial(HomaContent.SPIRIT_SOOTHER.get(), (type, level, x, y, z, vx, vy, vz) -> new HomaBurstParticle(level, x, y, z));
        }
    }
    private HomaClient() {}
}
