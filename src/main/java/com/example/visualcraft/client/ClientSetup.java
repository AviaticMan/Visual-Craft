package com.example.visualcraft.client;

import com.example.visualcraft.VisualCraft;
import com.example.visualcraft.client.render.DisplayBlockEntityRenderer;
import com.example.visualcraft.client.video.VideoManager;
import com.example.visualcraft.registry.ModBlockEntities;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.screens.SoundOptionsScreen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

public final class ClientSetup {
    private static final Logger LOGGER = LogManager.getLogger();

    private ClientSetup() {
    }

    @Mod.EventBusSubscriber(modid = VisualCraft.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static class ModBusEvents {
        @SubscribeEvent
        public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerBlockEntityRenderer(ModBlockEntities.DISPLAY.get(), DisplayBlockEntityRenderer::new);
        }
    }

    @Mod.EventBusSubscriber(modid = VisualCraft.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static class ForgeBusEvents {
        @SubscribeEvent
        public static void onScreenInit(ScreenEvent.Init.Post event) {
            if (event.getScreen() instanceof SoundOptionsScreen screen) {
                addVolumeOptionToVanillaList(screen);
            }
        }

        private static void addVolumeOptionToVanillaList(SoundOptionsScreen screen) {
            try {
                OptionsList list = null;
                for (Field field : SoundOptionsScreen.class.getDeclaredFields()) {
                    if (OptionsList.class.isAssignableFrom(field.getType())) {
                        field.setAccessible(true);
                        list = (OptionsList) field.get(screen);
                        break;
                    }
                }
                if (list == null) {
                    LOGGER.warn("[VisualCraft] Could not locate the vanilla sound options list; volume option was not added");
                    return;
                }

                OptionInstance<Double> volumeOption = new OptionInstance<>(
                        "options.visualcraft.video_volume",
                        OptionInstance.noTooltip(),
                        (caption, value) -> Component.translatable(
                                "options.generic_value",
                                caption,
                                Component.literal(Math.round(value * 100.0D) + "%")
                        ),
                        OptionInstance.UnitDouble.INSTANCE,
                        (double) VideoAudioConfig.getVolume(),
                        value -> VideoAudioConfig.setVolume(value.floatValue())
                );

                // Add it as a genuine OptionsList entry. This gives it vanilla's row
                // layout, narration, hit testing and scrolling instead of a floating
                // widget attached to the screen itself.
                list.addSmall(volumeOption, null);

                // SoundOptionsScreen adds its sound-category options first, followed
                // by the auxiliary buttons. Put Visual Craft immediately after the
                // category rows (Ambient and Voice/Speech are the final vanilla row).
                int categoryCount = -1;
                try {
                    Method getter = SoundOptionsScreen.class.getDeclaredMethod("getAllSoundOptionsExceptMaster");
                    getter.setAccessible(true);
                    Object result = getter.invoke(screen);
                    if (result instanceof OptionInstance<?>[] options) {
                        categoryCount = options.length;
                    }
                } catch (ReflectiveOperationException ignored) {
                    // If mappings change, keep the option in the list rather than
                    // putting it back as a floating screen widget.
                }

                if (categoryCount >= 0) {
                    @SuppressWarnings({"rawtypes", "unchecked"})
                    List<Object> entries = (List) list.children();
                    if (!entries.isEmpty()) {
                        Object newEntry = entries.remove(entries.size() - 1);
                        int categoryRows = (categoryCount + 1) / 2;
                        int insertionIndex = Math.min(categoryRows, entries.size());
                        entries.add(insertionIndex, newEntry);
                    }
                }
            } catch (ReflectiveOperationException | RuntimeException error) {
                LOGGER.error("[VisualCraft] Failed to insert the video-volume option into the vanilla sound list", error);
            }
        }

        @SubscribeEvent
        public static void onScreenClosing(ScreenEvent.Closing event) {
            if (event.getScreen() instanceof SoundOptionsScreen) {
                VideoAudioConfig.save();
            }
        }

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase == TickEvent.Phase.END) {
                VideoManager.getInstance().onClientTick();
            }
        }

        @SubscribeEvent
        public static void onScreenOpening(ScreenEvent.Opening event) {
            if (event.getNewScreen() instanceof net.minecraft.client.gui.screens.PauseScreen
                    && Minecraft.getInstance().hasSingleplayerServer()) {
                VideoManager.getInstance().setGameMenuPaused(true);
            }
        }

        @SubscribeEvent
        public static void onRenderTick(TickEvent.RenderTickEvent event) {
            if (event.phase == TickEvent.Phase.START) {
                VideoManager.getInstance().updateBlurTargets();
            }
        }

        @SubscribeEvent
        public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
            VideoManager.getInstance().releaseAll();
        }
    }
}
