package net.everla.projectc.arkofcosmos.homa;

import net.everla.projectc.arkofcosmos.ArkOfCosmos;
import net.everla.projectc.arkofcosmos.combat.ArkDamage;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid=ArkOfCosmos.MOD_ID)
public final class HomaShield {
    public static final int DURATION=400,COOLDOWN=300;
    private static final String KEY="HomaShieldCooldown";
    public static void define(LivingEntity e) {
        var d=e.getEntityData();d.define(ArkDamage.HOMA_CAPACITY,0f);d.define(ArkDamage.HOMA_MAX_CAPACITY,0f);
        d.define(ArkDamage.HOMA_TIME,0);d.define(ArkDamage.HOMA_COOLDOWN,0);d.define(ArkDamage.HOMA_HIT,0);
    }
    public static float capacity(Player p) {return p.getEntityData().get(ArkDamage.HOMA_CAPACITY);}
    public static int time(Player p) {return p.getEntityData().get(ArkDamage.HOMA_TIME);}
    public static int cooldown(Player p) {return p.getEntityData().get(ArkDamage.HOMA_COOLDOWN);}
    public static int flash(Player p) {return p.getEntityData().get(ArkDamage.HOMA_HIT);}
    public static boolean active(Player p) {return p.isAlive()&&time(p)>0&&capacity(p)>0;}
    /** Recompute vanilla attribute operations without the active HP-to-attack conversion. */
    public static double attackWithoutActive(Player p) {
        var a=p.getAttribute(Attributes.ATTACK_DAMAGE);if(a==null)return 0;
        double base=a.getBaseValue();
        for(var m:a.getModifiers(AttributeModifier.Operation.ADDITION))if(!m.getId().equals(HomaCombat.ACTIVE))base+=m.getAmount();
        double total=base;
        for(var m:a.getModifiers(AttributeModifier.Operation.MULTIPLY_BASE))total+=base*m.getAmount();
        for(var m:a.getModifiers(AttributeModifier.Operation.MULTIPLY_TOTAL))total*=1+m.getAmount();
        return a.getAttribute().sanitizeValue(total);
    }
    public static boolean activate(Player p) {
        if(p.level().isClientSide||!p.isAlive()||p.isSpectator()||!HomaAttacks.holding(p)||cooldown(p)>0)return false;
        HomaCombat.updateAttributes(p);
        float value=(float)Math.min(Float.MAX_VALUE,attackWithoutActive(p)*3.981+3);
        var d=p.getEntityData();d.set(ArkDamage.HOMA_CAPACITY,value);d.set(ArkDamage.HOMA_MAX_CAPACITY,value);
        d.set(ArkDamage.HOMA_TIME,DURATION);d.set(ArkDamage.HOMA_COOLDOWN,COOLDOWN);p.getPersistentData().putInt(KEY,COOLDOWN);
        p.stopUsingItem();return true;
    }
    public static float absorb(LivingEntity e,float amount) {
        if(!(e instanceof Player p)||e.level().isClientSide||!Float.isFinite(amount)||amount<=0||!active(p))return amount;
        float blocked=Math.min(amount,capacity(p));var d=p.getEntityData();
        d.set(ArkDamage.HOMA_CAPACITY,capacity(p)-blocked);d.set(ArkDamage.HOMA_HIT,8);
        if(capacity(p)<=0)d.set(ArkDamage.HOMA_TIME,0);
        return amount-blocked;
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void damage(LivingDamageEvent e) {
        if(!ArkDamage.compatibilityEvent(e))e.setAmount(absorb(e.getEntity(),e.getAmount()));
    }
    @SubscribeEvent public static void tick(TickEvent.PlayerTickEvent e) {
        if(e.phase!=TickEvent.Phase.END||e.player.level().isClientSide)return;
        var p=e.player;var d=p.getEntityData();
        if(cooldown(p)>0)d.set(ArkDamage.HOMA_COOLDOWN,cooldown(p)-1);
        p.getPersistentData().putInt(KEY,cooldown(p));
        if(flash(p)>0)d.set(ArkDamage.HOMA_HIT,flash(p)-1);
        if(time(p)>0)d.set(ArkDamage.HOMA_TIME,p.isAlive()?time(p)-1:0);
        if(time(p)<=0)d.set(ArkDamage.HOMA_CAPACITY,0f);
        for(String key:java.util.List.of("HomaVolleyCooldown","HomaVaporCooldown")) {
            int remaining=p.getPersistentData().getInt(key);if(remaining>0)p.getPersistentData().putInt(key,remaining-1);
        }
    }
    @SubscribeEvent public static void join(net.minecraftforge.event.entity.EntityJoinLevelEvent e) {
        if(!e.getLevel().isClientSide&&e.getEntity() instanceof Player p)p.getEntityData().set(ArkDamage.HOMA_COOLDOWN,p.getPersistentData().getInt(KEY));
    }
    @SubscribeEvent public static void clonePlayer(PlayerEvent.Clone e) {
        e.getEntity().getEntityData().set(ArkDamage.HOMA_COOLDOWN,cooldown(e.getOriginal()));
        e.getEntity().getPersistentData().putInt(KEY,cooldown(e.getOriginal()));
        for(String key:java.util.List.of("HomaVolleyCooldown","HomaVaporCooldown"))
            e.getEntity().getPersistentData().putInt(key,e.getOriginal().getPersistentData().getInt(key));
        for(String key:java.util.List.of("HomaVolleyNext","HomaVaporNext"))
            e.getEntity().getPersistentData().putLong(key,e.getOriginal().getPersistentData().getLong(key));
    }
    private HomaShield() {}
}
