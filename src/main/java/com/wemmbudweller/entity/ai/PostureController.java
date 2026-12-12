package com.wemmbudweller.entity.ai;

import com.wemmbudweller.entity.WemmbuDwellerEntity;
import com.wemmbudweller.entity.ability.CrouchPose;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.UUID;

/**
 * Server side of the height-adaptive movement. It owns the posture depth D (0 standing .. 3 crawling, see
 * {@link CrouchPose}) that is synced to the clients, which derive the hit box, the animation and the face from it.
 *
 * Every few ticks it measures the free height above the floor at his feet and at points ahead of him (the next nodes of
 * his path, or straight along his heading), and from that decides the posture he needs:
 * <pre>
 *   STAND -> NOTICE (looks up at the low roof, slows) -> LOWERING -> LOW
 *   LOW   -> HOLD (stays bent over for a random 1-2 s once there is room again) -> RISING -> STAND / LOW
 * </pre>
 * Lowering has priority and happens early enough (it starts when the low spot is a few blocks away, and he slows
 * down on the way in) so that the hit box is never wider than the gap; rising only grows the hit box when the space
 * really is there, and a cool-down after every change keeps him from flickering near a ceiling edge.
 */
public final class PostureController {
    public static final int STAND = 0, NOTICE = 1, LOWERING = 2, LOW = 3, HOLD = 4, RISING = 5;

    /** posture depth change per tick: lowering is quicker than getting up (heavy, reluctant) */
    private static final float DOWN = 0.055F, UP = 0.035F;
    private static final int NOTICE_TICKS = 8;
    private static final UUID SPEED_ID = UUID.fromString("7a3d9c52-1b4e-4f60-8d27-5e9a0c6b1f48");

    private final WemmbuDwellerEntity mob;
    private float depth;
    private int phase = STAND;
    private int tierTarget;
    private int noticeLeft, holdLeft, lock, scanCd, riseBlocked, lowerVotes;
    private Vec3 heading = Vec3.ZERO;
    private double clearHere = 9.0, gateClear = 9.0;
    private int want, wantEff;
    private double lowDist = 99.0;
    private float appliedSpeed = 1.0F;

    public PostureController(WemmbuDwellerEntity mob) { this.mob = mob; }

    public float depth() { return depth; }

    public int phase() { return phase; }

    public boolean isStanding() { return depth < 0.01F && phase == STAND; }

    /** Posture settled (standing, or bent and not changing): the only time he attacks. */
    public boolean steady() { return phase == STAND || phase == LOW || phase == HOLD; }

    /** Folding, unfolding or waiting to lower: he is halted on purpose, so a standing navigation is not a failure. */
    public boolean busy() { return phase == NOTICE || phase == LOWERING || phase == RISING; }

    /** While an attack runs the depth is frozen (the animation and the hit box were chosen for the posture it started in). */
    public void holdForAttack(boolean attacking) { if (attacking) attackHold = 3; }
    private int attackHold;

    // ------------------------------------------------------------------------------------------ tick
    public void tick(ServerLevel level) {
        if (!mob.isAlive() || mob.isVanished()) return;
        updateHeading();
        if (lock > 0) lock--;

        // the near-field check runs every tick (he can cover more than half a block per tick when hunting)
        double hereNow = clearance(level, mob.getX(), mob.getY(), mob.getZ());
        clearHere = hereNow;
        gateClear = hereNow;
        if (heading.lengthSqr() > 1.0E-4) {
            for (double d : new double[]{0.9, 1.8}) {
                double c = clearance(level, mob.getX() + heading.x * d, mob.getY(), mob.getZ() + heading.z * d);
                gateClear = Math.min(gateClear, c);
            }
        }
        if (scanCd-- <= 0) {
            scanAhead(level);
            scanCd = 3;
        }

        // a hit box that no longer fits (a block was placed, he was pushed, he teleported) lowers immediately
        int needNow = CrouchPose.tierFor(clearHere);
        float hh = CrouchPose.height(depth);
        if (clearHere < hh - 0.02 && needNow > tierTarget) tierTarget = needNow;
        if (clearHere < hh - 0.02 && (phase == STAND || phase == LOW || phase == HOLD)) {
            phase = LOWERING;
            tierTarget = Math.max(tierTarget, needNow);
        }

        // the near-field check (1.8 blocks ahead) also asks for a posture, even without a path or heading history
        if (attackHold > 0) attackHold--;
        wantEff = Math.max(want, CrouchPose.tierFor(gateClear));
        if (forcedTicks > 0) { forcedTicks--; wantEff = Math.max(wantEff, forcedTier); }
        // mid-attack the depth stays put (only the emergency lowering above may change it)
        if (attackHold > 0 && (phase == STAND || phase == LOW || phase == HOLD || phase == RISING)) {
            mob.setPostureDepth(depth);
            mob.setPosturePhase(phase);
            applyMovement();
            return;
        }
        switch (phase) {
            case STAND -> {
                if (wantEff > 0) {
                    lowerVotes++;
                    // two scans in a row (so a single odd sample cannot trigger it); a roof right above him does not wait
                    if (lowerVotes >= 2 || needNow > 0) {
                        tierTarget = wantEff;
                        if (needNow > 0 || lowDist < 2.5 || gateClear < clearHere) phase = LOWERING;
                        else { phase = NOTICE; noticeLeft = NOTICE_TICKS; }
                    }
                } else {
                    lowerVotes = 0;
                }
            }
            case NOTICE -> {
                if (wantEff > tierTarget) tierTarget = wantEff;
                if (--noticeLeft <= 0) phase = LOWERING;
                if (wantEff == 0 && needNow == 0) { phase = STAND; lowerVotes = 0; }
            }
            case LOWERING -> {
                if (wantEff > tierTarget) tierTarget = wantEff;
                depth = Math.min(depth + DOWN, tierTarget);
                if (depth >= tierTarget - 1.0E-3F) {
                    depth = tierTarget;
                    phase = LOW;
                    lock = 20;
                }
            }
            case LOW -> {
                if (wantEff > tierTarget) { tierTarget = wantEff; phase = LOWERING; }
                else if (wantEff < tierTarget && lock <= 0) {
                    // there is room again: he stays bent over for 1-2 seconds first (less for a step up out of a crawl)
                    holdLeft = wantEff == 0 ? 20 + mob.getRandom().nextInt(21) : 8 + mob.getRandom().nextInt(9);
                    phase = HOLD;
                }
            }
            case HOLD -> {
                if (wantEff >= tierTarget) { phase = LOW; lock = 20; }
                else if (--holdLeft <= 0) { tierTarget = wantEff; phase = RISING; riseBlocked = 0; }
            }
            case RISING -> {
                if (wantEff > tierTarget) { tierTarget = wantEff; phase = LOWERING; }
                else {
                    float next = Math.max(depth - UP, tierTarget);
                    double need = CrouchPose.height(next) + 0.03;
                    if (next < depth && (clearHere < need || gateClear < need)) {
                        if (++riseBlocked > 30) { phase = LOWERING; tierTarget = (int) Math.ceil(depth - 1.0E-3F); lock = 40; }
                    } else {
                        riseBlocked = 0;
                        depth = next;
                    }
                    if (depth <= tierTarget + 1.0E-3F) {
                        depth = tierTarget;
                        phase = tierTarget == 0 ? STAND : LOW;
                        lock = 30;
                        lowerVotes = 0;
                    }
                }
            }
            default -> { }
        }
        if (phase == STAND && depth > 0.0F) depth = 0.0F;

        mob.setPostureDepth(depth);
        mob.setPosturePhase(phase);
        applyMovement();
    }

    // ------------------------------------------------------------------------------------------ movement
    private void applyMovement() {
        float speed = CrouchPose.speed(depth);
        if (phase == NOTICE) speed *= 0.45F;
        else if (phase == LOWERING || phase == RISING) speed *= 0.85F;
        // arrive at a low spot already bent: slow down so the lowering has time to finish before he gets there
        float depthNeeded = Math.max(0.0F, Math.min(tierTarget, wantEff) - depth);
        if (wantEff > 0 && depthNeeded > 0.01F) {
            double v = Math.max(0.12, mob.getDeltaMovement().horizontalDistance());
            double timeLeft = depthNeeded / DOWN;
            double travel = v * timeLeft;
            if (lowDist < travel + 1.2) speed *= (float) Math.max(0.15, Math.min(1.0, (lowDist - 0.9) / Math.max(travel, 0.1)));
        }
        if (Math.abs(speed - appliedSpeed) > 0.01F) {
            AttributeInstance sp = mob.getAttribute(Attributes.MOVEMENT_SPEED);
            if (sp != null) {
                sp.removeModifier(SPEED_ID);
                if (speed < 0.999F) sp.addTransientModifier(new AttributeModifier(SPEED_ID, "wemmbu_posture_speed", speed - 1.0D, AttributeModifier.Operation.MULTIPLY_TOTAL));
            }
            appliedSpeed = speed;
        }
        // never push the hit box into a gap it does not fit yet: wait (still looking at the player) until the lowering is done
        if (gateClear < CrouchPose.height(depth) + 0.02 && heading.lengthSqr() > 1.0E-4 && depth < 2.999F) {
            mob.getNavigation().stop();
            Vec3 dm = mob.getDeltaMovement();
            mob.setDeltaMovement(0.0, dm.y, 0.0);
        }
    }

    private int forcedTier, forcedTicks;

    /** Admin/testing hook (/wemmbu posture): holds a posture tier for a while, as if the roof demanded it. -1 releases. */
    public void force(int tier, int ticks) {
        forcedTier = Math.max(0, Math.min(3, tier));
        forcedTicks = tier < 0 ? 0 : ticks;
        if (tier < 0) forcedTier = 0;
    }

    public void reset() {
        depth = 0.0F;
        phase = STAND;
        tierTarget = 0;
        mob.setPostureDepth(0.0F);
        mob.setPosturePhase(STAND);
        AttributeInstance sp = mob.getAttribute(Attributes.MOVEMENT_SPEED);
        if (sp != null) sp.removeModifier(SPEED_ID);
        appliedSpeed = 1.0F;
    }

    private void updateHeading() {
        Vec3 dm = mob.getDeltaMovement();
        double h = Math.sqrt(dm.x * dm.x + dm.z * dm.z);
        if (h > 0.03) heading = new Vec3(dm.x / h, 0.0, dm.z / h);
    }

    // ------------------------------------------------------------------------------------------ scanning
    private void scanAhead(ServerLevel level) {
        double v = Math.max(0.15, mob.getDeltaMovement().horizontalDistance());
        int needSoon = CrouchPose.tierFor(clearHere);
        int keep = needSoon;
        lowDist = 99.0;
        double px = mob.getX(), py = mob.getY(), pz = mob.getZ();
        Path path = mob.getNavigation().getPath();
        int samples = 0;
        if (path != null && !path.isDone()) {
            int end = Math.min(path.getNodeCount(), path.getNextNodeIndex() + 26);
            for (int i = path.getNextNodeIndex(); i < end && samples < 18; i += (i < path.getNextNodeIndex() + 10 ? 1 : 2)) {
                Node n = path.getNode(i);
                double nx = n.x + 0.5, nz = n.z + 0.5;
                double dist = Math.sqrt((nx - px) * (nx - px) + (nz - pz) * (nz - pz));
                if (dist > 16.0) break;
                int t = CrouchPose.tierFor(clearance(level, nx, n.y, nz));
                samples++;
                if (t > 0 && t > tierTarget) lowDist = Math.min(lowDist, dist);
                if (dist <= triggerDist(t, v)) needSoon = Math.max(needSoon, t);
                if (dist <= 8.0) keep = Math.max(keep, t);
            }
        } else if (heading.lengthSqr() > 1.0E-4) {
            for (double d = 1.5; d <= 9.0; d += 1.5) {
                int t = CrouchPose.tierFor(clearance(level, px + heading.x * d, py, pz + heading.z * d));
                if (t > 0 && t > tierTarget) lowDist = Math.min(lowDist, d);
                if (d <= triggerDist(t, v)) needSoon = Math.max(needSoon, t);
                if (d <= 8.0) keep = Math.max(keep, t);
            }
        }
        // lowering uses what is needed soon; staying low (not rising yet) also counts what is coming within 8 blocks, so two low spots with a short gap between them are crawled through as one
        want = (phase == LOW || phase == HOLD || phase == RISING) ? Math.max(needSoon, keep) : needSoon;
    }

    /** How far ahead a low spot must be before he starts to lower himself: the time the notice + lowering take, plus a margin. */
    private double triggerDist(int tier, double v) {
        if (tier <= depth + 0.01F) return 0.0;
        double ticks = NOTICE_TICKS + (tier - depth) / DOWN;
        return Math.min(14.0, v * ticks * 0.85 + 2.0);
    }

    /**
     * Free height (blocks) above the floor at a spot, over the width of his hit box: the lowest solid face above his
     * feet in any of the block columns he would touch. Things that start at foot level (walls, steps, carpets) are not roofs.
     */
    private static double clearance(ServerLevel level, double x, double refY, double z) {
        final double hw = 0.34;
        int x0 = (int) Math.floor(x - hw), x1 = (int) Math.floor(x + hw);
        int z0 = (int) Math.floor(z - hw), z1 = (int) Math.floor(z + hw);
        int y0 = (int) Math.floor(refY + 0.001);
        double best = 6.0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int xx = x0; xx <= x1; xx++) {
            for (int zz = z0; zz <= z1; zz++) {
                for (int dy = 0; dy <= 6; dy++) {
                    pos.set(xx, y0 + dy, zz);
                    if (!level.hasChunkAt(pos)) break;
                    BlockState bs = level.getBlockState(pos);
                    VoxelShape shape = bs.getCollisionShape(level, pos);
                    if (shape.isEmpty()) continue;
                    double bottom = pos.getY() + shape.min(Direction.Axis.Y);
                    double top = pos.getY() + shape.max(Direction.Axis.Y);
                    if (top <= refY + 0.55) continue;                              // floor or low step: not a roof
                    // a solid block at foot level is a wall (or a block he is stuck against), not a low ceiling:
                    // whatever sits above it must not make him crouch or crawl in front of it
                    if (bottom <= refY + 0.55) break;
                    best = Math.min(best, bottom - refY);
                    break;
                }
            }
        }
        return best;
    }
}
