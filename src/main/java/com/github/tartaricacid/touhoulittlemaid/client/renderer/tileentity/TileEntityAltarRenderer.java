package com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelRenderer;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoModel;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityAltar;

/**
 * PORT: upstream {@code TileEntityAltarRenderer}. Only the clicked cell (the
 * render core) draws the whole altar model; cells with an item spin it above
 * the pillar. `getRenderBoundingBox` on the tile entity keeps the model from
 * being culled while the camera is outside the core block.
 */
public class TileEntityAltarRenderer extends TileEntitySpecialRenderer {

    private static final String MODEL = "altar";

    private EntityItem dummy;

    @Override
    public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float partialTicks) {
        if (!(tile instanceof TileEntityAltar)) {
            return;
        }
        TileEntityAltar altar = (TileEntityAltar) tile;
        if (altar.isRender()) {
            renderAltarModel(altar, x, y, z);
        }
        if (altar.isCanPlaceItem() && altar.getStorageItem() != null) {
            renderStorageItem(altar, x, y, z);
        }
    }

    private void renderAltarModel(TileEntityAltar altar, double x, double y, double z) {
        GeoModel model = StaticGeoModelLoader.get(MODEL);
        if (model == null) {
            return;
        }
        GL11.glPushMatrix();
        try {
            GL11.glTranslated(x, y, z);
            translatePose(altar.getDirection());
            GL11.glRotatef(180.0F, 0.0F, 0.0F, 1.0F);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            GL11.glDisable(GL11.GL_CULL_FACE);
            StaticGeoModelRenderer.renderBedrock(model, StaticGeoModelLoader.texture(MODEL));
            GL11.glEnable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_LIGHTING);
        } finally {
            GL11.glPopMatrix();
        }
    }

    private void renderStorageItem(TileEntityAltar altar, double x, double y, double z) {
        long seed = (long) altar.xCoord * 1000L + (long) altar.yCoord * 100L + altar.zCoord;
        double time = (System.currentTimeMillis() + seed) % 3600.0D;
        GL11.glPushMatrix();
        try {
            GL11.glTranslated(x + 0.5D, y + 1.25D + Math.sin(time / 1800.0D * Math.PI) * 0.1D, z + 0.5D);
            GL11.glRotatef((float) time / 10.0F, 0.0F, 1.0F, 0.0F);
            // Upstream renders with ItemDisplayContext.GROUND, which is about
            // twice the size of a 1.7.10 dropped item.
            GL11.glScalef(2.0F, 2.0F, 2.0F);
            renderSingleItem(altar.getStorageItem());
        } finally {
            GL11.glPopMatrix();
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    private void renderSingleItem(ItemStack stack) {
        if (Minecraft.getMinecraft().theWorld == null) {
            return;
        }
        ItemStack single = stack.copy();
        single.stackSize = 1;
        if (this.dummy == null || this.dummy.worldObj != Minecraft.getMinecraft().theWorld) {
            this.dummy = new EntityItem(Minecraft.getMinecraft().theWorld, 0.0D, 0.0D, 0.0D, single);
        }
        this.dummy.setEntityItemStack(single);
        this.dummy.hoverStart = 0.0F;
        this.dummy.age = 0;
        RenderManager.instance.getEntityRenderObject(this.dummy)
            .doRender(this.dummy, 0.0D, 0.0D, 0.0D, 0.0F, 0.0F);
    }

    private void translatePose(int direction) {
        if (direction == ForgeDirection.SOUTH.ordinal()) {
            GL11.glTranslatef(1.0F, -1.5F, -3.0F);
            GL11.glRotatef(180.0F, 0.0F, 1.0F, 0.0F);
        } else if (direction == ForgeDirection.EAST.ordinal()) {
            GL11.glTranslatef(-3.0F, -1.5F, 0.0F);
            GL11.glRotatef(270.0F, 0.0F, 1.0F, 0.0F);
        } else if (direction == ForgeDirection.WEST.ordinal()) {
            GL11.glTranslatef(4.0F, -1.5F, 1.0F);
            GL11.glRotatef(90.0F, 0.0F, 1.0F, 0.0F);
        } else {
            GL11.glTranslatef(0.0F, -1.5F, 4.0F);
        }
    }
}
