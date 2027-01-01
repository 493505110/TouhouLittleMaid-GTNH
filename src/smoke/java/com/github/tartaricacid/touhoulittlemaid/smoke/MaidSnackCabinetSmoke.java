// MIT. Native container transitions and server sound events; never part of the production JAR.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.ContainerChest;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.world.IWorldAccess;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidGuiHandler;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntitySnackCabinet;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

@Mod(
    modid = "tlm_snack_cabinet_smoke",
    name = "Snack cabinet smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidSnackCabinetSmoke {

    private static final int X = 40, Y = 80, Z = 40;

    private final List<Sound> sounds = new ArrayList<>();
    private WorldServer world;
    private TileEntitySnackCabinet cabinet;
    private TestPlayer first;
    private TestPlayer second;
    private IWorldAccess capture;
    private int ticks;
    private int checks;
    private int stage;
    private int deadline;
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
            require(ticks < 1000, "native cabinet smoke timeout");
            if (stage == 0) {
                setup();
                verifyFacing();
                sounds.clear();
                open(first);
                expectSounds(1, "first viewer opens cabinet");
                open(second);
                expectSounds(1, "second viewer does not repeat open sound");
                first.closeContainer();
                expectSounds(1, "first viewer leaves while second remains");
                stage = 1;
                deadline = ticks + 10;
            } else if (ticks >= deadline) {
                advance();
            }
        } catch (Throwable problem) {
            problem.printStackTrace();
            System.err.println("MAID_SNACK_CABINET_FAIL " + problem);
            finish("FAIL");
        }
    }

    private void setup() {
        world = MinecraftServer.getServer()
            .worldServerForDimension(0);
        world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        world.theChunkProviderServer.loadChunk(X >> 4, Z >> 4);
        for (int x = X - 3; x <= X + 3; x++) {
            for (int z = Z - 3; z <= Z + 3; z++) world.setBlock(x, Y - 1, z, Blocks.stone);
        }
        require(world.setBlock(X, Y, Z, ModBlocks.SNACK_CABINET, 0, 3), "place production cabinet");
        cabinet = (TileEntitySnackCabinet) world.getTileEntity(X, Y, Z);
        require(cabinet != null, "production tile was created");
        require(!ModBlocks.SNACK_CABINET.isOpaqueCube(), "cabinet does not occlude adjacent faces");
        require(!ModBlocks.SNACK_CABINET.renderAsNormalBlock(), "cabinet uses entity-block rendering");
        require(ModBlocks.SNACK_CABINET.getLightOpacity(world, X, Y, Z) == 0, "opaque constructor cache is clear");
        capture = (IWorldAccess) Proxy.newProxyInstance(
            IWorldAccess.class.getClassLoader(),
            new Class<?>[] { IWorldAccess.class },
            (proxy, method, arguments) -> {
                if ("equals".equals(method.getName())) return proxy == arguments[0];
                if ("hashCode".equals(method.getName())) return System.identityHashCode(proxy);
                if ("toString".equals(method.getName())) return "Cabinet sound capture";
                if ("playSound".equals(method.getName())
                    && ("random.chestopen".equals(arguments[0]) || "random.chestclosed".equals(arguments[0]))) {
                    sounds.add(
                        new Sound(
                            (String) arguments[0],
                            (Double) arguments[1],
                            (Double) arguments[2],
                            (Double) arguments[3],
                            (Float) arguments[4],
                            (Float) arguments[5]));
                }
                return null;
            });
        world.addWorldAccess(capture);
        first = player("CabinetFirst", X - 1.5D);
        second = player("CabinetSecond", X + 2.5D);
        TileEntitySnackCabinet detached = new TileEntitySnackCabinet();
        detached.openInventory();
        detached.closeInventory();
        detached.updateEntity();
        expectSounds(0, "detached tile callbacks are silent");
    }

    private void verifyFacing() {
        // Each placement faces the player; do not derive expected positions from implementation metadata arrays.
        double[] expectedX = { X + 0.5D, X + 1.0D, X + 0.5D, X };
        double[] expectedZ = { Z, Z + 0.5D, Z + 1.0D, Z + 0.5D };
        for (int yaw = 0; yaw < 4; yaw++) {
            first.rotationYaw = yaw * 90;
            ModBlocks.SNACK_CABINET.onBlockPlacedBy(world, X, Y, Z, first, new ItemStack(ModBlocks.SNACK_CABINET));
            int before = sounds.size();
            open(first);
            expectSounds(before + 1, "four-facing first open " + yaw);
            verifySound(sounds.get(before), "random.chestopen", expectedX[yaw], expectedZ[yaw]);
            first.closeContainer();
            expectSounds(before + 2, "four-facing last close " + yaw);
            verifySound(sounds.get(before + 1), "random.chestclosed", expectedX[yaw], expectedZ[yaw]);
        }
    }

    private void advance() {
        switch (stage) {
            case 1:
                expectSounds(1, "natural tile rechecks preserve remaining viewer");
                second.closeContainer();
                expectSounds(2, "last viewer closes cabinet");
                cabinet.closeInventory();
                expectSounds(2, "extra close cannot underflow or repeat sound");
                sounds.clear();
                open(first);
                expectSounds(1, "cabinet reopens after balanced close");
                first.openContainer = first.inventoryContainer;
                break;
            case 2:
                expectSounds(2, "natural five-tick recheck closes abandoned container");
                sounds.clear();
                open(first);
                open(second);
                expectSounds(1, "two real containers share one opening");
                first.openContainer = first.inventoryContainer;
                break;
            case 3:
                expectSounds(1, "recheck removes stale viewer while preserving active viewer");
                second.closeContainer();
                expectSounds(2, "last close uses corrected opener count");
                sounds.clear();
                open(first);
                expectSounds(1, "open before removal from world");
                world.removeEntity(first);
                break;
            case 4:
                expectSounds(2, "world removal without close is repaired by natural tile tick");
                sounds.clear();
                verifyNbtAndInvalidation();
                System.out.println(
                    "MAID_SNACK_CABINET_PASS checks=" + checks
                        + " fourFacings=true nativeContainers=true multiplayer=true naturalRecheck=true"
                        + " worldRemoval=true nbt=true invalidation=true opaque=false"
                        + " soundCapture=IWorldAccess packetDelivery=NOT_TESTED listeningTest=NOT_PERFORMED");
                finish("PASS");
                return;
            default:
                throw new AssertionError("unexpected cabinet stage " + stage);
        }
        stage++;
        deadline = ticks + 5;
    }

    private void verifyNbtAndInvalidation() {
        cabinet.setInventorySlotContents(0, new ItemStack(Items.bread, 7));
        cabinet.setCustomName("Cabinet fixture");
        open(second);
        expectSounds(1, "open before saving active cabinet");
        NBTTagCompound saved = new NBTTagCompound();
        cabinet.writeToNBT(saved);
        second.closeContainer();
        expectSounds(2, "native close after saving");
        TileEntitySnackCabinet original = cabinet;
        cabinet = new TileEntitySnackCabinet();
        cabinet.readFromNBT(saved);
        world.setTileEntity(X, Y, Z, cabinet);
        require(original.isInvalid(), "world replacement invalidates previous tile");
        original.openInventory();
        original.closeInventory();
        original.updateEntity();
        expectSounds(2, "invalidated tile callbacks are silent");
        require(
            cabinet.getStackInSlot(0) != null && cabinet.getStackInSlot(0)
                .getItem() == Items.bread && cabinet.getStackInSlot(0).stackSize == 7,
            "inventory survives native tile NBT round trip");
        require("Cabinet fixture".equals(cabinet.getInventoryName()), "custom name survives NBT");
        cabinet.closeInventory();
        expectSounds(2, "NBT does not preserve active viewers");
        open(second);
        expectSounds(3, "restored tile starts with no active viewers");
        second.closeContainer();
        expectSounds(4, "restored tile closes normally");
    }

    private void open(TestPlayer player) {
        require(
            ModBlocks.SNACK_CABINET.onBlockActivated(world, X, Y, Z, player, 2, 0.5F, 0.5F, 0.5F),
            "production block accepts normal interaction");
        require(
            player.openContainer instanceof ContainerChest chest && chest.getLowerChestInventory() == cabinet,
            "production GUI handler installed real vanilla chest container");
    }

    private TestPlayer player(String name, double x) {
        MinecraftServer server = MinecraftServer.getServer();
        TestPlayer player = new TestPlayer(server, world, new GameProfile(UUID.randomUUID(), name));
        player.setPosition(x, Y, Z + 0.5D);
        player.capabilities.disableDamage = true;
        player.playerNetServerHandler = new NetHandlerPlayServer(server, new NetworkManager(false), player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        require(world.spawnEntityInWorld(player), "register real player " + name);
        return player;
    }

    private void verifySound(Sound sound, String name, double x, double z) {
        require(name.equals(sound.name), "sound uses available target-platform container event");
        require(sound.x == x && sound.y == Y + 0.5D && sound.z == z, "sound originates at facing side");
        require(sound.volume == 0.5F, "upstream sound volume");
        require(sound.pitch >= 0.8F && sound.pitch <= 0.9F, "upstream random sound pitch");
    }

    private void expectSounds(int count, String message) {
        require(sounds.size() == count, message + ": expected=" + count + " actual=" + sounds.size());
    }

    private void require(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }

    private void finish(String result) {
        done = true;
        if (world != null && capture != null) world.removeWorldAccess(capture);
        try {
            Files.write(Paths.get("result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (Exception problem) {
            throw new IllegalStateException("write cabinet smoke result", problem);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }

    private record Sound(String name, double x, double y, double z, float volume, float pitch) {}

    private static final class TestPlayer extends EntityPlayerMP {

        private TestPlayer(MinecraftServer server, WorldServer world, GameProfile profile) {
            super(server, world, profile, new ItemInWorldManager(world));
        }

        @Override
        public void openGui(Object mod, int guiId, World world, int x, int y, int z) {
            if (mod != TouhouLittleMaid.INSTANCE || guiId != MaidGuiHandler.SNACK_CABINET) {
                throw new AssertionError("unexpected cabinet GUI request");
            }
            if (this.openContainer != this.inventoryContainer) closeContainer();
            // Keep the normal constructor/openInventory/assignment ordering; transport itself is outside this test.
            this.openContainer = (Container) new MaidGuiHandler().getServerGuiElement(guiId, this, world, x, y, z);
            if (this.openContainer == null) throw new AssertionError("production cabinet GUI was not created");
        }
    }
}
