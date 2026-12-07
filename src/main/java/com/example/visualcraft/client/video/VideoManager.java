package com.example.visualcraft.client.video;

import com.example.visualcraft.block.DisplayBlockEntity;
import com.example.visualcraft.client.render.ModRenderTypes;
import com.example.visualcraft.client.VideoAudioConfig;
import com.example.visualcraft.client.render.VideoBlurPipeline;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.watermedia.WaterMedia;
import org.watermedia.api.player.MRL;
import org.watermedia.api.player.MediaPlayer;
import org.watermedia.api.player.PlayerAPI;
import org.watermedia.api.player.SFXEngine;

import java.net.URI;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Client-side playback manager backed by the WATERMeDIA 3.x MRL/MediaPlayer API.
 *
 * WATERMeDIA resolves YouTube and direct media URLs itself; no external yt-dlp
 * process or VLC-specific player classes are needed here.
 */
public final class VideoManager {
    private static final Logger LOGGER = LogManager.getLogger(VideoManager.class);
    private static final VideoManager INSTANCE = new VideoManager();

    private static final float AUDIO_FULL_RADIUS = 12.0F;
    private static final float AUDIO_MAX_RADIUS = 48.0F;

    /*
     * MediaPlayer.start() can perform expensive FFmpeg/native pipeline setup.
     * Keep that work away from Minecraft's render/client thread. WATERMeDIA's
     * OpenGL engine is still given the real render thread and Minecraft executor,
     * so its GL work is marshalled back to the correct thread.
     */
    private static final ExecutorService PLAYER_START_EXECUTOR = Executors.newFixedThreadPool(
            2,
            new ThreadFactory() {
                private int threadId;

                @Override
                public synchronized Thread newThread(Runnable task) {
                    Thread thread = new Thread(task, "VisualCraft-MediaStartup-" + (++threadId));
                    thread.setDaemon(true);
                    return thread;
                }
            }
    );

    private final Map<BlockPos, ScreenPlayerEntry> players = new ConcurrentHashMap<>();
    private volatile boolean gameMenuPaused;

    private VideoManager() {
    }

    public static VideoManager getInstance() {
        return INSTANCE;
    }

    public static final class ScreenPlayerEntry {
        public final BlockPos masterPos;
        public final MRL mrl;
        public final VideoBlurPipeline.BlurTarget blurTarget = new VideoBlurPipeline.BlurTarget();

        public volatile MediaPlayer player;
        public final String currentUrl;
        public boolean playing;
        public boolean paused;
        public boolean requestedPaused;
        public volatile boolean hasFirstFrame;
        private final AtomicBoolean startupScheduled = new AtomicBoolean(false);
        private final AtomicBoolean disposed = new AtomicBoolean(false);
        public volatile boolean startupFailed;
        private volatile int lastAppliedVolume = -1;
        private final long requestedAtNanos = System.nanoTime();
        private volatile boolean resolutionTimeLogged;
        private volatile boolean firstFrameTimeLogged;

        ScreenPlayerEntry(BlockPos masterPos, String url, MRL mrl) {
            this.masterPos = masterPos;
            this.currentUrl = url;
            this.mrl = mrl;
        }

        public boolean isBuffering() {
            if (player == null) {
                return !startupFailed && (mrl.status() == MRL.Status.FETCHING
                        || (mrl.status() == MRL.Status.LOADED && !startupScheduled.get()));
            }
            MediaPlayer.Status status = player.status();
            return status == MediaPlayer.Status.WAITING
                    || status == MediaPlayer.Status.LOADING
                    || status == MediaPlayer.Status.BUFFERING;
        }

        public boolean isReadyToRender() {
            MediaPlayer activePlayer = player;
            if (activePlayer == null || !hasFirstFrame) {
                return false;
            }
            MediaPlayer.Status status = activePlayer.status();
            return (status == MediaPlayer.Status.PLAYING || status == MediaPlayer.Status.PAUSED)
                    && activePlayer.texture() > 0
                    && activePlayer.width() > 1
                    && activePlayer.height() > 1
                    && blurTarget.getBlurredTextureId() > 0;
        }
    }

    /**
     * Synchronizes playback state for a screen and returns its active entry,
     * or {@code null} if the screen is stopped or WATERMeDIA is unavailable.
     */
    public ScreenPlayerEntry syncAndGet(BlockPos masterPos, String rawUrl, boolean playing, boolean paused) {
        if (!WaterMedia.loaded()) {
            return null;
        }

        if (rawUrl == null || rawUrl.isBlank() || !playing) {
            stopPlayer(masterPos);
            return null;
        }

        String trimmedUrl = rawUrl.trim();
        BlockPos immutablePos = masterPos.immutable();
        ScreenPlayerEntry entry = players.get(immutablePos);

        if (entry != null && !entry.currentUrl.equals(trimmedUrl)) {
            stopPlayer(immutablePos);
            entry = null;
        }

        if (entry == null) {
            try {
                MRL mrl = PlayerAPI.mrl(URI.create(trimmedUrl));
                entry = new ScreenPlayerEntry(immutablePos, trimmedUrl, mrl);
                players.put(immutablePos, entry);
            } catch (Exception e) {
                LOGGER.error("[VisualCraft] Could not create media locator for URL '{}': {}",
                        trimmedUrl, e.getMessage());
                return null;
            }
        }

        entry.requestedPaused = paused;

        if (entry.mrl.status() == MRL.Status.LOADED && !entry.resolutionTimeLogged) {
            entry.resolutionTimeLogged = true;
            LOGGER.info("[VisualCraft] YouTube/source resolution completed in {} ms for '{}'",
                    (System.nanoTime() - entry.requestedAtNanos) / 1_000_000L, trimmedUrl);
        }

        if (entry.mrl.status() == MRL.Status.ERROR || entry.mrl.status() == MRL.Status.BLOCKED) {
            if (!entry.startupFailed) {
                entry.startupFailed = true;
                LOGGER.error("[VisualCraft] WATERMeDIA could not resolve '{}': {}",
                        trimmedUrl, entry.mrl.exception());
            }
            return entry;
        }

        if (entry.player == null && entry.mrl.status() == MRL.Status.LOADED) {
            schedulePlayerStart(entry);
        }

        MediaPlayer activePlayer = entry.player;
        if (activePlayer == null) {
            return entry;
        }

        entry.requestedPaused = paused;
        boolean effectivePaused = paused || gameMenuPaused;
        if (entry.paused != effectivePaused) {
            applyPauseState(entry, effectivePaused);
        }

        MediaPlayer.Status status = activePlayer.status();
        entry.playing = status == MediaPlayer.Status.PLAYING
                || status == MediaPlayer.Status.PAUSED
                || status == MediaPlayer.Status.BUFFERING
                || status == MediaPlayer.Status.LOADING;

        if (!entry.hasFirstFrame
                && activePlayer.texture() > 0
                && activePlayer.width() > 1
                && activePlayer.height() > 1) {
            entry.hasFirstFrame = true;
            if (!entry.firstFrameTimeLogged) {
                entry.firstFrameTimeLogged = true;
                LOGGER.info("[VisualCraft] First video frame ready after {} ms for '{}'",
                        (System.nanoTime() - entry.requestedAtNanos) / 1_000_000L, entry.currentUrl);
            }
        }

        return entry;
    }

    private void schedulePlayerStart(ScreenPlayerEntry entry) {
        if (entry.player != null || entry.disposed.get()
                || !entry.startupScheduled.compareAndSet(false, true)) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        Thread renderThread = Thread.currentThread();

        try {
            PLAYER_START_EXECUTOR.execute(() -> {
                MediaPlayer created = null;
                try {
                    if (entry.disposed.get() || players.get(entry.masterPos) != entry) {
                        return;
                    }

                    // Source index 0 is WATERMeDIA's default/first resolved source.
                    // The platform resolver chooses the available source variants;
                    // Visual Craft does not force a fixed resolution.
                    created = PlayerAPI.player(
                            entry.mrl,
                            0,
                            () -> PlayerAPI.glEngine(renderThread, mc::execute),
                            VideoManager::createIsolatedAudioEngine
                    );

                    if (created == null) {
                        entry.startupFailed = true;
                        LOGGER.error("[VisualCraft] WATERMeDIA could not create a player for '{}'",
                                entry.currentUrl);
                        return;
                    }

                    if (!created.start()) {
                        entry.startupFailed = true;
                        LOGGER.error("[VisualCraft] WATERMeDIA refused to start '{}': {}",
                                entry.currentUrl, created.exception());
                        created.release();
                        created = null;
                        return;
                    }

                    // A player can be stopped while its native pipeline is opening.
                    // Do not publish a player for an entry that is no longer active.
                    if (entry.disposed.get() || players.get(entry.masterPos) != entry) {
                        created.stop();
                        created.release();
                        created = null;
                        return;
                    }

                    entry.player = created;
                    MediaPlayer startedPlayer = created;
                    created = null;

                    mc.execute(() -> {
                        if (entry.disposed.get() || entry.player != startedPlayer) {
                            return;
                        }
                        entry.paused = false;
                        if (entry.requestedPaused || gameMenuPaused) {
                            applyPauseState(entry, true);
                        }
                        updatePlayerVolume(startedPlayer, entry.masterPos);
                    });
                } catch (Exception | LinkageError e) {
                    entry.startupFailed = true;
                    LOGGER.error("[VisualCraft] Failed to create WATERMeDIA player for '{}'",
                            entry.currentUrl, e);
                    if (created != null) {
                        try {
                            created.release();
                        } catch (Exception ignored) {
                        }
                    }
                }
            });
        } catch (RuntimeException rejected) {
            entry.startupFailed = true;
            LOGGER.error("[VisualCraft] Could not schedule media startup for '{}'",
                    entry.currentUrl, rejected);
        }
    }

    /**
     * Prefer WATERMeDIA's Java Sound backend when present. Unlike OpenAL, it does
     * not share Minecraft's OpenAL device/context, so changing a display volume
     * cannot leave Minecraft's own sound engine in a muted or stale AL state.
     * Reflection keeps compatibility with 3.0.x builds that predate JSEngine.
     */
    private static SFXEngine createIsolatedAudioEngine() {
        try {
            Object engine = PlayerAPI.class.getMethod("jsEngine").invoke(null);
            if (engine instanceof SFXEngine soundEngine) {
                LOGGER.info("[VisualCraft] Using WATERMeDIA Java Sound output to isolate display audio from Minecraft audio");
                return soundEngine;
            }
        } catch (ReflectiveOperationException | LinkageError ignored) {
            LOGGER.warn("[VisualCraft] Java Sound output is not available in this WATERMeDIA build; falling back to OpenAL. If Minecraft audio still breaks when changing volume, this WaterMedia build needs an audio-engine update.");
        }
        return PlayerAPI.alEngine();
    }

    public void stopPlayer(BlockPos masterPos) {
        ScreenPlayerEntry entry = players.remove(masterPos);
        if (entry != null) {
            releaseEntry(entry);
        }
    }

    /**
     * Holds every active screen while the singleplayer pause-menu session is open.
     * The flag remains set while navigating from Pause to Options and is cleared
     * only after the player returns to the world (screen == null).
     */
    public void setGameMenuPaused(boolean paused) {
        gameMenuPaused = paused;
        for (ScreenPlayerEntry entry : players.values()) {
            boolean shouldPause = entry.requestedPaused || paused;
            if (entry.paused != shouldPause) {
                applyPauseState(entry, shouldPause);
            }
        }
    }

    public void onClientTick() {
        Minecraft mc = Minecraft.getInstance();
        if (gameMenuPaused && mc.hasSingleplayerServer() && mc.screen == null) {
            setGameMenuPaused(false);
        }
        if (mc.level == null) {
            releaseAll();
            return;
        }

        Iterator<Map.Entry<BlockPos, ScreenPlayerEntry>> it = players.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<BlockPos, ScreenPlayerEntry> mapEntry = it.next();
            BlockPos pos = mapEntry.getKey();
            ScreenPlayerEntry entry = mapEntry.getValue();

            if (!mc.level.isLoaded(pos)
                    || !(mc.level.getBlockEntity(pos) instanceof DisplayBlockEntity be)
                    || !be.isPlaying()
                    || !pos.equals(be.getMasterPos())) {
                it.remove();
                releaseEntry(entry);
                continue;
            }

            MediaPlayer player = entry.player;
            if (player != null) {
                if (!entry.paused) {
                    updatePlayerVolume(player, entry.masterPos);
                }
            }
        }
    }

    /**
     * Updates blurred border textures for in-range active screens before world rendering starts.
     */
    public void updateBlurTargets() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || players.isEmpty()) {
            return;
        }

        int viewBlocks = mc.options != null ? Math.max(16, mc.options.renderDistance().get() * 16) : 128;
        double maxDistSq = (viewBlocks + 32.0) * (viewBlocks + 32.0);

        for (ScreenPlayerEntry entry : players.values()) {
            MediaPlayer player = entry.player;
            if (player == null || entry.isBuffering() || !entry.hasFirstFrame) {
                continue;
            }

            int srcTex = (int) player.texture();
            if (srcTex <= 0 || player.width() <= 1 || player.height() <= 1) {
                continue;
            }

            double distSq = mc.player.distanceToSqr(
                    entry.masterPos.getX() + 0.5,
                    entry.masterPos.getY() + 0.5,
                    entry.masterPos.getZ() + 0.5
            );
            if (distSq > maxDistSq) {
                continue;
            }

            if (!entry.paused || entry.blurTarget.getBlurredTextureId() <= 0) {
                VideoBlurPipeline.blur(srcTex, entry.blurTarget);
            }
        }
    }

    public void releaseAll() {
        gameMenuPaused = false;
        for (Map.Entry<BlockPos, ScreenPlayerEntry> mapEntry : players.entrySet()) {
            if (players.remove(mapEntry.getKey(), mapEntry.getValue())) {
                releaseEntry(mapEntry.getValue());
            }
        }
    }

    private void applyPauseState(ScreenPlayerEntry entry, boolean paused) {
        MediaPlayer player = entry.player;
        if (player == null) {
            return;
        }
        try {
            // WATERMeDIA owns the playback clock and audio pipeline. Do not
            // emulate pause by muting the player; pause both audio and video.
            player.pause(paused);
            entry.paused = paused;
            if (!paused) {
                updatePlayerVolume(player, entry.masterPos);
            }
        } catch (Exception e) {
            LOGGER.warn("[VisualCraft] Could not update pause state for '{}': {}",
                    entry.currentUrl, e.getMessage());
        }
    }

    private void releaseEntry(ScreenPlayerEntry entry) {
        entry.disposed.set(true);
        entry.blurTarget.dispose();
        MediaPlayer player = entry.player;
        entry.player = null;
        if (player != null) {
            try {
                int textureId = (int) player.texture();
                if (textureId > 0) {
                    ModRenderTypes.invalidateVideoTexture(textureId);
                }
                // Stop the decoding pipeline explicitly before releasing its
                // native audio/video engines and textures.
                player.stop();
                player.release();
            } catch (Exception e) {
                LOGGER.warn("[VisualCraft] Error while releasing video player: {}", e.getMessage());
            }
        }
        entry.playing = false;
        entry.paused = false;
        entry.hasFirstFrame = false;
    }

    private void updatePlayerVolume(MediaPlayer player, BlockPos sourcePos) {
        if (player == null) {
            return;
        }
        try {
            Minecraft mc = Minecraft.getInstance();
            float masterVol = mc.options.getSoundSourceVolume(SoundSource.MASTER);
            float modVol = VideoAudioConfig.getVolume();

            float distanceFactor = 1.0F;
            if (sourcePos != null && mc.player != null) {
                double dist = Math.sqrt(mc.player.distanceToSqr(
                        sourcePos.getX() + 0.5,
                        sourcePos.getY() + 0.5,
                        sourcePos.getZ() + 0.5
                ));
                if (dist >= AUDIO_MAX_RADIUS) {
                    distanceFactor = 0.0F;
                } else if (dist > AUDIO_FULL_RADIUS) {
                    distanceFactor = 1.0F - (float) ((dist - AUDIO_FULL_RADIUS)
                            / (AUDIO_MAX_RADIUS - AUDIO_FULL_RADIUS));
                }
            }

            int effectiveVolume = Math.round(masterVol * modVol * distanceFactor * 100.0F);
            ScreenPlayerEntry entry = players.get(sourcePos);
            if (entry == null || entry.player != player) {
                // The player may be in the short publication window during startup.
                player.volume(effectiveVolume);
                return;
            }
            if (entry.lastAppliedVolume != effectiveVolume) {
                player.volume(effectiveVolume);
                entry.lastAppliedVolume = effectiveVolume;
            }
        } catch (Exception ignored) {
        }
    }
}
