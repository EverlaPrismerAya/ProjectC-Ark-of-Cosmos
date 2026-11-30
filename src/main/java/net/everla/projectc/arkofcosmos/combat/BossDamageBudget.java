package net.everla.projectc.arkofcosmos.combat;

import net.minecraft.nbt.*;
import net.minecraft.util.Mth;

/** Final health-loss budget shared by attackers, with at least sixty seconds before lethal damage. */
public final class BossDamageBudget {
    public static final int MIN_COMBAT_TICKS=1200;
    private long started=Long.MIN_VALUE,lastTick=Long.MIN_VALUE;
    private final double[] recent=new double[20];
    private double used;

    private void advance(long now) {
        if(lastTick==Long.MIN_VALUE||now<lastTick||now-lastTick>=20){java.util.Arrays.fill(recent,0);used=0;}
        else for(long tick=lastTick+1;tick<=now;tick++){int slot=Math.floorMod(tick,20);used-=recent[slot];recent[slot]=0;}
        lastTick=now;
    }
    public float limit(long now,float before,float requested,float maximum) {
        if(!(requested<before))return requested;
        if(started==Long.MIN_VALUE)started=now;
        advance(now);
        float floor=now-started<MIN_COMBAT_TICKS?Math.min(before,1):0;
        double loss=Math.min(Math.max(0,before-Math.max(requested,floor)),Math.max(0,maximum/60d-Math.max(0,used)));
        recent[Math.floorMod(now,20)]+=loss;used+=loss;
        return Math.max(floor,before-(float)loss);
    }
    public CompoundTag save(long now) {
        var tag=new CompoundTag();
        if(started==Long.MIN_VALUE)return tag;
        advance(now);tag.putInt("Elapsed",(int)Mth.clamp(now-started,0,MIN_COMBAT_TICKS));
        var history=new ListTag();
        for(int age=0;age<20;age++)history.add(DoubleTag.valueOf(recent[Math.floorMod(now-age,20)]));
        tag.put("Recent",history);return tag;
    }
    public void load(long now,CompoundTag tag) {
        started=lastTick=Long.MIN_VALUE;used=0;java.util.Arrays.fill(recent,0);
        if(!tag.contains("Elapsed"))return;
        started=now-Mth.clamp(tag.getInt("Elapsed"),0,MIN_COMBAT_TICKS);lastTick=now;
        var history=tag.getList("Recent",Tag.TAG_DOUBLE);
        for(int age=0;age<Math.min(20,history.size());age++){
            double loss=history.getDouble(age);
            if(Double.isFinite(loss)&&loss>0){recent[Math.floorMod(now-age,20)]=loss;used+=loss;}
        }
    }
}
