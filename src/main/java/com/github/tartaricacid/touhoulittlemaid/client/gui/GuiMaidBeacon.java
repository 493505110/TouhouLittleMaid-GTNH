package com.github.tartaricacid.touhoulittlemaid.client.gui;

import java.text.DecimalFormat;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.resources.I18n;
import net.minecraft.potion.Potion;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.capability.PowerCapability;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidBeaconContainer;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityMaidBeacon;

// PORT: upstream client/gui/block/MaidBeaconGui — use GuiContainer for 1.7.10 window actions and data.
public class GuiMaidBeacon extends GuiContainer {

    private static final ResourceLocation BACKGROUND = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/gui/maid_beacon.png");
    private static final String LANG = "gui.touhou_little_maid.maid_beacon.";
    private static final Potion[] EFFECTS = { Potion.moveSpeed, Potion.fireResistance, Potion.damageBoost,
        Potion.resistance, Potion.regeneration };

    private final MaidBeaconContainer data;
    private final DecimalFormat powerFormat = new DecimalFormat("0.00");
    private GuiButton overflowButton;

    public GuiMaidBeacon(TileEntityMaidBeacon beacon) {
        super(new MaidBeaconContainer(beacon));
        data = (MaidBeaconContainer) inventorySlots;
        xSize = 300;
        ySize = 113;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void initGui() {
        super.initGui();
        for (int index = 0; index < EFFECTS.length; index++) {
            buttonList.add(new EffectButton(index, guiLeft + 146 + index * 26, guiTop + 19));
        }
        buttonList.add(
            new GuiButton(
                MaidBeaconContainer.STORE_ONE,
                guiLeft + 118,
                guiTop + 72,
                76,
                20,
                I18n.format(LANG + "add_one")));
        buttonList.add(
            new GuiButton(
                MaidBeaconContainer.TAKE_ONE,
                guiLeft + 196,
                guiTop + 72,
                76,
                20,
                I18n.format(LANG + "min_one")));
        overflowButton = new GuiButton(MaidBeaconContainer.TOGGLE_OVERFLOW, guiLeft + 118, guiTop + 94, 154, 20, "");
        buttonList.add(overflowButton);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        mc.playerController.sendEnchantPacket(inventorySlots.windowId, button.id);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        overflowButton.displayString = I18n
            .format(LANG + (data.overflow ? "overflow_delete_true" : "overflow_delete_false"));
        super.drawScreen(mouseX, mouseY, partialTicks);
        for (Object entry : buttonList) {
            if (entry instanceof EffectButton button && button.func_146115_a()) {
                drawHoveringText(List.of(I18n.format(button.potion.getName())), mouseX, mouseY, fontRendererObj);
                break;
            }
        }
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        mc.getTextureManager()
            .bindTexture(BACKGROUND);
        drawTexturedModalRect(guiLeft, guiTop + 2, 0, 0, 142, 111);
        drawTexturedModalRect(guiLeft + 118, guiTop + 1, 44, 111, 154, 15);
        drawTexturedModalRect(guiLeft + 224, guiTop + 44, 44, 126, 12, 12);
        drawTexturedModalRect(guiLeft + 224, guiTop + 58, 44, 138, 12, 12);
        drawTexturedModalRect(guiLeft + 146, guiTop + 46, 58, 128, 74, 9);
        drawTexturedModalRect(guiLeft + 146, guiTop + 59, 58, 128, 74, 9);
        drawTexturedModalRect(
            guiLeft + 146,
            guiTop + 48,
            58,
            138,
            data.maxStorage > 0 ? (int) (74 * Math.min(1, data.power / data.maxStorage)) : data.power > 0 ? 74 : 0,
            5);
        drawTexturedModalRect(
            guiLeft + 146,
            guiTop + 61,
            58,
            143,
            (int) (74 * (data.playerPower / PowerCapability.MAX_POWER)),
            5);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        fontRendererObj.drawStringWithShadow(powerFormat.format(data.power), 240, 46, 0xFFFFFF);
        fontRendererObj.drawStringWithShadow(powerFormat.format(data.playerPower), 240, 60, 0xFFFFFF);
        boolean hasEffect = data.effect >= 0;
        String cost = I18n.format(LANG + "cost_power", powerFormat.format(hasEffect ? data.hourlyCost : 0));
        fontRendererObj
            .drawString(cost, 195 - fontRendererObj.getStringWidth(cost) / 2, 5, hasEffect ? 0xFF5555 : 0x555555);
    }

    // PORT: upstream client/gui/widget/button/BeaconEffectButton — use the 1.7.10 inventory's potion atlas.
    private class EffectButton extends GuiButton {

        private final int effect;
        private final Potion potion;

        private EffectButton(int effect, int x, int y) {
            super(effect + 1, x, y, 22, 22, "");
            this.effect = effect;
            potion = EFFECTS[effect];
        }

        @Override
        public void drawButton(Minecraft mc, int mouseX, int mouseY) {
            if (!visible) {
                return;
            }
            field_146123_n = mouseX >= xPosition && mouseX < xPosition + width
                && mouseY >= yPosition
                && mouseY < yPosition + height;
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            mc.getTextureManager()
                .bindTexture(BACKGROUND);
            drawTexturedModalRect(
                xPosition,
                yPosition,
                data.effect == effect ? 22 : 0,
                field_146123_n ? 133 : 111,
                width,
                height);

            int icon = potion.getStatusIconIndex();
            mc.getTextureManager()
                .bindTexture(field_147001_a);
            drawTexturedModalRect(xPosition + 2, yPosition + 2, icon % 8 * 18, 198 + icon / 8 * 18, 18, 18);
        }
    }
}
