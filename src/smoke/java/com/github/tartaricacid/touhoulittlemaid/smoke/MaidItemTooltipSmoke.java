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

import com.github.tartaricacid.touhoulittlemaid.item.ItemPicnicBasket;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.gtnewhorizon.gtnhlib.client.event.RenderTooltipEvent;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** MIT. Native GuiScreen.renderToolTip acceptance for picnic basket contents. */
@SideOnly(Side.CLIENT)
@Mod(
    modid = "tlm_item_tooltip_smoke",
    name = "Item tooltip acceptance smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidItemTooltipSmoke {

    private final List<Scenario> scenarios = new ArrayList<>();
    private int ticks;
    private int phase;
    private int tooltipEvents;
    private boolean alternativeSeen;
    private boolean alternativeInvoked;
    private int eventX;
    private int eventY;
    private boolean done;
    private Throwable failure;
    private TooltipScreen screen;
    private Scenario active;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        if (!"item-tooltip".equals(System.getProperty("tlm.client.mode"))) return;
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void tooltip(RenderTooltipEvent event) {
        if (this.active == null || event.itemStack == null
            || event.itemStack.getItem() != this.active.basket.getItem()) {
            return;
        }
        this.tooltipEvents++;
        this.eventX = event.x;
        this.eventY = event.y;
        if (event.itemStack == null || event.itemStack.getItem() != ModItems.PICNIC_BASKET) return;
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
                    "ItemTooltip-" + System.currentTimeMillis(),
                    "Item tooltip acceptance",
                    new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            }
            require(this.ticks < 12000, "item tooltip smoke timeout");
            if (mc.theWorld == null || mc.thePlayer == null) return;
            if (this.scenarios.isEmpty()) buildScenarios(mc.thePlayer);
            if (this.phase >= this.scenarios.size()) {
                finish(mc);
                return;
            }
            if (this.screen == null) {
                this.active = this.scenarios.get(this.phase);
                mc.gameSettings.guiScale = this.active.guiScale;
                if (this.active.width != mc.displayWidth || this.active.height != mc.displayHeight) {
                    mc.resize(this.active.width, this.active.height);
                }
                this.tooltipEvents = 0;
                this.alternativeSeen = false;
                this.alternativeInvoked = false;
                this.screen = new TooltipScreen(this.active);
                mc.displayGuiScreen(this.screen);
                this.screen.moveCursorToBasket(mc);
            } else if (mc.currentScreen != this.screen) {
                throw new AssertionError("tooltip screen closed during " + this.active.name);
            } else if (this.screen.drawFrames >= 4) {
                capture(mc, this.active);
                this.screen = null;
                this.active = null;
                this.phase++;
            }
        } catch (Throwable throwable) {
            this.failure = throwable;
            System.out.println("MAID_ITEM_TOOLTIP_FAIL phase=" + this.phase);
            throwable.printStackTrace();
            this.done = true;
            mc.shutdown();
        }
    }

    private void buildScenarios(EntityPlayer player) {
        this.scenarios
            .add(new Scenario("empty", basket(new ItemStack[ItemPicnicBasket.SLOT_COUNT]), 854, 480, 1, 425, 240, 0));
        this.scenarios.add(new Scenario("stacked-nbt-right", basket(stackedContents()), 854, 480, 1, 800, 180, 1));
        this.scenarios.add(new Scenario("sparse-left", basket(sparseContents()), 854, 480, 1, 24, 180, 3));
        this.scenarios.add(new Scenario("full-320x240", basket(fullContents()), 320, 240, 1, 280, 110, 9));
        this.scenarios.add(new Scenario("ordinary-item", new ItemStack(Items.diamond), 854, 480, 1, 425, 240, -1));
        require(player.getEntityWorld() == Minecraft.getMinecraft().theWorld, "tooltip player world ready");
    }

    private static ItemStack basket(ItemStack[] contents) {
        ItemStack basket = new ItemStack(ModItems.PICNIC_BASKET);
        NBTTagCompound marker = new NBTTagCompound();
        marker.setString("SmokeBasket", "preserve");
        basket.setTagCompound(marker);
        ItemPicnicBasket.writeContainer(basket, contents);
        return basket;
    }

    private static ItemStack[] stackedContents() {
        ItemStack[] contents = new ItemStack[ItemPicnicBasket.SLOT_COUNT];
        ItemStack apples = new ItemStack(Items.apple, 32);
        NBTTagCompound marker = new NBTTagCompound();
        marker.setString("SmokeStack", "stacked-nbt");
        marker.setInteger("SmokeValue", 170);
        apples.setTagCompound(marker);
        contents[0] = apples;
        return contents;
    }

    private static ItemStack[] sparseContents() {
        ItemStack[] contents = new ItemStack[ItemPicnicBasket.SLOT_COUNT];
        contents[1] = new ItemStack(Items.bread, 4);
        contents[5] = new ItemStack(Items.golden_apple, 2);
        contents[8] = new ItemStack(Items.mushroom_stew);
        return contents;
    }

    private static ItemStack[] fullContents() {
        ItemStack[] contents = new ItemStack[ItemPicnicBasket.SLOT_COUNT];
        for (int i = 0; i < contents.length; i++) {
            contents[i] = new ItemStack(i % 2 == 0 ? Items.apple : Items.bread, i + 1);
        }
        return contents;
    }

    private void capture(Minecraft mc, Scenario scenario) throws Exception {
        require(this.screen.scenario == scenario, "active tooltip screen matches scenario: " + scenario.name);
        require(this.screen.drawFrames >= 4, "scenario screen rendered four frames: " + scenario.name);
        require(
            scenario.iconX == Math.max(0, Math.min(scenario.x - 8, this.screen.width - 16)),
            "scenario icon position applied: " + scenario.name);
        require(this.eventX >= 0 && this.eventX < this.screen.width, "hover x inside GUI: " + scenario.name);
        require(this.eventY >= 0 && this.eventY < this.screen.height, "hover y inside GUI: " + scenario.name);
        String before = scenario.basket.stackTagCompound == null ? "" : scenario.basket.stackTagCompound.toString();
        int beforeSize = scenario.basket.stackSize;
        String name = "picnic-tooltip-" + scenario.name + ".png";
        ScreenShotHelper.saveScreenshot(mc.mcDataDir, name, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
        Path path = mc.mcDataDir.toPath()
            .resolve("screenshots")
            .resolve(name);
        require(Files.isRegularFile(path), "screenshot file exists: " + name);
        BufferedImage image = ImageIO.read(path.toFile());
        require(
            image != null && image.getWidth() == mc.displayWidth && image.getHeight() == mc.displayHeight,
            "screenshot dimensions: " + name);
        int changed = changedPixels(image, 0x202020);
        require(changed > 20 + scenario.expectedSlots * 6, "tooltip pixels rendered: " + name + "=" + changed);
        require(this.tooltipEvents > 0, "normal GuiScreen tooltip event fired for the hovered item: " + scenario.name);
        if (scenario.expectedSlots < 0) {
            require(!this.alternativeSeen, "ordinary item keeps vanilla tooltip renderer");
        } else {
            require(this.alternativeSeen, "picnic basket alternative renderer installed: " + scenario.name);
            require(this.alternativeInvoked, "picnic basket alternative renderer invoked: " + scenario.name);
        }
        int[] tooltipBounds = scenario.expectedSlots < 0 ? null : findTooltipBounds(image, this.eventY);
        int colored = tooltipBounds == null ? 0
            : colorfulPixels(
                image,
                tooltipBounds[0] + 2,
                tooltipBounds[1] + 12,
                tooltipBounds[2] - tooltipBounds[0] - 3,
                scenario.expectedSlots > 0 ? 20 : 12);
        if (scenario.expectedSlots >= 0) {
            require(tooltipBounds != null, "tooltip border detected: " + scenario.name);
        }
        if (scenario.expectedSlots == 0) {
            require(colored < 20, "empty tooltip has no item icon pixels: " + colored);
        } else if (scenario.expectedSlots > 0) {
            require(colored > scenario.expectedSlots * 8, "stored item icons visible: " + colored);
        }
        String after = scenario.basket.stackTagCompound == null ? "" : scenario.basket.stackTagCompound.toString();
        require(before.equals(after), "basket NBT unchanged: " + scenario.name);
        require(beforeSize == scenario.basket.stackSize, "basket stack size unchanged: " + scenario.name);
        System.out.println(
            "MAID_ITEM_TOOLTIP_SCREENSHOT_PASS name=" + name
                + " events="
                + this.tooltipEvents
                + " drawFrames="
                + this.screen.drawFrames
                + " icon="
                + scenario.iconX
                + ","
                + scenario.iconY
                + " slots="
                + occupiedSlots(scenario.basket)
                + " pixels="
                + changed
                + " colored="
                + colored
                + " size="
                + image.getWidth()
                + "x"
                + image.getHeight());
    }

    private static int changedPixels(BufferedImage image, int base) {
        int count = 0;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int rgb = image.getRGB(x, y) & 0xFFFFFF;
                int distance = Math.abs((rgb >> 16) - (base >> 16)) + Math.abs(((rgb >> 8) & 255) - ((base >> 8) & 255))
                    + Math.abs((rgb & 255) - (base & 255));
                if (distance > 18) count++;
            }
        }
        return count;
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
                    if (width > bestWidth && Math.abs(y - (eventY - 16)) < 64) {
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

    private static int occupiedSlots(ItemStack basket) {
        int count = 0;
        for (ItemStack stack : ItemPicnicBasket.readContainer(basket)) {
            if (stack != null && stack.stackSize > 0) count++;
        }
        return count;
    }

    private void finish(Minecraft mc) throws Exception {
        Files.write(Paths.get("result.txt"), "PASS".getBytes(StandardCharsets.UTF_8));
        System.out.println("MAID_ITEM_TOOLTIP_PASS scenarios=" + this.scenarios.size());
        this.done = true;
        mc.shutdown();
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static final class Scenario {

        private final String name;
        private final ItemStack basket;
        private final int width;
        private final int height;
        private final int guiScale;
        private final int x;
        private final int y;
        private final int expectedSlots;
        private int iconX;
        private int iconY;

        private Scenario(String name, ItemStack basket, int width, int height, int guiScale, int x, int y,
            int expectedSlots) {
            this.name = name;
            this.basket = basket;
            this.width = width;
            this.height = height;
            this.guiScale = guiScale;
            this.x = x;
            this.y = y;
            this.expectedSlots = expectedSlots;
        }
    }

    private static final class TooltipScreen extends GuiScreen {

        private final Scenario scenario;
        private int drawFrames;

        private TooltipScreen(Scenario scenario) {
            this.scenario = scenario;
        }

        private void moveCursorToBasket(Minecraft mc) {
            this.scenario.iconX = Math.max(0, Math.min(this.scenario.x - 8, this.width - 16));
            this.scenario.iconY = Math.max(0, Math.min(this.scenario.y - 8, this.height - 16));
            int scale = new net.minecraft.client.gui.ScaledResolution(mc, mc.displayWidth, mc.displayHeight)
                .getScaleFactor();
            Mouse.setCursorPosition(
                this.scenario.iconX * scale + 8 * scale,
                mc.displayHeight - (this.scenario.iconY * scale + 8 * scale));
        }

        @Override
        public void drawScreen(int mouseX, int mouseY, float partialTicks) {
            this.drawFrames++;
            Gui.drawRect(0, 0, width, height, 0xFF202020);
            itemRender.renderItemAndEffectIntoGUI(
                fontRendererObj,
                Minecraft.getMinecraft()
                    .getTextureManager(),
                scenario.basket,
                scenario.iconX,
                scenario.iconY);
            itemRender.renderItemOverlayIntoGUI(
                fontRendererObj,
                Minecraft.getMinecraft()
                    .getTextureManager(),
                scenario.basket,
                scenario.iconX,
                scenario.iconY);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            renderToolTip(scenario.basket, scenario.iconX + 8, scenario.iconY + 8);
        }

        @Override
        public boolean doesGuiPauseGame() {
            return false;
        }
    }
}
