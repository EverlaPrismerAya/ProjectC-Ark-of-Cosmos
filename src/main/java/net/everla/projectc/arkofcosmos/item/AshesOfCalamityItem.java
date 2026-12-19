package net.everla.projectc.arkofcosmos.item;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class AshesOfCalamityItem extends Item {
    public AshesOfCalamityItem() { super(new Properties()); }

    @Override public net.minecraft.world.item.Rarity getRarity(ItemStack stack) { return CalamityRarity.LIME.rarity; }
    @Override public Component getName(ItemStack stack) { return CalamityRarity.LIME.name(getDescriptionId(stack)); }
}
