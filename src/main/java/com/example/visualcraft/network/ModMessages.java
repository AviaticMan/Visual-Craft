package com.example.visualcraft.network;

import com.example.visualcraft.VisualCraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

public final class ModMessages {
    private static final String PROTOCOL_VERSION = "1";
    public static final SimpleChannel INSTANCE = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(VisualCraft.MOD_ID, "main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals
    );

    private static int packetId = 0;

    private ModMessages() {
    }

    public static void register() {
        INSTANCE.messageBuilder(SetVideoUrlPacket.class, packetId++, NetworkDirection.PLAY_TO_SERVER)
                .decoder(SetVideoUrlPacket::new)
                .encoder(SetVideoUrlPacket::encode)
                .consumerMainThread(SetVideoUrlPacket::handle)
                .add();
    }

    public static <MSG> void sendToServer(MSG message) {
        INSTANCE.sendToServer(message);
    }
}
