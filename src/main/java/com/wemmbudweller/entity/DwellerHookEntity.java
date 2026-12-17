package com.wemmbudweller.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * The hook of Wemmbu's fishing rod. It is a plain synced entity: its position (and so its smooth movement on every client) is driven by the
 * {@code RodController} on the server; the client renderer draws the 3D hook and the fishing line from the rod tip to it. It removes itself
 * if its owner is gone or no longer using the rod, so a hook can never be left behind.
 */
public class DwellerHookEntity extends Entity {
    public static final int FLYING = 0, HOOKED = 1, RETURNING = 2;

    private static final EntityDataAccessor<Integer> DATA_OWNER = SynchedEntityData.defineId(DwellerHookEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_STATE = SynchedEntityData.defineId(DwellerHookEntity.class, EntityDataSerializers.INT);

    @Nullable private UUID owner;

    public DwellerHookEntity(EntityType<? extends DwellerHookEntity> type, Level level) {
        super(type, level);
        this.noCulling = true;
        this.noPhysics = true;
    }

    public void start(WemmbuDwellerEntity thrower, Vec3 from) {
        this.owner = thrower.getUUID();
        this.entityData.set(DATA_OWNER, thrower.getId());
        this.setPos(from.x, from.y, from.z);
        this.xo = from.x; this.yo = from.y; this.zo = from.z;
    }

    public int ownerId() { return this.entityData.get(DATA_OWNER); }

    public int state() { return this.entityData.get(DATA_STATE); }

    public void setState(int s) { this.entityData.set(DATA_STATE, s); }

    /** points the hook along a direction (used for its orientation only) */
    public void face(Vec3 d) {
        double h = Math.sqrt(d.x * d.x + d.z * d.z);
        this.setYRot((float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG));
        this.setXRot((float) (-(Mth.atan2(d.y, h) * Mth.RAD_TO_DEG)));
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(DATA_OWNER, -1);
        this.entityData.define(DATA_STATE, FLYING);
    }

    @Override protected void readAdditionalSaveData(CompoundTag tag) { }

    @Override protected void addAdditionalSaveData(CompoundTag tag) { }

    @Override public boolean isNoGravity() { return true; }

    @Override public boolean isPickable() { return false; }

    @Override public boolean displayFireAnimation() { return false; }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() { return NetworkHooks.getEntitySpawningPacket(this); }

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel sl)) return;
        // never outlive the ability: no owner, owner dead, or the owner is not using the rod any more
        Entity o = owner == null ? null : sl.getEntity(owner);
        if (!(o instanceof WemmbuDwellerEntity w) || !w.isAlive() || (tickCount > 6 && w.getRodPhase() == 0) || tickCount > 600) discard();
    }
}
