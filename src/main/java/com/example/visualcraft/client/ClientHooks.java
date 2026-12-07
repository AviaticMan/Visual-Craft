package com.example.visualcraft.client;

import com.example.visualcraft.block.DisplayBlockEntity;
import com.example.visualcraft.client.gui.DisplayScreen;
import com.example.visualcraft.client.video.VideoManager;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

/**
 * Isolates client-only calls invoked from shared block/entity code.
 */
public final class ClientHooks {
    private ClientHooks() {
    }

    public static void openDisplayScreen(BlockPos pos, DisplayBlockEntity be) {
        Minecraft.getInstance().setScreen(new DisplayScreen(pos, be));
    }

    public static void stopVideo(BlockPos masterPos) {
        VideoManager.getInstance().stopPlayer(masterPos);
    }
}
