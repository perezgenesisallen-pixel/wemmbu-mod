package com.wemmbudweller.entity;

import com.wemmbudweller.config.WemmbuConfig;
import com.wemmbudweller.entity.ai.DwellerBrain;
import com.wemmbudweller.entity.ai.PostureController;
import com.wemmbudweller.entity.ability.BerserkHold;
import com.wemmbudweller.entity.ability.CrouchPose;
import com.wemmbudweller.entity.ai.DwellerNavigation;
import com.wemmbudweller.entity.ability.AttackType;
import com.wemmbudweller.entity.berserk.BerserkFlags;
import com.wemmbudweller.entity.berserk.BerserkState;
import com.wemmbudweller.registry.ModSounds;
import com.wemmbudweller.sound.DwellerAudio;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import javax.annotation.Nullable;

import java.util.UUID;

/**
 * The Wemmbu Dweller. This class owns the synced data, attributes and vanilla hooks;
 * all behaviour lives in {@link DwellerBrain} and the ability classes.
 */
public class WemmbuDwellerEntity extends Monster implements DwellerAnimatable {
    private static final EntityDataAccessor<Integer> DATA_STATE = SynchedEntityData.defineId(WemmbuDwellerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_ATTACK_TICK = SynchedEntityData.defineId(WemmbuDwellerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_ATTACK_TYPE = SynchedEntityData.defineId(WemmbuDwellerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_ATTACK_MISSED = SynchedEntityData.defineId(WemmbuDwellerEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_CLOAKED = SynchedEntityData.defineId(WemmbuDwellerEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_GLITCH = SynchedEntityData.defineId(WemmbuDwellerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_TWITCH = SynchedEntityData.defineId(WemmbuDwellerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_HUNTING = SynchedEntityData.defineId(WemmbuDwellerEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_ROD_PHASE = SynchedEntityData.defineId(WemmbuDwellerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> DATA_ROD_SINCE = SynchedEntityData.defineId(WemmbuDwellerEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Integer> DATA_VARIANT = SynchedEntityData.defineId(WemmbuDwellerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> DATA_VARIANT_SINCE = SynchedEntityData.defineId(WemmbuDwellerEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Float> DATA_VARIANT_AIM = SynchedEntityData.defineId(WemmbuDwellerEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> DATA_VANISHED = SynchedEntityData.defineId(WemmbuDwellerEntity.class, EntityDataSerializers.BOOLEAN);
    // world-time stamps (they change only on state changes, so they cost almost no bandwidth) drive the face animation identically on every client
    private static final EntityDataAccessor<Long> DATA_STATE_SINCE = SynchedEntityData.defineId(WemmbuDwellerEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Long> DATA_HUNT_SINCE = SynchedEntityData.defineId(WemmbuDwellerEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Long> DATA_FADE_SINCE = SynchedEntityData.defineId(WemmbuDwellerEntity.class, EntityDataSerializers.LONG);

    private static final EntityDataAccessor<Integer> DATA_WEAPON = SynchedEntityData.defineId(WemmbuDwellerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> DATA_WEAPON_SINCE = SynchedEntityData.defineId(WemmbuDwellerEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Integer> DATA_SPEAR_MOVE = SynchedEntityData.defineId(WemmbuDwellerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_SPEAR_AWAY = SynchedEntityData.defineId(WemmbuDwellerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_FRENZY = SynchedEntityData.defineId(WemmbuDwellerEntity.class, EntityDataSerializers.BOOLEAN);

    // Berserker Fury Mode: state id (0 = not berserk), the world time at which that state began, and the flag bits (BerserkFlags)
    private static final EntityDataAccessor<Integer> DATA_BERSERK_STATE = SynchedEntityData.defineId(WemmbuDwellerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> DATA_BERSERK_SINCE = SynchedEntityData.defineId(WemmbuDwellerEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Integer> DATA_BERSERK_FLAGS = SynchedEntityData.defineId(WemmbuDwellerEntity.class, EntityDataSerializers.INT);

    private static final EntityDataAccessor<Float> DATA_POSTURE = SynchedEntityData.defineId(WemmbuDwellerEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_POSTURE_PHASE = SynchedEntityData.defineId(WemmbuDwellerEntity.class, EntityDataSerializers.INT);

    private static final UUID FRENZY_SPEED_ID = UUID.fromString("0e6b3f1a-8c77-4f1e-b0a5-62d9a41c7e33");
    private static final UUID HUNT_SPEED_ID = UUID.fromString("5c1a7b0e-3d52-4d0b-9a6f-0d1e3f7a9b21");

    private final DwellerBrain dwellerBrain;
    private final com.wemmbudweller.entity.anim.AnimDirector anim = new com.wemmbudweller.entity.anim.AnimDirector(this);
    private final PostureController posture = new PostureController(this);
    private final DwellerAudio audio = new DwellerAudio(this);

    public WemmbuDwellerEntity(EntityType<? extends WemmbuDwellerEntity> type, Level level) {
        super(type, level);
        this.dwellerBrain = new DwellerBrain(this);
        this.xpReward = 40;
        this.setMaxUpStep(1.0F);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 600.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.27D)
                .add(Attributes.ATTACK_DAMAGE, 9.0D)
                .add(Attributes.FOLLOW_RANGE, 64.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.85D);
    }

    public static boolean checkSpawnRules(EntityType<WemmbuDwellerEntity> type, ServerLevelAccessor level, MobSpawnType reason,
                                          BlockPos pos, RandomSource random) {
        // vanilla's own spawner never places him; DwellerSpawner does (timed roll per player)
        if (reason == MobSpawnType.NATURAL || reason == MobSpawnType.CHUNK_GENERATION) return false;
        return Monster.checkMonsterSpawnRules(type, level, reason, pos, random);
    }

    // ------------------------------------------------------------------ data
    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(DATA_STATE, DwellerState.STALKING.id());
        this.entityData.define(DATA_ATTACK_TICK, -1);
        this.entityData.define(DATA_ATTACK_TYPE, 0);
        this.entityData.define(DATA_ATTACK_MISSED, false);
        this.entityData.define(DATA_CLOAKED, false);
        this.entityData.define(DATA_GLITCH, 0);
        this.entityData.define(DATA_TWITCH, 0);
        this.entityData.define(DATA_HUNTING, false);
        this.entityData.define(DATA_VANISHED, false);
        this.entityData.define(DATA_ROD_PHASE, 0);
        this.entityData.define(DATA_ROD_SINCE, -1000L);
        this.entityData.define(DATA_VARIANT, 0);
        this.entityData.define(DATA_VARIANT_SINCE, 0L);
        this.entityData.define(DATA_VARIANT_AIM, 0.0F);
        this.entityData.define(DATA_STATE_SINCE, 0L);
        this.entityData.define(DATA_HUNT_SINCE, -1L);
        this.entityData.define(DATA_FADE_SINCE, -1L);
        this.entityData.define(DATA_WEAPON, 0);
        this.entityData.define(DATA_WEAPON_SINCE, -1000L);
        this.entityData.define(DATA_SPEAR_MOVE, -1);
        this.entityData.define(DATA_SPEAR_AWAY, 0);
        this.entityData.define(DATA_FRENZY, false);
        this.entityData.define(DATA_POSTURE, 0.0F);
        this.entityData.define(DATA_POSTURE_PHASE, 0);
        this.entityData.define(DATA_BERSERK_STATE, 0);
        this.entityData.define(DATA_BERSERK_SINCE, 0L);
        this.entityData.define(DATA_BERSERK_FLAGS, 0);
    }

    // ---------------------------------------------------------------- Berserker Fury Mode (synced state)
    @Override public int getBerserkState() { return this.entityData.get(DATA_BERSERK_STATE); }
    @Override public long getBerserkSince() { return this.entityData.get(DATA_BERSERK_SINCE); }
    @Override public int getBerserkFlags() { return this.entityData.get(DATA_BERSERK_FLAGS); }
    public boolean isBerserk() { return getBerserkState() != BerserkState.NONE.id; }

    /** Server only: switches the Berserker state; the world-time stamp is renewed whenever the state id changes. */
    public void setBerserk(int stateId, int flags) {
        if (this.entityData.get(DATA_BERSERK_STATE) != stateId) this.entityData.set(DATA_BERSERK_SINCE, this.level().getGameTime());
        this.entityData.set(DATA_BERSERK_STATE, stateId);
        this.entityData.set(DATA_BERSERK_FLAGS, flags);
    }

    public void setBerserkFlags(int flags) { this.entityData.set(DATA_BERSERK_FLAGS, flags); }

    /** The Berserker head turn limit is far wider while the head tracks the player independently of the body. */
    @Override
    public int getMaxHeadYRot() {
        return isBerserk() && BerserkFlags.has(getBerserkFlags(), BerserkFlags.HEAD_FREE) ? 170 : super.getMaxHeadYRot();
    }

    /** A grabbed victim is carried in his hands (Grab / Body Slam), not seated on him. */
    @Override public boolean shouldRiderSit() { return false; }

    /**
     * Places the victim of the Grab / Body Slam where the hands are: {@link BerserkHold} tabulates the point between the palms of the very pose the
     * arms are animated with, so server and client agree, and the victim is lifted and slammed together with the arms.
     */
    @Override
    public void positionRider(Entity passenger, Entity.MoveFunction move) {
        if (!hasPassenger(passenger)) return;
        if (getBerserkState() != BerserkState.GRAB_SLAM.id) {
            super.positionRider(passenger, move);
            return;
        }
        float t = (float) (this.level().getGameTime() - getBerserkSince());
        float fraction = BerserkFlags.LIFT_FRACTION[BerserkFlags.liftTier(getBerserkFlags())];   // low ceiling: lift less
        float forward = BerserkHold.forward(t);
        float feet = BerserkHold.scaledFeet(t, passenger.getBbHeight(), fraction);
        float yaw = this.yBodyRot * ((float) Math.PI / 180.0F);
        move.accept(passenger, this.getX() - Math.sin(yaw) * forward, this.getY() + feet, this.getZ() + Math.cos(yaw) * forward);
    }

    // ---------------------------------------------------------------- posture (standing / crouching / crawling)
    /** Posture depth: 0 standing .. 1 crouch .. 2 deep crouch .. 3 crawl. The hit box, speed and the whole skeleton pose follow it. */
    public float getPostureDepth() { return this.entityData.get(DATA_POSTURE); }

    public void setPostureDepth(float d) { if (Math.abs(d - getPostureDepth()) > 1.0E-4F) this.entityData.set(DATA_POSTURE, d); }

    public int getPosturePhaseId() { return this.entityData.get(DATA_POSTURE_PHASE); }

    public void setPosturePhase(int p) { if (p != getPosturePhaseId()) this.entityData.set(DATA_POSTURE_PHASE, p); }

    @Override public int getPosturePhase() { return getPosturePhaseId(); }

    /** Interpolated for rendering (the client keeps the last two ticks). */
    @Override public float getPostureDepth(float partial) { return postureO + (postureC - postureO) * partial; }

    private float postureO, postureC;

    /** The real hit box follows the posture: 0.7 wide, and as tall as the body fits in (see CrouchPose.height). */
    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return EntityDimensions.scalable(0.7F, CrouchPose.height(getPostureDepth()));
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_POSTURE.equals(key)) refreshDimensions();
    }

    // ---------------------------------------------------------------- weapon (flail / diamond spear / netherite spear)
    @Override public int getWeapon() { return this.entityData.get(DATA_WEAPON); }
    public void setWeapon(int w) { this.entityData.set(DATA_WEAPON, w); }
    @Override public long getWeaponSince() { return this.entityData.get(DATA_WEAPON_SINCE); }
    public void setWeaponSince(long t) { this.entityData.set(DATA_WEAPON_SINCE, t); }
    @Override public int getSpearMoveId() { return this.entityData.get(DATA_SPEAR_MOVE); }
    public void setSpearMoveId(int id) { this.entityData.set(DATA_SPEAR_MOVE, id); }
    @Override public int getSpearAway() { return this.entityData.get(DATA_SPEAR_AWAY); }
    public void setSpearAway(int a) { this.entityData.set(DATA_SPEAR_AWAY, a); }
    @Override public boolean isFrenzy() { return this.entityData.get(DATA_FRENZY); }
    public void setFrenzy(boolean f) {
        this.entityData.set(DATA_FRENZY, f);
        AttributeInstance speed = getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        speed.removeModifier(FRENZY_SPEED_ID);
        if (f) {
            speed.addTransientModifier(new AttributeModifier(FRENZY_SPEED_ID, "wemmbu_netherite_hunt_speed",
                    WemmbuConfig.NETHERITE_HUNT_SPEED.get() - 1.0D, AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
    }

    @Override public DwellerState getDwellerState() { return DwellerState.byId(this.entityData.get(DATA_STATE)); }
    public void setDwellerState(DwellerState s) {
        if (this.entityData.get(DATA_STATE) != s.id()) this.entityData.set(DATA_STATE_SINCE, this.level().getGameTime());
        this.entityData.set(DATA_STATE, s.id());
    }

    @Override public boolean hasFaceSystem() { return true; }
    @Override public long getStateSince() { return this.entityData.get(DATA_STATE_SINCE); }
    @Override public long getHuntSince() { return this.entityData.get(DATA_HUNT_SINCE); }
    @Override public long getFadeSince() { return this.entityData.get(DATA_FADE_SINCE); }

    /** Starts (or cancels) the slow despawn fade: the face darkens before he is removed. */
    public void setFading(boolean fading) {
        if (fading == (this.entityData.get(DATA_FADE_SINCE) >= 0L)) return;
        this.entityData.set(DATA_FADE_SINCE, fading ? this.level().getGameTime() : -1L);
    }

    public boolean isFading() { return this.entityData.get(DATA_FADE_SINCE) >= 0L; }

    // ---- fishing rod ability (see entity/ability/RodController): the pose phase (RodPose) and the game time it began
    @Override public int getRodPhase() { return this.entityData.get(DATA_ROD_PHASE); }
    @Override public long getRodSince() { return this.entityData.get(DATA_ROD_SINCE); }
    public void setRod(int phase, long since) {
        this.entityData.set(DATA_ROD_PHASE, phase);
        this.entityData.set(DATA_ROD_SINCE, since);
    }

    // ---- animation variants (see entity/anim): id of the playing idle / walk / chase / hurt variant, its start time, and the head aim (degrees)
    @Override public int getVariantId() { return this.entityData.get(DATA_VARIANT); }
    @Override public long getVariantSince() { return this.entityData.get(DATA_VARIANT_SINCE); }
    @Override public float getVariantAim() { return this.entityData.get(DATA_VARIANT_AIM); }
    public void setVariant(int id, long since, float aimDeg) {
        this.entityData.set(DATA_VARIANT, id);
        this.entityData.set(DATA_VARIANT_SINCE, since);
        this.entityData.set(DATA_VARIANT_AIM, aimDeg);
    }
    public void setVariantAim(float aimDeg) { this.entityData.set(DATA_VARIANT_AIM, aimDeg); }
    public com.wemmbudweller.entity.anim.AnimDirector animDirector() { return anim; }

    @Override public int getAttackTick() { return this.entityData.get(DATA_ATTACK_TICK); }
    public void setAttackTick(int t) { this.entityData.set(DATA_ATTACK_TICK, t); }

    @Override public AttackType getAttackType() { return AttackType.byId(this.entityData.get(DATA_ATTACK_TYPE)); }
    public void setAttackType(int id) { this.entityData.set(DATA_ATTACK_TYPE, id); }

    @Override public boolean isAttackMissed() { return this.entityData.get(DATA_ATTACK_MISSED); }
    public void setAttackMissed(boolean m) { this.entityData.set(DATA_ATTACK_MISSED, m); }

    public boolean isCloaked() { return this.entityData.get(DATA_CLOAKED); }
    public void setCloaked(boolean c) { this.entityData.set(DATA_CLOAKED, c); }

    public DwellerAudio audio() { return audio; }

    @Override public int getGlitchTicks() { return this.entityData.get(DATA_GLITCH); }
    public void setGlitchTicks(int t) { this.entityData.set(DATA_GLITCH, t); }

    @Override public int getTwitchTicks() { return this.entityData.get(DATA_TWITCH); }
    public void setTwitchTicks(int t) { this.entityData.set(DATA_TWITCH, t); }

    @Override public boolean isHuntingMode() { return this.entityData.get(DATA_HUNTING); }

    public void setHunting(boolean hunting) {
        if (hunting != this.entityData.get(DATA_HUNTING)) this.entityData.set(DATA_HUNT_SINCE, hunting ? this.level().getGameTime() : -1L);
        this.entityData.set(DATA_HUNTING, hunting);
        AttributeInstance speed = getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        speed.removeModifier(HUNT_SPEED_ID);
        if (hunting) {
            speed.addTransientModifier(new AttributeModifier(HUNT_SPEED_ID, "wemmbu_hunt_speed",
                    WemmbuConfig.HUNT_SPEED_MULTIPLIER.get() - 1.0D, AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
    }

    public boolean isVanished() { return this.entityData.get(DATA_VANISHED); }

    public void setVanished(boolean vanished) {
        this.entityData.set(DATA_VANISHED, vanished);
        this.setInvisible(vanished);
        this.setSilent(vanished);
    }

    public DwellerBrain getDwellerBrain() { return dwellerBrain; }

    public PostureController posture() { return posture; }

    // ------------------------------------------------------------- behaviour
    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance diff, MobSpawnType reason,
                                        @Nullable SpawnGroupData data, @Nullable CompoundTag tag) {
        SpawnGroupData result = super.finalizeSpawn(level, diff, reason, data, tag);
        applyConfigStats();
        return result;
    }

    private void applyConfigStats() {
        AttributeInstance hp = getAttribute(Attributes.MAX_HEALTH);
        if (hp != null) hp.setBaseValue(WemmbuConfig.MAX_HEALTH.get());
        setHealth(getMaxHealth());
        AttributeInstance sp = getAttribute(Attributes.MOVEMENT_SPEED);
        if (sp != null) sp.setBaseValue(WemmbuConfig.MOVE_SPEED.get());
        AttributeInstance dmg = getAttribute(Attributes.ATTACK_DAMAGE);
        if (dmg != null) dmg.setBaseValue(WemmbuConfig.FLAIL_DAMAGE.get());
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            postureO = postureC;
            postureC = getPostureDepth();
            return;
        }
        // the very first state has no change to stamp: give the face a start time (fresh spawn, or reloaded from disk)
        if (this.entityData.get(DATA_STATE_SINCE) == 0L) this.entityData.set(DATA_STATE_SINCE, level().getGameTime());
        dwellerBrain.tick((ServerLevel) level());
        posture.tick((ServerLevel) level());
        anim.tick((ServerLevel) level());
        audio.tick(dwellerBrain.state(), isHuntingMode(), getAttackTick() >= 0);
        if (getGlitchTicks() > 0) setGlitchTicks(getGlitchTicks() - 1);
        if (getTwitchTicks() > 0) setTwitchTicks(getTwitchTicks() - 1);
        else if (random.nextInt(isHuntingMode() ? 50 : 200) == 0) setTwitchTicks(4 + random.nextInt(6));
    }

    public void faceTowards(Entity target) {
        double dx = target.getX() - getX(), dz = target.getZ() - getZ();
        float yaw = (float) (Math.atan2(dz, dx) * 180.0D / Math.PI) - 90.0F;
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        // a path finder that does not insist on full standing headroom: he can crouch and crawl into low tunnels
        DwellerNavigation nav = new DwellerNavigation(this, level);
        nav.setCanFloat(false);
        return nav;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (isVanished()) return false;
        boolean result = super.hurt(source, amount);
        if (result && !level().isClientSide && isAlive()) {
            setGlitchTicks(6);
            com.wemmbudweller.sound.LibrarySounds.hurt(this);   // library layer on top of the original hurt sound
            dwellerBrain.berserk.onDwellerHurt((ServerLevel) level(), source, amount);   // hidden Berserker hit counter (server side)
            dwellerBrain.onHurt((ServerLevel) level(), source.getEntity());
            anim.onHurt(source, amount);
        }
        return result;
    }

    @Override
    public boolean causeFallDamage(float dist, float mult, DamageSource src) { return false; }

    @Override
    protected void registerGoals() { /* behaviour is handled by DwellerBrain */ }

    @Override public boolean isPickable() { return !isVanished() && super.isPickable(); }
    @Override public boolean isPushable() { return !isVanished() && super.isPushable(); }
    @Override public boolean removeWhenFarAway(double d) { return false; }
    @Override public boolean isPreventingPlayerRest(Player p) { return isHuntingMode(); }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    @Override public boolean canPickUpLoot() { return false; }
    @Override public boolean shouldDespawnInPeaceful() { return true; }

    /** The arms and flail reach well outside the 0.7 wide hitbox, so widen the box used for frustum culling. */
    @Override
    public net.minecraft.world.phys.AABB getBoundingBoxForCulling() { return this.getBoundingBox().inflate(3.5D, 0.5D, 3.5D); }

    @Override
    protected float getStandingEyeHeight(Pose pose, EntityDimensions dims) { return dims.height * 0.846F; }

    // ---------------------------------------------------------------- sounds
    /** Ambient sound is handled by looping lanes in {@link DwellerAudio} (fade-managed), not the vanilla timer. */
    @Override
    protected SoundEvent getAmbientSound() { return null; }

    @Override public int getAmbientSoundInterval() { return 220; }

    @Override
    public float getVoicePitch() {
        return isHuntingMode() ? 0.55F + random.nextFloat() * 0.3F : 0.8F + (random.nextFloat() - 0.5F) * 0.4F;
    }

    @Override protected SoundEvent getHurtSound(DamageSource src) { return ModSounds.HURT.get(); }
    /** Death sound is sent through the fade-managed channel in {@link #die}. */
    @Override protected SoundEvent getDeathSound() { return null; }
    @Override protected float getSoundVolume() { return 1.2F; }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        if (isVanished()) return;
        boolean heavy = isHuntingMode() || getAttackTick() >= 0 || isBerserk();
        playSound(heavy ? ModSounds.HEAVY_STEP.get() : ModSounds.STEP.get(), heavy ? 0.9F : 0.55F, 0.8F + random.nextFloat() * 0.3F);
        if (!level().isClientSide) com.wemmbudweller.sound.LibrarySounds.step(this, heavy);   // library layer on top of the original step
    }

    @Override
    public void die(DamageSource source) {
        if (!level().isClientSide && !isRemoved()) {
            dwellerBrain.flail.cancel(this);
            dwellerBrain.rod.reset();
            dwellerBrain.grudge.reset();
            dwellerBrain.spear.reset();
            dwellerBrain.berserk.end((ServerLevel) level());
            posture.reset();
            anim.reset();
            audio.stopAll();
            audio.oneShot(com.wemmbudweller.sound.SoundChannel.VOICE, ModSounds.DEATH.get(), 1.4F, 1.0F);
        }
        super.die(source);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide && getRemovalReason() == null) { dwellerBrain.rod.reset(); dwellerBrain.grudge.reset(); dwellerBrain.berserk.onRemoved(); }   // let go of a victim, drop the speed modifier
        if (!level().isClientSide && getRemovalReason() == null && reason == RemovalReason.DISCARDED && isAlive()) {
            audio.stopAll();
            audio.oneShot(com.wemmbudweller.sound.SoundChannel.EFFECT, ModSounds.DESPAWN.get(), 1.0F, 1.0F);
        } else if (!level().isClientSide && getRemovalReason() == null && reason != RemovalReason.KILLED) {
            audio.stopAll();
        }
        super.remove(reason);
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        audio.resendTo(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        audio.stopFor(player);
    }

    // ------------------------------------------------------------------ save
    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        dwellerBrain.save(tag);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        dwellerBrain.load(tag);
        anim.reset();
        setVanished(false);
        setCloaked(false);
        setGlowingTag(false);
        setHunting(false);
        setWeapon(0);
        setSpearAway(0);
        setSpearMoveId(-1);
        setFrenzy(false);
        posture.reset();
        setBerserk(BerserkState.NONE.id, 0);
        setDwellerState(DwellerState.STALKING);
    }
}
