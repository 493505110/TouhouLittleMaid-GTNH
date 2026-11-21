package com.github.tartaricacid.touhoulittlemaid.client.renderer.item;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.IItemRenderer;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;

/**
 * PORT: 1.7.10 {@code ItemBlock}s render their 3D block model by default.
 * Upstream ships 2D item icons for these blocks, so this renderer draws the
 * {@code textures/items/<name>.png} icon instead. Used for the blocks whose
 * visible appearance comes from a TESR.
 */
public class GeoBlockItemRenderer implements IItemRenderer {

    private final ResourceLocation icon;

    public GeoBlockItemRenderer(String name) {
        this.icon = new ResourceLocation(TouhouLittleMaid.MOD_ID, "textures/" + name + ".png");
    }

    @Override
    public boolean handleRenderType(ItemStack item, ItemRenderType type) {
        return true;
    }

    @Override
    public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack item, ItemRendererHelper helper) {
        return helper == ItemRendererHelper.ENTITY_ROTATION || helper == ItemRendererHelper.ENTITY_BOBBING;
    }

    @Override
    public void renderItem(ItemRenderType type, ItemStack item, Object... data) {
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_COLOR_BUFFER_BIT);
        GL11.glPushMatrix();
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        Minecraft.getMinecraft()
            .getTextureManager()
            .bindTexture(this.icon);
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        if (type == ItemRenderType.INVENTORY) {
            tessellator.addVertexWithUV(0.0D, 16.0D, 0.0D, 0.0D, 1.0D);
            tessellator.addVertexWithUV(16.0D, 16.0D, 0.0D, 1.0D, 1.0D);
            tessellator.addVertexWithUV(16.0D, 0.0D, 0.0D, 1.0D, 0.0D);
            tessellator.addVertexWithUV(0.0D, 0.0D, 0.0D, 0.0D, 0.0D);
        } else {
            tessellator.addVertexWithUV(-0.5D, 1.5D, 0.0D, 0.0D, 0.0D);
            tessellator.addVertexWithUV(0.5D, 1.5D, 0.0D, 1.0D, 0.0D);
            tessellator.addVertexWithUV(0.5D, -0.5D, 0.0D, 1.0D, 1.0D);
            tessellator.addVertexWithUV(-0.5D, -0.5D, 0.0D, 0.0D, 1.0D);
        }
        tessellator.draw();
        GL11.glPopMatrix();
        GL11.glPopAttrib();
    }
}
