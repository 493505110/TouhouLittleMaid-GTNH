// MIT. Exercise registered RenderMaid with native item drawing, recording each actual item pass and GL tint.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.ItemRenderer;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.client.MinecraftForgeClient;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderMaid;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.item.HeldModelItemRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.registry.GameRegistry;

@Mod(
    modid = "tlm_item_pass_smoke",
    name = "Maid item pass smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidItemPassSmoke {

    private static final int SIZE = 384;
    private static final String MODEL = "item_pass_smoke:maid";
    private final Item ordinary = new ThreePassItem();
    private final Item custom = new ThreePassItem();
    private final CustomRenderer customRenderer = new CustomRenderer();
    private int ticks;
    private int checks;
    private boolean done;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        GameRegistry.registerItem(this.ordinary, "three_pass");
        GameRegistry.registerItem(this.custom, "custom_three_pass");
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        MinecraftForgeClient.registerItemRenderer(this.custom, this.customRenderer);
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
                "ItemPass-" + System.currentTimeMillis(),
                "Maid item pass regression",
                new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            require(this.ticks < 12000, "native bootstrap timeout");
            if (mc.theWorld == null || mc.thePlayer == null) return;
            writeFixture();
            mc.refreshResources();
            verify(mc);
            System.out.println(
                "MAID_ITEM_PASS_PASS checks=" + this.checks
                    + " productionRegistration=true potion/leather/threePass=true main/off/back=true nativePixels=true"
                    + " customOnce=true heldModelPath=true glState=true");
            finish(mc, "PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            finish(mc, "FAIL");
        }
    }

    private void verify(Minecraft mc) throws Exception {
        require(OpenGlHelper.isFramebufferEnabled(), "native framebuffer supported");
        require(MaidModelPacks.exists(MODEL), "production pack loader accepted locators fixture");
        RenderManager.instance.cacheActiveRenderInfo(
            mc.theWorld,
            mc.getTextureManager(),
            mc.fontRenderer,
            mc.thePlayer,
            null,
            mc.gameSettings,
            0);
        Field itemField = EntityRenderer.class.getDeclaredField("itemRenderer");
        itemField.setAccessible(true);
        ItemRenderer original = mc.entityRenderer.itemRenderer;
        RecordingRenderer recorder = new RecordingRenderer(mc);
        itemField.set(mc.entityRenderer, recorder);
        int matrixMode = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        Framebuffer frame = new Framebuffer(SIZE, SIZE, true);
        try {
            ItemStack leather = new ItemStack(Items.leather_chestplate);
            Items.leather_chestplate.func_82813_b(leather, 0x28B4E6);
            for (int slot : new int[] { MaidInventory.MAIN_HAND, MaidInventory.OFF_HAND,
                MaidInventory.BACK_ITEM_SLOT }) {
                // Water retains the native liquid tint and bottle layers without the time-dependent potion glint.
                for (ItemStack item : new ItemStack[] { new ItemStack(Items.potionitem, 1, 0), leather,
                    new ItemStack(this.ordinary) }) {
                    // The upstream back-item contract accepts durable items. Potion is covered in both hands.
                    if (slot == MaidInventory.BACK_ITEM_SLOT && item.getItem() == Items.potionitem) continue;
                    EntityMaid maid = maid(mc, slot, item);
                    recorder.reference = false;
                    recorder.calls.clear();
                    byte[] actual = raster(mc, frame, maid);
                    int count = item.getItem()
                        .getRenderPasses(item.getItemDamage());
                    require(recorder.calls.size() == count, "production pass count slot=" + slot + " item=" + item);
                    for (int pass = 0; pass < count; pass++) {
                        Call call = recorder.calls.get(pass);
                        require(call.pass == pass, "native icon pass order " + pass);
                        require(
                            call.rgb == item.getItem()
                                .getColorFromItemStack(item, pass),
                            "native per-pass tint " + pass);
                    }
                    require(painted(actual) > 20, "native item paints framebuffer");
                    recorder.reference = true;
                    byte[] expected = raster(mc, frame, maid);
                    require(
                        Arrays.equals(actual, expected),
                        "production pixels equal native RenderBiped pass/tint contract");
                    recorder.reference = false;
                    image(
                        mc,
                        "slot-" + slot
                            + "-"
                            + item.getItem()
                                .getUnlocalizedName()
                            + ".png",
                        actual);
                }
                this.customRenderer.calls = 0;
                recorder.calls.clear();
                raster(mc, frame, maid(mc, slot, new ItemStack(this.custom)));
                require(
                    recorder.calls.size() == 1 && this.customRenderer.calls == 1,
                    "Forge complete renderer runs exactly once, including three-pass item slot=" + slot);
            }
            for (int hand : new int[] { MaidInventory.MAIN_HAND, MaidInventory.OFF_HAND }) {
                ItemStack gohei = new ItemStack(ModItems.HAKUREI_GOHEI);
                require(
                    MinecraftForgeClient
                        .getItemRenderer(gohei, IItemRenderer.ItemRenderType.EQUIPPED) instanceof HeldModelItemRenderer,
                    "gohei uses production specialized held model");
                EntityMaid emptyModel = maid(mc, hand, null);
                emptyModel.setSkinId("geckolib:winefox");
                EntityMaid actualModel = maid(mc, hand, gohei);
                actualModel.setSkinId("geckolib:winefox");
                byte[] empty = settledRaster(mc, frame, emptyModel);
                recorder.calls.clear();
                byte[] held = settledRaster(mc, frame, actualModel);
                image(mc, "specialized-empty-" + hand + ".png", empty);
                image(mc, "specialized-gohei-" + hand + ".png", held);
                EntityMaid syntheticModel = maid(mc, hand, gohei);
                byte[] specialized = settledRaster(mc, frame, syntheticModel);
                image(mc, "specialized-gohei-synthetic-" + hand + ".png", specialized);
                var locator = syntheticModel.getAnimatable()
                    .getCurrentModel()
                    .bones()
                    .get(hand == MaidInventory.MAIN_HAND ? "RightHandLocator" : "LeftHandLocator");
                require(
                    !locator.isHidden() && Math.abs(locator.getScaleX()) > 0.001F,
                    "hold animation has exposed the item locator hand=" + hand);
                require(painted(specialized) > 20, "specialized held model paints without the maid body hand=" + hand);
                require(
                    painted(held) > 500 && differentPixels(empty, held) > 20,
                    "specialized held model changes real winefox framebuffer hand=" + hand);
                require(recorder.calls.isEmpty(), "specialized held model bypasses generic item renderer");
            }
            Method helper = RenderMaid.class.getDeclaredMethod("renderEquippedItem", EntityMaid.class, ItemStack.class);
            helper.setAccessible(true);
            for (ItemStack item : new ItemStack[] { leather, new ItemStack(this.custom) }) {
                GL11.glColor4f(0.2F, 0.3F, 0.4F, 0.5F);
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glBlendFunc(GL11.GL_ONE, GL11.GL_ZERO);
                GL11.glDisable(GL11.GL_LIGHTING);
                GL11.glEnable(GL11.GL_CULL_FACE);
                GL11.glDepthFunc(GL11.GL_ALWAYS);
                GL11.glDepthMask(false);
                GL11.glAlphaFunc(GL11.GL_LESS, 0.7F);
                int binding = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
                float[] color = currentColor();
                helper.invoke(null, maid(mc, MaidInventory.MAIN_HAND, item), item);
                require(Arrays.equals(color, currentColor()), "helper restores incoming color after " + item);
                require(
                    GL11.glIsEnabled(GL11.GL_BLEND) && !GL11.glIsEnabled(GL11.GL_LIGHTING)
                        && GL11.glIsEnabled(GL11.GL_CULL_FACE),
                    "helper restores enable state");
                require(
                    GL11.glGetInteger(GL11.GL_BLEND_SRC) == GL11.GL_ONE
                        && GL11.glGetInteger(GL11.GL_BLEND_DST) == GL11.GL_ZERO,
                    "helper restores blend function");
                require(
                    GL11.glGetInteger(GL11.GL_DEPTH_FUNC) == GL11.GL_ALWAYS
                        && !GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK),
                    "helper restores depth state");
                require(
                    GL11.glGetInteger(GL11.GL_ALPHA_TEST_FUNC) == GL11.GL_LESS
                        && Math.abs(GL11.glGetFloat(GL11.GL_ALPHA_TEST_REF) - 0.7F) < 0.0001F,
                    "helper restores alpha test");
                require(GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D) == binding, "helper restores texture binding");
            }
        } finally {
            itemField.set(mc.entityRenderer, original);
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

    private EntityMaid maid(Minecraft mc, int slot, ItemStack item) throws Exception {
        EntityMaid maid = new EntityMaid(mc.theWorld);
        maid.setSkinId(MODEL);
        maid.onGround = true;
        maid.setShowBackItem(true);
        maid.setShowBackpack(false);
        maid.getMaidInventory()
            .setInventorySlotContents(slot, item == null ? null : item.copy());
        if (slot == MaidInventory.BACK_ITEM_SLOT) {
            Method sync = EntityMaid.class.getDeclaredMethod("syncBackpackShowItem");
            sync.setAccessible(true);
            sync.invoke(maid);
            require(maid.getBackpackShowItem() != null, "production storage display sync selected item");
        }
        return maid;
    }

    private byte[] settledRaster(Minecraft mc, Framebuffer frame, EntityMaid maid) {
        byte[] pixels = null;
        // Model controllers initialize on their first render. Advance the entity's animation clock normally;
        // changing equipment and rendering again in the same tick intentionally reuses the cached bone pose.
        // Gohei advertises the bow use action: its built-in hold clip hides the locator until 1.25 seconds.
        for (int tick = 0; tick <= 40; tick++) {
            maid.ticksExisted = tick;
            pixels = raster(mc, frame, maid);
        }
        return pixels;
    }

    private byte[] raster(Minecraft mc, Framebuffer frame, EntityMaid maid) {
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL11.glDepthMask(true);
        GL11.glColorMask(true, true, true, true);
        frame.setFramebufferColor(0, 0, 0, 1);
        frame.framebufferClear();
        frame.bindFramebuffer(true);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glLoadIdentity();
        GL11.glOrtho(-1.5, 1.5, -0.7, 2.3, -8, 8);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glLoadIdentity();
        // Avoid measuring only the thickness of the native item's icon in the synthetic locators.
        GL11.glRotatef(30, 1, 0, 0);
        GL11.glRotatef(35, 0, 1, 0);
        mc.entityRenderer.disableLightmap(0);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_FOG);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthFunc(GL11.GL_LEQUAL);
        GL11.glColor4f(1, 1, 1, 1);
        int depth = GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH);
        Render renderer = RenderManager.instance.getEntityRenderObject(maid);
        require(renderer instanceof RenderMaid, "registered production RenderMaid selected");
        renderer.doRender(maid, 0, 0, 0, 0, 0);
        require(GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH) == depth, "production modelview stack balanced");
        GL11.glFinish();
        ByteBuffer pixels = BufferUtils.createByteBuffer(SIZE * SIZE * 4);
        GL11.glReadPixels(0, 0, SIZE, SIZE, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
        byte[] result = new byte[pixels.capacity()];
        pixels.get(result);
        require(GL11.glGetError() == GL11.GL_NO_ERROR, "native item raster has no GL error");
        return result;
    }

    private static float[] currentColor() {
        FloatBuffer buffer = BufferUtils.createFloatBuffer(4);
        GL11.glGetFloat(GL11.GL_CURRENT_COLOR, buffer);
        float[] color = new float[4];
        buffer.get(color);
        return color;
    }

    private static long painted(byte[] pixels) {
        long result = 0;
        for (int at = 0; at < pixels.length; at += 4)
            if ((pixels[at] & 255) + (pixels[at + 1] & 255) + (pixels[at + 2] & 255) > 10) ++result;
        return result;
    }

    private static long differentPixels(byte[] first, byte[] second) {
        long result = 0;
        for (int at = 0; at < first.length; at += 4) {
            if (first[at] != second[at] || first[at + 1] != second[at + 1] || first[at + 2] != second[at + 2]) ++result;
        }
        return result;
    }

    private static void image(Minecraft mc, String name, byte[] pixels) throws Exception {
        BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
            int at = (y * SIZE + x) * 4;
            image.setRGB(
                x,
                SIZE - 1 - y,
                0xff000000 | (pixels[at] & 255) << 16 | (pixels[at + 1] & 255) << 8 | pixels[at + 2] & 255);
        }
        Path path = mc.mcDataDir.toPath()
            .resolve("screenshots")
            .resolve(name);
        Files.createDirectories(path.getParent());
        ImageIO.write(image, "png", path.toFile());
    }

    private static void writeFixture() throws Exception {
        Path root = MaidModelPacks.packDirectory()
            .resolve("item-pass-smoke/assets/item_pass_smoke");
        Files.createDirectories(root.resolve("models/entity"));
        Files.createDirectories(root.resolve("textures/entity"));
        Files.createDirectories(root.resolve("animations"));
        Files.writeString(root.resolve("maid_model.json"), """
            {"pack_name":"Item pass fixture","model_list":[{"model_id":"item_pass_smoke:maid","is_gecko":true,
            "animation":["item_pass_smoke:animations/shape.json"],"render_entity_scale":1,"show_backpack":true}]}
            """);
        Files.writeString(root.resolve("models/entity/maid.json"), """
            {"format_version":"1.12.0","minecraft:geometry":[{"description":{"identifier":"geometry.item_pass",
            "texture_width":16,"texture_height":16},"bones":[{"name":"RightHandLocator","pivot":[0,8,0]},
            {"name":"LeftHandLocator","pivot":[0,8,0]},{"name":"BackpackLocator","pivot":[0,8,0]}]}]}
            """);
        Files.writeString(root.resolve("animations/shape.json"), """
            {"format_version":"1.8.0","animations":{"idle":{"loop":true,"bones":{}}}}
            """);
        ImageIO.write(
            new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB),
            "png",
            root.resolve("textures/entity/maid.png")
                .toFile());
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
                result + "\n");
        } catch (Exception failure) {
            throw new RuntimeException(failure);
        } finally {
            mc.shutdown();
        }
    }

    private record Call(int pass, int rgb) {}

    private static final class RecordingRenderer extends ItemRenderer {

        private final List<Call> calls = new ArrayList<>();
        private boolean reference;

        private RecordingRenderer(Minecraft mc) {
            super(mc);
        }

        @Override
        public void renderItem(EntityLivingBase entity, ItemStack item, int pass, IItemRenderer.ItemRenderType type) {
            float[] color = currentColor();
            this.calls.add(
                new Call(
                    pass,
                    Math.round(color[0] * 255) << 16 | Math.round(color[1] * 255) << 8 | Math.round(color[2] * 255)));
            if (!this.reference) {
                super.renderItem(entity, item, pass, type);
            } else if (pass == 0) {
                // Independent native reference: RenderBiped's complete icon/tint rendering contract.
                for (int referencePass = 0; referencePass < item.getItem()
                    .getRenderPasses(item.getItemDamage()); referencePass++) {
                    int rgb = item.getItem()
                        .getColorFromItemStack(item, referencePass);
                    GL11.glColor4f((rgb >> 16 & 255) / 255.0F, (rgb >> 8 & 255) / 255.0F, (rgb & 255) / 255.0F, 1);
                    super.renderItem(entity, item, referencePass, type);
                }
            }
        }
    }

    private static final class ThreePassItem extends Item {

        private ThreePassItem() {
            setMaxDamage(50);
        }

        @Override
        public boolean requiresMultipleRenderPasses() {
            return true;
        }

        @Override
        public int getRenderPasses(int metadata) {
            return 3;
        }

        @Override
        public IIcon getIconFromDamageForRenderPass(int damage, int pass) {
            return pass == 0 ? Items.stick.getIconFromDamage(0)
                : pass == 1 ? Items.diamond.getIconFromDamage(0) : Items.iron_sword.getIconFromDamage(0);
        }

        @Override
        public int getColorFromItemStack(ItemStack stack, int pass) {
            return pass == 0 ? 0xFF4040 : pass == 1 ? 0x40FF40 : 0x4040FF;
        }
    }

    private static final class CustomRenderer implements IItemRenderer {

        private int calls;

        @Override
        public boolean handleRenderType(ItemStack stack, ItemRenderType type) {
            return type == ItemRenderType.EQUIPPED;
        }

        @Override
        public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack stack, ItemRendererHelper helper) {
            return false;
        }

        @Override
        public void renderItem(ItemRenderType type, ItemStack stack, Object... data) {
            ++this.calls;
            GL11.glColor4f(0.7F, 0.6F, 0.5F, 0.4F);
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glEnable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDepthFunc(GL11.GL_LESS);
            GL11.glDepthMask(true);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
        }
    }
}
