package com.github.tartaricacid.touhoulittlemaid.gui;

import java.util.List;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.StatCollector;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** PORT: upstream client/gui/entity/maid/other/CheckSchedulePosGui. */
@SideOnly(Side.CLIENT)
public final class GuiSchedulePosWarning extends GuiScreen {

    private final AbstractMaidContainerGui parent;
    private final String translationKey;

    public GuiSchedulePosWarning(AbstractMaidContainerGui parent, String translationKey) {
        this.parent = parent;
        this.translationKey = translationKey;
    }

    @Override
    public void initGui() {
        this.buttonList.clear();
        this.buttonList.add(
            new GuiButton(
                0,
                this.width / 2 - 100,
                this.height / 2 + 10,
                200,
                20,
                StatCollector.translateToLocal("button.touhou_little_maid.maid.return")));
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 0) {
            this.mc.displayGuiScreen(this.parent);
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        List<String> lines = this.fontRendererObj
            .listFormattedStringToWidth(StatCollector.translateToLocal(this.translationKey), 300);
        int y = this.height / 2 - 10 - lines.size() * (this.fontRendererObj.FONT_HEIGHT + 3);
        for (String line : lines) {
            drawCenteredString(this.fontRendererObj, line, this.width / 2, y, 0xFFFFFF);
            y += this.fontRendererObj.FONT_HEIGHT + 3;
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
    }
}
