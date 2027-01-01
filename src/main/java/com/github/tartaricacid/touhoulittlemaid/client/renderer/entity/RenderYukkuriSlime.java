package com.github.tartaricacid.touhoulittlemaid.client.renderer.entity;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelSlime;
import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.client.renderer.entity.RenderMagmaCube;
import net.minecraft.client.renderer.entity.RenderSlime;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.EntityMagmaCube;
import net.minecraft.entity.monster.EntitySlime;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelRenderer;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoModel;

// PORT: upstream EntityYukkuriSlimeRender and EntityMarisaYukkuriSlimeRender — use the native living renderer.
public final class RenderYukkuriSlime extends RenderLiving {

    private final RenderLiving vanilla;
    private final Class<? extends EntitySlime> vanillaType;
    private final YukkuriModel model;
    private final ResourceLocation texture;

    public RenderYukkuriSlime(boolean magma) {
        this(magma, new YukkuriModel(magma ? "marisa_yukkuri" : "reimu_yukkuri"));
    }

    private RenderYukkuriSlime(boolean magma, YukkuriModel model) {
        super(model, 0.25F);
        this.vanilla = magma ? new RenderMagmaCube() : new RenderSlime(new ModelSlime(16), new ModelSlime(0), 0.25F);
        this.vanillaType = magma ? EntityMagmaCube.class : EntitySlime.class;
        this.model = model;
        this.texture = new ResourceLocation(TouhouLittleMaid.MOD_ID, "textures/bedrock/entity/" + model.name + ".png");
    }

    @Override
    public void doRender(EntityLiving entity, double x, double y, double z, float yaw, float partialTicks) {
        if (entity instanceof EntitySlime slime) {
            this.shadowSize = 0.25F * slime.getSlimeSize();
        }
        if (entity.getClass() == this.vanillaType && this.model.getGeometry() != null) {
            super.doRender(entity, x, y, z, yaw, partialTicks);
        } else {
            this.vanilla.setRenderManager(this.renderManager);
            this.vanilla.doRender(entity, x, y, z, yaw, partialTicks);
        }
    }

    @Override
    protected void preRenderCallback(EntityLivingBase entity, float partialTicks) {
        EntitySlime slime = (EntitySlime) entity;
        float size = slime.getSlimeSize();
        float squish = slime.prevSquishFactor + (slime.squishFactor - slime.prevSquishFactor) * partialTicks;
        float scale = 1.0F / (1.0F + squish / (size * 0.5F + 1.0F));
        GL11.glScalef(scale * size, size / scale, scale * size);
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return this.texture;
    }

    private static final class YukkuriModel extends ModelBase {

        private final String name;
        private final ResourceLocation location;

        private YukkuriModel(String name) {
            this.name = name;
            this.location = new ResourceLocation(TouhouLittleMaid.MOD_ID, "models/bedrock/entity/" + name + ".json");
        }

        private GeoModel getGeometry() {
            return StaticGeoModelLoader.get(this.location);
        }

        @Override
        public void render(Entity entity, float limbSwing, float limbAmount, float age, float yaw, float pitch,
            float scale) {
            GL11.glPushMatrix();
            GL11.glPushAttrib(GL11.GL_LIGHTING_BIT);
            try {
                // Reverse RendererLivingEntity's ModelBase origin and axis inversion.
                GL11.glTranslatef(0.0F, 1.5078125F, 0.0F);
                GL11.glScalef(-1.0F, -1.0F, 1.0F);
                GL11.glDisable(GL11.GL_LIGHTING);
                StaticGeoModelRenderer.renderBoundWithCurrentColor(getGeometry());
            } finally {
                GL11.glPopAttrib();
                GL11.glPopMatrix();
            }
        }
    }
}
