package net.everla.projectc.arkofcosmos.item;

import com.google.common.collect.*;
import java.util.List;
import net.everla.projectc.arkofcosmos.ProjectCCommonConfig;
import net.everla.projectc.arkofcosmos.combat.MahouProgress;
import net.everla.projectc.arkofcosmos.calamity.combat.GalaxiaRules;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.*;
import net.minecraft.world.level.Level;

public final class MurasamaItem extends SwordItem {
    private static final String EMPOWERED="MurasamaEmpowered";
    public MurasamaItem(){super(Tiers.NETHERITE,0,-2.4f,new Properties().stacksTo(1).fireResistant());}
    public static boolean empowered(ItemStack stack){return ProjectCCommonConfig.murasamaValue("empowerment_enabled")!=0&&stack.hasTag()&&stack.getTag().getBoolean(EMPOWERED);}
    public static float damage(ItemStack stack){return (float)ProjectCCommonConfig.murasamaValue(empowered(stack)?"empowered_base_damage":"base_damage");}
    public static boolean usesArkDamage(Player player){
        return ProjectCCommonConfig.murasamaValue("always_ark_damage")!=0
                ||ProjectCCommonConfig.murasamaValue("empowered_ark_damage")!=0
                &&ProjectCCommonConfig.murasamaValue("empowerment_enabled")!=0&&MahouProgress.defeated(player);
    }
    public static void updateProgress(ItemStack stack,Player player){
        boolean defeated=MahouProgress.defeated(player),cached=stack.hasTag()&&stack.getTag().getBoolean(EMPOWERED);
        if(cached!=defeated)stack.getOrCreateTag().putBoolean(EMPOWERED,defeated);
    }
    @Override public void inventoryTick(ItemStack stack,Level level,Entity entity,int slot,boolean selected){
        if(!level.isClientSide&&entity instanceof Player player)updateProgress(stack,player);
    }
    @Override public Component getName(ItemStack stack){
        return Component.empty().append(Component.translatable(getDescriptionId(stack)).withStyle(style->style.withColor(GalaxiaRules.NAME_COLOR)));
    }
    @Override public boolean isDamageable(ItemStack stack){return false;}
    @Override public boolean isEnchantable(ItemStack stack){return stack.getCount()==1;}
    @Override public boolean canApplyAtEnchantingTable(ItemStack stack,Enchantment enchantment){
        return enchantment!=Enchantments.UNBREAKING&&enchantment!=Enchantments.MENDING&&enchantment.category.canEnchant(this);
    }
    @Override public Multimap<Attribute,AttributeModifier> getAttributeModifiers(EquipmentSlot slot,ItemStack stack){
        if(slot!=EquipmentSlot.MAINHAND)return super.getAttributeModifiers(slot,stack);
        return ImmutableMultimap.of(Attributes.ATTACK_DAMAGE,new AttributeModifier(BASE_ATTACK_DAMAGE_UUID,"Weapon modifier",damage(stack)-1,AttributeModifier.Operation.ADDITION));
    }
    @Override public boolean onLeftClickEntity(ItemStack stack,Player player,Entity target){return true;}
    @Override public void appendHoverText(ItemStack stack,Level level,List<Component> lines,TooltipFlag flag){
        for(int line=1;line<=3;line++)lines.add(Component.translatable("murasama.description."+line).withStyle(net.minecraft.ChatFormatting.GRAY));
        lines.add(Component.empty());
        lines.add(Component.translatable("murasama.description.quote").withStyle(net.minecraft.ChatFormatting.RED,net.minecraft.ChatFormatting.BOLD));
    }
}
