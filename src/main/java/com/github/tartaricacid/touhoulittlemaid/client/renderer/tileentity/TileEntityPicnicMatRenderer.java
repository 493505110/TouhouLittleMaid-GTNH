package com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemRenderer;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.block.BlockPicnicMat;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelRenderer;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoModel;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityPicnicMat;

/**
 * PORT: upstream {@code PicnicMatRender}. Only the centre cell draws: the
 * bedrock mat covers the full 5x5 footprint. Baskets, bread and cake model
 * parts hide while their storage slots are empty, mirroring upstream's
 * {@code getPart(...).visible} toggles. Food in slots 3-8 is rendered as
 * fixed, extruded icons without entity bobbing or automatic stack copies.
 */
public class TileEntityPicnicMatRenderer extends TileEntitySpecialRenderer {

    private static final String MODEL = "picnic_mat";

    private static final float[] YAW = { 0, 180, 270, 90 }; // North, south, west, east.

    @Override
    public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float partialTicks) {
        if (!(tile instanceof TileEntityPicnicMat)) {
            return;
        }
        int meta = tile.getBlockMetadata();
        if ((meta & BlockPicnicMat.META_CENTER) == 0) {
            return;
        }
        GeoModel model = StaticGeoModelLoader.get(MODEL);
        if (model == null) {
            return;
        }
        TileEntityPicnicMat mat = (TileEntityPicnicMat) tile;
        int facing = meta & BlockPicnicMat.META_FACING_MASK;

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_TEXTURE_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glTranslated(x, y, z);
            GL11.glTranslatef(0.5F, 1.5F, 0.5F);
            GL11.glRotatef(180.0F, 0.0F, 0.0F, 1.0F);
            GL11.glRotatef(YAW[facing], 0.0F, 1.0F, 0.0F);

            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            GL11.glDisable(GL11.GL_CULL_FACE);

            renderFood(mat);

            Set<String> hidden = new HashSet<>();
            if (mat.isEmpty(0)) {
                hidden.add("basketHide");
            }
            if (mat.isEmpty(1)) {
                hidden.add("breadHide");
            }
            if (mat.isEmpty(2)) {
                hidden.add("cakeHide");
            }
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            StaticGeoModelRenderer.renderBedrock(model, StaticGeoModelLoader.texture(MODEL), hidden);

        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private void renderFood(TileEntityPicnicMat mat) {
        renderFood(mat, 3, -0.6F, -1.5F, 1.4125F);
        renderFood(mat, 4, 0.15F, -1.2F, 1.4125F);
        renderFood(mat, 5, 0.55F, -1.6F, 1.4125F);
        renderFood(mat, 6, -0.5F, 1.65F, 1.4125F);
        renderFood(mat, 7, 0.375F, 1.575F, 1.4125F);
        renderFood(mat, 8, -0.05F, 1.2F, 1.25F);
    }

    private void renderFood(TileEntityPicnicMat mat, int slot, float fx, float fy, float fz) {
        ItemStack stack = mat.getStackInSlot(slot);
        if (stack == null) {
            return;
        }
        GL11.glPushMatrix();
        try {
            GL11.glRotatef(-90.0F, 1.0F, 0.0F, 0.0F);
            GL11.glTranslatef(fx, fy, fz);
            GL11.glScalef(0.4F, 0.4F, 0.4F);
            renderFixedItem(stack);
            for (int i = 0; i < stack.stackSize / 10; i++) {
                GL11.glTranslated(Math.sin(i) * 0.05D, Math.cos(i) * 0.03D, -0.07D);
                GL11.glRotatef((float) Math.cos(i) * 60.0F, 0.0F, 0.0F, -1.0F);
                renderFixedItem(stack);
            }
        } finally {
            GL11.glPopMatrix();
        }
    }

    private void renderFixedItem(ItemStack stack) {
        var textures = Minecraft.getMinecraft()
            .getTextureManager();
        textures.bindTexture(textures.getResourceLocation(stack.getItemSpriteNumber()));
        var item = stack.getItem();
        int passes = item.getRenderPasses(stack.getItemDamage());
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(-0.5F, -0.5F, 0.03125F);
            for (int pass = 0; pass < passes; pass++) {
                var icon = item.getIcon(stack, pass);
                if (icon == null) continue;
                int rgb = item.getColorFromItemStack(stack, pass);
                GL11.glColor3f((rgb >> 16 & 255) / 255F, (rgb >> 8 & 255) / 255F, (rgb & 255) / 255F);
                ItemRenderer.renderItemIn2D(
                    Tessellator.instance,
                    icon.getMaxU(),
                    icon.getMinV(),
                    icon.getMinU(),
                    icon.getMaxV(),
                    icon.getIconWidth(),
                    icon.getIconHeight(),
                    0.0625F);
            }
        } finally {
            GL11.glPopMatrix();
        }
    }
}
