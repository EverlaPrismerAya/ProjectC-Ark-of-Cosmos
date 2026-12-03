package net.everla.projectc.arkofcosmos.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.everla.projectc.arkofcosmos.HomaContent;
import net.everla.projectc.arkofcosmos.client.homa.HomaAttackVisuals;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** First- and third-person held models yield only while the attack renderer draws the staff. */
@Mixin(ItemInHandRenderer.class)
public abstract class HomaHeldItemMixin {
    @Inject(method="renderItem",at=@At("HEAD"),cancellable=true)
    private void homaHeld(LivingEntity owner,ItemStack stack,ItemDisplayContext context,boolean left,
                          PoseStack pose,MultiBufferSource buffers,int light,CallbackInfo ci) {
        if(stack.is(HomaContent.HOMA_STAFF.get())&&owner.getMainHandItem().is(HomaContent.HOMA_STAFF.get())
                &&left==(owner.getMainArm()==HumanoidArm.LEFT)
                &&(context==ItemDisplayContext.FIRST_PERSON_RIGHT_HAND||context==ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                    ||context==ItemDisplayContext.THIRD_PERSON_RIGHT_HAND||context==ItemDisplayContext.THIRD_PERSON_LEFT_HAND)
                &&HomaAttackVisuals.animating(owner))ci.cancel();
    }
}
