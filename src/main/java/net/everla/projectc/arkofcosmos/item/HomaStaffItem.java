package net.everla.projectc.arkofcosmos.item;

import java.util.List;
import net.everla.projectc.arkofcosmos.homa.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;

public final class HomaStaffItem extends SwordItem {
    public HomaStaffItem() {
        super(new Tier() {
            public int getUses() { return 0; }
            public float getSpeed() { return 4; }
            public float getAttackDamageBonus() { return 3.7f; }
            public int getLevel() { return 4; }
            public int getEnchantmentValue() { return 2; }
            public Ingredient getRepairIngredient() { return Ingredient.of(Items.NETHERITE_INGOT); }
        }, 3, -2f, new Properties().fireResistant().rarity(ProcedureRarity.RAINBOW));
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND || !player.isAlive() || player.isSpectator()) return InteractionResultHolder.fail(stack);
        if(player.isShiftKeyDown()) {
            if(HomaShield.cooldown(player)>0)return InteractionResultHolder.fail(stack);
            if(!level.isClientSide)HomaShield.activate(player);
        } else {
            if(HomaAttacks.cooldown(player,HomaRules.SKILL)>0)return InteractionResultHolder.fail(stack);
            if(!level.isClientSide)HomaCombat.activate(player,stack);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override public Component getName(ItemStack stack) {
        return super.getName(stack).copy().withStyle(style -> style.withFont(ProcedureRarity.FONT));
    }
    @Override public Rarity getRarity(ItemStack stack) { return ProcedureRarity.RAINBOW; }

    @Override public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, level, lines, flag);
        boolean details = net.minecraftforge.fml.DistExecutor.unsafeCallWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> net.minecraft.client.gui.screens.Screen.hasShiftDown()) == Boolean.TRUE;
        if (!details) {
            lines.add(Component.translatable("item.arkofcosmos.homa_staff.intro").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
            lines.add(Component.translatable("item.arkofcosmos.homa_staff.shift").withStyle(net.minecraft.ChatFormatting.GRAY));
        } else {
            for (String line : Component.translatable("item.arkofcosmos.homa_staff.story").getString().split("\n", -1))
                lines.add(Component.literal(line).withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    }
    @Override public boolean isDamageable(ItemStack stack) { return false; }
    @Override public boolean isBarVisible(ItemStack stack) { return false; }
}
