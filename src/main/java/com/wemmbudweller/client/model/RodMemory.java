package com.wemmbudweller.client.model;

import com.wemmbudweller.entity.ability.DwellerMotion;
import net.minecraft.world.entity.Entity;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Client-side memory of the fishing-rod animation of every Dweller: it remembers the phase that was just left so the model can fade it out
 * (no snapping between Casting / Waiting / Hooked / Reeling / Failed cast), and the model-space position of the rod tip as it was actually
 * drawn, so the hook renderer can attach the fishing line to exactly that point.
 */
public final class RodMemory {
    private RodMemory() {}

    /** ticks a replaced phase takes to fade out */
    public static final float FADE = 8.0F;

    private static final class Mem {
        int phase;
        long since = Long.MIN_VALUE;
        int prevPhase;
        float prevT, lastT, switchedAt = -1000.0F;
        float tipStamp = -1000.0F;
        final double[] tip = new double[3];
    }

    private static final Map<Entity, Mem> MEM = new WeakHashMap<>();

    /** Fills the rod fields of the motion input. {@code now} = game time + partial tick. */
    public static void feed(Entity e, int phase, long since, float now, DwellerMotion.In in) {
        Mem m = MEM.get(e);
        if (m == null) {
            if (phase == 0) { in.rodPhase = 0; in.rodPrevPhase = 0; in.rodBlend = 1.0F; return; }
            m = new Mem();
            MEM.put(e, m);
        }
        if (m.phase != phase || m.since != since) {
            if (m.phase != 0) {
                m.prevPhase = m.phase;
                m.prevT = m.lastT;
                m.switchedAt = now;
            }
            m.phase = phase;
            m.since = since;
        }
        float t = Math.max(0.0F, now - since);
        m.lastT = t;
        in.rodPhase = phase;
        in.rodT = t;
        float fade = (now - m.switchedAt) / FADE;
        if (m.prevPhase != 0 && fade < 1.0F && fade >= 0.0F) {
            in.rodPrevPhase = m.prevPhase;
            in.rodPrevT = m.prevT;
            in.rodBlend = fade * fade * (3.0F - 2.0F * fade);
        } else {
            m.prevPhase = 0;
            in.rodPrevPhase = 0;
            in.rodBlend = 1.0F;
        }
    }

    /** Remembers where the rod tip was drawn (model space, px). */
    public static void recordTip(Entity e, float now, double[] tip) {
        Mem m = MEM.get(e);
        if (m == null) return;
        System.arraycopy(tip, 0, m.tip, 0, 3);
        m.tipStamp = now;
    }

    /** The last drawn rod tip in model space, or null if it is older than a few frames. */
    public static double[] freshTip(Entity e, float now) {
        Mem m = MEM.get(e);
        if (m == null || now - m.tipStamp > 0.6F || now < m.tipStamp - 0.01F) return null;
        return m.tip;
    }
}
