package com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.entity.item.EntityItem;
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
 * dropped items through {@link RenderItem}.
 */
public class TileEntityPicnicMatRenderer extends TileEntitySpecialRenderer {

    private static final String MODEL = "picnic_mat";

    private EntityItem dummy;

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

        GL11.glPushMatrix();
        try {
            GL11.glTranslated(x, y, z);
            GL11.glTranslatef(0.5F, 1.5F, 0.5F);
            GL11.glRotatef(180.0F, 0.0F, 0.0F, 1.0F);
            GL11.glRotatef(180.0F - facing * 90.0F, 0.0F, 1.0F, 0.0F);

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

            GL11.glEnable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_LIGHTING);
        } finally {
            GL11.glPopMatrix();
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
            renderSingleItem(stack, 0);
            // Upstream fakes a pile: one extra item per ten in the stack.
            int pile = Math.min(stack.stackSize / 10, 5);
            for (int i = 0; i < pile; i++) {
                GL11.glPushMatrix();
                try {
                    GL11.glTranslatef((float) Math.sin(i) * 0.05F, (float) Math.cos(i) * 0.03F, -0.07F);
                    GL11.glRotatef((float) Math.cos(i) * 60.0F, 0.0F, 0.0F, 1.0F);
                    renderSingleItem(stack, i + 1);
                } finally {
                    GL11.glPopMatrix();
                }
            }
        } finally {
            GL11.glPopMatrix();
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    private void renderSingleItem(ItemStack stack, int variant) {
        if (Minecraft.getMinecraft().theWorld == null) {
            return;
        }
        ItemStack single = stack.copy();
        single.stackSize = 1;
        if (this.dummy == null || this.dummy.worldObj != Minecraft.getMinecraft().theWorld) {
            this.dummy = new EntityItem(Minecraft.getMinecraft().theWorld, 0.0D, 0.0D, 0.0D, single);
        }
        this.dummy.setEntityItemStack(single);
        this.dummy.hoverStart = variant * 0.7F;
        this.dummy.age = variant * 9;
        RenderManager.instance.getEntityRenderObject(this.dummy)
            .doRender(this.dummy, 0.0D, 0.0D, 0.0D, 0.0F, 0.0F);
    }
}
