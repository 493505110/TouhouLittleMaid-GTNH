package com.github.tartaricacid.touhoulittlemaid.client.renderer.item;

import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.item.ItemStack;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelRenderer;

// PORT: upstream client/renderer/tileentity/PicnicBasketRender and models/item/picnic_basket.json.
public final class PicnicBasketItemRenderer extends GeoBlockItemRenderer {

    private static final String MODEL = "picnic_basket";

    public PicnicBasketItemRenderer() {
        super("items/" + MODEL);
    }

    @Override
    public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack item, ItemRendererHelper helper) {
        return helper == ItemRendererHelper.EQUIPPED_BLOCK
            || !RenderItem.renderInFrame && super.shouldUseRenderHelper(type, item, helper);
    }

    @Override
    public void renderItem(ItemRenderType type, ItemStack item, Object... data) {
        var model = type == ItemRenderType.INVENTORY ? null : StaticGeoModelLoader.get(MODEL);
        if (model == null) {
            super.renderItem(type, item, data);
            return;
        }
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_TEXTURE_BIT | GL11.GL_COLOR_BUFFER_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            float scale = 0.5F;
            if (type == ItemRenderType.ENTITY) {
                scale = RenderItem.renderInFrame ? 0.75F : 0.35F;
                GL11.glTranslatef(0, (RenderItem.renderInFrame ? -1.5F : 2F) / 16, 0);
            } else {
                GL11.glTranslatef(0.5F, 0.5F, 0.5F);
                if (type == ItemRenderType.EQUIPPED) {
                    GL11.glTranslatef(0, -2F / 16, -2.75F / 16);
                    GL11.glRotatef(90, 1, 0, 0);
                    GL11.glRotatef(90, 0, 1, 0);
                }
            }
            GL11.glScalef(scale, scale, scale);
            // The static geo renderer already uses Y-up with its origin at the basket base.
            GL11.glTranslatef(0, -0.5F, 0);
            StaticGeoModelRenderer.render(model, StaticGeoModelLoader.texture(MODEL));
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }
}
