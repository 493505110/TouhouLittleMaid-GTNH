package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import com.github.tartaricacid.touhoulittlemaid.block.BlockJoy;
import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroom;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityJoy;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Actual ItemInWorldManager block use tests player transfer without changing maid boarding rules. */
@Mod(
    modid = "tlm_joy_player_transfer_smoke",
    name = "Joy player transfer smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class JoyPlayerTransferSmoke {

    private static final int X = 80, Y = 100, Z = 80;
    private final List<Entity> fixtures = new ArrayList<Entity>();
    private WorldServer world;
    private EntityPlayerMP player;
    private Entity originalMount;
    private EntitySit newSeat;
    private int ticks, checks, scenarios, interactions, seatJoins;
    private boolean active, cancelInteraction, done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void join(EntityJoinWorldEvent event) {
        if (active && event.world == world && event.entity instanceof EntitySit) {
            newSeat = (EntitySit) event.entity;
            fixtures.add(newSeat);
            seatJoins++;
        }
    }

    @SubscribeEvent
    public void interact(PlayerInteractEvent event) {
        if (active && event.entityPlayer == player && event.action == PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK) {
            interactions++;
            if (cancelInteraction) event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END || ++ticks < 40) return;
        try {
            prepare();
            BlockJoy[] blocks = { (BlockJoy) ModBlocks.KEYBOARD, (BlockJoy) ModBlocks.BOOKSHELF,
                (BlockJoy) ModBlocks.COMPUTER };
            for (BlockJoy block : blocks) {
                control(block, "held");
                control(block, "occupied");
                control(block, "cancelled");
                onFoot(block);
                maidControls(block);
            }
            for (BlockJoy block : blocks) for (boolean creative : new boolean[] { false, true }) {
                for (boolean broom : new boolean[] { false, true }) transfer(block, creative, broom);
            }
            verifyJoyAward(blocks);
            require(scenarios == 30, "all ordinary transfer cases and rejection controls completed");
            System.out.println(
                "JOY_PLAYER_TRANSFER_PASS scenarios=" + scenarios
                    + " checks="
                    + checks
                    + " nativeBlockUse=true joy=keyboard/bookshelf/computer mounts=chair/broom modes=survival/creative"
                    + " onFoot=true held=true occupied=true blockCancel=true maidRiding=true maidCooldown=true");
            finish("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("JOY_PLAYER_TRANSFER_FAIL " + failure);
            finish("FAIL");
        }
    }

    private void prepare() {
        MinecraftServer server = MinecraftServer.getServer();
        world = server.worldServerForDimension(0);
        for (int cx = 3; cx <= 7; cx++) for (int cz = 3; cz <= 7; cz++) world.theChunkProviderServer.loadChunk(cx, cz);
        for (int x = 76; x <= 84; x++) for (int z = 76; z <= 84; z++) world.setBlock(x, Y - 1, z, Blocks.stone);
        player = new EntityPlayerMP(
            server,
            world,
            new GameProfile(UUID.randomUUID(), "JoyPlayerTransfer"),
            new ItemInWorldManager(world));
        player.playerNetServerHandler = new NetHandlerPlayServer(server, new NetworkManager(false), player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        player.inventory.currentItem = 0;
    }

    private void reset(BlockJoy block, boolean creative, boolean broom) {
        if (player.ridingEntity != null) player.mountEntity(null);
        for (Entity entity : fixtures) {
            if (entity.ridingEntity != null) entity.mountEntity(null);
            entity.setPosition(200, 120, 200);
            world.removeEntity(entity);
        }
        fixtures.clear();
        world.setBlockToAir(X, Y, Z);
        require(world.setBlock(X, Y, Z, block), "actual joy block placed");
        require(world.getTileEntity(X, Y, Z) instanceof TileEntityJoy, "actual production joy tile exists");
        player.theItemInWorldManager
            .setGameType(creative ? WorldSettings.GameType.CREATIVE : WorldSettings.GameType.SURVIVAL);
        player.inventory.setInventorySlotContents(0, null);
        player.setSneaking(false);
        player.setPosition(X + .5, Y + 1, Z + 1.5);
        originalMount = broom ? new EntityBroom(world) : new EntityChair(world);
        originalMount.setPosition(player.posX, player.posY, player.posZ);
        spawn(originalMount);
        player.mountEntity(originalMount);
        require(
            player.ridingEntity == originalMount && originalMount.riddenByEntity == player,
            "native original mount is reciprocal");
        newSeat = null;
        interactions = seatJoins = 0;
        cancelInteraction = false;
    }

    private boolean use() {
        active = true;
        try {
            return player.theItemInWorldManager
                .activateBlockOrUseItem(player, world, player.getHeldItem(), X, Y, Z, 1, .5F, 1, .5F);
        } finally {
            active = false;
        }
    }

    private void transfer(BlockJoy block, boolean creative, boolean broom) {
        reset(block, creative, broom);
        require(use(), "empty-handed mounted player can use an unoccupied joy block");
        require(interactions == 1 && seatJoins == 1 && newSeat != null, "native use creates exactly one real seat");
        require(
            player.ridingEntity == newSeat && newSeat.riddenByEntity == player,
            "player changes to reciprocal joy-seat riding relationship");
        require(
            originalMount.riddenByEntity == null && !originalMount.isDead,
            "old mount remains alive and releases its passenger");
        require(world.getEntityByID(newSeat.getEntityId()) == newSeat, "new seat entered the world index");
        require(
            ((TileEntityJoy) world.getTileEntity(X, Y, Z)).getSitEntityId() == newSeat.getEntityId(),
            "production tile tracks the joined seat");
        require(player.getHeldItem() == null, "empty hand stays empty");
        scenario("transfer " + block.getUnlocalizedName() + " creative=" + creative + " broom=" + broom);
    }

    private void control(BlockJoy block, String kind) {
        reset(block, false, true);
        EntitySit occupied = null;
        EntityPig occupant = null;
        if ("held".equals(kind)) player.inventory.setInventorySlotContents(0, new ItemStack(Items.apple));
        if ("cancelled".equals(kind)) cancelInteraction = true;
        if ("occupied".equals(kind)) {
            occupied = new EntitySit(world, X + .5, Y + .5, Z + .5, block.joyType(), X, Y, Z);
            spawn(occupied);
            ((TileEntityJoy) world.getTileEntity(X, Y, Z)).setSitEntityId(occupied.getEntityId());
            occupant = new EntityPig(world);
            occupant.setPosition(occupied.posX, occupied.posY, occupied.posZ);
            spawn(occupant);
            occupant.mountEntity(occupied);
        }
        require(!use(), kind + " joy interaction is rejected");
        require(interactions == 1 && seatJoins == 0 && newSeat == null, kind + " reaches event without new seat");
        require(
            player.ridingEntity == originalMount && originalMount.riddenByEntity == player,
            kind + " preserves original riding relationship");
        if (occupied != null) require(
            occupant.ridingEntity == occupied && occupied.riddenByEntity == occupant,
            "occupied seat and its passenger stay unchanged");
        if ("held".equals(kind)) require(
            player.getHeldItem()
                .getItem() == Items.apple && player.getHeldItem().stackSize == 1,
            "held item is preserved");
        scenario(kind + " " + block.getUnlocalizedName());
    }

    private void onFoot(BlockJoy block) {
        reset(block, false, true);
        player.mountEntity(null);
        require(use(), "on-foot empty-handed player retains ordinary joy interaction");
        require(
            interactions == 1 && seatJoins == 1 && player.ridingEntity == newSeat && newSeat.riddenByEntity == player,
            "on-foot use creates one reciprocal seat");
        scenario("on-foot " + block.getUnlocalizedName());
    }

    private void verifyJoyAward(BlockJoy[] blocks) {
        net.minecraft.stats.Achievement award = (net.minecraft.stats.Achievement) net.minecraft.stats.StatList
            .func_151177_a("achievement.touhou_little_maid.maid_sit_joy");
        require(
            award != null && !player.func_147099_x()
                .hasAchievementUnlocked(award),
            "fresh joy achievement");
        require(world.spawnEntityInWorld(player), "owner joins world");
        int before = player.experienceTotal;
        for (BlockJoy block : blocks) {
            reset(block, false, false);
            EntityMaid maid = new EntityMaid(world);
            maid.setMaidOwner(player);
            maid.setPosition(X + .5, Y + 1, Z + .5);
            spawn(maid);
            require(maid.getOwner() == player, "live achievement owner");
            EntityPig other = new EntityPig(world);
            other.setPosition(X + .5, Y + 1, Z + .5);
            spawn(other);
            active = true;
            try {
                require(block.trySit(world, X, Y, Z, other), "reserve seat");
                int previous = player.experienceTotal;
                boolean unlocked = player.func_147099_x()
                    .hasAchievementUnlocked(award);
                require(!block.trySit(world, X, Y, Z, maid) && maid.ridingEntity == null, "occupied seat rejected");
                require(
                    player.experienceTotal == previous && player.func_147099_x()
                        .hasAchievementUnlocked(award) == unlocked,
                    "no reward for rejected boarding");
                other.mountEntity(null);
                newSeat.setDead();
                require(block.trySit(world, X, Y, Z, maid) && maid.ridingEntity == newSeat, "maid boards freed seat");
                require(
                    player.func_147099_x()
                        .hasAchievementUnlocked(award) && player.experienceTotal == before + 50,
                    "award owner exactly once across joy blocks");
            } finally {
                active = false;
            }
        }
        System.out.println("MAID_JOY_AWARD_PASS");
    }

    private void maidControls(BlockJoy block) {
        reset(block, false, true);
        EntityMaid maid = new EntityMaid(world);
        maid.setMaidOwner(player);
        maid.setPosition(X + .5, Y + 1, Z + .5);
        spawn(maid);
        EntityChair maidMount = new EntityChair(world);
        maidMount.setPosition(X + .5, Y + 1, Z + .5);
        spawn(maidMount);
        maid.mountEntity(maidMount);
        require(!block.trySit(world, X, Y, Z, maid), "already-riding maid remains rejected by AI boarding entry");
        require(
            maid.ridingEntity == maidMount && maidMount.riddenByEntity == maid,
            "maid original mount stays reciprocal");
        scenario("maid-riding " + block.getUnlocalizedName());
        maid.dismountByOwner();
        require(maid.isBoardingOnCooldown(), "native owner dismount starts maid cooldown");
        require(
            !block.trySit(world, X, Y, Z, maid) && maid.ridingEntity == null,
            "maid cooldown continues to reject joy boarding");
        scenario("maid-cooldown " + block.getUnlocalizedName());
    }

    private void spawn(Entity entity) {
        require(
            world.spawnEntityInWorld(entity),
            "fixture joins world: " + entity.getClass()
                .getSimpleName());
        fixtures.add(entity);
    }

    private void scenario(String label) {
        scenarios++;
        System.out.println("JOY_PLAYER_TRANSFER_CASE " + label);
    }

    private void require(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }

    private void finish(String result) {
        done = true;
        try {
            Files.write(Paths.get("result.txt"), (result + "\n").getBytes(StandardCharsets.UTF_8));
        } catch (java.io.IOException failure) {
            throw new RuntimeException(failure);
        } finally {
            MinecraftServer.getServer()
                .initiateShutdown();
        }
    }
}
