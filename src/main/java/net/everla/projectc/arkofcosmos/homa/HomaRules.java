package net.everla.projectc.arkofcosmos.homa;

/** Tick-based timings shared by combat, visuals and regression checks. */
public final class HomaRules {
    public static final double RANGE_SCALE = 2;
    static final double[] NORMAL = {.836, .861, 1.089, 1.171, .594, 1.534};
    public static final String ENERGY = "HomaEnergy", SKILL = "HomaSkillCooldown", BURST = "HomaBurstCooldown";
    public static int interval(int stage, double speed) {
        return scaled(stage == 4 ? 8 : stage == 5 ? 9 : 6, speed);
    }
    public static int scaled(int ticks, double speed) {
        return Math.max(1, (int)Math.ceil(ticks * 2 / Math.max(.1, Double.isFinite(speed) ? speed : 2)));
    }
    public static float fallDamage(double distance, float maximumHealth) {
        return (float)Math.min(Math.max(0, distance - 24) * .7, maximumHealth * .3);
    }
    public static boolean dashInvulnerable(int elapsed) { return elapsed >= 1 && elapsed < 5; }
    private HomaRules() {}
}
