package net.everla.projectc.arkofcosmos.homa;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.everla.projectc.arkofcosmos.util.AttackFrame;

public final class HomaCompanion {
    public static Vec3 position(Player p,float partial) {
        return p.getPosition(partial).add(AttackFrame.capture(p).right().scale(1.2))
                .add(0,1.4+Math.sin((p.level().getGameTime()+partial)*.08)*.12,0);
    }
    public static void attack(Player p) {
        if(p.level().isClientSide || p.getPersistentData().getInt("HomaVolleyCooldown")>0
                ||p.getPersistentData().getLong("HomaVolleyNext")>p.level().getGameTime())return;
        p.getPersistentData().putInt("HomaVolleyCooldown",20);
        p.getPersistentData().putLong("HomaVolleyNext",p.level().getGameTime()+20);
        net.everla.projectc.arkofcosmos.entity.GalaxiaEntity.homaVolley(p,position(p,1));
    }
    private HomaCompanion() {}
}
