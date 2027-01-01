package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.ChunkPosition;
import net.minecraft.world.Explosion;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;

import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.compat.backhand.BackhandCompat;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.AbstractStoreMaidItem;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityStatue;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Native chisel, player harvesting and explosion callbacks preserve the unbroken statue volume. */
@Mod(
    modid = "tlm_statue_restore_smoke",
    name = "Maid statue restoration smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidStatueRestoreSmoke {

    private static final int X = 8, Y = 80, Z = 8;
    private final List<String> observations = new ArrayList<String>();
    private WorldServer world;
    private EntityPlayerMP player;
    private int ticks, cases;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END || ++this.ticks < 40) return;
        try {
            this.world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            this.world.getGameRules()
                .setOrCreateGameRule("doMobSpawning", "false");
            for (int cx = 0; cx <= 1; cx++) for (int cz = 0; cz <= 1; cz++) {
                this.world.theChunkProviderServer.loadChunk(cx, cz);
            }
            this.player = createPlayer();
            for (TileEntityStatue.Size size : TileEntityStatue.Size.values()) {
                harvest(size, false, false);
                if (size != TileEntityStatue.Size.TINY) harvest(size, true, false);
            }
            harvest(TileEntityStatue.Size.BIG, false, true);
            harvest(TileEntityStatue.Size.BIG, true, true);
            explode(false);
            explode(true);
            bakeTiny();
            require(this.cases == 12, "all twelve restoration cases ran");
            record(
                "MAID_STATUE_RESTORE_PASS cases=" + this.cases
                    + " nativeChisel=true nativeHarvest=true nativeExplosion=true");
            finish(null);
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private void harvest(TileEntityStatue.Size size, boolean otherPart, boolean creative) {
        reset();
        carve(size);
        this.player.theItemInWorldManager
            .setGameType(creative ? WorldSettings.GameType.CREATIVE : WorldSettings.GameType.SURVIVAL);
        int brokenY = otherPart ? Y + size.getSizeY() - 1 : Y;
        require(this.player.theItemInWorldManager.tryHarvestBlock(X, brokenY, Z), "native statue harvest succeeds");
        assertVolume(size, X, brokenY, Z);
        require(
            countDrops(Item.getItemFromBlock(Blocks.clay)) == (creative ? 0 : 1),
            "only the harvested clay drops in survival");
        require(countDrops(Item.getItemFromBlock(ModBlocks.STATUE)) == 0, "hidden statue item never drops");
        ++this.cases;
        record(
            "CASE harvest size=" + size
                + " otherPart="
                + otherPart
                + " creative="
                + creative
                + " retained="
                + (volume(size) - 1));
    }

    private void explode(boolean otherPart) {
        reset();
        TileEntityStatue.Size size = TileEntityStatue.Size.BIG;
        carve(size);
        int brokenY = otherPart ? Y + size.getSizeY() - 1 : Y;
        // Isolate one blast-hit cell: a wider blast may legitimately destroy restored clay too.
        Explosion explosion = new Explosion(this.world, null, X + 0.5D, brokenY + 0.5D, Z + 0.5D, 1.0F);
        explosion.affectedBlockPositions.add(new ChunkPosition(X, brokenY, Z));
        explosion.doExplosionB(false);
        assertVolume(size, X, brokenY, Z);
        require(
            countDrops(Item.getItemFromBlock(ModBlocks.STATUE)) == 0,
            "explosion cannot drop the hidden statue item");
        ++this.cases;
        record("CASE explosion otherPart=" + otherPart + " retained=53 hiddenDrops=0");
    }

    private void bakeTiny() {
        reset();
        carve(TileEntityStatue.Size.TINY);
        this.world.setBlock(X, Y - 2, Z, Blocks.netherrack);
        this.world.setBlock(X, Y - 1, Z, Blocks.fire);
        require(this.world.getBlock(X, Y - 1, Z) == Blocks.fire, "baking fire has a valid supporting block");
        ModBlocks.STATUE.updateTick(this.world, X, Y, Z, this.world.rand);
        require(this.world.getBlock(X, Y, Z) == ModBlocks.GARAGE_KIT, "tiny statue still bakes into garage kit");
        require(countDrops(Item.getItemFromBlock(ModBlocks.STATUE)) == 0, "baking creates no hidden item");
        ++this.cases;
        record("CASE tiny_baking PASS");
    }

    private void carve(TileEntityStatue.Size size) {
        for (int dx = 0; dx < size.getSizeX(); dx++) for (int dy = 0; dy < size.getSizeY(); dy++) {
            for (int dz = 0; dz < size.getSizeZ(); dz++) this.world.setBlock(X - dx, Y + dy, Z + dz, Blocks.clay);
        }
        EntityMaid display = new EntityMaid(this.world);
        NBTTagCompound data = new NBTTagCompound();
        display.writeToNBT(data);
        ItemStack photo = new ItemStack(ModItems.PHOTO);
        AbstractStoreMaidItem.setMaidData(photo, data);
        int photoSlot = BackhandCompat.isLoaded() ? BackhandCompat.getOffhandSlot(this.player) : 1;
        this.player.inventory.setInventorySlotContents(photoSlot, photo);
        ItemStack chisel = new ItemStack(ModItems.CHISEL);
        this.player.inventory.setInventorySlotContents(0, chisel);
        require(
            this.player.theItemInWorldManager
                .activateBlockOrUseItem(this.player, this.world, chisel, X, Y, Z, 1, 0.5F, 0.5F, 0.5F),
            "native chisel use succeeds");
        require(this.world.getTileEntity(X, Y, Z) instanceof TileEntityStatue, "actual statue tile created");
        TileEntityStatue statue = (TileEntityStatue) this.world.getTileEntity(X, Y, Z);
        require(
            statue.getSize() == size && statue.getAllBlocks().length == volume(size) * 3,
            "actual chisel creates requested complete size");
        this.player.inventory.setInventorySlotContents(0, null);
    }

    private void assertVolume(TileEntityStatue.Size size, int brokenX, int brokenY, int brokenZ) {
        int retained = 0;
        for (int dx = 0; dx < size.getSizeX(); dx++) for (int dy = 0; dy < size.getSizeY(); dy++) {
            for (int dz = 0; dz < size.getSizeZ(); dz++) {
                int x = X - dx, y = Y + dy, z = Z + dz;
                if (x == brokenX && y == brokenY && z == brokenZ) {
                    require(this.world.isAirBlock(x, y, z), "only directly removed cell is air");
                } else {
                    require(this.world.getBlock(x, y, z) == Blocks.clay, "unbroken cell restored to clay");
                    require(this.world.getTileEntity(x, y, z) == null, "restored clay has no stale tile entity");
                    ++retained;
                }
            }
        }
        require(retained == volume(size) - 1, "all unbroken material retained");
    }

    private static int volume(TileEntityStatue.Size size) {
        return size.getSizeX() * size.getSizeY() * size.getSizeZ();
    }

    private int countDrops(Item item) {
        int count = 0;
        List<EntityItem> drops = this.world.getEntitiesWithinAABB(
            EntityItem.class,
            AxisAlignedBB.getBoundingBox(X - 6, Y - 3, Z - 5, X + 6, Y + 9, Z + 7));
        for (EntityItem drop : drops) if (!drop.isDead && drop.getEntityItem()
            .getItem() == item) count += drop.getEntityItem().stackSize;
        return count;
    }

    private void reset() {
        for (int x = X - 4; x <= X + 3; x++) for (int z = Z - 3; z <= Z + 4; z++) {
            this.world.setBlock(x, Y - 1, z, Blocks.stone);
            for (int y = Y; y <= Y + 7; y++) this.world.setBlockToAir(x, y, z);
        }
        List<EntityItem> drops = this.world.getEntitiesWithinAABB(
            EntityItem.class,
            AxisAlignedBB.getBoundingBox(X - 6, Y - 3, Z - 5, X + 6, Y + 9, Z + 7));
        for (EntityItem drop : drops) drop.setDead();
        this.player.theItemInWorldManager.setGameType(WorldSettings.GameType.SURVIVAL);
        for (int i = 0; i < this.player.inventory.getSizeInventory(); i++)
            this.player.inventory.setInventorySlotContents(i, null);
    }

    private EntityPlayerMP createPlayer() {
        MinecraftServer server = MinecraftServer.getServer();
        EntityPlayerMP result = new EntityPlayerMP(
            server,
            this.world,
            new GameProfile(UUID.randomUUID(), "StatueRestore"),
            new ItemInWorldManager(this.world));
        result.setPosition(X + 1.5D, Y, Z - 2.0D);
        result.inventory.currentItem = 0;
        result.playerNetServerHandler = new NetHandlerPlayServer(server, new NetworkManager(false), result) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        return result;
    }

    private void record(String line) {
        this.observations.add(line);
        System.out.println("MAID_STATUE_RESTORE " + line);
    }

    private void finish(Throwable failure) {
        this.done = true;
        if (failure != null) failure.printStackTrace();
        try {
            record(failure == null ? "PASS" : "FAIL " + failure);
            Files.write(Paths.get("observations.txt"), this.observations, StandardCharsets.UTF_8);
            Files.write(Paths.get("result.txt"), (failure == null ? "PASS" : "FAIL").getBytes(StandardCharsets.UTF_8));
        } catch (Throwable outputFailure) {
            outputFailure.printStackTrace();
        } finally {
            MinecraftServer.getServer()
                .initiateShutdown();
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
