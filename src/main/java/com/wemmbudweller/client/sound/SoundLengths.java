package com.wemmbudweller.client.sound;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.wemmbudweller.WemmbuDwellerMod;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

import java.io.InputStreamReader;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;

/** Durations (seconds) of the bundled .ogg files, read from assets/wemmbu_dweller/sound_lengths.json. Used for tail fades and loop crossfades. */
public final class SoundLengths {
    private static Map<String, Double> lengths;

    private SoundLengths() {}

    private static void load() {
        lengths = new HashMap<>();
        try {
            var res = Minecraft.getInstance().getResourceManager().getResource(new ResourceLocation(WemmbuDwellerMod.MODID, "sound_lengths.json"));
            if (res.isPresent()) {
                try (Reader r = new InputStreamReader(res.get().open())) {
                    JsonObject o = JsonParser.parseReader(r).getAsJsonObject();
                    o.entrySet().forEach(e -> lengths.put(e.getKey(), e.getValue().getAsDouble()));
                }
            }
        } catch (Exception ex) {
            WemmbuDwellerMod.LOGGER.warn("Could not read sound_lengths.json; tail fades are disabled", ex);
        }
    }

    /** @param soundPath the Sound location path, e.g. "entity/dweller/whisper_1". @return seconds, or -1 if unknown */
    public static double seconds(String soundPath) {
        if (lengths == null) load();
        return lengths.getOrDefault(soundPath, -1.0);
    }

    public static void invalidate() { lengths = null; }
}
