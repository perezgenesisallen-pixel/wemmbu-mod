package com.wemmbudweller.entity.ability;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Keyframed body/arm/flail poses for every {@link AttackType}. The server samples the same
 * curves to place particle trails, and the client model uses them to animate, so the visible
 * swing always lines up with the damage tick.
 */
public final class FlailPose {
    /**
     * @param sp     shoulder pitch (arm.xRot)   @param sy shoulder yaw (arm.yRot)   @param el elbow pitch
     * @param ext    chain extension 0..1         @param lean extra torso pitch       @param twist torso yaw
     * @param head   extra head pitch             @param la left-arm counter swing   @param weight 0..1 "attack pose is active"
     */
    public record Pose(float sp, float sy, float el, float ext, float lean, float twist, float head, float la, float weight) {}

    private enum Ease { SMOOTH, ACCEL, LINEAR }

    private record Key(float t, Pose pose, Ease ease) {}

    public static final Pose REST = new Pose(-0.35F, 0, -1.15F, 0, 0, 0, 0, 0, 0);

    private static Pose p(float sp, float sy, float el, float ext, float lean, float twist, float head, float la) {
        return new Pose(sp, sy, el, ext, lean, twist, head, la, 1.0F);
    }

    private static Key k(float t, Pose pose, Ease e) { return new Key(t, pose, e); }

    private static final Key[][] KEYS = new Key[AttackType.values().length][];

    static {
        // forward-moving swing: cock back, lunge, chop forward
        Pose fwdStrike = p(-0.95F, 0, -0.15F, 1, 0.45F, -0.15F, 0.2F, -0.5F);
        KEYS[AttackType.FORWARD.ordinal()] = new Key[]{
                k(0, REST, Ease.LINEAR),
                k(10, p(-2.3F, 0.35F, -0.6F, 0.5F, -0.15F, 0.3F, -0.1F, 0.4F), Ease.SMOOTH),
                k(13, fwdStrike, Ease.ACCEL),
                k(17, p(-0.8F, 0, -0.15F, 1, 0.5F, -0.1F, 0.25F, -0.4F), Ease.LINEAR),
                k(31, REST, Ease.SMOOTH)};

        // heavy overhead slam: arch back, crash down, flail stuck in the ground, heave it out
        Pose slam = p(-0.6F, 0, -0.1F, 1, 0.7F, 0, 0.35F, 0.6F);
        KEYS[AttackType.OVERHEAD.ordinal()] = new Key[]{
                k(0, REST, Ease.LINEAR),
                k(8, p(-1.6F, 0, -0.8F, 0.2F, -0.1F, 0, 0, 0), Ease.SMOOTH),
                k(22, p(-2.9F, 0, -0.2F, 0.7F, -0.35F, 0, -0.2F, -0.6F), Ease.SMOOTH),
                k(25, slam, Ease.ACCEL),
                k(28, slam, Ease.LINEAR),
                k(38, p(-0.65F, 0, -0.1F, 0.9F, 0.65F, 0, 0.3F, 0.5F), Ease.SMOOTH),
                k(50, REST, Ease.SMOOTH)};

        // running attack: sprint with the flail dragging behind, whip it up on arrival, slide out
        KEYS[AttackType.RUNNING.ordinal()] = new Key[]{
                k(0, REST, Ease.LINEAR),
                k(3, p(0.5F, 0, -0.3F, 0.3F, 0.55F, 0, 0.15F, -0.5F), Ease.SMOOTH),
                k(13, p(0.9F, 0, -0.3F, 0.2F, 0.6F, 0, 0.15F, -0.6F), Ease.SMOOTH),
                k(17, p(-1.4F, 0, -0.2F, 1, 0.6F, 0, 0.25F, 0.5F), Ease.ACCEL),
                k(20, p(-1.2F, 0, -0.2F, 1, 0.55F, 0, 0.25F, 0.4F), Ease.LINEAR),
                k(38, REST, Ease.SMOOTH)};

        // horizontal sweep: wind the whole torso right, sweep across to the left
        KEYS[AttackType.HORIZONTAL.ordinal()] = new Key[]{
                k(0, REST, Ease.LINEAR),
                k(14, p(-1.45F, 1.35F, -0.25F, 0.6F, 0.1F, 1.0F, 0, -0.5F), Ease.SMOOTH),
                k(18, p(-1.5F, 0, -0.1F, 1, 0.25F, 0, 0, 0.6F), Ease.ACCEL),
                k(22, p(-1.5F, -1.3F, -0.1F, 1, 0.2F, -1.0F, 0, 0.6F), Ease.LINEAR),
                k(38, REST, Ease.SMOOTH)};

        // combo: forward chop -> horizontal sweep -> overhead finisher
        Pose comboFwd = p(-0.95F, 0, -0.15F, 1, 0.4F, -0.1F, 0.2F, -0.4F);
        Pose comboOver = p(-0.6F, 0, -0.1F, 1, 0.7F, 0, 0.35F, 0.6F);
        KEYS[AttackType.COMBO.ordinal()] = new Key[]{
                k(0, REST, Ease.LINEAR),
                k(7, p(-2.2F, 0.3F, -0.6F, 0.5F, -0.1F, 0.3F, 0, 0.3F), Ease.SMOOTH),
                k(9, comboFwd, Ease.ACCEL),
                k(12, comboFwd, Ease.LINEAR),
                k(16, p(-1.45F, 1.3F, -0.25F, 0.8F, 0.1F, 1.0F, 0, -0.5F), Ease.SMOOTH),
                k(20, p(-1.5F, 0, -0.1F, 1, 0.25F, 0, 0, 0.5F), Ease.ACCEL),
                k(24, p(-1.5F, -1.3F, -0.1F, 1, 0.2F, -1.0F, 0, 0.5F), Ease.LINEAR),
                k(34, p(-2.9F, 0, -0.2F, 0.7F, -0.35F, 0, -0.2F, -0.6F), Ease.SMOOTH),
                k(38, comboOver, Ease.ACCEL),
                k(42, comboOver, Ease.LINEAR),
                k(48, p(-0.65F, 0, -0.1F, 0.9F, 0.65F, 0, 0.3F, 0.5F), Ease.SMOOTH),
                k(62, REST, Ease.SMOOTH)};

        // ambush: low predatory dash, arm cocked back, brutal uppercut chop
        KEYS[AttackType.AMBUSH.ordinal()] = new Key[]{
                k(0, REST, Ease.LINEAR),
                k(4, p(-0.2F, 0, -0.6F, 0.2F, 0.75F, 0, 0.3F, -0.6F), Ease.SMOOTH),
                k(22, p(0.9F, 0, -0.3F, 0.3F, 0.8F, 0, 0.35F, -0.6F), Ease.SMOOTH),
                k(25, p(-1.3F, 0, -0.2F, 1, 0.65F, 0, 0.25F, 0.5F), Ease.ACCEL),
                k(28, p(-1.2F, 0, -0.2F, 1, 0.6F, 0, 0.25F, 0.4F), Ease.LINEAR),
                k(46, REST, Ease.SMOOTH)};
    }

    static {
        // mace-style leap: crouch, launch with the flail overhead, crash down
        Pose leapSlam = p(-0.5F, 0, -0.1F, 1, 0.8F, 0, 0.4F, 0.6F);
        KEYS[AttackType.LEAP.ordinal()] = new Key[]{
                k(0, REST, Ease.LINEAR),
                k(5, p(-0.2F, 0, -0.7F, 0.2F, 0.9F, 0, 0.3F, -0.6F), Ease.SMOOTH),
                k(9, p(-2.8F, 0, -0.2F, 0.6F, -0.3F, 0, -0.25F, -0.6F), Ease.SMOOTH),
                k(20, p(-3.0F, 0, -0.2F, 0.7F, -0.1F, 0, -0.2F, -0.6F), Ease.LINEAR),
                k(26, leapSlam, Ease.ACCEL),
                k(31, leapSlam, Ease.LINEAR),
                k(40, p(-0.65F, 0, -0.1F, 0.9F, 0.65F, 0, 0.3F, 0.5F), Ease.SMOOTH),
                k(46, REST, Ease.SMOOTH)};
    }

    static {
        // ---- v1.8 attack variants
        // overhead whirl: flail up beside the head, over and behind it twice (the chain follows the hand), then a fast chop
        Pose whirlChop = p(-0.9F, 0, -0.15F, 1, 0.5F, -0.15F, 0.25F, 0.4F);
        KEYS[AttackType.OVERHEAD_WHIRL.ordinal()] = new Key[]{
                k(0, REST, Ease.LINEAR),
                k(5, p(-2.2F, 0.5F, -0.9F, 0.3F, -0.05F, 0.35F, -0.1F, 0.4F), Ease.SMOOTH),
                k(10, p(-3.2F, -0.5F, -0.4F, 0.8F, -0.3F, -0.2F, -0.2F, -0.4F), Ease.SMOOTH),
                k(15, p(-2.7F, 0.4F, -0.4F, 0.9F, -0.2F, 0.3F, -0.1F, 0.3F), Ease.SMOOTH),
                k(19, p(-3.0F, -0.2F, -0.3F, 0.9F, -0.3F, 0.0F, -0.2F, -0.3F), Ease.ACCEL),
                k(22, whirlChop, Ease.ACCEL),
                k(26, p(-0.8F, 0, -0.15F, 1, 0.5F, -0.1F, 0.25F, 0.3F), Ease.LINEAR),
                k(40, REST, Ease.SMOOTH)};

        // reaper sweep: wind across to the left, backhand to the right, hold, forehand back to the left
        KEYS[AttackType.REAPER_SWEEP.ordinal()] = new Key[]{
                k(0, REST, Ease.LINEAR),
                k(8, p(-1.5F, -1.25F, -0.3F, 0.5F, 0.1F, -1.0F, 0, 0.5F), Ease.SMOOTH),
                k(12, p(-1.5F, -1.35F, -0.25F, 0.7F, 0.15F, -1.05F, 0, 0.5F), Ease.LINEAR),
                k(16, p(-1.5F, 1.35F, -0.1F, 1, 0.3F, 1.0F, 0, -0.6F), Ease.ACCEL),
                k(25, p(-1.5F, 1.4F, -0.15F, 0.9F, 0.3F, 1.0F, 0, -0.5F), Ease.LINEAR),
                k(31, p(-1.5F, -1.3F, -0.1F, 1, 0.3F, -1.0F, 0, 0.6F), Ease.ACCEL),
                k(37, p(-1.4F, -1.4F, -0.15F, 0.9F, 0.25F, -1.05F, 0, 0.5F), Ease.LINEAR),
                k(50, REST, Ease.SMOOTH)};

        // hammer drop: arm straight up, torso arched back, a tremor, then the body folds down onto the flail
        Pose hammer = p(-0.35F, 0, -0.05F, 1, 0.95F, 0, 0.5F, 0.7F);
        KEYS[AttackType.HAMMER_DROP.ordinal()] = new Key[]{
                k(0, REST, Ease.LINEAR),
                k(12, p(-3.1F, 0, -0.1F, 0.55F, -0.45F, 0, -0.4F, -0.7F), Ease.SMOOTH),
                k(26, p(-3.2F, 0, -0.05F, 0.5F, -0.5F, 0, -0.45F, -0.8F), Ease.LINEAR),
                k(36, hammer, Ease.ACCEL),
                k(46, hammer, Ease.LINEAR),
                k(60, REST, Ease.SMOOTH)};

        // crooked swing: low across to the left, then a diagonal upward sweep to the right
        KEYS[AttackType.CROOKED_SWING.ordinal()] = new Key[]{
                k(0, REST, Ease.LINEAR),
                k(9, p(-0.9F, -1.0F, -0.5F, 0.5F, 0.0F, -0.8F, 0, 0.5F), Ease.SMOOTH),
                k(14, p(-1.3F, -1.2F, -0.3F, 0.7F, 0.1F, -0.9F, 0.05F, 0.5F), Ease.SMOOTH),
                k(20, p(-2.0F, 1.2F, -0.1F, 1, 0.3F, 0.9F, 0.1F, -0.5F), Ease.ACCEL),
                k(26, p(-2.1F, 1.35F, -0.1F, 0.9F, 0.3F, 0.9F, 0.1F, -0.5F), Ease.LINEAR),
                k(42, REST, Ease.SMOOTH)};

        // lunge: arm tucked in the coil, then the flail is thrust straight out as the body leads
        KEYS[AttackType.LUNGE_STAB.ordinal()] = new Key[]{
                k(0, REST, Ease.LINEAR),
                k(3, p(-0.3F, 0, -1.0F, 0.1F, 0.55F, 0, 0.2F, -0.3F), Ease.SMOOTH),
                k(8, p(-1.1F, 0, -0.35F, 0.5F, 0.75F, -0.2F, 0.25F, -0.5F), Ease.ACCEL),
                k(11, p(-1.6F, 0, -0.05F, 1, 0.9F, -0.3F, 0.3F, -0.7F), Ease.ACCEL),
                k(17, p(-1.55F, 0, -0.08F, 1, 0.85F, -0.25F, 0.3F, -0.6F), Ease.LINEAR),
                k(30, REST, Ease.SMOOTH)};

        // two-handed smash: up behind the shoulder, torso arched, then both arms bring it down (the left arm is solved onto the handle by AttackExtras)
        Pose twoSlam = p(-0.5F, 0, -0.1F, 1, 0.9F, -0.15F, 0.45F, 0);
        KEYS[AttackType.TWO_HAND_SMASH.ordinal()] = new Key[]{
                k(0, REST, Ease.LINEAR),
                k(10, p(-2.3F, 0.15F, -0.9F, 0.3F, -0.25F, 0.2F, -0.2F, 0), Ease.SMOOTH),
                k(22, p(-2.6F, 0.2F, -0.7F, 0.4F, -0.45F, 0.35F, -0.3F, 0), Ease.SMOOTH),
                k(31, twoSlam, Ease.ACCEL),
                k(39, twoSlam, Ease.LINEAR),
                k(58, REST, Ease.SMOOTH)};

        // delayed wind-up: a slow, odd rise to the side, a creeping stretch that quivers, then a sudden snap
        KEYS[AttackType.DELAYED_WINDUP.ordinal()] = new Key[]{
                k(0, REST, Ease.LINEAR),
                k(14, p(-2.0F, 0.6F, -1.0F, 0.25F, -0.15F, 0.7F, -0.25F, 0.3F), Ease.SMOOTH),
                k(36, p(-2.3F, 0.75F, -0.9F, 0.3F, -0.3F, 0.85F, -0.3F, 0.4F), Ease.LINEAR),
                k(45, p(-2.6F, 0.9F, -0.8F, 0.35F, -0.35F, 1.0F, -0.35F, 0.5F), Ease.LINEAR),
                k(47, p(-0.9F, 0, -0.1F, 1, 0.55F, -0.4F, 0.3F, -0.5F), Ease.ACCEL),
                k(52, p(-0.85F, 0, -0.12F, 1, 0.5F, -0.35F, 0.3F, -0.4F), Ease.LINEAR),
                k(68, REST, Ease.SMOOTH)};

        // snap strike: hardly any wind-up, a short lash
        KEYS[AttackType.SNAP_STRIKE.ordinal()] = new Key[]{
                k(0, REST, Ease.LINEAR),
                k(3, p(-1.7F, 0.45F, -0.7F, 0.3F, 0.1F, 0.25F, 0.0F, 0.2F), Ease.SMOOTH),
                k(6, p(-1.0F, -0.35F, -0.1F, 1, 0.35F, -0.3F, 0.2F, -0.4F), Ease.ACCEL),
                k(9, p(-0.95F, -0.3F, -0.12F, 1, 0.33F, -0.28F, 0.2F, -0.35F), Ease.LINEAR),
                k(22, REST, Ease.SMOOTH)};
    }

    private FlailPose() {}

    private static float ease(Ease e, float f) {
        f = Mth.clamp(f, 0.0F, 1.0F);
        return switch (e) {
            case SMOOTH -> f * f * (3.0F - 2.0F * f);
            case ACCEL -> f * f * f;
            case LINEAR -> f;
        };
    }

    private static Pose lerp(Pose a, Pose b, float f) {
        return new Pose(Mth.lerp(f, a.sp, b.sp), Mth.lerp(f, a.sy, b.sy), Mth.lerp(f, a.el, b.el), Mth.lerp(f, a.ext, b.ext),
                Mth.lerp(f, a.lean, b.lean), Mth.lerp(f, a.twist, b.twist), Mth.lerp(f, a.head, b.head),
                Mth.lerp(f, a.la, b.la), Mth.lerp(f, a.weight, b.weight));
    }

    private static Pose keyframed(AttackType type, float t) {
        Key[] keys = KEYS[type.ordinal()];
        if (t >= keys[keys.length - 1].t) return keys[keys.length - 1].pose;
        for (int i = 1; i < keys.length; i++) {
            if (t < keys[i].t) {
                Key a = keys[i - 1], b = keys[i];
                return lerp(a.pose, b.pose, ease(b.ease, (t - a.t) / (b.t - a.t)));
            }
        }
        return REST;
    }

    /** Pose at attack time t (ticks + partial tick). t &lt; 0 means "not attacking". */
    public static Pose sample(AttackType type, float t, boolean missed) {
        if (t < 0) return REST;
        if (missed && t >= type.missStart()) {
            // overbalanced stumble: flail drags on the ground, torso pitched forward, head shaking, then recovery
            float dt = t - type.missStart();
            Pose base = keyframed(type, type.missStart());
            Pose stumble = new Pose(-0.2F, 0.15F * Mth.sin(dt * 0.5F), -0.1F, 0.6F, 0.85F, 0.35F * Mth.sin(dt * 0.45F), 0.45F, 0.5F, 1.0F);
            Pose cur = lerp(base, stumble, ease(Ease.SMOOTH, dt / 6.0F));
            return lerp(cur, REST, ease(Ease.SMOOTH, (dt - 18.0F) / 12.0F));
        }
        return keyframed(type, t);
    }

    /**
     * World position of the flail head for particle trails. It is computed with the same forward kinematics the
     * client model uses (see {@link DwellerMotion}), so the effect sits exactly on the visible flail head.
     */
    public static Vec3 ballPosition(LivingEntity e, AttackType type, float t, boolean missed) { return ballPosition(e, type, t, missed, 0.0F); }

    public static Vec3 ballPosition(LivingEntity e, AttackType type, float t, boolean missed, float crouch) {
        double[] m = DwellerMotion.flailHeadModel(e.tickCount, e.getId(), type, t, missed, 0.0F, crouch);
        double[] f = DwellerRig.toEntityFrame(m);           // left, up, forward in blocks
        float yaw = e.yBodyRot * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        Vec3 left = new Vec3(Mth.cos(yaw), 0, Mth.sin(yaw));
        Vec3 ball = e.position().add(left.scale(f[0])).add(fwd.scale(f[2])).add(0, f[1], 0);
        return ball.y < e.position().y + 0.15 ? new Vec3(ball.x, e.position().y + 0.15, ball.z) : ball; // never below the floor
    }
}
