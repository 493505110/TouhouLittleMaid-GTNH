package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.client.MinecraftForgeClient;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.client.renderer.item.ItemEntityPlaceholderRenderer;
import com.github.tartaricacid.touhoulittlemaid.item.ItemEntityPlaceholder;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** MIT. Native client checks for recipe-specific altar placeholder names and icons. */
final class MaidEntityPlaceholderSmoke {

    private static final String[] RECIPES = { "spawn_box", "spawn_lightning_bolt", "reborn_maid" };
    private static final int SIZE = 96;
    private int ticks;
    private boolean done;

    void tick(Minecraft mc) {
        if (this.done) return;
        try {
            if (++this.ticks == 1) verify(mc);
            this.done = true;
        } catch (Throwable failure) {
            failure.printStackTrace();
            throw new AssertionError("AUD-136 item-placeholder smoke failed", failure);
        }
    }

    private void verify(Minecraft mc) throws Exception {
        require(OpenGlHelper.isFramebufferEnabled(), "framebuffer available for actual icon rendering");
        ItemEntityPlaceholder item = (ItemEntityPlaceholder) ModItems.ENTITY_PLACEHOLDER;
        ItemEntityPlaceholderRenderer renderer = (ItemEntityPlaceholderRenderer) MinecraftForgeClient
            .getItemRenderer(new ItemStack(item), IItemRenderer.ItemRenderType.INVENTORY);
        require(renderer != null, "Forge registers recipe-specific placeholder renderer");
        for (String id : RECIPES) {
            ItemStack stack = new ItemStack(item);
            ItemEntityPlaceholder.setRecipeId(stack, id);
            String key = ItemEntityPlaceholder.getRecipeNameTranslationKey(id);
            require(
                key != null && !StatCollector.translateToLocal(key)
                    .equals(key),
                "translated recipe name " + id);
            require(
                renderer.getSelectedIconName(stack)
                    .equals("touhou_little_maid:" + id),
                "dynamic recipe selects its basename icon " + id);
            require(
                !renderer.getAtlasIcon(stack)
                    .getIconName()
                    .equals("missingno"),
                "recipe icon exists in the real item atlas " + id);
        }

        ItemStack unknown = new ItemStack(item);
        ItemEntityPlaceholder.setRecipeId(unknown, "unregistered_namespace:folder/unknown_output");
        require(
            renderer.getSelectedIconName(unknown)
                .equals("touhou_little_maid:entity_placeholder"),
            "unknown recipe and absent resource use generic icon");
        require(
            ItemEntityPlaceholder.getRecipeNameTranslationKey("addon:folder/custom_output")
                .equals("jei.addon.altar_craft.custom_output.result"),
            "nested addon recipe IDs resolve dynamically without a built-in lookup");
        require(
            ItemEntityPlaceholder.getRecipeNameTranslationKey("bad:") == null,
            "malformed recipe ID falls back safely");

        verifyGeneratedModelSelection();
        verifyAnimatedResource(mc, "spawn_box");
        verifyAnimatedResource(mc, "reborn_maid");
        verifyRenderedPixels(mc, renderer, item);

        int revision = renderer.getAtlasReloadRevision();
        mc.refreshResources();
        require(renderer.getAtlasReloadRevision() > revision, "resource reload rebuilds recipe atlas registrations");
        for (String id : RECIPES) {
            ItemStack stack = new ItemStack(item);
            ItemEntityPlaceholder.setRecipeId(stack, id);
            require(
                renderer.getAtlasIcon(stack)
                    .getIconName()
                    .equals("touhou_little_maid:" + id),
                "recipe icon remains registered after resource reload " + id);
        }
        verifyRenderedPixels(mc, renderer, item);
        System.out.println(
            "MAID_ENTITY_PLACEHOLDER_PASS recipes=3 names=true atlas=true model-precedence=true fallback=true"
                + " animated=2 render=true reload=true");
    }

    private static void verifyGeneratedModelSelection() {
        JsonParser parser = new JsonParser();
        JsonObject model = parser
            .parse("{\"parent\":\"item/generated\",\"textures\":{\"layer0\":\"addon:item/nested/output\"}}")
            .getAsJsonObject();
        require(
            ItemEntityPlaceholderRenderer.generatedModelIcon(model)
                .equals("addon:nested/output"),
            "generated model layer0 takes precedence and retains the nested texture path");
        JsonObject blockModel = parser
            .parse("{\"parent\":\"item/cube_all\",\"textures\":{\"layer0\":\"addon:item/output\"}}")
            .getAsJsonObject();
        require(
            ItemEntityPlaceholderRenderer.generatedModelIcon(blockModel) == null,
            "non-generated models proceed to recipe texture fallback");
    }

    private static void verifyAnimatedResource(Minecraft mc, String id) throws Exception {
        ResourceLocation metadata = new ResourceLocation("touhou_little_maid", "textures/items/" + id + ".png.mcmeta");
        try (InputStream input = mc.getResourceManager()
            .getResource(metadata)
            .getInputStream()) {
            JsonObject root = new JsonParser().parse(new String(input.readAllBytes(), StandardCharsets.UTF_8))
                .getAsJsonObject();
            require(root.getAsJsonObject("animation") != null, "animated icon metadata retained " + id);
            require(
                root.getAsJsonObject("animation")
                    .get("frametime")
                    .getAsInt() == 2,
                "upstream two-tick animation timing retained " + id);
        }
        ResourceLocation texture = new ResourceLocation("touhou_little_maid", "textures/items/" + id + ".png");
        try (InputStream input = mc.getResourceManager()
            .getResource(texture)
            .getInputStream()) {
            BufferedImage image = ImageIO.read(input);
            require(image.getHeight() > image.getWidth(), "stacked animation frames retained " + id);
            require(image.getHeight() % image.getWidth() == 0, "animation frame geometry is valid " + id);
        }
    }

    private static void verifyRenderedPixels(Minecraft mc, ItemEntityPlaceholderRenderer renderer,
        ItemEntityPlaceholder item) throws Exception {
        int matrixMode = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        Framebuffer framebuffer = new Framebuffer(SIZE, SIZE, true);
        try {
            framebuffer.setFramebufferColor(0.1F, 0.2F, 0.3F, 1);
            framebuffer.framebufferClear();
            framebuffer.bindFramebuffer(true);
            GL11.glMatrixMode(GL11.GL_PROJECTION);
            GL11.glLoadIdentity();
            GL11.glOrtho(0, SIZE, SIZE, 0, -1000, 1000);
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            GL11.glLoadIdentity();
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            for (int i = 0; i < RECIPES.length; i++) {
                ItemStack stack = new ItemStack(item);
                ItemEntityPlaceholder.setRecipeId(stack, RECIPES[i]);
                mc.getTextureManager()
                    .bindTexture(TextureMap.locationItemsTexture);
                GL11.glPushMatrix();
                GL11.glTranslatef(8 + i * 28, 8, 0);
                GL11.glScalef(1.5F, 1.5F, 1.0F);
                renderer.renderItem(IItemRenderer.ItemRenderType.INVENTORY, stack, new RenderBlocks());
                GL11.glPopMatrix();
            }
            require(GL11.glGetError() == GL11.GL_NO_ERROR, "placeholder inventory rendering has valid GL state");
            ByteBuffer pixels = BufferUtils.createByteBuffer(SIZE * SIZE * 4);
            GL11.glReadPixels(0, 0, SIZE, SIZE, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
            int foreground = 0;
            for (int pixel = 0; pixel < SIZE * SIZE; pixel++) {
                int offset = pixel * 4;
                int red = Byte.toUnsignedInt(pixels.get(offset));
                int green = Byte.toUnsignedInt(pixels.get(offset + 1));
                int blue = Byte.toUnsignedInt(pixels.get(offset + 2));
                if (Math.abs(red - 26) + Math.abs(green - 51) + Math.abs(blue - 77) > 20) foreground++;
            }
            require(foreground > 80, "actual item atlas draw produces visible recipe icon pixels");
            mc.getFramebuffer()
                .bindFramebuffer(true);
        } finally {
            framebuffer.deleteFramebuffer();
            mc.getFramebuffer()
                .bindFramebuffer(true);
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            GL11.glPopMatrix();
            GL11.glMatrixMode(GL11.GL_PROJECTION);
            GL11.glPopMatrix();
            GL11.glMatrixMode(matrixMode);
            GL11.glPopAttrib();
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
