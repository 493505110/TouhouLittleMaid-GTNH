package com.github.tartaricacid.touhoulittlemaid.gui;

import java.util.UUID;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.StatCollector;

import org.lwjgl.input.Keyboard;

import com.github.tartaricacid.touhoulittlemaid.client.gui.UnicodeTextField;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.network.ServantBellSetMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

// PORT: upstream client/gui/item/ServantBellSetScreen — 1.7.10 text field and keyboard lifecycle.
@SideOnly(Side.CLIENT)
public final class GuiServantBellSet extends GuiScreen {

    private final int maidId;
    private final UUID maidUuid;
    private UnicodeTextField nameField;

    public GuiServantBellSet(EntityMaid maid) {
        this.maidId = maid.getEntityId();
        this.maidUuid = maid.getUniqueID();
    }

    @Override
    public void initGui() {
        int centerX = this.width / 2;
        int centerY = this.height / 2;
        String draft = this.nameField == null ? "" : this.nameField.getText();
        this.nameField = new UnicodeTextField(this.fontRendererObj, centerX - 99, centerY - 26, 200, 20);
        this.nameField.setMaxStringLength(32);
        this.nameField.setText(draft);
        this.nameField.setFocused(true);
        this.buttonList.clear();
        this.buttonList
            .add(new GuiButton(0, centerX - 100, centerY + 10, 98, 20, StatCollector.translateToLocal("gui.done")));
        this.buttonList
            .add(new GuiButton(1, centerX + 4, centerY + 10, 98, 20, StatCollector.translateToLocal("gui.cancel")));
        Keyboard.enableRepeatEvents(true);
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    @Override
    public void updateScreen() {
        this.nameField.updateCursorCounter();
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 0) {
            String name = this.nameField.getText();
            if (!name.isBlank()) {
                CommonProxy.NETWORK.sendToServer(new ServantBellSetMessage(this.maidId, name));
            }
            this.mc.displayGuiScreen(null);
        } else if (button.id == 1) {
            this.mc.displayGuiScreen(null);
        }
    }

    @Override
    protected void keyTyped(char character, int key) {
        if (!this.nameField.textboxKeyTyped(character, key)) {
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
        int centerX = this.width / 2;
        int centerY = this.height / 2;
        this.nameField.drawTextBox();
        if (this.nameField.getText()
            .isEmpty()) {
            this.fontRendererObj.drawString(
                "§o" + StatCollector.translateToLocal("gui.touhou_little_maid.servant_bell.edit_box"),
                centerX - 94,
                centerY - 20,
                0x555555);
        }
        drawCenteredString(
            this.fontRendererObj,
            StatCollector
                .translateToLocalFormatted("tooltips.touhou_little_maid.servant_bell.uuid", this.maidUuid.toString()),
            centerX,
            centerY - 50,
            0xFFFFFF);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }
}
