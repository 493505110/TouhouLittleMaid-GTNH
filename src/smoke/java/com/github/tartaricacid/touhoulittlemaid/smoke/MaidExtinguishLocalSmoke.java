package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.EntityBlaze;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.entity.passive.EntityWolf;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.MathHelper;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;

import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidExtinguish;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityExtinguishingAgent;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.task.TaskAttack;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Actual goal calls and WorldServer entity updates; no replacement goal, agent or navigation. */
@Mod(
    modid = "tlm_extinguish_local_smoke",
    name = "Maid independent extinguishing smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidExtinguishLocalSmoke {

    private static final double X = 32.5D;
    private static final double Y = 80.0D;
    private static final double Z = 32.5D;
    private static final double EPSILON = 0.000001D;
    private static final UUID OWNER = UUID.fromString("45454545-4545-4545-8545-454545454545");
    private static final UUID OTHER_OWNER = UUID.fromString("56565656-5656-4656-8656-565656565656");
    private final List<String> observations = new ArrayList<String>();
    private final List<String> failures = new ArrayList<String>();
    private final List<Entity> fixtures = new ArrayList<Entity>();
    private final List<EntityExtinguishingAgent> attempts = new ArrayList<EntityExtinguishingAgent>();
    private final List<Integer> attemptHands = new ArrayList<Integer>();
    private WorldServer world;
    private EntityMaid maid;
    private String activeCase;
    private Runnable joinMutation;
    private boolean rejectAgents;
    private boolean done;
    private int rejectedAttempts;
    private int joinMutations;
    private int serverTicks;
    private int cases;
    private int nativeEntityUpdates;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public void joining(EntityJoinWorldEvent event) {
        if (this.activeCase == null || event.world != this.world || !(event.entity instanceof EntityExtinguishingAgent))
            return;
        EntityExtinguishingAgent agent = (EntityExtinguishingAgent) event.entity;
        this.attempts.add(agent);
        this.attemptHands.add(
            Integer.valueOf(
                this.maid.getMaidInventory()
                    .findHand(stack -> stack.getItem() == ModItems.EXTINGUISHER)));
        if (this.joinMutation != null) {
            Runnable mutation = this.joinMutation;
            this.joinMutation = null;
            ++this.joinMutations;
            mutation.run();
        }
        if (this.rejectAgents) {
            event.setCanceled(true);
            ++this.rejectedAttempts;
        }
        record(
            "JOIN case=" + this.activeCase
                + " attempt="
                + this.attempts.size()
                + " hand="
                + this.attemptHands.get(this.attemptHands.size() - 1)
                + " canceled="
                + event.isCanceled()
                + " pos="
                + position(agent));
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END || ++this.serverTicks < 40) return;
        try {
            setupWorld();
            // All scenarios run synchronously here. Only actual agent entities are advanced through World.
            // No unconnected fake player survives this callback, and no production goal is replaced.
            runCase("local_corner_pair_and_fifth_tick", this::localCornerPair);
            runCase("remote_owner_and_local_area", this::remoteOwnerAndLocal);
            runCase("new_local_fire_during_owner_pursuit", this::newFireDuringPursuit);
            runCase("independent_owner_self_and_nearby", this::independentBranches);
            runCase("owner_home_entry_and_pet_exemption", this::ownerHomeEntry);
            runCase("owner_home_exit_does_not_starve_local", this::ownerHomeExit);
            runCase("offhand_tool_does_not_start_extinguishing", this::offhandSource);
            runCase("last_main_hand_charge", this::lastMainCharge);
            runCase("broken_main_stops_remaining_branches", this::mainBreakOffhandFallback);
            runCase("canceled_independent_branches_and_retry", this::cancelAndRetry);
            runCase("canceled_attack_extra_still_consumes", this::attackExtraCancellation);
            runCase("join_replacement_keeps_mainhand_snapshot", this::mainhandJoinSnapshot);
            runCase("broken_snapshot_preserves_join_replacement", this::mainhandJoinBreak);
            runCase("attack_join_replacement_tool_is_consumed", this::attackExtraReplacedTool);
            runCase("attack_join_empty_hand_keeps_original_tool", this::attackExtraEmptiedHand);
            runCase("attack_join_other_tool_is_consumed", this::attackExtraNonExtinguisher);
            runCase("attack_join_last_charge_breaks_replacement", this::attackExtraBreaksReplacement);
            runCase("type_range_fire_and_missing_tool_filters", this::filters);
            runCase("owner_strict_two_block_boundary", this::ownerStrictBoundary);
            runCase("near_owner_original_branch", this::nearOwner);
            require(this.cases == 20, "complete extinguishing and attack extra case matrix");
            record(
                "SUMMARY cases=" + this.cases
                    + " failures="
                    + this.failures.size()
                    + " nativeWorldEntityUpdates="
                    + this.nativeEntityUpdates);
            require(this.failures.isEmpty(), "independent extinguishing failures: " + this.failures);
            require(this.nativeEntityUpdates >= 5, "native World entity updates actually exercised");
            System.out.println("MAID_EXTINGUISH_LOCAL_PASS cases=20 directGoal=true nativeWorldEntityUpdates=true");
            finish(null);
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private void setupWorld() {
        this.world = MinecraftServer.getServer()
            .worldServerForDimension(0);
        require(!this.world.isRemote, "actual WorldServer");
        this.world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        this.world.getGameRules()
            .setOrCreateGameRule("doDaylightCycle", "false");
        this.world.getGameRules()
            .setOrCreateGameRule("doFireTick", "false");
        this.world.setWorldTime(1000L);
        EntityMaid rangeProbe = new EntityMaid(this.world);
        int margin = Math.max(
            48,
            MathHelper.ceiling_float_int(
                rangeProbe.getNavigator()
                    .getPathSearchRange() + 16.0F));
        int cx = MathHelper.floor_double(X), cz = MathHelper.floor_double(Z);
        for (int x = (cx - margin) >> 4; x <= (cx + margin) >> 4; x++) {
            for (int z = (cz - margin) >> 4; z <= (cz + margin) >> 4; z++) {
                this.world.theChunkProviderServer.loadChunk(x, z);
            }
        }
        require(
            this.world.checkChunksExist(cx - margin, 0, cz - margin, cx + margin, 0, cz + margin),
            "native navigation and entity-update neighbourhood loaded");
        for (int x = 20; x <= 48; x++) for (int z = 20; z <= 44; z++) {
            this.world.setBlock(x, 79, z, Blocks.stone);
            for (int y = 80; y <= 85; y++) this.world.setBlockToAir(x, y, z);
        }
        record(
            "START caseLabel=" + System.getProperty("tlm.extinguish.local.case", "fixed")
                + " seed="
                + Long.getLong("tlm.extinguish.local.seed", 0L)
                + " java="
                + System.getProperty("java.version")
                + " directGoal=true nativeWorldEntityUpdates=true margin="
                + margin);
    }

    private void runCase(String name, Scenario scenario) {
        this.activeCase = name;
        ++this.cases;
        try {
            this.maid = new EntityMaid(this.world);
            this.maid.setPosition(X, Y, Z);
            this.maid.onGround = true;
            this.maid.setPickupEnabled(false);
            this.maid.getRNG()
                .setSeed(
                    Long.getLong("tlm.extinguish.local.seed", 0L)
                        .longValue());
            spawn(this.maid);
            equip(MaidInventory.MAIN_HAND, 0);
            scenario.run();
            record("CASE_PASS " + name);
        } catch (Throwable failure) {
            this.failures.add(name + ": " + failure);
            failure.printStackTrace();
            record("CASE_FAIL " + name + " " + failure);
        } finally {
            cleanupCase();
        }
    }

    private void localCornerPair() {
        EntityWolf first = wolf(1.6D, 1.6D, true, false);
        EntityWolf second = wolf(-1.6D, -1.6D, true, true);
        EntityWolf outside = wolf(5.0D, 0.0D, true, false);
        require(!first.isTamed() && second.isTamed(), "wild and unrelated owned wolves both represented");
        require(
            !OWNER.toString()
                .equals(second.func_152113_b()),
            "second wolf belongs to a different owner");
        require(
            this.maid.getDistanceSqToEntity(first) > 4 && this.maid.getDistanceSqToEntity(second) > 4,
            "corner wolves exceed two-block sphere");
        require(
            inLocalQuery(first) && inLocalQuery(second) && !inLocalQuery(outside),
            "real expanded AABB contains only local pair");
        require(this.world.setBlock(33, 80, 33, Blocks.fire, 0, 3), "real fire block placed on support");
        EntityAIMaidExtinguish goal = startGoal();
        checkAgents(1, 1, 0, null);
        require(
            this.maid.getNavigator()
                .noPath(),
            "local area action does not pursue a pet");
        checkDamage(MaidInventory.MAIN_HAND, 1);
        checkSwing(MaidInventory.MAIN_HAND);
        require(first.isBurning() && second.isBurning(), "launch has no immediate extinguishing side effect");
        for (int step = 1; step <= 4; step++) {
            advanceAgentsOnce();
            require(first.isBurning() && second.isBurning(), "pair still burning before fifth native update " + step);
            require(this.world.getBlock(33, 80, 33) == Blocks.fire, "block fire still present before fifth update");
        }
        advanceAgentsOnce();
        require(
            !first.isBurning() && !second.isBurning(),
            "one native fifth-tick area effect extinguishes both corners");
        require(outside.isBurning(), "outside wolf remains burning");
        require(this.world.isAirBlock(33, 80, 33), "native fifth-tick block effect removes real fire");
        require(!goal.continueExecuting(), "local-only goal ends after area fire is gone");
        goal.resetTask();
        record("LOCAL_FIFTH_TICK_PASS pair=2 outsideStillBurning=true blockFireRemoved=true");
    }

    private void remoteOwnerAndLocal() {
        FakePlayer owner = owner(6.0D);
        owner.setFire(60);
        EntityWolf pet = wolf(1.6D, 1.6D, true, false);
        EntityAIMaidExtinguish goal = startGoal();
        checkAgents(1, 1, 0, owner);
        require(
            !this.maid.getNavigator()
                .noPath(),
            "remote owner pursuit requests a real native path");
        record(
            "OWNER_PATH " + path(
                this.maid.getNavigator()
                    .getPath()));
        checkDamage(MaidInventory.MAIN_HAND, 1);
        require(
            !liveAgents().get(0).boundingBox.expand(2, 1, 2)
                .intersectsWith(owner.boundingBox),
            "remote owner lies outside local agent effect box");
        advanceAgents(5);
        require(!pet.isBurning() && owner.isBurning(), "local pet extinguished while remote owner still needs pursuit");
        require(goal.continueExecuting(), "owner pursuit remains active after pet protection");
        goal.resetTask();
    }

    private void newFireDuringPursuit() {
        FakePlayer owner = owner(6.0D);
        owner.setFire(60);
        EntityWolf pet = wolf(1.6D, 1.6D, false, false);
        EntityAIMaidExtinguish goal = startGoal();
        checkAgents(0, 0, 0, owner);
        require(
            !this.maid.getNavigator()
                .noPath(),
            "initial pursuit is real even without local fire");
        pet.setFire(60);
        int firstLocalUpdate = 0;
        for (int update = 1; update <= 12; update++) {
            require(goal.continueExecuting(), "remote owner goal stays active for new local fire");
            goal.updateTask();
            if (firstLocalUpdate == 0 && !liveAgents().isEmpty()) firstLocalUpdate = update;
        }
        record("NEW_FIRE goalUpdatesBeforeLocal=" + firstLocalUpdate);
        require(firstLocalUpdate >= 1 && firstLocalUpdate <= 12, "new local fire serviced within twelve goal updates");
        checkAgents(1, 1, 0, owner);
        checkDamage(MaidInventory.MAIN_HAND, 1);
        advanceAgents(5);
        require(!pet.isBurning() && owner.isBurning(), "new local fire is protected during owner pursuit");
        goal.resetTask();
    }

    private void independentBranches() {
        FakePlayer owner = owner(1.0D);
        owner.setFire(60);
        this.maid.setFire(60);
        EntityWolf pet = wolf(1.6D, 1.6D, true, false);
        require(inLocalQuery(this.maid), "actual tameable query also contains the burning source maid");
        EntityAIMaidExtinguish goal = startGoal();
        checkAgents(3, 2, 1, owner);
        checkDamage(MaidInventory.MAIN_HAND, 3);
        require(this.attempts.size() == 3, "owner/self/nearby are three independent accepted attempts");
        advanceAgents(4);
        require(
            owner.isBurning() && this.maid.isBurning() && pet.isBurning(),
            "all three targets burn before native effect tick");
        advanceAgentsOnce();
        require(
            !owner.isBurning() && !this.maid.isBurning() && !pet.isBurning(),
            "independent native effects extinguish actual owner maid and pet");
        goal.resetTask();
    }

    private void ownerHomeEntry() {
        FakePlayer owner = owner(6.0D);
        owner.setFire(60);
        home(1);
        require(!this.maid.isWithinHome(owner), "burning owner really outside the configured home");
        EntityAIMaidExtinguish denied = new EntityAIMaidExtinguish(this.maid);
        require(!denied.shouldExecute(), "out-of-home owner alone cannot start extinguishing");
        require(this.attempts.isEmpty(), "denied owner has no spawn attempt");
        EntityWolf pet = wolf(1.6D, 1.6D, true, false);
        require(
            !this.maid.isWithinHome(pet) && inLocalQuery(pet),
            "nearby pet is outside home but inside local effect query");
        EntityAIMaidExtinguish local = startGoal();
        checkAgents(1, 1, 0, owner);
        require(
            this.maid.getNavigator()
                .noPath(),
            "out-of-home owner creates no pursuit path");
        checkDamage(MaidInventory.MAIN_HAND, 1);
        advanceAgents(5);
        require(
            !pet.isBurning() && owner.isBurning(),
            "home restriction applies to owner without suppressing local pet protection");
        local.resetTask();
    }

    private void ownerHomeExit() {
        FakePlayer owner = owner(6.0D);
        owner.setFire(60);
        home(8);
        require(this.maid.isWithinHome(owner), "owner initially inside home");
        EntityWolf pet = wolf(1.6D, 1.6D, false, false);
        EntityAIMaidExtinguish goal = startGoal();
        checkAgents(0, 0, 0, owner);
        require(
            !this.maid.getNavigator()
                .noPath(),
            "in-home owner pursuit first obtains a path");
        move(owner, X + 10.0D, Y, Z);
        require(!this.maid.isWithinHome(owner), "owner exits home while remaining within twelve blocks");
        pet.setFire(60);
        for (int update = 1; update <= 12; update++) {
            require(goal.continueExecuting(), "new local fire survives owner home-exit transition");
            goal.updateTask();
            require(
                this.maid.getNavigator()
                    .noPath(),
                "owner path is cleared after home exit");
        }
        checkAgents(1, 1, 0, owner);
        checkDamage(MaidInventory.MAIN_HAND, 1);
        advanceAgents(5);
        require(!pet.isBurning() && owner.isBurning(), "only local target protected after owner leaves home");
        require(!goal.continueExecuting(), "outside owner cannot keep goal active when local fire is gone");
        goal.resetTask();
    }

    private void offhandSource() {
        ItemStack main = new ItemStack(Items.stick, 3);
        this.maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, main);
        ItemStack off = equip(MaidInventory.OFF_HAND, 7);
        wolf(1.6D, 1.6D, true, false);
        EntityAIMaidExtinguish goal = new EntityAIMaidExtinguish(this.maid);
        require(!goal.shouldExecute(), "upstream extinguishing task does not start from an offhand-only extinguisher");
        require(this.attempts.isEmpty(), "offhand-only extinguisher never reaches the join event");
        require(
            this.maid.getItemInHand(MaidInventory.MAIN_HAND) == main && main.stackSize == 3,
            "unrelated main-hand item preserved");
        require(
            this.maid.getItemInHand(MaidInventory.OFF_HAND) == off && off.getItemDamage() == 7,
            "offhand extinguisher remains untouched by the ordinary extinguishing task");
        require(!this.maid.isSwingInProgress, "offhand-only extinguisher causes no swing");
    }

    private void lastMainCharge() {
        this.maid.setFire(60);
        ItemStack tool = equip(MaidInventory.MAIN_HAND, 0);
        tool.setItemDamage(tool.getMaxDamage());
        require(inLocalQuery(this.maid), "burning maid satisfies both self and nearby branches");
        EntityAIMaidExtinguish goal = startGoal();
        checkAgents(1, 1, 0, null);
        require(
            tool.stackSize == 0 && this.maid.getItemInHand(MaidInventory.MAIN_HAND) == null,
            "last main-hand charge breaks and clears native stack");
        require(
            this.attempts.size() == 1 && this.maid.getItemInHand(MaidInventory.OFF_HAND) == null,
            "later branch cannot spawn an agent with an exhausted tool");
        require(!goal.continueExecuting(), "goal stops when every extinguisher is gone");
        advanceAgents(5);
        require(!this.maid.isBurning(), "accepted last charge still produces its real delayed area effect");
        goal.resetTask();
    }

    private void mainBreakOffhandFallback() {
        this.maid.setFire(60);
        wolf(1.6D, 1.6D, true, false);
        ItemStack main = equip(MaidInventory.MAIN_HAND, 0);
        main.setItemDamage(main.getMaxDamage());
        ItemStack off = equip(MaidInventory.OFF_HAND, 0);
        EntityAIMaidExtinguish goal = startGoal();
        checkAgents(1, 1, 0, null);
        require(
            main.stackSize == 0 && this.maid.getItemInHand(MaidInventory.MAIN_HAND) == null,
            "first independent branch consumes last main-hand charge");
        require(
            this.maid.getItemInHand(MaidInventory.OFF_HAND) == off && off.getItemDamage() == 0,
            "later branches do not fall back to the offhand extinguisher");
        require(
            this.attemptHands.size() == 1 && this.attemptHands.get(0)
                .intValue() == MaidInventory.MAIN_HAND,
            "the only attempted join uses the upstream main hand");
        require(this.maid.isSwingInProgress, "successful independent launches start real hand swing state");
        require(!goal.continueExecuting(), "broken main-hand tool ends the extinguishing goal despite an offhand tool");
        goal.resetTask();
    }

    private void cancelAndRetry() {
        FakePlayer owner = owner(1.0D);
        owner.setFire(60);
        this.maid.setFire(60);
        wolf(1.6D, 1.6D, true, false);
        require(!this.maid.isSwingInProgress, "fresh maid has no swing before cancellation");
        this.rejectAgents = true;
        EntityAIMaidExtinguish goal = startGoal();
        checkAgents(0, 0, 0, owner);
        require(
            this.attempts.size() == 3 && this.rejectedAttempts == 3,
            "all three independent Forge joins were canceled");
        checkDamage(MaidInventory.MAIN_HAND, 3);
        checkSwing(MaidInventory.MAIN_HAND);
        this.rejectAgents = false;
        for (int update = 1; update <= 11; update++) {
            require(goal.continueExecuting(), "unresolved fire keeps canceled goal eligible");
            goal.updateTask();
            require(
                this.attempts.size() == 3 && liveAgents().isEmpty(),
                "active goal does not retry every tick " + update);
            checkDamage(MaidInventory.MAIN_HAND, 3);
            checkSwing(MaidInventory.MAIN_HAND);
        }
        goal.updateTask();
        checkAgents(3, 2, 1, owner);
        require(
            this.attempts.size() == 6 && this.rejectedAttempts == 3,
            "next action period retries each independent branch");
        checkDamage(MaidInventory.MAIN_HAND, 6);
        checkSwing(MaidInventory.MAIN_HAND);
        goal.resetTask();
    }

    private void attackExtraCancellation() {
        EntityBlaze target = new EntityBlaze(this.world);
        target.setPosition(X + 1.0D, Y, Z);
        spawn(target);
        ItemStack mainhand = new ItemStack(Items.stick, 3);
        this.maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, mainhand);
        ItemStack offhand = equip(MaidInventory.OFF_HAND, 0);
        this.rejectAgents = true;
        boolean launched = new TaskAttack().doExtraAttack(this.maid, target);
        this.rejectAgents = false;
        require(launched, "valid extra attack reports its launch despite Forge cancellation");
        require(this.attempts.size() == 1 && this.rejectedAttempts == 1, "extra attack reaches canceled join event");
        require(
            this.attemptHands.size() == 1 && this.attemptHands.get(0)
                .intValue() == MaidInventory.OFF_HAND,
            "extra attack uses its offhand extinguisher");
        require(offhand.getItemDamage() == 1, "canceled extra attack still consumes one offhand charge");
        require(
            this.maid.getItemInHand(MaidInventory.MAIN_HAND) == mainhand && mainhand.stackSize == 3,
            "extra attack leaves the unrelated main-hand item unchanged");
        require(!this.maid.isSwingInProgress, "extra attack does not add an upstream-absent swing");
        require(liveAgents().isEmpty(), "Forge cancellation still prevents the attack agent from entering the world");
    }

    private void mainhandJoinSnapshot() {
        FakePlayer owner = owner(1.0D);
        owner.setFire(60);
        this.maid.setFire(60);
        wolf(1.6D, 1.6D, true, false);
        ItemStack original = this.maid.getItemInHand(MaidInventory.MAIN_HAND);
        ItemStack replacement = new ItemStack(Items.stick, 3);
        this.joinMutation = () -> this.maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, replacement);
        this.rejectAgents = true;
        EntityAIMaidExtinguish goal = startGoal();
        require(this.joinMutations == 1, "first native join callback replaces the main hand exactly once");
        require(
            this.attempts.size() == 3 && this.rejectedAttempts == 3 && liveAgents().isEmpty(),
            "owner self and nearby branches all use the captured tool despite join replacement and cancellation");
        require(original.stackSize == 1 && original.getItemDamage() == 3, "all branches damage the original snapshot");
        require(
            this.maid.getItemInHand(MaidInventory.MAIN_HAND) == replacement && replacement.stackSize == 3
                && replacement.getItemDamage() == 0,
            "join replacement remains in hand without taking snapshot durability");
        checkSwing(MaidInventory.MAIN_HAND);
        require(!goal.continueExecuting(), "the next goal eligibility check sees the replaced current hand");
        goal.resetTask();
    }

    private void mainhandJoinBreak() {
        FakePlayer owner = owner(1.0D);
        owner.setFire(60);
        this.maid.setFire(60);
        wolf(1.6D, 1.6D, true, false);
        ItemStack original = this.maid.getItemInHand(MaidInventory.MAIN_HAND);
        original.setItemDamage(original.getMaxDamage());
        ItemStack replacement = new ItemStack(ModItems.EXTINGUISHER);
        replacement.setItemDamage(7);
        this.joinMutation = () -> this.maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, replacement);
        EntityAIMaidExtinguish goal = startGoal();
        require(this.joinMutations == 1 && this.attempts.size() == 1, "exhausted snapshot stops later native joins");
        checkAgents(1, 0, 1, owner);
        require(original.stackSize == 0, "the detached original snapshot consumes its last charge");
        require(
            this.maid.getItemInHand(MaidInventory.MAIN_HAND) == replacement && replacement.stackSize == 1
                && replacement.getItemDamage() == 7,
            "exhausting the detached snapshot neither removes nor consumes the join replacement");
        require(goal.continueExecuting(), "replacement extinguisher is available for the next action period");
        goal.resetTask();
    }

    private void attackExtraReplacedTool() {
        ItemStack replacement = new ItemStack(ModItems.EXTINGUISHER);
        replacement.setItemDamage(7);
        attackExtraJoinMutation(replacement, true);
        require(
            this.maid.getItemInHand(MaidInventory.OFF_HAND) == replacement && replacement.stackSize == 1
                && replacement.getItemDamage() == 8,
            "canceled attack launch damages the current replacement extinguisher");
    }

    private void attackExtraEmptiedHand() {
        attackExtraJoinMutation(null, false);
        require(this.maid.getItemInHand(MaidInventory.OFF_HAND) == null, "attack join callback may empty the offhand");
    }

    private void attackExtraNonExtinguisher() {
        ItemStack replacement = new ItemStack(Items.iron_sword);
        replacement.setItemDamage(11);
        attackExtraJoinMutation(replacement, false);
        require(
            this.maid.getItemInHand(MaidInventory.OFF_HAND) == replacement && replacement.stackSize == 1
                && replacement.getItemDamage() == 12,
            "attack completion damages a replacement tool even when it is not an extinguisher");
    }

    private void attackExtraBreaksReplacement() {
        ItemStack replacement = new ItemStack(Items.iron_sword);
        replacement.setItemDamage(replacement.getMaxDamage());
        attackExtraJoinMutation(replacement, false);
        require(
            replacement.stackSize == 0 && this.maid.getItemInHand(MaidInventory.OFF_HAND) == null,
            "attack completion breaks and clears its current replacement tool");
    }

    private void attackExtraJoinMutation(ItemStack replacement, boolean canceled) {
        EntityBlaze target = new EntityBlaze(this.world);
        target.setPosition(X + 1.0D, Y, Z);
        spawn(target);
        ItemStack mainhand = new ItemStack(Items.stick, 3);
        this.maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, mainhand);
        ItemStack original = equip(MaidInventory.OFF_HAND, 5);
        this.joinMutation = () -> this.maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.OFF_HAND, replacement);
        this.rejectAgents = canceled;
        boolean launched = new TaskAttack().doExtraAttack(this.maid, target);
        this.rejectAgents = false;
        require(launched && this.joinMutations == 1, "attack succeeds after its real join callback replaces the hand");
        require(
            this.attempts.size() == 1 && this.rejectedAttempts == (canceled ? 1 : 0)
                && liveAgents().size() == (canceled ? 0 : 1),
            "attack mutation uses one actual native join with the requested cancellation outcome");
        require(original.stackSize == 1 && original.getItemDamage() == 5, "detached original offhand is not damaged");
        require(
            this.maid.getItemInHand(MaidInventory.MAIN_HAND) == mainhand && mainhand.stackSize == 3,
            "attack replacement leaves the main-hand stack unchanged");
        require(!this.maid.isSwingInProgress, "attack replacement adds no upstream-absent swing");
    }

    private void filters() {
        EntityCow cow = new EntityCow(this.world);
        cow.setPosition(X + 1, Y, Z);
        cow.setFire(60);
        spawn(cow);
        EntityWolf outside = wolf(4.0D, 0, true, false);
        EntityWolf unlit = wolf(1.6D, 1.6D, false, false);
        require(!inLocalQuery(outside) && inLocalQuery(unlit), "negative type/fire/range fixture geometry");
        EntityAIMaidExtinguish goal = new EntityAIMaidExtinguish(this.maid);
        require(!goal.shouldExecute(), "near burning non-tameable and distant burning wolf do not trigger");
        require(this.attempts.isEmpty(), "negative targets never attempt a spawn");
        checkDamage(MaidInventory.MAIN_HAND, 0);
        require(
            !this.maid.isSwingInProgress && cow.isBurning() && outside.isBurning(),
            "negative targets and hand remain unchanged");
        this.maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, null);
        unlit.setFire(60);
        require(
            !new EntityAIMaidExtinguish(this.maid).shouldExecute(),
            "local fire without any extinguisher cannot start");
        require(this.attempts.isEmpty(), "missing-tool refusal has no effect entity");
    }

    private void ownerStrictBoundary() {
        FakePlayer owner = owner(2.0D);
        owner.setFire(60);
        require(this.maid.getDistanceSqToEntity(owner) == 4.0D, "owner fixture starts exactly two blocks away");
        EntityAIMaidExtinguish goal = startGoal();
        checkAgents(0, 0, 0, owner);
        require(this.attempts.isEmpty(), "exactly two blocks does not attempt an extinguishing launch");
        checkDamage(MaidInventory.MAIN_HAND, 0);
        require(
            owner.isBurning() && !this.maid.isSwingInProgress,
            "two-block boundary leaves fire and tool swing unchanged");

        move(owner, X + 1.9D, Y, Z);
        require(this.maid.getDistanceSqToEntity(owner) < 4.0D, "control owner is strictly inside two blocks");
        for (int update = 1; update <= 12; update++) {
            require(goal.continueExecuting(), "burning owner remains eligible while moving inside the action radius");
            goal.updateTask();
        }
        require(this.attempts.size() == 1, "inside-radius control launches once at the next action period");
        checkAgents(1, 0, 1, owner);
        checkDamage(MaidInventory.MAIN_HAND, 1);
        checkSwing(MaidInventory.MAIN_HAND);
        goal.resetTask();
    }

    private void nearOwner() {
        FakePlayer owner = owner(1.0D);
        owner.setFire(60);
        EntityAIMaidExtinguish goal = startGoal();
        checkAgents(1, 0, 1, owner);
        checkDamage(MaidInventory.MAIN_HAND, 1);
        require(
            this.maid.getNavigator()
                .noPath(),
            "close owner launch does not keep a stale route");
        advanceAgents(4);
        require(owner.isBurning(), "real spawned owner retains fire before fifth native update");
        advanceAgentsOnce();
        require(!owner.isBurning(), "real spawned owner extinguished by native fifth-tick effect");
        goal.resetTask();
    }

    private EntityAIMaidExtinguish startGoal() {
        EntityAIMaidExtinguish goal = new EntityAIMaidExtinguish(this.maid);
        boolean started = goal.shouldExecute();
        record("GOAL case=" + this.activeCase + " started=" + started);
        require(started, "production extinguishing goal starts for " + this.activeCase);
        goal.startExecuting();
        require(goal.continueExecuting(), "production goal remains eligible before first update");
        goal.updateTask();
        recordState();
        return goal;
    }

    private ItemStack equip(int hand, int damage) {
        ItemStack stack = new ItemStack(ModItems.EXTINGUISHER);
        stack.setItemDamage(damage);
        require(stack.isItemStackDamageable() && stack.getMaxDamage() > 3, "real registered damageable extinguisher");
        this.maid.getMaidInventory()
            .setInventorySlotContents(hand, stack);
        return stack;
    }

    private EntityWolf wolf(double dx, double dz, boolean burning, boolean unrelatedOwner) {
        EntityWolf wolf = new EntityWolf(this.world);
        wolf.setPosition(X + dx, Y, Z + dz);
        wolf.onGround = true;
        if (unrelatedOwner) {
            wolf.func_152115_b(OTHER_OWNER.toString());
            wolf.setTamed(true);
        }
        if (burning) wolf.setFire(60);
        spawn(wolf);
        return wolf;
    }

    private FakePlayer owner(double dx) {
        FakePlayer player = new FakePlayer(this.world, new GameProfile(OWNER, "LocalExtinguishOwner"));
        player.playerNetServerHandler = new NetHandlerPlayServer(
            MinecraftServer.getServer(),
            new NetworkManager(false),
            player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        player.setPosition(X + dx, Y, Z);
        player.onGround = true;
        spawn(player);
        this.maid.setMaidOwner(player);
        require(this.maid.getOwner() == player, "owner resolved from actual world player registration");
        require(
            this.world.getEntitiesWithinAABB(EntityPlayer.class, player.boundingBox.expand(0.1D, 0.1D, 0.1D))
                .contains(player),
            "owner really belongs to a chunk and can receive native agent effects");
        return player;
    }

    private void home(int radius) {
        this.maid.setHomeMode(true);
        this.maid
            .setHomeArea(MathHelper.floor_double(X), MathHelper.floor_double(Y), MathHelper.floor_double(Z), radius);
        require(this.maid.hasHome() && this.maid.isHomeMode(), "actual home restriction enabled");
    }

    private void move(Entity entity, double x, double y, double z) {
        // The false flag updates native chunk membership without ticking the unconnected fake player.
        entity.setPosition(x, y, z);
        this.world.updateEntityWithOptionalForce(entity, false);
        require(
            !entity.isDead && entity.addedToChunk && this.world.loadedEntityList.contains(entity),
            "moving fixture keeps actual chunk membership");
    }

    private void spawn(Entity entity) {
        entity.forceSpawn = true;
        require(
            this.world.spawnEntityInWorld(entity),
            "actual world accepts fixture " + entity.getClass()
                .getSimpleName());
        this.fixtures.add(entity);
        require(
            entity.addedToChunk && this.world.loadedEntityList.contains(entity),
            "fixture has actual chunk and loaded-list membership");
    }

    private boolean inLocalQuery(EntityLivingBase entity) {
        return this.world.getEntitiesWithinAABB(EntityTameable.class, this.maid.boundingBox.expand(2, 1, 2))
            .contains(entity);
    }

    private List<EntityExtinguishingAgent> liveAgents() {
        List<EntityExtinguishingAgent> result = new ArrayList<EntityExtinguishingAgent>();
        for (EntityExtinguishingAgent agent : this.attempts) {
            if (!agent.isDead && this.world.loadedEntityList.contains(agent) && agent.addedToChunk) result.add(agent);
        }
        return result;
    }

    private void checkAgents(int total, int local, int ownerCount, Entity owner) {
        List<EntityExtinguishingAgent> agents = liveAgents();
        int observedLocal = 0, observedOwner = 0;
        StringBuilder positions = new StringBuilder();
        for (EntityExtinguishingAgent agent : agents) {
            if (at(agent, this.maid)) ++observedLocal;
            if (owner != null && at(agent, owner)) ++observedOwner;
            if (positions.length() > 0) positions.append(';');
            positions.append(position(agent));
        }
        record(
            "AGENTS case=" + this.activeCase
                + " actual="
                + agents.size()
                + " expected="
                + total
                + " local="
                + observedLocal
                + "/"
                + local
                + " owner="
                + observedOwner
                + "/"
                + ownerCount
                + " positions="
                + positions);
        require(agents.size() == total, "exact accepted agent count for " + this.activeCase);
        require(
            observedLocal == local && observedOwner == ownerCount,
            "agents use independent owner/self area centers");
        require(local + ownerCount == total, "every accepted agent has an expected actual center");
    }

    private void checkDamage(int hand, int expected) {
        ItemStack stack = this.maid.getItemInHand(hand);
        require(
            stack != null && stack.getItem() == ModItems.EXTINGUISHER
                && stack.stackSize == 1
                && stack.getItemDamage() == expected,
            "exact source-hand durability hand=" + hand + " expected=" + expected + " actual=" + item(stack));
    }

    private void checkSwing(int expectedHand) {
        require(
            this.maid.isSwingInProgress && this.maid.getSwingingHand() == expectedHand,
            "real swing state uses actual tool hand=" + expectedHand);
    }

    private void advanceAgents(int steps) {
        for (int step = 0; step < steps; step++) advanceAgentsOnce();
    }

    private void advanceAgentsOnce() {
        List<EntityExtinguishingAgent> agents = liveAgents();
        require(!agents.isEmpty(), "native update cannot silently skip missing agents");
        for (EntityExtinguishingAgent agent : agents) {
            int before = agent.ticksExisted;
            this.world.updateEntityWithOptionalForce(agent, true);
            require(agent.ticksExisted == before + 1, "World native entry increments actual entity age exactly once");
            require(
                !agent.isDead && this.world.loadedEntityList.contains(agent),
                "agent remains a real loaded entity during native effect update");
            ++this.nativeEntityUpdates;
        }
    }

    private void recordState() {
        record(
            "STATE case=" + this.activeCase
                + " attempts="
                + this.attempts.size()
                + " accepted="
                + liveAgents().size()
                + " main="
                + item(this.maid.getItemInHand(MaidInventory.MAIN_HAND))
                + " off="
                + item(this.maid.getItemInHand(MaidInventory.OFF_HAND))
                + " swing="
                + this.maid.isSwingInProgress
                + "/"
                + this.maid.getSwingingHand()
                + " path="
                + path(
                    this.maid.getNavigator()
                        .getPath()));
    }

    private static String item(ItemStack stack) {
        return stack == null ? "empty"
            : stack.getUnlocalizedName() + "x" + stack.stackSize + "@" + stack.getItemDamage();
    }

    private static String path(PathEntity path) {
        PathPoint end = path == null ? null : path.getFinalPathPoint();
        return end == null ? "none" : end.xCoord + "," + end.yCoord + "," + end.zCoord;
    }

    private static String position(Entity entity) {
        return entity.posX + "," + entity.posY + "," + entity.posZ;
    }

    private static boolean at(Entity first, Entity second) {
        return Math.abs(first.posX - second.posX) < EPSILON && Math.abs(first.posY - second.posY) < EPSILON
            && Math.abs(first.posZ - second.posZ) < EPSILON;
    }

    private void cleanupCase() {
        this.rejectAgents = false;
        this.joinMutation = null;
        if (this.world != null) {
            for (EntityExtinguishingAgent agent : this.attempts) {
                if (this.world.loadedEntityList.contains(agent)) this.world.removePlayerEntityDangerously(agent);
            }
            for (int index = this.fixtures.size() - 1; index >= 0; index--) {
                this.world.removePlayerEntityDangerously(this.fixtures.get(index));
            }
            this.world.setBlockToAir(33, 80, 33);
        }
        this.fixtures.clear();
        this.attempts.clear();
        this.attemptHands.clear();
        this.rejectedAttempts = 0;
        this.joinMutations = 0;
        this.maid = null;
        this.activeCase = null;
    }

    private void record(String line) {
        this.observations.add(line);
        System.out.println("MAID_EXTINGUISH_LOCAL " + line);
    }

    private void finish(Throwable failure) {
        if (this.done) return;
        this.done = true;
        if (failure != null) {
            failure.printStackTrace();
            record("FAIL " + failure);
        }
        try {
            cleanupCase();
            MinecraftForge.EVENT_BUS.unregister(this);
            if (failure == null) record("PASS cases=20 directGoal=true nativeWorldEntityUpdates=true");
            Files.write(Paths.get("observations.txt"), this.observations, StandardCharsets.UTF_8);
            Files.write(Paths.get("result.txt"), (failure == null ? "PASS" : "FAIL").getBytes(StandardCharsets.UTF_8));
        } catch (Throwable cleanupFailure) {
            cleanupFailure.printStackTrace();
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
