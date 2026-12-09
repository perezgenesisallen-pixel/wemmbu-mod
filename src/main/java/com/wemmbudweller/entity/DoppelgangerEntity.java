package com.wemmbudweller.entity;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * A silent copy of the targeted player. It behaves exactly like the False Wemmbu decoy
 * (visible only to its target, vanishes when approached, stared at or hit) but is drawn with the target's own skin.
 */
public class DoppelgangerEntity extends FalseWemmbuEntity {
    public DoppelgangerEntity(EntityType<? extends DoppelgangerEntity> type, Level level) {
        super(type, level);
    }
}
