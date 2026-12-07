package com.example.visualcraft.client.gui;

import com.example.visualcraft.client.VideoAudioConfig;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.Component;

/** Vanilla-styled slider for the independent Visual Craft video audio output. */
public final class VideoVolumeSlider extends AbstractSliderButton {
    public VideoVolumeSlider(int x, int y, int width, int height) {
        super(x, y, width, height, Component.empty(), VideoAudioConfig.getVolume());
        updateMessage();
    }

    @Override
    protected void updateMessage() {
        setMessage(Component.literal("Visual Craft: " + Math.round(value * 100.0D) + "%"));
    }

    @Override
    protected void applyValue() {
        VideoAudioConfig.setVolume((float) value);
    }

    @Override
    public void onRelease(double mouseX, double mouseY) {
        super.onRelease(mouseX, mouseY);
        VideoAudioConfig.save();
    }
}
