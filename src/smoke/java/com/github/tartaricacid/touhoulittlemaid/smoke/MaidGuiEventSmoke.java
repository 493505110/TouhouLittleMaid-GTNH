package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.MinecraftForge;

import com.github.tartaricacid.touhoulittlemaid.api.event.client.MaidContainerGuiEvent;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.gui.AbstractMaidContainerGui;
import com.github.tartaricacid.touhoulittlemaid.gui.GuiMaid;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** MIT. Native acceptance smoke for the 1.7.10 maid GUI extension events. */
@SideOnly(Side.CLIENT)
@Mod(
    modid = "tlm_maid_gui_event_smoke",
    name = "Maid GUI event acceptance smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidGuiEventSmoke {

    private static final String MODE = "maid-gui-events";
    private static final String BUTTON_NAME = "smoke.button";

    private int ticks;
    private int initEvents;
    private int renderEvents;
    private int tooltipEvents;
    private int eventOrder;
    private int firstInitLeft;
    private int firstInitTop;
    private int buttonClicks;
    private boolean mapButtonSeen;
    private boolean buttonListSeen;
    private boolean clickSent;
    private boolean done;
    private boolean additionTooltipRendered;
    private EntityMaid serverMaid;
    private int entityId = -1;
    private GuiMaid gui;
    private GuiButton injectedButton;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        if (!MODE.equals(System.getProperty("tlm.client.mode"))) return;
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void server(TickEvent.ServerTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END) return;
        try {
            WorldServer world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            if (world.playerEntities.isEmpty() || this.serverMaid != null) return;
            EntityPlayer player = (EntityPlayer) world.playerEntities.get(0);
            world.getGameRules()
                .setOrCreateGameRule("doMobSpawning", "false");
            world.getGameRules()
                .setOrCreateGameRule("doDaylightCycle", "false");
            world.setWorldTime(1000);
            int x = (int) Math.floor(player.posX);
            int y = (int) Math.floor(player.posY);
            int z = (int) Math.floor(player.posZ);
            for (int dx = -2; dx <= 3; dx++) for (int dz = -2; dz <= 2; dz++) {
                world.setBlock(x + dx, y - 1, z + dz, Blocks.stone);
            }
            this.serverMaid = new EntityMaid(world);
            this.serverMaid.setPosition(player.posX + 1, player.posY, player.posZ);
            this.serverMaid.setMaidOwner(player);
            this.serverMaid.setSitting(true);
            this.serverMaid.setPickupEnabled(false);
            require(world.spawnEntityInWorld(this.serverMaid), "spawn GUI event maid");
            this.entityId = this.serverMaid.getEntityId();
        } catch (Throwable failure) {
            fail(failure);
        }
    }

    @SubscribeEvent
    public void client(TickEvent.ClientTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            ++this.ticks;
            mc.gameSettings.guiScale = 1;
            mc.gameSettings.pauseOnLostFocus = false;
            mc.gameSettings.limitFramerate = 120;
            if (this.ticks == 40) {
                mc.launchIntegratedServer(
                    "MaidGuiEvents-" + System.currentTimeMillis(),
                    "Maid GUI event acceptance",
                    new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            }
            require(this.ticks < 9000, "GUI event smoke timeout");
            if (mc.theWorld == null || mc.thePlayer == null || this.entityId < 0) return;
            if (!(mc.theWorld.getEntityByID(this.entityId) instanceof EntityMaid maid)) return;
            if (this.gui == null) {
                this.gui = new GuiMaid(mc.thePlayer.inventory, maid) {

                    @Override
                    protected void renderAdditionTooltip(int mouseX, int mouseY) {
                        super.renderAdditionTooltip(mouseX, mouseY);
                        MaidGuiEventSmoke.this.additionTooltipRendered = true;
                    }
                };
                mc.displayGuiScreen(this.gui);
                require(mc.currentScreen == this.gui, "open native maid GUI");
                return;
            }
            require(mc.currentScreen == this.gui, "GUI event screen remains open");
            if (this.renderEvents < 4 || this.tooltipEvents < 4) return;
            require(this.initEvents == 1, "one Init event per GUI open");
            require(this.eventOrder == 3, "Init, Render and Tooltip order");
            require(this.firstInitLeft > 0, "Init left coordinate");
            require(this.firstInitTop > 0, "Init top coordinate");
            require(this.mapButtonSeen, "injected button remains in event map");
            require(this.buttonListSeen, "injected button enters GuiScreen button list");
            if (!this.clickSent) {
                var click = GuiScreen.class.getDeclaredMethod("mouseClicked", int.class, int.class, int.class);
                click.setAccessible(true);
                click.invoke(this.gui, this.injectedButton.xPosition + 1, this.injectedButton.yPosition + 1, 0);
                this.clickSent = true;
                return;
            }
            require(this.buttonClicks == 1, "injected button click callback runs exactly once");
            require(buttonIdsUnique(this.gui), "injected button receives a unique 1.7.10 ID");
            Path screenshot = mc.mcDataDir.toPath()
                .resolve("screenshots")
                .resolve("maid-gui-events.png");
            ScreenShotHelper.saveScreenshot(
                mc.mcDataDir,
                "maid-gui-events.png",
                mc.displayWidth,
                mc.displayHeight,
                mc.getFramebuffer());
            require(Files.isRegularFile(screenshot), "GUI event screenshot exists");
            Files.write(Paths.get("result.txt"), "PASS".getBytes(StandardCharsets.UTF_8));
            System.out.println(
                "MAID_GUI_EVENTS_PASS init=" + this.initEvents
                    + " render="
                    + this.renderEvents
                    + " tooltip="
                    + this.tooltipEvents
                    + " button="
                    + this.injectedButton.id);
            this.done = true;
            mc.shutdown();
        } catch (Throwable failure) {
            fail(failure);
        }
    }

    @SubscribeEvent
    public void init(MaidContainerGuiEvent.Init event) {
        if (!(event.getGui() instanceof GuiMaid)) return;
        this.initEvents++;
        this.eventOrder = Math.max(this.eventOrder, 1);
        this.firstInitLeft = event.getLeftPos();
        this.firstInitTop = event.getTopPos();
        this.injectedButton = new GuiButton(29001, event.getLeftPos() + 218, event.getTopPos() + 225, 28, 16, "EXT");
        event.addButton(BUTTON_NAME, this.injectedButton, () -> this.buttonClicks++);
        require(this.injectedButton.id != 29001, "extension button ID is allocated by the GUI");
        this.mapButtonSeen = event.hasButton(BUTTON_NAME);
        require(
            event.getGui()
                .getEventAddButtons() == this.gui.getEventAddButtons(),
            "Init shares live button map");
    }

    @SubscribeEvent
    public void render(MaidContainerGuiEvent.Render event) {
        if (!(event.getGui() instanceof GuiMaid)) return;
        this.renderEvents++;
        require(this.eventOrder >= 1, "Render follows Init");
        this.eventOrder = Math.max(this.eventOrder, 2);
        this.mapButtonSeen |= event.hasButton(BUTTON_NAME) && event.getButton(BUTTON_NAME) == this.injectedButton;
        require(
            event.getGui()
                .getEventAddButtons() == this.gui.getEventAddButtons(),
            "Render shares live button map");
    }

    @SubscribeEvent
    public void tooltip(MaidContainerGuiEvent.Tooltip event) {
        if (!(event.getGui() instanceof GuiMaid)) return;
        require(this.additionTooltipRendered, "Tooltip follows subtype tooltip hook");
        this.tooltipEvents++;
        require(this.eventOrder >= 2, "Tooltip follows Render");
        this.eventOrder = Math.max(this.eventOrder, 3);
        this.mapButtonSeen |= event.hasButton(BUTTON_NAME);
        this.buttonListSeen |= buttonListContains(event.getGui(), this.injectedButton);
        require(
            event.getGui()
                .getEventAddButtons() == this.gui.getEventAddButtons(),
            "Tooltip shares live button map");
    }

    @SuppressWarnings("unchecked")
    private static boolean buttonListContains(AbstractMaidContainerGui gui, GuiButton target) {
        if (target == null) return false;
        try {
            Field field = GuiScreen.class.getDeclaredField("buttonList");
            field.setAccessible(true);
            List<GuiButton> buttons = (List<GuiButton>) field.get(gui);
            return buttons.contains(target);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("read 1.7.10 GuiScreen button list", failure);
        }
    }

    @SuppressWarnings("unchecked")
    private static boolean buttonIdsUnique(AbstractMaidContainerGui gui) {
        try {
            Field field = GuiScreen.class.getDeclaredField("buttonList");
            field.setAccessible(true);
            List<GuiButton> buttons = (List<GuiButton>) field.get(gui);
            return buttons.stream()
                .map(button -> button.id)
                .distinct()
                .count() == buttons.size();
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("read 1.7.10 GuiScreen button list", failure);
        }
    }

    private void fail(Throwable failure) {
        failure.printStackTrace();
        this.done = true;
        Minecraft.getMinecraft()
            .shutdown();
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
