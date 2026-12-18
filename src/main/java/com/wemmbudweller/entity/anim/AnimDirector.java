package com.wemmbudweller.entity.anim;

import com.wemmbudweller.config.WemmbuConfig;
import com.wemmbudweller.entity.DwellerState;
import com.wemmbudweller.entity.WemmbuDwellerEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Server side of the animation variants. Every tick it works out what the Dweller is doing (idle / walking / chasing / busy), lets the
 * {@link VariantSelector} start and end variants under its rules, and publishes the current variant (id, start time, head aim) in the
 * entity's synced data, so every client plays the same variant at the same moment. It only writes the synced values when something changed.
 * The decision uses the server's own random source and the real entity state, so it is server-authoritative; the clients only draw.
 */
public final class AnimDirector {
    private final WemmbuDwellerEntity mob;
    private final VariantSelector selector = new VariantSelector();
    private final VariantSelector.Rng rng;
    private int movingTicks, stillTicks;
    private boolean moving;
    private float aimDeg;
    private int aimCooldown;

    public AnimDirector(WemmbuDwellerEntity mob) {
        this.mob = mob;
        this.rng = bound -> mob.getRandom().nextInt(bound);
    }

    public VariantSelector selector() { return selector; }

    /** Forget everything (death, loading from disk, feature switched off). */
    public void reset() {
        selector.reset(mob.level().getGameTime());
        movingTicks = 0;
        stillTicks = 0;
        publish(true);
    }

    private VariantSelector.Ctx context() {
        if (mob.isVanished() || mob.getAttackTick() >= 0 || mob.isBerserk() || mob.getRodPhase() != 0 || mob.getDwellerBrain().grudge.active()) return VariantSelector.Ctx.BUSY;
        if (mob.getPostureDepth() > 0.02F || mob.posture().busy()) return VariantSelector.Ctx.BUSY;
        if (mob.getDwellerBrain().spear.locked() || mob.getDwellerBrain().flail.isActive()) return VariantSelector.Ctx.BUSY;
        DwellerState st = mob.getDwellerBrain().state();
        if (st == DwellerState.HIDING || st == DwellerState.PERIPHERAL || st == DwellerState.VANISHED) return VariantSelector.Ctx.BUSY;
        if (mob.isHuntingMode()) return moving ? VariantSelector.Ctx.CHASE : VariantSelector.Ctx.HUNT_STILL;
        return moving ? VariantSelector.Ctx.WALK : VariantSelector.Ctx.IDLE;
    }

    /** Called once per server tick, after the brain has moved him. */
    public void tick(ServerLevel level) {
        if (!WemmbuConfig.ANIM_VARIANTS.get()) {
            if (selector.current() != AnimVariant.NONE) reset();
            return;
        }
        // moving / still with hysteresis, from the real position change
        double dx = mob.getX() - mob.xo, dz = mob.getZ() - mob.zo;
        double speed = Math.sqrt(dx * dx + dz * dz);
        if (speed > 0.045D) { movingTicks++; stillTicks = 0; } else if (speed < 0.02D) { stillTicks++; movingTicks = 0; }
        if (!moving && movingTicks >= 3) moving = true;
        else if (moving && stillTicks >= 8) moving = false;

        VariantSelector.Ctx ctx = context();
        boolean allow = switch (ctx) {
            case IDLE -> stillTicks >= 30;
            case WALK, CHASE -> movingTicks >= 10;
            default -> false;
        };
        int flags = mob.getDwellerBrain().state() == DwellerState.WATCHING ? VariantSelector.NO_LOOK_AROUND : 0;
        long now = level.getGameTime();
        AnimVariant before = selector.current();
        selector.tick(now, ctx, allow, flags, rng);
        AnimVariant cur = selector.current();
        // the head aim only matters while he is tracking a player
        if (cur == AnimVariant.IDLE_TRACK_PLAYER && (cur != before || --aimCooldown <= 0)) {
            aimCooldown = 4;
            Player p = level.getNearestPlayer(mob.getX(), mob.getY(), mob.getZ(), 24.0D, true);
            if (p != null) aimDeg = relativeYaw(p.getX(), p.getZ());
        }
        publish(selector.consumeChanged() || cur != before);
    }

    /** A hit landed: maybe start a damage reaction (never while attacking; the selector enforces the rest). */
    public void onHurt(DamageSource source, float amount) {
        if (!WemmbuConfig.ANIM_VARIANTS.get() || mob.level().isClientSide) return;
        Vec3 from = source.getSourcePosition();
        if (from == null && source.getEntity() != null) from = source.getEntity().position();
        VariantSelector.Ctx ctx = context();
        if (from != null) aimDeg = relativeYaw(from.x, from.z);
        AnimVariant picked = selector.hurt(mob.level().getGameTime(), ctx, amount, 0, rng);
        if (picked != AnimVariant.NONE) publish(true);
    }

    /** A hostile reaction to another mob (mob-retaliation): starts {@code v} at once, with the head aimed at {@code at}. */
    public void playReaction(AnimVariant v, Vec3 at) {
        if (!WemmbuConfig.ANIM_VARIANTS.get() || mob.level().isClientSide) return;
        aimDeg = relativeYaw(at.x, at.z);
        selector.force(mob.level().getGameTime(), v);
        publish(true);
    }

    /** Keeps the head aim of a running hostile reaction on the mob. */
    public void aimReaction(Vec3 at) {
        if (selector.current().category != AnimVariant.Category.REACT) return;
        aimDeg = relativeYaw(at.x, at.z);
        publish(false);
    }

    private float relativeYaw(double x, double z) {
        double dx = x - mob.getX(), dz = z - mob.getZ();
        float want = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
        return Mth.wrapDegrees(want - mob.yBodyRot);
    }

    private void publish(boolean changed) {
        AnimVariant cur = selector.current();
        int id = cur.id;
        long since = cur == AnimVariant.NONE ? 0L : selector.since();
        float aim = cur == AnimVariant.NONE ? 0.0F : aimDeg;
        if (changed || mob.getVariantId() != id) {
            mob.setVariant(id, since, aim);
        } else if (cur != AnimVariant.NONE && Math.abs(mob.getVariantAim() - aim) > 1.0F) {
            mob.setVariantAim(aim);
        }
    }
}
