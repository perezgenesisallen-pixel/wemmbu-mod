package com.wemmbudweller.client.fx;

import com.wemmbudweller.WemmbuDwellerMod;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Client hooks of the Berserker screen distortion: remember the camera while the world renders, warp the finished picture, draw the fallback overlay. */
@Mod.EventBusSubscriber(modid = WemmbuDwellerMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class BerserkFxEvents {
    private BerserkFxEvents() {}

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent e) {
        RenderLevelStageEvent.Stage stage = e.getStage();
        if (stage == RenderLevelStageEvent.Stage.AFTER_SKY) {
            BerserkDistortion.captureCamera(e.getProjectionMatrix(), e.getPoseStack().last().pose(), e.getCamera().getPosition());
        } else if (stage == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            BerserkDistortion.renderWorld();
        }
    }

    /** First among the GUI handlers, so the fallback vignette is under the HUD and the shader (if the world pass did not run it) sees the bare world. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onGuiPre(RenderGuiEvent.Pre e) {
        BerserkDistortion.renderGui(e.getGuiGraphics());
    }
}
