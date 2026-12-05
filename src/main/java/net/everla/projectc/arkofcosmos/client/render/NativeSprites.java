package net.everla.projectc.arkofcosmos.client.render;

import com.mojang.blaze3d.vertex.*;
import net.everla.projectc.arkofcosmos.util.AttackFrame;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import java.util.*;

/** Original sprites through Minecraft's built-in shaders only; no ArkFxDraw shader dependency. */
public final class NativeSprites extends RenderType {
    private NativeSprites(){super("elements_sprites",DefaultVertexFormat.NEW_ENTITY,VertexFormat.Mode.QUADS,256,false,true,()->{},()->{});}
    private static final Map<ResourceLocation,RenderType> ADDITIVE=new HashMap<>();
    private static final Map<ResourceLocation,RenderType> EMISSIVE_ADDITIVE=new HashMap<>();
    private static final Map<ResourceLocation,RenderType> OWNER_FADED=new HashMap<>();
    private static RenderType ownerFaded(ResourceLocation texture){return OWNER_FADED.computeIfAbsent(texture,t->create("old_one_owner_faded",DefaultVertexFormat.NEW_ENTITY,VertexFormat.Mode.QUADS,256,false,true,
            CompositeState.builder().setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER).setTextureState(new TextureStateShard(t,false,false))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY).setCullState(NO_CULL).setLightmapState(LIGHTMAP).setOverlayState(OVERLAY).setWriteMaskState(COLOR_WRITE).createCompositeState(false)));}
    private static RenderType additive(ResourceLocation texture){return ADDITIVE.computeIfAbsent(texture,t->create("elements_additive",DefaultVertexFormat.NEW_ENTITY,VertexFormat.Mode.QUADS,256,false,true,
            CompositeState.builder().setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER).setTextureState(new TextureStateShard(t,false,false))
                    .setTransparencyState(LIGHTNING_TRANSPARENCY).setCullState(NO_CULL).setLightmapState(LIGHTMAP).setOverlayState(OVERLAY).setWriteMaskState(COLOR_WRITE).createCompositeState(false)));}
    private static RenderType emissiveAdditive(ResourceLocation texture){return EMISSIVE_ADDITIVE.computeIfAbsent(texture,t->create("elements_emissive_additive",DefaultVertexFormat.NEW_ENTITY,VertexFormat.Mode.QUADS,256,false,true,
            CompositeState.builder().setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER).setTextureState(new TextureStateShard(t,false,false))
                    .setTransparencyState(LIGHTNING_TRANSPARENCY).setCullState(NO_CULL).setOverlayState(OVERLAY).setWriteMaskState(COLOR_WRITE).createCompositeState(false)));}
    public static ResourceLocation texture(String name){return ResourceLocation.fromNamespaceAndPath("arkofcosmos","textures/"+name+".png");}
    public static void clear(){SpriteImages.clear();}
    private static SpriteImages.Image image(String name){return SpriteImages.get(texture(name));}
    public static int width(String name){return image(name).width();}
    public static int height(String name){return image(name).height();}
    public static List<int[]> contour(String name){return image(name).contour();}
    public record Draw(PoseStack pose,MultiBufferSource buffers,Vec3 base,int owner,boolean clearOwnerView) {
        public Draw(PoseStack pose,MultiBufferSource buffers,Vec3 base,int owner){this(pose,buffers,base,owner,false);}
        /** Extruded item sprite, including alpha-contour sides and owner-camera fade. */
        public void atlas(net.minecraft.client.renderer.texture.TextureAtlasSprite sprite,Vec3 at,AttackFrame frame,double angle,double length,float[] color) {
            double w=sprite.contents().width(),h=sprite.contents().height(),scale=length/Math.hypot(w,h);
            Vec3 x=frame.direction(angle).scale(w*scale),y=frame.direction(angle+Math.PI/2).scale(h*scale),normal=frame.normal();
            ResourceLocation texture=net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS;
            VertexConsumer out=buffers.getBuffer(ownerView()?ownerFaded(texture):RenderType.entityTranslucent(texture));
            double depth=length/Math.sqrt(2)/32;
            int columns=ownerView()?8:1;
            for(int face=0;face<2;face++)for(int col=0;col<columns;col++)for(int row=0;row<columns;row++) {
                double[][] corners={{col/(double)columns,row/(double)columns},{col/(double)columns,(row+1d)/columns},
                        {(col+1d)/columns,(row+1d)/columns},{(col+1d)/columns,row/(double)columns}};
                for(double[] c:corners)vertex(out,at.add(normal.scale(face==0?depth:-depth)).add(x.scale(c[0]-.5)).add(y.scale(c[1]-.5)),
                        (float)(sprite.getU0()+(sprite.getU1()-sprite.getU0())*c[0]),
                        (float)(sprite.getV0()+(sprite.getV1()-sprite.getV0())*c[1]),normal.scale(face==0?1:-1),color,15728880,false);
            }
            var id=sprite.contents().name();
            var img=SpriteImages.get(ResourceLocation.fromNamespaceAndPath(id.getNamespace(),"textures/"+id.getPath()+".png"));
            for(int[] edge:img.contour()) {
                int px=edge[0],py=edge[1],side=edge[2];if(px>=w||py>=h)continue;
                double ax=px,ay=py,bx=px,by=py;
                if(side<2){ax+=side;bx=ax;by++;}else{ay+=side-2;by=ay;bx++;}
                Vec3 a=at.add(x.scale(ax/w-.5)).add(y.scale(ay/h-.5)),b=at.add(x.scale(bx/w-.5)).add(y.scale(by/h-.5));
                Vec3 n=side<2?x.normalize().scale(side==0?-1:1):y.normalize().scale(side==2?-1:1);
                float u=sprite.getU((px+.5)/w*16),v=sprite.getV((py+.5)/h*16);
                vertex(out,a.add(normal.scale(depth)),u,v,n,color,15728880,false);vertex(out,b.add(normal.scale(depth)),u,v,n,color,15728880,false);
                vertex(out,b.subtract(normal.scale(depth)),u,v,n,color,15728880,false);vertex(out,a.subtract(normal.scale(depth)),u,v,n,color,15728880,false);
            }
        }
        public void ribbon(String name,Vec3 a,Vec3 b,Vec3 sideA,Vec3 sideB,Vec3 normal,float[] colorA,float[] colorB,float u0,float u1) {
            VertexConsumer out=buffers.getBuffer(additive(texture(name)));
            vertex(out,a.subtract(sideA),u0,0,normal,colorA,15728880,true);
            vertex(out,a.add(sideA),u0,1,normal,colorA,15728880,true);
            vertex(out,b.add(sideB),u1,1,normal,colorB,15728880,true);
            vertex(out,b.subtract(sideB),u1,0,normal,colorB,15728880,true);
        }
        public void centered(String name,Vec3 at,AttackFrame f,double angle,double sx,double sy,float[] color,boolean additive){
            sprite(name,at,f,angle,sx,sy,width(name)/2d,height(name)/2d,color,additive,false,15728880);
        }
        public void sprite(String name,Vec3 at,AttackFrame f,double angle,double sx,double sy,double ox,double oy,float[] color,boolean additive,boolean thick,int light){
            sprite(name,at,f,angle,sx,sy,ox,oy,color,additive,thick,light,0);
        }
        public void sprite(String name,Vec3 at,AttackFrame f,double angle,double sx,double sy,double ox,double oy,float[] color,boolean additive,boolean thick,int light,double depthBias){
            sprite(name,at,f,angle,sx,sy,ox,oy,color,additive,thick,light,depthBias,false);
        }
        public void sprite(String name,Vec3 at,AttackFrame f,double angle,double sx,double sy,double ox,double oy,float[] color,boolean additive,boolean thick,int light,double depthBias,boolean translucent){
            SpriteImages.Image img=image(name);Vec3 x=f.direction(angle).scale(sx/16),y=f.direction(angle+Math.PI/2).scale(sy/16),n=f.normal();
            RenderType type=clearOwnerView&&ownerView()?ownerFaded(texture(name)):additive?additive(texture(name)):translucent?RenderType.entityTranslucent(texture(name)):thick?RenderType.entityCutoutNoCull(texture(name)):RenderType.entityTranslucentEmissive(texture(name));
            VertexConsumer out=buffers.getBuffer(type);double depth=thick?1.5*sx/16+(name.endsWith("_glow")?.002:0)+depthBias:0;
            for(int face=0;face<(thick?2:1);face++){
                Vec3 origin=at.add(n.scale(face==0?depth:-depth));
                // Subdivide only for the owner's near-camera fade.
                boolean fade=ownerView();int cols=fade?Math.max(1,(int)Math.ceil(Math.abs(sx)*img.width()/16/.5)):1,rows=fade?Math.max(1,(int)Math.ceil(Math.abs(sy)*img.height()/16/.5)):1;
                for(int col=0;col<cols;col++)for(int row=0;row<rows;row++){
                    float u0=col/(float)cols,u1=(col+1f)/cols,v0=row/(float)rows,v1=(row+1f)/rows;
                    vertex(out,origin.add(x.scale(u0*img.width()-ox)).add(y.scale(v0*img.height()-oy)),u0,v0,n,color,light,additive);
                    vertex(out,origin.add(x.scale(u0*img.width()-ox)).add(y.scale(v1*img.height()-oy)),u0,v1,n,color,light,additive);
                    vertex(out,origin.add(x.scale(u1*img.width()-ox)).add(y.scale(v1*img.height()-oy)),u1,v1,n,color,light,additive);
                    vertex(out,origin.add(x.scale(u1*img.width()-ox)).add(y.scale(v0*img.height()-oy)),u1,v0,n,color,light,additive);
                }
            }
            if(!thick)return;
            for(int[] edge:img.contour()){int px=edge[0],py=edge[1],side=edge[2];double ax=px,ay=py,bx=px,by=py;
                if(side<2){ax+=side;bx=ax;by++;}else{ay+=side-2;by=ay;bx++;}
                Vec3 a=at.add(x.scale(ax-ox)).add(y.scale(ay-oy)),b=at.add(x.scale(bx-ox)).add(y.scale(by-oy));
                Vec3 normal=side<2?x.normalize().scale(side==0?-1:1):y.normalize().scale(side==2?-1:1);
                float u=(px+.5f)/img.width(),v=(py+.5f)/img.height();
                vertex(out,a.add(n.scale(depth)),u,v,normal,color,light,false);vertex(out,b.add(n.scale(depth)),u,v,normal,color,light,false);
                vertex(out,b.add(n.scale(-depth)),u,v,normal,color,light,false);vertex(out,a.add(n.scale(-depth)),u,v,normal,color,light,false);
            }
        }
        public void region(String name,Vec3 at,AttackFrame frame,double angle,double scale,double ox,double oy,float[] color,int left,int top,int width,int height,boolean additive,int light){
            region(name,at,frame,angle,scale,scale,ox,oy,color,left,top,width,height,additive,light);
        }
        public void region(String name,Vec3 at,AttackFrame frame,double angle,double sx,double sy,double ox,double oy,float[] color,int left,int top,int width,int height,boolean additive,int light){
            region(name,at,frame,angle,sx,sy,ox,oy,color,left,top,width,height,additive,light,false);
        }
        public void region(String name,Vec3 at,AttackFrame frame,double angle,double sx,double sy,double ox,double oy,float[] color,int left,int top,int width,int height,boolean additive,int light,boolean emissive){
            SpriteImages.Image image=image(name);Vec3 x=frame.direction(angle).scale(sx/16),y=frame.direction(angle+Math.PI/2).scale(sy/16),n=frame.normal();
            VertexConsumer out=buffers.getBuffer(clearOwnerView&&ownerView()?ownerFaded(texture(name)):emissive?(additive?emissiveAdditive(texture(name)):RenderType.entityTranslucentEmissive(texture(name))):additive?additive(texture(name)):RenderType.entityTranslucent(texture(name)));
            int cols=ownerView()?Math.max(1,(int)Math.ceil(Math.abs(sx)*width/8)):1,rows=ownerView()?Math.max(1,(int)Math.ceil(Math.abs(sy)*height/8)):1;
            for(int col=0;col<cols;col++)for(int row=0;row<rows;row++){
                double x0=col*width/(double)cols,x1=(col+1)*width/(double)cols,y0=row*height/(double)rows,y1=(row+1)*height/(double)rows;
                double[][] corners={{x0,y0},{x0,y1},{x1,y1},{x1,y0}};
                for(double[] c:corners)vertex(out,at.add(x.scale(c[0]-ox)).add(y.scale(c[1]-oy)),(float)((left+c[0])/image.width()),(float)((top+c[1])/image.height()),n,color,light,additive);
            }
        }
        public void thickRegion(String name,Vec3 at,AttackFrame frame,double angle,double scale,double ox,double oy,float[] color,int left,int top,int width,int height,boolean additive,int light){
            thickRegion(name,at,frame,angle,scale,scale,ox,oy,color,left,top,width,height,additive,light);
        }
        /** Original atlas region, closed along its alpha contour at three source pixels thick. */
        public void thickRegion(String name,Vec3 at,AttackFrame frame,double angle,double sx,double sy,double ox,double oy,float[] color,int left,int top,int width,int height,boolean additive,int light){
            SpriteImages.Image img=image(name);Vec3 x=frame.direction(angle).scale(sx/16),y=frame.direction(angle+Math.PI/2).scale(sy/16),n=frame.normal();double depth=1.5*sx/16;
            region(name,at.add(n.scale(depth)),frame,angle,sx,sy,ox,oy,color,left,top,width,height,additive,light);
            region(name,at.subtract(n.scale(depth)),frame,angle,sx,sy,ox,oy,color,left,top,width,height,additive,light);
            VertexConsumer out=buffers.getBuffer(clearOwnerView&&ownerView()?ownerFaded(texture(name)):additive?additive(texture(name)):RenderType.entityTranslucent(texture(name)));
            for(int[] edge:img.contour()){int px=edge[0],py=edge[1],side=edge[2];if(px<left||px>=left+width||py<top||py>=top+height)continue;
                double ax=px-left,ay=py-top,bx=ax,by=ay;if(side<2){ax+=side;bx=ax;by++;}else{ay+=side-2;by=ay;bx++;}
                Vec3 a=at.add(x.scale(ax-ox)).add(y.scale(ay-oy)),b=at.add(x.scale(bx-ox)).add(y.scale(by-oy));Vec3 normal=side<2?x.normalize().scale(side==0?-1:1):y.normalize().scale(side==2?-1:1);
                float u=(px+.5f)/img.width(),v=(py+.5f)/img.height();
                vertex(out,a.add(n.scale(depth)),u,v,normal,color,light,additive);vertex(out,b.add(n.scale(depth)),u,v,normal,color,light,additive);
                vertex(out,b.subtract(n.scale(depth)),u,v,normal,color,light,additive);vertex(out,a.subtract(n.scale(depth)),u,v,normal,color,light,additive);
            }
        }
        private boolean ownerView(){Minecraft mc=Minecraft.getInstance();return mc.player!=null&&mc.getCameraEntity()==mc.player&&mc.player.getId()==owner&&mc.options.getCameraType().isFirstPerson();}
        private void vertex(VertexConsumer out,Vec3 at,float u,float v,Vec3 normal,float[] color,int light,boolean additive){
            double fade=1;if(ownerView()){
                var camera=Minecraft.getInstance().gameRenderer.getMainCamera();Vec3 relative=at.subtract(camera.getPosition());double d=relative.length();
                fade=ArkFxDraw.nearOpacity(d);
                if(clearOwnerView){var look=camera.getLookVector();double cosine=d<1e-8?1:relative.dot(new Vec3(look.x(),look.y(),look.z()))/d;
                    fade=ArkFxDraw.clearOwnerOpacity(d,cosine);
                }
            }
            Vec3 local=at.subtract(base);double rgb=1;
            out.vertex(pose.last().pose(),(float)local.x,(float)local.y,(float)local.z).color(component(color[0]*rgb),component(color[1]*rgb),component(color[2]*rgb),component(color[3]*fade))
                    .uv(u,v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(pose.last().normal(),(float)normal.x,(float)normal.y,(float)normal.z).endVertex();
        }
    }
    private static int component(double value){return (int)(Math.max(0,Math.min(1,value))*255);}
    public static AttackFrame billboard(){var camera=Minecraft.getInstance().gameRenderer.getMainCamera();var look=camera.getLookVector();var up=camera.getUpVector();Vec3 forward=new Vec3(look.x(),look.y(),look.z()),vertical=new Vec3(up.x(),up.y(),up.z());return new AttackFrame(forward.cross(vertical).normalize(),vertical.scale(-1));}
}
