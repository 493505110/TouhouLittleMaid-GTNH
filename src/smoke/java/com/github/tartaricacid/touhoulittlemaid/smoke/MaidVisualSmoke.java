package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.entity.RenderPainting;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityPainting;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.S10PacketSpawnPainting;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.DamageSource;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;

import com.github.tartaricacid.touhoulittlemaid.client.resource.WineFoxPaintingTexture;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidSchedule;
import com.github.tartaricacid.touhoulittlemaid.init.InitPainting;
import com.github.tartaricacid.touhoulittlemaid.task.TaskFishing;
import com.github.tartaricacid.touhoulittlemaid.task.TaskIdle;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.netty.buffer.Unpooled;

/** MIT. Native client checks for cast icons, carrier arms, vanilla painting packets, atlas and reload. */
public final class MaidVisualSmoke {

    private final int[] paintingIds = new int[4];
    private final List<EntityPainting> paintings = new ArrayList<>();
    private final ModelBiped model = new ModelBiped();
    private EntityMaid maid;
    private EntityPlayer player;
    private WorldServer world;
    private volatile int maidId = -1;
    private volatile int request;
    private volatile int applied;
    private volatile int worldTicks;
    private volatile Throwable failure;
    private int ticks;
    private int phase;
    private int delay;
    private boolean finished;

    @SubscribeEvent
    public void server(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || failure != null || finished) return;
        try {
            world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            if (world.playerEntities.isEmpty()) return;
            if (maid == null) setup();
            ++worldTicks;
            if (request == applied) return;
            if (request == 1) {
                maid.setSitting(false);
                check(maid.setTask(TaskFishing.ID), "select real fishing task");
            } else if (request == 2) {
                check(maid.setTask(TaskIdle.ID), "switch away from fishing");
                maid.setSitting(true);
            } else if (request == 3) {
                maid.mountEntity(null);
                maid.setSitting(false);
                maid.mountEntity(player);
            } else if (request == 4) {
                maid.mountEntity(null);
                maid.setSitting(true);
                maid.setPosition(0.5, 80, 4.5);
                player.setPositionAndUpdate(9, 80, 17);
            } else if (request == 5) {
                EntityPainting painting = paintings.get(3);
                player.capabilities.isCreativeMode = false;
                int before = paintingDrops();
                check(painting.attackEntityFrom(DamageSource.causePlayerDamage(player), 1), "break painting");
                check(painting.isDead && paintingDrops() == before + 1, "one vanilla painting dropped");
                System.out.println("MAID_PAINTING_SURVIVAL_DROP_PASS");
            }
            applied = request;
        } catch (Throwable error) {
            fail(error);
        }
    }

    private void setup() throws Exception {
        player = (EntityPlayer) world.playerEntities.get(0);
        world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        world.getGameRules()
            .setOrCreateGameRule("doDaylightCycle", "false");
        world.setWorldTime(6000);
        for (int x = -2; x <= 4; x++) for (int z = -2; z <= 3; z++) world.theChunkProviderServer.loadChunk(x, z);
        for (int x = -10; x <= 45; x++) for (int z = -6; z <= 22; z++) world.setBlock(x, 79, z, Blocks.stone);
        for (int x = -2; x <= 2; x++) for (int z = 6; z <= 10; z++) {
            world.setBlock(x, 78, z, Blocks.stone);
            world.setBlock(x, 79, z, Blocks.water);
        }
        player.capabilities.isCreativeMode = true;
        player.setPositionAndUpdate(0.5, 80, 0.5);
        EntityChair chair = new EntityChair(world, 0.5, 80, 4.5, 180);
        check(world.spawnEntityInWorld(chair), "chair spawned");
        maid = new EntityMaid(world);
        maid.setMaidOwner(player);
        maid.setSchedule(MaidSchedule.ALL);
        maid.setPickupEnabled(false);
        maid.setSitting(true);
        maid.setPosition(0.5, 80, 4.5);
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.fishing_rod));
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.OFF_HAND, new ItemStack(Items.fishing_rod));
        check(world.spawnEntityInWorld(maid), "maid spawned");
        maid.mountEntity(chair);
        for (int direction = 0; direction < 4; direction++) {
            int x = 8 + direction * 8;
            int z = 12;
            for (int along = -3; along <= 3; along++) for (int y = 80; y <= 85; y++) world
                .setBlock(x + (direction % 2 == 0 ? along : 0), y, z + (direction % 2 == 1 ? along : 0), Blocks.planks);
            EntityPainting painting = null;
            for (int attempt = 0; attempt < 512; attempt++) {
                EntityPainting candidate = new EntityPainting(world, x, 82, z, direction);
                if (candidate.art == InitPainting.WINE_FOX) {
                    painting = candidate;
                    break;
                }
            }
            check(
                painting != null && painting.onValidSurface(),
                "wine fox in vanilla random selection direction=" + direction);
            check(painting.getWidthPixels() == 32 && painting.getHeightPixels() == 48, "2 by 3 painting");
            NBTTagCompound tag = new NBTTagCompound();
            check(painting.writeToNBTOptional(tag), "vanilla painting writes entity NBT");
            check("tlm_wine_fox".equals(tag.getString("Motive")), "stable legacy wine fox title");
            EntityPainting restored = (EntityPainting) EntityList.createEntityFromNBT(tag, world);
            check(
                restored.art == InitPainting.WINE_FOX && restored.hangingDirection == direction
                    && restored.onValidSurface(),
                "vanilla NBT roundtrip");
            PacketBuffer buffer = new PacketBuffer(Unpooled.buffer());
            try {
                new S10PacketSpawnPainting(painting).writePacketData(buffer);
                S10PacketSpawnPainting decoded = new S10PacketSpawnPainting();
                decoded.readPacketData(buffer);
                check("tlm_wine_fox".equals(decoded.func_148961_h()), "spawn title matches saved motive");
                check(buffer.readableBytes() == 0, "spawn packet within vanilla motive length limit");
            } finally {
                buffer.release();
            }
            check(world.spawnEntityInWorld(painting), "painting spawned");
            paintingIds[direction] = painting.getEntityId();
            paintings.add(painting);
        }
        EntityPainting unsupported = new EntityPainting(world, -8, 83, -3, 0);
        unsupported.art = InitPainting.WINE_FOX;
        unsupported.setDirection(0);
        check(!unsupported.onValidSurface(), "unsupported painting rejected");
        System.out.println("MAID_PAINTING_VANILLA_PASS directions=4 nbt=4 packets=4");
        maidId = maid.getEntityId();
    }

    @SubscribeEvent
    public void client(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || finished) return;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            check(failure == null, "server checks passed");
            mc.gameSettings.pauseOnLostFocus = false;
            if (++ticks == 40) mc.launchIntegratedServer(
                "MaidVisual-" + System.currentTimeMillis(),
                "Maid visual alignment",
                new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            check(ticks < 2400, "visual alignment timeout phase=" + phase);
            if (mc.theWorld == null || mc.thePlayer == null) return;
            mc.displayGuiScreen(null);
            if (worldTicks < 40 || maidId < 0) return;
            EntityMaid clientMaid = (EntityMaid) mc.theWorld.getEntityByID(maidId);
            if (clientMaid == null || clientMaid.getHeldItem() == null) return;
            if (phase < 3) {
                mc.thePlayer.rotationYaw = 0;
                mc.thePlayer.rotationPitch = 5;
            }
            if (delay > 0) {
                --delay;
                return;
            }
            ItemStack rod = clientMaid.getHeldItem();
            if (phase == 0) {
                check(!clientMaid.hasFishingHook(), "no cast at rest");
                check(clientMaid.getItemIcon(rod, 0) != Items.fishing_rod.func_94597_g(), "uncast icon");
                screenshot("01-rod-uncast.png");
                request = 1;
                phase++;
                delay = 10;
            } else if (phase == 1 && clientMaid.hasFishingHook()) {
                check(
                    clientMaid.getItemIcon(rod, 0) == Items.fishing_rod.func_94597_g(),
                    "real synced hook selects cast icon");
                ItemStack offhand = clientMaid.getMaidInventory()
                    .getStackInSlot(MaidInventory.OFF_HAND);
                check(
                    offhand != null && clientMaid.getItemIcon(offhand, 0) != Items.fishing_rod.func_94597_g(),
                    "offhand stays uncast");
                check(
                    clientMaid.getItemIcon(rod.copy(), 0) != Items.fishing_rod.func_94597_g(),
                    "display copy stays uncast");
                screenshot("02-rod-cast.png");
                System.out.println("MAID_CAST_ICON_PASS main=cast offhand=uncast copy=uncast");
                request = 2;
                phase++;
                delay = 10;
            } else if (phase == 2 && applied == 2 && !clientMaid.hasFishingHook()) {
                check(
                    clientMaid.getItemIcon(rod, 0) != Items.fishing_rod.func_94597_g(),
                    "task switch clears cast icon");
                screenshot("03-rod-retracted.png");
                request = 3;
                phase++;
                delay = 20;
                mc.gameSettings.thirdPersonView = 2;
            } else if (phase == 3 && mc.thePlayer.riddenByEntity == clientMaid) {
                pose(mc.thePlayer);
                check(
                    close(model.bipedLeftArm.rotateAngleX, -65) && close(model.bipedRightArm.rotateAngleX, -65),
                    "carrier arms pitch");
                check(
                    close(model.bipedLeftArm.rotateAngleY, 10) && close(model.bipedRightArm.rotateAngleY, -10),
                    "carrier arms yaw");
                ModelBiped armor = new ModelBiped(1);
                armor.setRotationAngles(0, 0, 0, 0, 0, 0.0625F, mc.thePlayer);
                check(close(armor.bipedRightArm.rotateAngleX, -65), "armor shares carrier pose");
                screenshot("04-carry-pose.png");
                System.out.println("MAID_CARRY_POSE_PASS pitch=-65 yaw=10,-10 armor=true");
                request = 4;
                phase++;
                delay = 20;
            } else if (phase == 4 && applied == 4 && mc.thePlayer.riddenByEntity == null) {
                pose(mc.thePlayer);
                check(!close(model.bipedRightArm.rotateAngleX, -65), "dismount resets reused model");
                Entity previous = mc.thePlayer.riddenByEntity;
                try {
                    mc.thePlayer.riddenByEntity = new EntityPig(mc.theWorld);
                    pose(mc.thePlayer);
                    check(!close(model.bipedLeftArm.rotateAngleX, -65), "other passengers unaffected");
                } finally {
                    mc.thePlayer.riddenByEntity = previous;
                }
                EntityPig pig = new EntityPig(mc.theWorld);
                pig.riddenByEntity = clientMaid;
                pose(pig);
                check(!close(model.bipedRightArm.rotateAngleX, -65), "non-player carriers unaffected");
                mc.gameSettings.thirdPersonView = 0;
                System.out.println("MAID_CARRY_RESET_PASS dismounted=true otherPassenger=true nonPlayer=true");
                phase++;
                delay = 20;
            } else if (phase == 5) {
                for (int id : paintingIds) {
                    EntityPainting painting = (EntityPainting) mc.theWorld.getEntityByID(id);
                    if (painting == null) return;
                    check(
                        painting.art == InitPainting.WINE_FOX && painting.getHeightPixels() == 48,
                        "real vanilla spawn packet reaches client");
                }
                checkAtlas();
                mc.thePlayer.rotationYaw = 180;
                mc.thePlayer.rotationPitch = -10;
                phase++;
                delay = 20;
            } else if (phase == 6) {
                screenshot("05-wine-fox-painting.png");
                request = 5;
                phase++;
                delay = 10;
            } else if (phase == 7 && applied == 5) {
                Files.write(Paths.get("result.txt"), "PASS".getBytes(StandardCharsets.UTF_8));
                System.out.println("MAID_VISUAL_ALIGNMENT_PASS");
                finished = true;
                mc.shutdown();
            }
        } catch (Throwable error) {
            fail(error);
            finished = true;
            mc.shutdown();
        }
    }

    private void checkAtlas() throws Exception {
        Minecraft mc = Minecraft.getMinecraft();
        WineFoxPaintingTexture.INSTANCE.onResourceManagerReload(mc.getResourceManager());
        ResourceLocation location = WineFoxPaintingTexture.INSTANCE.getTexture();
        check(
            location.getResourceDomain()
                .equals("touhou_little_maid"),
            "custom painting atlas loaded");
        DynamicTexture texture = (DynamicTexture) mc.getTextureManager()
            .getTexture(location);
        int[] pixels = texture.getTextureData();
        int size = (int) Math.sqrt(pixels.length);
        check(size >= 512, "preserve upstream 64 by 96 texture resolution");
        try (InputStream stream = mc.getResourceManager()
            .getResource(new ResourceLocation("touhou_little_maid", "textures/painting/wine_fox.png"))
            .getInputStream()) {
            BufferedImage art = ImageIO.read(stream);
            for (int y = 0; y < art.getHeight(); y++) for (int x = 0; x < art.getWidth(); x++)
                check(pixels[y * size + x] == art.getRGB(x, y), "unmodified painting pixels");
        }
        // Invoke the actual transformed RenderPainting method, not just the helper.
        java.lang.reflect.Method method = RenderPainting.class
            .getDeclaredMethod("getEntityTexture", EntityPainting.class);
        method.setAccessible(true);
        check(
            location.equals(
                method.invoke(RenderManager.instance.getEntityRenderObject(paintings.get(0)), paintings.get(0))),
            "painting mixin selects atlas");
        mc.refreshResources();
        check(
            mc.getTextureManager()
                .getTexture(location) == texture,
            "reload reuses dynamic texture");
        EntityPainting vanilla = new EntityPainting(mc.theWorld);
        vanilla.art = EntityPainting.EnumArt.Kebab;
        check(
            !location.equals(method.invoke(RenderManager.instance.getEntityRenderObject(vanilla), vanilla)),
            "vanilla painting atlas unchanged");
        System.out.println("MAID_PAINTING_CLIENT_PASS synced=4 pixels=6144 reload=true vanilla=true");
    }

    private int paintingDrops() {
        int count = 0;
        for (Object value : world.loadedEntityList) if (value instanceof EntityItem) {
            EntityItem item = (EntityItem) value;
            if (!item.isDead && item.getEntityItem()
                .getItem() == Items.painting) count += item.getEntityItem().stackSize;
        }
        return count;
    }

    private void pose(Entity entity) {
        model.setRotationAngles(0, 0, 0, 0, 0, 0.0625F, entity);
    }

    private static boolean close(float value, int degrees) {
        return Math.abs(value - Math.toRadians(degrees)) < 0.00001;
    }

    private static void screenshot(String name) {
        Minecraft mc = Minecraft.getMinecraft();
        ScreenShotHelper.saveScreenshot(mc.mcDataDir, name, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
    }

    private void fail(Throwable error) {
        error.printStackTrace();
        failure = error;
        System.out.println("MAID_VISUAL_ALIGNMENT_FAIL phase=" + phase);
    }

    private static void check(boolean state, String note) {
        if (!state) throw new AssertionError(note);
    }
}
