package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.init.Blocks;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeChunkManager;

import com.github.tartaricacid.touhoulittlemaid.entity.ai.navigation.MaidSwimPathFinder;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.gtnewhorizon.gtnhlib.blockpos.BlockPos;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Real-world multiple-goal, arrival, budget and indexed-heap regression. */
@Mod(
    modid = "tlm_swim_search_smoke",
    name = "Maid swim search smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidSwimSearchSmoke {

    private static final int X = 24;
    private static final int Y = 80;
    private static final int Z = 24;

    private final List<String> observations = new ArrayList<String>();
    private final List<ForgeChunkManager.Ticket> tickets = new ArrayList<ForgeChunkManager.Ticket>();
    private WorldServer world;
    private EntityMaid maid;
    private int ticks;
    private int probes;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        ForgeChunkManager.setForcedChunkLoadingCallback(
            this,
            (loaded, level) -> {
                for (ForgeChunkManager.Ticket ticket : loaded) ForgeChunkManager.releaseTicket(ticket);
            });
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END || ++ticks != 40) return;
        try {
            setup();
            testHeap();
            testTargets();
            testAccuracy();
            testBudget();
            testPartialSelection();
            testTerrainCosts();
            finish(null);
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private void setup() {
        world = MinecraftServer.getServer()
            .worldServerForDimension(0);
        world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        ForgeChunkManager.Ticket ticket = null;
        int held = 24;
        for (int cx = 0; cx <= 3; cx++) {
            for (int cz = 0; cz <= 3; cz++) {
                if (held == 24) {
                    ticket = ForgeChunkManager.requestTicket(this, world, ForgeChunkManager.Type.NORMAL);
                    require(ticket != null, "allocate loaded search chunks");
                    tickets.add(ticket);
                    held = 0;
                }
                world.theChunkProviderServer.loadChunk(cx, cz);
                ForgeChunkManager.forceChunk(ticket, new ChunkCoordIntPair(cx, cz));
                held++;
            }
        }
        for (int x = X - 1; x <= X + 21; x++) {
            for (int y = Y - 1; y <= Y + 3; y++) {
                for (int z = Z - 1; z <= Z + 1; z++) {
                    boolean water = x >= X && x <= X + 20 && y >= Y && y <= Y + 2 && z == Z;
                    world.setBlock(x, y, z, water ? Blocks.water : Blocks.stone, 0, 2);
                }
            }
        }
        maid = new EntityMaid(world);
        maid.setPosition(X + 0.5D, Y, Z + 0.5D);
        require(maid.width == 0.6F && maid.height == 1.8F, "standing volume is unchanged");
    }

    private MaidSwimPathFinder.SwimPath route(Set<BlockPos> goals, int accuracy, float depth) {
        PathEntity result = new MaidSwimPathFinder(maid).findPath(goals, 64.0F, accuracy, depth);
        require(result == null || result instanceof MaidSwimPathFinder.SwimPath, "search returns its native path type");
        return (MaidSwimPathFinder.SwimPath) result;
    }

    private static Set<BlockPos> goals(BlockPos... positions) {
        return new HashSet<BlockPos>(Arrays.asList(positions));
    }

    private static BlockPos point(int dx) {
        return new BlockPos(X + dx, Y, Z);
    }

    private void testTargets() {
        require(route(goals(), 0, 1.0F) == null, "empty targets return no path");
        pass("EMPTY_TARGETS", "null");
        MaidSwimPathFinder.SwimPath nearest = route(goals(point(18), point(6)), 0, 1.0F);
        require(
            nearest.canReach() && nearest.getTarget()
                .equals(point(6)),
            "first reachable alternative wins");
        require(
            nearest.getFinalPathPoint()
                .equals(new PathPoint(X + 6, Y, Z)),
            "chosen target endpoint");
        pass("MULTIPLE_TARGETS", "selected=6 steps=" + nearest.getCurrentPathLength());
        Set<BlockPos> requested = goals(point(6), point(18));
        MaidSwimPathFinder.SwimPath snapshot = route(requested, 0, 1.0F);
        requested.clear();
        requested.add(point(4));
        MaidSwimPathFinder.SwimPath same = route(goals(point(18), point(6)), 0, 1.0F);
        require(snapshot.isSamePath(same), "caller mutations do not change the stored request set");
        MaidSwimPathFinder.SwimPath single = route(goals(point(6)), 0, 1.0F);
        require(!snapshot.isSamePath(single), "identical nodes with a different request set are distinct");
        pass("REQUEST_IDENTITY", "defensive snapshot and full set identity");
    }

    private void testAccuracy() {
        barrier(6);
        MaidSwimPathFinder.SwimPath exact = route(goals(point(6)), 0, 1.0F);
        MaidSwimPathFinder.SwimPath near = route(goals(point(6)), 1, 1.0F);
        require(!exact.canReach() && near.canReach(), "accuracy controls arrival at a blocked target");
        require(
            exact.getFinalPathPoint()
                .equals(near.getFinalPathPoint()),
            "accuracy preserves the best endpoint");
        require(
            near.getTarget()
                .equals(point(6)),
            "arrival tolerance does not rewrite the requested target");
        require(!near.isSamePath(exact), "accuracy and reach state distinguish equivalent routes");
        pass("ACCURACY_BLOCKED", "endpoint=5 exact=false accuracyOne=true");
        Set<BlockPos> diagonal = goals(new BlockPos(X + 1, Y, Z + 1));
        MaidSwimPathFinder.SwimPath one = route(diagonal, 1, 1.0F);
        MaidSwimPathFinder.SwimPath two = route(diagonal, 2, 1.0F);
        require(one.canReach() && one.getFinalPathPoint().xCoord == X + 1, "accuracy one uses Manhattan distance");
        require(two.canReach() && two.getFinalPathPoint().xCoord == X, "accuracy two reaches from the start");
        require(two.getVectorFromIndex(maid, 0).xCoord == maid.posX, "start-only route retains actual position");
        pass("MANHATTAN_ACCURACY", "diagonalOne=one step diagonalTwo=start");
        barrier(-1);
    }

    private void testBudget() {
        Set<BlockPos> adjacent = goals(point(1));
        MaidSwimPathFinder.SwimPath zero = route(adjacent, 0, 0.0F);
        require(!zero.canReach() && zero.getFinalPathPoint().xCoord == X, "zero budget does not pop the start");
        pass("ZERO_BUDGET", "partial start");
        MaidSwimPathFinder.SwimPath generated = route(adjacent, 0, 2.0F / 1024.0F);
        require(
            !generated.canReach() && generated.getFinalPathPoint().xCoord == X + 1,
            "last expansion may generate the target without reaching it");
        MaidSwimPathFinder.SwimPath reached = route(adjacent, 0, 3.0F / 1024.0F);
        require(reached.canReach(), "one more budget slot permits target pop");
        pass("SCALED_BUDGET", "budget2=generated budget3=reached");
    }

    private void testPartialSelection() {
        barrier(6);
        MaidSwimPathFinder.SwimPath result = route(goals(point(-1), point(6)), 0, 1.0F);
        require(
            !result.canReach() && result.getTarget()
                .equals(point(-1)),
            "equally close partial targets prefer the shorter reconstructed path");
        require(result.getFinalPathPoint().xCoord == X, "partial selection can retain the start");
        pass("PARTIAL_MULTI_TARGET", "remainingManhattan=1 shortest=start");
    }

    private void barrier(int offset) {
        for (int y = Y; y <= Y + 2; y++) {
            world.setBlock(X + 6, y, Z, offset == 6 ? Blocks.stone : Blocks.water, 0, 2);
        }
    }

    private void testTerrainCosts() {
        final int startX = 8;
        final int endX = 18;
        final int row = 40;
        fillPool(70);
        for (int x = startX + 1; x < endX; x++) {
            for (int y = 70; y <= 75; y++) world.setBlock(x, y, row - 1, Blocks.stone, 0, 2);
        }
        maid.setPosition(startX + 0.5D, 72, row + 0.5D);
        MaidSwimPathFinder.SwimPath border = route(goals(new BlockPos(endX, 72, row)), 0, 1.0F);
        require(border.canReach(), "water-border alternative reaches the target");
        boolean detoured = false;
        for (int i = 0; i < border.getCurrentPathLength(); i++) {
            if (border.getPathPointFromIndex(i).zCoord != row) detoured = true;
        }
        require(detoured, "open water is preferred over the shorter route alongside blocked stone");
        pass("WATER_BORDER_COST", "blocked-side direct route loses to open-water detour");

        fillPool(78);
        for (int x = startX + 1; x < endX; x++) {
            world.setBlock(x, 79, row, Blocks.stone, 0, 2);
            for (int y = 80; y <= 83; y++) world.setBlock(x, y, row, Blocks.air, 0, 2);
        }
        maid.setPosition(startX + 0.5D, 80, row + 0.5D);
        MaidSwimPathFinder.SwimPath walking = route(goals(new BlockPos(endX, 80, row)), 0, 1.0F);
        require(walking.canReach(), "walkable alternative reaches the target");
        for (int i = 0; i < walking.getCurrentPathLength(); i++) {
            PathPoint node = walking.getPathPointFromIndex(i);
            require(
                node.xCoord <= startX || node.xCoord >= endX || node.zCoord != row || node.yCoord != 80,
                "water is preferred over the shorter dry walkable bridge");
        }
        pass("WALKABLE_COST", "dry bridge loses to water detour");

        fillPool(49);
        maid.setPosition(startX + 0.5D, 52, row + 0.5D);
        MaidSwimPathFinder.SwimPath deep = route(goals(new BlockPos(endX, 52, row)), 0, 1.0F);
        require(deep.canReach(), "deep route reaches its underwater target");
        boolean rose = false;
        for (int i = 0; i < deep.getCurrentPathLength(); i++) {
            if (deep.getPathPointFromIndex(i).yCoord >= 53) rose = true;
        }
        require(rose, "water below sea level minus ten prefers an available shallower route");
        maid.setPosition(startX + 0.5D, 53, row + 0.5D);
        MaidSwimPathFinder.SwimPath threshold = route(goals(new BlockPos(endX, 53, row)), 0, 1.0F);
        require(threshold.canReach(), "threshold route reaches its target");
        for (int i = 0; i < threshold.getCurrentPathLength(); i++) {
            require(
                threshold.getPathPointFromIndex(i).yCoord == 53,
                "the strict depth threshold does not penalize Y=53");
        }
        pass("DEEP_WATER_COST", "seaLevel=63 y52 rises y53 stays level");
    }

    private void fillPool(int bottom) {
        for (int x = 4; x <= 22; x++) {
            for (int y = bottom - 1; y <= bottom + 8; y++) {
                for (int z = 35; z <= 45; z++) {
                    boolean water = x > 4 && x < 22 && y >= bottom && y < bottom + 8 && z > 35 && z < 45;
                    world.setBlock(x, y, z, water ? Blocks.water : Blocks.stone, 0, 2);
                }
            }
        }
    }

    private void testHeap() throws Exception {
        Class<?> nodeType = Class.forName(MaidSwimPathFinder.class.getName() + "$Node");
        Class<?> heapType = Class.forName(MaidSwimPathFinder.class.getName() + "$NodeHeap");
        Constructor<?> nodeConstructor = nodeType
            .getDeclaredConstructor(PathPoint.class, nodeType, double.class, double.class, double.class, int.class);
        Constructor<?> heapConstructor = heapType.getDeclaredConstructor();
        nodeConstructor.setAccessible(true);
        heapConstructor.setAccessible(true);
        Method add = heapType.getDeclaredMethod("add", nodeType);
        Method remove = heapType.getDeclaredMethod("remove");
        Method update = heapType.getDeclaredMethod("update", nodeType, float.class);
        add.setAccessible(true);
        remove.setAccessible(true);
        update.setAccessible(true);
        Field priority = nodeType.getDeclaredField("priority");
        Field cell = nodeType.getDeclaredField("cell");
        priority.setAccessible(true);
        cell.setAccessible(true);
        Object heap = heapConstructor.newInstance();
        Object[] nodes = new Object[4];
        float[] costs = { 0.0F, 1.0F, 1.0F, 2.0F };
        for (int i = 0; i < nodes.length; i++) {
            nodes[i] = nodeConstructor.newInstance(new PathPoint(i, 0, 0), null, (double) i, 0.0D, 0.0D, 0);
            priority.setFloat(nodes[i], costs[i]);
            add.invoke(heap, nodes[i]);
        }
        int[] order = { 0, 2, 1, 3 };
        for (int expected : order) {
            PathPoint popped = (PathPoint) cell.get(remove.invoke(heap));
            require(popped.xCoord == expected, "equal children select the right child before the left");
        }
        pass("HEAP_EQUAL_CHILDREN", "order=0,2,1,3 (official 1.20.1 BinaryHeap)");
        for (int i = 0; i < nodes.length; i++) {
            priority.setFloat(nodes[i], (i + 1) * 10.0F);
            add.invoke(heap, nodes[i]);
        }
        update.invoke(heap, nodes[3], 5.0F);
        update.invoke(heap, nodes[2], 50.0F);
        int[] updatedOrder = { 3, 0, 1, 2 };
        for (int expected : updatedOrder) {
            require(
                ((PathPoint) cell.get(remove.invoke(heap))).xCoord == expected,
                "indexed updates preserve ordering");
        }
        pass("HEAP_IN_PLACE_UPDATES", "decrease and increase, no stale entries");
    }

    private void pass(String name, String details) {
        probes++;
        String line = name + " PASS " + details;
        observations.add(line);
        System.out.println("MAID_SWIM_SEARCH " + line);
    }

    private void finish(Throwable failure) {
        done = true;
        if (failure != null) {
            failure.printStackTrace();
            observations.add("FAIL " + failure);
        }
        try {
            if (maid != null) maid.setDead();
            for (ForgeChunkManager.Ticket ticket : tickets) ForgeChunkManager.releaseTicket(ticket);
            observations.add("PROBES=" + probes);
            Files.write(Paths.get("observations.txt"), observations, StandardCharsets.UTF_8);
            Files.write(Paths.get("result.txt"), (failure == null ? "PASS" : "FAIL").getBytes(StandardCharsets.UTF_8));
        } catch (Throwable cleanupFailure) {
            cleanupFailure.printStackTrace();
        } finally {
            MinecraftServer.getServer()
                .initiateShutdown();
        }
    }

    private static void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
