package com.github.tartaricacid.touhoulittlemaid.client.gui;

import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.gui.PicnicBasketContainer;

/**
 * PORT: upstream {@code PicnicBasketContainerScreen}. Reuses the vanilla
 * double-chest texture: the top 35 px come from the first row, the player
 * inventory part is taken from y=126 so the basket GUI stays 132 px tall.
 */
public class GuiPicnicBasket extends GuiContainer {

    private static final ResourceLocation BACKGROUND = new ResourceLocation("textures/gui/container/generic_54.png");

    public GuiPicnicBasket(InventoryPlayer playerInventory, ItemStack basket, int handSlot) {
        super(new PicnicBasketContainer(playerInventory, basket, handSlot));
        this.xSize = 176;
        this.ySize = 132;
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        this.mc.getTextureManager()
            .bindTexture(BACKGROUND);
        int guiLeft = (this.width - this.xSize) / 2;
        int guiTop = (this.height - this.ySize) / 2;
        drawTexturedModalRect(guiLeft, guiTop, 0, 0, this.xSize, 35);
        drawTexturedModalRect(guiLeft, guiTop + 35, 0, 126, this.xSize, 96);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        String title = StatCollector.translateToLocal("container.touhou_little_maid.picnic_basket");
        this.fontRendererObj.drawString(title, 8, 6, 0x404040);
        this.fontRendererObj
            .drawString(StatCollector.translateToLocal("container.inventory"), 8, this.ySize - 94, 0x404040);
    }
}
