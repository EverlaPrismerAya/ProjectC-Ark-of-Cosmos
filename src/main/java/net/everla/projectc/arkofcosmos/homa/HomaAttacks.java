package net.everla.projectc.arkofcosmos.homa;

import java.util.*;
import net.everla.projectc.arkofcosmos.*;
import net.everla.projectc.arkofcosmos.combat.WeaponUser;
import net.everla.projectc.arkofcosmos.network.ArkNetwork;
import net.everla.projectc.arkofcosmos.util.AttackFrame;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.*;
import net.minecraftforge.event.entity.player.*;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = ArkOfCosmos.MOD_ID)
public final class HomaAttacks {
    private static long visualSequence;
    private static final Map<UUID, State> STATES = new HashMap<>();
    private static final class State {
        boolean left, right, alt, charged, credited, empowered, plunge, chargeWindup;
        int held, combo, dash, second;
        long heartbeat, nextAttack, lastAttack, nextDash, pressedAt, dashStart, dashAction;
        double startY;
        Vec3 direction = Vec3.ZERO, origin;
        AttackFrame frame;
        net.minecraft.world.item.ItemStack weapon;
        final Set<Integer> hit = new HashSet<>();
        net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension;
    }
    public static boolean holding(Player p) { return p.getMainHandItem().is(HomaContent.HOMA_STAFF.get()); }
    public static int energy(Player p) { return Math.max(0, Math.min(60, p.getPersistentData().getInt(HomaRules.ENERGY))); }
    public static int cooldown(Player p, String key) { return Math.max(0, p.getPersistentData().getInt(key)); }
    public static void input(ServerPlayer p, ArkNetwork.Input input) {
        if (!holding(p) || !WeaponUser.active(p)) { stop(p); return; }
        State s = STATES.get(p.getUUID());
        if (s != null && (s.dimension != p.level().dimension() || s.weapon != p.getMainHandItem())) { stop(p); s = null; }
        if (s == null) { s = new State(); STATES.put(p.getUUID(),s); }
        s.weapon = p.getMainHandItem();
        boolean left = input.left() && !s.left, right = input.right() && !s.right, alt = input.alt() && !s.alt;
        s.left = input.left(); s.right = input.right(); s.alt = input.alt();
        s.heartbeat = p.level().getGameTime(); s.dimension = p.level().dimension();
        if (left) s.pressedAt = p.level().getGameTime();
        if (!s.left) { s.held = 0; s.charged = false; s.chargeWindup = false; }
        if (right) {if(p.isShiftKeyDown())HomaShield.activate(p);else HomaCombat.activate(p,p.getMainHandItem());}
        if (alt) HomaSpiritSoother.cast(p);
        if (left && !s.plunge && s.dash == 0 && !p.onGround() && p.isCrouching()) {
            s.plunge = true; s.startY = p.getY(); s.dash = s.second = s.combo = 0;
            s.credited = false; s.hit.clear(); p.setDeltaMovement(0, -1.5, 0); p.hurtMarked = true;
            effect(p,9,p.position(),horizontal(p),0,200);
        } else if (left && !s.plunge && s.dash == 0 && p.level().getGameTime() >= s.nextAttack) normal(p, s);
    }
    private static AttackFrame horizontal(Player p) {
        Vec3 f = p.getLookAngle().multiply(1, 0, 1);
        if (f.lengthSqr() < .0001) f = new Vec3(-Math.sin(Math.toRadians(p.getYRot())), 0, Math.cos(Math.toRadians(p.getYRot())));
        return new AttackFrame(f.normalize(), new Vec3(-Math.cos(Math.toRadians(p.getYRot())), 0, -Math.sin(Math.toRadians(p.getYRot()))));
    }
    private static void normal(ServerPlayer p, State s) {
        long now = p.level().getGameTime();
        if (now - s.lastAttack >= 20) s.combo = 0;
        int stage = s.combo; s.combo = (stage + 1) % 6; s.lastAttack = now;
        double speed = p.getAttributeValue(Attributes.ATTACK_SPEED);
        s.nextAttack = now + Math.max(stage == 4 ? 2 : 1, HomaRules.interval(stage, speed));
        s.frame = horizontal(p);
        if (stage == 2) {
            Vec3 right = s.frame.right().scale(.70710678).add(0, .70710678, 0);
            s.frame = new AttackFrame(s.frame.forward(), right);
        }
        s.origin = p.position().add(0, 1, 0); s.credited = false; s.hit.clear();
        swingSound(p);
        HomaCompanion.attack(p);
        strike(p, s, stage, HomaRules.NORMAL[stage]);
        if (stage == 4) s.second = Math.max(1, Math.min((int)(s.nextAttack - now) - 1, HomaRules.scaled(3, speed)));
    }
    private static void swingSound(ServerPlayer p) {
        ArkOfCosmos.sound(p, p.hasEffect(HomaContent.HOMA_ACTIVE.get()) ? "phoenix" : "item71", 1);
    }
    private static void strike(ServerPlayer p, State s, int stage, double multiplier) {
        double reach = HomaRules.RANGE_SCALE;
        Vec3 center = stage == 3 ? s.origin.add(s.frame.forward().scale(3 * reach)).add(0, -1, 0) : s.origin;
        double radius = (stage == 1 ? 3.5 : stage == 3 ? 2.5 : 3) * reach;
        for (LivingEntity t : p.level().getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(radius + 1), t -> HomaCombat.canHit(p, t))) {
            Vec3 closest = closest(t.getBoundingBox(), center), delta = closest.subtract(center);
            boolean inside;
            if (stage == 3) inside = delta.multiply(1,0,1).lengthSqr() <= radius * radius && Math.abs(delta.y) <= 2 * reach;
            else if (stage == 1) inside = t.getBoundingBox().inflate(.45 * reach).clip(s.origin, s.origin.add(s.frame.forward().scale(3.5 * reach))).isPresent()
                    || t.getBoundingBox().inflate(.45 * reach).contains(s.origin);
            else inside = delta.lengthSqr() <= radius * radius && Math.abs(delta.dot(s.frame.normal())) <= reach
                    && (stage >= 4 || Math.abs(s.frame.angle(t.getBoundingBox().getCenter().subtract(center))) <= Math.PI * .75);
            if (inside && p.hasLineOfSight(t) && visible(p, center, t)) damage(p, s, t, multiplier, stage==0);
        }
        effect(p, stage, center, s.frame, radius, s.nextAttack - p.level().getGameTime());
    }
    private static Vec3 closest(AABB b, Vec3 p) {
        return new Vec3(Math.max(b.minX, Math.min(b.maxX,p.x)), Math.max(b.minY,Math.min(b.maxY,p.y)), Math.max(b.minZ,Math.min(b.maxZ,p.z)));
    }
    private static boolean visible(Player p, Vec3 from, LivingEntity t) {
        return p.level().clip(new ClipContext(from, t.getBoundingBox().getCenter(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS;
    }
    private static void damage(ServerPlayer p, State s, LivingEntity t, double multiplier) {
        damage(p,s,t,multiplier,false);
    }
    private static void damage(ServerPlayer p, State s, LivingEntity t, double multiplier,boolean opener) {
        if (!s.hit.add(t.getId())) return;
        HomaCombat.updateAttributes(p);
        int invulnerability = t.invulnerableTime;
        boolean success;
        float before = t.getHealth() + t.getAbsorptionAmount();
        try {
            t.invulnerableTime = 0;
            success = HomaReactions.strike(p,t,(float)Math.min(Float.MAX_VALUE,p.getAttributeValue(Attributes.ATTACK_DAMAGE)*multiplier),opener);
        } finally { t.invulnerableTime = Math.max(invulnerability, t.invulnerableTime); }
        if (success && t.getHealth() + t.getAbsorptionAmount() < before && !s.credited) {
            s.credited = true; p.getPersistentData().putInt(HomaRules.ENERGY, Math.min(60, energy(p) + 7));
        }
    }
    private static void beginDash(ServerPlayer p, State s) {
        s.empowered = p.hasEffect(HomaContent.HOMA_ACTIVE.get());
        s.direction = horizontal(p).forward();
        if (s.empowered) {
            Vec3 forward = s.direction;
            var target = p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(7), t -> HomaCombat.canHit(p,t)
                    && p.distanceToSqr(t) <= 49 && p.hasLineOfSight(t)
                    && t.position().subtract(p.position()).multiply(1,0,1).normalize().dot(forward) >= Math.cos(Math.PI/4))
                    .stream().min(Comparator.comparingDouble(p::distanceToSqr)).orElse(null);
            if (target != null) s.direction = target.position().subtract(p.position()).multiply(1,0,1).normalize();
        }
        swingSound(p);
        HomaCompanion.attack(p);
        s.dashStart = p.level().getGameTime();
        s.dashAction = ++visualSequence;
        s.dash = 6; s.second = s.combo = 0; s.credited = false; s.charged = true; s.hit.clear();
    }
    private static void dash(ServerPlayer p, State s) {
        Vec3 from = p.position();
        Vec3 step = s.direction.scale((s.empowered ? 7d : 5d) / 6);
        p.setDeltaMovement(Vec3.ZERO);
        Vec3 allowed = Entity.collideBoundingBox(p, step, p.getBoundingBox(), p.level(), List.of());
        p.setPos(from.add(allowed));
        Vec3 to = p.position();
        // Absolute correction prevents the vanilla client from integrating a second copy of this movement.
        p.connection.teleport(to.x, to.y, to.z, p.getYRot(), p.getXRot());
        for (LivingEntity t : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().expandTowards(from.subtract(to)).inflate(HomaRules.RANGE_SCALE), t -> HomaCombat.canHit(p,t))) {
            AABB b = t.getBoundingBox().inflate(.65 * HomaRules.RANGE_SCALE);
            if ((b.contains(from.add(0,.9,0)) || b.clip(from.add(0,.9,0), to.add(0,.9,0)).isPresent()) && visible(p,from.add(0,.9,0),t)) damage(p,s,t,2.426);
        }
        boolean last=s.dash==1;
        CompoundTag visual=effectTag(p,6,from.add(0,.9,0),new AttackFrame(s.direction,new Vec3(s.direction.z,0,-s.direction.x)),to.distanceTo(from),6,s.dashAction,s.dashStart);
        visual.putInt("Phase",last?2:1);visual.putBoolean("Fire",s.empowered);
        visual.putDouble("EndX",to.x);visual.putDouble("EndY",to.y+.9);visual.putDouble("EndZ",to.z);
        ArkNetwork.effect(p,visual);
        if (--s.dash == 0) {
            s.nextDash = p.level().getGameTime() + 1 + (s.empowered ? 2 : 10);
        }
    }
    @SubscribeEvent public static void tick(TickEvent.PlayerTickEvent e) {
        if (!(e.player instanceof ServerPlayer p) || e.phase != TickEvent.Phase.END) return;
        var data = p.getPersistentData();
        for (String key : List.of(HomaRules.SKILL, HomaRules.BURST)) if (cooldown(p,key)>0) data.putInt(key,cooldown(p,key)-1);
        State s = STATES.get(p.getUUID());
        if (s != null) {
            if (!holding(p) || s.weapon != p.getMainHandItem() || !WeaponUser.active(p) || s.dimension != p.level().dimension() || p.level().getGameTime() - s.heartbeat > 40) stop(p);
            else if (s.plunge) {
                s.startY = Math.max(s.startY,p.getY());
                if (p.onGround()) land(p,s);
                else { p.setDeltaMovement(0,-1.5,0); p.hurtMarked = true; }
            } else {
                if (s.second > 0 && --s.second == 0) {
                    s.hit.clear();
                    s.frame = new AttackFrame(s.frame.forward(),s.frame.right().scale(.70710678).add(0,-.70710678,0));
                    strike(p,s,7,.628);
                }
                if (s.left) s.held = (int)(p.level().getGameTime() - s.pressedAt);
                if (s.dash > 0) dash(p,s);
                else if (s.left && s.held >= 5 && (!s.charged || p.hasEffect(HomaContent.HOMA_ACTIVE.get())) && p.level().getGameTime() >= s.nextDash) {
                    boolean empowered=p.hasEffect(HomaContent.HOMA_ACTIVE.get());
                    if (empowered && !s.chargeWindup && (s.charged || s.combo != 1)) {
                        s.combo=0;
                        normal(p,s);
                        s.chargeWindup=true;
                    } else if (!empowered || p.level().getGameTime() >= s.nextAttack) {
                        s.chargeWindup=false;
                        beginDash(p,s);
                        dash(p,s);
                    }
                }
            }
        }
        if (!p.isAlive()) data.putInt(HomaRules.ENERGY,0);
        if (holding(p) || p.tickCount % 20 == 0) sync(p);
    }
    private static void land(ServerPlayer p, State s) {
        if (!s.plunge) return;
        s.plunge = false; s.hit.clear();
        double distance = s.startY - p.getY(), radius = (distance > 3 ? 4 : 2.5) * HomaRules.RANGE_SCALE;
        for (LivingEntity t : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(radius,2 * HomaRules.RANGE_SCALE,radius), t -> HomaCombat.canHit(p,t))) {
            if (closest(t.getBoundingBox(),p.position()).multiply(1,0,1).distanceToSqr(p.position().multiply(1,0,1)) <= radius*radius && visible(p,p.position().add(0,.1,0),t)) damage(p,s,t,distance>3?2.92:2.33);
        }
        net.everla.projectc.arkofcosmos.combat.GalaxiaCombat.sound(p,p.getId(),"impact",1.5f,false,false);
        effect(p,8,p.position().add(0,.05,0),horizontal(p),radius,8);
        p.fallDistance = 0;
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void fall(LivingFallEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        State s = STATES.get(p.getUUID()); if (s == null || !s.plunge || !holding(p)) return;
        double distance = s.startY - p.getY();
        land(p,s); e.setCanceled(true);
        float damage = HomaRules.fallDamage(distance,p.getMaxHealth());
        if (damage > 0 && e.getDamageMultiplier() > 0 && !p.getAbilities().flying
                && !p.getType().is(net.minecraft.tags.EntityTypeTags.FALL_DAMAGE_IMMUNE)
                && !p.hasEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING)
                && !p.hasEffect(net.minecraft.world.effect.MobEffects.LEVITATION)) p.hurt(p.damageSources().fall(), damage);
    }
    public static boolean invulnerable(LivingEntity entity, net.minecraft.world.damagesource.DamageSource source) {
        if (!(entity instanceof Player p)) return false;
        State s = STATES.get(p.getUUID());
        return s != null && s.weapon == p.getMainHandItem() && s.dimension == p.level().dimension() && holding(p) && p.isAlive()
                && s.empowered && s.dash > 0 && HomaRules.dashInvulnerable((int)(p.level().getGameTime()-s.dashStart))
                && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY);
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST) public static void invulnerable(LivingAttackEvent e) {
        if (invulnerable(e.getEntity(),e.getSource())) e.setCanceled(true);
    }
    public static void sync(ServerPlayer p) {
        CompoundTag tag = new CompoundTag(); tag.putString("Event","homa_state");
        tag.putInt("Energy",energy(p)); tag.putInt("Skill",cooldown(p,HomaRules.SKILL)); tag.putInt("Burst",cooldown(p,HomaRules.BURST));
        ArkNetwork.playerEffect(p,tag);
    }
    private static void effect(ServerPlayer p,int kind,Vec3 at,AttackFrame frame,double radius,long duration) {
        ArkNetwork.effect(p,effectTag(p,kind,at,frame,radius,duration,++visualSequence,p.level().getGameTime()));
    }
    private static CompoundTag effectTag(ServerPlayer p,int kind,Vec3 at,AttackFrame frame,double radius,long duration,long action,long start) {
        CompoundTag tag = new CompoundTag(); tag.putString("Event","homa_attack"); tag.putInt("Owner",p.getId()); tag.putInt("Kind",kind);
        tag.putLong("Action",action);tag.putLong("StartTick",start);tag.putLong("SampleTick",p.level().getGameTime());
        tag.putInt("Phase",0);
        tag.putBoolean("Fire",p.hasEffect(HomaContent.HOMA_ACTIVE.get())); tag.putDouble("Radius",radius); tag.putInt("Duration",Math.max(2,(int)duration));
        tag.putDouble("X",at.x);tag.putDouble("Y",at.y);tag.putDouble("Z",at.z);
        tag.putDouble("FX",frame.forward().x);tag.putDouble("FY",frame.forward().y);tag.putDouble("FZ",frame.forward().z);
        tag.putDouble("RX",frame.right().x);tag.putDouble("RY",frame.right().y);tag.putDouble("RZ",frame.right().z);
        return tag;
    }
    private static void stop(Player p) {
        if (STATES.remove(p.getUUID()) == null) return;
        CompoundTag tag = new CompoundTag();tag.putString("Event","homa_stop");tag.putInt("Owner",p.getId());ArkNetwork.effect(p,tag);
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e) { stop(e.getEntity()); }
    @SubscribeEvent public static void clone(PlayerEvent.Clone e) {
        STATES.remove(e.getEntity().getUUID());
        for (String key : List.of(HomaRules.SKILL,HomaRules.BURST)) e.getEntity().getPersistentData().putInt(key,cooldown(e.getOriginal(),key));
        e.getEntity().getPersistentData().putInt(HomaRules.ENERGY,e.isWasDeath()?0:energy(e.getOriginal()));
    }
    @SubscribeEvent public static void attack(AttackEntityEvent e) { if (holding(e.getEntity())) e.setCanceled(true); }
    @SubscribeEvent public static void leftBlock(PlayerInteractEvent.LeftClickBlock e) { if (holding(e.getEntity())) e.setCanceled(true); }
    @SubscribeEvent public static void breakBlock(BlockEvent.BreakEvent e) { if (holding(e.getPlayer())) e.setCanceled(true); }
    @SubscribeEvent public static void rightBlock(PlayerInteractEvent.RightClickBlock e) { if (holding(e.getEntity()) && (e.getEntity().isShiftKeyDown()||!WeaponUser.blockUsePriority(e.getLevel(),e.getPos()))) e.setCanceled(true); }
    @SubscribeEvent public static void rightEntity(PlayerInteractEvent.EntityInteract e) { if (holding(e.getEntity())) e.setCanceled(true); }
    private HomaAttacks() {}
}
