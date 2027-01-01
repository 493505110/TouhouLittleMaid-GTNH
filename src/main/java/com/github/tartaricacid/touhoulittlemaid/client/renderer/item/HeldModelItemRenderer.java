package com.github.tartaricacid.touhoulittlemaid.client.renderer.item;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.IResourceManagerReloadListener;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.IItemRenderer;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.gtnewhorizon.gtnhlib.client.model.BakeData;
import com.gtnewhorizon.gtnhlib.client.model.ItemContext;
import com.gtnewhorizon.gtnhlib.client.model.baked.BakedModel;
import com.gtnewhorizon.gtnhlib.client.model.loading.ModelDeserializer.Position;
import com.gtnewhorizon.gtnhlib.client.model.loading.ModelRegistry;
import com.gtnewhorizon.gtnhlib.client.model.loading.ResourceLoc.ModelLoc;
import com.gtnewhorizon.gtnhlib.client.renderer.TessellatorManager;
import com.gtnewhorizon.gtnhlib.client.renderer.cel.model.quad.ModelQuadView;
import com.gtnewhorizon.gtnhlib.client.renderer.cel.model.quad.properties.ModelQuadFacing;

// PORT: upstream datagen/ItemModelGenerator — select the upstream display model with Forge IItemRenderer.
public final class HeldModelItemRenderer implements IItemRenderer, IResourceManagerReloadListener {

    private final ModelLoc modelLocation;
    private final GeoBlockItemRenderer flatIcon;
    private final ItemContext context = new ItemContext();
    private BakedModel model;

    public HeldModelItemRenderer(String name, GeoBlockItemRenderer flatIcon) {
        this.modelLocation = new ModelLoc(TouhouLittleMaid.MOD_ID, "item/" + name + "_in_hand");
        this.flatIcon = flatIcon;
    }

    @Override
    public void onResourceManagerReload(IResourceManager resources) {
        this.model = null;
    }

    @Override
    public boolean handleRenderType(ItemStack stack, ItemRenderType type) {
        return switch (type) {
            case EQUIPPED, EQUIPPED_FIRST_PERSON -> true;
            case ENTITY -> !RenderItem.renderInFrame || flatIcon != null;
            case INVENTORY -> flatIcon != null;
            default -> false;
        };
    }

    @Override
    public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack stack, ItemRendererHelper helper) {
        return switch (helper) {
            case EQUIPPED_BLOCK -> true;
            case ENTITY_ROTATION, ENTITY_BOBBING -> !RenderItem.renderInFrame;
            default -> false;
        };
    }

    @Override
    public void renderItem(ItemRenderType type, ItemStack stack, Object... data) {
        if (type == ItemRenderType.INVENTORY || type == ItemRenderType.ENTITY && RenderItem.renderInFrame) {
            if (flatIcon != null) {
                flatIcon.renderItem(type, stack, data);
            }
            return;
        }

        Position display = switch (type) {
            case EQUIPPED_FIRST_PERSON -> Position.FIRSTPERSON_RIGHTHAND;
            case EQUIPPED -> Position.THIRDPERSON_RIGHTHAND;
            default -> Position.GROUND;
        };
        GL11.glPushMatrix();
        try {
            // Forge offsets equipped block-style renderers by half a block.
            if (type != ItemRenderType.ENTITY) {
                GL11.glTranslatef(0.5F, 0.5F, 0.5F);
            }
            renderModel(stack, display);
        } finally {
            GL11.glPopMatrix();
        }
    }

    public void renderInMaidHand(ItemStack stack, boolean leftHand) {
        renderModel(stack, leftHand ? Position.THIRDPERSON_LEFTHAND : Position.THIRDPERSON_RIGHTHAND);
    }

    private void renderModel(ItemStack stack, Position display) {
        if (model == null) {
            model = ModelRegistry.getJSONModel(modelLocation)
                .bake(BakeData.IDENTITY);
        }
        context.stack = stack;
        var transform = model.getDisplay(display, context);
        var rotation = transform.rotation();
        var translation = transform.translation();
        var scale = transform.scale();
        boolean left = display == Position.THIRDPERSON_LEFTHAND || display == Position.FIRSTPERSON_LEFTHAND;
        float mirror = left ? -1.0F : 1.0F;

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_TEXTURE_BIT | GL11.GL_COLOR_BUFFER_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(mirror * translation.x / 16, translation.y / 16, translation.z / 16);
            GL11.glRotatef(rotation.x, 1, 0, 0);
            GL11.glRotatef(mirror * rotation.y, 0, 1, 0);
            GL11.glRotatef(mirror * rotation.z, 0, 0, 1);
            GL11.glScalef(scale.x, scale.y, scale.z);
            GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glEnable(GL11.GL_NORMALIZE);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glColor4f(1, 1, 1, 1);
            Minecraft.getMinecraft()
                .getTextureManager()
                .bindTexture(TextureMap.locationBlocksTexture);

            Tessellator tessellator = TessellatorManager.get();
            tessellator.startDrawingQuads();
            for (ModelQuadFacing face : ModelQuadFacing.VALUES) {
                context.quadFacing = face;
                for (ModelQuadView quad : model.getQuads(context)) {
                    ModelQuadFacing normal = quad.getLightFace();
                    tessellator.setNormal(normal.getStepX(), normal.getStepY(), normal.getStepZ());
                    for (int vertex = 0; vertex < quad.getVertexCount(); ++vertex) {
                        tessellator.addVertexWithUV(
                            quad.getX(vertex),
                            quad.getY(vertex),
                            quad.getZ(vertex),
                            quad.getTexU(vertex),
                            quad.getTexV(vertex));
                    }
                }
            }
            tessellator.draw();
        } finally {
            context.stack = null;
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }
}
