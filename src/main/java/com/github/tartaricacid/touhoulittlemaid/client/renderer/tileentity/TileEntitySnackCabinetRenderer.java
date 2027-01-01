package com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity;

import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.block.BlockSnackCabinet;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelRenderer;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoModel;

/**
 * PORT: upstream {@code TileEntitySnackCabinetRenderer}. The upstream model
 * toggles {@code full}/{@code half} parts based on the block above; without
 * that BlockState property the port derives the visibility from the world.
 */
public class TileEntitySnackCabinetRenderer extends TileEntitySpecialRenderer {

    @Override
    public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float partialTicks) {
        GeoModel model = StaticGeoModelLoader.get("snack_cabinet");
        if (model == null) {
            return;
        }
        int meta = tile.getBlockMetadata() & 3;
        int type = BlockSnackCabinet.getTopType(tile.getWorldObj(), tile.xCoord, tile.yCoord, tile.zCoord);
        java.util.Set<String> hidden = type == BlockSnackCabinet.TYPE_FULL ? java.util.Collections.singleton("half")
            : type == BlockSnackCabinet.TYPE_HALF ? java.util.Collections.singleton("full")
                : java.util.Set.of("full", "half");
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();
        GL11.glTranslated(x, y, z);
        GL11.glTranslatef(0.5F, 1.5F, 0.5F);
        GL11.glRotatef(180.0F, 0.0F, 0.0F, 1.0F);
        GL11.glRotatef(180.0F - meta * 90.0F, 0.0F, 1.0F, 0.0F);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
        GL11.glDisable(GL11.GL_CULL_FACE);
        StaticGeoModelRenderer.renderBedrock(model, StaticGeoModelLoader.texture("snack_cabinet"), hidden);
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glPopMatrix();
        GL11.glPopAttrib();
    }
}
