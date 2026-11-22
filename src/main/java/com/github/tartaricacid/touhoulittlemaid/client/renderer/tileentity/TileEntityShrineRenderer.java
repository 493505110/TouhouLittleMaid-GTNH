package com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity;

import net.minecraft.client.renderer.ItemRenderer;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelRenderer;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoModel;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityShrine;

/**
 * PORT: upstream {@code TileEntityShrineRenderer}. Draws the Bedrock model
 * and uses the 1.7.10 item atlas for the stored film.
 */
public class TileEntityShrineRenderer extends TileEntitySpecialRenderer {

    private static final String MODEL = "shrine";

    @Override
    public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float partialTicks) {
        TileEntityShrine shrine = (TileEntityShrine) tile;
        GL11.glPushMatrix();
        try {
            GL11.glTranslated(x + 0.5D, y, z + 0.5D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            GL11.glDisable(GL11.GL_CULL_FACE);
            renderModel(shrine.getBlockMetadata() & 3);
            renderFilm(shrine, partialTicks);
        } finally {
            GL11.glEnable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_LIGHTING);
            GL11.glPopMatrix();
        }
    }

    private void renderModel(int placementYaw) {
        GeoModel model = StaticGeoModelLoader.get(MODEL);
        if (model == null) {
            return;
        }
        GL11.glPushMatrix();
        try {
            // Metadata records the player's yaw, while upstream stores the opposite direction.
            GL11.glRotatef(-placementYaw * 90.0F, 0.0F, 1.0F, 0.0F);
            StaticGeoModelRenderer.render(model, StaticGeoModelLoader.texture(MODEL));
        } finally {
            GL11.glPopMatrix();
        }
    }

    private void renderFilm(TileEntityShrine shrine, float partialTicks) {
        ItemStack stack = shrine.getStorageItem();
        World world = shrine.getWorldObj();
        if (stack == null || world == null) {
            return;
        }
        IIcon icon = stack.getIconIndex();
        if (icon == null) {
            return;
        }
        float angle = world.getTotalWorldTime() % 360 + partialTicks;
        GL11.glPushMatrix();
        try {
            // The upstream half-scale pose also applies the generated item's ground transform.
            GL11.glTranslatef(0.0F, 0.85F + 0.0625F, 0.0F);
            GL11.glRotatef(-angle, 0.0F, 1.0F, 0.0F);
            GL11.glScalef(0.25F, 0.25F, 0.25F);
            GL11.glTranslatef(-0.5F, -0.5F, 0.03125F);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            bindTexture(TextureMap.locationItemsTexture);
            ItemRenderer.renderItemIn2D(
                Tessellator.instance,
                icon.getMaxU(),
                icon.getMinV(),
                icon.getMinU(),
                icon.getMaxV(),
                icon.getIconWidth(),
                icon.getIconHeight(),
                0.0625F);
        } finally {
            GL11.glPopMatrix();
        }
    }
}
