package com.example.visualcraft.network;

import com.example.visualcraft.block.DisplayBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class SetVideoUrlPacket {
    public static final byte ACTION_STOP = 0;
    public static final byte ACTION_PLAY = 1;
    public static final byte ACTION_PAUSE = 2;

    private final BlockPos targetPos;
    private final String url;
    private final byte action;

    public SetVideoUrlPacket(BlockPos targetPos, String url, byte action) {
        this.targetPos = targetPos;
        this.url = url != null ? url : "";
        this.action = action;
    }

    public SetVideoUrlPacket(FriendlyByteBuf buf) {
        this.targetPos = buf.readBlockPos();
        this.url = buf.readUtf(32767);
        this.action = buf.readByte();
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(this.targetPos);
        buf.writeUtf(this.url, 32767);
        buf.writeByte(this.action);
    }

    public void handle(Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player == null) {
                return;
            }

            Level level = player.level();
            if (!level.isLoaded(targetPos) || !(level.getBlockEntity(targetPos) instanceof DisplayBlockEntity targetBe)) {
                return;
            }

            DisplayBlockEntity master = targetBe;
            BlockPos masterPos = targetBe.getMasterPos();
            if (masterPos != null && !masterPos.equals(targetPos)
                    && level.isLoaded(masterPos)
                    && level.getBlockEntity(masterPos) instanceof DisplayBlockEntity masterBe) {
                master = masterBe;
            }

            switch (action) {
                case ACTION_PLAY -> master.setPlaybackState(this.url, true, false);
                case ACTION_PAUSE -> master.setPlaybackState(master.getUrl(), true, true);
                default -> master.setPlaybackState("", false, false);
            }
        });
        context.setPacketHandled(true);
    }
}
