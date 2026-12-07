package com.example.visualcraft.client.render;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryStack;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;

/**
 * Downsamples and blurs a video texture on the GPU using a multi-pass separable
 * 2D Gaussian shader into small ping-pong FBOs.
 */
public final class VideoBlurPipeline {
    private static final Logger LOGGER = LogManager.getLogger(VideoBlurPipeline.class);

    public static final int BLUR_WIDTH = 128;
    public static final int BLUR_HEIGHT = 128;

    private static final String VERTEX_SHADER = """
            #version 150
            out vec2 vTexCoord;
            void main() {
                vec2 pos = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
                vTexCoord = pos;
                gl_Position = vec4(pos * 2.0 - 1.0, 0.0, 1.0);
            }
            """;

    private static final String FRAGMENT_SHADER = """
            #version 150
            uniform sampler2D uTexture;
            uniform vec2 uTexelOffset;
            in vec2 vTexCoord;
            out vec4 fragColor;

            void main() {
                vec4 sum = texture(uTexture, clamp(vTexCoord, 0.002, 0.998)) * 0.204164;
                sum += texture(uTexture, clamp(vTexCoord + uTexelOffset * 1.0, 0.002, 0.998)) * 0.180174;
                sum += texture(uTexture, clamp(vTexCoord - uTexelOffset * 1.0, 0.002, 0.998)) * 0.180174;
                sum += texture(uTexture, clamp(vTexCoord + uTexelOffset * 2.0, 0.002, 0.998)) * 0.123832;
                sum += texture(uTexture, clamp(vTexCoord - uTexelOffset * 2.0, 0.002, 0.998)) * 0.123832;
                sum += texture(uTexture, clamp(vTexCoord + uTexelOffset * 3.0, 0.002, 0.998)) * 0.066282;
                sum += texture(uTexture, clamp(vTexCoord - uTexelOffset * 3.0, 0.002, 0.998)) * 0.066282;
                sum += texture(uTexture, clamp(vTexCoord + uTexelOffset * 4.0, 0.002, 0.998)) * 0.027630;
                sum += texture(uTexture, clamp(vTexCoord - uTexelOffset * 4.0, 0.002, 0.998)) * 0.027630;
                fragColor = vec4(sum.rgb, 1.0);
            }
            """;

    private static int programId = 0;
    private static int emptyVaoId = 0;
    private static int uTextureLoc = -1;
    private static int uTexelOffsetLoc = -1;
    private static boolean shaderInitFailed = false;

    private VideoBlurPipeline() {
    }

    public static final class BlurTarget {
        private int fboA;
        private int texA;
        private int fboB;
        private int texB;
        private boolean initialized;
        private boolean failed;

        public int getBlurredTextureId() {
            return initialized && !failed ? texB : 0;
        }

        private boolean ensureInitialized() {
            if (initialized) {
                return !failed;
            }
            initialized = true;

            texA = createColorTexture(BLUR_WIDTH, BLUR_HEIGHT);
            fboA = createFramebuffer(texA);
            texB = createColorTexture(BLUR_WIDTH, BLUR_HEIGHT);
            fboB = createFramebuffer(texB);

            if (texA <= 0 || fboA <= 0 || texB <= 0 || fboB <= 0) {
                failed = true;
                dispose();
                return false;
            }
            return true;
        }

        public void dispose() {
            if (texB > 0) {
                ModRenderTypes.invalidateVideoTexture(texB);
                GL11.glDeleteTextures(texB);
                texB = 0;
            }
            if (texA > 0) {
                GL11.glDeleteTextures(texA);
                texA = 0;
            }
            if (fboB > 0) {
                GL30.glDeleteFramebuffers(fboB);
                fboB = 0;
            }
            if (fboA > 0) {
                GL30.glDeleteFramebuffers(fboA);
                fboA = 0;
            }
            initialized = false;
        }
    }

    /**
     * Runs 2 separable H+V Gaussian blur iterations (4 passes) from {@code sourceTexId}
     * into {@code target}. Must be called on the render thread outside world batching.
     */
    public static int blur(int sourceTexId, BlurTarget target) {
        if (sourceTexId <= 0 || target == null || shaderInitFailed) {
            return 0;
        }
        if (!ensureShaderInitialized() || !target.ensureInitialized()) {
            return 0;
        }

        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer viewport = stack.mallocInt(4);
            ByteBuffer colorMask = stack.malloc(4);

            int prevDrawFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
            int prevReadFbo = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
            int prevProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
            int prevVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
            int prevActiveTex = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            int prevTex2D = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);

            GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
            GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK, colorMask);
            boolean prevBlend = GL11.glIsEnabled(GL11.GL_BLEND);
            boolean prevDepth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
            boolean prevCull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
            boolean prevScissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);

            GL11.glBindTexture(GL11.GL_TEXTURE_2D, sourceTexId);
            int prevSrcMinFilter = GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER);
            int prevSrcMagFilter = GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER);

            try {
                GL11.glDisable(GL11.GL_BLEND);
                GL11.glDisable(GL11.GL_DEPTH_TEST);
                GL11.glDisable(GL11.GL_CULL_FACE);
                GL11.glDisable(GL11.GL_SCISSOR_TEST);
                GL11.glColorMask(true, true, true, true);
                GL11.glViewport(0, 0, BLUR_WIDTH, BLUR_HEIGHT);

                GL20.glUseProgram(programId);
                GL20.glUniform1i(uTextureLoc, 0);
                GL30.glBindVertexArray(emptyVaoId);

                // Smooth bilinear downsampling on the first pass
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, sourceTexId);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);

                // Iteration 1: tighter Gaussian pass
                runPass(sourceTexId, target.fboA, 1.5F / BLUR_WIDTH, 0.0F);

                // Restore WaterMedia's source texture filtering immediately
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, sourceTexId);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, prevSrcMinFilter);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, prevSrcMagFilter);

                runPass(target.texA, target.fboB, 0.0F, 1.5F / BLUR_HEIGHT);

                // Iteration 2: wide Gaussian pass for soft ambient glow
                runPass(target.texB, target.fboA, 2.75F / BLUR_WIDTH, 0.0F);
                runPass(target.texA, target.fboB, 0.0F, 2.75F / BLUR_HEIGHT);
            } finally {
                GL11.glColorMask(colorMask.get(0) != 0, colorMask.get(1) != 0,
                        colorMask.get(2) != 0, colorMask.get(3) != 0);
                setEnabled(GL11.GL_SCISSOR_TEST, prevScissor);
                setEnabled(GL11.GL_CULL_FACE, prevCull);
                setEnabled(GL11.GL_DEPTH_TEST, prevDepth);
                setEnabled(GL11.GL_BLEND, prevBlend);

                GL30.glBindVertexArray(prevVao);
                GL20.glUseProgram(prevProgram);
                GL13.glActiveTexture(GL13.GL_TEXTURE0);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex2D);
                GL13.glActiveTexture(prevActiveTex);
                GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevReadFbo);
                GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDrawFbo);
                GL11.glViewport(viewport.get(0), viewport.get(1), viewport.get(2), viewport.get(3));
            }

            return target.texB;
        }
    }

    private static void runPass(int inputTex, int outputFbo, float offsetX, float offsetY) {
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, outputFbo);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, inputTex);
        GL20.glUniform2f(uTexelOffsetLoc, offsetX, offsetY);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
    }

    private static void setEnabled(int cap, boolean enabled) {
        if (enabled) {
            GL11.glEnable(cap);
        } else {
            GL11.glDisable(cap);
        }
    }

    private static boolean ensureShaderInitialized() {
        if (programId > 0) {
            return true;
        }
        if (shaderInitFailed) {
            return false;
        }

        int vert = compileShader(GL20.GL_VERTEX_SHADER, VERTEX_SHADER);
        int frag = compileShader(GL20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER);
        if (vert <= 0 || frag <= 0) {
            if (vert > 0) GL20.glDeleteShader(vert);
            if (frag > 0) GL20.glDeleteShader(frag);
            shaderInitFailed = true;
            return false;
        }

        int prog = GL20.glCreateProgram();
        GL20.glAttachShader(prog, vert);
        GL20.glAttachShader(prog, frag);
        GL20.glLinkProgram(prog);

        GL20.glDeleteShader(vert);
        GL20.glDeleteShader(frag);

        if (GL20.glGetProgrami(prog, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
            LOGGER.error("[VisualCraft] Failed to link blur shader: {}", GL20.glGetProgramInfoLog(prog));
            GL20.glDeleteProgram(prog);
            shaderInitFailed = true;
            return false;
        }

        programId = prog;
        uTextureLoc = GL20.glGetUniformLocation(programId, "uTexture");
        uTexelOffsetLoc = GL20.glGetUniformLocation(programId, "uTexelOffset");
        emptyVaoId = GL30.glGenVertexArrays();
        return true;
    }

    private static int compileShader(int type, String source) {
        int shader = GL20.glCreateShader(type);
        GL20.glShaderSource(shader, source);
        GL20.glCompileShader(shader);
        if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            LOGGER.error("[VisualCraft] Failed to compile blur shader: {}", GL20.glGetShaderInfoLog(shader));
            GL20.glDeleteShader(shader);
            return 0;
        }
        return shader;
    }

    private static int createColorTexture(int width, int height) {
        int tex = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, tex);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, width, height, 0,
                GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
        return tex;
    }

    private static int createFramebuffer(int colorTex) {
        int fbo = GL30.glGenFramebuffers();
        int prevFbo = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
                GL11.GL_TEXTURE_2D, colorTex, 0);
        int status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, prevFbo);
        if (status != GL30.GL_FRAMEBUFFER_COMPLETE) {
            LOGGER.error("[VisualCraft] Incomplete blur framebuffer (status {})", status);
            GL30.glDeleteFramebuffers(fbo);
            return 0;
        }
        return fbo;
    }
}
