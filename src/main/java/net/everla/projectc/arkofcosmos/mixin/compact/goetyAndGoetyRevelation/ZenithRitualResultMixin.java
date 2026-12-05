package net.everla.projectc.arkofcosmos.mixin.compact.goetyAndGoetyRevelation;

import net.everla.projectc.arkofcosmos.ArkOfCosmos;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.*;

/** Goety can inherit activation-item enchantments globally; Zenith always consumes swords into a fresh item. */
@Pseudo
@Mixin(targets="com.Polarice3.Goety.common.ritual.CraftItemRitual",remap=false,priority=900)
public abstract class ZenithRitualResultMixin {
    @ModifyArg(method="finish",at=@At(value="INVOKE",target="Lnet/minecraftforge/items/IItemHandler;insertItem(ILnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/item/ItemStack;"),index=1)
    private ItemStack zenith$freshResult(ItemStack result) {
        return result.is(ArkOfCosmos.ZENITH.get())?ArkOfCosmos.ZENITH.get().getDefaultInstance():result;
    }
}
