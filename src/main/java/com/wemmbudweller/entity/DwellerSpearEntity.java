package com.wemmbudweller.entity;

import com.wemmbudweller.config.WemmbuConfig;
import com.wemmbudweller.entity.ability.SpearFx;
import com.wemmbudweller.entity.ability.Weapon;
import com.wemmbudweller.registry.ModSounds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * The spear Wemmbu throws. Phases (all logic server-side, the client only renders what it is told):
 * FLYING (straight, fast, late gravity, hit detection against blocks and living entities),
 * STUCK (lies where it landed for a while), RECALLING (supernaturally flies back to his hand, hurting whatever it
 * passes) and then it is caught: the owner's {@code SpearController} puts it back in his hand.
 */
public class DwellerSpearEntity extends Entity {
    public static final int FLYING = 0, STUCK = 1, RECALLING = 2;

    private static final EntityDataAccessor<Integer> DATA_KIND = SynchedEntityData.defineId(DwellerSpearEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_PHASE = SynchedEntityData.defineId(DwellerSpearEntity.class, EntityDataSerializers.INT);

    @Nullable private UUID owner;
    private int phaseTicks;
    private final Set<Integer> hitOut = new HashSet<>(), hitBack = new HashSet<>();

    public DwellerSpearEntity(EntityType<? extends DwellerSpearEntity> type, Level level) {
        super(type, level);
        this.noCulling = true;
    }

    /** Creates a flying spear at {@code from} heading along {@code dir}. */
    public void launch(WemmbuDwellerEntity thrower, int weapon, Vec3 from, Vec3 dir) {
        this.owner = thrower.getUUID();
        this.entityData.set(DATA_KIND, weapon);
        Vec3 d = dir.normalize();
        this.setPos(from.x, from.y, from.z);
        this.setDeltaMovement(d.scale(1.9));
        face(d);
        this.yRotO = this.getYRot();
        this.xRotO = this.getXRot();
        setPhase(FLYING);
    }

    public int weapon() { return this.entityData.get(DATA_KIND); }

    public int phase() { return this.entityData.get(DATA_PHASE); }

    private void setPhase(int p) {
        this.entityData.set(DATA_PHASE, p);
        phaseTicks = 0;
    }

    private void face(Vec3 d) {
        double h = Math.sqrt(d.x * d.x + d.z * d.z);
        this.setYRot((float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG));
        this.setXRot((float) (-(Mth.atan2(d.y, h) * Mth.RAD_TO_DEG)));
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(DATA_KIND, Weapon.DIAMOND);
        this.entityData.define(DATA_PHASE, FLYING);
    }

    @Override protected void readAdditionalSaveData(CompoundTag tag) { }

    @Override protected void addAdditionalSaveData(CompoundTag tag) { }

    @Override public boolean isNoGravity() { return true; }

    @Override public boolean isPickable() { return false; }

    @Override public boolean displayFireAnimation() { return false; }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() { return NetworkHooks.getEntitySpawningPacket(this); }

    @Nullable
    private WemmbuDwellerEntity owner(ServerLevel sl) {
        return owner != null && sl.getEntity(owner) instanceof WemmbuDwellerEntity w && w.isAlive() ? w : null;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel sl)) return;
        WemmbuDwellerEntity own = owner(sl);
        if (own == null) { discard(); return; }
        phaseTicks++;
        switch (phase()) {
            case FLYING -> tickFlying(sl, own);
            case STUCK -> tickStuck(sl, own);
            default -> tickRecall(sl, own);
        }
    }

    private float damage(WemmbuDwellerEntity own, float scale) {
        double mult = weapon() == Weapon.NETHERITE ? WemmbuConfig.SPEAR_DAMAGE_NETHERITE.get() : WemmbuConfig.SPEAR_DAMAGE_DIAMOND.get();
        return (float) (WemmbuConfig.FLAIL_DAMAGE.get() * mult * scale);
    }

    private boolean canHit(Entity e, WemmbuDwellerEntity own, Set<Integer> already) {
        return e instanceof LivingEntity && e.isAlive() && !e.isSpectator() && e != own
                && !(e instanceof WemmbuDwellerEntity) && !already.contains(e.getId());
    }

    private void hurt(ServerLevel sl, WemmbuDwellerEntity own, LivingEntity victim, float dmg) {
        victim.hurt(sl.damageSources().mobAttack(own), dmg);
        Vec3 push = victim.position().subtract(this.position()).multiply(1, 0, 1);
        if (push.lengthSqr() > 1.0E-4) {
            push = push.normalize();
            victim.knockback(WemmbuConfig.FLAIL_KNOCKBACK.get() * 0.8, -push.x, -push.z);
        }
        victim.hurtMarked = true;
        if (weapon() == Weapon.NETHERITE) victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 1));
        if (sl.random.nextFloat() < 0.05F) victim.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 100, 0, false, false));   // same 5% as every other hit
        SpearFx.hitBurst(sl, victim, weapon());
    }

    private void tickFlying(ServerLevel sl, WemmbuDwellerEntity own) {
        Vec3 pos = this.position();
        Vec3 mv = this.getDeltaMovement();
        if (phaseTicks > 24) mv = mv.add(0, -0.045, 0);
        Vec3 to = pos.add(mv);
        BlockHitResult bh = sl.clip(new ClipContext(pos, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        Vec3 end = bh.getType() != HitResult.Type.MISS ? bh.getLocation() : to;
        EntityHitResult eh = ProjectileUtil.getEntityHitResult(sl, this, pos, end,
                this.getBoundingBox().expandTowards(mv).inflate(1.0), e -> canHit(e, own, hitOut));
        if (eh != null && eh.getEntity() instanceof LivingEntity victim) {
            hitOut.add(victim.getId());
            hurt(sl, own, victim, damage(own, 1.15F));
            land(sl, eh.getLocation(), mv);
            return;
        }
        if (bh.getType() != HitResult.Type.MISS) {
            land(sl, end.subtract(mv.normalize().scale(0.25)), mv);
            return;
        }
        this.setPos(to.x, to.y, to.z);
        this.setDeltaMovement(mv);
        face(mv);
        SpearFx.trail(sl, to, weapon());
        if (phaseTicks > 45) land(sl, to, mv);   // out of range: it simply falls and stays there
    }

    private void land(ServerLevel sl, Vec3 at, Vec3 mv) {
        this.setPos(at.x, at.y, at.z);
        this.setDeltaMovement(Vec3.ZERO);
        if (mv.lengthSqr() > 1.0E-4) face(mv);
        setPhase(STUCK);
        SpearFx.shockwave(sl, at, weapon(), 1.0F);
        SpearFx.play(sl, at, SpearFx.impactSound(weapon()), 1.6F, 0.9F + sl.random.nextFloat() * 0.2F);
    }

    private void tickStuck(ServerLevel sl, WemmbuDwellerEntity own) {
        if (phaseTicks % 6 == 0) SpearFx.trail(sl, this.position().add(0, 0.2, 0), weapon());
        if (phaseTicks >= WemmbuConfig.SPEAR_RECALL_DELAY.get()) {
            setPhase(RECALLING);
            hitBack.clear();
            own.setSpearAway(2);
            SpearFx.play(sl, own.position().add(0, 2.0, 0), ModSounds.SPEAR_RECALL.get(), 1.4F, weapon() == Weapon.NETHERITE ? 0.7F : 1.1F);
            SpearFx.play(sl, this.position(), ModSounds.SPEAR_RECALL.get(), 1.0F, weapon() == Weapon.NETHERITE ? 0.7F : 1.1F);
            SpearFx.shockwave(sl, this.position(), weapon(), 0.5F);
        }
    }

    private void tickRecall(ServerLevel sl, WemmbuDwellerEntity own) {
        Vec3 hand = own.position().add(0, own.getBbHeight() * 0.55, 0);
        Vec3 pos = this.position();
        Vec3 to = hand.subtract(pos);
        double dist = to.length();
        if (dist < 2.4 || phaseTicks > 200) {
            own.getDwellerBrain().spear.onCaught(sl);
            discard();
            return;
        }
        double speed = Math.min(0.55 + phaseTicks * 0.14, 2.3);
        Vec3 mv = to.scale(speed / dist);
        Vec3 next = pos.add(mv);
        for (LivingEntity v : sl.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(pos, next).inflate(1.1),
                e -> canHit(e, own, hitBack))) {
            hitBack.add(v.getId());
            hurt(sl, own, v, damage(own, 0.5F));   // the recall hurts too, but only for half
        }
        this.setPos(next.x, next.y, next.z);
        this.setDeltaMovement(mv);
        face(mv);
        SpearFx.trail(sl, next, weapon());
    }
}
