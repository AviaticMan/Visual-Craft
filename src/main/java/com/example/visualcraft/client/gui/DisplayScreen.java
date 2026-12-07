package com.example.visualcraft.client.gui;

import com.example.visualcraft.block.DisplayBlockEntity;
import com.example.visualcraft.network.ModMessages;
import com.example.visualcraft.network.SetVideoUrlPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

public class DisplayScreen extends Screen {
    private final BlockPos blockPos;
    private final DisplayBlockEntity blockEntity;
    private EditBox urlInput;

    public DisplayScreen(BlockPos blockPos, DisplayBlockEntity blockEntity) {
        super(Component.translatable("gui.visualcraft.display_title"));
        this.blockPos = blockPos;
        this.blockEntity = blockEntity;
    }

    @Override
    protected void init() {
        super.init();

        int centerX = this.width / 2;
        int centerY = this.height / 2;

        this.urlInput = new EditBox(this.font, centerX - 130, centerY - 25, 260, 20,
                Component.translatable("gui.visualcraft.url_field"));
        this.urlInput.setMaxLength(2048);

        String currentUrl = resolveInitialUrl();
        if (!currentUrl.isEmpty()) {
            this.urlInput.setValue(currentUrl);
        }
        this.addWidget(this.urlInput);

        int btnW = 60;
        int spacing = 6;
        int startX = centerX - ((btnW * 4 + spacing * 3) / 2);

        addActionButton(startX, centerY + 5, btnW, "gui.visualcraft.play",
                () -> sendAction(this.urlInput.getValue().trim(), SetVideoUrlPacket.ACTION_PLAY));
        addActionButton(startX + btnW + spacing, centerY + 5, btnW, "gui.visualcraft.pause",
                () -> sendAction(this.urlInput.getValue().trim(), SetVideoUrlPacket.ACTION_PAUSE));
        addActionButton(startX + (btnW + spacing) * 2, centerY + 5, btnW, "gui.visualcraft.stop",
                () -> sendAction("", SetVideoUrlPacket.ACTION_STOP));
        addActionButton(startX + (btnW + spacing) * 3, centerY + 5, btnW, "gui.visualcraft.close",
                this::onClose);

        this.setInitialFocus(this.urlInput);
    }

    private String resolveInitialUrl() {
        String url = blockEntity.getUrl();
        if ((url == null || url.isEmpty())
                && blockEntity.getMasterPos() != null
                && this.minecraft != null
                && this.minecraft.level != null
                && this.minecraft.level.getBlockEntity(blockEntity.getMasterPos()) instanceof DisplayBlockEntity masterBe) {
            url = masterBe.getUrl();
        }
        return url != null ? url : "";
    }

    private void addActionButton(int x, int y, int width, String translationKey, Runnable onPress) {
        this.addRenderableWidget(Button.builder(Component.translatable(translationKey), button -> onPress.run())
                .bounds(x, y, width, 20)
                .build());
    }

    private void sendAction(String url, byte action) {
        ModMessages.sendToServer(new SetVideoUrlPacket(this.blockPos, url, action));
        this.onClose();
    }

    @Override
    public void resize(Minecraft minecraft, int width, int height) {
        String savedUrl = this.urlInput.getValue();
        super.resize(minecraft, width, height);
        this.urlInput.setValue(savedUrl);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(graphics);

        int centerX = this.width / 2;
        int centerY = this.height / 2;

        graphics.drawCenteredString(this.font, this.title, centerX, centerY - 55, 0xFFFFFF);
        graphics.drawString(this.font, Component.translatable("gui.visualcraft.enter_url"),
                centerX - 130, centerY - 38, 0xAAAAAA);

        this.urlInput.render(graphics, mouseX, mouseY, partialTick);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
