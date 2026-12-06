// MIT. Native framebuffer visibility and real bundled parallel-animation regression.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.awt.image.BufferedImage;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.client.animation.MaidAnimatable;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderMaid;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.AnimationState;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.controller.AnimationController;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.event.predicate.AnimationEvent;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.context.AnimationContext;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.model.provider.data.EntityModelData;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
@Mod(
    modid = "tlm_visibility_parallel_smoke",
    name = "Maid visibility and parallel smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidVisibilityParallelSmoke {

    private static final int SIZE = 256;
    private int ticks;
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
            if (this.ticks == 40) mc.launchIntegratedServer(
                "VisibilityParallel-" + System.currentTimeMillis(),
                "Visibility parallel",
                new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            if (this.ticks > 12000) throw new AssertionError("native client bootstrap timeout");
            if (mc.theWorld == null || mc.thePlayer == null) return;
            verifyParallel(mc);
            writeFixture();
            mc.refreshResources();
            verifyVisibility(mc);
            System.out.println(
                "MAID_VISIBILITY_PARALLEL_PASS checks=" + this.checks
                    + " visibility=opaque/hidden/localTranslucent equipment=held/head glState=true"
                    + " parallel3=bundledHailuo/withHelmet/withoutHelmet winefoxHeadDefault=true");
            finish(mc, "PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_VISIBILITY_PARALLEL_FAIL " + failure);
            finish(mc, "FAIL");
        }
    }

    private void verifyParallel(Minecraft mc) {
        require(MaidModelPacks.exists("geckolib:hailuo_new_year"), "actual bundled Hailuo entry loaded");
        EntityMaid bare = maid(mc, "geckolib:hailuo_new_year");
        EntityMaid helmet = maid(mc, "geckolib:hailuo_new_year");
        helmet.getMaidInventory()
            .setInventorySlotContents(MaidInventory.HEAD, new ItemStack(Items.iron_helmet));
        float min = Float.POSITIVE_INFINITY, max = Float.NEGATIVE_INFINITY;
        for (int tick = 0; tick <= 32; tick++) {
            bare.ticksExisted = helmet.ticksExisted = tick;
            animate(bare);
            animate(helmet);
            AnimationController<?> a = controller(bare, "parallel_3_controller");
            AnimationController<?> b = controller(helmet, "parallel_3_controller");
            require(
                a.getCurrentAnimation() != null && a.getCurrentAnimation().animationName.equals("parallel3"),
                "bare Hailuo parallel3 uses the real loaded clip tick=" + tick);
            require(
                b.getCurrentAnimation() != null && b.getCurrentAnimation().animationName.equals("parallel3")
                    && b.getAnimationState() != AnimationState.STOPPED,
                "helmet retains parallel3 tick=" + tick);
            for (String bone : List.of("EarRight", "EarLeft")) {
                float expected = bare.getAnimatable()
                    .getCurrentModel()
                    .bones()
                    .get(bone)
                    .getRotationX();
                float actual = helmet.getAnimatable()
                    .getCurrentModel()
                    .bones()
                    .get(bone)
                    .getRotationX();
                require(
                    Math.abs(expected - actual) < 0.00001F,
                    "equipped ear motion matches bare " + bone + " tick=" + tick);
                min = Math.min(min, actual);
                max = Math.max(max, actual);
            }
        }
        require(max - min > 0.05F, "Hailuo ears actually move during the loaded parallel3 clip");
        EntityMaid winefox = maid(mc, "geckolib:winefox");
        for (int tick = 0; tick < 4; tick++) {
            winefox.ticksExisted = tick;
            animate(winefox);
        }
        require(
            winefox.getAnimatable()
                .getCurrentModel()
                .bones()
                .get("Mask")
                .getScaleX() == 0,
            "winefox mask stays hidden without head equipment");
        winefox.getMaidInventory()
            .setInventorySlotContents(MaidInventory.HEAD, new ItemStack(Items.iron_helmet));
        for (int tick = 4; tick < 9; tick++) {
            winefox.ticksExisted = tick;
            animate(winefox);
        }
        require(
            winefox.getAnimatable()
                .getCurrentModel()
                .bones()
                .get("Mask")
                .getScaleX() == 1,
            "winefox head:default overrides parallel3 to show its mask");
        require(
            controller(winefox, "head_controller").getCurrentAnimation().animationName.equals("head:default"),
            "winefox equipment condition owns mask selection");
        require(
            controller(winefox, "parallel_3_controller").getAnimationState() != AnimationState.STOPPED,
            "winefox parallel3 remains active with equipment");
    }

    private void verifyVisibility(Minecraft mc) throws Exception {
        require(OpenGlHelper.isFramebufferEnabled(), "native FBO enabled");
        require(MaidModelPacks.exists("visibility_smoke:maid"), "production resource loader loaded fixture");
        EntityMaid visible = maid(mc, "visibility_smoke:maid");
        EntityMaid hidden = maid(mc, "visibility_smoke:maid");
        hidden.setInvisible(true);
        LocalVisibleMaid translucent = new LocalVisibleMaid(mc.theWorld);
        translucent.setSkinId("visibility_smoke:maid");
        translucent.setInvisible(true);
        translucent.onGround = true;
        require(hidden.isInvisibleToPlayer(mc.thePlayer), "ordinary invisible maid hides from local viewer");
        require(!translucent.isInvisibleToPlayer(mc.thePlayer), "target native local-visibility hook is active");
        RenderManager.instance.cacheActiveRenderInfo(
            mc.theWorld,
            mc.getTextureManager(),
            mc.fontRenderer,
            mc.thePlayer,
            null,
            mc.gameSettings,
            0);
        RenderMaid renderer = new RenderMaid();
        renderer.setRenderManager(RenderManager.instance);
        Method draw = RenderMaid.class.getDeclaredMethod(
            "renderAppearance",
            EntityMaid.class,
            double.class,
            double.class,
            double.class,
            float.class,
            boolean.class);
        draw.setAccessible(true);
        int matrixMode = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        Framebuffer frame = new Framebuffer(SIZE, SIZE, true);
        try {
            byte[] opaque = raster(mc, frame, renderer, draw, visible);
            byte[] absent = raster(mc, frame, renderer, draw, hidden);
            byte[] local = raster(mc, frame, renderer, draw, translucent);
            require(painted(opaque) > 1000, "opaque production body raster contains geometry");
            require(painted(absent) == 0, "fully invisible body produces zero colored pixels");
            require(painted(local) > 1000, "local-visible invisible body renders translucently");
            int center = (SIZE / 2 * SIZE + SIZE / 2) * 4;
            int redOpaque = opaque[center] & 255, redLocal = local[center] & 255;
            require(redOpaque >= 250, "opaque single-face fixture paints full red=" + redOpaque);
            require(redLocal >= 35 && redLocal <= 41, "native 0.15 vertex alpha reaches framebuffer red=" + redLocal);
            image(mc, "visible-body.png", opaque);
            image(mc, "hidden-body.png", absent);
            image(mc, "local-translucent-body.png", local);
            hidden.getMaidInventory()
                .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.iron_sword));
            byte[] held = raster(mc, frame, renderer, draw, hidden);
            require(painted(held) > 10, "held equipment remains visible when body is hidden");
            hidden.getMaidInventory()
                .setInventorySlotContents(MaidInventory.MAIN_HAND, null);
            hidden.getMaidInventory()
                .setInventorySlotContents(MaidInventory.HEAD, new ItemStack(Items.skull, 1, 0));
            byte[] head = raster(mc, frame, renderer, draw, hidden);
            require(painted(head) > 10, "head equipment remains visible when body is hidden");
            image(mc, "hidden-held-item.png", held);
            image(mc, "hidden-head-item.png", head);
            hidden.getMaidInventory()
                .setInventorySlotContents(MaidInventory.HEAD, null);
            hidden.setInvisible(false);
            byte[] restored = raster(mc, frame, renderer, draw, hidden);
            require(
                java.util.Arrays.equals(opaque, restored),
                "removing invisibility restores the identical opaque body");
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

    private byte[] raster(Minecraft mc, Framebuffer frame, RenderMaid renderer, Method draw, EntityMaid maid)
        throws Exception {
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL11.glDepthMask(true);
        GL11.glColorMask(true, true, true, true);
        frame.setFramebufferColor(0, 0, 0, 1);
        frame.framebufferClear();
        frame.bindFramebuffer(true);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glLoadIdentity();
        GL11.glOrtho(-1, 1, -0.5, 1.5, -8, 8);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glLoadIdentity();
        mc.entityRenderer.disableLightmap(0);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthFunc(GL11.GL_LEQUAL);
        GL11.glDepthMask(true);
        require(
            (Boolean) draw.invoke(renderer, maid, 0.0, 0.0, 0.0, 0.0F, true),
            "production renderer accepted loaded model");
        require(!GL11.glIsEnabled(GL11.GL_BLEND), "body render restores blending");
        require(GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK), "body render restores depth writes");
        require(
            Math.abs(GL11.glGetFloat(GL11.GL_ALPHA_TEST_REF) - 0.1F) < 0.00001F,
            "body render restores alpha threshold");
        GL11.glFinish();
        ByteBuffer pixels = BufferUtils.createByteBuffer(SIZE * SIZE * 4);
        GL11.glReadPixels(0, 0, SIZE, SIZE, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
        byte[] bytes = new byte[pixels.capacity()];
        pixels.get(bytes);
        require(GL11.glGetError() == GL11.GL_NO_ERROR, "native raster has no GL error");
        return bytes;
    }

    private static long painted(byte[] pixels) {
        long count = 0;
        for (int at = 0; at < pixels.length; at += 4)
            if ((pixels[at] & 255) > 2 || (pixels[at + 1] & 255) > 2 || (pixels[at + 2] & 255) > 2) ++count;
        return count;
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
        Path file = mc.mcDataDir.toPath()
            .resolve("screenshots")
            .resolve(name);
        Files.createDirectories(file.getParent());
        ImageIO.write(image, "png", file.toFile());
    }

    private static EntityMaid maid(Minecraft mc, String model) {
        EntityMaid maid = new EntityMaid(mc.theWorld);
        maid.setSkinId(model);
        maid.onGround = true;
        return maid;
    }

    private static void animate(EntityMaid maid) {
        MaidAnimatable anim = maid.getAnimatable();
        AnimationEvent<MaidAnimatable> event = new AnimationEvent<>(anim, 0, 0, 0, false, List.of());
        anim.setCustomAnimations(new AnimationContext<>(maid, anim, event, new EntityModelData()), event);
    }

    private static AnimationController<?> controller(EntityMaid maid, String name) {
        return maid.getAnimatable()
            .getAnimationData()
            .getAnimationControllers()
            .stream()
            .filter(
                value -> value.getName()
                    .equals(name))
            .findFirst()
            .orElseThrow();
    }

    private static void writeFixture() throws Exception {
        Path root = MaidModelPacks.packDirectory()
            .resolve("visibility-smoke/assets/visibility_smoke");
        Files.createDirectories(root.resolve("models/entity"));
        Files.createDirectories(root.resolve("textures/entity"));
        Files.createDirectories(root.resolve("animations"));
        Files.writeString(root.resolve("maid_model.json"), """
            {"pack_name":"Visibility fixture","model_list":[{"model_id":"visibility_smoke:maid","is_gecko":true,
            "animation":["visibility_smoke:animations/shape.json"],"render_entity_scale":1,"show_backpack":false}]}
            """);
        Files.writeString(root.resolve("models/entity/maid.json"), """
            {"format_version":"1.12.0","minecraft:geometry":[{"description":{"identifier":"geometry.visibility",
            "texture_width":16,"texture_height":16},"bones":[{"name":"SmokeBody","pivot":[0,0,0],"cubes":[{
            "origin":[-8,0,0],"size":[16,16,0.1],"uv":{"south":{"uv":[0,0],"uv_size":[16,16]}}}]},
            {"name":"RightHandLocator","pivot":[12,8,0]},{"name":"Head","pivot":[-12,8,0]}]}]}
            """);
        Files.writeString(root.resolve("animations/shape.json"), """
            {"format_version":"1.8.0","animations":{"idle":{"loop":true,"bones":{}},
            "hold_mainhand:empty":{"loop":true,"bones":{}},"hold_offhand:empty":{"loop":true,"bones":{}}}}
            """);
        BufferedImage texture = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) texture.setRGB(x, y, 0xffff0000);
        ImageIO.write(
            texture,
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
            mc.loadWorld(null);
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

    private static final class LocalVisibleMaid extends EntityMaid {

        private LocalVisibleMaid(World world) {
            super(world);
        }

        @Override
        public boolean isInvisibleToPlayer(EntityPlayer player) {
            return false;
        }
    }
}
