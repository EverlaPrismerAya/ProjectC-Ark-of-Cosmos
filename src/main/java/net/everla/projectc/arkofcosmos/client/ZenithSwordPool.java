package net.everla.projectc.arkofcosmos.client;

import java.util.*;
import net.everla.projectc.arkofcosmos.ArkOfCosmos;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/** Local appearance cache only. Gameplay and server synchronization contain no model-dependent data. */
@Mod.EventBusSubscriber(modid=ArkOfCosmos.MOD_ID,value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.MOD)
public final class ZenithSwordPool {
    private ZenithSwordPool() {}
    public static final net.minecraft.tags.TagKey<Item> BLACKLIST=net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM,
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(ArkOfCosmos.MOD_ID,"zenith_blacklist"));
    @Mod.EventBusSubscriber(modid=ArkOfCosmos.MOD_ID,value=Dist.CLIENT)
    public static final class TagUpdates {
        @SubscribeEvent public static void updated(net.minecraftforge.event.TagsUpdatedEvent e){Minecraft.getInstance().execute(ZenithSwordPool::clear);}
    }
    public record Appearance(Item item,List<TextureAtlasSprite> layers,float[] color) {}
    private static List<Appearance> pool;
    private static Appearance zenith,fallback;
    @SubscribeEvent public static void baked(ModelEvent.BakingCompleted e){clear();}
    public static void clear(){pool=null;zenith=null;fallback=null;}
    public static List<Appearance> entries(){initialize();return pool;}
    public static Appearance select(int sequence,int seed) {
        initialize();
        if(sequence==0)return zenith;
        return pool.isEmpty()?(Items.DIAMOND_SWORD.getDefaultInstance().is(BLACKLIST)?zenith:fallback):pool.get(Math.floorMod(seed,pool.size()));
    }
    private static void initialize() {
        if(pool!=null)return;
        var mc=Minecraft.getInstance();var candidates=new ArrayList<Appearance>();
        for(var item:ForgeRegistries.ITEMS.getValues().stream().filter(i->i instanceof SwordItem&&i!=ArkOfCosmos.ZENITH.get()&&!i.getDefaultInstance().is(BLACKLIST))
                .sorted(Comparator.comparing(i->ForgeRegistries.ITEMS.getKey(i).toString())).toList()) {
            try {
                var model=mc.getItemRenderer().getModel(item.getDefaultInstance(),null,null,0);
                var layers=flatLayers(model);
                if(!layers.isEmpty())candidates.add(appearance(item,layers));
            } catch(RuntimeException error) {
                org.slf4j.LoggerFactory.getLogger(ZenithSwordPool.class).debug("Excluding unsupported Zenith appearance {}",ForgeRegistries.ITEMS.getKey(item),error);
            }
        }
        fallback=appearance(Items.DIAMOND_SWORD,List.of(mc.getItemRenderer().getModel(Items.DIAMOND_SWORD.getDefaultInstance(),null,null,0).getParticleIcon()));
        var own=flatLayers(mc.getItemRenderer().getModel(ArkOfCosmos.ZENITH.get().getDefaultInstance(),null,null,0));
        zenith=own.isEmpty()?new Appearance(ArkOfCosmos.ZENITH.get(),fallback.layers(),fallback.color()):appearance(ArkOfCosmos.ZENITH.get(),own);
        pool=List.copyOf(candidates);
    }
    /** Generated/handheld geometry: flat front/back plus at most one source pixel of extrusion. */
    public static List<TextureAtlasSprite> flatLayers(BakedModel model) {
        if(model.isCustomRenderer()||model.isGui3d())return List.of();
        List<BakedQuad> quads=new ArrayList<>();var random=RandomSource.create(0);
        quads.addAll(model.getQuads(null,null,random));
        for(var face:Direction.values())quads.addAll(model.getQuads(null,face,RandomSource.create(0)));
        if(quads.isEmpty())return List.of();
        double min=Double.POSITIVE_INFINITY,max=Double.NEGATIVE_INFINITY;
        Set<TextureAtlasSprite> layers=new LinkedHashSet<>();
        for(var quad:quads) {
            int[] data=quad.getVertices();int stride=data.length/4;
            for(int v=0;v<4;v++) {
                double x=Float.intBitsToFloat(data[v*stride]),y=Float.intBitsToFloat(data[v*stride+1]),z=Float.intBitsToFloat(data[v*stride+2]);
                if(!Double.isFinite(x+y+z)||x<-.001||x>1.001||y<-.001||y>1.001)return List.of();
                min=Math.min(min,z);max=Math.max(max,z);
            }
            if(quad.getDirection()==Direction.SOUTH||quad.getDirection()==Direction.NORTH)layers.add(quad.getSprite());
        }
        if(max-min>1d/16+.001||min<.4||max>.6)return List.of();
        return List.copyOf(layers);
    }
    private static Appearance appearance(Item item,List<TextureAtlasSprite> layers) {
        double r=0,g=0,b=0,total=0;
        for(var sprite:layers) {
            var id=sprite.contents().name();
            var texture=net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(id.getNamespace(),"textures/"+id.getPath()+".png");
            try(var stream=Minecraft.getInstance().getResourceManager().getResourceOrThrow(texture).open();
                var image=com.mojang.blaze3d.platform.NativeImage.read(stream)) {
                for(int y=0;y<image.getHeight();y++)for(int x=0;x<image.getWidth();x++) {
                    int pixel=image.getPixelRGBA(x,y),alpha=pixel>>>24;if(alpha==0)continue;
                    r+=(pixel&255)*alpha;g+=((pixel>>>8)&255)*alpha;b+=((pixel>>>16)&255)*alpha;total+=alpha;
                }
            } catch(java.io.IOException error){throw new java.io.UncheckedIOException(error);}
        }
        float[] color=total==0?new float[]{1,1,1}:new float[]{(float)(r/total/255),(float)(g/total/255),(float)(b/total/255)};
        float[] hsv=java.awt.Color.RGBtoHSB(Math.round(color[0]*255),Math.round(color[1]*255),Math.round(color[2]*255),null);
        // Achromatic textures have no hue; keep them white rather than inventing a red tint.
        int rgb=hsv[1]<1f/255?0xffffff:java.awt.Color.HSBtoRGB(hsv[0],1,1);
        color=new float[]{(rgb>>16&255)/255f,(rgb>>8&255)/255f,(rgb&255)/255f};
        return new Appearance(item,layers,color);
    }
}
