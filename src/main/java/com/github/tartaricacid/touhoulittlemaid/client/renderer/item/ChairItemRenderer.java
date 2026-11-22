package com.github.tartaricacid.touhoulittlemaid.client.renderer.item;

import net.minecraft.item.ItemStack;
import net.minecraftforge.client.IItemRenderer;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.model.chair.ChairModelLoader;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoModel;
import com.github.tartaricacid.touhoulittlemaid.item.ItemChair;

// PORT: upstream client/renderer/tileentity/TileEntityItemStackChairRenderer — Forge inventory rendering.
public class ChairItemRenderer implements IItemRenderer {

    @Override
    public boolean handleRenderType(ItemStack item, ItemRenderType type) {
        return type == ItemRenderType.INVENTORY && ChairModelLoader.getModel(
            ItemChair.getData(item)
                .getModelId())
            != null;
    }

    @Override
    public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack item, ItemRendererHelper helper) {
        return false;
    }

    @Override
    public void renderItem(ItemRenderType type, ItemStack item, Object... data) {
        String modelId = ItemChair.getData(item)
            .getModelId();
        GeoModel model = ChairModelLoader.getModel(modelId);
        ChairModelLoader.Info info = ChairModelLoader.getInfo(modelId);
        // Apply upstream's 0.5 GUI scale to 14 pixels, leaving room for slot borders.
        float scale = 7.0F * info.getRenderItemScale() * info.getRenderScale();

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_TEXTURE_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glTranslatef(8.0F, 12.0F, 0.0F);
            GL11.glScalef(scale, -scale, scale);
            GL11.glRotatef(22.5F, 1.0F, 0.0F, 0.0F);
            GL11.glRotatef(202.5F, 0.0F, 1.0F, 0.0F);
            StaticGeoModelRenderer.render(model, info.getTexture());
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }
}
