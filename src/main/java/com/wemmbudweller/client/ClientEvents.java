package com.wemmbudweller.client;

import com.wemmbudweller.WemmbuDwellerMod;
import com.wemmbudweller.config.WemmbuClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FogType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Random;

/** Client-only "reality distortion": FOV/camera drift, fog, vignette, glitch bars, detuned sounds. */
@Mod.EventBusSubscriber(modid = WemmbuDwellerMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ClientEvents {
    private ClientEvents() {}

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        ClientDreadState.tick();
        com.wemmbudweller.client.sound.DwellerSoundManager.tick();
        com.wemmbudweller.client.fx.BerserkDistortion.tick();
    }

    private static float time() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : (mc.level.getGameTime() + mc.getFrameTime());
    }

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov e) {
        if (!WemmbuClientConfig.CAMERA_EFFECTS.get()) return;
        float punch = com.wemmbudweller.client.fx.BerserkDistortion.fovScale();         // the Berserker's scream
        if (punch != 1.0F) e.setFOV(e.getFOV() * punch);
        float i = ClientDreadState.intensity();
        if (i < 0.02F) return;
        float t = time();
        double squeeze = 1.0 - 0.07 * i + Math.sin(t * 0.09F) * 0.02 * i;
        if (ClientDreadState.isHunting()) squeeze += Math.max(0, Math.sin(t * 0.35F)) * -0.025 * i; // heartbeat
        e.setFOV(e.getFOV() * squeeze);
    }

    @SubscribeEvent
    public static void onCamera(ViewportEvent.ComputeCameraAngles e) {
        if (!WemmbuClientConfig.CAMERA_EFFECTS.get()) return;
        float i = ClientDreadState.intensity();
        float t = time();
        com.wemmbudweller.client.fx.BerserkDistortion.update();                          // once per frame, before the world is drawn
        float roll = com.wemmbudweller.client.fx.BerserkDistortion.cameraRoll(t);        // the Berserker's scream rattles the view
        if (roll != 0.0F) e.setRoll(e.getRoll() + roll);
        if (i > 0.02F) {
            e.setRoll(e.getRoll() + Mth.sin(t * 0.07F) * 2.0F * i);
            e.setPitch(e.getPitch() + Mth.sin(t * 0.13F + 1.7F) * 0.4F * i);
        }
        if (!WemmbuClientConfig.REDUCE_FLASHING.get() && ClientDreadState.pulseActive()) {
            float p = ClientDreadState.pulse();
            Random r = new Random((long) (t * 0.5F));
            e.setYaw(e.getYaw() + (r.nextFloat() - 0.5F) * 3.0F * p);
            e.setRoll(e.getRoll() + (r.nextFloat() - 0.5F) * 4.0F * p);
        }
    }

    @SubscribeEvent
    public static void onFog(ViewportEvent.RenderFog e) {
        if (!WemmbuClientConfig.FOG_EFFECTS.get()) return;
        float i = ClientDreadState.intensity();
        if (i < 0.05F || e.getMode() != FogRenderer.FogMode.FOG_TERRAIN) return;
        if (e.getCamera().getFluidInCamera() != FogType.NONE) return;
        float far = e.getFarPlaneDistance();
        float target = Math.min(far, 28.0F);
        e.setFarPlaneDistance(Mth.lerp(i * 0.8F, far, target));
        e.setNearPlaneDistance(Mth.lerp(i * 0.8F, e.getNearPlaneDistance(), 2.0F));
        e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onFogColor(ViewportEvent.ComputeFogColor e) {
        float i = ClientDreadState.intensity();
        if (i < 0.05F || !WemmbuClientConfig.FOG_EFFECTS.get()) return;
        float k = 1.0F - 0.75F * i;
        e.setRed(e.getRed() * k + 0.02F * i);
        e.setGreen(e.getGreen() * k);
        e.setBlue(e.getBlue() * k + 0.03F * i);
    }

    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Pre e) {
        if (!WemmbuClientConfig.SCREEN_EFFECTS.get()) return;
        float i = ClientDreadState.intensity();
        float pulse = WemmbuClientConfig.REDUCE_FLASHING.get() ? 0 : ClientDreadState.pulse();
        if (i < 0.03F && pulse <= 0) return;
        GuiGraphics g = e.getGuiGraphics();
        int w = e.getWindow().getGuiScaledWidth(), h = e.getWindow().getGuiScaledHeight();

        // vignette: stacked translucent strips on every edge
        if (i > 0.03F) {
            int steps = 18;
            float reach = 0.22F + 0.2F * i;
            for (int s = 0; s < steps; s++) {
                float f = 1.0F - (float) s / steps;
                int a = (int) (f * f * 150 * i);
                if (a <= 0) continue;
                int col = (a << 24) | 0x05000A;
                int tx = (int) (w * reach / steps), ty = (int) (h * reach / steps);
                g.fill(s * tx, 0, (s + 1) * tx, h, col);
                g.fill(w - (s + 1) * tx, 0, w - s * tx, h, col);
                g.fill(0, s * ty, w, (s + 1) * ty, col);
                g.fill(0, h - (s + 1) * ty, w, h - s * ty, col);
            }
        }

        // glitch bars while a pulse is active
        if (pulse > 0.02F) {
            Random r = new Random((long) (time() * 0.6F) * 31L);
            int bars = 3 + (int) (pulse * 5);
            for (int b = 0; b < bars; b++) {
                int y = r.nextInt(h), bh = 2 + r.nextInt(10 + (int) (pulse * 14));
                int x = r.nextInt(Math.max(1, w / 3)), bw = w / 3 + r.nextInt(Math.max(1, w * 2 / 3));
                int a = (int) (Mth.clamp(pulse, 0, 1) * 70);
                g.fill(x, y, Math.min(w, x + bw), Math.min(h, y + bh), (a << 24) | (r.nextBoolean() ? 0x3300AA : 0x00A0A0));
                g.fill(Math.min(w, x + 3), y, Math.min(w, x + bw + 3), Math.min(h, y + bh), (a / 2 << 24) | 0xAA0030);
            }
        }
    }

    @SubscribeEvent
    public static void onPlaySound(PlaySoundEvent e) {
        if (!WemmbuClientConfig.SOUND_DISTORTION.get()) return;
        SoundInstance s = e.getSound();
        if (s == null || s instanceof DistortedSoundInstance || s instanceof TickableSoundInstance) return;
        float i = ClientDreadState.intensity();
        if (i < 0.12F || s.isLooping() || s.isRelative()) return;
        if (WemmbuDwellerMod.MODID.equals(s.getLocation().getNamespace())) return;
        SoundSource src = s.getSource();
        if (src == SoundSource.MASTER || src == SoundSource.MUSIC || src == SoundSource.RECORDS || src == SoundSource.VOICE) return;
        e.setSound(new DistortedSoundInstance(s, i, (float) Math.random()));
    }
}
