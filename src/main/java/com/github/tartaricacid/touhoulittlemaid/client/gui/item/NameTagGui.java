package com.github.tartaricacid.touhoulittlemaid.client.gui.item;

import java.util.List;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.client.gui.UnicodeTextField;
import com.github.tartaricacid.touhoulittlemaid.network.SendNameTagMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

// PORT: upstream NameTagGui — 1.7.10 GuiTextField and beacon button art.
public final class NameTagGui extends GuiScreen {

    private static final ResourceLocation BEACON = new ResourceLocation("textures/gui/container/beacon.png");
    private final int maidId;
    private UnicodeTextField textField;
    private boolean alwaysShow;

    public NameTagGui(int maidId) {
        this.maidId = maidId;
    }

    @Override
    public void initGui() {
        int x = width / 2;
        int y = height / 2;
        String draft = this.textField == null ? "" : this.textField.getText();
        this.textField = new UnicodeTextField(fontRendererObj, x - 99, y - 26, 176, 20);
        this.textField.setMaxStringLength(SendNameTagMessage.MAX_NAME_LENGTH);
        this.textField.setText(draft);
        this.textField.setCanLoseFocus(false);
        this.textField.setFocused(true);
        buttonList.add(new GuiButton(0, x - 100, y, 98, 20, I18n.format("gui.done")));
        buttonList.add(new GuiButton(1, x + 2, y, 98, 20, I18n.format("gui.cancel")));
        buttonList.add(new GuiButton(2, x + 80, y - 26, 20, 20, ""));
        Keyboard.enableRepeatEvents(true);
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void updateScreen() {
        this.textField.updateCursorCounter();
    }

    @Override
    protected void mouseClicked(int x, int y, int button) {
        this.textField.mouseClicked(x, y, button);
        super.mouseClicked(x, y, button);
    }

    @Override
    protected void keyTyped(char typed, int key) {
        if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) {
            finish();
        } else if (!this.textField.textboxKeyTyped(typed, key)) {
            super.keyTyped(typed, key);
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        switch (button.id) {
            case 0 -> finish();
            case 1 -> mc.displayGuiScreen(null);
            case 2 -> this.alwaysShow = !this.alwaysShow;
        }
    }

    private void finish() {
        String name = this.textField.getText();
        if (!name.isBlank()) {
            CommonProxy.NETWORK.sendToServer(new SendNameTagMessage(this.maidId, name, this.alwaysShow));
        }
        mc.displayGuiScreen(null);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        this.textField.drawTextBox();
        super.drawScreen(mouseX, mouseY, partialTicks);
        int x = width / 2 + 80;
        int y = height / 2 - 26;
        GL11.glColor4f(1, 1, 1, 1);
        mc.getTextureManager()
            .bindTexture(BEACON);
        drawTexturedModalRect(x + 1, y + 1, this.alwaysShow ? 90 : 112, 222, 18, 18);
        if (mouseX >= x && mouseX < x + 20 && mouseY >= y && mouseY < y + 20) {
            drawHoveringText(
                List.of(I18n.format("gui.touhou_little_maid.tag.always_show")),
                mouseX,
                mouseY,
                fontRendererObj);
        }
    }
}
