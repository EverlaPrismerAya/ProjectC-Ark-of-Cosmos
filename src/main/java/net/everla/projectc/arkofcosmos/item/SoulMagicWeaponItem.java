package net.everla.projectc.arkofcosmos.item;

import com.Polarice3.Goety.common.enchantments.ModEnchantments;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.*;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.world.item.*;

/** Shared Goety damage, soul fees and focus enchantment rules. Loaded only with Goety. */
public abstract class SoulMagicWeaponItem extends Item {
    private final String weaponId;
    protected SoulMagicWeaponItem(String weaponId, Properties properties){super(properties);this.weaponId=weaponId;}
    public int soulCost(){return (int)net.everla.projectc.arkofcosmos.ProjectCCommonConfig.value("weapons."+weaponId+".soul_cost");}
    public float damage(){return net.everla.projectc.arkofcosmos.ProjectCCommonConfig.damage(weaponId);}
    public int soulCost(ItemStack stack){return Math.max(1,(int)Math.ceil(soulCost()*Math.max(0,1-.1*EnchantmentHelper.getItemEnchantmentLevel(ModEnchantments.DURATION.get(),stack))));}
    public float damage(ItemStack stack){return damage()*(1+.1f*EnchantmentHelper.getItemEnchantmentLevel(ModEnchantments.POTENCY.get(),stack));}
    // Apotheosis recognizes positive main-hand attack damage as its sword loot category.
    @Override public Multimap<Attribute,AttributeModifier> getAttributeModifiers(EquipmentSlot slot,ItemStack stack){
        return slot==EquipmentSlot.MAINHAND?ImmutableMultimap.of(Attributes.ATTACK_DAMAGE,
                new AttributeModifier(BASE_ATTACK_DAMAGE_UUID,"Weapon modifier",damage()-1,AttributeModifier.Operation.ADDITION))
                :super.getAttributeModifiers(slot,stack);
    }
    public float damage(ItemStack stack,Player player){
        return (float)castingAttribute(stack,player,Attributes.ATTACK_DAMAGE)*(1+.1f*EnchantmentHelper.getItemEnchantmentLevel(ModEnchantments.POTENCY.get(),stack));
    }
    public static double castingAttribute(ItemStack stack,Player player,Attribute attribute){
        return net.everla.projectc.arkofcosmos.combat.PlayerWeaponDamage.attributeValue(player,stack,attribute);
    }
    public static double rangeScale(ItemStack stack,Player player){return Math.max(.01,castingAttribute(stack,player,net.minecraftforge.common.ForgeMod.ENTITY_REACH.get())/3);}
    public static double speedScale(ItemStack stack,Player player){return Math.max(.01,castingAttribute(stack,player,Attributes.ATTACK_SPEED)/4);}
    @Override public int getEnchantmentValue(){return 15;}
    @Override public boolean isEnchantable(ItemStack stack){return stack.getCount()==1;}
    @Override public boolean canApplyAtEnchantingTable(ItemStack stack,Enchantment enchantment){return enchantment==ModEnchantments.POTENCY.get()||enchantment==ModEnchantments.DURATION.get();}
}
