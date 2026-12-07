package com.example.visualcraft.block;

import com.example.visualcraft.client.ClientHooks;
import com.example.visualcraft.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;

/**
 * Stores grid coordinates for a tile in a display wall and, on the top-left
 * master block, the active media URL and playback flags.
 */
public class DisplayBlockEntity extends BlockEntity {
    @Nullable
    private BlockPos masterPos;
    private int gridX;
    private int gridY;
    private int screenWidth;
    private int screenHeight;

    private String url = "";
    private boolean playing;
    private boolean paused;

    public DisplayBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.DISPLAY.get(), pos, state);
    }

    public boolean isMaster() {
        return masterPos != null && masterPos.equals(this.worldPosition);
    }

    @Nullable
    public BlockPos getMasterPos() {
        return masterPos;
    }

    public int getGridX() {
        return gridX;
    }

    public int getGridY() {
        return gridY;
    }

    public int getScreenWidth() {
        return screenWidth;
    }

    public int getScreenHeight() {
        return screenHeight;
    }

    public String getUrl() {
        return url;
    }

    public boolean isPlaying() {
        return playing;
    }

    public boolean isPaused() {
        return paused;
    }

    public void setScreenData(@Nullable BlockPos masterPos,
                              int gridX, int gridY,
                              int screenWidth, int screenHeight) {
        this.masterPos = masterPos;
        this.gridX = gridX;
        this.gridY = gridY;
        this.screenWidth = screenWidth;
        this.screenHeight = screenHeight;
        markAndSync();
    }

    public void setPlaybackState(String url, boolean playing, boolean paused) {
        this.url = url != null ? url : "";
        this.playing = playing;
        this.paused = paused;
        markPlaybackStateAndSync();
    }

    private void markAndSync() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    /**
     * Playback flags live in block-entity NBT. Explicitly send that NBT to
     * clients in this dimension; a block-state update alone is not enough for
     * pause/stop changes on every Forge networking path.
     */
    private void markPlaybackStateAndSync() {
        setChanged();
        if (level instanceof ServerLevel serverLevel) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
            ClientboundBlockEntityDataPacket packet = ClientboundBlockEntityDataPacket.create(this);
            if (packet != null) {
                for (ServerPlayer player : serverLevel.players()) {
                    player.connection.send(packet);
                }
            }
        }
    }

    @Override
    public void setRemoved() {
        if (level != null && level.isClientSide) {
            ClientHooks.stopVideo(masterPos != null ? masterPos : worldPosition);
        }
        super.setRemoved();
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (masterPos != null) {
            tag.putInt("MasterX", masterPos.getX());
            tag.putInt("MasterY", masterPos.getY());
            tag.putInt("MasterZ", masterPos.getZ());
        }
        tag.putInt("GridX", gridX);
        tag.putInt("GridY", gridY);
        tag.putInt("ScreenW", screenWidth);
        tag.putInt("ScreenH", screenHeight);
        tag.putString("Url", url);
        tag.putBoolean("Playing", playing);
        tag.putBoolean("Paused", paused);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains("MasterX")) {
            masterPos = new BlockPos(
                    tag.getInt("MasterX"),
                    tag.getInt("MasterY"),
                    tag.getInt("MasterZ")
            );
        } else {
            masterPos = null;
        }
        gridX = tag.getInt("GridX");
        gridY = tag.getInt("GridY");
        screenWidth = tag.getInt("ScreenW");
        screenHeight = tag.getInt("ScreenH");
        url = tag.getString("Url");
        playing = tag.getBoolean("Playing");
        paused = tag.getBoolean("Paused");
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = super.getUpdateTag();
        saveAdditional(tag);
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
