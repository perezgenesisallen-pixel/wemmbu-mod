package com.wemmbudweller.entity;

import com.wemmbudweller.config.WemmbuConfig;
import com.wemmbudweller.entity.ai.PlayerSight;
import com.wemmbudweller.registry.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;
import java.util.UUID;

/**
 * A decoy silhouette that only its target player can see. It vanishes when approached, stared at,
 * touched, or after a short lifetime.
 */
public class FalseWemmbuEntity extends Mob implements DwellerAnimatable {
    private static final EntityDataAccessor<Optional<UUID>> DATA_TARGET =
            SynchedEntityData.defineId(FalseWemmbuEntity.class, EntityDataSerializers.OPTIONAL_UUID);

    private int lifetime = 500;
    private int stareTicks;

    public FalseWemmbuEntity(EntityType<? extends FalseWemmbuEntity> type, Level level) {
        super(type, level);
        this.noCulling = true;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 10.0D).add(Attributes.MOVEMENT_SPEED, 0.0D);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(DATA_TARGET, Optional.empty());
    }

    public void setTargetUUID(UUID id) { this.entityData.set(DATA_TARGET, Optional.ofNullable(id)); }

    public UUID getTargetUUID() { return this.entityData.get(DATA_TARGET).orElse(null); }

    public void setLifetime(int ticks) { this.lifetime = ticks; }

    @Override
    protected void registerGoals() { /* decoy: no goals */ }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;
        ServerLevel level = (ServerLevel) level();
        UUID id = getTargetUUID();
        Player p = id == null ? null : level.getPlayerByUUID(id);
        if (!(p instanceof ServerPlayer player) || !player.isAlive() || --lifetime <= 0) {
            vanish(p instanceof ServerPlayer sp ? sp : null, lifetime <= 0);
            return;
        }
        // always stare at the player
        double dx = player.getX() - getX(), dz = player.getZ() - getZ();
        float yaw = (float) (Math.atan2(dz, dx) * 180.0 / Math.PI) - 90.0F;
        setYRot(yaw); setYBodyRot(yaw); setYHeadRot(yaw);
        setXRot(0);
        getNavigation().stop();

        double dist = distanceTo(player);
        if (dist < WemmbuConfig.FALSE_WEMMBU_VANISH_DISTANCE.get()) {
            vanish(player, true);
            return;
        }
        if (PlayerSight.inView(player, this, PlayerSight.COS_FOCUS)) {
            if (++stareTicks > 70) vanish(player, true);
        } else if (stareTicks > 0) {
            stareTicks--;
        }
    }

    public void vanish(ServerPlayer viewer, boolean fx) {
        if (isRemoved()) return;
        if (fx && viewer != null && level() instanceof ServerLevel sl) {
            sl.sendParticles(viewer, ParticleTypes.SQUID_INK, true, getX(), getY() + 1.4, getZ(), 30, 0.3, 1.2, 0.3, 0.02);
            sl.sendParticles(viewer, ParticleTypes.REVERSE_PORTAL, true, getX(), getY() + 1.4, getZ(), 20, 0.3, 1.2, 0.3, 0.05);
            viewer.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(
                    net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.wrapAsHolder(ModSounds.VANISH.get()),
                    SoundSource.HOSTILE, getX(), getY(), getZ(), 1.0F, 0.7F, level().random.nextLong()));
        }
        discard();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!level().isClientSide && source.getEntity() instanceof ServerPlayer sp) vanish(sp, true);
        return false;
    }

    @Override public boolean isPickable() { return false; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean canBeCollidedWith() { return false; }
    @Override public boolean isAttackable() { return false; }
    @Override public boolean isSilent() { return true; }
    @Override public boolean removeWhenFarAway(double d) { return true; }
    @Override public boolean shouldShowName() { return false; }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) { /* never saved */ }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) { /* never saved */ }

    // ---- DwellerAnimatable: a rigid, staring pose with a constant slight glitch
    @Override public DwellerState getDwellerState() { return DwellerState.WATCHING; }
    @Override public int getAttackTick() { return -1; }
    @Override public int getTwitchTicks() { return 0; }
    @Override public int getGlitchTicks() { return (tickCount % 40) < 3 ? 3 : 0; }
    @Override public boolean isHuntingMode() { return false; }

    /** Client helper: is this decoy meant for the local player? */
    public boolean isForPlayer(UUID playerId) {
        UUID t = getTargetUUID();
        return t != null && t.equals(playerId);
    }

    public Vec3 eyePos() { return position().add(0, 2.6, 0); }
}
