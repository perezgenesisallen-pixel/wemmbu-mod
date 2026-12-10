package com.wemmbudweller.client.render;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;

/**
 * Render type for the face overlay: the normal lit entity translucent shader, but it never writes depth and keeps the quads
 * in the order they were submitted. That way overlapping face rectangles (eyelid over socket, cracks over the wash ...) can never
 * z-fight with each other, and the painter's order of {@code FaceGeometry} is respected. The class extends RenderType only to reach
 * its protected render-state constants.
 */
public final class FaceRenderTypes extends RenderType {
    private static final Map<ResourceLocation, RenderType> CACHE = new HashMap<>();

    private FaceRenderTypes(String name, VertexFormat format, VertexFormat.Mode mode, int size, boolean crumbling, boolean sort,
                            Runnable setup, Runnable clear) {
        super(name, format, mode, size, crumbling, sort, setup, clear);
        throw new IllegalStateException("not meant to be constructed");
    }

    /** Lit, alpha-blended, depth-test only. Render thread only. */
    public static RenderType overlay(ResourceLocation texture) {
        RenderType type = CACHE.get(texture);
        if (type == null) {
            type = create("wemmbu_dweller_face", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, false,
                    RenderType.CompositeState.builder()
                            .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
                            .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                            .setCullState(NO_CULL)
                            .setLightmapState(LIGHTMAP)
                            .setOverlayState(OVERLAY)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false));
            CACHE.put(texture, type);
        }
        return type;
    }
}
