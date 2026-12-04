package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Method;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.client.MinecraftForgeClient;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderMaid;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.geckolayer.GeckoLayerMaidBackpack;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.gui.GuiMaid;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidGuiHandler;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** MIT. Native OpenGL, actual resource loader, custom GUI, and extension item-transform regression. */
@SideOnly(Side.CLIENT)
public final class BackpackExtensionClientSmoke {

    private int ticks;
    private int stage;
    private int stageTick;
    private volatile int entityId = -1;
    private volatile Throwable serverFailure;
    private volatile boolean done;
    private volatile boolean requestGui;
    private volatile boolean requestUpdate;
    private EntityMaid serverMaid;
    private boolean opened;

    static void install() {
        FMLCommonHandler.instance()
            .bus()
            .register(new BackpackExtensionClientSmoke());
    }

    @SubscribeEvent
    public void server(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END) return;
        try {
            WorldServer world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            if (world.playerEntities.isEmpty()) return;
            EntityPlayer owner = (EntityPlayer) world.playerEntities.get(0);
            if (serverMaid != null) {
                BackpackExtensionFixture.Data data = (BackpackExtensionFixture.Data) serverMaid.getBackpackData();
                if (requestGui && !opened) {
                    data.value = 456;
                    owner.openGui(
                        TouhouLittleMaid.INSTANCE,
                        MaidGuiHandler.BACKPACK,
                        world,
                        entityId,
                        Item.getIdFromItem(BackpackExtensionFixture.ITEM),
                        0);
                    require(
                        owner.openContainer instanceof BackpackExtensionFixture.ProbeContainer,
                        "real FML opening uses custom server container");
                    opened = true;
                }
                if (requestUpdate) data.value = 789;
                return;
            }
            BackpackExtensionFixture
                .verifyAddonJar("integrated-server", BackpackExtensionClientSmoke.class, ProbeGui.class);
            EntityMaid maid = new EntityMaid(world);
            maid.setPosition(owner.posX + 1, owner.posY, owner.posZ);
            maid.setMaidOwner(owner);
            maid.setSitting(true);
            maid.setPickupEnabled(false);
            maid.setMaidBackpackId(BackpackExtensionFixture.ID);
            require(world.spawnEntityInWorld(maid), "extension client fixture spawned");
            serverMaid = maid;
            entityId = maid.getEntityId();
        } catch (Throwable failure) {
            serverFailure = failure;
        }
    }

    @SubscribeEvent
    public void client(TickEvent.ClientTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            ++ticks;
            if (ticks == 1)
                BackpackExtensionFixture.verifyAddonJar("client", BackpackExtensionClientSmoke.class, ProbeGui.class);
            mc.gameSettings.pauseOnLostFocus = false;
            mc.gameSettings.limitFramerate = 120;
            mc.gameSettings.renderDistanceChunks = 3;
            if (ticks == 40) mc.launchIntegratedServer(
                "BackpackExtension-" + System.currentTimeMillis(),
                "Backpack extension",
                new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            if (serverFailure != null) throw new AssertionError("integrated server fixture", serverFailure);
            if (mc.theWorld != null && mc.thePlayer != null && entityId >= 0) {
                Object entity = mc.theWorld.getEntityByID(entityId);
                if (entity instanceof EntityMaid maid && BackpackExtensionFixture.ID.equals(maid.getMaidBackpackId())) {
                    if (stage == 0) {
                        checkRendering(maid);
                        Object gui = new MaidGuiHandler().getClientGuiElement(
                            MaidGuiHandler.BACKPACK,
                            mc.thePlayer,
                            mc.theWorld,
                            entityId,
                            Item.getIdFromItem(BackpackExtensionFixture.ITEM),
                            0);
                        require(gui instanceof ProbeGui, "custom client GUI provider dispatched");
                        requestGui = true;
                        stage = 1;
                        stageTick = ticks;
                    } else if (stage == 1 && mc.currentScreen instanceof ProbeGui
                        && ((BackpackExtensionFixture.Data) maid.getBackpackData()).value == 456) {
                            require(
                                mc.thePlayer.openContainer instanceof com.github.tartaricacid.touhoulittlemaid.gui.MaidBackpackContainer,
                                "native client open container installed");
                            requestUpdate = true;
                            stage = 2;
                            stageTick = ticks;
                        } else if (stage == 2 && ticks - stageTick > 30
                            && ((BackpackExtensionFixture.Data) maid.getBackpackData()).value == 789) {
                                require(mc.currentScreen instanceof ProbeGui, "custom native GUI remains open");
                                ScreenShotHelper.saveScreenshot(
                                    mc.mcDataDir,
                                    mc.displayWidth,
                                    mc.displayHeight,
                                    mc.getFramebuffer());
                                Files.write(Paths.get("result.txt"), "PASS".getBytes(StandardCharsets.UTF_8));
                                System.out.println(
                                    "MAID_BACKPACK_EXTENSION_CLIENT_PASS models=" + BackpackExtensionFixture.models
                                        + " textures="
                                        + BackpackExtensionFixture.textures
                                        + " offsets="
                                        + BackpackExtensionFixture.offsets);
                                mc.displayGuiScreen(null);
                                done = true;
                                mc.shutdown();
                            }
                }
            }
            require(ticks < 12000, "client fixture timeout");
        } catch (Throwable failure) {
            System.out.println("MAID_BACKPACK_EXTENSION_CLIENT_FAIL stage=" + stage);
            failure.printStackTrace();
            done = true;
            mc.shutdown();
        }
    }

    private static void checkRendering(EntityMaid source) throws Exception {
        EntityMaid maid = new EntityMaid(source.worldObj);
        maid.setMaidBackpackId(BackpackExtensionFixture.ID);
        maid.setShowBackpack(true);
        maid.setShowBackItem(true);
        require(
            StaticGeoModelLoader.get(BackpackExtensionFixture.BACKPACK.getBackpackModel()) != null,
            "custom geometry resolved through actual loader");
        int mode = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        try {
            GL11.glLoadIdentity();
            float[] original = matrix();
            int models = BackpackExtensionFixture.models;
            int textures = BackpackExtensionFixture.textures;
            GeckoLayerMaidBackpack.render(maid);
            require(
                BackpackExtensionFixture.models == models + 1 && BackpackExtensionFixture.textures == textures + 1,
                "real backpack layer uses custom geometry and texture callbacks");
            sameMatrix(original, matrix(), "custom model matrix restored");
            maid.setShowBackpack(false);
            GeckoLayerMaidBackpack.render(maid);
            require(BackpackExtensionFixture.models == models + 1, "hidden custom backpack skips callbacks");
            maid.setShowBackpack(true);
            List<float[]> captured = new ArrayList<>();
            MinecraftForgeClient.registerItemRenderer(BackpackExtensionFixture.DISPLAY, new IItemRenderer() {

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
                    captured.add(matrix());
                }
            });
            maid.getDataWatcher()
                .updateObject(31, new ItemStack(BackpackExtensionFixture.DISPLAY));
            RenderMaid renderer = new RenderMaid();
            renderer.setRenderManager(RenderManager.instance);
            Method renderItem = RenderMaid.class.getDeclaredMethod("renderBackItem", EntityMaid.class, boolean.class);
            renderItem.setAccessible(true);
            int offsets = BackpackExtensionFixture.offsets;
            BackpackExtensionFixture.translateDisplay = false;
            renderItem.invoke(renderer, maid, true);
            BackpackExtensionFixture.translateDisplay = true;
            renderItem.invoke(renderer, maid, true);
            require(
                captured.size() == 2 && BackpackExtensionFixture.offsets == offsets + 2,
                "offset hook reaches actual item rendering");
            float[] before = captured.get(0), after = captured.get(1);
            float[] offset = { 0.5F, 0.25F, -0.125F };
            for (int axis = 0; axis < 3; axis++) require(
                Math.abs(after[12 + axis] - before[12 + axis] - offset[axis]) < 0.0001F,
                "custom item transform axis=" + axis);
            sameMatrix(original, matrix(), "custom display matrix restored");
            maid.setShowBackItem(false);
            renderItem.invoke(renderer, maid, true);
            require(captured.size() == 2, "display hidden before custom callback");
        } finally {
            BackpackExtensionFixture.translateDisplay = true;
            GL11.glPopMatrix();
            GL11.glMatrixMode(mode);
            GL11.glPopAttrib();
        }
        System.out.println("MAID_BACKPACK_EXTENSION_GL_MODEL_OFFSET_PASS");
    }

    private static float[] matrix() {
        FloatBuffer buffer = BufferUtils.createFloatBuffer(16);
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, buffer);
        float[] result = new float[16];
        buffer.get(result);
        return result;
    }

    private static void sameMatrix(float[] expected, float[] actual, String message) {
        for (int i = 0; i < 16; i++) require(Math.abs(expected[i] - actual[i]) < 0.0001F, message + " element=" + i);
    }

    private static void require(boolean condition, String message) {
        BackpackExtensionFixture.require(condition, message);
    }

    static final class ProbeGui extends GuiMaid {

        ProbeGui(EntityPlayer player, EntityMaid maid) {
            super(player.inventory, maid, BackpackExtensionFixture.BACKPACK);
        }
    }
}
