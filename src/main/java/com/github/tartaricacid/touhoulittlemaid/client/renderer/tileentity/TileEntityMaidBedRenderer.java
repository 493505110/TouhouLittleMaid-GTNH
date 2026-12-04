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
        GL11.glPushMatrix();
        GL11.glTranslated(x, y, z);
        // rotateAround(Y -rotation * 90, 0.5, 0, 0.5)
        GL11.glTranslatef(0.5F, 0.0F, 0.5F);
        GL11.glRotatef(-rotation * 90.0F, 0.0F, 1.0F, 0.0F);
        GL11.glTranslatef(-0.5F, 0.0F, -0.5F);
        GL11.glTranslatef(0.5F, 1.5F, -0.5F);
        GL11.glScalef(-1.0F, -1.0F, 1.0F);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
        GL11.glDisable(GL11.GL_CULL_FACE);
        StaticGeoModelRenderer.renderBedrock(model, StaticGeoModelLoader.texture("maid_bed/" + name));
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glPopMatrix();
    }
}
