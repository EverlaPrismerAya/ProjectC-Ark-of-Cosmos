package net.everla.projectc.arkofcosmos.combat;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;

/** Launch-time player attributes; acquiring another target never grants another lifetime bonus. */
public final class HomingAttributes {
    public final double turnScale;
    private final double lifetimeScale;
    private boolean extended;

    public HomingAttributes(double turnScale,double lifetimeScale){
        this.turnScale=Double.isFinite(turnScale)?Math.max(.01,turnScale):1;
        this.lifetimeScale=Double.isFinite(lifetimeScale)?Math.max(1,lifetimeScale):1;
    }
    public static HomingAttributes capture(LivingEntity owner,ItemStack weapon){
        if(!(owner instanceof Player))return new HomingAttributes(1,1);
        return new HomingAttributes(PlayerWeaponDamage.attributeValue(owner,weapon,Attributes.ATTACK_SPEED)/4,
                PlayerWeaponDamage.attributeValue(owner,weapon,ForgeMod.ENTITY_REACH.get())/3);
    }
    public int duration(int frames){return (int)Math.min(Integer.MAX_VALUE,Math.ceil(frames*lifetimeScale));}
    public int lock(int remaining){
        if(extended)return remaining;
        extended=true;return duration(remaining);
    }
    /** Accelerate the turn while retaining the original AI's acceleration/deceleration. */
    public Vec3 blend(Vec3 velocity,Vec3 desired,double weight){
        Vec3 baseline=velocity.lerp(desired,weight);
        if(turnScale==1)return baseline;
        return velocity.lerp(desired,1-Math.pow(1-weight,turnScale)).normalize().scale(baseline.length());
    }
}
