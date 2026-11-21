package com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity;

import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityGarageKit;

/**
 * PORT: upstream {@code TileEntityGarageKitRenderer.java}. Draws the statue
 * base at half scale plus the maid model from the stored skin.
 */
public class TileEntityGarageKitRenderer extends TileEntitySpecialRenderer {

    @Override
    public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float partialTicks) {
        if (!(tile instanceof TileEntityGarageKit)) {
            return;
        }
        TileEntityGarageKit garageKit = (TileEntityGarageKit) tile;
        GL11.glPushMatrix();
        try {
            GL11.glTranslated(x, y, z);
            GarageKitRenderHelper.begin();
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            GarageKitRenderHelper.renderBase();
            GarageKitRenderHelper.renderMaid(garageKit.getExtraData(), garageKit.getFacing());
        } finally {
            GarageKitRenderHelper.end();
            GL11.glPopMatrix();
        }
    }
}
