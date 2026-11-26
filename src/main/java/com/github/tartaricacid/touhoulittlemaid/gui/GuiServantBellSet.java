package com.github.tartaricacid.touhoulittlemaid.gui;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.util.StatCollector;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.network.ServantBellSetMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public final class GuiServantBellSet extends GuiScreen {

    private final int maidId;
    private final String initialName;
    private GuiTextField nameField;

    public GuiServantBellSet(EntityMaid maid) {
        this.maidId = maid.getEntityId();
        this.initialName = maid.getCommandSenderName();
    }

    @Override
    public void initGui() {
        int centerX = this.width / 2;
        int centerY = this.height / 2;
        this.nameField = new GuiTextField(this.fontRendererObj, centerX - 100, centerY - 24, 200, 20);
        this.nameField.setMaxStringLength(32);
        this.nameField.setText(this.initialName);
        this.buttonList.clear();
        this.buttonList
            .add(new GuiButton(0, centerX - 100, centerY + 8, 98, 20, StatCollector.translateToLocal("gui.done")));
        this.buttonList
            .add(new GuiButton(1, centerX + 2, centerY + 8, 98, 20, StatCollector.translateToLocal("gui.cancel")));
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 0 && !this.nameField.getText()
            .isBlank()) {
            CommonProxy.NETWORK.sendToServer(new ServantBellSetMessage(this.maidId, this.nameField.getText()));
            this.mc.displayGuiScreen(null);
        } else if (button.id == 1) {
            this.mc.displayGuiScreen(null);
        }
    }

    @Override
    protected void keyTyped(char character, int key) {
        if (key == 1) {
            this.mc.displayGuiScreen(null);
        } else {
            this.nameField.textboxKeyTyped(character, key);
            super.keyTyped(character, key);
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        this.nameField.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        drawCenteredString(
            this.fontRendererObj,
            StatCollector.translateToLocal("gui.touhou_little_maid.servant_bell.edit_box"),
            this.width / 2,
            this.height / 2 - 44,
            0xFFFFFF);
        this.nameField.drawTextBox();
        super.drawScreen(mouseX, mouseY, partialTicks);
    }
}
