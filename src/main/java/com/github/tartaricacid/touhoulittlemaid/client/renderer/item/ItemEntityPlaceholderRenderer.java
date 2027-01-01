package com.github.tartaricacid.touhoulittlemaid.client.renderer.item;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.IResourceManagerReloadListener;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.client.event.TextureStitchEvent;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.crafting.AltarRecipe;
import com.github.tartaricacid.touhoulittlemaid.crafting.AltarRecipes;
import com.github.tartaricacid.touhoulittlemaid.item.ItemEntityPlaceholder;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * PORT: upstream ItemEntityPlaceholder's generated item-model / texture selection.
 * 1.7.10 has no item-model baking pipeline, so generated models are rendered as
 * their atlas icon while preserving stack-specific recipe selection.
 */
public final class ItemEntityPlaceholderRenderer implements IItemRenderer, IResourceManagerReloadListener {

    private static final Logger LOGGER = LogManager.getLogger(TouhouLittleMaid.MOD_ID + ".placeholder_renderer");
    private static final String FALLBACK_ICON = TouhouLittleMaid.MOD_ID + ":entity_placeholder";
    private static final String ITEM_ATLAS_TEXTURES = "textures/items/";

    private final Map<String, String> recipeIcons = new HashMap<>();
    private TextureMap itemAtlas;
    private int atlasReloadRevision;

    @Override
    public void onResourceManagerReload(IResourceManager resourceManager) {
        this.itemAtlas = null;
    }

    public int getAtlasReloadRevision() {
        return this.atlasReloadRevision;
    }

    public String getSelectedIconName(ItemStack stack) {
        String iconName = this.recipeIcons.get(ItemEntityPlaceholder.getRecipeId(stack));
        return iconName == null ? FALLBACK_ICON : iconName;
    }

    public IIcon getAtlasIcon(ItemStack stack) {
        return iconFor(stack);
    }

    @cpw.mods.fml.common.eventhandler.SubscribeEvent
    public void onTextureStitchPre(TextureStitchEvent.Pre event) {
        if (event.map.getTextureType() != 1) {
            return;
        }
        IResourceManager resources = Minecraft.getMinecraft()
            .getResourceManager();
        this.itemAtlas = event.map;
        ++this.atlasReloadRevision;
        this.recipeIcons.clear();
        event.map.registerIcon(FALLBACK_ICON);
        for (AltarRecipe recipe : AltarRecipes.getRecipes()) {
            if (recipe.isItemCraft()) {
                continue;
            }
            String id = recipe.getId();
            String icon = generatedModelIcon(resources, id);
            if (icon == null || !hasIconTexture(resources, icon)) {
                icon = ItemEntityPlaceholder.getRecipeIconName(id);
            }
            if (icon == null || !hasIconTexture(resources, icon)) {
                icon = FALLBACK_ICON;
            }
            event.map.registerIcon(icon);
            this.recipeIcons.put(id, icon);
        }
    }

    @Override
    public boolean handleRenderType(ItemStack stack, ItemRenderType type) {
        return type != ItemRenderType.FIRST_PERSON_MAP;
    }

    @Override
    public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack stack, ItemRendererHelper helper) {
        return helper == ItemRendererHelper.ENTITY_ROTATION || helper == ItemRendererHelper.ENTITY_BOBBING;
    }

    @Override
    public void renderItem(ItemRenderType type, ItemStack stack, Object... data) {
        IIcon icon = iconFor(stack);
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_COLOR_BUFFER_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            Minecraft.getMinecraft()
                .getTextureManager()
                .bindTexture(TextureMap.locationItemsTexture);
            drawIcon(type, icon);
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private IIcon iconFor(ItemStack stack) {
        String iconName = getSelectedIconName(stack);
        TextureMap atlas = this.itemAtlas;
        if (atlas == null) {
            Object texture = Minecraft.getMinecraft()
                .getTextureManager()
                .getTexture(TextureMap.locationItemsTexture);
            if (texture instanceof TextureMap map) {
                atlas = map;
                this.itemAtlas = map;
            }
        }
        return atlas == null ? ((ItemEntityPlaceholder) ModItems.ENTITY_PLACEHOLDER).getFallbackIcon()
            : atlas.getAtlasSprite(iconName);
    }

    private static void drawIcon(ItemRenderType type, IIcon icon) {
        Tessellator tessellator = Tessellator.instance;
        double minU = icon.getMinU();
        double maxU = icon.getMaxU();
        double minV = icon.getMinV();
        double maxV = icon.getMaxV();
        tessellator.startDrawingQuads();
        if (type == ItemRenderType.INVENTORY) {
            tessellator.addVertexWithUV(0.0D, 16.0D, 0.0D, minU, maxV);
            tessellator.addVertexWithUV(16.0D, 16.0D, 0.0D, maxU, maxV);
            tessellator.addVertexWithUV(16.0D, 0.0D, 0.0D, maxU, minV);
            tessellator.addVertexWithUV(0.0D, 0.0D, 0.0D, minU, minV);
        } else {
            tessellator.addVertexWithUV(-0.5D, 1.5D, 0.0D, minU, minV);
            tessellator.addVertexWithUV(0.5D, 1.5D, 0.0D, maxU, minV);
            tessellator.addVertexWithUV(0.5D, -0.5D, 0.0D, maxU, maxV);
            tessellator.addVertexWithUV(-0.5D, -0.5D, 0.0D, minU, maxV);
        }
        tessellator.draw();
    }

    private static String generatedModelIcon(IResourceManager resources, String recipeId) {
        String baseIcon = ItemEntityPlaceholder.getRecipeIconName(recipeId);
        if (baseIcon == null) {
            return null;
        }
        int separator = baseIcon.indexOf(':');
        String namespace = baseIcon.substring(0, separator);
        String basename = baseIcon.substring(separator + 1);
        ResourceLocation model = new ResourceLocation(namespace, "models/item/" + basename + ".json");
        try {
            IResource resource = resources.getResource(model);
            try (InputStreamReader reader = new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8)) {
                return generatedModelIcon(
                    new JsonParser().parse(reader)
                        .getAsJsonObject());
            }
        } catch (IOException | RuntimeException exception) {
            return null;
        }
    }

    public static String generatedModelIcon(JsonObject json) {
        if (!isGeneratedParent(json)) {
            return null;
        }
        JsonObject textures = json.getAsJsonObject("textures");
        if (textures == null || !textures.has("layer0")) {
            return null;
        }
        return normalizeTextureName(
            textures.get("layer0")
                .getAsString());
    }

    private static boolean isGeneratedParent(JsonObject json) {
        if (!json.has("parent")) {
            return false;
        }
        String parent = json.get("parent")
            .getAsString();
        return parent.equals("item/generated") || parent.equals("minecraft:item/generated");
    }

    private static String normalizeTextureName(String texture) {
        try {
            ResourceLocation location = new ResourceLocation(texture);
            String path = location.getResourcePath();
            for (String prefix : new String[] { "textures/items/", "textures/item/", "items/", "item/" }) {
                if (path.startsWith(prefix)) {
                    path = path.substring(prefix.length());
                    break;
                }
            }
            if (path.isEmpty() || path.endsWith(".png")) {
                return null;
            }
            return location.getResourceDomain() + ":" + path;
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private static boolean hasIconTexture(IResourceManager resources, String iconName) {
        if (iconName == null) {
            return false;
        }
        try {
            ResourceLocation icon = new ResourceLocation(iconName);
            resources.getResource(
                new ResourceLocation(icon.getResourceDomain(), ITEM_ATLAS_TEXTURES + icon.getResourcePath() + ".png"));
            return true;
        } catch (IOException | RuntimeException exception) {
            return false;
        }
    }
}
