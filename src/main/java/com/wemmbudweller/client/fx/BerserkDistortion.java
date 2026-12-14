package com.wemmbudweller.client.fx;

import com.wemmbudweller.config.WemmbuClientConfig;
import com.wemmbudweller.entity.WemmbuDwellerEntity;
import com.wemmbudweller.entity.berserk.BerserkState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Client side of the Berserker's sonic screen distortion. The server only syncs the Berserker state and the world time it began; this class turns that into
 * a strength per frame for the player (see {@link DistortionMath}), warps the screen with {@link SonicWarpShader} and, when the shader is switched off or fails,
 * draws a red vignette / glitch bar fallback instead (the camera shake and field-of-view punch are separate and have their own setting). Nothing is permanent:
 * the effect exists only while a Berserker Dweller within the configured radius is in Berserker Mode, it fades with distance, and it is gone the same frame he
 * leaves the mode, is removed, or the player moves out of range.
 *
 * Frame order: the camera event asks {@link #update()} for the roll, the end of the world render ({@link #renderWorld()}) warps the finished picture, and the
 * start of the GUI render ({@link #renderGui}) is the safety net - it runs the shader if the world pass did not, or draws the fallback overlay.
 */
public final class BerserkDistortion {
    /** below this strength nothing is drawn */
    private static final float MIN_STRENGTH = 0.012F;
    /** size of the haze around his head and body, as a fraction of (projection scale / depth): his body is about 3.9 blocks tall */
    private static final float HAZE_SIZE = 0.46F;

    private static final List<WemmbuDwellerEntity> NEAR = new ArrayList<>();
    /** entity id -> world time the activation scream began, so the aftermath can fade after the state has moved on to the chase */
    private static final Map<Integer, Double> TRANSFORM_START = new HashMap<>();
    private static final DistortionMath.Out SCRATCH = new DistortionMath.Out(), BEST = new DistortionMath.Out();
    private static final Matrix4f VIEW_PROJ = new Matrix4f();
    private static final Vector4f TMP = new Vector4f();

    private static Vec3 camPos = Vec3.ZERO;
    private static float projM11 = 1.0F;
    private static boolean haveCamera;
    private static Vec3 headPos = Vec3.ZERO;
    private static boolean hasHead;

    /** this frame's result (after the player's multipliers) */
    private static float cur, curLoud, curGlitch, curHaze;
    /** GUI frames drawn so far, and the GUI frame number the shader was last applied in (by the world pass) */
    private static long guiFrames, worldFrame = -1L;

    private BerserkDistortion() {}

    // ---------------------------------------------------------------------------------------------- settings
    private static float multiplier() {
        return (float) (WemmbuClientConfig.BERSERK_DISTORTION_STRENGTH.get() * WemmbuClientConfig.EFFECT_INTENSITY.get());
    }

    private static boolean effectOn() {
        return WemmbuClientConfig.BERSERK_DISTORTION.get() && multiplier() > 0.005F;
    }

    /** True while the full-screen shader is the thing that warps the picture (then the camera shake is kept softer). */
    private static boolean shaderExpected() {
        return WemmbuClientConfig.BERSERK_SHADER.get() && WemmbuClientConfig.SCREEN_EFFECTS.get() && SonicWarpShader.usable();
    }

    // ---------------------------------------------------------------------------------------------- once per client tick
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        NEAR.clear();
        if (mc.level == null || mc.player == null) {
            TRANSFORM_START.clear();
            cur = 0.0F;
            SonicWarpShader.idleTick(false);
            return;
        }
        if (effectOn()) {
            double radius = WemmbuClientConfig.BERSERK_DISTORTION_RADIUS.get();
            List<WemmbuDwellerEntity> found = mc.level.getEntitiesOfClass(WemmbuDwellerEntity.class, mc.player.getBoundingBox().inflate(radius + 4.0),
                    WemmbuDwellerEntity::isBerserk);
            Set<Integer> ids = new HashSet<>();
            for (WemmbuDwellerEntity d : found) {
                NEAR.add(d);
                ids.add(d.getId());
                if (d.getBerserkState() == BerserkState.TRANSFORM.id) TRANSFORM_START.put(d.getId(), (double) d.getBerserkSince());
            }
            TRANSFORM_START.keySet().retainAll(ids);
        } else {
            TRANSFORM_START.clear();
        }
        SonicWarpShader.idleTick(cur > MIN_STRENGTH);
    }

    // ---------------------------------------------------------------------------------------------- every frame
    /** Called while the world renders (stage AFTER_SKY) with the view-projection of this frame: used to find his head on the screen. */
    public static void captureCamera(Matrix4f projection, Matrix4f view, Vec3 cameraPosition) {
        VIEW_PROJ.set(projection).mul(view);
        projM11 = projection.m11();
        camPos = cameraPosition;
        haveCamera = true;
    }

    /** Recomputes this frame's strength from the strongest Berserker around (cheap: a handful of entities at most, usually none). */
    public static void update() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        cur = 0.0F;
        curLoud = 0.0F;
        curGlitch = 0.0F;
        curHaze = 0.0F;
        hasHead = false;
        if (level == null || NEAR.isEmpty()) return;
        float partial = mc.getFrameTime();
        double now = level.getGameTime() + partial;
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        double radius = WemmbuClientConfig.BERSERK_DISTORTION_RADIUS.get();
        boolean reduce = WemmbuClientConfig.REDUCE_FLASHING.get();
        BEST.clear();
        for (WemmbuDwellerEntity d : NEAR) {
            if (d.isRemoved() || !d.isBerserk()) continue;        // gone: no effect from this frame on
            Vec3 head = d.getPosition(partial).add(0.0, d.getBbHeight() * 0.9, 0.0);
            double dist = head.distanceTo(cam);
            float bt = (float) (now - d.getBerserkSince());
            float since = -1.0F;
            if (d.getBerserkState() == BerserkState.TRANSFORM.id) since = bt;
            else {
                Double start = TRANSFORM_START.get(d.getId());
                if (start != null) since = (float) (now - start);
            }
            DistortionMath.compute(SCRATCH, d.getBerserkState(), bt, since, dist, radius, d.getId(), now, reduce);
            if (SCRATCH.strength > BEST.strength) {
                BEST.copyFrom(SCRATCH);
                headPos = head;
                hasHead = true;
            }
        }
        float m = multiplier();
        cur = Math.min(1.8F, BEST.strength * m);
        curLoud = BEST.loud;
        curGlitch = BEST.glitch * Math.min(1.0F, m);
        curHaze = BEST.haze * Math.min(1.0F, m);
    }

    /**
     * The end of the world render (Forge stage AFTER_LEVEL): the finished picture is in the main target, the hand and the HUD are still to come.
     * Working here also covers a hidden HUD (F1) and screenshots.
     */
    public static void renderWorld() {
        update();
        if (tryShader()) worldFrame = guiFrames;
    }

    /**
     * The start of the GUI render. If the world pass did not warp this frame (stage not fired, shader off or failed) the shader is tried here, and when it
     * is off or has failed the fallback overlay is drawn instead.
     */
    public static void renderGui(GuiGraphics g) {
        boolean drawn = worldFrame == guiFrames;
        if (!drawn) {
            update();
            drawn = tryShader();
        }
        if (!drawn && cur >= MIN_STRENGTH && WemmbuClientConfig.SCREEN_EFFECTS.get()) fallback(g, Minecraft.getInstance());
        guiFrames++;
    }

    /** Runs the shader for this frame's strength. False when there is nothing to draw, the shader is off, or it failed. */
    private static boolean tryShader() {
        if (cur < MIN_STRENGTH || !shaderExpected()) return false;
        Minecraft mc = Minecraft.getInstance();
        float aspect = mc.getWindow().getWidth() / (float) Math.max(1, mc.getWindow().getHeight());
        float hu = 0.5F, hv = 0.55F, hr = 0.2F, hs = 0.0F;
        if (hasHead && haveCamera) {
            TMP.set((float) (headPos.x - camPos.x), (float) (headPos.y - camPos.y), (float) (headPos.z - camPos.z), 1.0F);
            VIEW_PROJ.transform(TMP);
            if (TMP.w > 0.05F) {                                   // in front of the camera
                hu = TMP.x / TMP.w * 0.5F + 0.5F;
                hv = TMP.y / TMP.w * 0.5F + 0.5F;
                hr = Mth.clamp(HAZE_SIZE * projM11 / TMP.w, 0.03F, 0.6F);
                hs = curHaze;
            }
        }
        long t = mc.level == null ? 0L : mc.level.getGameTime();
        float seconds = (float) ((t + mc.getFrameTime()) / 20.0 % 600.0);
        return SonicWarpShader.apply(cur, curLoud, curGlitch, 1.0F, hu, hv, hr, hs, seconds, aspect);
    }

    /** No shader: a red vignette that breathes with the scream and, unless flashing is reduced, glitch bars. */
    private static void fallback(GuiGraphics g, Minecraft mc) {
        int w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
        float s = Math.min(1.0F, cur);
        int steps = 14;
        float reach = 0.20F + 0.16F * s;
        for (int i = 0; i < steps; i++) {
            float f = 1.0F - (float) i / steps;
            int a = (int) (f * f * 130.0F * s);
            if (a <= 0) continue;
            int col = (a << 24) | 0x300004;
            int tx = Math.max(1, (int) (w * reach / steps)), ty = Math.max(1, (int) (h * reach / steps));
            g.fill(i * tx, 0, (i + 1) * tx, h, col);
            g.fill(w - (i + 1) * tx, 0, w - i * tx, h, col);
            g.fill(0, i * ty, w, (i + 1) * ty, col);
            g.fill(0, h - (i + 1) * ty, w, h - i * ty, col);
        }
        if (curGlitch > 0.05F) {
            long t = mc.level == null ? 0L : mc.level.getGameTime() / 2;
            Random r = new Random(t * 31L + 7L);
            int bars = 2 + (int) (curGlitch * 5.0F);
            for (int b = 0; b < bars; b++) {
                int y = r.nextInt(Math.max(1, h)), bh = 2 + r.nextInt(8 + (int) (curGlitch * 12.0F));
                int x = r.nextInt(Math.max(1, w / 3)), bw = w / 3 + r.nextInt(Math.max(1, w * 2 / 3));
                int a = (int) (Mth.clamp(curGlitch, 0.0F, 1.0F) * 70.0F);
                g.fill(x, y, Math.min(w, x + bw), Math.min(h, y + bh), (a << 24) | (r.nextBoolean() ? 0xAA0030 : 0x00A0A0));
            }
        }
    }

    // ---------------------------------------------------------------------------------------------- camera
    /** Camera roll (degrees): the scream rattles the view. Softer when the shader already warps the picture. */
    public static float cameraRoll(float timeTicks) {
        if (cur < 0.02F || !WemmbuClientConfig.CAMERA_EFFECTS.get()) return 0.0F;
        float k = shaderExpected() ? 0.55F : 1.0F;
        float jitter = WemmbuClientConfig.REDUCE_FLASHING.get() ? 0.0F : 0.5F * curLoud * Mth.sin(timeTicks * 4.7F + 1.0F);
        return k * Math.min(1.2F, cur) * (1.4F * Mth.sin(timeTicks * 1.9F) + jitter);
    }

    /** A short punch in the field of view with the loudness (1.0 = none). */
    public static float fovScale() {
        if (cur < 0.02F || !WemmbuClientConfig.CAMERA_EFFECTS.get()) return 1.0F;
        return 1.0F - 0.035F * Math.min(1.2F, cur) * curLoud;
    }

    /** The strength drawn this frame (for the debug command). */
    public static float currentStrength() { return cur; }
}
