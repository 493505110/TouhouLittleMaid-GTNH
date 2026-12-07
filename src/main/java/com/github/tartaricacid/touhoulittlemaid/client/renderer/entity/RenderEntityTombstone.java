package com.github.tartaricacid.touhoulittlemaid.client.renderer.entity;

import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelRenderer;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityTombstone;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoModel;

/**
 * PORT: upstream {@code EntityTombstoneRenderer}. Texture picking follows the
 * 1.7.10 dimension id instead of the dimension key (nether -1, end 1, Twilight
 * Forest 7); the Aether variant is unused because GTNH does not ship it.
 */
public class RenderEntityTombstone extends Render {

    private static final ResourceLocation MODEL = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "models/bedrock/entity/tombstone.json");
    private static final ResourceLocation OVERWORLD_TEXTURE = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/bedrock/entity/tombstone/tombstone_overworld.png");
    private static final ResourceLocation NETHER_TEXTURE = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/bedrock/entity/tombstone/tombstone_the_nether.png");
    private static final ResourceLocation END_TEXTURE = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/bedrock/entity/tombstone/tombstone_the_end.png");
    private static final ResourceLocation TWILIGHT_TEXTURE = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/bedrock/entity/tombstone/tombstone_twilight_forest.png");

    private static final int NETHER_DIMENSION = -1;
    private static final int END_DIMENSION = 1;
    private static final int TWILIGHT_FOREST_DIMENSION = 7;
    private static final int NAME_SHOW_DISTANCE = 64;

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
        if (!(entity instanceof EntityTombstone)) {
            return;
        }
        EntityTombstone tombstone = (EntityTombstone) entity;
        GeoModel model = StaticGeoModelLoader.get(MODEL);
        if (model != null) {
            GL11.glPushMatrix();
            try {
                GL11.glTranslated(x, y, z);
                GL11.glScalef(-1.0F, -1.0F, 1.0F);
                GL11.glTranslated(0.0D, -1.501D, 0.0D);
                GL11.glDisable(GL11.GL_LIGHTING);
                GL11.glEnable(GL11.GL_ALPHA_TEST);
                GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
                GL11.glDisable(GL11.GL_CULL_FACE);
                StaticGeoModelRenderer.renderBedrock(model, textureFor(tombstone.worldObj.provider.dimensionId));
                GL11.glEnable(GL11.GL_CULL_FACE);
                GL11.glEnable(GL11.GL_LIGHTING);
            } finally {
                GL11.glPopMatrix();
            }
        }
        String name = tombstone.getMaidName();
        if (name != null && !name.isEmpty()) {
            // PORT: upstream EntityTombstoneRenderer#renderNameTag uses absolute offsets;
            // Render#func_147906_a adds height + 0.5 before drawing the legacy label.
            double labelY = y - tombstone.height - 0.5D;
            String title = EnumChatFormatting.GOLD.toString() + EnumChatFormatting.UNDERLINE
                + StatCollector.translateToLocal("entity.touhou_little_maid.tombstone.display");
            this.func_147906_a(entity, title, x, labelY + 1.6D, z, NAME_SHOW_DISTANCE);
            this.func_147906_a(entity, name, x, labelY + 1.85D, z, NAME_SHOW_DISTANCE);
        }
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return textureFor(entity.worldObj.provider.dimensionId);
    }

    private ResourceLocation textureFor(int dimensionId) {
        if (dimensionId == NETHER_DIMENSION) {
            return NETHER_TEXTURE;
        }
        if (dimensionId == END_DIMENSION) {
            return END_TEXTURE;
        }
        if (dimensionId == TWILIGHT_FOREST_DIMENSION) {
            return TWILIGHT_TEXTURE;
        }
        return OVERWORLD_TEXTURE;
    }
}
