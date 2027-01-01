package com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity;

import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelRenderer;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoModel;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityMaidBed;

/**
 * PORT: upstream {@code TileEntityMaidBedRenderer}. Upstream caches a model
 * per {@code DyeColor}; the port maps the stored wool color metadata to the same
 * seven model names.
 */
public class TileEntityMaidBedRenderer extends TileEntitySpecialRenderer {

    private static final String[] COLOR_NAMES = { "white", null, null, null, "yellow", null, "pink", null, null, null,
        "purple", "blue", null, "green", null, "black" };
    private static final int[] ROTATION_BY_FACING = { 180, 0, -90, 90 };

    @Override
    public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float partialTicks) {
        if (!(tile instanceof TileEntityMaidBed)) {
            return;
        }
        int color = ((TileEntityMaidBed) tile).getColor() & 15;
        String name = COLOR_NAMES[color] == null ? "pink" : COLOR_NAMES[color];
        GeoModel model = StaticGeoModelLoader.get("maid_bed/" + name);
        if (model == null) {
            return;
        }
        int rotation = tile.getBlockMetadata() & 3;
        // PORT: upstream uses entityTranslucent for the blue bed and cutout for the other colors.
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT | GL11.GL_TEXTURE_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glTranslated(x, y, z);
            // Rotate around the head center. Metadata orders facings north, south, west, east.
            GL11.glTranslatef(0.5F, 0.0F, 0.5F);
            GL11.glRotatef(ROTATION_BY_FACING[rotation], 0.0F, 1.0F, 0.0F);
            GL11.glTranslatef(-0.5F, 0.0F, -0.5F);
            GL11.glTranslatef(0.5F, 1.5F, -0.5F);
            GL11.glScalef(-1.0F, -1.0F, 1.0F);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            GL11.glDisable(GL11.GL_CULL_FACE);
            if (color == 11) {
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            } else {
                GL11.glDisable(GL11.GL_BLEND);
            }
            StaticGeoModelRenderer.renderBedrock(model, StaticGeoModelLoader.texture("maid_bed/" + name));
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }
}
