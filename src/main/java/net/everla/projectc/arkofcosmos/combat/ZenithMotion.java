package net.everla.projectc.arkofcosmos.combat;

import net.everla.projectc.arkofcosmos.util.AttackFrame;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Terraria projectile 933 / AI_182; distances are blocks, time is source motion updates. */
public final class ZenithMotion {
    private ZenithMotion() {}
    public static double clamp(double v) { return Math.max(0,Math.min(1,v)); }
    public static Vec3 limit(Vec3 center,Vec3 point) {
        Vec3 offset=point.subtract(center);
        return center.add(offset.lengthSqr()>1024?offset.normalize().scale(32):offset);
    }
    public static AttackFrame plane(AttackFrame view,double roll,Vec3 aim) {
        Vec3 side=view.right().scale(Math.cos(roll)).add(view.normal().scale(Math.sin(roll)));
        Vec3 forward=aim.lengthSqr()<1e-10?view.forward():aim.normalize();
        side=side.subtract(forward.scale(side.dot(forward)));
        if(side.lengthSqr()<1e-10)side=view.normal().cross(forward);
        return new AttackFrame(forward,side.normalize());
    }
    public static double speed(double distance) { return .7+1.3*clamp(1-distance*16/900); }
    public static double opacity(double time) { return clamp(time/5)*clamp((120-time)/5); }
    public static double swordOpacity(double time) { return clamp(time/20)*clamp((68-time)/8); }
    public record Sample(Vec3 position,double angle) {}
    public static Sample sample(Vec3 center,AttackFrame frame,double distance,double curve,int direction,double time) {
        double near=clamp(1-distance*16/900),progress=clamp(time/60);
        double theta=Math.PI+direction*progress*Math.PI*2;
        double radius=Math.max(60d/16,distance/2+clamp((progress-.5)*2)*40/16);
        Vec3 ellipse=frame.forward().scale(Math.cos(theta)*radius)
                .add(frame.right().scale(Math.sin(theta)*curve*(2-near)));
        double correction=1-clamp(progress*2);
        Vec3 offset=frame.forward().scale(-direction*radius*.1*correction)
                .add(frame.right().scale(-curve*.3*correction));
        double angle=curve<0?Math.PI-direction*progress*Math.PI*2:theta;
        return new Sample(center.add(frame.forward().scale(distance/2)).add(ellipse).add(offset),angle);
    }
    /** Source blade: an 80 px segment with 20 px full width, lifted into its attack plane. */
    public static boolean bladeHit(AABB box,Vec3 center,AttackFrame frame,double angle) {
        Vec3 axis=frame.direction(angle).scale(40d/16);
        Vec3 from=center.subtract(axis),to=center.add(axis);
        AABB expanded=box.inflate(10d/16);
        return expanded.contains(from)||expanded.clip(from,to).isPresent();
    }
    public static boolean historyActive(double time,int index) { return time-index>=0&&time-index<=60; }
}
