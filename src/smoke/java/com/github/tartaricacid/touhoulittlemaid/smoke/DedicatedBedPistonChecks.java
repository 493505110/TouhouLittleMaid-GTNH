package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;

import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.item.ItemMaidBed;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityMaidBed;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** MIT. Shared natural-tick physics checks; no mod lifecycle, shutdown or result-file ownership. */
public final class DedicatedBedPistonChecks {

    private static final int X = 80, Y = 100, Z = 80;
    private static final int[] FACING = { 1, 2, 0, 3 };
    private static final int[] DX = { 0, 0, -1, 1 };
    private static final int[] DZ = { -1, 1, 0, 0 };
    private static final int[] COLORS = { 0, 15, 4, 11, 13, 10, 6 };
    private final List<Case> cases = new ArrayList<Case>();
    private final List<EntityItem> drops = new ArrayList<EntityItem>();
    private WorldServer world;
    private EntityPlayerMP player;
    private Case current;
    private Block piston;
    private int caseTicks, cursor, checks, headX, headZ, pistonX, pistonZ, powerX, powerZ, pistonSide;
    private final boolean full;
    private boolean started, done, tracking;

    DedicatedBedPistonChecks(boolean full) {
        this.full = full;
    }

    @SubscribeEvent
    public void join(EntityJoinWorldEvent event) {
        if (tracking && event.world == world
            && event.entity instanceof EntityItem
            && Math.abs(event.entity.posX - X) <= 5
            && Math.abs(event.entity.posY - Y) <= 3
            && Math.abs(event.entity.posZ - Z) <= 5) drops.add((EntityItem) event.entity);
    }

    boolean step(WorldServer activeWorld) {
        if (done) return true;
        if (!started) {
            world = activeWorld;
            prepare();
            startCase();
            return false;
        }
        if (++caseTicks == 6) {
            checkExtension();
            world.setBlockToAir(powerX, Y, powerZ);
            return false;
        }
        if (caseTicks < 12) return false;
        checkRetraction();
        System.out.println("MAID_BED_PISTON_CASE " + current + " PASS");
        if (++cursor < cases.size()) startCase();
        else {
            require(cases.size() == (full ? 22 : 4), "all selected natural-tick piston cases completed");
            done = true;
            tracking = false;
            cleanup();
            if (full) System.out.println(
                "MAID_BED_PISTON_PASS scenarios=" + cases.size()
                    + " checks="
                    + checks
                    + " nativeRedstone=true naturalWorldTicks=true halves=head/foot directions=4 pistons=normal/sticky"
                    + " colors=7 singleDrop=true orphan=false retraction=true controls=unpowered/obsidian");
            else System.out.println(
                "DEDICATED_BED_PISTON_PASS cases=4 nativeRedstone=true naturalWorldTicks=true halves=head/foot"
                    + " pistons=normal/sticky singleDrop=true orphan=false retraction=true");
        }
        return done;
    }

    private void prepare() {
        MinecraftServer server = MinecraftServer.getServer();
        for (int cx = 3; cx <= 7; cx++) for (int cz = 3; cz <= 7; cz++) world.theChunkProviderServer.loadChunk(cx, cz);
        world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        player = new EntityPlayerMP(
            server,
            world,
            new GameProfile(UUID.randomUUID(), "MaidBedPiston"),
            new ItemInWorldManager(world));
        player.theItemInWorldManager.setGameType(WorldSettings.GameType.SURVIVAL);
        player.playerNetServerHandler = new NetHandlerPlayServer(server, new NetworkManager(false), player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        player.inventory.currentItem = 0;
        if (full) {
            for (int yaw = 0; yaw < 4; yaw++) cases.add(new Case(yaw, true, false, false, false, COLORS[yaw]));
            for (boolean sticky : new boolean[] { false, true }) cases.add(new Case(0, true, sticky, true, true, 0));
        }
        for (int yaw = 0; yaw < (full ? 4 : 1); yaw++) for (boolean head : new boolean[] { true, false }) {
            for (boolean sticky : new boolean[] { false, true }) cases
                .add(new Case(yaw, head, sticky, true, false, COLORS[(cases.size() - (full ? 6 : 0)) % COLORS.length]));
        }
        started = true;
    }

    private void startCase() {
        tracking = false;
        cleanup();
        current = cases.get(cursor);
        caseTicks = 0;
        int facing = FACING[current.yaw];
        headX = X + DX[facing];
        headZ = Z + DZ[facing];
        int targetX = current.head ? headX : X;
        int targetZ = current.head ? headZ : Z;
        if ((current.yaw & 1) == 0) {
            pistonX = targetX - 1;
            pistonZ = targetZ;
            powerX = pistonX - 1;
            powerZ = pistonZ;
            pistonSide = 5;
        } else {
            pistonX = targetX;
            pistonZ = targetZ - 1;
            powerX = pistonX;
            powerZ = pistonZ - 1;
            pistonSide = 3;
        }
        if (current.obsidian) world.setBlock(targetX, Y, targetZ, Blocks.obsidian);
        else {
            player.rotationYaw = current.yaw * 90;
            player.setPosition(X + 4.5, Y, Z + 4.5);
            ItemStack bed = new ItemStack(ModBlocks.MAID_BED);
            ItemMaidBed.setColor(bed, current.color);
            player.inventory.setInventorySlotContents(0, bed);
            require(
                player.theItemInWorldManager.activateBlockOrUseItem(player, world, bed, X, Y - 1, Z, 1, .5F, 1, .5F),
                "native survival ItemBlock bed placement succeeds");
            require(bed.stackSize == 0, "native survival placement consumes the actual bed item");
            require(
                world.getBlock(X, Y, Z) == ModBlocks.MAID_BED && world.getBlock(headX, Y, headZ) == ModBlocks.MAID_BED,
                "actual placed bed contains both halves");
            require(
                world.getBlockMetadata(X, Y, Z) == facing && world.getBlockMetadata(headX, Y, headZ) == (facing | 8),
                "native placement establishes requested bed direction and head");
            require(
                world.getTileEntity(headX, Y, headZ) instanceof TileEntityMaidBed
                    && ((TileEntityMaidBed) world.getTileEntity(headX, Y, headZ)).getColor() == current.color,
                "native head tile retains the source color");
        }
        piston = current.sticky ? Blocks.sticky_piston : Blocks.piston;
        require(world.setBlock(pistonX, Y, pistonZ, piston, pistonSide, 3), "actual piston placed");
        world.setBlockMetadataWithNotify(pistonX, Y, pistonZ, pistonSide, 2);
        require(!world.isBlockIndirectlyGettingPowered(pistonX, Y, pistonZ), "piston starts unpowered");
        tracking = true;
        if (current.powered) {
            require(
                world.setBlock(powerX, Y, powerZ, Blocks.redstone_block, 0, 3),
                "real neighboring redstone block placed");
            require(world.isBlockIndirectlyGettingPowered(pistonX, Y, pistonZ), "real neighbor power reaches piston");
        }
    }

    private void cleanup() {
        for (EntityItem drop : drops) {
            drop.setPosition(200, 120, 200);
            world.removeEntity(drop);
        }
        drops.clear();
        for (int x = X - 5; x <= X + 5; x++) for (int z = Z - 5; z <= Z + 5; z++) {
            for (int y = Y; y <= Y + 3; y++) world.setBlockToAir(x, y, z);
            world.setBlock(x, Y - 1, z, Blocks.stone);
        }
    }

    private void checkExtension() {
        require(world.getBlock(pistonX, Y, pistonZ) == piston, "native piston base remains present");
        boolean extended = (world.getBlockMetadata(pistonX, Y, pistonZ) & 8) != 0;
        if (!current.powered || current.obsidian) {
            require(!extended, "unpowered or obsidian-blocked piston never extends");
            require(drops.isEmpty(), "negative controls produce no drops");
            if (current.obsidian)
                require(world.getBlock(headX, Y, headZ) == Blocks.obsidian, "actual obsidian obstruction remains");
            else assertBedIntact();
            return;
        }
        require(extended, "native powered piston destroys the bed and extends");
        require(
            world.getBlock(X, Y, Z) != ModBlocks.MAID_BED && world.getBlock(headX, Y, headZ) != ModBlocks.MAID_BED,
            "native destruction removes both bed halves without moving a foot");
        require(
            !(world.getTileEntity(X, Y, Z) instanceof TileEntityMaidBed)
                && !(world.getTileEntity(headX, Y, headZ) instanceof TileEntityMaidBed),
            "bed tile is removed after destruction");
        assertSingleColoredDrop();
    }

    private void checkRetraction() {
        require((world.getBlockMetadata(pistonX, Y, pistonZ) & 8) == 0, "actual removal of redstone retracts piston");
        if (current.powered && !current.obsidian) {
            assertSingleColoredDrop();
            require(
                world.isAirBlock(X, Y, Z) && world.isAirBlock(headX, Y, headZ),
                "normal and sticky retraction leave no bed or moving-piston orphan");
        } else if (!current.obsidian) assertBedIntact();
    }

    private void assertBedIntact() {
        require(
            world.getBlock(X, Y, Z) == ModBlocks.MAID_BED && world.getBlock(headX, Y, headZ) == ModBlocks.MAID_BED,
            "unpowered control keeps both original bed halves");
        require(
            world.getTileEntity(headX, Y, headZ) instanceof TileEntityMaidBed
                && ((TileEntityMaidBed) world.getTileEntity(headX, Y, headZ)).getColor() == current.color,
            "unpowered control keeps color and tile");
    }

    private void assertSingleColoredDrop() {
        require(
            drops.size() == 1 && !drops.get(0).isDead && world.loadedEntityList.contains(drops.get(0)),
            "bed destruction produces exactly one real item entity");
        ItemStack stack = drops.get(0)
            .getEntityItem();
        require(
            stack.getItem() == Item.getItemFromBlock(ModBlocks.MAID_BED) && stack.stackSize == 1,
            "the single drop contains exactly one bed");
        require(ItemMaidBed.getColor(stack) == current.color, "piston drop preserves the actual source bed color");
    }

    private void require(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(current + ": " + message);
    }

    private static final class Case {

        private final int yaw, color;
        private final boolean head, sticky, powered, obsidian;

        private Case(int yaw, boolean head, boolean sticky, boolean powered, boolean obsidian, int color) {
            this.yaw = yaw;
            this.head = head;
            this.sticky = sticky;
            this.powered = powered;
            this.obsidian = obsidian;
            this.color = color;
        }

        @Override
        public String toString() {
            return "yaw=" + yaw
                + " head="
                + head
                + " sticky="
                + sticky
                + " powered="
                + powered
                + " obsidian="
                + obsidian
                + " color="
                + color;
        }
    }
}
