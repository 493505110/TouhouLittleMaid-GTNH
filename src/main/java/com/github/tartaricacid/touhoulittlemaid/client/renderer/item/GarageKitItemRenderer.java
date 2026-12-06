package com.github.tartaricacid.touhoulittlemaid.client.renderer.item;

import net.minecraft.item.ItemStack;
import net.minecraftforge.client.IItemRenderer;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity.TileEntityGarageKitRenderer;
import com.github.tartaricacid.touhoulittlemaid.item.ItemGarageKit;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityGarageKit;

public class GarageKitItemRenderer implements IItemRenderer {

    private final TileEntityGarageKitRenderer renderer = new TileEntityGarageKitRenderer();
    private final TileEntityGarageKit preview = new TileEntityGarageKit();

    @Override
    public boolean handleRenderType(ItemStack item, ItemRenderType type) {
        return type != ItemRenderType.FIRST_PERSON_MAP;
    }

    @Override
    public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack item, ItemRendererHelper helper) {
        return type != ItemRenderType.INVENTORY;
    }

    @Override
    public void renderItem(ItemRenderType type, ItemStack item, Object... data) {
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_COLOR_BUFFER_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            if (type == ItemRenderType.INVENTORY) {
                GL11.glTranslatef(8, 15, 0);
                GL11.glScalef(10, -10, 10);
                GL11.glRotatef(20, 1, 0, 0);
                GL11.glRotatef(180, 0, 1, 0);
            } else if (type == ItemRenderType.ENTITY) {
                GL11.glScalef(0.8F, 0.8F, 0.8F);
            } else {
                GL11.glTranslatef(0.5F, 0, 0.5F);
                GL11.glRotatef(-90, 0, 1, 0);
            }
            GL11.glRotatef(30, 0, 1, 0);
            preview.setData(0, ItemGarageKit.getMaidData(item));
            renderer.renderTileEntityAt(preview, -0.5D, 0, -0.5D, 0);
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }
}
