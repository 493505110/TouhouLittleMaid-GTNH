// MIT. Native GPU regression for model-pack garage-kit inventory rendering.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.inventory.GuiContainerCreative;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.client.MinecraftForgeClient;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.MaidPreviewRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelEntry;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.item.ItemGarageKit;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

import codechicken.nei.ItemStackSet;
import codechicken.nei.guihook.GuiContainerManager;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
@Mod(
    modid = "tlm_garage_kit_render_smoke",
    name = "Maid garage-kit render smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidGarageKitRenderSmoke {

    private static final String[] MODELS = { "geckolib:zhiban", "geckolib:zhiban_new_year", "geckolib:winefox",
        "geckolib:winefox_matured", "touhou_little_maid:hakurei_reimu" };
    private static final int CELL_WIDTH = 320;
    private static final int CELL_HEIGHT = 240;
    private static final String[] COLUMNS = { "custom renderer", "interleaved custom", "vanilla RenderItem",
        "NEI after variants", "NEI repeated" };
    private static final int WIDTH = CELL_WIDTH * COLUMNS.length;
    private static final int HEIGHT = CELL_HEIGHT * MODELS.length;
    private final RenderBlocks renderBlocks = new RenderBlocks();
    private final RenderItem renderItem = new RenderItem();
    private int ticks;
    private int worldFrames;
    private int creativeFrames;
    private int checks;
    private int variantFrames;
    private boolean galleryDone;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            ++this.ticks;
            mc.gameSettings.pauseOnLostFocus = false;
            mc.gameSettings.limitFramerate = 120;
            mc.gameSettings.renderDistanceChunks = 3;
            if (this.ticks == 40) mc.launchIntegratedServer(
                "GarageKitRender-" + System.currentTimeMillis(),
                "Garage-kit render regression",
                new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            require(this.ticks < 12000, "native client bootstrap timeout");
        } catch (Throwable failure) {
            fail(mc, failure);
        }
    }

    @SubscribeEvent
    public void render(TickEvent.RenderTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null || mc.thePlayer == null) return;
        if (++this.worldFrames < 20 || mc.thePlayer.ticksExisted < 10) return;
        try {
            if (!this.galleryDone) {
                sweepNeiVariants(mc);
                gallery(mc);
                nestedNewYear(mc);
                this.galleryDone = true;
                openCreativeInventory(mc);
                return;
            }
            require(mc.currentScreen instanceof GuiContainerCreative, "creative garage-kit inventory remains open");
            if (++this.creativeFrames < 20) return;
            ScreenShotHelper.saveScreenshot(
                mc.mcDataDir,
                "garage-kit-creative.png",
                mc.displayWidth,
                mc.displayHeight,
                mc.getFramebuffer());
            System.out.println(
                "MAID_GARAGE_KIT_RENDER_PASS checks=" + this.checks
                    + " models="
                    + MODELS.length
                    + " nativeFrames="
                    + COLUMNS.length * MODELS.length
                    + " nestedFrames=2 nativeNesting=4 neiVariantFrames="
                    + this.variantFrames
                    + " sourceTexturePixels=true neiErrorCache=clean creative=true");
            finish(mc, "PASS");
        } catch (Throwable failure) {
            fail(mc, failure);
        }
    }

    private void gallery(Minecraft mc) throws Exception {
        require(OpenGlHelper.isFramebufferEnabled(), "native framebuffer supported");
        ItemStackSet renderingErrors = renderingErrors();
        int matrixMode = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        Framebuffer frame = new Framebuffer(WIDTH, HEIGHT, true);
        try {
            frame.setFramebufferColor(0.18F, 0.20F, 0.23F, 1);
            frame.framebufferClear();
            frame.bindFramebuffer(true);
            GL11.glMatrixMode(GL11.GL_PROJECTION);
            GL11.glLoadIdentity();
            // NEI adds 100 to item zLevel; the 12x zoom also scales that depth.
            GL11.glOrtho(0, WIDTH, HEIGHT, 0, -10000, 10000);
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            GL11.glLoadIdentity();
            GL11.glDisable(GL11.GL_FOG);
            OpenGlHelper.setActiveTexture(OpenGlHelper.lightmapTexUnit);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            // NEI is still exercised before the manually controlled comparison calls.
            for (int column : new int[] { 3, 0, 1, 2, 4 }) {
                for (int row = 0; row < MODELS.length; row++) {
                    String id = MODELS[row];
                    require(MaidModelPacks.exists(id), "actual upstream model registered " + id);
                    MaidModelEntry entry = MaidModelPacks.get(id);
                    Set<Integer> palette = texturePalette(mc, entry);
                    ItemStack stack = ItemGarageKit.createStack(id);
                    require(stack != null, "garage-kit item created " + id);
                    IItemRenderer custom = MinecraftForgeClient
                        .getItemRenderer(stack, IItemRenderer.ItemRenderType.INVENTORY);
                    require(custom != null, "Forge custom inventory renderer registered " + id);
                    if (column >= 3)
                        require(!renderingErrors.contains(stack), "no cached NEI render failure before " + id);
                    int x = column * CELL_WIDTH;
                    int y = row * CELL_HEIGHT;
                    GL11.glPushMatrix();
                    try {
                        GL11.glTranslatef(x + 64, y + 34, 0);
                        GL11.glScalef(12, 12, 12);
                        GL11.glEnable(GL11.GL_DEPTH_TEST);
                        GL11.glDepthMask(true);
                        GL11.glDisable(GL11.GL_LIGHTING);
                        GL11.glColor4f(1, 1, 1, 1);
                        // The real caller starts from an atlas rather than the model texture.
                        mc.getTextureManager()
                            .bindTexture(TextureMap.locationBlocksTexture);
                        int depth = GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH);
                        if (column >= 3) {
                            GuiContainerManager.drawItem(0, 0, stack);
                            require(!renderingErrors.contains(stack), "NEI did not cache fire fallback " + id);
                        } else if (column == 2) {
                            this.renderItem
                                .renderItemAndEffectIntoGUI(mc.fontRenderer, mc.getTextureManager(), stack, 0, 0);
                        } else {
                            custom.renderItem(IItemRenderer.ItemRenderType.INVENTORY, stack, this.renderBlocks);
                        }
                        require(
                            GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH) == depth,
                            "balanced item matrix " + id);
                    } finally {
                        GL11.glPopMatrix();
                    }
                    verifyPixels(palette, x + 64, y + 34, id, column);
                    mc.fontRenderer.drawString(id, x + 8, y + 8, 0xFFFFFF);
                    mc.fontRenderer.drawString(COLUMNS[column], x + 8, y + 20, 0xC0C0C0);
                    require(GL11.glGetError() == GL11.GL_NO_ERROR, "native item GL state " + id);
                }
            }
            ScreenShotHelper.saveScreenshot(mc.mcDataDir, "garage-kit-render-gallery.png", WIDTH, HEIGHT, frame);
        } catch (Throwable failure) {
            ScreenShotHelper.saveScreenshot(mc.mcDataDir, "garage-kit-render-failed.png", WIDTH, HEIGHT, frame);
            throw failure;
        } finally {
            frame.deleteFramebuffer();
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

    private void sweepNeiVariants(Minecraft mc) throws Exception {
        require(OpenGlHelper.isFramebufferEnabled(), "native framebuffer supported");
        ItemGarageKit item = (ItemGarageKit) Item.getItemFromBlock(ModBlocks.GARAGE_KIT);
        List<ItemStack> variants = new ArrayList<>();
        item.getSubItems(item, ModItems.GARAGE_KIT_TAB, variants);
        require(!variants.isEmpty(), "actual creative garage-kit variants populated");
        ItemStackSet renderingErrors = renderingErrors();
        Field drawing = Tessellator.class.getDeclaredField("isDrawing");
        drawing.setAccessible(true);
        int matrixMode = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        Framebuffer frame = new Framebuffer(256, 256, true);
        String currentModel = "not started";
        try {
            // Repeat the real creative order. More than 64 variants intentionally
            // exercise the production preview LRU's eviction and reconstruction.
            for (int pass = 0; pass < 2; pass++) {
                for (int index = 0; index < variants.size(); index++) {
                    ItemStack stack = variants.get(index);
                    currentModel = ItemGarageKit.getMaidData(stack)
                        .getString("MaidSkin");
                    System.out.println(
                        "MAID_GARAGE_KIT_NEI_VARIANT_BEGIN pass=" + pass
                            + " index="
                            + index
                            + " model="
                            + currentModel);
                    require(!renderingErrors.contains(stack), "no earlier NEI fire fallback " + currentModel);
                    require(!drawing.getBoolean(Tessellator.instance), "Tessellator idle before NEI " + currentModel);
                    frame.setFramebufferColor(0.18F, 0.20F, 0.23F, 1);
                    frame.framebufferClear();
                    frame.bindFramebuffer(true);
                    GL11.glMatrixMode(GL11.GL_PROJECTION);
                    GL11.glLoadIdentity();
                    GL11.glOrtho(0, 256, 256, 0, -10000, 10000);
                    GL11.glMatrixMode(GL11.GL_MODELVIEW);
                    GL11.glLoadIdentity();
                    GL11.glTranslatef(32, 32, 0);
                    GL11.glScalef(12, 12, 12);
                    GL11.glDisable(GL11.GL_FOG);
                    OpenGlHelper.setActiveTexture(OpenGlHelper.lightmapTexUnit);
                    GL11.glDisable(GL11.GL_TEXTURE_2D);
                    OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
                    GL11.glEnable(GL11.GL_TEXTURE_2D);
                    GL11.glEnable(GL11.GL_DEPTH_TEST);
                    GL11.glDepthMask(true);
                    GL11.glDisable(GL11.GL_LIGHTING);
                    GL11.glColor4f(1, 1, 1, 1);
                    mc.getTextureManager()
                        .bindTexture(TextureMap.locationBlocksTexture);
                    int depth = GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH);
                    int projectionDepth = GL11.glGetInteger(GL11.GL_PROJECTION_STACK_DEPTH);
                    GuiContainerManager.drawItem(0, 0, stack);
                    require(!renderingErrors.contains(stack), "NEI did not cache fire fallback " + currentModel);
                    require(!drawing.getBoolean(Tessellator.instance), "Tessellator idle after NEI " + currentModel);
                    require(
                        GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH) == depth,
                        "NEI modelview balanced " + currentModel);
                    require(
                        GL11.glGetInteger(GL11.GL_PROJECTION_STACK_DEPTH) == projectionDepth,
                        "NEI projection balanced " + currentModel);
                    require(GL11.glGetError() == GL11.GL_NO_ERROR, "NEI variant GL state " + currentModel);
                    ++this.variantFrames;
                }
            }
            System.out.println(
                "MAID_GARAGE_KIT_NEI_VARIANTS_PASS variants=" + variants.size()
                    + " passes=2 frames="
                    + this.variantFrames
                    + " errorCache=clean tessellator=idle matrices=balanced");
        } catch (Throwable failure) {
            System.err.println("MAID_GARAGE_KIT_NEI_VARIANT_FAILED model=" + currentModel);
            ScreenShotHelper.saveScreenshot(mc.mcDataDir, "garage-kit-nei-variant-failed.png", 256, 256, frame);
            throw failure;
        } finally {
            frame.deleteFramebuffer();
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

    private ItemStackSet renderingErrors() throws ReflectiveOperationException {
        // Confirmed against NEI 2.8.143's safeItemRenderContext: failed stacks
        // are cached here and replaced by Blocks.fire. Never clear this cache,
        // because doing so would hide failures from the first creative frame.
        Field field = GuiContainerManager.class.getDeclaredField("renderingErrorItems");
        field.setAccessible(true);
        return (ItemStackSet) field.get(null);
    }

    private void nestedNewYear(Minecraft mc) throws Exception {
        String id = "geckolib:zhiban_new_year";
        ItemStack stack = ItemGarageKit.createStack(id);
        Set<Integer> palette = texturePalette(mc, MaidModelPacks.get(id));
        ItemStackSet renderingErrors = renderingErrors();
        Field drawing = Tessellator.class.getDeclaredField("isDrawing");
        drawing.setAccessible(true);
        int matrixMode = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        Framebuffer frame = new Framebuffer(256, 256, true);
        try {
            int outerDepth = GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH);
            // Preserve four real native matrices to simulate a caller nested more
            // deeply than the default NEI context, not merely one lucky free slot.
            for (int i = 0; i < 4; i++) GL11.glPushMatrix();
            try {
                frame.setFramebufferColor(0.18F, 0.20F, 0.23F, 1);
                frame.framebufferClear();
                frame.bindFramebuffer(true);
                GL11.glMatrixMode(GL11.GL_PROJECTION);
                GL11.glLoadIdentity();
                GL11.glOrtho(0, 256, 256, 0, -10000, 10000);
                GL11.glMatrixMode(GL11.GL_MODELVIEW);
                GL11.glLoadIdentity();
                GL11.glTranslatef(32, 32, 0);
                GL11.glScalef(12, 12, 12);
                GL11.glDisable(GL11.GL_FOG);
                OpenGlHelper.setActiveTexture(OpenGlHelper.lightmapTexUnit);
                GL11.glDisable(GL11.GL_TEXTURE_2D);
                OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
                GL11.glEnable(GL11.GL_TEXTURE_2D);
                GL11.glEnable(GL11.GL_DEPTH_TEST);
                GL11.glDepthMask(true);
                GL11.glDisable(GL11.GL_LIGHTING);
                GL11.glColor4f(1, 1, 1, 1);
                mc.getTextureManager()
                    .bindTexture(TextureMap.locationBlocksTexture);
                int depth = GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH);
                int projectionDepth = GL11.glGetInteger(GL11.GL_PROJECTION_STACK_DEPTH);
                require(depth == outerDepth + 4, "four native caller matrices present");
                require(!renderingErrors.contains(stack), "nested NEI model has no earlier fire fallback");
                require(!drawing.getBoolean(Tessellator.instance), "Tessellator idle before nested NEI");
                GuiContainerManager.drawItem(0, 0, stack);
                require(!renderingErrors.contains(stack), "nested NEI did not cache new-year fire fallback");
                verifyNestedState(drawing, depth, projectionDepth, "NEI new-year");
                verifyPixels(palette, 32, 32, id, COLUMNS.length, 256);
                ScreenShotHelper.saveScreenshot(mc.mcDataDir, "garage-kit-nei-nested-new-year.png", 256, 256, frame);

                frame.framebufferClear();
                frame.bindFramebuffer(true);
                GL11.glMatrixMode(GL11.GL_MODELVIEW);
                GL11.glLoadIdentity();
                GL11.glTranslatef(128, 220, 0);
                GL11.glScalef(80, -80, 80);
                GL11.glRotatef(15, 1, 0, 0);
                GL11.glRotatef(30, 0, 1, 0);
                GL11.glEnable(GL11.GL_DEPTH_TEST);
                GL11.glDisable(GL11.GL_LIGHTING);
                GL11.glColor4f(1, 1, 1, 1);
                // The static fallback traverses the same 27-deep new-year bones.
                MaidPreviewRenderer.render(id);
                verifyNestedState(drawing, depth, projectionDepth, "static new-year");
                verifyPixels(palette, 32, 32, id, COLUMNS.length + 1, 256);
                ScreenShotHelper.saveScreenshot(mc.mcDataDir, "garage-kit-static-nested-new-year.png", 256, 256, frame);
                System.out.println(
                    "MAID_GARAGE_KIT_NESTED_PASS model=" + id
                        + " nativeNesting=4 nei=true static=true sourceTexturePixels=true matrices=balanced tessellator=idle");
            } finally {
                GL11.glMatrixMode(GL11.GL_MODELVIEW);
                for (int i = 0; i < 4; i++) GL11.glPopMatrix();
            }
            require(
                GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH) == outerDepth,
                "four native caller matrices restored");
        } catch (Throwable failure) {
            ScreenShotHelper.saveScreenshot(mc.mcDataDir, "garage-kit-nested-new-year-failed.png", 256, 256, frame);
            throw failure;
        } finally {
            frame.deleteFramebuffer();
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

    private void verifyNestedState(Field drawing, int depth, int projectionDepth, String label) throws Exception {
        require(GL11.glGetInteger(GL11.GL_MATRIX_MODE) == GL11.GL_MODELVIEW, "nested matrix mode " + label);
        require(GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH) == depth, "nested modelview balanced " + label);
        require(
            GL11.glGetInteger(GL11.GL_PROJECTION_STACK_DEPTH) == projectionDepth,
            "nested projection balanced " + label);
        require(!drawing.getBoolean(Tessellator.instance), "Tessellator idle after nested " + label);
        require(GL11.glGetError() == GL11.GL_NO_ERROR, "nested GL state " + label);
    }

    private Set<Integer> texturePalette(Minecraft mc, MaidModelEntry entry) {
        int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            if (entry.hasCustomTexture()) GL11.glBindTexture(GL11.GL_TEXTURE_2D, entry.textureGlId());
            else mc.getTextureManager()
                .bindTexture(entry.texture());
            int width = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
            int height = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
            require(width > 0 && height > 0, "actual model texture uploaded " + entry.id());
            ByteBuffer pixels = BufferUtils.createByteBuffer(width * height * 4);
            GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
            Set<Integer> colors = new HashSet<>();
            for (int i = 0; i < pixels.capacity(); i += 4) {
                if ((pixels.get(i + 3) & 255) <= 25) continue;
                int rgb = (pixels.get(i) & 255) << 16 | (pixels.get(i + 1) & 255) << 8 | pixels.get(i + 2) & 255;
                if (rgb != 0 && rgb != 0xFFFFFF) colors.add(rgb);
            }
            require(colors.size() > 8, "source model texture contains real colors " + entry.id());
            return colors;
        } finally {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, previous);
        }
    }

    private void verifyPixels(Set<Integer> palette, int x, int y, String id, int column) {
        verifyPixels(palette, x, y, id, column, HEIGHT);
    }

    private void verifyPixels(Set<Integer> palette, int x, int y, String id, int column, int frameHeight) {
        int size = 192;
        ByteBuffer pixels = BufferUtils.createByteBuffer(size * size * 4);
        GL11.glReadPixels(x, frameHeight - y - size, size, size, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
        int matchingPixels = 0;
        Set<Integer> colors = new HashSet<>();
        for (int i = 0; i < pixels.capacity(); i += 4) {
            int rgb = (pixels.get(i) & 255) << 16 | (pixels.get(i + 1) & 255) << 8 | pixels.get(i + 2) & 255;
            if (palette.contains(rgb)) {
                ++matchingPixels;
                colors.add(rgb);
            }
        }
        System.out.println(
            "MAID_GARAGE_KIT_RENDER_PIXELS model=" + id
                + " column="
                + column
                + " texturePixels="
                + matchingPixels
                + " textureColors="
                + colors.size());
        require(
            matchingPixels > 80 && colors.size() >= 8,
            "native pixels use model texture " + id + " column=" + column);
    }

    private void openCreativeInventory(Minecraft mc) throws Exception {
        mc.thePlayer.capabilities.isCreativeMode = true;
        GuiContainerCreative screen = new GuiContainerCreative(mc.thePlayer);
        mc.displayGuiScreen(screen);
        Field page = GuiContainerCreative.class.getDeclaredField("tabPage");
        page.setAccessible(true);
        page.setInt(null, ModItems.GARAGE_KIT_TAB.getTabPage());
        Method select = GuiContainerCreative.class.getDeclaredMethod("setCurrentCreativeTab", CreativeTabs.class);
        select.setAccessible(true);
        select.invoke(screen, ModItems.GARAGE_KIT_TAB);
        require(mc.currentScreen == screen, "real garage-kit creative tab opened");
    }

    private void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        ++this.checks;
    }

    private void fail(Minecraft mc, Throwable failure) {
        failure.printStackTrace();
        System.err.println("MAID_GARAGE_KIT_RENDER_FAIL " + failure);
        finish(mc, "FAIL");
    }

    private void finish(Minecraft mc, String result) {
        this.done = true;
        try {
            Files.writeString(
                mc.mcDataDir.toPath()
                    .resolve("result.txt"),
                result + "\n",
                StandardCharsets.UTF_8);
        } catch (Exception failure) {
            throw new RuntimeException(failure);
        } finally {
            mc.shutdown();
        }
    }
}
