package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAILookIdle;
import net.minecraft.entity.ai.EntityAISwimming;
import net.minecraft.entity.ai.EntityAITasks;
import net.minecraft.entity.ai.EntityAIWander;
import net.minecraft.entity.ai.EntityAIWatchClosest;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.util.MathHelper;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraftforge.common.ForgeChunkManager;

import com.github.tartaricacid.touhoulittlemaid.entity.monster.EntityFairy;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.ObfuscationReflectionHelper;
import io.netty.channel.embedded.EmbeddedChannel;

/** MIT. Real WorldServer ticks verify production fairy look acquisition, visibility and arbitration. */
public final class DedicatedFairyLookChecks implements AutoCloseable {

    private static final int X = 1200;
    private static final int Y = 100;
    private static final int Z = 1200;
    private static final int TIMEOUT_TICKS = 180;

    private enum Stage {
        BOUNDARY,
        OUTSIDE,
        PLAYER_PRIORITY,
        BLOCKED_NEAREST,
        DEAD_NEAREST,
        INVISIBLE_NEAREST,
        EYE_NEAREST,
        INVISIBLE_BOUNDARY,
        INVISIBLE_ARMORED,
        SNEAKING_BOUNDARY,
        SNEAKING_OUTSIDE,
        RIDING_PLAYER,
        COMPLETE
    }

    private static final class FixturePosition {

        private final Entity entity;
        private final double x;
        private final double y;
        private final double z;

        private FixturePosition(Entity entity) {
            this.entity = entity;
            this.x = entity.posX;
            this.y = entity.posY;
            this.z = entity.posZ;
        }
    }

    /** Controls only the probability gate; all target filters, priorities and look updates stay in production. */
    private static final class LookProbabilityRandom extends Random {

        private static final long serialVersionUID = 1L;
        private int watchGateCalls;
        private int idleGateCalls;
        private int otherFloatCalls;

        private LookProbabilityRandom() {
            super(0L);
        }

        @Override
        public float nextFloat() {
            for (StackTraceElement caller : Thread.currentThread()
                .getStackTrace()) {
                String method = caller.getMethodName();
                if (!method.equals("shouldExecute") && !method.equals("func_75250_a")) continue;
                if (caller.getClassName()
                    .endsWith("EntityFairy$FairyWatchClosest")) {
                    this.watchGateCalls++;
                    return 0.0F;
                }
                if (caller.getClassName()
                    .endsWith("EntityAILookIdle")) {
                    // Idle frequency is outside these target acquisition cases; retain its real registered goal.
                    this.idleGateCalls++;
                    return 1.0F;
                }
            }
            this.otherFloatCalls++;
            return super.nextFloat();
        }
    }

    private final List<FixturePosition> fixtures = new ArrayList<>();
    private final List<int[]> walls = new ArrayList<>();
    private WorldServer world;
    private ForgeChunkManager.Ticket ticket;
    private EntityFairy fairy;
    private LookProbabilityRandom lookRandom;
    private EntityMaid maid;
    private EntityLivingBase rejected;
    private EntityLivingBase expected;
    private EntityPlayerMP player;
    private EmbeddedChannel playerChannel;
    private Stage stage;
    private long stageStartedAt;
    private long lastWorldTime;
    private int naturalWorldTicks;
    private int lastFairyTicks;
    private int naturalFairyTicks;
    private int checks;
    private EntityPlayerMP activeAnchor;
    private EmbeddedChannel activeAnchorChannel;
    private boolean started;
    private boolean closed;

    /** Called from the actual dedicated server END tick; false means observation continues. */
    public boolean step(WorldServer world, Object owner) throws Exception {
        if (this.closed) return true;
        if (!this.started) {
            this.world = world;
            loadFixtureChunks(owner);
            createActiveAnchor();
            startCase(Stage.BOUNDARY);
            this.lastWorldTime = world.getTotalWorldTime();
            this.started = true;
            return false;
        }

        require(world == this.world, "same production WorldServer throughout fairy look scenarios");
        long worldTime = world.getTotalWorldTime();
        if (worldTime <= this.lastWorldTime) return false;
        this.naturalWorldTicks += (int) (worldTime - this.lastWorldTime);
        this.lastWorldTime = worldTime;
        int fairyTicks = this.fairy.ticksExisted;
        require(fairyTicks > this.lastFairyTicks, "fairy advances during an actual WorldServer tick");
        this.naturalFairyTicks += fairyTicks - this.lastFairyTicks;
        this.lastFairyTicks = fairyTicks;
        long elapsed = worldTime - this.stageStartedAt;
        if (elapsed == 1 || elapsed == 3 || elapsed == 9 || elapsed == 30 || elapsed > TIMEOUT_TICKS) {
            observe(elapsed);
        }
        pinFixtures();

        boolean passed;
        if (this.expected == null) {
            check(Math.abs(this.fairy.rotationPitch) < 1.0F, "rejected target never starts the look goal");
            check(
                Math.abs(MathHelper.wrapAngleTo180_float(this.fairy.rotationYawHead)) < 1.0F,
                "rejected target never steers the head, including its first acquisition tick");
            passed = elapsed >= 3;
            if (passed) {
                check(
                    Math.abs(
                        MathHelper.wrapAngleTo180_float(this.fairy.rotationYawHead - bearingYaw(this.fairy, this.maid)))
                        > 45.0F,
                    "rejected target does not steer the fairy head");
            }
        } else {
            passed = looksAt(this.fairy, this.expected);
        }
        if (passed) {
            verifyCaseOutcome();
            casePass(marker(this.stage));
            int next = this.stage.ordinal() + 1;
            if (next == Stage.COMPLETE.ordinal()) {
                System.out.println(
                    "DEDICATED_FAIRY_MAID_LOOK_PASS cases=12 range=8 player=4 maid=5 idle=6" + " naturalWorldTicks="
                        + this.naturalWorldTicks
                        + " fairyTicks="
                        + this.naturalFairyTicks
                        + " actualSocket=false checks="
                        + this.checks);
                close();
                return true;
            }
            startCase(Stage.values()[next]);
        } else if (elapsed > TIMEOUT_TICKS) {
            throw new AssertionError(
                "fairy look case " + this.stage + " timed out after " + TIMEOUT_TICKS + " world ticks");
        }

        return false;
    }

    static void verifySources() throws Exception {
        Path production = DedicatedAcceptanceSmoke.localJarSource(EntityFairy.class);
        Path controller = DedicatedAcceptanceSmoke.localJarSource(DedicatedAcceptanceSmoke.class);
        require(
            Files.isRegularFile(production) && !production.equals(controller),
            "production JAR is separate from controller");
        for (Class<?> type : new Class<?>[] { DedicatedFairyLookChecks.class, Stage.class, FixturePosition.class,
            LookProbabilityRandom.class }) {
            require(
                DedicatedAcceptanceSmoke.localJarSource(type)
                    .equals(controller),
                "fairy checks come from the formal dedicated controller JAR: " + type.getName());
        }
        for (String name : new String[] { "entity.monster.EntityFairy$FairyWatchClosest", "entity.passive.EntityMaid",
            "entity.passive.MaidInventory" }) {
            require(
                DedicatedAcceptanceSmoke
                    .localJarSource(Class.forName("com.github.tartaricacid.touhoulittlemaid." + name))
                    .equals(production),
                "fairy look production owner source " + name);
        }
        System.out.println(
            "DEDICATED_FAIRY_MAID_LOOK_SOURCE_PASS helper=" + controller
                + " production="
                + production
                + " helperSha256="
                + sha256(controller)
                + " productionSha256="
                + sha256(production));
    }

    private static String sha256(Path path) throws Exception {
        return java.util.HexFormat.of()
            .withUpperCase()
            .formatHex(
                java.security.MessageDigest.getInstance("SHA-256")
                    .digest(Files.readAllBytes(path)));
    }

    private void loadFixtureChunks(Object owner) {
        // Keep remote fixture chunks available; a real player anchor activates their entity ticks.
        this.ticket = ForgeChunkManager.requestTicket(owner, this.world, ForgeChunkManager.Type.NORMAL);
        require(this.ticket != null, "real fairy look forced chunk ticket exists");
        for (int chunkX = (X - 40) >> 4; chunkX <= (X + 48) >> 4; chunkX++) {
            for (int chunkZ = (Z - 40) >> 4; chunkZ <= (Z + 48) >> 4; chunkZ++) {
                ForgeChunkManager.forceChunk(this.ticket, new ChunkCoordIntPair(chunkX, chunkZ));
                this.world.theChunkProviderServer.loadChunk(chunkX, chunkZ);
            }
        }
        for (int x = X - 8; x <= X + 16; x++) {
            for (int z = Z - 8; z <= Z + 16; z++) {
                this.world.setBlock(x, Y - 1, z, Blocks.stone, 0, 2);
                for (int y = Y; y <= Y + 8; y++) this.world.setBlock(x, y, z, Blocks.air, 0, 2);
            }
        }
    }

    private void createActiveAnchor() {
        MinecraftServer server = MinecraftServer.getServer();
        this.activeAnchor = new EntityPlayerMP(
            server,
            this.world,
            new GameProfile(UUID.randomUUID(), "FairyLookAnchor"),
            new ItemInWorldManager(this.world));
        this.activeAnchor.theItemInWorldManager.setGameType(WorldSettings.GameType.CREATIVE);
        this.activeAnchor.capabilities.disableDamage = true;
        this.activeAnchor.setPosition(X + 16.0D, Y, Z + 0.5D);
        NetworkManager network = new NetworkManager(false);
        this.activeAnchor.playerNetServerHandler = new NetHandlerPlayServer(server, network, this.activeAnchor) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        this.activeAnchorChannel = new EmbeddedChannel(network);
        require(this.world.spawnEntityInWorld(this.activeAnchor), "active player anchor joins the real WorldServer");
    }

    private void startCase(Stage next) throws Exception {
        clearFixtures();
        this.stage = next;
        double x = X + 0.5D;
        double z = Z + 0.5D;
        this.fairy = fairy(x, Y, z);
        switch (next) {
            case BOUNDARY -> this.expected = this.maid = maid(x + horizontal(8.0D), lookRangeFixtureY(), z);
            case OUTSIDE -> this.maid = maid(x + horizontal(8.01D), lookRangeFixtureY(), z);
            case PLAYER_PRIORITY -> {
                this.maid = maid(x + 2.0D, Y + 1.0D, z);
                this.expected = this.player = player(x, Y + 1.0D, z + 4.0D);
                check(
                    this.fairy.getDistanceSqToEntity(this.maid) < this.fairy.getDistanceSqToEntity(this.player),
                    "closer maid competes with the higher-priority creative player");
            }
            case BLOCKED_NEAREST, DEAD_NEAREST, INVISIBLE_NEAREST -> {
                this.rejected = maid(x + 3.0D, Y + 1.0D, z);
                this.expected = this.maid = maid(x, Y + 1.0D, z + 4.0D);
                if (next == Stage.BLOCKED_NEAREST) {
                    for (int wallY = Y; wallY <= Y + 4; wallY++) {
                        for (int wallZ = Z - 1; wallZ <= Z + 1; wallZ++) {
                            this.world.setBlock(X + 1, wallY, wallZ, Blocks.stone, 0, 2);
                            this.walls.add(new int[] { X + 1, wallY, wallZ });
                        }
                    }
                    check(
                        !this.fairy.canEntityBeSeen(this.rejected) && this.fairy.canEntityBeSeen(this.maid),
                        "real blocks occlude the closer maid while the farther maid remains visible");
                } else if (next == Stage.DEAD_NEAREST) {
                    this.rejected.setHealth(0.0F);
                    check(!this.rejected.isEntityAlive() && !this.rejected.isDead, "dying closer maid remains present");
                } else {
                    this.rejected.setInvisible(true);
                    check(
                        this.rejected.isInvisible(),
                        "closer unarmored maid is invisible outside the two-block minimum");
                }
                check(
                    this.fairy.getDistanceSqToEntity(this.rejected) < this.fairy.getDistanceSqToEntity(this.maid),
                    "invalid nearer maid competes with the valid farther maid");
            }
            case INVISIBLE_BOUNDARY -> {
                this.expected = this.maid = maid(x + horizontal(2.0D), lookRangeFixtureY(), z);
                this.maid.setInvisible(true);
            }
            case EYE_NEAREST -> {
                this.rejected = maid(x + 2.3D, Y, z);
                // Native EntityLookHelper resets pitch to zero each tick before applying the 40-degree limit.
                // Keep both nearest-orderings distinct while placing the expected eye within that limit.
                this.expected = this.maid = maid(x, Y + 1.3D, z + 2.0D);
                double eyeY = this.fairy.posY + this.fairy.getEyeHeight();
                check(
                    this.rejected.getDistanceSq(x, this.fairy.posY, z) < this.maid.getDistanceSq(x, this.fairy.posY, z),
                    "feet-origin nearest maid competes with the maid nearest to the fairy eye");
                check(
                    this.maid.getDistanceSq(x, eyeY, z) < this.rejected.getDistanceSq(x, eyeY, z),
                    "eye-origin nearest maid differs from feet-origin nearest maid");
                check(
                    Math.abs(bearingPitch(this.fairy, this.maid)) < this.fairy.getVerticalFaceSpeed(),
                    "eye-ordering target is inside the native look helper pitch limit");
            }
            case INVISIBLE_ARMORED -> {
                this.expected = this.maid = maid(x + horizontal(5.6D), lookRangeFixtureY(), z);
                this.maid.setInvisible(true);
                this.maid.setCurrentItemOrArmor(1, new ItemStack(Items.iron_boots));
                this.maid.setCurrentItemOrArmor(2, new ItemStack(Items.iron_leggings));
                this.maid.setCurrentItemOrArmor(3, new ItemStack(Items.iron_chestplate));
                this.maid.setCurrentItemOrArmor(4, new ItemStack(Items.iron_helmet));
            }
            case SNEAKING_BOUNDARY -> {
                // At this large world coordinate, adding 6.4 rounds slightly beyond the strict squared range.
                // Use the nearest representable inside point; production retains its exact <= comparison.
                this.expected = this.maid = maid(Math.nextDown(x + horizontal(6.4D)), lookRangeFixtureY(), z);
                this.maid.setSneaking(true);
                check(
                    this.fairy.getDistanceSqToEntity(this.maid) <= 6.4D * 6.4D,
                    "representable sneaking boundary fixture is inside the ideal 6.4-block range");
                System.out.println(
                    "DEDICATED_FAIRY_MAID_LOOK_BOUNDARY_FIXTURE case=sneaking-boundary idealRange=6.4 originX=" + x
                        + " actualX="
                        + this.maid.posX
                        + " actualRange="
                        + (this.maid.posX - x)
                        + " actualDistanceSq="
                        + this.fairy.getDistanceSqToEntity(this.maid));
            }
            case SNEAKING_OUTSIDE -> {
                this.maid = maid(x + horizontal(6.41D), lookRangeFixtureY(), z);
                this.maid.setSneaking(true);
            }
            case RIDING_PLAYER -> {
                this.expected = this.maid = maid(x, Y + 1.0D, z + 4.0D);
                this.rejected = this.player = player(x, Y + 1.0D, z);
                this.player.mountEntity(this.fairy);
                check(this.player.ridingEntity == this.fairy, "higher-priority player is riding this fairy");
            }
            default -> throw new AssertionError(next);
        }
        this.stageStartedAt = this.world.getTotalWorldTime();
        this.lastFairyTicks = this.fairy.ticksExisted;
    }

    private void verifyCaseOutcome() {
        check(this.lookRandom.watchGateCalls > 0, "natural production goal scheduler called the controlled watch gate");
        switch (this.stage) {
            case BOUNDARY -> distanceIs(this.maid, 8.0D);
            case OUTSIDE -> distanceIs(this.maid, 8.01D);
            case PLAYER_PRIORITY -> check(
                Math.abs(
                    MathHelper.wrapAngleTo180_float(this.fairy.rotationYawHead - bearingYaw(this.fairy, this.maid)))
                    > 45.0F,
                "player priority four wins over a closer maid at priority five");
            case BLOCKED_NEAREST, DEAD_NEAREST, INVISIBLE_NEAREST -> {
                check(
                    Math.abs(
                        MathHelper
                            .wrapAngleTo180_float(this.fairy.rotationYawHead - bearingYaw(this.fairy, this.rejected)))
                        > 45.0F,
                    "filtering the closest invalid target still selects the farther valid maid");
                if (this.stage == Stage.DEAD_NEAREST) {
                    check(
                        !this.rejected.isEntityAlive() && !this.rejected.isDead,
                        "dying target remains present when excluded");
                }
            }
            case EYE_NEAREST -> check(
                Math.abs(
                    MathHelper.wrapAngleTo180_float(this.fairy.rotationYawHead - bearingYaw(this.fairy, this.rejected)))
                    > 45.0F,
                "the eye-position nearest maid wins over the feet-position nearest maid");
            case INVISIBLE_BOUNDARY -> distanceIs(this.maid, 2.0D);
            case INVISIBLE_ARMORED -> distanceIs(this.maid, 5.6D);
            case SNEAKING_BOUNDARY -> distanceIs(this.maid, 6.4D);
            case SNEAKING_OUTSIDE -> distanceIs(this.maid, 6.41D);
            case RIDING_PLAYER -> check(
                this.player.ridingEntity == this.fairy,
                "riding player is excluded before maid selection");
            default -> throw new AssertionError(this.stage);
        }
    }

    private void distanceIs(Entity target, double distance) {
        check(
            Math.abs(target.getDistanceSq(this.fairy.posX, this.fairy.posY, this.fairy.posZ) - distance * distance)
                < 1.0E-8D,
            "fixture remains at exact tested feet-position range distance " + distance);
    }

    private double lookRangeFixtureY() {
        return this.fairy.posY;
    }

    private static double horizontal(double distance) {
        return distance;
    }

    private EntityFairy fairy(double x, double y, double z) {
        EntityFairy result = new EntityFairy(this.world);
        String originalRandom = result.getRNG()
            .getClass()
            .getName();
        this.lookRandom = new LookProbabilityRandom();
        ObfuscationReflectionHelper.setPrivateValue(Entity.class, result, this.lookRandom, "rand", "field_70146_Z");
        require(result.getRNG() == this.lookRandom, "only the real fairy instance probability source is controlled");
        System.out.println(
            "DEDICATED_FAIRY_MAID_LOOK_RNG case=" + marker(this.stage)
                + " original="
                + originalRandom
                + " controlled="
                + this.lookRandom.getClass()
                    .getName()
                + " probabilityOnly=true idleProbabilitySuppressed=true");
        result.setPosition(x, y, z);
        result.rotationYaw = result.renderYawOffset = result.rotationYawHead = 0.0F;
        for (Object value : new ArrayList<>(result.tasks.taskEntries)) {
            EntityAITasks.EntityAITaskEntry entry = (EntityAITasks.EntityAITaskEntry) value;
            if (entry.action instanceof EntityAIWander || entry.action instanceof EntityAISwimming) {
                result.tasks.removeTask(entry.action);
            }
        }
        result.getNavigator()
            .clearPathEntity();
        result.targetTasks.taskEntries.clear();
        verifyPriorities(result);
        require(this.world.spawnEntityInWorld(result), "fairy joins the real WorldServer");
        this.fixtures.add(new FixturePosition(result));
        return result;
    }

    private EntityMaid maid(double x, double y, double z) {
        EntityMaid result = new EntityMaid(this.world);
        result.setPosition(x, y, z);
        result.setNoAi(true);
        require(this.world.spawnEntityInWorld(result), "maid joins the real WorldServer");
        this.fixtures.add(new FixturePosition(result));
        return result;
    }

    private EntityPlayerMP player(double x, double y, double z) throws Exception {
        MinecraftServer server = MinecraftServer.getServer();
        EntityPlayerMP result = new EntityPlayerMP(
            server,
            this.world,
            new GameProfile(UUID.randomUUID(), "FairyLook" + this.stage.ordinal()),
            new ItemInWorldManager(this.world));
        result.theItemInWorldManager.setGameType(WorldSettings.GameType.CREATIVE);
        result.capabilities.disableDamage = true;
        result.setPosition(x, y, z);
        NetworkManager network = new NetworkManager(false);
        result.playerNetServerHandler = new NetHandlerPlayServer(server, network, result) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        this.playerChannel = new EmbeddedChannel(network);
        require(this.world.spawnEntityInWorld(result), "creative look target joins the real WorldServer");
        this.fixtures.add(new FixturePosition(result));
        return result;
    }

    private void verifyPriorities(EntityFairy fairy) {
        int watchCount = 0;
        int playerPriority = -1;
        int maidPriority = -1;
        int idlePriority = -1;
        for (Object value : new ArrayList<>(fairy.tasks.taskEntries)) {
            EntityAITasks.EntityAITaskEntry entry = (EntityAITasks.EntityAITaskEntry) value;
            if (entry.action instanceof EntityAIWatchClosest) {
                if (watchCount++ == 0) playerPriority = entry.priority;
                else maidPriority = entry.priority;
            } else if (entry.action instanceof EntityAILookIdle) {
                idlePriority = entry.priority;
            }
        }
        check(
            watchCount == 2 && playerPriority == 4 && maidPriority == 5 && idlePriority == 6,
            "production fairy preserves player four, maid five and idle six priorities");
    }

    private void pinFixtures() {
        // The anchor stays outside both eight-block watch ranges but inside the active player radius.
        this.activeAnchor.setPosition(X + 16.0D, Y, Z + 0.5D);
        this.activeAnchor.motionX = this.activeAnchor.motionY = this.activeAnchor.motionZ = 0.0D;
        for (FixturePosition fixture : this.fixtures) {
            if (fixture.entity.ridingEntity == null) {
                fixture.entity.setPosition(fixture.x, fixture.y, fixture.z);
                fixture.entity.motionX = fixture.entity.motionY = fixture.entity.motionZ = 0.0D;
            }
        }
    }

    private void observe(long elapsed) {
        EntityLivingBase target = this.expected == null ? this.maid : this.expected;
        System.out.println(
            "DEDICATED_FAIRY_MAID_LOOK_OBSERVATION case=" + marker(this.stage)
                + " elapsed="
                + elapsed
                + " worldTicks="
                + this.naturalWorldTicks
                + " fairyTicks="
                + this.fairy.ticksExisted
                + " probabilityCalls="
                + this.lookRandom.watchGateCalls
                + " targetAlive="
                + target.isEntityAlive()
                + " distanceSq="
                + this.fairy.getDistanceSqToEntity(target)
                + " visible="
                + this.fairy.canEntityBeSeen(target)
                + " yaw="
                + this.fairy.rotationYawHead
                + " bearing="
                + bearingYaw(this.fairy, target)
                + " pitch="
                + this.fairy.rotationPitch
                + " expectedPitch="
                + bearingPitch(this.fairy, target)
                + " anchorDistanceSq="
                + this.fairy.getDistanceSqToEntity(this.activeAnchor));
    }

    private void clearFixtures() {
        for (FixturePosition fixture : this.fixtures) {
            if (fixture.entity.ridingEntity != null) fixture.entity.mountEntity(null);
            fixture.entity.setDead();
        }
        this.fixtures.clear();
        for (int[] wall : this.walls) this.world.setBlock(wall[0], wall[1], wall[2], Blocks.air, 0, 2);
        this.walls.clear();
        if (this.playerChannel != null) {
            this.playerChannel.finish();
            Object message;
            while ((message = this.playerChannel.readOutbound()) != null) {
                io.netty.util.ReferenceCountUtil.release(message);
            }
            this.playerChannel.close();
            this.playerChannel = null;
        }
        this.fairy = null;
        this.maid = null;
        this.rejected = null;
        this.expected = null;
        this.player = null;
    }

    private static String marker(Stage stage) {
        return switch (stage) {
            case BOUNDARY -> "boundary";
            case OUTSIDE -> "outside";
            case PLAYER_PRIORITY -> "priority";
            case BLOCKED_NEAREST -> "blocked-nearest";
            case DEAD_NEAREST -> "dead-nearest";
            case INVISIBLE_NEAREST -> "invisible-nearest";
            case EYE_NEAREST -> "eye-nearest";
            case INVISIBLE_BOUNDARY -> "invisible-boundary";
            case INVISIBLE_ARMORED -> "invisible-armored";
            case SNEAKING_BOUNDARY -> "sneaking-boundary";
            case SNEAKING_OUTSIDE -> "sneaking-outside";
            case RIDING_PLAYER -> "riding-player";
            default -> throw new AssertionError(stage);
        };
    }

    private void casePass(String name) {
        this.checks++;
        System.out.println(
            "DEDICATED_FAIRY_MAID_LOOK_RNG_CALLS case=" + name
                + " watchGateCalls="
                + this.lookRandom.watchGateCalls
                + " idleGateCalls="
                + this.lookRandom.idleGateCalls
                + " otherFloatCalls="
                + this.lookRandom.otherFloatCalls
                + " probabilityOnly=true idleProbabilitySuppressed=true");
        System.out.println(
            "DEDICATED_FAIRY_MAID_LOOK_CASE_PASS case=" + name + " naturalWorldTicks=true selectedExpected=true");
    }

    private void check(boolean condition, String message) {
        this.checks++;
        if (!condition) throw new AssertionError(message);
    }

    private static boolean looksAt(EntityFairy fairy, Entity target) {
        float yaw = bearingYaw(fairy, target);
        float pitch = bearingPitch(fairy, target);
        return Math.abs(MathHelper.wrapAngleTo180_float(fairy.rotationYawHead - yaw)) < 20.0F
            && Math.abs(fairy.rotationPitch - pitch) < 5.0F;
    }

    private static float bearingPitch(EntityFairy fairy, Entity target) {
        double dx = target.posX - fairy.posX;
        double dy = target.posY + target.getEyeHeight() - (fairy.posY + fairy.getEyeHeight());
        double dz = target.posZ - fairy.posZ;
        return (float) (-(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * 180.0D / Math.PI));
    }

    private static float bearingYaw(EntityFairy fairy, Entity target) {
        return (float) (Math.atan2(target.posZ - fairy.posZ, target.posX - fairy.posX) * 180.0D / Math.PI) - 90.0F;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    @Override
    public void close() {
        if (this.closed) return;
        clearFixtures();
        if (this.activeAnchor != null) {
            this.activeAnchor.setDead();
            this.activeAnchor = null;
        }
        if (this.activeAnchorChannel != null) {
            this.activeAnchorChannel.finish();
            Object message;
            while ((message = this.activeAnchorChannel.readOutbound()) != null) {
                io.netty.util.ReferenceCountUtil.release(message);
            }
            this.activeAnchorChannel.close();
            this.activeAnchorChannel = null;
        }
        if (this.ticket != null) ForgeChunkManager.releaseTicket(this.ticket);
        this.ticket = null;
        this.stage = Stage.COMPLETE;
        this.closed = true;
    }
}
