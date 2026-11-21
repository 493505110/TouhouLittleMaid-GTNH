package com.github.tartaricacid.touhoulittlemaid.gui;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.StatCollector;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * PORT: upstream {@code MaidSoundPackGui}. The 1.7.10 port has no custom
 * sound pack loader, so the page keeps the upstream two-panel layout and lists
 * the single built-in pack.
 */
@SideOnly(Side.CLIENT)
public class GuiMaidSound extends GuiScreen {

    private final EntityMaid maid;
    private int startX;
    private int startY;

    public GuiMaidSound(EntityMaid maid) {
        this.maid = maid;
    }

    @Override
    public void initGui() {
        super.initGui();
        this.startX = (this.width - 400) / 2;
        this.startY = (this.height - 220) / 2;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        this.drawDefaultBackground();
        drawRect(this.startX, this.startY, this.startX + 240, this.startY + 220, 0xFF2A2A2A);
        drawRect(this.startX + 242, this.startY, this.startX + 400, this.startY + 220, 0xFF2A2A2A);

        this.drawCenteredString(
            this.fontRendererObj,
            StatCollector.translateToLocal("gui.touhou_little_maid.custom_sound.pack.title"),
            this.startX + 120,
            this.startY + 6,
            0xFFFFFF);
        this.drawCenteredString(
            this.fontRendererObj,
            StatCollector.translateToLocal("gui.touhou_little_maid.custom_sound.sounds.preview"),
            this.startX + 321,
            this.startY + 6,
            0xFFFFFF);
        this.drawCenteredString(this.fontRendererObj, "1/1", this.startX + 120, this.startY + 206, 0xBBBBBB);

        // One selectable row: the built-in default pack.
        int rowY = this.startY + 19;
        boolean hovered = mouseX >= this.startX + 5 && mouseX < this.startX + 235
            && mouseY >= rowY
            && mouseY < rowY + 40;
        drawRect(this.startX + 5, rowY, this.startX + 235, rowY + 40, hovered ? 0xFF4A4A4A : 0xFF3A3A3A);
        this.fontRendererObj.drawString(
            StatCollector.translateToLocal("gui.touhou_little_maid.sound.default"),
            this.startX + 10,
            rowY + 6,
            0xFFFFFF,
            false);
        this.fontRendererObj.drawString(this.maid.getSkinId(), this.startX + 10, rowY + 20, 0xAAAAAA, false);

        String selected = StatCollector.translateToLocal("gui.touhou_little_maid.sound.title");
        this.fontRendererObj.drawString(selected, this.startX + 250, this.startY + 24, 0xDDDDDD, false);

        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
