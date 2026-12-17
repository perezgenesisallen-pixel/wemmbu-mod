package com.wemmbudweller.client.fx;

import com.wemmbudweller.WemmbuDwellerMod;
import com.wemmbudweller.config.WemmbuClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Subtle screen feedback for the player who is on Wemmbu's line: a dark, slightly red vignette that tightens while hooked, a small pull of the
 * field of view toward the line, and a short camera tug with every reel stroke (the tug is skipped when flashing is reduced). Everything fades
 * out by itself within about a second if the server never sends the END message (disconnect, death, dimension change).
 */
@Mod.EventBusSubscriber(modid = WemmbuDwellerMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class HookFeedback {
    private HookFeedback() {}

    private static boolean hooked;
    private static int silence;           // ticks since the last message from the server
    private static float level, prevLevel;
    private static float tug, prevTug;
    private static int tugSide = 1;

    public static void onPacket(int mode, float strength) {
        switch (mode) {
            case 0 -> { hooked = true; silence = 0; tug = Math.max(tug, 0.8F); }
            case 1 -> { hooked = true; silence = 0; tug = Math.min(1.2F, Math.max(tug, strength)); tugSide = -tugSide; }
            default -> hooked = false;
        }
    }

    public static float level(float partial) { return Mth.lerp(partial, prevLevel, level); }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        prevLevel = level;
        prevTug = tug;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) { hooked = false; level = prevLevel = 0.0F; tug = prevTug = 0.0F; return; }
        if (hooked && ++silence > 60) hooked = false;                 // the END message was lost: do not stay dark forever
        level += ((hooked ? 1.0F : 0.0F) - level) * (hooked ? 0.25F : 0.12F);
        if (level < 0.01F && !hooked) level = 0.0F;
        tug *= 0.78F;
        if (tug < 0.01F) tug = 0.0F;
    }

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov e) {
        if (!WemmbuClientConfig.CAMERA_EFFECTS.get()) return;
        float l = level((float) e.getPartialTick());
        if (l < 0.01F) return;
        float t = Mth.lerp((float) e.getPartialTick(), prevTug, tug);
        e.setFOV(e.getFOV() * (1.0F - 0.05F * l - 0.03F * t));     // the view narrows a little, and snaps tighter with each tug
    }

    @SubscribeEvent
    public static void onCamera(ViewportEvent.ComputeCameraAngles e) {
        if (!WemmbuClientConfig.CAMERA_EFFECTS.get() || WemmbuClientConfig.REDUCE_FLASHING.get()) return;
        float t = Mth.lerp((float) e.getPartialTick(), prevTug, tug);
        if (t < 0.01F) return;
        e.setPitch(e.getPitch() + 1.6F * t);                          // pulled forward and down
        e.setRoll(e.getRoll() + 1.4F * t * tugSide);
    }

    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Post e) {
        float l = level(e.getPartialTick());
        if (l < 0.02F) return;
        float t = Mth.lerp(e.getPartialTick(), prevTug, tug);
        GuiGraphics g = e.getGuiGraphics();
        int w = e.getWindow().getGuiScaledWidth(), h = e.getWindow().getGuiScaledHeight();
        int steps = 16;
        float reach = 0.18F + 0.07F * l + 0.04F * t;
        for (int s = 0; s < steps; s++) {
            float f = 1.0F - (float) s / steps;
            int a = (int) (f * f * (70.0F * l + 40.0F * t));
            if (a <= 0) continue;
            int col = (Math.min(a, 150) << 24) | 0x14040A;           // near-black with a trace of red
            int tx = (int) (w * reach / steps), ty = (int) (h * reach / steps);
            g.fill(s * tx, 0, (s + 1) * tx, h, col);
            g.fill(w - (s + 1) * tx, 0, w - s * tx, h, col);
            g.fill(0, s * ty, w, (s + 1) * ty, col);
            g.fill(0, h - (s + 1) * ty, w, h - s * ty, col);
        }
    }
}
