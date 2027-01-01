package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.JarURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;

import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.block.multiblock.MultiBlockAltar;
import com.github.tartaricacid.touhoulittlemaid.capability.PowerCapability;
import com.github.tartaricacid.touhoulittlemaid.crafting.AltarIngredient;
import com.github.tartaricacid.touhoulittlemaid.crafting.AltarRecipe;
import com.github.tartaricacid.touhoulittlemaid.crafting.AltarRecipes;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityAltar;
import com.github.tartaricacid.touhoulittlemaid.util.MultiBlockStructure;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** MIT. Real TwilightForest registration, proprietary NBT, native altar, Anvil reload and client renderer. */
@SideOnly(Side.CLIENT)
@Mod(
    modid = "tlm_real_entity_smoke",
    name = "Real altar entity acceptance",
    version = "1",
    dependencies = "required-after:touhou_little_maid;required-after:TwilightForest")
public final class RealCompatEntitySmoke {

    private static final String CLASS_NAME = "twilightforest.entity.passive.EntityTFTinyBird";
    private static final String RECIPE_ID = "real_compat:tiny_bird";
    private static final String MARKER = "real-third-party-entity-v1";
    private static final String WORLD = "RealCompatEntity";
    private static final Path STATE = Paths.get("real-entity.properties");
    private volatile int entityId = -1;
    private volatile Throwable serverFailure;
    private volatile boolean serverReady;
    private boolean done;
    private boolean cancelOutput;
    private Entity lastOutput;
    private Class<?> entityClass;
    private String registryId;
    private UUID expectedUuid;
    private Properties state;
    private int serverTicks;
    private int clientTicks;
    private int previewFrames;
    private GuiScreen preview;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        verifyRuntime();
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
    }

    private static String phase() {
        return System.getProperty("tlm.realCompat.phase", "write");
    }

    @SubscribeEvent
    public void joining(EntityJoinWorldEvent event) {
        if (!event.world.isRemote && this.entityClass != null && event.entity.getClass() == this.entityClass) {
            this.lastOutput = event.entity;
            if (this.cancelOutput) event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void server(TickEvent.ServerTickEvent event) {
        if (this.done || this.serverReady || event.phase != TickEvent.Phase.END) return;
        try {
            WorldServer world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            if (world.playerEntities.isEmpty()) return;
            ++this.serverTicks;
            EntityPlayer owner = (EntityPlayer) world.playerEntities.get(0);
            world.getGameRules()
                .setOrCreateGameRule("doMobSpawning", "false");
            world.getGameRules()
                .setOrCreateGameRule("doDaylightCycle", "false");
            world.setWorldTime(1000);
            if (this.entityClass == null) resolveRegistration();
            if ("write".equals(phase())) {
                require(!Files.exists(STATE), "write phase needs a fresh isolated run directory");
                Entity output = craftActualAltar(world, owner);
                assertEntity(output, null);
                this.expectedUuid = output.getUniqueID();
                this.state = new Properties();
                this.state.setProperty("registryId", this.registryId);
                this.state.setProperty("class", this.entityClass.getName());
                this.state.setProperty("uuid", this.expectedUuid.toString());
                this.state.setProperty("chunkX", Integer.toString(((int) Math.floor(output.posX)) >> 4));
                this.state.setProperty("chunkZ", Integer.toString(((int) Math.floor(output.posZ)) >> 4));
                world.saveAllChunks(true, null);
                try (OutputStream stream = Files.newOutputStream(STATE)) {
                    this.state.store(stream, "Actual Anvil entity acceptance; second JVM must load this UUID");
                }
                this.entityId = output.getEntityId();
                this.serverReady = true;
                System.out.println(
                    "REAL_COMPAT_ENTITY_ALTAR_WRITE_PASS id=" + this.registryId
                        + " class="
                        + this.entityClass.getName()
                        + " uuid="
                        + this.expectedUuid);
            } else if ("read".equals(phase())) {
                if (this.state == null) {
                    this.state = new Properties();
                    try (InputStream stream = Files.newInputStream(STATE)) {
                        this.state.load(stream);
                    }
                    require(
                        this.registryId.equals(this.state.getProperty("registryId")),
                        "runtime registration unchanged across JVMs");
                    require(CLASS_NAME.equals(this.state.getProperty("class")), "saved third-party class exact");
                    this.expectedUuid = UUID.fromString(this.state.getProperty("uuid"));
                }
                int cx = Integer.parseInt(this.state.getProperty("chunkX")),
                    cz = Integer.parseInt(this.state.getProperty("chunkZ"));
                for (int dx = -1; dx <= 1; dx++)
                    for (int dz = -1; dz <= 1; dz++) world.theChunkProviderServer.loadChunk(cx + dx, cz + dz);
                Entity found = null;
                for (Object value : world.loadedEntityList)
                    if (value instanceof Entity entity && this.expectedUuid.equals(entity.getUniqueID())) {
                        require(found == null, "one persisted UUID, no duplicate entity");
                        found = entity;
                    }
                if (found != null) {
                    assertEntity(found, this.expectedUuid);
                    this.entityId = found.getEntityId();
                    this.serverReady = true;
                    System.out.println(
                        "REAL_COMPAT_ENTITY_ANVIL_RESTART_PASS id=" + this.registryId + " uuid=" + this.expectedUuid);
                }
                require(this.serverTicks < 600, "saved real entity was not restored from Anvil");
            } else throw new AssertionError("Unknown real-entity phase: " + phase());
        } catch (Throwable failure) {
            this.serverFailure = failure;
        }
    }

    private void resolveRegistration() throws Exception {
        require(Loader.isModLoaded("TwilightForest"), "actual TwilightForest mod loaded");
        for (Object value : EntityList.stringToClassMapping.entrySet()) {
            Map.Entry<?, ?> entry = (Map.Entry<?, ?>) value;
            if (entry.getValue() instanceof Class<?>type && CLASS_NAME.equals(type.getName())) {
                require(this.registryId == null, "one exact runtime registry ID for the selected real class");
                this.registryId = entry.getKey()
                    .toString();
                this.entityClass = type;
            }
        }
        require(
            this.entityClass != null && EntityLivingBase.class.isAssignableFrom(this.entityClass),
            "actual tiny-bird registration exists");
        URL location = this.entityClass.getProtectionDomain()
            .getCodeSource()
            .getLocation();
        if ("jar".equals(location.getProtocol()))
            location = ((JarURLConnection) location.openConnection()).getJarFileURL();
        Path source = Paths.get(location.toURI())
            .toRealPath();
        require(
            Files.isRegularFile(source) && source.getFileName()
                .toString()
                .startsWith("TwilightForest-"),
            "third-party class really loaded from its mod JAR: " + source);
        System.out.println(
            "REAL_COMPAT_ENTITY_REGISTRY_PASS actualId=" + this.registryId
                + " actualClass="
                + this.entityClass.getName()
                + " source="
                + source);
    }

    private Entity craftActualAltar(WorldServer world, EntityPlayer owner) throws Exception {
        int ox = ((int) Math.floor(owner.posX)) + 16, oy = 80, oz = (int) Math.floor(owner.posZ);
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) world.theChunkProviderServer.loadChunk((ox >> 4) + dx, (oz >> 4) + dz);
        for (int x = 0; x < 8; x++)
            for (int y = 0; y < 8; y++) for (int z = 0; z < 8; z++) world.setBlockToAir(ox + x, oy + y, oz + z);
        MultiBlockAltar builder = new MultiBlockAltar();
        ForgeDirection direction = ForgeDirection.WEST;
        MultiBlockStructure structure = builder.getStructure(direction);
        for (int x = 0; x < 8; x++) for (int y = 0; y < 6; y++) for (int z = 0; z < 8; z++) {
            int cell = structure.get(x, y, z);
            if (cell == MultiBlockStructure.TORII) world.setBlock(ox + x, oy + y, oz + z, Blocks.wool, 14, 3);
            if (cell == MultiBlockStructure.PILLAR) world.setBlock(ox + x, oy + y, oz + z, Blocks.log, 1, 3);
        }
        require(builder.isMatch(world, ox, oy, oz, direction, structure), "actual altar structure matches");
        builder.build(world, ox, oy, oz, direction, structure);
        int[] offset = builder.getCenterOffset(direction);
        TileEntityAltar core = (TileEntityAltar) world.getTileEntity(ox - offset[0], oy - offset[1], oz - offset[2]);
        int[] positions = core.getCanPlaceItemPosList();
        TileEntityAltar slot = (TileEntityAltar) world.getTileEntity(positions[0], positions[1], positions[2]);
        NBTTagCompound extra = new NBTTagCompound();
        extra.setInteger("BirdType", 2); // Verified in TwilightForest-2.7.45 EntityTFTinyBird write/read NBT bytecode.
        NBTTagCompound forge = new NBTTagCompound();
        forge.setString("RealCompatMarker", MARKER);
        extra.setTag("ForgeData", forge);
        AltarRecipe recipe = AltarRecipe
            .ofEntity(RECIPE_ID, 0.1F, this.registryId, extra, null, "", AltarIngredient.of(Items.carrot, 0));
        int recipeCount = AltarRecipes.getRecipes()
            .size();
        Runnable undo = AltarRecipes.editRecipe(RECIPE_ID, recipe);
        try {
            require(
                AltarRecipes.findMatch(Collections.singletonList(new ItemStack(Items.carrot))) == recipe,
                "unique actual ingredient recipe, no pre-existing script ambiguity");
            owner.capabilities.isCreativeMode = false;
            owner.setSneaking(false);
            owner.inventory.currentItem = 0;
            owner.inventory.setInventorySlotContents(0, new ItemStack(Items.carrot, 3));
            PowerCapability.set(owner, 1);
            this.lastOutput = null;
            this.cancelOutput = true;
            ModBlocks.ALTAR.onBlockActivated(world, positions[0], positions[1], positions[2], owner, 1, 0, 0, 0);
            require(
                this.lastOutput != null && !world.loadedEntityList.contains(this.lastOutput),
                "real third-party spawn canceled before joining world");
            require(
                slot.getStorageItem() != null && slot.getStorageItem()
                    .getItem() == Items.carrot && slot.getStorageItem().stackSize == 1,
                "failure retains exact altar input");
            require(
                owner.getHeldItem().stackSize == 2 && PowerCapability.get(owner) == 1,
                "failure conserves three materials and full P power");
            this.cancelOutput = false;
            this.lastOutput = null;
            ModBlocks.ALTAR.onBlockActivated(world, positions[0], positions[1], positions[2], owner, 1, 0, 0, 0);
            require(
                this.lastOutput != null && world.loadedEntityList.contains(this.lastOutput),
                "real third-party output actually spawned");
            require(
                slot.getStorageItem() == null && owner.getHeldItem().stackSize == 2,
                "success consumes exactly one material");
            require(Math.abs(PowerCapability.get(owner) - 0.9F) < 0.0001F, "success consumes exactly 0.1 P once");
            require(
                extra.getInteger("BirdType") == 2 && MARKER.equals(
                    extra.getCompoundTag("ForgeData")
                        .getString("RealCompatMarker")),
                "recipe NBT remains immutable");
            return this.lastOutput;
        } finally {
            this.cancelOutput = false;
            undo.run();
            require(
                AltarRecipes.getRecipes()
                    .size() == recipeCount,
                "temporary recipe removed, actual pack recipes preserved");
        }
    }

    private void assertEntity(Entity entity, UUID uuid) {
        require(
            entity.getClass() == this.entityClass && this.registryId.equals(EntityList.getEntityString(entity)),
            "actual third-party registered entity type");
        if (uuid != null) require(uuid.equals(entity.getUniqueID()), "Anvil reload preserves original UUID");
        NBTTagCompound saved = new NBTTagCompound();
        entity.writeToNBT(saved);
        require(saved.getInteger("BirdType") == 2, "TwilightForest-specific BirdType retained");
        require(
            MARKER.equals(
                saved.getCompoundTag("ForgeData")
                    .getString("RealCompatMarker")),
            "extra ForgeData survives native save/load");
    }

    @SideOnly(Side.CLIENT)
    @SubscribeEvent
    public void client(TickEvent.ClientTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            ++this.clientTicks;
            mc.gameSettings.guiScale = 1;
            mc.gameSettings.pauseOnLostFocus = false;
            mc.gameSettings.renderDistanceChunks = 3;
            if (this.clientTicks == 40) mc.launchIntegratedServer(
                WORLD,
                "Real third-party entity",
                new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            if (this.serverFailure != null)
                throw new AssertionError("real third-party server fixture", this.serverFailure);
            if (this.serverReady && mc.theWorld != null && mc.thePlayer != null && this.preview == null) {
                Entity entity = mc.theWorld.getEntityByID(this.entityId);
                if (entity instanceof EntityLivingBase living && CLASS_NAME.equals(
                    entity.getClass()
                        .getName())) {
                    NBTTagCompound data = new NBTTagCompound();
                    entity.writeToNBT(data);
                    if (data.getInteger("BirdType") != 2) return;
                    Render renderer = RenderManager.instance.getEntityRenderObject(entity);
                    require(
                        renderer != null && renderer.getClass()
                            .getName()
                            .startsWith("twilightforest."),
                        "real third-party client renderer selected");
                    this.preview = new EntityPreview(living, this.registryId);
                    mc.displayGuiScreen(this.preview);
                    System.out.println(
                        "REAL_COMPAT_ENTITY_CLIENT_RENDERER class=" + renderer.getClass()
                            .getName());
                }
            }
            require(this.clientTicks < 16000, "real third-party client timeout");
        } catch (Throwable failure) {
            fail(mc, failure);
        }
    }

    @SideOnly(Side.CLIENT)
    @SubscribeEvent
    public void render(TickEvent.RenderTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END || this.preview == null) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.currentScreen != this.preview || ++this.previewFrames < 3) return;
        try {
            String name = "real-third-party-entity-" + phase() + ".png";
            ScreenShotHelper.saveScreenshot(mc.mcDataDir, name, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            File file = new File(new File(mc.mcDataDir, "screenshots"), name);
            BufferedImage image = ImageIO.read(file);
            require(image != null, "native screenshot PNG readable");
            int changed = 0, cx = image.getWidth() / 2, cy = image.getHeight() / 2;
            for (int x = cx - 80; x < cx + 80; x++)
                for (int y = cy - 80; y < cy + 80; y++) if ((image.getRGB(x, y) & 0xFFFFFF) != 0x17191D) changed++;
            require(changed > 25, "actual third-party entity has visible preview pixels: " + changed);
            verifyRuntime();
            System.out.println(
                "REAL_COMPAT_ENTITY_CLIENT_RENDER_PASS phase=" + phase()
                    + " nonBackgroundPixels="
                    + changed
                    + " file="
                    + file.getAbsolutePath());
            Files.write(Paths.get("result.txt"), "PASS".getBytes(StandardCharsets.UTF_8));
            this.done = true;
            mc.displayGuiScreen(null);
            mc.shutdown();
        } catch (Throwable failure) {
            fail(mc, failure);
        }
    }

    @SideOnly(Side.CLIENT)
    private void fail(Minecraft mc, Throwable failure) {
        this.done = true;
        System.out.println("REAL_COMPAT_ENTITY_FAIL phase=" + phase());
        failure.printStackTrace();
        mc.shutdown();
    }

    @SideOnly(Side.CLIENT)
    private static final class EntityPreview extends GuiScreen {

        private final EntityLivingBase entity;
        private final String id;

        private EntityPreview(EntityLivingBase entity, String id) {
            this.entity = entity;
            this.id = id;
        }

        @Override
        public void drawScreen(int mouseX, int mouseY, float partialTicks) {
            drawRect(0, 0, this.width, this.height, 0xFF17191D);
            drawCenteredString(this.fontRendererObj, this.id, this.width / 2, 20, 0xFFFFFF);
            drawCenteredString(
                this.fontRendererObj,
                this.entity.getClass()
                    .getName(),
                this.width / 2,
                35,
                0xBBBBBB);
            GuiInventory.func_147046_a(this.width / 2, this.height / 2 + 50, 90, -25, -20, this.entity);
            drawCenteredString(
                this.fontRendererObj,
                "Java " + System.getProperty("java.version") + " / actual TwilightForest renderer",
                this.width / 2,
                this.height - 24,
                0xFFFFFF);
        }

        @Override
        public boolean doesGuiPauseGame() {
            return false;
        }
    }

    private static void verifyRuntime() {
        int actual = Runtime.version()
            .feature();
        int expected = Integer.getInteger("tlm.realCompat.expectedJava", 0);
        require(actual >= 17 && actual <= 25, "runtime outside project target: " + actual);
        require(expected == 0 || actual == expected, "actual JVM differs from expected: " + actual + " / " + expected);
        System.out.println(
            "REAL_COMPAT_RUNTIME java=" + System.getProperty("java.version")
                + " home="
                + System.getProperty("java.home"));
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
