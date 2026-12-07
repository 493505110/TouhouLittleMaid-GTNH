package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.tileentity.TileEntityComparator;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidSchedule;
import com.github.tartaricacid.touhoulittlemaid.item.ItemKappaCompass;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntitySnackCabinet;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Native owner compass interactions and scheduled comparator updates in an isolated server world. */
@Mod(
    modid = "tlm_maid_compass_comparator_smoke",
    name = "Maid compass and comparator smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidCompassComparatorSmoke {

    private static final int CX = 42, CY = 80, CZ = 42;
    private final String mode = System.getProperty("tlm.compassComparatorMode", "all");
    private WorldServer world;
    private TileEntitySnackCabinet cabinet;
    private int ticks;
    private int checks;
    private int comparatorStep;
    private boolean started;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END || ++ticks < 40) return;
        try {
            if (!started) {
                started = true;
                require("compass".equals(mode) || "comparator".equals(mode) || "all".equals(mode), "valid mode");
                world = MinecraftServer.getServer()
                    .worldServerForDimension(0);
                world.getGameRules()
                    .setOrCreateGameRule("doMobSpawning", "false");
                for (int x = 1; x <= 3; x++) {
                    for (int z = 1; z <= 3; z++) world.theChunkProviderServer.loadChunk(x, z);
                }
                for (int x = 32; x <= 45; x++) {
                    for (int z = 32; z <= 45; z++) world.setBlock(x, 79, z, Blocks.stone);
                }
                if (!"comparator".equals(mode)) verifyCompass();
                if ("compass".equals(mode)) {
                    pass();
                    return;
                }
                setupComparator();
            } else if ((ticks - 40) % 10 == 0) {
                verifyComparatorStep();
            }
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_COMPASS_COMPARATOR_FAIL mode=" + mode + " " + failure);
            complete("FAIL");
        }
    }

    private void verifyCompass() {
        TrackingPlayer owner = player();
        EntityMaid maid = new EntityMaid(world);
        maid.setPosition(34.5D, 80, 33.5D);
        maid.setMaidOwner(owner);
        maid.setSitting(true);
        maid.setPickupEnabled(false);
        maid.setSchedule(MaidSchedule.DAY);
        require(world.spawnEntityInWorld(maid), "spawn real owned maid");
        ItemStack compass = new ItemStack(ModItems.KAPPA_COMPASS);
        owner.inventory.setInventorySlotContents(0, compass);
        require(ItemKappaCompass.getRecordCount(compass) == 0, "empty compass counts zero records");
        require(ItemKappaCompass.getPoint(ItemKappaCompass.REST, compass) == null, "empty compass has no fallback");

        record(owner, 34, 79, 34);
        require(ItemKappaCompass.getRecordCount(compass) == 1, "one real record is not counted three times");
        assertCompassPoint(compass, ItemKappaCompass.WORK, 34, 79, 34);
        assertCompassPoint(compass, ItemKappaCompass.IDLE, 34, 79, 34);
        assertCompassPoint(compass, ItemKappaCompass.REST, 34, 79, 34);
        NBTTagCompound raw = compass.getTagCompound()
            .getCompoundTag("KappaCompassData");
        require(
            !raw.hasKey(ItemKappaCompass.IDLE) && !raw.hasKey(ItemKappaCompass.REST),
            "fallback does not create records");
        maid.setSchedulePoint(ItemKappaCompass.WORK, 33, 79, 36);
        maid.setSchedulePoint(ItemKappaCompass.IDLE, 33, 79, 37);
        maid.setSchedulePoint(ItemKappaCompass.REST, 33, 79, 38);
        require(owner.interactWith(maid), "native owner single-point rewrite succeeds");
        assertMaidPoint(maid, ItemKappaCompass.WORK, 34, 79, 34);
        assertMaidPoint(maid, ItemKappaCompass.IDLE, 34, 79, 34);
        assertMaidPoint(maid, ItemKappaCompass.REST, 34, 79, 34);
        maid.setHomeMode(true);
        require(maid.isHomeMode() && maid.isScheduleConfigured(), "rewritten points can enable home");
        assertHome(maid, 1000, 34, 79, 34);
        assertHome(maid, 13000, 34, 79, 34);
        assertHome(maid, 18000, 34, 79, 34);

        record(owner, 38, 79, 34);
        require(ItemKappaCompass.getRecordCount(compass) == 2, "second native use records idle");
        assertCompassPoint(compass, ItemKappaCompass.WORK, 34, 79, 34);
        assertCompassPoint(compass, ItemKappaCompass.IDLE, 38, 79, 34);
        assertCompassPoint(compass, ItemKappaCompass.REST, 38, 79, 34);
        require(!raw.hasKey(ItemKappaCompass.REST), "idle fallback does not record a rest point");
        ItemStack restored = ItemStack.loadItemStackFromNBT(compass.writeToNBT(new NBTTagCompound()));
        require(ItemKappaCompass.getRecordCount(restored) == 2, "partial record count survives item NBT reload");
        assertCompassPoint(restored, ItemKappaCompass.REST, 38, 79, 34);
        require(owner.interactWith(maid), "native owner two-point rewrite succeeds");
        assertMaidPoint(maid, ItemKappaCompass.WORK, 34, 79, 34);
        assertMaidPoint(maid, ItemKappaCompass.IDLE, 38, 79, 34);
        assertMaidPoint(maid, ItemKappaCompass.REST, 38, 79, 34);
        assertHome(maid, 1000, 34, 79, 34);
        assertHome(maid, 13000, 38, 79, 34);
        assertHome(maid, 18000, 38, 79, 34);

        record(owner, 36, 79, 38);
        require(ItemKappaCompass.getRecordCount(compass) == 3, "third native use records rest");
        assertCompassPoint(compass, ItemKappaCompass.REST, 36, 79, 38);
        record(owner, 35, 79, 35);
        require(ItemKappaCompass.getRecordCount(compass) == 3, "full compass accepts no fourth record");
        assertCompassPoint(compass, ItemKappaCompass.REST, 36, 79, 38);
        require(owner.interactWith(maid), "native owner three-point rewrite succeeds");
        assertMaidPoint(maid, ItemKappaCompass.REST, 36, 79, 38);
        assertHome(maid, 18000, 36, 79, 38);

        owner.setSneaking(true);
        record(owner, 35, 79, 35);
        require(
            ItemKappaCompass.getRecordCount(compass) == 0 && !ItemKappaCompass.hasKappaCompassData(compass),
            "native sneak use clears item data");
        owner.setSneaking(false);
        record(owner, 35, 79, 37);
        owner.capabilities.isCreativeMode = true;
        require(owner.interactWith(maid), "creative native owner single-point rewrite succeeds");
        require(owner.getHeldItem() == compass && compass.stackSize == 1, "creative keeps the real compass");
        require(ItemKappaCompass.getRecordCount(compass) == 1, "creative rewrite keeps one actual record");
        assertMaidPoint(maid, ItemKappaCompass.WORK, 35, 79, 37);
        assertMaidPoint(maid, ItemKappaCompass.IDLE, 35, 79, 37);
        assertMaidPoint(maid, ItemKappaCompass.REST, 35, 79, 37);
        assertHome(maid, 13000, 35, 79, 37);
        assertHome(maid, 18000, 35, 79, 37);
        owner.capabilities.isCreativeMode = false;
        owner.setSneaking(true);
        require(owner.interactWith(maid), "native sneak owner interaction clears maid schedule");
        require(!maid.isScheduleConfigured(), "clear resets configured flag");
        require(owner.guiOpens == 0, "compass interactions never open maid GUI");
        owner.setDead();
        maid.setDead();
    }

    private void record(TrackingPlayer owner, int x, int y, int z) {
        require(
            owner.theItemInWorldManager
                .activateBlockOrUseItem(owner, world, owner.getHeldItem(), x, y, z, 1, 0.5F, 1, 0.5F),
            "native compass block use");
    }

    private void assertCompassPoint(ItemStack compass, String type, int x, int y, int z) {
        assertPoint(ItemKappaCompass.getPoint(type, compass), x, y, z, "compass " + type);
    }

    private void assertMaidPoint(EntityMaid maid, String type, int x, int y, int z) {
        assertPoint(maid.getSchedulePoint(type), x, y, z, "maid " + type);
    }

    private void assertPoint(int[] point, int x, int y, int z, String label) {
        require(point != null && point[0] == x && point[1] == y && point[2] == z, label + " point");
    }

    private void assertHome(EntityMaid maid, long dayTime, int x, int y, int z) {
        world.setWorldTime(dayTime);
        maid.updateHomeRestriction();
        ChunkCoordinates center = maid.getHomePosition();
        require(
            maid.hasHome() && center.posX == x && center.posY == y && center.posZ == z,
            "native home center at " + dayTime);
    }

    private void setupComparator() {
        require(world.setBlock(CX, CY, CZ + 1, ModBlocks.SNACK_CABINET, 0, 3), "place real cabinet");
        require(
            world.setBlock(CX, CY, CZ, Blocks.unpowered_comparator, 0, 3),
            "place native comparator facing cabinet");
        cabinet = (TileEntitySnackCabinet) world.getTileEntity(CX, CY, CZ + 1);
        require(
            cabinet != null && ModBlocks.SNACK_CABINET.hasComparatorInputOverride(),
            "cabinet exposes comparator inventory");
    }

    private void verifyComparatorStep() {
        switch (comparatorStep++) {
            case 0:
                assertComparator(0, "empty");
                cabinet.setInventorySlotContents(0, new ItemStack(Blocks.stone, 1));
                break;
            case 1:
                assertComparator(1, "one item");
                for (int i = 0; i < cabinet.getSizeInventory(); i++)
                    cabinet.setInventorySlotContents(i, new ItemStack(Blocks.stone, 32));
                break;
            case 2:
                assertComparator(8, "half full");
                for (int i = 0; i < cabinet.getSizeInventory(); i++) cabinet.getStackInSlot(i).stackSize = 64;
                cabinet.markDirty();
                break;
            case 3:
                assertComparator(15, "full after in-place inventory edit");
                for (int i = 0; i < cabinet.getSizeInventory(); i++)
                    require(cabinet.decrStackSize(i, 64).stackSize == 64, "native inventory extraction");
                break;
            case 4:
                assertComparator(0, "empty after extraction");
                pass();
                break;
            default:
                throw new AssertionError("unexpected comparator stage");
        }
    }

    private void assertComparator(int expected, String label) {
        require(
            ModBlocks.SNACK_CABINET.getComparatorInputOverride(world, CX, CY, CZ + 1, 2) == expected,
            label + " inventory signal");
        require(world.getTileEntity(CX, CY, CZ) instanceof TileEntityComparator, "native comparator tile survives");
        TileEntityComparator comparator = (TileEntityComparator) world.getTileEntity(CX, CY, CZ);
        require(
            comparator.getOutputSignal() == expected,
            label + " automatically scheduled comparator output=" + comparator.getOutputSignal());
        Block block = world.getBlock(CX, CY, CZ);
        require(block.isProvidingWeakPower(world, CX, CY, CZ, 3) == expected, label + " native weak power");
    }

    private TrackingPlayer player() {
        MinecraftServer server = MinecraftServer.getServer();
        TrackingPlayer owner = new TrackingPlayer(
            server,
            world,
            new GameProfile(UUID.randomUUID(), "CompassOwner"),
            new ItemInWorldManager(world));
        owner.setPosition(34.5D, 80, 32.5D);
        owner.playerNetServerHandler = new net.minecraft.network.NetHandlerPlayServer(
            server,
            new NetworkManager(false),
            owner) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        require(world.spawnEntityInWorld(owner), "register real EntityPlayerMP owner in world");
        return owner;
    }

    private void require(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }

    private void pass() {
        System.out.println(
            "MAID_COMPASS_COMPARATOR_PASS mode=" + mode
                + " checks="
                + checks
                + " nativeOwner="
                + !"comparator".equals(mode)
                + " partialRewrite="
                + !"comparator".equals(mode)
                + " rawCount="
                + !"comparator".equals(mode)
                + " homeCenter="
                + !"comparator".equals(mode)
                + " scheduledComparator="
                + !"compass".equals(mode));
        complete("PASS");
    }

    private void complete(String result) {
        done = true;
        try {
            Files.write(Paths.get("result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) {
            throw new IllegalStateException("write compass comparator smoke result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }

    private static final class TrackingPlayer extends EntityPlayerMP {

        private int guiOpens;

        private TrackingPlayer(MinecraftServer server, WorldServer world, GameProfile profile,
            ItemInWorldManager manager) {
            super(server, world, profile, manager);
        }

        @Override
        public void openGui(Object mod, int guiId, World world, int x, int y, int z) {
            guiOpens++;
        }
    }
}
