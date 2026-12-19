package net.everla.projectc.arkofcosmos.combat;

import net.everla.projectc.arkofcosmos.util.AttackFrame;
import net.everla.projectc.arkofcosmos.item.MurasamaItem;
import net.minecraft.world.phys.*;

/** Calamity's 60 Hz, 14-frame holdout, at 32 source pixels per block. */
public final class MurasamaMotion {
    private MurasamaMotion(){}
    public static final double PIXELS_PER_BLOCK=32;
    public static final double CENTER_OFFSET=80/PIXELS_PER_BLOCK;
    public static double reach(net.minecraft.world.entity.player.Player player,net.minecraft.world.item.ItemStack weapon){
        return ratio(PlayerWeaponDamage.attributeValue(player,weapon,net.minecraftforge.common.ForgeMod.ENTITY_REACH.get()),3)*(MurasamaItem.empowered(weapon)?3:1);
    }
    public static double speed(net.minecraft.world.entity.player.Player player,net.minecraft.world.item.ItemStack weapon){
        return ratio(PlayerWeaponDamage.attributeValue(player,weapon,net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_SPEED),4);
    }
    private static double ratio(double value,double baseline){return Double.isFinite(value)?Math.max(.01,value/baseline):1;}
    public static int frame(int step){return (10+step/3)%14;}
    public static boolean slashing(int frame){return frame==10||frame==0||frame==6;}
    public static float damage(int frame,net.minecraft.world.item.ItemStack weapon){return MurasamaItem.damage(weapon)*(frame==6?1.5f:1);}
    public static double halfSize(int frame){return (frame==6?168:108)/PIXELS_PER_BLOCK;}
    public static double roll(int frame){return Math.toRadians(frame==10?20:frame==0?-20:0);}
    public static AttackFrame plane(AttackFrame view,int frame){
        double a=roll(frame);
        return new AttackFrame(view.forward(),view.right().scale(Math.cos(a)).add(view.normal().scale(Math.sin(a))));
    }
    /** Exact OBB/AABB separating-axis test, including the nine edge cross products. */
    public static boolean intersects(AABB box,Vec3 center,AttackFrame plane,int frame){
        return intersects(box,center,plane,frame,1);
    }
    public static boolean intersects(AABB box,Vec3 center,AttackFrame plane,int frame,double reach){
        Vec3[] axes={plane.forward(),plane.right(),plane.normal()};
        Vec3[] world={new Vec3(1,0,0),new Vec3(0,1,0),new Vec3(0,0,1)};
        double[] extent={halfSize(frame)*reach,halfSize(frame)*reach,.5};
        Vec3 d=box.getCenter().subtract(center);
        double[] b={box.getXsize()/2,box.getYsize()/2,box.getZsize()/2};
        for(Vec3 a:axes)if(separated(a,d,axes,extent,b))return false;
        for(Vec3 a:world)if(separated(a,d,axes,extent,b))return false;
        for(Vec3 a:axes)for(Vec3 w:world)if(separated(a.cross(w),d,axes,extent,b))return false;
        return true;
    }
    private static boolean separated(Vec3 axis,Vec3 d,Vec3[] axes,double[] e,double[] b){
        double radius=Math.abs(axis.x)*b[0]+Math.abs(axis.y)*b[1]+Math.abs(axis.z)*b[2];
        for(int i=0;i<3;i++)radius+=Math.abs(axis.dot(axes[i]))*e[i];
        return Math.abs(d.dot(axis))>radius+1e-9;
    }
}
