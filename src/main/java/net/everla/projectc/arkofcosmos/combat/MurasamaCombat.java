package net.everla.projectc.arkofcosmos.combat;

import java.util.*;
import net.everla.projectc.arkofcosmos.ArkOfCosmos;
import net.everla.projectc.arkofcosmos.entity.MurasamaEntity;
import net.everla.projectc.arkofcosmos.network.ArkNetwork;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.*;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid=ArkOfCosmos.MOD_ID)
public final class MurasamaCombat {
    private MurasamaCombat(){}
    public static final ResourceLocation UNLOCK=ResourceLocation.fromNamespaceAndPath("minecraft","end/kill_dragon");
    private static final String RELEASE="MurasamaReleaseUntil";
    private static final Map<UUID,Controls> CONTROLS=new HashMap<>();
    private static final Map<UUID,Boolean> UNLOCKED=new HashMap<>();
    private static final Map<UUID,Long> HIT_UNTIL=new HashMap<>();
    private static final class Controls {boolean left;long heartbeat;ItemStack stack;MurasamaEntity attack;}
    public static boolean holding(Player p){return p!=null&&p.getMainHandItem().is(ArkOfCosmos.MURASAMA.get());}
    public static boolean unlocked(ServerPlayer p){
        var advancement=p.server.getAdvancements().getAdvancement(UNLOCK);
        return advancement!=null&&p.getAdvancements().getOrStartProgress(advancement).isDone();
    }
    public static long time(ServerPlayer p){return p.server.overworld().getGameTime()*3;}
    public static boolean canSlash(ServerPlayer p,long now){return now>=p.getPersistentData().getLong(RELEASE);}
    public static boolean canHit(UUID target,long now){return HIT_UNTIL.getOrDefault(target,Long.MIN_VALUE)<=now;}
    public static void hit(UUID target,long now){hit(target,now,1);}
    public static void hit(UUID target,long now,double speed){HIT_UNTIL.put(target,now+Math.max(1,(long)Math.ceil(6/speed)));}
    public static void input(ServerPlayer p,ArkNetwork.Input input){
        if(!holding(p)||!WeaponUser.active(p))return;
        if(!unlocked(p)){
            if(input.left())p.displayClientMessage(net.minecraft.network.chat.Component.translatable("murasama.unlock"),true);
            return;
        }
        Controls c=CONTROLS.computeIfAbsent(p.getUUID(),ignored->new Controls());
        if(c.stack!=null&&c.stack!=p.getMainHandItem())stop(p,c);
        c.stack=p.getMainHandItem();c.heartbeat=p.level().getGameTime();
        if(c.left&&!input.left())stop(p,c);
        c.left=input.left();
    }
    private static void stop(ServerPlayer p,Controls c){
        if(c.attack!=null&&!c.attack.isRemoved()){
            c.attack.discard();p.getPersistentData().putLong(RELEASE,Math.max(p.getPersistentData().getLong(RELEASE),time(p)+8));
        }
        c.attack=null;c.left=false;
    }
    public static void clear(ServerPlayer p){var c=CONTROLS.remove(p.getUUID());if(c!=null)stop(p,c);}
    @SubscribeEvent public static void tick(TickEvent.PlayerTickEvent event){
        if(event.phase!=TickEvent.Phase.END||!(event.player instanceof ServerPlayer p))return;
        boolean unlocked=unlocked(p);Boolean old=UNLOCKED.put(p.getUUID(),unlocked);
        if(old==null||old!=unlocked)ArkNetwork.murasamaUnlock(p,unlocked);
        Controls c=CONTROLS.get(p.getUUID());if(c==null)return;
        if(!holding(p)||!WeaponUser.active(p)||!unlocked||p.getMainHandItem()!=c.stack||p.level().getGameTime()-c.heartbeat>40){clear(p);return;}
        if(c.left&&(c.attack==null||c.attack.isRemoved()))c.attack=MurasamaEntity.launch(p);
        if(!c.left)CONTROLS.remove(p.getUUID());
    }
    @SubscribeEvent public static void levelTick(TickEvent.ServerTickEvent e){
        if(e.phase==TickEvent.Phase.END){long now=e.getServer().overworld().getGameTime()*3;HIT_UNTIL.values().removeIf(t->t<=now);}
    }
    @SubscribeEvent public static void tracking(PlayerEvent.StartTracking e){
        if(e.getTarget() instanceof ServerPlayer p&&e.getEntity() instanceof ServerPlayer observer){
            var tag=new net.minecraft.nbt.CompoundTag();tag.putString("Event","murasama_unlock");tag.putUUID("Player",p.getUUID());tag.putBoolean("Unlocked",unlocked(p));
            ArkNetwork.playerEffect(observer,tag);
        }
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e){if(e.getEntity() instanceof ServerPlayer p){clear(p);UNLOCKED.remove(p.getUUID());}}
    @SubscribeEvent public static void clone(PlayerEvent.Clone e){if(e.getOriginal() instanceof ServerPlayer p){clear(p);UNLOCKED.remove(p.getUUID());e.getEntity().getPersistentData().putLong(RELEASE,p.getPersistentData().getLong(RELEASE));}}
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent e){if(e.getEntity() instanceof ServerPlayer p)clear(p);}
    @SubscribeEvent public static void stopped(net.minecraftforge.event.server.ServerStoppedEvent e){CONTROLS.clear();UNLOCKED.clear();HIT_UNTIL.clear();}
    @SubscribeEvent public static void leftBlock(PlayerInteractEvent.LeftClickBlock e){if(holding(e.getEntity()))e.setCanceled(true);}
    @SubscribeEvent public static void breaking(net.minecraftforge.event.level.BlockEvent.BreakEvent e){if(holding(e.getPlayer()))e.setCanceled(true);}
    @SubscribeEvent public static void looting(net.minecraftforge.event.entity.living.LootingLevelEvent e){
        if(e.getDamageSource()!=null&&e.getDamageSource().getDirectEntity() instanceof MurasamaEntity a)
            e.setLootingLevel(a.weapon().getEnchantmentLevel(net.minecraft.world.item.enchantment.Enchantments.MOB_LOOTING));
    }
}
