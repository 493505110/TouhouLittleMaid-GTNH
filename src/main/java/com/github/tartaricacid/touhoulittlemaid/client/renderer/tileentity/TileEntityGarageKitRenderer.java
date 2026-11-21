package com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity;

import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelRenderer;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoModel;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityGarageKit;

/**
 * PORT: upstream {@code TileEntityGarageKitRenderer.java}. Draws the statue
 * base at half scale plus the stored entity or selected maid model.
 */
public class TileEntityGarageKitRenderer extends TileEntitySpecialRenderer {

    private static final String BASE_MODEL = "statue_base";
    private static final float SCALE = 0.5F;

    @Override
    public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float partialTicks) {
        if (!(tile instanceof TileEntityGarageKit)) {
            return;
        }
        TileEntityGarageKit garageKit = (TileEntityGarageKit) tile;
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();
        try {
            GL11.glTranslated(x, y, z);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            GL11.glDisable(GL11.GL_CULL_FACE);

            renderBase();
            renderMaid(garageKit);

        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private void renderBase() {
        GeoModel base = StaticGeoModelLoader.get(BASE_MODEL);
        if (base == null) {
            return;
        }
        GL11.glPushMatrix();
        try {
            GL11.glScalef(SCALE, SCALE, SCALE);
            GL11.glTranslatef(1.0F, 1.5F, 1.0F);
            GL11.glRotatef(180.0F, 0.0F, 0.0F, 1.0F);
            StaticGeoModelRenderer.renderBedrock(base, StaticGeoModelLoader.texture(BASE_MODEL));
        } finally {
            GL11.glPopMatrix();
        }
    }

    private void renderMaid(TileEntityGarageKit garageKit) {
        NBTTagCompound data = garageKit.getExtraData();
        if (data == null || data.hasNoTags()) {
            return;
        }
        GL11.glPushMatrix();
        try {
            GL11.glScalef(SCALE, SCALE, SCALE);
            GL11.glTranslatef(1.0F, 0.21328125F, 1.0F);
            // Match upstream's north/east/south/west rotations: 180/90/0/-90 degrees.
            GL11.glRotatef(180.0F - garageKit.getFacing() * 90.0F, 0.0F, 1.0F, 0.0F);
            com.github.tartaricacid.touhoulittlemaid.client.renderer.GarageKitPreviewRenderer.render(data);
        } finally {
            GL11.glPopMatrix();
        }
    }

}
