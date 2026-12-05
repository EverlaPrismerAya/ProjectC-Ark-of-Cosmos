package net.everla.projectc.arkofcosmos.combat;

import java.util.*;
import net.everla.projectc.arkofcosmos.ArkOfCosmos;
import net.everla.projectc.arkofcosmos.entity.ZenithEntity;
import net.everla.projectc.arkofcosmos.network.ArkNetwork;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.*;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid=ArkOfCosmos.MOD_ID)
public final class ZenithCombat {
    private ZenithCombat() {}
    private static final Map<UUID,Controls> CONTROLS=new HashMap<>();
    private static final class Controls {
        boolean left,tap; long heartbeat; int cooldown,sequence; ItemStack stack;
        final List<ZenithEntity> attacks=new ArrayList<>();
    }
    public static boolean holding(Player p) { return p!=null&&p.getMainHandItem().is(ArkOfCosmos.ZENITH.get()); }
    public static boolean active(Player p) {
        if(p.level().isClientSide)return !p.level().getEntitiesOfClass(ZenithEntity.class,p.getBoundingBox().inflate(64),e->e.ownerId()==p.getId()).isEmpty();
        Controls c=CONTROLS.get(p.getUUID());return c!=null&&(c.left||c.attacks.stream().anyMatch(e->!e.isRemoved()));
    }
    public static void input(ServerPlayer p,ArkNetwork.Input input) {
        if(!holding(p)||!WeaponUser.active(p))return;
        Controls c=CONTROLS.get(p.getUUID());
        if(c!=null&&c.stack!=p.getMainHandItem()){clear(p);c=null;}
        if(c==null){c=new Controls();c.stack=p.getMainHandItem();CONTROLS.put(p.getUUID(),c);}
        if(!c.left&&input.left())c.tap=true;
        c.left=input.left();c.heartbeat=p.level().getGameTime();
    }
    @SubscribeEvent public static void tick(TickEvent.PlayerTickEvent event) {
        if(event.phase!=TickEvent.Phase.END||!(event.player instanceof ServerPlayer p))return;
        Controls c=CONTROLS.get(p.getUUID());if(c==null)return;
        if(!holding(p)||!WeaponUser.active(p)||p.getMainHandItem()!=c.stack){clear(p);return;}
        c.attacks.removeIf(e->e.isRemoved());
        if(p.level().getGameTime()-c.heartbeat>40)c.left=false;
        for(int sub=0;sub<3;sub++) {
            if(c.cooldown==0&&(c.left||c.tap)) {
                c.attacks.add(ZenithEntity.launch(p,c.sequence,sub*2));
                c.sequence=(c.sequence+1)%3;c.cooldown=10;c.tap=false;
            }
            if(c.cooldown>0)c.cooldown--;
        }
        c.tap=false;
        if(!c.left&&c.cooldown==0&&c.attacks.isEmpty())CONTROLS.remove(p.getUUID());
    }
    public static void clear(Player p) {
        Controls c=CONTROLS.remove(p.getUUID());if(c!=null)c.attacks.forEach(ZenithEntity::discard);
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e){clear(e.getEntity());}
    @SubscribeEvent public static void clone(PlayerEvent.Clone e){clear(e.getOriginal());}
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent e){clear(e.getEntity());}
    @SubscribeEvent public static void stopped(net.minecraftforge.event.server.ServerStoppedEvent e){CONTROLS.clear();}
    @SubscribeEvent public static void leftBlock(PlayerInteractEvent.LeftClickBlock e){if(holding(e.getEntity()))e.setCanceled(true);}
    @SubscribeEvent public static void breaking(net.minecraftforge.event.level.BlockEvent.BreakEvent e){if(holding(e.getPlayer()))e.setCanceled(true);}
    @SubscribeEvent public static void looting(net.minecraftforge.event.entity.living.LootingLevelEvent e){
        if(e.getDamageSource()!=null&&e.getDamageSource().getDirectEntity() instanceof ZenithEntity sword)
            e.setLootingLevel(sword.weapon().getEnchantmentLevel(net.minecraft.world.item.enchantment.Enchantments.MOB_LOOTING));
    }
}
