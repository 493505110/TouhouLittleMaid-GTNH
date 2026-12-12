package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.util.UUID;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.potion.Potion;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayer;

import com.github.tartaricacid.touhoulittlemaid.api.task.IFeedTask;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFeedOwner;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.task.MaidTaskManager;
import com.github.tartaricacid.touhoulittlemaid.task.TaskFeedOwner;
import com.mojang.authlib.GameProfile;

import io.netty.channel.embedded.EmbeddedChannel;

/** MIT. Real registered owner-feeding task; public priorities and native player food completion. */
public final class DedicatedOwnerFeedPriorityChecks implements AutoCloseable {

    private static final double X = 768.5D;
    private static final double Y = 80.0D;
    private static final double Z = 768.5D;
    private WorldServer world;
    private TaskFeedOwner task;
    private EntityMaid maid;
    private FakePlayer owner;
    private EmbeddedChannel ownerChannel;
    private EntityAIBase goal;
    private int cases;
    private int checks;
    private int publicPriorityCases;
    private int actualAiCases;
    private int directGoalUpdates;
    private int nativeItemCompletions;
    private boolean started;
    private boolean closed;

    public int completedCases() {
        return this.cases;
    }

    public void run(WorldServer world, String mode) {
        if (this.started) throw new IllegalStateException("owner priority checks run only once");
        this.started = true;
        this.world = world;
        check("all".equals(mode) || "enchanted-priority-negative".equals(mode), "known owner priority mode");
        check(MaidTaskManager.get(TaskFeedOwner.ID) instanceof TaskFeedOwner, "actual registered owner feeding task");
        this.task = (TaskFeedOwner) MaidTaskManager.get(TaskFeedOwner.ID);
        prepareFloor();
        priority("priority-enchanted-high", 1, 20, 16, IFeedTask.Priority.HIGH, true);
        if ("all".equals(mode)) {
            priority("priority-enchanted-low", 1, 20, 10, IFeedTask.Priority.LOW, false);
            priority("priority-enchanted-lowest", 1, 9, 20, IFeedTask.Priority.LOWEST, false);
            priority("priority-ordinary-healthy", 0, 20, 16, IFeedTask.Priority.LOWEST, false);
            priority("priority-ordinary-dying", 0, 9, 20, IFeedTask.Priority.HIGH, false);
            priority("priority-ordinary-half", 0, 10, 16, IFeedTask.Priority.LOWEST, false);
            priority("priority-enchanted-half", 1, 10, 16, IFeedTask.Priority.HIGH, false);
            priority("priority-enchanted-full", 1, 20, 20, IFeedTask.Priority.LOWEST, false);
            ai("ai-enchanted-main-high", 1, 20, 16, MaidInventory.MAIN_HAND, true);
            ai("ai-enchanted-off-low", 1, 20, 10, MaidInventory.OFF_HAND, true);
            ai("ai-enchanted-bag-half", 1, 10, 16, MaidInventory.EQUIPMENT_SLOTS, true);
            ai("ai-ordinary-main-refuse", 0, 20, 16, MaidInventory.MAIN_HAND, false);
            ai("ai-ordinary-off-dying", 0, 9, 20, MaidInventory.OFF_HAND, true);
            ai("ai-enchanted-bag-full-refuse", 1, 20, 20, MaidInventory.EQUIPMENT_SLOTS, false);
        }
        System.out.println(
            "MAID_OWNER_FEED_PRIORITY_PASS mode=" + mode
                + " cases="
                + this.cases
                + " checks="
                + this.checks
                + " publicPriorityCases="
                + this.publicPriorityCases
                + " actualAiCases="
                + this.actualAiCases
                + " directGoalUpdates="
                + this.directGoalUpdates
                + " nativeItemCompletions="
                + this.nativeItemCompletions
                + " manualWorldUpdates=0 schedulerDriven=false actualSocket=false");
    }

    private void priority(String name, int metadata, float health, int hunger, IFeedTask.Priority expected,
        boolean defect) {
        setup(health, hunger);
        try {
            ItemStack apple = new ItemStack(Items.golden_apple, 2, metadata);
            check(this.task.isFood(apple, this.owner), "native golden apple variant is an accepted food");
            IFeedTask.Priority actual = this.task.getPriority(apple, this.owner);
            check(
                actual == expected,
                defect ? "AUD125 enchanted golden apple uses food priority for a hungry healthy owner"
                    : "public owner-feeding priority " + name + " expected=" + expected + " actual=" + actual);
            check(apple.stackSize == 2 && apple.getItemDamage() == metadata, "priority query preserves actual apple");
            check(
                this.owner.getHealth() == health && this.owner.getFoodStats()
                    .getFoodLevel() == hunger,
                "priority query preserves actual player health and hunger");
            check(
                this.owner.getActivePotionEffects()
                    .isEmpty() && !this.maid.isSwingInProgress,
                "priority query causes no native effects or maid swing");
            ++this.publicPriorityCases;
            passed(name);
        } finally {
            cleanup();
        }
    }

    private void ai(String name, int metadata, float health, int hunger, int slot, boolean fed) {
        setup(health, hunger);
        try {
            ItemStack apple = new ItemStack(Items.golden_apple, 2, metadata);
            ItemStack mainGuard = slot == MaidInventory.MAIN_HAND ? null : new ItemStack(Items.stick, 3);
            ItemStack offGuard = slot == MaidInventory.OFF_HAND ? null : new ItemStack(Items.flint, 4);
            this.maid.getMaidInventory()
                .setInventorySlotContents(MaidInventory.MAIN_HAND, mainGuard);
            this.maid.getMaidInventory()
                .setInventorySlotContents(MaidInventory.OFF_HAND, offGuard);
            this.maid.getMaidInventory()
                .setInventorySlotContents(slot, apple);
            this.goal = this.task.createTask(this.maid);
            check(this.goal instanceof EntityAIMaidFeedOwner, "registered task creates actual production goal");
            check(this.goal.shouldExecute(), "actual nearby owner starts production feeding check");
            this.goal.startExecuting();
            check(this.goal.continueExecuting(), "actual owner remains valid before production update");
            ++this.directGoalUpdates;
            this.goal.updateTask();
            check(!this.goal.continueExecuting(), "production goal completes exactly one feeding check");
            check(
                this.maid.getMaidInventory()
                    .getStackInSlot(slot) == apple && apple.stackSize == (fed ? 1 : 2)
                    && apple.getItemDamage() == metadata,
                "actual source reference, variant and native one-food consumption " + name);
            check(countApples() == (fed ? 1 : 2), "no apple duplication or unrelated source consumption " + name);
            if (mainGuard != null) {
                check(
                    this.maid.getItemInHand(MaidInventory.MAIN_HAND) == mainGuard && mainGuard.stackSize == 3,
                    "main-hand guard preserved");
            }
            if (offGuard != null) {
                check(
                    this.maid.getItemInHand(MaidInventory.OFF_HAND) == offGuard && offGuard.stackSize == 4,
                    "off-hand guard preserved");
            }
            if (fed) {
                int actualFoodLevel = this.owner.getFoodStats()
                    .getFoodLevel();
                int expectedFoodLevel = Math.min(20, hunger + 4);
                check(
                    actualFoodLevel == expectedFoodLevel,
                    "native ItemAppleGold completion adds actual player nutrition actual=" + actualFoodLevel
                        + " expected="
                        + expectedFoodLevel);
                check(
                    this.owner.isPotionActive(Potion.regeneration.id)
                        && this.owner.isPotionActive(Potion.field_76444_x.id),
                    "native target golden apple effects really reach player");
                if (metadata == 1) {
                    check(
                        this.owner.isPotionActive(Potion.resistance.id)
                            && this.owner.isPotionActive(Potion.fireResistance.id),
                        "native target enchanted metadata effects remain intact");
                }
                int expectedHand = slot == MaidInventory.OFF_HAND ? MaidInventory.OFF_HAND : MaidInventory.MAIN_HAND;
                check(
                    this.maid.isSwingInProgress && this.maid.getSwingingHand() == expectedHand,
                    "actual source selects matching existing port hand swing");
                ++this.nativeItemCompletions;
            } else {
                check(
                    this.owner.getFoodStats()
                        .getFoodLevel() == hunger
                        && this.owner.getHealth() == health
                        && this.owner.getActivePotionEffects()
                            .isEmpty(),
                    "refused food preserves actual owner state");
                check(!this.maid.isSwingInProgress, "refused food starts no maid swing");
            }
            ++this.actualAiCases;
            passed(name);
        } finally {
            cleanup();
        }
    }

    private int countApples() {
        int count = 0;
        for (int slot = 0; slot < MaidInventory.SIZE; slot++) {
            ItemStack stack = this.maid.getMaidInventory()
                .getStackInSlot(slot);
            if (stack != null && stack.getItem() == Items.golden_apple) count += stack.stackSize;
        }
        return count;
    }

    private void prepareFloor() {
        for (int x = 767; x <= 771; x++) {
            for (int z = 767; z <= 770; z++) {
                this.world.theChunkProviderServer.loadChunk(x >> 4, z >> 4);
                this.world.setBlock(x, 79, z, Blocks.stone, 0, 3);
                for (int y = 80; y <= 83; y++) this.world.setBlockToAir(x, y, z);
            }
        }
    }

    private void setup(float health, int hunger) {
        this.maid = new EntityMaid(this.world);
        this.maid.setPosition(X, Y, Z);
        this.maid.setPickupEnabled(false);
        this.maid.setNoAi(true);
        this.maid.forceSpawn = true;
        check(this.world.spawnEntityInWorld(this.maid), "actual maid enters WorldServer");
        for (int slot = 0; slot < MaidInventory.SIZE; slot++) this.maid.getMaidInventory()
            .setInventorySlotContents(slot, null);
        this.owner = new FakePlayer(this.world, new GameProfile(UUID.randomUUID(), "PriorityOwner"));
        NetworkManager network = new NetworkManager(false);
        this.owner.playerNetServerHandler = new NetHandlerPlayServer(MinecraftServer.getServer(), network, this.owner) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        this.ownerChannel = new EmbeddedChannel(network);
        this.owner.setPosition(X + 1.0D, Y, Z);
        this.owner.capabilities.isCreativeMode = false;
        this.owner.setHealth(health);
        NBTTagCompound food = new NBTTagCompound();
        this.owner.getFoodStats()
            .writeNBT(food);
        food.setInteger("foodLevel", hunger);
        this.owner.getFoodStats()
            .readNBT(food);
        this.owner.forceSpawn = true;
        check(this.world.spawnEntityInWorld(this.owner), "actual owner enters WorldServer");
        this.maid.setMaidOwner(this.owner);
        check(this.maid.getOwner() == this.owner, "real owner resolves from world registry");
        check(
            this.owner.getMaxHealth() == 20 && this.owner.getHealth() == health
                && this.owner.getFoodStats()
                    .getFoodLevel() == hunger,
            "real player health and hunger fixture");
        check(
            this.maid.getDistanceSqToEntity(this.owner) < 4 && this.maid.isWithinHome(this.owner),
            "actual owner inside strict feeding reach and restriction");
    }

    private void passed(String name) {
        ++this.cases;
        System.out.println("MAID_OWNER_FEED_PRIORITY_CASE_PASS case=" + name);
    }

    private void check(boolean condition, String message) {
        ++this.checks;
        if (!condition) throw new AssertionError(message);
    }

    private void cleanup() {
        if (this.goal != null) this.goal.resetTask();
        this.goal = null;
        if (this.world != null) {
            if (this.owner != null) this.world.removePlayerEntityDangerously(this.owner);
            if (this.maid != null) this.world.removePlayerEntityDangerously(this.maid);
        }
        this.owner = null;
        this.maid = null;
        if (this.ownerChannel != null) {
            this.ownerChannel.finish();
            this.ownerChannel = null;
        }
    }

    @Override
    public void close() {
        if (this.closed) return;
        this.closed = true;
        cleanup();
    }
}
