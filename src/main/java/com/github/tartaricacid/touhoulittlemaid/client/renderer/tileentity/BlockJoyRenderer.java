package com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity;

import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelRenderer;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoModel;

/**
 * PORT: shared renderer for the Joy decoration blocks
 * (keyboard / bookshelf / computer). Upstream has one TESR per block but the
 * transform is identical; the block model is replaced by the bedrock model,
 * so the block itself uses {@code getRenderType() == -1}.
 */
public class BlockJoyRenderer extends TileEntitySpecialRenderer {

    private final String modelName;

    public BlockJoyRenderer(String modelName) {
        this.modelName = modelName;
    }

    @Override
    public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float partialTicks) {
        GeoModel model = StaticGeoModelLoader.get(this.modelName);
        if (model == null) {
            return;
        }
        int meta = tile.getBlockMetadata() & 3;
        GL11.glPushMatrix();
        GL11.glTranslated(x, y, z);
        GL11.glTranslatef(0.5F, 1.5F, 0.5F);
        GL11.glRotatef(180.0F, 0.0F, 0.0F, 1.0F);
        GL11.glRotatef(180.0F - meta * 90.0F, 0.0F, 1.0F, 0.0F);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
        GL11.glDisable(GL11.GL_CULL_FACE);
        StaticGeoModelRenderer.renderBedrock(model, StaticGeoModelLoader.texture(this.modelName));
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glPopMatrix();
    }
}
