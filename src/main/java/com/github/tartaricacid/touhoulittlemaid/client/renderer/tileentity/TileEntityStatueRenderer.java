package com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity;

import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelRenderer;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoModel;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityStatue;

/**
 * PORT: upstream {@code TileEntityStatueRenderer.java}. Only the core block
 * draws. The base model is the {@code statue_base} bedrock file; the maid is
 * drawn from the selected model pack at the stored scale and facing.
 *
 * <p>
 * Upstream renders a real {@code EntityMaid} through the entity render
 * dispatcher; the port draws the vendored Gecko model directly so no entity
 * instance is needed on the client.
 * </p>
 */
public class TileEntityStatueRenderer extends TileEntitySpecialRenderer {

    private static final String BASE_MODEL = "statue_base";

    @Override
    public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float partialTicks) {
        if (!(tile instanceof TileEntityStatue)) {
            return;
        }
        TileEntityStatue statue = (TileEntityStatue) tile;
        if (!statue.isCoreBlock()) {
            return;
        }
        float size = statue.getSize()
            .getScale();

        GL11.glPushMatrix();
        try {
            GL11.glTranslated(x, y, z);
            // PORT: upstream setTranslateAndPose/renderEntity center both parts in the carved volume.
            float offset = (statue.getSize()
                .getSizeX() - 1) * 0.5F;
            float centerX = 0.5F + (statue.getFacing() < 2 ? -offset : offset);
            float centerZ = 0.5F + (statue.getFacing() == 0 || statue.getFacing() == 3 ? offset : -offset);
            GL11.glTranslatef(centerX, 0, centerZ);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            GL11.glDisable(GL11.GL_CULL_FACE);

            renderBase(size);
            renderMaid(statue, size);

            GL11.glEnable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_LIGHTING);
        } finally {
            GL11.glPopMatrix();
        }
    }

    private void renderBase(float size) {
        GeoModel base = StaticGeoModelLoader.get(BASE_MODEL);
        if (base == null) {
            return;
        }
        GL11.glPushMatrix();
        try {
            GL11.glScalef(size, size, size);
            GL11.glTranslatef(0, 1.5F, 0);
            GL11.glRotatef(180.0F, 0.0F, 0.0F, 1.0F);
            StaticGeoModelRenderer.renderBedrock(base, StaticGeoModelLoader.texture(BASE_MODEL));
        } finally {
            GL11.glPopMatrix();
        }
    }

    private void renderMaid(TileEntityStatue statue, float size) {
        NBTTagCompound data = statue.getExtraMaidData();
        if (data == null) {
            return;
        }
        Class<? extends Entity> type = EntityList.stringToClassMapping.get(data.getString("id"));
        if (type == null || !EntityMaid.class.isAssignableFrom(type)) {
            return;
        }
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(0, size * 0.21328125F, 0);
            GL11.glScalef(size, size, size);
            // 0 = north, 1 = east, 2 = south, 3 = west.
            GL11.glRotatef(180.0F - statue.getFacing() * 90.0F, 0.0F, 1.0F, 0.0F);
            com.github.tartaricacid.touhoulittlemaid.client.renderer.MaidPreviewRenderer
                .render(data.getString("MaidSkin"));
        } finally {
            GL11.glPopMatrix();
        }
    }
}
