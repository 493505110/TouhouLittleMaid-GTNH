package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.common.util.FakePlayerFactory;

import com.github.tartaricacid.touhoulittlemaid.api.game.gomoku.GomokuCodec;
import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.block.properties.GomokuPart;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidBoardGame;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ItemBoardState;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.task.MaidTaskManager;
import com.github.tartaricacid.touhoulittlemaid.task.TaskBoardGames;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityBoard;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityCChess;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityGomoku;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityWChess;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Registered board task, loaded boards and native paths; does not test automatic scheduling. */
@Mod(
    modid = "tlm_board_search_smoke",
    name = "Maid board search smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidBoardSearchSmoke {

    private static final int Y = 80;
    private final List<String> observations = new ArrayList<String>();
    private final List<String> failures = new ArrayList<String>();
    private final List<Entity> entities = new ArrayList<Entity>();
    private final List<TileEntityBoard> boards = new ArrayList<TileEntityBoard>();
    private final List<ForgeChunkManager.Ticket> chunkTickets = new ArrayList<ForgeChunkManager.Ticket>();
    private WorldServer world;
    private EntityMaid maid;
    private EntityAIBase goal;
    private int oldWorkRange;
    private int oldFollowRange;
    private int ticks;
    private int cases;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        ForgeChunkManager.setForcedChunkLoadingCallback(
            this,
            (tickets, loadedWorld) -> {
                for (ForgeChunkManager.Ticket ticket : tickets) ForgeChunkManager.releaseTicket(ticket);
            });
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END || ++this.ticks < 40) return;
        try {
            setup();
            runCase("board_import", this::verifyImports);
            runCase("corner_without_center", this::cornerWithoutCenter);
            runCase("home_large_radius", () -> positive(ModBlocks.GOMOKU, 0, 20, true));
            runCase("home_offset_center", () -> positive(ModBlocks.GOMOKU, -20, 20, true));
            runCase("follow_inside_seven", () -> positive(ModBlocks.GOMOKU, 0, 7, false));
            runCase("follow_outside_nine", () -> negative(0, 9, false));
            runCase("occupied_near_choose_far", this::occupied);
            runCase("outside_home", () -> negative(24, 34, true));
            runCase("home_cchess", () -> positive(ModBlocks.CCHESS, 0, 20, true));
            runCase("home_wchess", () -> positive(ModBlocks.WCHESS, 0, 20, true));
            runCase("nearest_center", () -> {
                createMaid(0, true);
                board(ModBlocks.GOMOKU, -6);
                selectAndRoute(board(ModBlocks.GOMOKU, 5));
            });
            for (int turn = 0; turn < 4; turn++) {
                final int facing = turn;
                runCase("seat_" + turn, () -> seatAtEdge(facing));
            }
            record("SUMMARY cases=" + this.cases + " failures=" + this.failures.size());
            require(this.cases == 15 && this.failures.isEmpty(), "complete board matrix: " + this.failures);
            System.out
                .println("MAID_BOARD_SEARCH_PASS cases=15 registeredTask=true nativePath=true schedulerDriven=false");
            finish(null);
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private void cornerWithoutCenter() {
        createMaid(0, true);
        Block block = ModBlocks.GOMOKU;
        for (int turn = 0; turn < 4; turn++) {
            this.maid.rotationYaw = turn * 90;
            require(this.world.setBlock(5, Y, 0, block, GomokuPart.CENTER.ordinal(), 3), "place center");
            block.onBlockPlacedBy(this.world, 5, Y, 0, this.maid, new ItemStack(block));
            int[] metadata = new int[9];
            for (GomokuPart part : GomokuPart.values()) {
                metadata[part.ordinal()] = this.world.getBlockMetadata(5 + part.getPosX(), Y, part.getPosY());
            }
            this.world.setBlockToAir(4, Y, -1);
            for (GomokuPart part : GomokuPart.values()) {
                int x = 5 + part.getPosX();
                int z = part.getPosY();
                require(this.world.isAirBlock(x, Y, z), "corner removal clears board " + part);
                if (x == 5 || z == 0) continue;
                require(this.world.setBlock(x, Y, z, block, metadata[part.ordinal()], 3), "restore isolated corner");
                boolean box = (x < 5) == (z < 0) ? turn % 2 == 1 : turn % 2 == 0;
                double height = block.getCollisionBoundingBoxFromPool(this.world, x, Y, z).maxY - Y;
                require(height == (box ? 0.25D : 0.125D), "orphan corner height " + part + " turn " + turn);
                this.world.setBlockToAir(x, Y, z);
            }
        }
    }

    private void verifyImports() {
        createMaid(0, true);
        TileEntityGomoku gomoku = (TileEntityGomoku) board(ModBlocks.GOMOKU, 5);
        TileEntityCChess xiangqi = (TileEntityCChess) board(ModBlocks.CCHESS, 10);
        TileEntityWChess chess = (TileEntityWChess) board(ModBlocks.WCHESS, 15);
        int total = importStates("gomoku", ModItems.GOMOKU_BOARD_STATE, gomoku)
            + importStates("xiangqi", ModItems.CCHESS_BOARD_STATE, xiangqi)
            + importStates("chess", ModItems.WCHESS_BOARD_STATE, chess);
        require(total == 15, "all built-in states applied");
        xiangqi.setCheckmate(true);
        ItemStack bad = new ItemStack(ModItems.CCHESS_BOARD_STATE);
        ItemBoardState.setState(bad, "99/1P1k5/4b4/3P5/6b2/9/9/9/9/4K4 w - - 0 1", "", "");
        ItemBoardState.apply(bad, xiangqi, FakePlayerFactory.getMinecraft(this.world));
        require(xiangqi.isCheckmate(), "overwide rank rejected without changing game");
    }

    private int importStates(String name, Item item, TileEntityBoard tile) {
        String path = "/assets/touhou_little_maid/board_states/" + name + ".json";
        int count = 0;
        try (InputStream in = getClass().getResourceAsStream(path)) {
            for (JsonElement row : new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8))
                .getAsJsonArray()) {
                String data = row.getAsJsonObject()
                    .get("data")
                    .getAsString();
                if (tile instanceof TileEntityCChess) ((TileEntityCChess) tile).setCheckmate(true);
                if (tile instanceof TileEntityWChess) ((TileEntityWChess) tile).setStalemate(true);
                if (tile instanceof TileEntityGomoku) {
                    ((TileEntityGomoku) tile).reset();
                    data = data.replace(",", "　,");
                }
                ItemStack stack = new ItemStack(item);
                ItemBoardState.setState(stack, data, "", "");
                ItemBoardState.apply(stack, tile, FakePlayerFactory.getMinecraft(this.world));
                if (tile instanceof TileEntityGomoku) {
                    require(
                        ((TileEntityGomoku) tile).getChessCounter() == GomokuCodec.decode(data)
                            .turnCount(),
                        "gomoku loaded");
                } else if (tile instanceof TileEntityCChess) {
                    require(!((TileEntityCChess) tile).isCheckmate(), "xiangqi clears checkmate");
                } else require(!((TileEntityWChess) tile).isStalemate(), "chess clears stalemate");
                count++;
            }
        } catch (Exception e) {
            throw new AssertionError(path, e);
        }
        return count;
    }

    private void setup() {
        this.world = MinecraftServer.getServer()
            .worldServerForDimension(0);
        require(!this.world.isRemote, "actual WorldServer");
        this.world.setWorldTime(1000L);
        this.world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        this.oldWorkRange = GeneralConfig.maidWorkRange;
        this.oldFollowRange = GeneralConfig.maidNonHomeRange;
        GeneralConfig.maidWorkRange = 32;
        GeneralConfig.maidNonHomeRange = 8;
        ForgeChunkManager.Ticket ticket = null;
        int held = 24;
        for (int cx = -6; cx <= 6; cx++) {
            for (int cz = -5; cz <= 4; cz++) {
                if (held == 24) {
                    ticket = ForgeChunkManager.requestTicket(this, this.world, ForgeChunkManager.Type.NORMAL);
                    require(ticket != null, "allocate native search-area chunk ticket");
                    this.chunkTickets.add(ticket);
                    held = 0;
                }
                this.world.theChunkProviderServer.loadChunk(cx, cz);
                ForgeChunkManager.forceChunk(ticket, new ChunkCoordIntPair(cx, cz));
                held++;
            }
        }
        for (int x = -24; x <= 44; x++) {
            for (int z = -4; z <= 4; z++) {
                this.world.setBlock(x, Y - 1, z, Blocks.stone);
                for (int y = Y; y <= Y + 3; y++) this.world.setBlockToAir(x, y, z);
            }
        }
        require(MaidTaskManager.get(TaskBoardGames.ID) instanceof TaskBoardGames, "registered production board task");
        record(
            "START label=" + System.getProperty("tlm.board.search.case", "fixed")
                + " java="
                + System.getProperty("java.version")
                + " directGoal=true schedulerDriven=false");
    }

    private void runCase(String name, Scenario scenario) {
        ++this.cases;
        try {
            scenario.run();
            record("CASE_PASS " + name);
        } catch (Throwable failure) {
            this.failures.add(name + ": " + failure);
            failure.printStackTrace();
            record("CASE_FAIL " + name + " " + failure);
        } finally {
            cleanup();
        }
    }

    private void createMaid(int x, boolean home) {
        this.maid = new EntityMaid(this.world);
        this.maid.setPosition(x + 0.5D, Y, 0.5D);
        this.maid.setTamed(true);
        this.maid.setPickupEnabled(false);
        this.maid.onGround = true;
        require(this.maid.setTask(TaskBoardGames.ID), "select actual board task");
        spawn(this.maid);
        if (home) {
            this.maid.setSchedulePoint("work", 0, Y, 0);
            this.maid.setSchedulePoint("idle", 0, Y, 0);
            this.maid.setSchedulePoint("rest", 0, Y, 0);
            this.maid.setScheduleDimension(0);
            this.maid.setScheduleConfigured(true);
            this.maid.setHomeMode(true);
            require(this.maid.isHomeMode() && this.maid.hasHome(), "actual active home restriction");
            require(
                this.maid.getHomePosition().posX == 0 && this.maid.func_110174_bM() == 32,
                "actual home center and radius");
        } else require(!this.maid.hasHome(), "follow route has no home restriction");
        this.goal = MaidTaskManager.get(TaskBoardGames.ID)
            .createTask(this.maid);
        require(this.goal instanceof EntityAIMaidBoardGame, "registered task creates actual production goal");
    }

    private TileEntityBoard board(Block block, int x) {
        require(
            this.world.setBlock(x, Y, 0, block, GomokuPart.CENTER.ordinal(), 3),
            "actual registered board block placed");
        block.onBlockPlacedBy(this.world, x, Y, 0, this.maid, new ItemStack(block));
        TileEntity tile = this.world.getTileEntity(x, Y, 0);
        require(tile instanceof TileEntityBoard, "real board tile created by block");
        TileEntityBoard board = (TileEntityBoard) tile;
        board.setFacingFromYaw(0);
        this.boards.add(board);
        require(this.world.loadedTileEntityList.contains(board) && !board.isInvalid(), "board is actually loaded");
        return board;
    }

    private void positive(Block block, int maidX, int boardX, boolean home) {
        createMaid(maidX, home);
        selectAndRoute(board(block, boardX));
    }

    private void negative(int maidX, int boardX, boolean home) {
        createMaid(maidX, home);
        TileEntityBoard board = board(ModBlocks.GOMOKU, boardX);
        checkPreconditions(board, !home);
        require(!this.goal.shouldExecute(), "out-of-area board cannot start production goal");
        require(
            this.maid.getNavigator()
                .noPath(),
            "rejected board does not create route");
    }

    private void seatAtEdge(int facing) {
        createMaid(0, true);
        this.maid.getBrain()
            .tick();
        TileEntityBoard board = board(ModBlocks.GOMOKU, 2);
        board.setFacingFromYaw(-90 * facing);
        this.maid.setPosition(0.5D, Y + 0.5D, 0.5D);
        require(!board.trySeatMaid(this.maid), "exactly two blocks away");
        this.maid.setPosition(0.6D, Y + 0.5D, 0.5D);
        require(this.goal.shouldExecute(), "within seating range");
        this.goal.startExecuting();
        this.goal.updateTask();
        Vec3 expected = board.getMaidSeatPosition();
        Entity seat = this.maid.ridingEntity;
        require(seat instanceof EntitySit, "mounted at board edge");
        this.entities.add(seat);
        require(seat.posX == expected.xCoord && seat.posY == Y + 0.1D && seat.posZ == expected.zCoord, "seat position");
    }

    private void occupied() {
        createMaid(0, true);
        TileEntityBoard near = board(ModBlocks.GOMOKU, 2);
        TileEntityBoard far = board(ModBlocks.GOMOKU, 20);
        Vec3 position = near.getMaidSeatPosition();
        EntitySit seat = new EntitySit(
            this.world,
            position.xCoord,
            position.yCoord,
            position.zCoord,
            EntitySit.BOARD_GAME,
            near.xCoord,
            near.yCoord,
            near.zCoord);
        spawn(seat);
        EntityMaid blocker = new EntityMaid(this.world);
        blocker.setPosition(position.xCoord, position.yCoord, position.zCoord);
        blocker.setTamed(true);
        spawn(blocker);
        blocker.mountEntity(seat);
        require(blocker.ridingEntity == seat && seat.riddenByEntity == blocker, "actual occupied seat");
        require(
            EntitySit.hasSeat(this.world, near.xCoord, near.yCoord, near.zCoord, EntitySit.BOARD_GAME),
            "production seat lookup observes occupied near board");
        selectAndRoute(far);
    }

    private void selectAndRoute(TileEntityBoard board) {
        checkPreconditions(board, true);
        require(this.goal.shouldExecute(), "production goal discovers in-range loaded board");
        this.goal.startExecuting();
        require(this.goal.continueExecuting(), "selected board remains valid");
        this.goal.updateTask();
        PathEntity path = this.maid.getNavigator()
            .getPath();
        require(path != null && path.getCurrentPathLength() > 0, "actual native route starts");
        PathPoint end = path.getFinalPathPoint();
        Vec3 expected = Vec3.createVectorHelper(board.xCoord, Y, board.zCoord);
        require(
            end != null && Math.abs(end.xCoord - MathHelper.floor_double(expected.xCoord)) <= 1
                && Math.abs(end.yCoord - Y) <= 1
                && Math.abs(end.zCoord - MathHelper.floor_double(expected.zCoord)) <= 1,
            "native route endpoint belongs to selected board center");
        record(
            "ROUTE board=" + board.getClass()
                .getSimpleName()
                + " x="
                + board.xCoord
                + " maidX="
                + this.maid.posX
                + " home="
                + this.maid.hasHome()
                + " endpoint="
                + end.xCoord
                + ","
                + end.yCoord
                + ","
                + end.zCoord);
    }

    private void checkPreconditions(TileEntityBoard board, boolean requirePath) {
        // Hodgepodge checks the full range+8 XYZ search box before allowing vanilla navigation.
        int x = MathHelper.floor_double(this.maid.posX);
        int z = MathHelper.floor_double(this.maid.posZ);
        int reach = MathHelper.floor_float(
            this.maid.getNavigator()
                .getPathSearchRange() + 8);
        require(
            this.world.checkChunksExist(x - reach, Y - reach, z - reach, x + reach, Y + reach, z + reach),
            "complete native XYZ search box remains loaded");
        Vec3 seat = Vec3.createVectorHelper(board.xCoord + 0.5D, Y, board.zCoord + 0.5D);
        PathEntity path = this.maid.getNavigator()
            .getPathToXYZ(seat.xCoord, seat.yCoord, seat.zCoord);
        record(
            "PRECONDITION boardX=" + board.xCoord
                + " tamed="
                + this.maid.isTamed()
                + " sitting="
                + this.maid.isSitting()
                + " onGround="
                + this.maid.onGround
                + " riding="
                + this.maid.ridingEntity
                + " homeAllowed="
                + this.maid.isWithinHomeDistance(board.xCoord, board.yCoord, board.zCoord)
                + " seat="
                + seat
                + " path="
                + path);
        require(
            this.maid.isTamed() && !this.maid.isSitting() && this.maid.onGround && this.maid.ridingEntity == null,
            "actual movable maid");
        if (requirePath) require(path != null, "fixture supplies native path before testing selection");
    }

    private void spawn(Entity entity) {
        entity.forceSpawn = true;
        require(this.world.spawnEntityInWorld(entity), "actual entity spawn");
        this.entities.add(entity);
        require(entity.addedToChunk && this.world.loadedEntityList.contains(entity), "real chunk/world membership");
    }

    private void cleanup() {
        if (this.goal != null) this.goal.resetTask();
        this.goal = null;
        for (Entity entity : this.entities) this.world.removePlayerEntityDangerously(entity);
        this.entities.clear();
        for (TileEntityBoard board : this.boards) this.world.setBlockToAir(board.xCoord, board.yCoord, board.zCoord);
        this.boards.clear();
        this.maid = null;
    }

    private void record(String line) {
        this.observations.add(line);
        System.out.println("MAID_BOARD_SEARCH " + line);
    }

    private void finish(Throwable failure) {
        if (this.done) return;
        this.done = true;
        try {
            if (failure != null) {
                failure.printStackTrace();
                record("FAIL " + failure);
            }
            cleanup();
            for (ForgeChunkManager.Ticket ticket : this.chunkTickets) ForgeChunkManager.releaseTicket(ticket);
            this.chunkTickets.clear();
            GeneralConfig.maidWorkRange = this.oldWorkRange;
            GeneralConfig.maidNonHomeRange = this.oldFollowRange;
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

    private interface Scenario {

        void run() throws Exception;
    }
}
