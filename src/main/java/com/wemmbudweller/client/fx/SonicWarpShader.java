package com.wemmbudweller.client.fx;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.wemmbudweller.WemmbuDwellerMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EffectInstance;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;

/**
 * The full-screen warp of the Berserker's scream: one vanilla post-process chain with two passes (the {@code sonic_warp} program into a spare target, then a
 * blit back), built lazily the first time it is needed and closed again after half a minute without use. It runs at the start of the GUI render, when the
 * finished world picture is in the main target and nothing of the HUD has been drawn yet, exactly where vanilla runs its own post effects.
 *
 * If anything about it fails (missing resource, shader compile error, GL error) the failure is logged once, the shader is switched off for the rest of the
 * session and {@link BerserkDistortion} falls back to the camera shake / vignette / glitch bars, so the game never breaks because of it.
 */
public final class SonicWarpShader {
    private static final String PROGRAM = WemmbuDwellerMod.MODID + ":sonic_warp";
    private static final ResourceLocation CHAIN = new ResourceLocation(WemmbuDwellerMod.MODID, "shaders/post/sonic_warp.json");
    private static final int GL_LINEAR = 9729, GL_NEAREST = 9728;
    private static final int IDLE_CLOSE_TICKS = 600;

    private static PostChain chain;
    private static PostPass warp;
    private static int width = -1, height = -1;
    private static boolean failed;
    private static int idle;

    private SonicWarpShader() {}

    /** False after a failure: the caller then uses the fallback. */
    public static boolean usable() { return !failed; }

    /** Called every client tick with whether the effect was drawn recently; frees the GPU memory after half a minute of no use. */
    public static void idleTick(boolean used) {
        if (used) { idle = 0; return; }
        if (chain != null && ++idle >= IDLE_CLOSE_TICKS) close();
    }

    /**
     * Warps the main render target. Must be called on the render thread with the finished world picture in the main target.
     *
     * @return true when the shader ran (false: use the fallback)
     */
    public static boolean apply(float strength, float loud, float glitch, float chroma, float headU, float headV, float hazeRadius, float hazeStrength,
                                float seconds, float aspect) {
        if (failed) return false;
        Minecraft mc = Minecraft.getInstance();
        try {
            RenderTarget main = mc.getMainRenderTarget();
            int w = mc.getWindow().getWidth(), h = mc.getWindow().getHeight();
            if (chain == null) build(mc, main, w, h);
            else if (w != width || h != height) {
                chain.resize(w, h);
                width = w;
                height = h;
            }
            EffectInstance fx = warp.getEffect();
            fx.safeGetUniform("Params").set(strength, loud, glitch, seconds);
            fx.safeGetUniform("Head").set(headU, headV, hazeRadius, hazeStrength);
            fx.safeGetUniform("Extra").set(aspect, 0.0F, chroma, 0.0F);

            // the same GL state vanilla sets up before its post effects
            RenderSystem.disableBlend();
            RenderSystem.disableDepthTest();
            RenderSystem.resetTextureMatrix();
            main.setFilterMode(GL_LINEAR);               // smooth warping instead of stair-stepped pixels
            try {
                chain.process(0.0F);
            } finally {
                main.setFilterMode(GL_NEAREST);          // what vanilla uses for the main target
            }
            main.bindWrite(true);
            RenderSystem.enableBlend();
            RenderSystem.enableDepthTest();
            RenderSystem.defaultBlendFunc();
            return true;
        } catch (Throwable t) {
            failed = true;
            WemmbuDwellerMod.LOGGER.warn("Berserker screen shader disabled for this session, using the camera/vignette fallback instead: {}", t.toString());
            close();
            try {
                Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
            } catch (Throwable ignored) {
                // nothing more to do
            }
            return false;
        }
    }

    private static void build(Minecraft mc, RenderTarget main, int w, int h) throws IOException {
        PostChain c = new PostChain(mc.getTextureManager(), mc.getResourceManager(), main, CHAIN);
        try {
            RenderTarget swap = c.getTempTarget("swap");
            if (swap == null) throw new IllegalStateException("post chain has no swap target");
            PostPass p = c.addPass(PROGRAM, main, swap);       // main -> swap, warped
            c.addPass("blit", swap, main);                      // swap -> main
            c.resize(w, h);                                     // hands the orthographic matrix to the new passes
            chain = c;
            warp = p;
            width = w;
            height = h;
        } catch (IOException | RuntimeException e) {
            c.close();
            throw e;
        }
    }

    /** Frees the post chain (it is rebuilt on the next use unless the shader failed). */
    public static void close() {
        if (chain != null) {
            try {
                chain.close();
            } catch (Throwable ignored) {
                // closing a half-built chain may fail; there is nothing to do about it
            }
        }
        chain = null;
        warp = null;
        idle = 0;
    }
}
