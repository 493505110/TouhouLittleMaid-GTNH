package com.github.tartaricacid.touhoulittlemaid.gui;

import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * PORT: upstream {@code DefaultMaidTaskConfigGui}. Tasks without their own
 * config GUI show this page: the default sheet plus a hint text.
 */
@SideOnly(Side.CLIENT)
public class GuiMaidTaskConfig extends AbstractMaidContainerGui {

    private static final ResourceLocation DEFAULT_BG = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/gui/default_task_config.png");

    public GuiMaidTaskConfig(InventoryPlayer playerInventory, EntityMaid maid) {
        super(new MaidTaskConfigContainer(playerInventory, maid), maid);
    }

    @Override
    protected int getTabIndex() {
        return 1;
    }

    @Override
    protected void renderAdditionBackground(float partialTicks, int mouseX, int mouseY) {
        this.mc.getTextureManager()
            .bindTexture(DEFAULT_BG);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        drawTexturedModalRect(this.guiLeft + 80, this.guiTop + 28, 0, 0, this.xSize, 137);
    }

    @Override
    protected void renderAddition(float partialTicks, int mouseX, int mouseY) {
        this.fontRendererObj.drawSplitString(
            StatCollector.translateToLocal("gui.touhou_little_maid.default_task_config.title"),
            88,
            38,
            160,
            0x404040);
    }
}
