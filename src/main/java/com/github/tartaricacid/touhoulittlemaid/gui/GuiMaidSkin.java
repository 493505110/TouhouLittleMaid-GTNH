package com.github.tartaricacid.touhoulittlemaid.gui;

import java.util.List;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.gui.widget.TextureButton;
import com.github.tartaricacid.touhoulittlemaid.network.MaidSkinMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidToggleTabMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * PORT: upstream {@code AbstractModelGui}/{@code MaidModelGui} for the
 * built-in skin set. Same sheet (skin_select.png), same left preview, same
 * 15x24 cells at 20px/30px spacing and the same close button. Packs, search
 * and paging are absent because the port ships five built-in skins.
 */
@SideOnly(Side.CLIENT)
public class GuiMaidSkin extends GuiScreen {

    private static final ResourceLocation BG = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/gui/skin_select.png");
    private static final ResourceLocation SIDE = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/gui/skin_select_side.png");

    private final EntityMaid maid;
    private final List<String> skins = new java.util.ArrayList<>(MaidModelPacks.ids());
    private int startX;
    private int startY;
    private final EntityMaid preview;

    public GuiMaidSkin(EntityMaid maid) {
        this.maid = maid;
        this.preview = new EntityMaid(maid.worldObj);
    }

    @Override
    public void initGui() {
        super.initGui();
        this.buttonList.clear();
        this.startX = this.width / 2 + 50;
        this.startY = this.height / 2;

        for (int i = 0; i < this.skins.size(); i++) {
            final String skin = this.skins.get(i);
            int x = this.startX - 108 + 20 * (i % 11);
            int y = this.startY - 61 + 30 * (i / 11);
            this.buttonList.add(new TextureButton(i, x, y, 15, 24, 41, 201, 0, BG, () -> selectSkin(skin)));
        }
        this.buttonList
            .add(new TextureButton(100, this.startX + 122, this.startY - 97, 21, 17, 58, 201, 0, BG, this::close));
    }

    private void selectSkin(String skin) {
        this.maid.setSkinId(skin);
        CommonProxy.NETWORK.sendToServer(new MaidSkinMessage(this.maid.getEntityId(), skin));
    }

    private void close() {
        // Upstream reopens the maid main GUI through the server.
        CommonProxy.NETWORK.sendToServer(new MaidToggleTabMessage(this.maid.getEntityId(), 0));
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        this.drawDefaultBackground();
        this.mc.getTextureManager()
            .bindTexture(BG);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        drawTexturedModalRect(this.startX - 128, this.startY - 80, 0, 0, 256, 180);
        this.mc.getTextureManager()
            .bindTexture(SIDE);
        drawTexturedModalRect(this.startX - 128 + 250, this.startY - 80, 0, 0, 24, 180);

        // Left side preview follows the mouse.
        ScaledResolution resolution = new ScaledResolution(this.mc, this.mc.displayWidth, this.mc.displayHeight);
        int scale = resolution.getScaleFactor();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(0, 0, (this.startX - 128) * scale, this.height * scale);
        this.preview.setSkinId(this.maid.getSkinId());
        GuiInventory.func_147046_a(
            (this.startX - 128) / 2,
            this.startY + 90,
            45,
            (this.startX - 128) / 2f - mouseX,
            this.startY + 80 - 40 - mouseY,
            this.preview);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);

        // One small entity preview on top of each skin cell.
        for (int i = 0; i < this.skins.size(); i++) {
            String skin = this.skins.get(i);
            int x = this.startX - 108 + 20 * (i % 11);
            int y = this.startY - 61 + 30 * (i / 11);
            this.preview.setSkinId(skin);
            GuiInventory.func_147046_a(x + 7, y + 24, 12, 0.0F, 0.0F, this.preview);
        }

        String title = StatCollector.translateToLocal("gui.touhou_little_maid.skin.title");
        this.fontRendererObj.drawString(title, this.startX - 128 + 6, this.startY - 76, 0x333333, false);

        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        // TextureButton already runs its action in mousePressed.
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
