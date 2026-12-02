package net.everla.projectc.arkofcosmos.mixin.client.spear;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.everla.projectc.arkofcosmos.item.SpearItem;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Dynamic;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(value=LocalPlayer.class,priority=900)
public abstract class SpearMovementMixin {
    @ModifyExpressionValue(method={"aiStep","canStartSprinting"},at=@At(value="INVOKE",target="Lnet/minecraft/client/player/LocalPlayer;isUsingItem()Z"))
    private boolean spearUseEffects(boolean original) { LocalPlayer player=(LocalPlayer)(Object)this;return original&&!(player.getUseItem().getItem() instanceof SpearItem); }

    // VanillaBackport's default-priority mixin adds this helper and otherwise treats our spears as food.
    @Dynamic("Added by VanillaBackport 1.2.2 LocalPlayerMixin")
    @Inject(method="vb$isSlowDueToUsingItem",at=@At("HEAD"),cancellable=true,remap=false,require=0)
    private void ark$allowSpearSprinting(CallbackInfoReturnable<Boolean> cir) {
        LocalPlayer player=(LocalPlayer)(Object)this;
        if(player.getUseItem().getItem() instanceof SpearItem)cir.setReturnValue(false);
    }
}
