package net.everla.projectc.arkofcosmos.item;

import net.everla.projectc.arkofcosmos.combat.vanilla.SpearMaterial;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import java.util.List;

public final class SiriusItem extends SpearItem {
    public SiriusItem() { super(SpearMaterial.VALUES[6],1.5); }
    @Override public net.minecraft.world.item.Rarity getRarity(ItemStack stack) { return CalamityRarity.PURE_GREEN.rarity; }
    @Override public Component getName(ItemStack stack) { return CalamityRarity.PURE_GREEN.name(getDescriptionId(stack)); }
    @Override public void appendHoverText(ItemStack stack,Level level,List<Component> lines,TooltipFlag flag) {
        lines.add(Component.translatable("sirius.description",Component.keybind("key.arkofcosmos.dash")));
    }
}
