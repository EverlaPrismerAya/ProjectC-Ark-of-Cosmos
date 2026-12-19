package net.everla.projectc.arkofcosmos.item;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class AuricBarItem extends Item {
    public AuricBarItem() { super(new Properties().stacksTo(64).fireResistant()); }
    @Override public net.minecraft.world.item.Rarity getRarity(ItemStack stack) { return CalamityRarity.BURNISHED_AURIC.rarity; }
    @Override public Component getName(ItemStack stack) { return CalamityRarity.BURNISHED_AURIC.name(getDescriptionId(stack)); }
}
