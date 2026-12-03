package net.everla.projectc.arkofcosmos.client.render;

import net.everla.projectc.arkofcosmos.ArkOfCosmos;
import net.everla.projectc.arkofcosmos.util.AttackFrame;
import com.google.common.collect.ImmutableMap;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** XNA sprite/primitive semantics, including the original third texture coordinate. */
public final class ArkFxDraw {
    public static float[] rgba(float r, float g, float b, float a) { return new float[]{r,g,b,a}; }
    public static final VertexFormatElement UV3 = new VertexFormatElement(0, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.UV, 3);
    public static final VertexFormat FORMAT = new VertexFormat(ImmutableMap.of("Position", DefaultVertexFormat.ELEMENT_POSITION,
            "Color", DefaultVertexFormat.ELEMENT_COLOR, "UV0", UV3));
    public static ShaderInstance fracturedShader, witchFlamesShader, satsukiRefractionShader, satsukiDeathShader;
    public static ShaderInstance arenaMetaballShader, rancorShader, riftShader;
    public static ShaderInstance spriteShader, trailShader, tintShader, moonShader, forcefieldShader, jujutsuShader, primitiveShader, whiteSpriteShader, hellBallShader;
    /** Immutable per-draw BasicTint parameters, also captured by deferred Oculus draws. */
    public record Tint(float red, float green, float blue, float opacity) {}
    public static final Map<String, int[]> sizes = new HashMap<>();
    public static Matrix4f matrix;
    public static Vec3 camera;
    // Coordinates match the current draw call (world coordinates for particles, entity local otherwise).
    public static Vec3 fadeEye;
    public static void ownerView(int owner, Vec3 origin) {
        Minecraft mc = Minecraft.getInstance();
        fadeEye = mc.player != null && ownerFirstPerson(owner, mc.player.getId(),
                mc.options.getCameraType().isFirstPerson(), mc.getCameraEntity() == mc.player)
                ? mc.gameRenderer.getMainCamera().getPosition().subtract(origin) : null;
    }
    public static boolean ownerFirstPerson(int owner, int viewer, boolean firstPerson, boolean playerCamera) {
        return owner >= 0 && owner == viewer && firstPerson && playerCamera;
    }
    public static double nearOpacity(double distance) {
        double t = Math.max(0, Math.min(1, (distance - .5) / 2.5));
        return .12 + .88 * t * t * (3 - 2 * t);
    }
    // This owner-only visibility cap is intentionally different from ordinary nearOpacity.
    static double clearOwnerOpacity(double distance,double cosine){
        double t=Math.max(0,Math.min(1,(distance-1.5)/2.5));
        double outside=Math.max(0,Math.min(1,(Math.cos(Math.toRadians(12))-cosine)/(Math.cos(Math.toRadians(12))-Math.cos(Math.toRadians(28)))));
        double fade=t*t*(3-2*t);
        return .12+.23*fade*outside*outside*(3-2*outside);
    }
    public static double opacityAt(Vec3 point) { return fadeEye == null ? 1 : nearOpacity(point.distanceTo(fadeEye)); }
    public enum Blend { ALPHA, NONPREMULTIPLIED, ADDITIVE }
    private static Blend activeBlend=Blend.ALPHA;
    private static boolean batchingSprites;
    private static List<Runnable> spriteCommands;
    private static SpriteBatchKey spriteBatchKey;
    private record SpriteBatchKey(String name, Blend blend, Tint tint, Matrix4f matrix, Vec3 camera, Vec3 eye) {
        boolean matches(String name, Blend blend, Tint tint) {
            return this.name.equals(name) && this.blend == blend && Objects.equals(this.tint, tint)
                    && matrix.equals(ArkFxDraw.matrix) && camera.equals(ArkFxDraw.camera)
                    && Objects.equals(eye, fadeEye);
        }
    }

    /** One entity, original order. Collect before deferring so random animation is sampled at the original time. */
    public static void batchSprites(Runnable draw) {
        if (batchingSprites || spriteCommands != null) throw new IllegalStateException("Nested sprite batch");
        if (!OculusShaderCompat.shaderPackActive()) {
            runSpriteBatch(draw);
            return;
        }
        List<Runnable> commands = new ArrayList<>();
        spriteCommands = commands;
        try { draw.run(); }
        finally { spriteCommands = null; }
        if (commands.isEmpty()) return;
        Runnable replay = () -> runSpriteBatch(() -> commands.forEach(Runnable::run));
        if (!OculusShaderCompat.defer(replay)) replay.run();
    }

    private static void runSpriteBatch(Runnable draw) {
        batchingSprites = true;
        try { draw.run(); }
        finally {
            try { flushSprites(); }
            finally { batchingSprites = false; }
        }
    }

    private static void flushSprites() {
        if (spriteBatchKey == null) return;
        spriteBatchKey = null;
        try { BufferUploader.drawWithShader(Tesselator.getInstance().getBuilder().end()); }
        finally { end(); }
    }

    public static void register(RegisterShadersEvent event) throws IOException {
        event.registerShader(shader(event,"satsuki_refraction"), shader -> satsukiRefractionShader=shader);
        event.registerShader(shader(event,"satsuki_death"), shader -> satsukiDeathShader=shader);
        event.registerShader(shader(event,"fx_sprite"), shader -> spriteShader = shader);
        event.registerShader(shader(event,"fx_primitive"), shader -> primitiveShader = shader);
        event.registerShader(shader(event,"fx_white_sprite"), shader -> whiteSpriteShader = shader);
        riftShader=null;
        try { event.registerShader(shader(event,"threadripper_rift"), shader -> riftShader=shader); }
        catch(IOException error){com.mojang.logging.LogUtils.getLogger().warn("Threadripper rift shader unavailable; using cut lines",error);}
        event.registerShader(shader(event,"calamitas_hell_ball"), shader -> hellBallShader = shader);
        event.registerShader(shader(event,"calamitas_arena_metaball"), shader -> arenaMetaballShader = shader);
        event.registerShader(shader(event,"rancor"), shader -> rancorShader=shader);
        event.registerShader(shader(event,"fractured_sprite"), shader -> fracturedShader = shader);
        event.registerShader(shader(event,"fx_trail"), shader -> trailShader = shader);
        event.registerShader(shader(event,"galaxia_tint"), shader -> tintShader = shader);
        event.registerShader(shader(event,"mahou_jujutsu"), shader -> jujutsuShader = shader);
        event.registerShader(shader(event,"mahou_moon"), shader -> moonShader = shader);
        event.registerShader(shader(event,"mahou_forcefield"), shader -> forcefieldShader = shader);
        witchFlamesShader=null;
        try{event.registerShader(shader(event,"witch_flames"),value->witchFlamesShader=value);}
        catch(IOException error){com.mojang.logging.LogUtils.getLogger().warn("Witch flames shader unavailable; using flame particles",error);}
        SpriteImages.clear();
    }
    private static ShaderInstance shader(RegisterShadersEvent event,String name)throws IOException{
        return new ShaderInstance(event.getResourceProvider(),id(name),FORMAT){
            @Override public void apply(){
                super.apply();
                // ShaderInstance.apply applies its JSON BlendMode after begin(). Restore XNA's actual pass here.
                RenderSystem.enableBlend();
                RenderSystem.blendEquation(org.lwjgl.opengl.GL14.GL_FUNC_ADD);
                RenderSystem.blendFunc(activeBlend==Blend.ALPHA?GlStateManager.SourceFactor.ONE:GlStateManager.SourceFactor.SRC_ALPHA,
                        activeBlend==Blend.ADDITIVE?GlStateManager.DestFactor.ONE:GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            }
        };
    }
    public static ResourceLocation id(String name) { return ResourceLocation.fromNamespaceAndPath(ArkOfCosmos.MOD_ID, name); }
    public static ResourceLocation texture(String name) { return id("textures/" + ((name.startsWith("fx/") || name.startsWith("galaxia/") || name.startsWith("old_one/") || name.startsWith("elements/") || name.startsWith("item/") || name.startsWith("entity/") || name.startsWith("misc/")) ? name : "fx/" + name) + ".png"); }
    public static int[] size(String name) {
        return sizes.computeIfAbsent(name, key -> SpriteImages.get(texture(key)).size());
    }

    public static void begin(String texture, Blend blend, boolean trail) {
        begin(texture, blend, trail, null);
    }
    private static void begin(String texture, Blend blend, boolean trail, Tint tint) {
        flushSprites();
        activeBlend=blend;
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        if (blend == Blend.ALPHA) RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        else RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA,
                blend == Blend.ADDITIVE ? GlStateManager.DestFactor.ONE : GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        ShaderInstance shader = tint != null ? tintShader : trail ? trailShader : spriteShader;
        if (tint != null && shader != null) {
            shader.safeGetUniform("uColor").set(tint.red, tint.green, tint.blue);
            shader.safeGetUniform("uOpacity").set(tint.opacity);
        }
        if (shader != null) {
            shader.safeGetUniform("AlphaCutoff").set(0f);
            shader.safeGetUniform("NearFade").set(fadeEye == null ? 0f : 1f);
            shader.safeGetUniform("FadePremultiplied").set(blend == Blend.ALPHA ? 1f : 0f);
            Vec3 eye=fadeEye==null?Vec3.ZERO:fadeEye.subtract(camera);
            shader.safeGetUniform("FadeEye").set((float)eye.x,(float)eye.y,(float)eye.z);
        }
        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderTexture(0, texture(texture));
        // GeneralParticleHandler uses PointClamp. Primitive textures use the original linear clamp.
        var image=Minecraft.getInstance().getTextureManager().getTexture(texture(texture));
        image.setFilter(trail,false);
        RenderSystem.activeTexture(org.lwjgl.opengl.GL13.GL_TEXTURE0);image.bind();
        RenderSystem.texParameter(org.lwjgl.opengl.GL11.GL_TEXTURE_2D,org.lwjgl.opengl.GL11.GL_TEXTURE_WRAP_S,org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE);
        RenderSystem.texParameter(org.lwjgl.opengl.GL11.GL_TEXTURE_2D,org.lwjgl.opengl.GL11.GL_TEXTURE_WRAP_T,org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE);
        if (shader == trailShader && trailShader != null && trailShader.getUniform("uTime") != null)
            trailShader.getUniform("uTime").set(time());
    }
    public static void end() {
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    /** Procedural lunar corona/gravity front. Uses the same deferred world/depth path as weapon FX. */
    public static void moon(Vec3 at, AttackFrame frame, double radius, float opacity, float time, boolean crescent) {
        if(radius<=0||opacity<=0)return;
        if(OculusShaderCompat.defer(()->moon(at,frame,radius,opacity,time,crescent)))return;
        begin("galaxia/hollowcirclesoftedge",Blend.ADDITIVE,false);
        try {
            moonShader.safeGetUniform("uTime").set(time);
            RenderSystem.setShader(()->moonShader);
            BufferBuilder buffer=Tesselator.getInstance().getBuilder();buffer.begin(VertexFormat.Mode.QUADS,FORMAT);
            Vec3 x=frame.forward().scale(radius),y=frame.right().scale(radius);float[] color={1,1,1,opacity};float mode=crescent?1:0;
            vertex(buffer,at.subtract(x).subtract(y),color,0,0,mode);
            vertex(buffer,at.subtract(x).add(y),color,0,1,mode);
            vertex(buffer,at.add(x).add(y),color,1,1,mode);
            vertex(buffer,at.add(x).subtract(y),color,1,0,mode);
            BufferUploader.drawWithShader(buffer.end());
        } finally {end();}
    }
    /** Original procedural red/blue/purple, spiral and eight-handled wheel shader. */
    public static void jujutsu(Vec3 at,AttackFrame frame,double radius,float opacity,float time,int mode){
        if(radius<=0||opacity<=0)return;
        if(OculusShaderCompat.defer(()->jujutsu(at,frame,radius,opacity,time,mode)))return;
        begin("galaxia/hollowcirclesoftedge",Blend.ADDITIVE,false);
        try{
            jujutsuShader.safeGetUniform("uTime").set(time);jujutsuShader.safeGetUniform("uMode").set((float)mode);
            RenderSystem.setShader(()->jujutsuShader);
            BufferBuilder buffer=Tesselator.getInstance().getBuilder();buffer.begin(VertexFormat.Mode.QUADS,FORMAT);
            Vec3 x=frame.forward().scale(radius),y=frame.right().scale(radius);float[] color={1,1,1,opacity};
            vertex(buffer,at.subtract(x).subtract(y),color,0,0,0);vertex(buffer,at.subtract(x).add(y),color,0,1,0);
            vertex(buffer,at.add(x).add(y),color,1,1,0);vertex(buffer,at.add(x).subtract(y),color,1,0,0);
            BufferUploader.drawWithShader(buffer.end());
        }finally{end();}
    }
    /** Supreme Calamitas forcefield, through the same depth/deferred path as the weapons. */
    public static void forcefield(Vec3 at,AttackFrame frame,int phase,float healthRatio,float opacity,float time,boolean postMusicHit,double fixedRadius){
        forcefield(at,frame,phase,healthRatio,opacity,time,postMusicHit,fixedRadius,new float[]{.2f,.95f,1},new float[]{.8f,.65f,1});
    }
    public static void forcefield(Vec3 at,AttackFrame frame,int phase,float healthRatio,float opacity,float time,boolean postMusicHit,double fixedRadius,float[] color,float[] edge){
        if(OculusShaderCompat.defer(()->forcefield(at,frame,phase,healthRatio,opacity,time,postMusicHit,fixedRadius,color,edge)))return;
        begin("supreme_forcefield",Blend.ALPHA,false);
        try{
            RenderSystem.setShaderTexture(1,texture("supreme_noise"));

            forcefieldShader.safeGetUniform("uSupremeSource").set(0f);
            forcefieldShader.safeGetUniform("uColor").set(color[0],color[1],color[2]);
            forcefieldShader.safeGetUniform("uSecondaryColor").set(edge[0],edge[1],edge[2]);
            forcefieldShader.safeGetUniform("uHealthRatio").set(healthRatio);
            forcefieldShader.safeGetUniform("uPostMusicHit").set(postMusicHit?1f:0f);
            forcefieldShader.safeGetUniform("uRandom").set(java.util.concurrent.ThreadLocalRandom.current().nextFloat());
            forcefieldShader.safeGetUniform("uTime").set(time);
            forcefieldShader.safeGetUniform("uFixedBoundary").set(fixedRadius>0?1f:0f);
            forcefieldShader.safeGetUniform("uTintStrength").set(.9f);
            RenderSystem.setShader(()->forcefieldShader);
            BufferBuilder buffer=Tesselator.getInstance().getBuilder();buffer.begin(VertexFormat.Mode.QUADS,FORMAT);
            double radius=fixedRadius>0?fixedRadius:2.6;
            Vec3 x=frame.forward().scale(radius),y=frame.right().scale(radius);float[] rgba={1,1,1,opacity};
            vertex(buffer,at.subtract(x).subtract(y),rgba,0,0,1);vertex(buffer,at.subtract(x).add(y),rgba,0,1,1);
            vertex(buffer,at.add(x).add(y),rgba,1,1,1);vertex(buffer,at.add(x).subtract(y),rgba,1,0,1);
            BufferUploader.drawWithShader(buffer.end());
        }finally{end();}
    }
    /** Depth-tested procedural brimstone envelope, using the shared Oculus deferred pass. */
    public static void witchFlames(Vec3 at,double width,double height,float time){
        if(witchFlamesShader==null)return;
        if(OculusShaderCompat.defer(()->witchFlames(at,width,height,time)))return;
        var previous=RenderSystem.getShader();int texture=RenderSystem.getShaderTexture(0);
        boolean depth=org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_DEPTH_TEST);
        boolean blend=org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_BLEND);
        boolean cull=org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_CULL_FACE);
        boolean write=org.lwjgl.opengl.GL11.glGetBoolean(org.lwjgl.opengl.GL11.GL_DEPTH_WRITEMASK);
        int src=org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL14.GL_BLEND_SRC_RGB),dst=org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL14.GL_BLEND_DST_RGB);
        int srcAlpha=org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL14.GL_BLEND_SRC_ALPHA),dstAlpha=org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL14.GL_BLEND_DST_ALPHA);
        begin("supreme_noise",Blend.NONPREMULTIPLIED,false);
        try{
            witchFlamesShader.safeGetUniform("uTime").set(time);RenderSystem.setShader(()->witchFlamesShader);
            var plane=NativeSprites.billboard();var x=plane.forward().scale(width);var y=plane.right().scale(height);
            var buffer=Tesselator.getInstance().getBuilder();buffer.begin(VertexFormat.Mode.QUADS,FORMAT);float[] color={1,1,1,.85f};
            vertex(buffer,at.subtract(x).subtract(y),color,0,0,0);vertex(buffer,at.subtract(x).add(y),color,0,1,0);
            vertex(buffer,at.add(x).add(y),color,1,1,0);vertex(buffer,at.add(x).subtract(y),color,1,0,0);
            BufferUploader.drawWithShader(buffer.end());
        }finally{
            RenderSystem.setShader(()->previous);RenderSystem.setShaderTexture(0,texture);RenderSystem.depthMask(write);
            RenderSystem.blendFuncSeparate(src,dst,srcAlpha,dstAlpha);
            if(depth)RenderSystem.enableDepthTest();else RenderSystem.disableDepthTest();
            if(blend)RenderSystem.enableBlend();else RenderSystem.disableBlend();
            if(cull)RenderSystem.enableCull();else RenderSystem.disableCull();
        }
    }
    public static void vertex(BufferBuilder buffer, Vec3 point, float[] color, float u, float v, float width) {
        Vec3 local = point.subtract(camera);
        buffer.vertex(matrix, (float)local.x, (float)local.y, (float)local.z).color(color[0], color[1], color[2], color[3]);
        buffer.putFloat(0, u); buffer.putFloat(4, v); buffer.putFloat(8, width);
        buffer.nextElement(); buffer.endVertex();
    }
    public static void sprite(String name, Vec3 position, AttackFrame plane, double angle, double sx, double sy,
                       double ox, double oy, float[] color, Blend blend) {
        int[] size = size(name);
        sprite(name, position, plane, angle, sx, sy, ox, oy, color, blend, 0, 0, size[0], size[1]);
    }
    public static void sprite(String name, Vec3 position, AttackFrame plane, double angle, double sx, double sy,
                       double ox, double oy, float[] color, Blend blend, int rx, int ry, int rw, int rh) {
        sprite(name,position,plane,angle,sx,sy,ox,oy,color,blend,rx,ry,rw,rh,null);
    }
    public static void sprite(String name, Vec3 position, AttackFrame plane, double angle, double sx, double sy,
                       double ox, double oy, float[] color, Blend blend, int rx, int ry, int rw, int rh, Tint tint) {
        sprite(name,position,plane,angle,sx,sy,ox,oy,color,blend,rx,ry,rw,rh,tint,null);
    }
    private record SpriteLight(int packed, float whiteMix, float[] overlay) {}
    public static void litSprite(String name, Vec3 position, AttackFrame plane, double angle, double scale,
                                 double ox, double oy, float[] color, int rx, int ry, int rw, int rh, int light, float whiteMix) {
        sprite(name,position,plane,angle,scale,scale,ox,oy,color,Blend.ALPHA,rx,ry,rw,rh,null,new SpriteLight(light,whiteMix,null));
    }
    public static void litDust(Vec3 at, AttackFrame face, double rotation, double scale, float[] color,
                               int x, int y, int light, float[] overlay) {
        sprite("elements/dust",at,face,rotation,scale,scale,4,4,color,Blend.ALPHA,x,y,8,8,null,new SpriteLight(light,0,overlay));
    }
    private static void sprite(String name, Vec3 position, AttackFrame plane, double angle, double sx, double sy,
                               double ox, double oy, float[] color, Blend blend, int rx, int ry, int rw, int rh, Tint tint, SpriteLight lighting) {
        if (color[3] <= 0 && color[0] <= 0 && color[1] <= 0 && color[2] <= 0 || sx == 0 || sy == 0) return;
        if (spriteCommands != null) {
            spriteCommands.add(() -> sprite(name, position, plane, angle, sx, sy,
                    ox, oy, color, blend, rx, ry, rw, rh, tint, lighting));
            return;
        }
        if (!batchingSprites && OculusShaderCompat.defer(() -> sprite(name, position, plane, angle, sx, sy,
                ox, oy, color, blend, rx, ry, rw, rh,tint,lighting))) return;
        boolean batched = batchingSprites && lighting == null;
        if (!batched || spriteBatchKey == null || !spriteBatchKey.matches(name, blend, tint)) {
            begin(name, blend, false,tint);
            applySpriteLight(lighting);
            Tesselator.getInstance().getBuilder().begin(VertexFormat.Mode.QUADS, FORMAT);
            if (batched) spriteBatchKey = new SpriteBatchKey(name, blend, tint, new Matrix4f(matrix), camera, fadeEye);
        }
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        Vec3 x = plane.direction(angle).scale(sx / 16), y = plane.direction(angle + Math.PI / 2).scale(sy / 16);
        int[] size = size(name);
        float u0 = (float)rx / size[0], v0 = (float)ry / size[1], u1 = (float)(rx + rw) / size[0], v1 = (float)(ry + rh) / size[1];
        vertex(buffer, position.add(x.scale(-ox)).add(y.scale(-oy)), color, u0, v0, 1);
        vertex(buffer, position.add(x.scale(-ox)).add(y.scale(rh - oy)), color, u0, v1, 1);
        vertex(buffer, position.add(x.scale(rw - ox)).add(y.scale(rh - oy)), color, u1, v1, 1);
        vertex(buffer, position.add(x.scale(rw - ox)).add(y.scale(-oy)), color, u1, v0, 1);
        if (!batched) {
            BufferUploader.drawWithShader(buffer.end());
            end();
        }
    }
    private static void applySpriteLight(SpriteLight lighting) {
        if (lighting != null) {
            var mc=Minecraft.getInstance();mc.gameRenderer.lightTexture().turnOnLightLayer();
            fracturedShader.safeGetUniform("AlphaCutoff").set(0f);
            fracturedShader.safeGetUniform("PackedLight").set((lighting.packed&65535)/256f+8/256f,(lighting.packed>>>16)/256f+8/256f);
            fracturedShader.safeGetUniform("WhiteMix").set(lighting.whiteMix);
            fracturedShader.safeGetUniform("DustOverlay").set(lighting.overlay==null?0f:1f);
            float[] overlay=lighting.overlay==null?new float[4]:lighting.overlay;
            fracturedShader.safeGetUniform("DustColor").set(overlay[0],overlay[1],overlay[2],overlay[3]);
            fracturedShader.safeGetUniform("NearFade").set(fadeEye==null?0f:1f);
            fracturedShader.safeGetUniform("FadePremultiplied").set(1f);
            Vec3 eye=fadeEye==null?Vec3.ZERO:fadeEye.subtract(camera);
            fracturedShader.safeGetUniform("FadeEye").set((float)eye.x,(float)eye.y,(float)eye.z);
            RenderSystem.setShader(()->fracturedShader);
        }
    }
    public static void centered(String name, Vec3 position, AttackFrame plane, double rotation, double sx, double sy, float[] color, Blend blend) {
        int[] size = size(name);
        sprite(name, position, plane, rotation, sx, sy, size[0] / 2d, size[1] / 2d, color, blend);
    }

    /** Same three-pixel extrusion and alpha contour as the Ark blade, using the FX material. */
    public static void extrudedBlade(String name, Vec3 position, AttackFrame plane, double angle, double scale,
                                     double ox, double oy, float[] color, Tint tint) {
        extrudedBlade(name,position,plane,angle,scale,ox,oy,color,tint,null);
    }
    public static void litExtrudedBlade(String name, Vec3 position, AttackFrame plane, double angle, double scale,
                                        double ox, double oy, float[] color, int light, float whiteMix) {
        extrudedBlade(name,position,plane,angle,scale,ox,oy,color,null,new SpriteLight(light,whiteMix,null));
    }
    private static void extrudedBlade(String name, Vec3 position, AttackFrame plane, double angle, double scale,
                                     double ox, double oy, float[] color, Tint tint, SpriteLight lighting) {
        extrudedBlade(name,position,plane,angle,scale,ox,oy,color,tint,lighting,Blend.ALPHA);
    }
    /** Source additive glow with BasicTint, retaining the three-pixel alpha contour. */
    public static void additiveBlade(String name, Vec3 position, AttackFrame plane, double angle, double scale,
                                     double ox, double oy, float[] color, Tint tint) {
        extrudedBlade(name,position,plane,angle,scale,ox,oy,color,tint,null,Blend.ADDITIVE);
    }
    private static void extrudedBlade(String name, Vec3 position, AttackFrame plane, double angle, double scale,
                                     double ox, double oy, float[] color, Tint tint, SpriteLight lighting, Blend blend) {
        if (color[3] <= 0 || scale == 0) return;
        if (spriteCommands != null) {
            spriteCommands.add(() -> extrudedBlade(name, position, plane, angle, scale, ox, oy, color, tint, lighting, blend));
            return;
        }
        if (!batchingSprites && OculusShaderCompat.defer(() -> extrudedBlade(name, position, plane, angle, scale, ox, oy, color, tint,lighting,blend))) return;
        int[] dimensions = size(name);
        var edges = SpriteImages.get(texture(name)).contour();
        Vec3 x = plane.direction(angle).scale(scale / 16), y = plane.direction(angle + Math.PI / 2).scale(scale / 16);
        Vec3 depth = plane.normal().scale(1.5 * scale / 16);
        begin(name, blend, false, tint);
        applySpriteLight(lighting);
        // The solid blade must occlude later translucent terrain/cloud passes; transparent texels must not write depth.
        RenderSystem.depthMask(blend==Blend.ALPHA);
        ShaderInstance bladeShader=lighting!=null?fracturedShader:tint==null?spriteShader:tintShader;
        if(bladeShader!=null)bladeShader.safeGetUniform("AlphaCutoff").set(blend==Blend.ALPHA?.1f:0f);
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, FORMAT);
        for (int face = 0; face < 2; face++) {
            Vec3 origin = position.add(depth.scale(face == 0 ? 1 : -1));
            vertex(buffer, origin.add(x.scale(-ox)).add(y.scale(-oy)), color, 0, 0, 1);
            vertex(buffer, origin.add(x.scale(-ox)).add(y.scale(dimensions[1] - oy)), color, 0, 1, 1);
            vertex(buffer, origin.add(x.scale(dimensions[0] - ox)).add(y.scale(dimensions[1] - oy)), color, 1, 1, 1);
            vertex(buffer, origin.add(x.scale(dimensions[0] - ox)).add(y.scale(-oy)), color, 1, 0, 1);
        }
        for (int[] edge : edges) {
            int px = edge[0], py = edge[1], side = edge[2];
            double ax = px, ay = py, bx = px, by = py;
            if (side < 2) { ax += side; bx = ax; by++; }
            else { ay += side - 2; by = ay; bx++; }
            Vec3 a = position.add(x.scale(ax - ox)).add(y.scale(ay - oy));
            Vec3 b = position.add(x.scale(bx - ox)).add(y.scale(by - oy));
            float u = (px + .5f) / dimensions[0], v = (py + .5f) / dimensions[1];
            vertex(buffer, a.add(depth), color, u, v, 1);
            vertex(buffer, b.add(depth), color, u, v, 1);
            vertex(buffer, b.subtract(depth), color, u, v, 1);
            vertex(buffer, a.subtract(depth), color, u, v, 1);
        }
        BufferUploader.drawWithShader(buffer.end());
        end();
    }

    public static float time(){
        Minecraft mc=Minecraft.getInstance();
        return mc.level==null?0:(mc.level.getGameTime()+mc.getFrameTime())/20f%3600;
    }
    public static float[] hsl(float h,float s,float l,float a) {
        float q=l<.5f?l*(1+s):l+s-l*s, p=2*l-q;
        return rgba(Math.max(0,Math.min(1,hue(p,q,h+1f/3))),Math.max(0,Math.min(1,hue(p,q,h))),Math.max(0,Math.min(1,hue(p,q,h-1f/3))),a);
    }
    private static float hue(float p,float q,float t){ if(t<0)t++; if(t>1)t--; if(t<1f/6)return p+(q-p)*6*t; if(t<.5f)return q; if(t<2f/3)return p+(q-p)*(2f/3-t)*6; return p; }
}
