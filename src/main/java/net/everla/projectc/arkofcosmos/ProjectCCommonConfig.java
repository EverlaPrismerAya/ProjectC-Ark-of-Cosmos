package net.everla.projectc.arkofcosmos;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.event.ItemAttributeModifierEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.server.ServerLifecycleHooks;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.Locale;
import net.everla.projectc.arkofcosmos.entity.MahouInfernumAttackEntity;
import net.everla.projectc.arkofcosmos.entity.MahouInfernumSummonEntity;

/** Forge watches the common TOML; snapshots also synchronize item panels and boss bars. */
@Mod.EventBusSubscriber(modid=ArkOfCosmos.MOD_ID)
public final class ProjectCCommonConfig {
    private ProjectCCommonConfig() {}
    public static final ForgeConfigSpec SPEC;
    private static final Map<String,ForgeConfigSpec.ConfigValue<?>> VALUES=new LinkedHashMap<>();
    private static volatile Map<String,Double> current;
    private static volatile boolean remoteValues;
    private static volatile net.minecraftforge.fml.config.ModConfig loadedConfig;
    private static volatile java.nio.file.attribute.FileTime modified;
    static {
        var b=new ForgeConfigSpec.Builder();
        b.push("boss").push("mahou");
        define(b,"health",1440,1,1000000000,"Maximum health");
        define(b,"skill_damage_multiplier",1,0,100,"Base skill damage multiplier");
        b.push("attacks");
        for(var kind:MahouInfernumAttackEntity.Kind.values()) {
            // Telegraphs, emitters and decorative objects never deal direct damage.
            if(switch(kind){case BOMB,WARNING,BOMB_WARNING,PILLAR_WARNING,ORB,RITUAL,HEART_STAR->false;default->true;})
                define(b,kind.name().toLowerCase(Locale.ROOT),1,0,100,"Infernum "+kind.name()+" damage multiplier, multiplied by skill_damage_multiplier");
        }
        b.pop().push("contact");
        define(b,"boss",1,0,100,"Boss charge contact damage multiplier, multiplied by skill_damage_multiplier");
        for(var kind:MahouInfernumSummonEntity.Kind.values())
            define(b,kind.name().toLowerCase(Locale.ROOT),1,0,100,"Infernum "+kind.name()+" contact damage multiplier, multiplied by skill_damage_multiplier");
        b.pop();
        b.pop().push("fourth_calamity");
        var bars=b.comment("Number of health bars. Total health = health_bars * bar_health").defineInRange("health_bars",44,1,10000);
        VALUES.put(String.join(".",bars.getPath()),bars);
        define(b,"bar_health",20,1,1000000,"Health per bar");
        define(b,"skill_damage_multiplier",1,0,100,"Attack damage multiplier, including vanilla melee attacks, projectiles, and end crystal explosions");
        b.push("skills");
        for(String skill:new String[]{"melee","spear","mace","arrow","trident","wind_charge","explosion","other"})
            define(b,skill,1,0,100,"Damage multiplier for this attack type, multiplied by skill_damage_multiplier");
        b.pop();
        b.pop().push("calamitas");
        define(b,"enchant_cost",32,0,4096,"Emerald cost for applying one witch curse");
        define(b,"disenchant_cost",8,0,4096,"Emerald cost for removing one witch curse");
        define(b,"apollyon_replacement_chance",.01,0,1,"Chance to replace a newly summoned Apollyon in the Nether with Calamitas; 0 disables replacement, 1 always replaces. Loaded entities are never rerolled");
        define(b,"health_multiplier",.002,.0002,100,"Source health conversion; shared by Calamitas and her summons. Calamitas maximum health is at least 100");
        define(b,"damage_multiplier",.24,0,100,"Source damage conversion: original / 1000 * 240; before the shared Mahou damage policy");
        define(b,"armor_multiplier",.1,0,1,"Source defense conversion to native Minecraft armor points");
        define(b,"movement_multiplier",1,.01,100,"Movement conversion after pixels_per_block; does not change the source clock");
        define(b,"pixels_per_block",16,1,256,"Source pixels per Minecraft block; captured at encounter creation");
        b.push("skills");
        for(String skill:new String[]{"contact","dart","hellblast","fireblast","gigablast","wave","maelstrom","fist","slash"})
            define(b,skill,1,0,100,"Independent attack multiplier, multiplied by damage_multiplier");
        b.pop();
        b.pop().pop();
        SatsukiConfig.define(b);
        b.push("weapons");
        b.push("sirius");
        define(b,"shield_capacity",30,0,1000000,"Sirius shield base capacity before the maximum-health bonus");
        define(b,"shield_max_health_ratio",.5,0,1000000,"Sirius shield maximum-health multiplier at activation; 0.5 = 50%");
        b.pop();
        b.push("murasama");
        define(b,"base_damage",8,.01,1000000,"Panel damage before empowerment; also sets the first two slashes, with 1.5x damage on the third slash");
        flag(b,"empowerment_enabled",true,"Enable empowered damage and triple slash range for players who have defeated the Supreme Mahou Tsukai");
        define(b,"loot_chance",.1,0,1,"Stronghold chest fallback chance after the personal first-chest guarantee is spent and before the hidden acquisition advancement is earned; does not change the guaranteed first chest");
        define(b,"empowered_base_damage",22,.01,1000000,"Panel damage while empowered; the third slash deals 1.5x this value");
        flag(b,"empowered_ark_damage",true,"Use ArkDamage while empowerment is enabled and the wielder has defeated the Supreme Mahou Tsukai");
        flag(b,"always_ark_damage",false,"Always use ArkDamage, overriding empowered_ark_damage and ignoring empowerment eligibility; does not grant empowered damage or range");
        b.pop();
        String[] ids={"fractured_ark","ark_of_the_ancients","ark_of_the_elements","ark_of_cosmos","ark_of_the_old_one","broken_biome_blade","biome_blade","true_biome_blade","galaxia","violence","rancor","gruesome_eminence","bejeweled_staff","first_fractal","zenith"};
        double[] damage={4,6,7,16,20,5,7,9.5,16,24.25,18,36,8,19,19};
        for(int i=0;i<ids.length;i++) {
            b.push(ids[i]);
            define(b,"base_damage",damage[i],.01,1000000,"Base attack damage");
            define(b,"attack_speed",4,.01,1000,"Displayed attack speed");
            b.pop();
        }
        b.push("rancor");
        define(b,"soul_cost",25,1,1000000,"Base soul cost before enchantments and soul discounts");
        b.pop().push("gruesome_eminence");
        define(b,"soul_cost",30,1,1000000,"Base soul cost before enchantments and soul discounts");
        b.pop().push("bejeweled_staff");
        define(b,"soul_cost",15,1,1000000,"Soul cost per three-bolt volley before enchantments and soul discounts");
        b.pop();
        b.pop().push("integration");
        define(b,"end_halo_trip_chance",.05,0,1,"Chance for a player wearing the Halo of the End to trip when taking sweet berry bush damage, checked at most once every 10 ticks");
        b.pop().push("combat_boost");
        b.push("rage");
        define(b,"damage_multiplier",1.35,0,100,"Attack damage factor; excess over 1 adds to other MULTIPLY_BASE bonuses");
        define(b,"duration_ticks",180,1,72000,"Base duration before permanent upgrades; each upgrade adds 20 ticks");
        define(b,"required_charge",100,1,100,"Full meter and activation charge");
        define(b,"charge_ticks",900,1,720000,"Ticks to fill at maximum normal-enemy proximity; bosses divide this time by boss_charge_multiplier");
        define(b,"decay_ticks",600,1,720000,"Ticks to drain a full meter");
        define(b,"combat_delay_ticks",200,0,720000,"Ticks after dealing or taking damage before rage fades; proximity alone does not grant this delay");
        define(b,"proximity_radius",50,1,256,"Maximum proximity rage distance from the enemy hitbox in blocks");
        define(b,"full_charge_radius",10,0,256,"Hitbox distance for maximum proximity rage");
        define(b,"boss_charge_multiplier",3,1,100,"Proximity charge multiplier for bosses; enemies never stack");
        define(b,"upgrade_count",3,0,3,"Permanent rage boosters already applied; each adds 20 ticks to duration_ticks, maximum 3");
        b.pop();
        b.push("adrenaline");
        define(b,"damage_multiplier",3.45,0,100,"Attack damage factor; excess over 1 adds to rage and other MULTIPLY_BASE bonuses");
        define(b,"duration_ticks",100,1,72000,"Effect duration in ticks");
        define(b,"required_charge",10000,1,10000,"Full meter and activation charge");
        define(b,"charge_ticks",600,1,720000,"Ticks to fill near a boss");
        define(b,"decay_ticks",20,1,720000,"Ticks to drain without a boss");
        define(b,"detection_radius",128,1,256,"Boss detection box half size in blocks");
        define(b,"hurt_pause_ticks",20,0,720000,"Charging pause after damage in ticks");
        b.pop();
        b.pop();SPEC=b.build();
        Map<String,Double> defaults=new LinkedHashMap<>();
        VALUES.forEach((key,value)->defaults.put(key,number(value.getDefault())));current=Map.copyOf(defaults);
    }
    static void define(ForgeConfigSpec.Builder b,String name,double value,double min,double max,String comment) {
        var entry=b.comment(comment).defineInRange(name,value,min,max);
        VALUES.put(String.join(".",entry.getPath()),entry);
    }
    static void flag(ForgeConfigSpec.Builder b,String name,boolean value,String comment) {
        var entry=b.comment(comment).define(name,value);VALUES.put(String.join(".",entry.getPath()),entry);
    }
    private static double number(Object value){return value instanceof Boolean flag?(flag?1:0):((Number)value).doubleValue();}
    public static double value(String key) { return current.get(key); }
    public static double boost(String system,String key) { return value("combat_boost."+system+"."+key); }
    public static double calamitasValue(String key) { return value("boss.calamitas."+key); }
    public static double murasamaValue(String key) { return value("weapons.murasama."+key); }
    public static double calamitasDamage(String skill,double sourceDamage) {
        return sourceDamage*calamitasValue("damage_multiplier")*calamitasValue("skills."+skill);
    }
    public static float damage(String item) { return (float)value("weapons."+item+".base_damage"); }
    public static int bars() { return (int)value("boss.fourth_calamity.health_bars"); }
    public static double fourthHealth() { return bars()*value("boss.fourth_calamity.bar_health"); }
    public static float bossDamage(net.minecraft.world.entity.LivingEntity target,net.minecraft.world.damagesource.DamageSource source,float amount) {
        boolean mahou=source.getEntity() instanceof net.everla.projectc.arkofcosmos.entity.MahouTsukaiEntity;
        var fourth=net.everla.projectc.arkofcosmos.combat.CalamityAttackGuard.damageOwner(source);
        if(!mahou&&(fourth==null||target==fourth))return amount;
        String boss=mahou?"mahou":"fourth_calamity",skill="other";
        var direct=source.getDirectEntity();
        if(mahou) {
            String key=null;
            if(direct instanceof MahouInfernumAttackEntity attack)
                key="attacks."+attack.kind().name().toLowerCase(Locale.ROOT);
            else if(direct instanceof MahouInfernumSummonEntity summon)
                key="contact."+summon.kind().name().toLowerCase(Locale.ROOT);
            else if(direct==source.getEntity())key="contact.boss";
            // Unknown/legacy sources receive only the shared multiplier, never a removed skill key.
            double multiplier=key==null?1:current.getOrDefault("boss.mahou."+key,1d);
            var mage=(net.everla.projectc.arkofcosmos.entity.MahouTsukaiEntity)source.getEntity();
            return (float)(amount*mage.outgoingDamageMultiplier()*value("boss.mahou.skill_damage_multiplier")*multiplier);
        } else {
            if(source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION))skill="explosion";
            else if(source.typeHolder().unwrapKey().map(key->key.location().toString()).orElse("").equals("arkofcosmos:wind_charge"))skill="wind_charge";
            else skill=switch(source.getMsgId()) {
                case "spear"->"spear";case "mace_smash"->"mace";case "arrow"->"arrow";
                case "trident"->"trident";case "wind_charge"->"wind_charge";
                default->direct==fourth?(fourth.getMainHandItem().getItem() instanceof net.everla.projectc.arkofcosmos.item.MaceItem?"mace":"melee"):"other";
            };
        }
        return (float)(amount*value("boss."+boss+".skill_damage_multiplier")*value("boss."+boss+".skills."+skill));
    }
    public static CompoundTag snapshot() {
        var tag=new CompoundTag();current.forEach(tag::putDouble);return tag;
    }
    public static void receive(CompoundTag tag) {
        remoteValues=ServerLifecycleHooks.getCurrentServer()==null;
        Map<String,Double> values=new LinkedHashMap<>();
        VALUES.forEach((key,spec)->values.put(key,tag.contains(key)?tag.getDouble(key):number(spec.getDefault())));
        current=Map.copyOf(values);
    }
    public static void localValues() {
        Map<String,Double> values=new LinkedHashMap<>();VALUES.forEach((key,value)->values.put(key,number(value.get())));
        current=Map.copyOf(values);
    }
    public static void disconnected() { remoteValues=false;localValues(); }
    @Mod.EventBusSubscriber(modid=ArkOfCosmos.MOD_ID,bus=Mod.EventBusSubscriber.Bus.MOD)
    public static final class Reload {
        @SubscribeEvent public static void changed(ModConfigEvent event) {
            if(event.getConfig().getSpec()!=SPEC||event instanceof ModConfigEvent.Unloading)return;
            if(remoteValues&&ServerLifecycleHooks.getCurrentServer()==null)return;
            loadedConfig=event.getConfig();
            try { modified=java.nio.file.Files.getLastModifiedTime(loadedConfig.getFullPath()); }
            catch(java.io.IOException exception) { modified=null; }
            localValues();
            var server=ServerLifecycleHooks.getCurrentServer();
            if(server!=null)server.execute(()->{
                for(var level:server.getAllLevels())for(var entity:level.getAllEntities())applyHealth(entity);
                for(var player:server.getPlayerList().getPlayers())net.everla.projectc.arkofcosmos.network.ArkNetwork.commonConfig(player,snapshot());
            });
        }
    }
    // NightConfig 3.6.4 drops coalesced MODIFY events (count > 1), common with Windows editors.
    @SubscribeEvent public static void watch(net.minecraftforge.event.TickEvent.ServerTickEvent event) {
        if(event.phase!=net.minecraftforge.event.TickEvent.Phase.END||loadedConfig==null||event.getServer().getTickCount()%20!=0)return;
        try {
            var stamp=java.nio.file.Files.getLastModifiedTime(loadedConfig.getFullPath());
            if(stamp.equals(modified))return;
            if(loadedConfig.getConfigData() instanceof com.electronwill.nightconfig.core.file.CommentedFileConfig file) {
                file.load();
                if(!SPEC.isCorrect(file)) { SPEC.correct(file);file.save(); }
                SPEC.afterReload();Reload.changed(new ModConfigEvent.Reloading(loadedConfig));
            }
        } catch(java.io.IOException|RuntimeException exception) {
            org.slf4j.LoggerFactory.getLogger(ProjectCCommonConfig.class).warn("Cannot reload projectc-common.toml; keeping the last valid values",exception);
            try { modified=java.nio.file.Files.getLastModifiedTime(loadedConfig.getFullPath()); }
            catch(java.io.IOException ignored) { modified=null; }
        }
    }
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if(event.getEntity() instanceof ServerPlayer player)net.everla.projectc.arkofcosmos.network.ArkNetwork.commonConfig(player,snapshot());
    }
    @SubscribeEvent public static void join(EntityJoinLevelEvent event) { if(!event.getLevel().isClientSide)applyHealth(event.getEntity()); }
    private static void applyHealth(net.minecraft.world.entity.Entity entity) {
        if(entity instanceof net.everla.projectc.arkofcosmos.combat.SatsukiBoss boss)boss.applyConfiguredHealth();
        if(entity instanceof net.everla.projectc.arkofcosmos.entity.MahouTsukaiEntity boss)boss.applyConfiguredHealth();
        if(entity instanceof net.everla.projectc.arkofcosmos.entity.FourthCalamityEntity boss)boss.applyConfiguredHealth();
        if(entity instanceof net.minecraft.world.entity.LivingEntity living) {
            for(var effect:java.util.List.of(net.everla.projectc.arkofcosmos.revengeance.RevengeanceModMobEffects.RAGE_EFFECT.get(),net.everla.projectc.arkofcosmos.revengeance.RevengeanceModMobEffects.ADRENALINE_EFFECT.get())) {
                var active=living.getEffect(effect);
                if(active!=null) {
                    effect.removeAttributeModifiers(living,living.getAttributes(),active.getAmplifier());
                    effect.addAttributeModifiers(living,living.getAttributes(),active.getAmplifier());
                }
            }
            var stack=living.getMainHandItem();var id=ForgeRegistries.ITEMS.getKey(stack.getItem());
            if(id!=null&&id.getNamespace().equals(ArkOfCosmos.MOD_ID)&&current.containsKey("weapons."+id.getPath()+".base_damage")) {
                var modifiers=stack.getAttributeModifiers(EquipmentSlot.MAINHAND);
                living.getAttributes().removeAttributeModifiers(modifiers);
                living.getAttributes().addTransientAttributeModifiers(modifiers);
            }
        }
    }
    @SubscribeEvent public static void attributes(ItemAttributeModifierEvent event) {
        if(event.getSlotType()!=EquipmentSlot.MAINHAND)return;
        var id=ForgeRegistries.ITEMS.getKey(event.getItemStack().getItem());
        if(id==null||!id.getNamespace().equals(ArkOfCosmos.MOD_ID)||!current.containsKey("weapons."+id.getPath()+".attack_speed"))return;
        for(var modifier:java.util.List.copyOf(event.getModifiers().get(Attributes.ATTACK_SPEED)))
            if(modifier.getId().equals(java.util.UUID.fromString("FA233E1C-4180-4865-B01B-BCCE9785ACA3")))event.removeModifier(Attributes.ATTACK_SPEED,modifier);
        event.addModifier(Attributes.ATTACK_SPEED,new AttributeModifier(java.util.UUID.fromString("FA233E1C-4180-4865-B01B-BCCE9785ACA3"),"Weapon modifier",value("weapons."+id.getPath()+".attack_speed")-4,AttributeModifier.Operation.ADDITION));
        // These two items already provide live damage with Item's canonical UUID instance.
        // Vanilla's green total-damage tooltip compares that UUID by identity.
        if("ark_of_the_old_one".equals(id.getPath())) {
            for(var modifier:java.util.List.copyOf(event.getModifiers().get(Attributes.ATTACK_DAMAGE)))
                if(modifier.getId().equals(java.util.UUID.fromString("CB3F55D3-645C-4F38-A497-9C13A33DB5CF")))event.removeModifier(Attributes.ATTACK_DAMAGE,modifier);
            event.addModifier(Attributes.ATTACK_DAMAGE,new AttributeModifier(java.util.UUID.fromString("CB3F55D3-645C-4F38-A497-9C13A33DB5CF"),"Weapon modifier",damage(id.getPath())-1,AttributeModifier.Operation.ADDITION));
        }
    }
}
