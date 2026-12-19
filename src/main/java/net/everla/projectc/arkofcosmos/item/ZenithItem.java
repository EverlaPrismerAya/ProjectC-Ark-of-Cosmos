package net.everla.projectc.arkofcosmos.item;

import com.google.common.collect.*;
import java.util.List;
import net.everla.projectc.arkofcosmos.ProjectCCommonConfig;
import net.everla.projectc.arkofcosmos.combat.InnateEnchantment;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.*;
import net.minecraft.world.level.Level;

public final class ZenithItem extends SwordItem {
    public ZenithItem() { super(Tiers.NETHERITE,0,-2.4f,new Properties().stacksTo(1).fireResistant()); }
    @Override public boolean isDamageable(ItemStack stack) { return false; }
    @Override public boolean isEnchantable(ItemStack stack) { return stack.getCount()==1; }
    @Override public boolean canApplyAtEnchantingTable(ItemStack stack,Enchantment enchantment) {
        return enchantment!=Enchantments.UNBREAKING&&enchantment!=Enchantments.MENDING&&enchantment.category.canEnchant(this);
    }
    @Override public Multimap<Attribute,AttributeModifier> getAttributeModifiers(EquipmentSlot slot,ItemStack stack) {
        if(slot!=EquipmentSlot.MAINHAND)return super.getAttributeModifiers(slot,stack);
        return ImmutableMultimap.of(Attributes.ATTACK_DAMAGE,new AttributeModifier(BASE_ATTACK_DAMAGE_UUID,
                "Weapon modifier",ProjectCCommonConfig.damage("zenith")-1,AttributeModifier.Operation.ADDITION));
    }
    @Override public boolean onLeftClickEntity(ItemStack stack,Player player,Entity target) { return true; }
    @Override public net.minecraft.world.item.Rarity getRarity(ItemStack stack) { return CalamityRarity.BURNISHED_AURIC.rarity; }
    @Override public Component getName(ItemStack stack) { return CalamityRarity.BURNISHED_AURIC.name(getDescriptionId(stack)); }
    @Override public void appendHoverText(ItemStack stack,Level level,List<Component> lines,TooltipFlag flag) {
        InnateEnchantment.appendTooltip(stack,lines);
        lines.add(Component.translatable("zenith.use",Component.keybind("key.attack")).withStyle(net.minecraft.ChatFormatting.GRAY));
    }
}
