package com.example.visualcraft.client.render;

import com.example.visualcraft.block.DisplayBlock;
import com.example.visualcraft.block.DisplayBlockEntity;
import com.example.visualcraft.client.video.VideoManager;
import com.example.visualcraft.client.video.VideoManager.ScreenPlayerEntry;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

public class DisplayBlockEntityRenderer implements BlockEntityRenderer<DisplayBlockEntity> {
    private static final float SCREEN_Z = 0.468F;
    private static final float FADE_START_RATIO = 0.70F;
    private static final float BACKDROP_ZOOM = 0.85F;
    private static final Component LOADING_TEXT = Component.literal("Loading...");

    private final Font font;

    public DisplayBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
        this.font = context.getFont();
    }

    @Override
    public boolean shouldRenderOffScreen(DisplayBlockEntity blockEntity) {
        return true;
    }

    @Override
    public int getViewDistance() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options != null) {
            return Math.max(16, mc.options.renderDistance().get() * 16);
        }
        return 128;
    }

    @Override
    public void render(DisplayBlockEntity blockEntity, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int combinedLight, int combinedOverlay) {
        BlockPos masterPos = blockEntity.getMasterPos();
        if (masterPos == null) {
            return;
        }

        DisplayBlockEntity masterBe = resolveMaster(blockEntity, masterPos);
        String url = masterBe.getUrl();
        boolean playing = masterBe.isPlaying();
        boolean paused = masterBe.isPaused();

        if (url == null || url.isEmpty() || !playing) {
            VideoManager.getInstance().stopPlayer(masterPos);
            return;
        }

        int alpha = computeDistanceAlpha(blockEntity.getBlockPos());
        if (alpha <= 0) {
            return;
        }

        ScreenPlayerEntry entry = VideoManager.getInstance().syncAndGet(masterPos, url, true, paused);

        int screenW = Math.max(1, blockEntity.getScreenWidth());
        int screenH = Math.max(1, blockEntity.getScreenHeight());
        Direction facing = blockEntity.getBlockState().getValue(DisplayBlock.FACING);

        poseStack.pushPose();
        poseStack.translate(0.5, 0.5, 0.5);
        poseStack.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        poseStack.translate(-0.5, -0.5, -0.5);

        if (entry == null || !entry.isReadyToRender()) {
            renderLoadingScreen(blockEntity, screenW, screenH, alpha, poseStack, bufferSource, combinedLight);
        } else {
            renderVideoTile(blockEntity, entry, screenW, screenH, alpha, poseStack, bufferSource);
        }

        poseStack.popPose();
    }

    private static DisplayBlockEntity resolveMaster(DisplayBlockEntity blockEntity, BlockPos masterPos) {
        if (blockEntity.isMaster() || blockEntity.getLevel() == null) {
            return blockEntity;
        }
        if (blockEntity.getLevel().getBlockEntity(masterPos) instanceof DisplayBlockEntity master) {
            return master;
        }
        return blockEntity;
    }

    private int computeDistanceAlpha(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        double dist = Math.sqrt(mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(
                pos.getX() + 0.5,
                pos.getY() + 0.5,
                pos.getZ() + 0.5
        ));
        float fadeEnd = getViewDistance();
        float fadeStart = fadeEnd * FADE_START_RATIO;

        if (dist >= fadeEnd) {
            return 0;
        }
        if (dist <= fadeStart) {
            return 255;
        }
        float factor = 1.0F - (float) ((dist - fadeStart) / (fadeEnd - fadeStart));
        return Mth.clamp(Math.round(factor * 255.0F), 0, 255);
    }

    private void renderLoadingScreen(DisplayBlockEntity blockEntity, int screenW, int screenH, int alpha,
                                     PoseStack poseStack, MultiBufferSource bufferSource, int combinedLight) {
        VertexConsumer consumer = bufferSource.getBuffer(ModRenderTypes.getSolidScreenColor());
        Matrix4f matrix = poseStack.last().pose();

        consumer.vertex(matrix, 0.0F, 1.0F, SCREEN_Z).color(12, 20, 48, alpha).endVertex();
        consumer.vertex(matrix, 0.0F, 0.0F, SCREEN_Z).color(12, 20, 48, alpha).endVertex();
        consumer.vertex(matrix, 1.0F, 0.0F, SCREEN_Z).color(12, 20, 48, alpha).endVertex();
        consumer.vertex(matrix, 1.0F, 1.0F, SCREEN_Z).color(12, 20, 48, alpha).endVertex();

        // Font treats alpha < 4 as fully opaque, so skip drawing right at fade-out edge.
        if (!blockEntity.isMaster() || alpha < 4) {
            return;
        }

        poseStack.pushPose();
        float centerX = screenW * 0.5F;
        float centerY = 1.0F - (screenH * 0.5F);
        poseStack.translate(centerX, centerY, SCREEN_Z + 0.002F);

        float textWidth = Math.max(1.0F, font.width(LOADING_TEXT));
        float textHeight = Math.max(1.0F, font.lineHeight);

        // Subtract outer bezel thickness so the label stays inside the visible screen area on any grid ratio.
        float innerWidth = Math.max(0.5F, screenW - 0.125F);
        float innerHeight = Math.max(0.5F, screenH - 0.25F);
        float textScale = Math.min((innerWidth * 0.72F) / textWidth, (innerHeight * 0.42F) / textHeight);

        poseStack.scale(textScale, -textScale, textScale);

        int textColor = (alpha << 24) | 0x00E0E0FF;
        font.drawInBatch(
                LOADING_TEXT,
                -textWidth * 0.5F,
                -textHeight * 0.5F,
                textColor,
                true,
                poseStack.last().pose(),
                bufferSource,
                Font.DisplayMode.NORMAL,
                0,
                combinedLight
        );

        poseStack.popPose();
    }

    private void renderVideoTile(DisplayBlockEntity blockEntity, ScreenPlayerEntry entry,
                                 int screenW, int screenH, int alpha,
                                 PoseStack poseStack, MultiBufferSource bufferSource) {
        int videoTex = (int) entry.player.texture();
        int blurTex = entry.blurTarget.getBlurredTextureId();
        float videoAspect = (float) entry.player.width() / (float) entry.player.height();
        float screenAspect = (float) screenW / (float) screenH;

        // Centered video bounds in normalized full-screen space [0..1] x [0..1]
        float mainNormX0 = 0.0F;
        float mainNormX1 = 1.0F;
        float mainNormY0 = 0.0F;
        float mainNormY1 = 1.0F;

        // Cover-cropped UVs for the Gaussian-blurred backdrop
        float coverU0 = 0.0F;
        float coverU1 = 1.0F;
        float coverV0 = 0.0F;
        float coverV1 = 1.0F;

        if (videoAspect > screenAspect) {
            float fitH = screenAspect / videoAspect;
            float bar = (1.0F - fitH) * 0.5F;
            mainNormY0 = bar;
            mainNormY1 = 1.0F - bar;

            float coverW = Math.max(0.45F, fitH);
            coverU0 = 0.5F - coverW * 0.5F;
            coverU1 = 0.5F + coverW * 0.5F;
        } else if (videoAspect < screenAspect) {
            float fitW = videoAspect / screenAspect;
            float bar = (1.0F - fitW) * 0.5F;
            mainNormX0 = bar;
            mainNormX1 = 1.0F - bar;

            float coverH = Math.max(0.45F, fitW);
            coverV0 = 0.5F - coverH * 0.5F;
            coverV1 = 0.5F + coverH * 0.5F;
        }

        // Apply slight zoom towards center for lush border fill
        float zU0 = Mth.lerp((1.0F - BACKDROP_ZOOM) * 0.5F, coverU0, coverU1);
        float zU1 = Mth.lerp(1.0F - (1.0F - BACKDROP_ZOOM) * 0.5F, coverU0, coverU1);
        float zV0 = Mth.lerp((1.0F - BACKDROP_ZOOM) * 0.5F, coverV0, coverV1);
        float zV1 = Mth.lerp(1.0F - (1.0F - BACKDROP_ZOOM) * 0.5F, coverV0, coverV1);

        int gridX = blockEntity.getGridX();
        int gridY = blockEntity.getGridY();
        float tileNormX0 = (float) gridX / screenW;
        float tileNormX1 = (float) (gridX + 1) / screenW;
        float tileNormY0 = (float) gridY / screenH;
        float tileNormY1 = (float) (gridY + 1) / screenH;

        float bgU0 = Mth.lerp(tileNormX0, zU0, zU1);
        float bgU1 = Mth.lerp(tileNormX1, zU0, zU1);
        float bgV0 = Mth.lerp(tileNormY0, zV0, zV1);
        float bgV1 = Mth.lerp(tileNormY1, zV0, zV1);

        Matrix4f matrix = poseStack.last().pose();

        float interX0 = Math.max(tileNormX0, mainNormX0);
        float interX1 = Math.min(tileNormX1, mainNormX1);
        float interY0 = Math.max(tileNormY0, mainNormY0);
        float interY1 = Math.min(tileNormY1, mainNormY1);

        if (interX0 >= interX1 || interY0 >= interY1) {
            VertexConsumer blurConsumer = bufferSource.getBuffer(ModRenderTypes.getVideoRenderType(blurTex));
            emitBlurredStrip(blurConsumer, matrix, 0.0F, 1.0F, 0.0F, 1.0F,
                    bgU0, bgU1, bgV0, bgV1, alpha);
            return;
        }

        // Convert intersection into block-local [0..1] coordinates (Y=1 is top, Y=0 is bottom)
        float bx0 = (interX0 - tileNormX0) * screenW;
        float bx1 = (interX1 - tileNormX0) * screenW;
        float byTop = 1.0F - (interY0 - tileNormY0) * screenH;
        float byBottom = 1.0F - (interY1 - tileNormY0) * screenH;

        float mainW = mainNormX1 - mainNormX0;
        float mainH = mainNormY1 - mainNormY0;
        float fgU0 = (interX0 - mainNormX0) / mainW;
        float fgU1 = (interX1 - mainNormX0) / mainW;
        float fgV0 = (interY0 - mainNormY0) / mainH;
        float fgV1 = (interY1 - mainNormY0) / mainH;

        // Emit only the uncovered border strips around the main video (zero overlap / z-fighting).
        if (byTop < 1.0F || byBottom > 0.0F || bx0 > 0.0F || bx1 < 1.0F) {
            VertexConsumer blurConsumer = bufferSource.getBuffer(ModRenderTypes.getVideoRenderType(blurTex));
            if (byTop < 1.0F) {
                emitBlurredStrip(blurConsumer, matrix, 0.0F, 1.0F, byTop, 1.0F,
                        bgU0, bgU1, bgV0, bgV1, alpha);
            }
            if (byBottom > 0.0F) {
                emitBlurredStrip(blurConsumer, matrix, 0.0F, 1.0F, 0.0F, byBottom,
                        bgU0, bgU1, bgV0, bgV1, alpha);
            }
            if (bx0 > 0.0F) {
                emitBlurredStrip(blurConsumer, matrix, 0.0F, bx0, byBottom, byTop,
                        bgU0, bgU1, bgV0, bgV1, alpha);
            }
            if (bx1 < 1.0F) {
                emitBlurredStrip(blurConsumer, matrix, bx1, 1.0F, byBottom, byTop,
                        bgU0, bgU1, bgV0, bgV1, alpha);
            }
        }

        VertexConsumer videoConsumer = bufferSource.getBuffer(ModRenderTypes.getVideoRenderType(videoTex));
        emitTexturedQuad(videoConsumer, matrix, bx0, bx1, byBottom, byTop,
                fgU0, fgU1, fgV0, fgV1, 255, 255, 255, alpha);
    }

    private static void emitBlurredStrip(VertexConsumer consumer, Matrix4f matrix,
                                         float x0, float x1, float yBottom, float yTop,
                                         float bgU0, float bgU1, float bgV0, float bgV1, int alpha) {
        float u0 = Mth.lerp(x0, bgU0, bgU1);
        float u1 = Mth.lerp(x1, bgU0, bgU1);
        float vTop = Mth.lerp(1.0F - yTop, bgV0, bgV1);
        float vBottom = Mth.lerp(1.0F - yBottom, bgV0, bgV1);
        emitTexturedQuad(consumer, matrix, x0, x1, yBottom, yTop, u0, u1, vTop, vBottom, 115, 115, 125, alpha);
    }

    private static void emitTexturedQuad(VertexConsumer consumer, Matrix4f matrix,
                                         float x0, float x1, float yBottom, float yTop,
                                         float u0, float u1, float vTop, float vBottom,
                                         int r, int g, int b, int a) {
        consumer.vertex(matrix, x0, yTop, SCREEN_Z).color(r, g, b, a).uv(u0, vTop).endVertex();
        consumer.vertex(matrix, x0, yBottom, SCREEN_Z).color(r, g, b, a).uv(u0, vBottom).endVertex();
        consumer.vertex(matrix, x1, yBottom, SCREEN_Z).color(r, g, b, a).uv(u1, vBottom).endVertex();
        consumer.vertex(matrix, x1, yTop, SCREEN_Z).color(r, g, b, a).uv(u1, vTop).endVertex();
    }
}
