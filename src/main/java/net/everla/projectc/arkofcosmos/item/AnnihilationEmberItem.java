package net.everla.projectc.arkofcosmos.item;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Calamity's animated Annihilation Ember material. */
public final class AnnihilationEmberItem extends Item {
    public AnnihilationEmberItem() { super(new Properties().stacksTo(64).fireResistant()); }

    @Override public net.minecraft.world.item.Rarity getRarity(ItemStack stack) { return CalamityRarity.CALAMITY_RED.rarity; }
    @Override public Component getName(ItemStack stack) { return CalamityRarity.CALAMITY_RED.name(getDescriptionId(stack)); }
}
