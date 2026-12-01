package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.MinecraftForge;

import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.AbstractStoreMaidItem;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.model.MaidSkins;
import com.gtnewhorizon.gtnhlib.client.event.RenderTooltipEvent;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** MIT. Native photo and filled smart-slab maid preview acceptance. */
@SideOnly(Side.CLIENT)
@Mod(
    modid = "tlm_stored_maid_tooltip_smoke",
    name = "Stored maid tooltip acceptance smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidStoredMaidTooltipSmoke {

    private final List<Scenario> scenarios = new ArrayList<>();
    private int ticks;
    private int phase;
    private int tooltipEvents;
    private boolean alternativeSeen;
    private boolean alternativeInvoked;
    private int eventX;
    private int eventY;
    private boolean done;
    private TooltipScreen screen;
    private Scenario active;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        if (!"stored-maid-tooltip".equals(System.getProperty("tlm.client.mode"))) return;
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void tooltip(RenderTooltipEvent event) {
        if (this.active == null || event.itemStack == null
            || event.itemStack.getItem() != this.active.stack.getItem()) {
            return;
        }
        this.tooltipEvents++;
        this.eventX = event.x;
        this.eventY = event.y;
        this.alternativeSeen |= event.alternativeRenderer != null;
        if (event.alternativeRenderer != null) {
            Consumer<List<String>> renderer = event.alternativeRenderer;
            event.alternativeRenderer = lines -> {
                this.alternativeInvoked = true;
                renderer.accept(lines);
            };
        }
    }

    @SubscribeEvent
    public void client(TickEvent.ClientTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            ++this.ticks;
            mc.gameSettings.pauseOnLostFocus = false;
            mc.gameSettings.limitFramerate = 120;
            if (this.ticks == 40) {
                mc.launchIntegratedServer(
                    "StoredMaidTooltip-" + System.currentTimeMillis(),
                    "Stored maid tooltip acceptance",
                    new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            }
            require(this.ticks < 12000, "stored maid tooltip smoke timeout");
            if (mc.theWorld == null || mc.thePlayer == null) return;
            if (this.scenarios.isEmpty()) buildScenarios(mc.thePlayer);
            if (this.phase >= this.scenarios.size()) {
                finish(mc);
                return;
            }
            if (this.screen == null) {
                this.active = this.scenarios.get(this.phase);
                mc.gameSettings.guiScale = 1;
                if (854 != mc.displayWidth || 480 != mc.displayHeight) {
                    mc.resize(854, 480);
                }
                this.tooltipEvents = 0;
                this.alternativeSeen = false;
                this.alternativeInvoked = false;
                this.screen = new TooltipScreen(this.active);
                mc.displayGuiScreen(this.screen);
                this.screen.moveCursorToItem(mc);
            } else if (mc.currentScreen != this.screen) {
                throw new AssertionError("tooltip screen closed during " + this.active.name);
            } else if (this.screen.drawFrames >= 4) {
                capture(mc, this.active);
                this.screen = null;
                this.active = null;
                this.phase++;
            }
        } catch (Throwable throwable) {
            System.out.println("MAID_STORED_MAID_TOOLTIP_FAIL phase=" + this.phase);
            throwable.printStackTrace();
            this.done = true;
            mc.shutdown();
        }
    }

    private void buildScenarios(EntityPlayer player) {
        EntityMaid maid = new EntityMaid(Minecraft.getMinecraft().theWorld);
        maid.setSkinId(MaidSkins.DEFAULT);
        maid.setCustomNameTag("Tooltip Preview Maid");
        ItemStack photo = new ItemStack(ModItems.PHOTO);
        AbstractStoreMaidItem.storeMaidData(photo, maid);
        ItemStack storedSlab = new ItemStack(ModItems.SMART_SLAB_HAS_MAID);
        AbstractStoreMaidItem.storeMaidData(storedSlab, maid);

        ItemStack unknownModel = new ItemStack(ModItems.PHOTO);
        NBTTagCompound unknownData = new NBTTagCompound();
        unknownData.setString("MaidSkin", "not_a_registered_model");
        unknownData.setString("CustomName", "Unknown Model");
        AbstractStoreMaidItem.setMaidData(unknownModel, unknownData);

        this.scenarios.add(new Scenario("photo-with-maid", photo, true));
        this.scenarios.add(new Scenario("filled-soul-slab", storedSlab, true));
        this.scenarios.add(new Scenario("empty-photo", new ItemStack(ModItems.PHOTO), false));
        this.scenarios.add(new Scenario("empty-soul-slab", new ItemStack(ModItems.SMART_SLAB_EMPTY), false));
        this.scenarios.add(new Scenario("unknown-model-photo", unknownModel, false));
        this.scenarios.add(new Scenario("ordinary-item", new ItemStack(Items.diamond), false));
        require(player.getEntityWorld() == Minecraft.getMinecraft().theWorld, "tooltip player world ready");
    }

    private void capture(Minecraft mc, Scenario scenario) throws Exception {
        require(this.screen.scenario == scenario, "active tooltip screen matches scenario: " + scenario.name);
        require(this.screen.drawFrames >= 4, "scenario screen rendered four frames: " + scenario.name);
        require(this.eventX >= 0 && this.eventX < this.screen.width, "hover x inside GUI: " + scenario.name);
        require(this.eventY >= 0 && this.eventY < this.screen.height, "hover y inside GUI: " + scenario.name);
        String before = scenario.stack.stackTagCompound == null ? "" : scenario.stack.stackTagCompound.toString();
        int beforeSize = scenario.stack.stackSize;
        String name = "stored-maid-tooltip-" + scenario.name + ".png";
        ScreenShotHelper.saveScreenshot(mc.mcDataDir, name, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
        Path path = mc.mcDataDir.toPath()
            .resolve("screenshots")
            .resolve(name);
        require(Files.isRegularFile(path), "screenshot file exists: " + name);
        BufferedImage image = ImageIO.read(path.toFile());
        require(
            image != null && image.getWidth() == mc.displayWidth && image.getHeight() == mc.displayHeight,
            "screenshot dimensions: " + name);
        require(this.tooltipEvents > 0, "normal GuiScreen tooltip event fired: " + scenario.name);
        require(this.alternativeSeen == scenario.expectedPreview, "preview eligibility: " + scenario.name);
        require(this.alternativeInvoked == scenario.expectedPreview, "preview renderer invocation: " + scenario.name);
        int[] bounds = scenario.expectedPreview ? findTooltipBounds(image, this.eventY) : null;
        if (scenario.expectedPreview) {
            require(bounds != null, "preview tooltip border detected: " + scenario.name);
            int modelPixels = colorfulPixels(image, bounds[0] + 8, bounds[1] + 25, bounds[2] - bounds[0] - 14, 38);
            require(modelPixels > 20, "maid model pixels visible: " + scenario.name + "=" + modelPixels);
        }
        String after = scenario.stack.stackTagCompound == null ? "" : scenario.stack.stackTagCompound.toString();
        require(before.equals(after), "stored maid NBT unchanged: " + scenario.name);
        require(beforeSize == scenario.stack.stackSize, "stored item stack size unchanged: " + scenario.name);
        System.out.println(
            "MAID_STORED_MAID_TOOLTIP_SCREENSHOT_PASS name=" + name
                + " events="
                + this.tooltipEvents
                + " preview="
                + this.alternativeInvoked
                + " size="
                + image.getWidth()
                + "x"
                + image.getHeight());
    }

    private static int[] findTooltipBounds(BufferedImage image, int eventY) {
        int[] best = null;
        int bestWidth = 0;
        for (int y = 0; y < image.getHeight(); y++) {
            int left = -1;
            for (int x = 0; x <= image.getWidth(); x++) {
                boolean border = false;
                if (x < image.getWidth()) {
                    int rgb = image.getRGB(x, y) & 0xFFFFFF;
                    int red = rgb >> 16;
                    int green = (rgb >> 8) & 255;
                    int blue = rgb & 255;
                    border = green < 15 && blue > red + 20 && blue > 35;
                }
                if (border && left < 0) {
                    left = x;
                } else if (!border && left >= 0) {
                    int width = x - left;
                    if (width > bestWidth && Math.abs(y - (eventY - 16)) < 80) {
                        best = new int[] { left, y, x - 1 };
                        bestWidth = width;
                    }
                    left = -1;
                }
            }
        }
        return bestWidth >= 20 ? best : null;
    }

    private static int colorfulPixels(BufferedImage image, int startX, int startY, int width, int height) {
        int count = 0;
        int endX = Math.min(image.getWidth(), startX + width);
        int endY = Math.min(image.getHeight(), startY + height);
        for (int y = Math.max(0, startY); y < endY; y++) {
            for (int x = Math.max(0, startX); x < endX; x++) {
                int rgb = image.getRGB(x, y) & 0xFFFFFF;
                int red = rgb >> 16;
                int green = (rgb >> 8) & 255;
                int blue = rgb & 255;
                int maximum = Math.max(red, Math.max(green, blue));
                int minimum = Math.min(red, Math.min(green, blue));
                if (maximum >= 80 && maximum - minimum >= 30) count++;
            }
        }
        return count;
    }

    private void finish(Minecraft mc) throws Exception {
        Files.write(Paths.get("result.txt"), "PASS".getBytes(StandardCharsets.UTF_8));
        System.out.println("MAID_STORED_MAID_TOOLTIP_PASS scenarios=" + this.scenarios.size());
        this.done = true;
        mc.shutdown();
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static final class Scenario {

        private final String name;
        private final ItemStack stack;
        private final boolean expectedPreview;

        private Scenario(String name, ItemStack stack, boolean expectedPreview) {
            this.name = name;
            this.stack = stack;
            this.expectedPreview = expectedPreview;
        }
    }

    private static final class TooltipScreen extends GuiScreen {

        private final Scenario scenario;
        private int drawFrames;
        private int iconX;
        private int iconY;

        private TooltipScreen(Scenario scenario) {
            this.scenario = scenario;
        }

        private void moveCursorToItem(Minecraft mc) {
            this.iconX = this.width / 2 - 8;
            this.iconY = this.height / 2 - 8;
            int scale = new net.minecraft.client.gui.ScaledResolution(mc, mc.displayWidth, mc.displayHeight)
                .getScaleFactor();
            Mouse
                .setCursorPosition(this.iconX * scale + 8 * scale, mc.displayHeight - (this.iconY * scale + 8 * scale));
        }

        @Override
        public void drawScreen(int mouseX, int mouseY, float partialTicks) {
            this.drawFrames++;
            Gui.drawRect(0, 0, width, height, 0xFF202020);
            itemRender.renderItemAndEffectIntoGUI(
                fontRendererObj,
                Minecraft.getMinecraft()
                    .getTextureManager(),
                this.scenario.stack,
                this.iconX,
                this.iconY);
            itemRender.renderItemOverlayIntoGUI(
                fontRendererObj,
                Minecraft.getMinecraft()
                    .getTextureManager(),
                this.scenario.stack,
                this.iconX,
                this.iconY);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            renderToolTip(this.scenario.stack, this.iconX + 8, this.iconY + 8);
        }

        @Override
        public boolean doesGuiPauseGame() {
            return false;
        }
    }
}
