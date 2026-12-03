package net.everla.projectc.arkofcosmos.homa;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.everla.projectc.arkofcosmos.calamity.util.ArkCurves;
import net.everla.projectc.arkofcosmos.util.AttackFrame;
import net.minecraft.world.phys.Vec3;

/** Client-independent visual clock; it never moves entities or participates in hit tests. */
public final class HomaVisualState {
    public record Sample(double time, Vec3 center, double rotation, double length, double progress, double bladeScale) {
        Sample lerp(Sample other,double t) {
            return new Sample(time+(other.time-time)*t,center.lerp(other.center,t),rotation+(other.rotation-rotation)*t,
                    length+(other.length-length)*t,progress+(other.progress-progress)*t,bladeScale+(other.bladeScale-bladeScale)*t);
        }
    }
    private record Segment(long tick,Vec3 from,Vec3 to) {}
    public final int owner,kind,duration;
    public final long action,start;
    public final Vec3 at;
    public final AttackFrame frame;
    public final double radius;
    public final boolean fire;
    private final List<Segment> segments=new ArrayList<>();
    // Ten visible rotation samples plus interpolation margin; dash history spans its entire six-tick path.
    private final List<Sample> samples=new ArrayList<>();
    private int step;
    private double end=Double.NaN;
    private long packetTick=Long.MIN_VALUE;

    public HomaVisualState(int owner,long action,int kind,long start,int duration,Vec3 at,AttackFrame frame,double radius,boolean fire) {
        this.owner=owner;this.action=action;this.kind=kind;this.start=start;this.duration=Math.max(2,duration);
        this.at=at;this.frame=kind==3?new AttackFrame(frame.forward(),new Vec3(0,-1,0)):frame;
        this.radius=radius;this.fire=fire;
        if(kind!=6)samples.add(evaluate(start));
    }
    public boolean swirl() { return kind==4 || kind==5 || kind==7 || kind==8; }
    public Vec3 origin() { return kind==3?at.add(0,1,0):at; }
    public double sign() { return kind==5 || kind==7?-1:1; }
    public double end() { return kind==6?end:start+duration; }
    public boolean finished() { return !Double.isNaN(end); }
    public double recovery(double time) { return kind==6&&finished()?clamp((time-end)/3):0; }
    public boolean expired(double time) { return kind==6?finished()&&time>=end+4:time>=start+duration+1; }
    public boolean emitting(double time) { return time<=(kind==6?packetTick+1:start+duration) && (!finished()||time<=end); }

    /** One segment per server tick, same action and start clock throughout the dash. */
    public boolean append(long id,long tick,Vec3 from,Vec3 to,boolean last) {
        if(kind!=6 || id!=action || finished() || tick<=packetTick || tick<start)return false;
        if(!segments.isEmpty() && (tick!=packetTick+1 || segments.get(segments.size()-1).to.distanceToSqr(from)>.0625)) {
            // External teleports are discontinuities, never a long invented trail through the world.
            segments.clear();samples.clear();step=(int)((tick-start)*6);
        }
        segments.add(new Segment(tick,from,to));packetTick=tick;
        if(samples.isEmpty()) { step=(int)((tick-start)*6);samples.add(evaluate(tick)); }
        if(last)end=tick+1;
        return true;
    }
    public void timeout(double time) { if(kind==6&&!finished()&&packetTick!=Long.MIN_VALUE&&time>packetTick+3)end=packetTick+1; }

    /** Six blade samples per tick, emitted inside the shared Ark particle handler's three phases. */
    public void advanceTo(double time,Consumer<Sample> emit) {
        double limit=kind==6?Math.min(time,packetTick+1):Math.min(time,start+duration);
        int next=(int)Math.floor((limit-start)*6+1e-6);
        while(step<next) {
            Sample sample=evaluate(start+(++step)/6d);
            samples.add(sample);if(samples.size()>48)samples.remove(0);
            emit.accept(sample);
        }
    }
    public Sample pose(double time) {
        if(samples.isEmpty())return evaluate(start);
        Sample previous=samples.get(0);
        if(time<=previous.time)return previous;
        for(int i=1;i<samples.size();i++) {
            Sample next=samples.get(i);
            if(time<=next.time)return previous.lerp(next,(time-previous.time)/(next.time-previous.time));
            previous=next;
        }
        return previous;
    }
    public List<Sample> rotations(double time) {
        List<Sample> result=new ArrayList<>();
        double earliest=samples.isEmpty()?start:samples.get(0).time;
        for(int i=0;i<10&&time-i/6d>=earliest;i++)result.add(pose(time-i/6d));
        return result;
    }
    public Vec3[] trail(double time) {
        List<Vec3> result=new ArrayList<>();
        if(segments.isEmpty())return new Vec3[0];
        double head=Math.min(time,packetTick+1),earliest=Math.max(samples.get(0).time,head-4);
        for(int i=0;i<=24&&head-i/6d>=earliest;i++) {
            Sample sample=pose(head-i/6d);
            result.add(tip(sample,frame));
        }
        return result.toArray(Vec3[]::new);
    }
    private Sample evaluate(double time) {
        double progress=clamp((time-start)/duration),angle=0,scale=1.2,length=3.2;
        Vec3 center=origin();
        if(kind==6) {
            center=at;
            for(Segment segment:segments) {
                center=segment.from.lerp(segment.to,clamp(time-segment.tick));
                if(time<=segment.tick+1)break;
            }
            center=center.add(frame.forward().scale(1));
            scale=1;
        } else if(kind==1) {
            double thrust=ArkCurves.parryThrust((float)progress);
            center=at.add(frame.forward().scale((.7+1.2*thrust)*HomaRules.RANGE_SCALE));
            length*=HomaRules.RANGE_SCALE;
        } else if(kind==9) {
            length=3.2;
        } else {
            double ratio=swirl()?ArkCurves.swirl((float)progress):ArkCurves.swing((float)progress);
            double extent=kind==3?Math.PI*.95:kind==0||kind==2?Math.PI*1.5:Math.PI*2;
            angle=sign()*(-extent/2+extent*ratio);
            if(kind==3)angle=-Math.PI*.45+Math.PI*.95*ratio;
            scale=swirl()?1.6+Math.sin(ratio*Math.PI):1.2+.6*Math.sin(ratio*Math.PI);
            length=3.2*scale/(swirl()?2.6:1.8)*HomaRules.RANGE_SCALE;
            if(kind!=8)center=center.add(frame.direction(angle).scale(radius*.4));
        }
        return new Sample(time,center,angle,length,progress,scale);
    }
    /** Same center pivot and diagonal sprite transform used to draw the staff. */
    public static Vec3 spritePoint(Sample sample,AttackFrame frame,double width,double height,double x,double y) {
        double scale=sample.length/Math.hypot(width,height);
        return sample.center.add(frame.direction(sample.rotation+Math.PI/4).scale((x-width/2)*scale))
                .add(frame.direction(sample.rotation+Math.PI*3/4).scale((y-height/2)*scale));
    }
    public static Vec3 tip(Sample sample,AttackFrame frame) { return spritePoint(sample,frame,32,32,31.5,.5); }
    private static double clamp(double t) { return Math.max(0,Math.min(1,t)); }
}
