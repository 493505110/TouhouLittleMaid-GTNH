package com.github.tartaricacid.touhoulittlemaid.client.renderer.item;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.event.world.WorldEvent;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.model.chair.ChairModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderEntityChair;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoModel;
import com.github.tartaricacid.touhoulittlemaid.item.ItemChair;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

// PORT: upstream client/renderer/tileentity/TileEntityItemStackChairRenderer — Forge item rendering.
public class ChairItemRenderer implements IItemRenderer {

    private final RenderEntityChair renderer;
    private final Map<String, EntityChair> previews = new HashMap<>();
    private WorldClient previewWorld;
    private long previewStartTick;

    public ChairItemRenderer(RenderEntityChair renderer) {
        this.renderer = renderer;
    }

    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        if (event.world == this.previewWorld) {
            this.previews.clear();
            this.previewWorld = null;
        }
    }

    @Override
    public boolean handleRenderType(ItemStack item, ItemRenderType type) {
        return (type == ItemRenderType.INVENTORY || type == ItemRenderType.ENTITY
            || type == ItemRenderType.EQUIPPED
            || type == ItemRenderType.EQUIPPED_FIRST_PERSON)
            && ChairModelLoader.getModel(
                ItemChair.getData(item)
                    .getModelId())
                != null;
    }

    @Override
    public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack item, ItemRendererHelper helper) {
        if (type == ItemRenderType.EQUIPPED || type == ItemRenderType.EQUIPPED_FIRST_PERSON) {
            return helper == ItemRendererHelper.EQUIPPED_BLOCK;
        }
        return type == ItemRenderType.ENTITY && !RenderItem.renderInFrame
            && (helper == ItemRendererHelper.ENTITY_ROTATION || helper == ItemRendererHelper.ENTITY_BOBBING);
    }

    @Override
    public void renderItem(ItemRenderType type, ItemStack item, Object... data) {
        String modelId = ItemChair.getData(item)
            .getModelId();
        GeoModel model = ChairModelLoader.getModel(modelId);
        ChairModelLoader.Info info = ChairModelLoader.getInfo(modelId);
        Minecraft client = Minecraft.getMinecraft();
        WorldClient world = client.theWorld;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_TEXTURE_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_CULL_FACE);
            float scale = info.getRenderItemScale();
            if (type == ItemRenderType.INVENTORY) {
                // Apply upstream's 0.5 GUI scale to 14 pixels, leaving room for slot borders.
                scale *= 7.0F;
                GL11.glTranslatef(8.0F, 12.0F, 0.0F);
                GL11.glScalef(scale, -scale, scale);
                GL11.glRotatef(22.5F, 1.0F, 0.0F, 0.0F);
                GL11.glRotatef(22.5F, 0.0F, 1.0F, 0.0F);
            } else if (type == ItemRenderType.EQUIPPED) {
                GL11.glTranslatef(0.5F, 0.5F, 0.5F);
                GL11.glTranslatef(0.0F, -0.5F / 16.0F, -0.5F / 16.0F);
                GL11.glRotatef(45.0F, 1.0F, 0.0F, 0.0F);
                GL11.glRotatef(-115.0F, 0.0F, 1.0F, 0.0F);
                scale *= 0.375F;
                GL11.glScalef(scale, scale, scale);
            } else if (type == ItemRenderType.EQUIPPED_FIRST_PERSON) {
                GL11.glTranslatef(0.5F, 0.5F, 0.5F);
                GL11.glTranslatef(1.75F / 16.0F, 1.75F / 16.0F, 1.75F / 16.0F);
                GL11.glRotatef(-45.0F, 0.0F, 1.0F, 0.0F);
                GL11.glRotatef(30.0F, 0.0F, 0.0F, 1.0F);
                scale *= 0.25F;
                GL11.glScalef(scale, scale, scale);
            } else {
                // Forge has already applied a 0.5 scale for the EntityItem, including inside a frame.
                if (RenderItem.renderInFrame) {
                    GL11.glTranslatef(0.0F, 0.125F, 0.375F);
                    GL11.glRotatef(180.0F, 0.0F, 1.0F, 0.0F);
                    scale *= 0.8F;
                } else {
                    GL11.glTranslatef(0.0F, 0.125F, 0.0F);
                    scale *= 0.75F;
                }
                GL11.glScalef(scale, scale, scale);
            }
            if (world != null) {
                EntityChair preview = getPreview(world, info.getModelId());
                preview.ticksExisted = (int) (world.getTotalWorldTime() - this.previewStartTick);
                this.renderer.renderPreview(preview, client.timer.renderPartialTicks);
            } else {
                GL11.glRotatef(180.0F, 0.0F, 1.0F, 0.0F);
                float modelScale = info.getRenderScale();
                GL11.glScalef(modelScale, modelScale, modelScale);
                StaticGeoModelRenderer.render(model, info.getTexture());
            }
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private EntityChair getPreview(WorldClient world, String modelId) {
        if (this.previewWorld != world) {
            this.previews.clear();
            this.previewWorld = world;
            this.previewStartTick = world.getTotalWorldTime();
        }
        return this.previews.computeIfAbsent(modelId, id -> {
            EntityChair chair = new EntityChair(world);
            chair.setModelId(id);
            return chair;
        });
    }
}
