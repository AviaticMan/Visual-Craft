package com.example.visualcraft.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public abstract class ModRenderTypes extends RenderType {
    private static final Map<Integer, RenderType> VIDEO_RENDER_TYPES = new ConcurrentHashMap<>();

    private static final RenderType SOLID_SCREEN_COLOR = create(
            "visualcraft_solid_screen",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,
            256,
            false,
            true,
            CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setDepthTestState(LEQUAL_DEPTH_TEST)
                    .setCullState(NO_CULL)
                    .setLightmapState(NO_LIGHTMAP)
                    .setOverlayState(NO_OVERLAY)
                    .createCompositeState(false)
    );

    private ModRenderTypes(String name, VertexFormat format, VertexFormat.Mode mode,
                           int bufferSize, boolean affectsCrumbling, boolean sortOnUpload,
                           Runnable setupState, Runnable clearState) {
        super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setupState, clearState);
    }

    public static RenderType getSolidScreenColor() {
        return SOLID_SCREEN_COLOR;
    }

    public static RenderType getVideoRenderType(int textureId) {
        return VIDEO_RENDER_TYPES.computeIfAbsent(textureId, id -> {
            RenderStateShard.EmptyTextureStateShard textureState = new RenderStateShard.EmptyTextureStateShard(
                    () -> {
                        RenderSystem.enableBlend();
                        RenderSystem.defaultBlendFunc();
                        RenderSystem.setShaderTexture(0, id);
                    },
                    RenderSystem::disableBlend
            );

            CompositeState compositeState = CompositeState.builder()
                    .setShaderState(POSITION_COLOR_TEX_SHADER)
                    .setTextureState(textureState)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setDepthTestState(LEQUAL_DEPTH_TEST)
                    .setCullState(NO_CULL)
                    .setLightmapState(NO_LIGHTMAP)
                    .setOverlayState(NO_OVERLAY)
                    .createCompositeState(false);

            return create(
                    "visualcraft_video_" + id,
                    DefaultVertexFormat.POSITION_COLOR_TEX,
                    VertexFormat.Mode.QUADS,
                    256,
                    false,
                    true,
                    compositeState
            );
        });
    }

    public static void invalidateVideoTexture(int textureId) {
        VIDEO_RENDER_TYPES.remove(textureId);
    }
}
