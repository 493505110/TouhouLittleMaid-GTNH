// MIT. Native item naming and creative inventory search acceptance.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainerCreative;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.resources.Language;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.client.model.chair.ChairModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderEntityChair;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.item.ItemChair;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;
import com.google.gson.JsonParser;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
@Mod(
    modid = "tlm_chair_alignment_smoke",
    name = "Chair alignment acceptance",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidChairAlignmentSmoke {

    private int ticks;
    private int readyTicks;
    private int checks;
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
            mc.gameSettings.renderDistanceChunks = 3;
            if (this.ticks == 40) mc.launchIntegratedServer(
                "ChairAlignment-" + System.currentTimeMillis(),
                "Chair alignment",
                new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            if (this.ticks >= 12000) throw new AssertionError("client bootstrap timeout");
            if (mc.theWorld == null || mc.thePlayer == null || ++this.readyTicks < 20) return;
            String mode = System.getProperty("tlm.chair.mode", "names");
            if (mode.equals("names")) names(mc);
            else hitbox(mc);
            System.out.println("MAID_CHAIR_ALIGNMENT_PASS checks=" + this.checks + " mode=" + mode);
            finish(mc, "PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_CHAIR_ALIGNMENT_FAIL " + failure);
            finish(mc, "FAIL");
        }
    }

    private void names(Minecraft mc) throws Exception {
        require(
            new CommonProxy().chairModelName(ItemChair.DEFAULT_MODEL_ID)
                .isEmpty(),
            "common proxy keeps ordinary item name");
        mc.gameSettings.advancedItemTooltips = false;
        for (String language : List.of("en_US", "zh_CN")) {
            mc.gameSettings.language = language;
            mc.getLanguageManager()
                .setCurrentLanguage(new Language(language, "fixture", language, false));
            mc.refreshResources();
            require(
                ChairModelLoader.getAllInfos()
                    .containsKey("touhou_little_maid:class_desk"),
                "bundled chair metadata loaded " + language);
            for (String id : List
                .of("touhou_little_maid:cushion", "touhou_little_maid:class_desk", "touhou_little_maid:kotatsu")) {
                ItemStack stack = chair(id);
                String before = stack.getTagCompound()
                    .toString();
                String model = ChairModelLoader.getInfo(id)
                    .displayName();
                String expected = StatCollector
                    .translateToLocalFormatted("item.touhou_little_maid.chair.prefix", model);
                require(
                    stack.getDisplayName()
                        .equals(expected),
                    "prefix and localized model name " + language + " " + id);
                require(
                    stack.getTooltip(mc.thePlayer, false)
                        .get(0)
                        .contains(model),
                    "ordinary native tooltip has model name " + id);
                require(
                    stack.getTagCompound()
                        .toString()
                        .equals(before),
                    "name lookup leaves item NBT intact " + id);
                search(mc, model, id);
                ItemStack named = stack.copy()
                    .setStackDisplayName("AUD51 custom name");
                require(
                    named.getDisplayName()
                        .equals("AUD51 custom name"),
                    "anvil name overrides model name " + id);
            }
            ItemStack absent = chair("audit51:missing");
            require(
                absent.getDisplayName()
                    .equals(StatCollector.translateToLocal("item.touhou_little_maid.chair.name")),
                "missing model uses ordinary item name " + language);
            require(
                new ItemStack(ModItems.CHAIR).getDisplayName()
                    .contains(
                        ChairModelLoader.getInfo(ItemChair.DEFAULT_MODEL_ID)
                            .displayName()),
                "plain chair uses default metadata " + language);
            ChairModelLoader.loadPack(
                new JsonParser().parse(
                    "{\"model_list\":[{\"model_id\":\"audit51:literal\",\"name\":\"AUD51 literal chair\",\"model\":\"touhou_little_maid:models/entity/cushion.json\",\"texture\":\"touhou_little_maid:textures/entity/cushion.png\",\"animation\":[]}]}")
                    .getAsJsonObject(),
                "audit51",
                location -> {
                    try (var input = mc.getResourceManager()
                        .getResource(location)
                        .getInputStream()) {
                        return input.readAllBytes();
                    }
                });
            require(
                chair("audit51:literal").getDisplayName()
                    .endsWith("AUD51 literal chair"),
                "literal external metadata name " + language);
            search(mc, "AUD51 literal", "audit51:literal");
            System.out.println("MAID_CHAIR_NAME_LANGUAGE_PASS " + language);
        }
    }

    private static final int SIZE = 384;

    private void hitbox(Minecraft mc) throws Exception {
        require(OpenGlHelper.isFramebufferEnabled(), "native framebuffer supported");
        RenderManager.instance.cacheActiveRenderInfo(
            mc.theWorld,
            mc.getTextureManager(),
            mc.fontRenderer,
            mc.thePlayer,
            null,
            mc.gameSettings,
            0);
        EntityChair chair = new EntityChair(mc.theWorld, 17.25, 71.5, -33.75, 0);
        chair.ticksExisted = 100;
        Render renderer = RenderManager.instance.getEntityRenderObject(chair);
        require(renderer instanceof RenderEntityChair, "registered Entity bridge selects production chair renderer");
        int mode = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        Framebuffer frame = new Framebuffer(SIZE, SIZE, true);
        try {
            byte[] reference = null;
            for (String model : List.of("touhou_little_maid:cushion", "geckolib:qingluka", "audit52:missing")) {
                chair.setModelId(model);
                mc.thePlayer.inventory.setInventorySlotContents(mc.thePlayer.inventory.currentItem, null);
                mc.thePlayer.movementInput.sneak = false;
                byte[] ordinary = raster(mc, frame, renderer, chair, false, false, 0);
                require(painted(ordinary) > 100, "ordinary model is visible " + model);
                mc.thePlayer.inventory
                    .setInventorySlotContents(mc.thePlayer.inventory.currentItem, new ItemStack(ModItems.CHAIR_SHOW));
                byte[] held = raster(mc, frame, renderer, chair, false, false, 0);
                require(Arrays.equals(ordinary, held), "holding display without sneaking keeps only model " + model);
                mc.thePlayer.movementInput.sneak = true;
                byte[] wire = raster(mc, frame, renderer, chair, false, true, 0);
                require(painted(wire) > 300, "sneaking display draws visible wireframe " + model);
                require(red(wire) == painted(wire), "wireframe has only red geometry and no chair model " + model);
                require(!Arrays.equals(wire, ordinary), "display branch replaces model " + model);
                require(centerEmpty(wire), "wireframe interior is empty " + model);
                bounds(wire, -0.4375, 0, 0.4375, 0.5, "actual default AABB " + model);
                if (reference == null) reference = wire;
                else require(
                    Arrays.equals(reference, wire),
                    "legacy gecko missing models share physical AABB " + model);
                image(mc, "chair-model-" + model.replace(':', '-') + ".png", ordinary);
                image(mc, "chair-box-" + model.replace(':', '-') + ".png", wire);
                chair.setMountedHeight(2.5F);
                require(
                    Arrays.equals(wire, raster(mc, frame, renderer, chair, false, true, 0)),
                    "mounted height does not move physical bounds " + model);
                require(
                    Arrays.equals(wire, raster(mc, frame, renderer, chair, false, true, 90)),
                    "entity yaw does not rotate world AABB " + model);
                require(
                    painted(raster(mc, frame, renderer, chair, true, true, 0)) == 0,
                    "foreground depth occludes complete wireframe " + model);
                mc.thePlayer.inventory
                    .setInventorySlotContents(mc.thePlayer.inventory.currentItem, new ItemStack(Items.stick));
                require(
                    painted(raster(mc, frame, renderer, chair, false, false, 0)) > 100,
                    "sneaking ordinary item keeps model " + model);
                mc.thePlayer.inventory
                    .setInventorySlotContents(mc.thePlayer.inventory.currentItem, new ItemStack(ModItems.CHAIR_SHOW));
                byte[] preview = rasterPreview(mc, frame, (RenderEntityChair) renderer, chair);
                require(
                    painted(preview) > 100 && !Arrays.equals(wire, preview),
                    "preview always renders model while displaying collision " + model);
            }
            chair.boundingBox.setBounds(
                chair.posX - 0.65,
                chair.posY - 0.1,
                chair.posZ - 0.2,
                chair.posX + 0.35,
                chair.posY + 0.85,
                chair.posZ + 0.6);
            mc.thePlayer.movementInput.sneak = true;
            mc.thePlayer.inventory
                .setInventorySlotContents(mc.thePlayer.inventory.currentItem, new ItemStack(ModItems.CHAIR_SHOW));
            byte[] resized = raster(mc, frame, renderer, chair, false, true, 180);
            bounds(resized, -0.65, -0.1, 0.35, 0.85, "live asymmetric AABB at nonzero world coordinates");
            require(!Arrays.equals(reference, resized), "live AABB changes actual output");
            image(mc, "chair-box-asymmetric.png", resized);
            byte[] side = raster(mc, frame, renderer, chair, false, true, 0, 90);
            bounds(side, -0.2, -0.1, 0.6, 0.85, "side view follows live AABB z extent");
            byte[] oblique = raster(mc, frame, renderer, chair, false, true, 0, 35);
            require(
                red(oblique) > 500 && red(oblique) == painted(oblique),
                "oblique view shows complete red box edges");
            image(mc, "chair-box-oblique.png", oblique);
        } finally {
            mc.thePlayer.movementInput.sneak = false;
            mc.thePlayer.inventory.setInventorySlotContents(mc.thePlayer.inventory.currentItem, null);
            frame.deleteFramebuffer();
            mc.getFramebuffer()
                .bindFramebuffer(true);
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            GL11.glPopMatrix();
            GL11.glMatrixMode(GL11.GL_PROJECTION);
            GL11.glPopMatrix();
            GL11.glMatrixMode(mode);
            GL11.glPopAttrib();
        }
    }

    private void setup(Minecraft mc, Framebuffer frame, boolean occlude) {
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL11.glDepthMask(true);
        GL11.glColorMask(true, true, true, true);
        frame.setFramebufferColor(0, 0, 0, 1);
        frame.framebufferClear();
        frame.bindFramebuffer(true);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glLoadIdentity();
        GL11.glOrtho(-1.5, 1.5, -0.6, 1.6, -10, 10);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glLoadIdentity();
        mc.entityRenderer.disableLightmap(0);
        OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_FOG);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthFunc(GL11.GL_LEQUAL);
        if (occlude) {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            GL11.glColorMask(false, false, false, false);
            GL11.glBegin(GL11.GL_QUADS);
            GL11.glVertex3d(-2, -2, 2);
            GL11.glVertex3d(2, -2, 2);
            GL11.glVertex3d(2, 2, 2);
            GL11.glVertex3d(-2, 2, 2);
            GL11.glEnd();
            GL11.glColorMask(true, true, true, true);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
        }
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
        GL11.glColor4f(1, 1, 1, 1);
    }

    private byte[] raster(Minecraft mc, Framebuffer frame, Render renderer, EntityChair chair, boolean occlude,
        boolean checkState, float yaw) {
        return raster(mc, frame, renderer, chair, occlude, checkState, yaw, 0);
    }

    private byte[] raster(Minecraft mc, Framebuffer frame, Render renderer, EntityChair chair, boolean occlude,
        boolean checkState, float yaw, float view) {
        setup(mc, frame, occlude);
        if (view == 35) GL11.glRotatef(25, 1, 0, 0);
        GL11.glRotatef(view, 0, 1, 0);
        if (checkState) {
            GL11.glEnable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(false);
            GL11.glDepthFunc(GL11.GL_GREATER);
            GL11.glBlendFunc(GL11.GL_ONE, GL11.GL_ONE);
            GL11.glLineWidth(3.5F);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.999F);
            GL11.glColor4f(0.13F, 0.24F, 0.35F, 0.46F);
        }
        int[] before = state();
        int stack = GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH);
        renderer.doRender((Entity) chair, 0, 0, 0, yaw, 0);
        require(
            GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH) == stack,
            "production Entity bridge matrix stack balanced");
        if (checkState) require(
            Arrays.equals(before, state()),
            "hitbox restores incoming GL enable color depth blend line and alpha states");
        return pixels();
    }

    private byte[] rasterPreview(Minecraft mc, Framebuffer frame, RenderEntityChair renderer, EntityChair chair) {
        setup(mc, frame, false);
        renderer.renderPreview(chair, 0);
        return pixels();
    }

    private static int[] state() {
        FloatBuffer color = BufferUtils.createFloatBuffer(4);
        GL11.glGetFloat(GL11.GL_CURRENT_COLOR, color);
        return new int[] { GL11.glIsEnabled(GL11.GL_TEXTURE_2D) ? 1 : 0, GL11.glIsEnabled(GL11.GL_LIGHTING) ? 1 : 0,
            GL11.glIsEnabled(GL11.GL_ALPHA_TEST) ? 1 : 0, GL11.glIsEnabled(GL11.GL_DEPTH_TEST) ? 1 : 0,
            GL11.glIsEnabled(GL11.GL_BLEND) ? 1 : 0, GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK) ? 1 : 0,
            GL11.glGetInteger(GL11.GL_DEPTH_FUNC), GL11.glGetInteger(GL11.GL_BLEND_SRC),
            GL11.glGetInteger(GL11.GL_BLEND_DST), Float.floatToIntBits(GL11.glGetFloat(GL11.GL_LINE_WIDTH)),
            Float.floatToIntBits(GL11.glGetFloat(GL11.GL_ALPHA_TEST_REF)), Float.floatToIntBits(color.get(0)),
            Float.floatToIntBits(color.get(1)), Float.floatToIntBits(color.get(2)),
            Float.floatToIntBits(color.get(3)) };
    }

    private byte[] pixels() {
        GL11.glFinish();
        ByteBuffer buffer = BufferUtils.createByteBuffer(SIZE * SIZE * 4);
        GL11.glReadPixels(0, 0, SIZE, SIZE, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buffer);
        byte[] pixels = new byte[buffer.capacity()];
        buffer.get(pixels);
        require(GL11.glGetError() == GL11.GL_NO_ERROR, "production render has no GL error");
        return pixels;
    }

    private static int painted(byte[] pixels) {
        int count = 0;
        for (int i = 0; i < pixels.length; i += 4)
            if ((pixels[i] & 255) > 2 || (pixels[i + 1] & 255) > 2 || (pixels[i + 2] & 255) > 2) ++count;
        return count;
    }

    private static int red(byte[] pixels) {
        int count = 0;
        for (int i = 0; i < pixels.length; i += 4)
            if ((pixels[i] & 255) > 200 && (pixels[i + 1] & 255) < 3 && (pixels[i + 2] & 255) < 3) ++count;
        return count;
    }

    private static boolean centerEmpty(byte[] pixels) {
        int i = ((int) ((0.25 + 0.6) / 2.2 * SIZE) * SIZE + SIZE / 2) * 4;
        return (pixels[i] & 255) == 0 && (pixels[i + 1] & 255) == 0 && (pixels[i + 2] & 255) == 0;
    }

    private void bounds(byte[] pixels, double x0, double y0, double x1, double y1, String context) {
        int minX = SIZE, minY = SIZE, maxX = -1, maxY = -1;
        for (int y = 0; y < SIZE; ++y) for (int x = 0; x < SIZE; ++x) {
            int at = (y * SIZE + x) * 4;
            if ((pixels[at] & 255) > 200 && (pixels[at + 1] & 255) < 3 && (pixels[at + 2] & 255) < 3) {
                minX = Math.min(minX, x);
                maxX = Math.max(maxX, x);
                minY = Math.min(minY, y);
                maxY = Math.max(maxY, y);
            }
        }
        require(Math.abs(minX - (x0 + 1.5) / 3 * SIZE) <= 3, context + " minimum x from real AABB");
        require(Math.abs(maxX - (x1 + 1.5) / 3 * SIZE) <= 3, context + " maximum x from real AABB");
        require(Math.abs(minY - (y0 + 0.6) / 2.2 * SIZE) <= 3, context + " minimum y from real AABB");
        require(Math.abs(maxY - (y1 + 0.6) / 2.2 * SIZE) <= 3, context + " maximum y from real AABB");
    }

    private static void image(Minecraft mc, String name, byte[] pixels) throws Exception {
        BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < SIZE; ++y) for (int x = 0; x < SIZE; ++x) {
            int at = (y * SIZE + x) * 4;
            image.setRGB(
                x,
                SIZE - 1 - y,
                0xff000000 | (pixels[at] & 255) << 16 | (pixels[at + 1] & 255) << 8 | pixels[at + 2] & 255);
        }
        var file = mc.mcDataDir.toPath()
            .resolve("screenshots")
            .resolve(name);
        Files.createDirectories(file.getParent());
        ImageIO.write(image, "png", file.toFile());
    }

    private void search(Minecraft mc, String term, String id) throws Exception {
        GuiContainerCreative screen = new GuiContainerCreative(mc.thePlayer);
        mc.displayGuiScreen(screen);
        Method select = GuiContainerCreative.class.getDeclaredMethod("setCurrentCreativeTab", CreativeTabs.class);
        select.setAccessible(true);
        select.invoke(screen, CreativeTabs.tabAllSearch);
        Field field = GuiContainerCreative.class.getDeclaredField("searchField");
        field.setAccessible(true);
        ((GuiTextField) field.get(screen)).setText(term);
        Method update = GuiContainerCreative.class.getDeclaredMethod("updateCreativeSearch");
        update.setAccessible(true);
        update.invoke(screen);
        Field items = screen.inventorySlots.getClass()
            .getDeclaredField("itemList");
        items.setAccessible(true);
        List<?> results = (List<?>) items.get(screen.inventorySlots);
        System.out.println(
            "MAID_CHAIR_SEARCH_DIAGNOSTIC term=" + term
                + " results="
                + results.size()
                + " creative="
                + mc.playerController.isInCreativeMode()
                + " tooltip="
                + chair(id).getTooltip(mc.thePlayer, false)
                + " chairs="
                + results.stream()
                    .filter(value -> value instanceof ItemStack stack && stack.getItem() == ModItems.CHAIR)
                    .toList());
        require(
            results.stream()
                .anyMatch(
                    value -> value instanceof ItemStack stack && stack.getItem() == ModItems.CHAIR
                        && ItemChair.getData(stack)
                            .getModelId()
                            .equals(id)),
            "native creative tooltip search finds " + id + " by " + term);
        mc.displayGuiScreen(null);
    }

    private static ItemStack chair(String id) {
        return ItemChair.setData(new ItemStack(ModItems.CHAIR), new ItemChair.Data(id, 0, true, false));
    }

    private void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        ++this.checks;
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
