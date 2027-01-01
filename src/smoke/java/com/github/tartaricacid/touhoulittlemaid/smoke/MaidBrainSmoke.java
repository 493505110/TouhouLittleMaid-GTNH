package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.UUID;

import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.ai.EntityAITasks;
import net.minecraft.entity.item.EntityBoat;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.entity.passive.EntitySheep;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.DamageSource;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidBrainSetupEvent;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidTombstoneEvent;
import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFollowOwner;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidMilk;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidShears;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityTombstone;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidSchedule;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.task.MaidTaskManager;
import com.github.tartaricacid.touhoulittlemaid.task.TaskAttack;
import com.github.tartaricacid.touhoulittlemaid.task.TaskIdle;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.registry.EntityRegistry;

/** MIT. One live maid carries state through meals, schedules, panic, swimming, combat and riding. */
@Mod(
    modid = "tlm_brain_smoke",
    name = "Maid serial Brain smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidBrainSmoke {

    private WorldServer world;
    private EntityMaid maid;
    private ForgeChunkManager.Ticket ticket;
    private UUID maidId;
    private int tick;
    private int coreTicks;
    private int workTicks;
    private int workResets;
    private int workBeforeRest;
    private int coreBeforeRest;
    private boolean escaped;
    private boolean done;
    private EntityCow damageTarget;
    private float rawDamage;
    private EntityZombie aiTarget;
    private int aiHits;
    private EntityMaid deathProbe;
    private EntityTombstone collectedTombstone;
    private int deathMode;
    private final java.util.List<ItemStack> deathDrops = new java.util.ArrayList<>();

    @SubscribeEvent
    public void tombstone(MaidTombstoneEvent event) {
        if (event.getMaid() != deathProbe) return;
        collectedTombstone = event.getTombstone();
        if (deathMode == 1) event.setCanceled(true);
    }

    @SubscribeEvent
    public void deathJoin(EntityJoinWorldEvent event) {
        if (deathProbe == null) return;
        if (event.entity instanceof EntityTombstone && deathMode == 2) event.setCanceled(true);
        if (event.entity instanceof EntityItem) deathDrops.add(
            ((EntityItem) event.entity).getEntityItem()
                .copy());
    }

    private void checkDeathInventory() {
        for (deathMode = 0; deathMode < 4; deathMode++) {
            deathDrops.clear();
            collectedTombstone = null;
            deathProbe = new EntityMaid(world);
            deathProbe.setPosition(30.5, 80, 30.5);
            if (deathMode < 3) {
                deathProbe.setTamed(true);
                deathProbe.func_152115_b(
                    UUID.randomUUID()
                        .toString());
            }
            deathProbe.setMaidBackpackId("small_backpack");
            deathProbe.getMaidInventory()
                .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.iron_sword));
            deathProbe.getMaidInventory()
                .setInventorySlotContents(MaidInventory.OFF_HAND, new ItemStack(Items.diamond, 3));
            deathProbe.setHealth(0);
            deathProbe.onDeath(DamageSource.outOfWorld);
            require(!deathProbe.isEntityAlive(), "death accepted mode=" + deathMode);
            java.util.List<ItemStack> contents = deathMode < 2 ? java.util.Arrays.asList(collectedTombstone.getItems())
                : deathDrops;
            int sword = 0, diamond = 0, backpack = 0, film = 0;
            for (ItemStack stack : contents) {
                if (stack == null) continue;
                if (stack.getItem() == Items.iron_sword) sword += stack.stackSize;
                if (stack.getItem() == Items.diamond) diamond += stack.stackSize;
                if (stack.getItem() == ModItems.MAID_BACKPACK_SMALL) backpack += stack.stackSize;
                if (stack.getItem() == ModItems.FILM) film += stack.stackSize;
            }
            require(
                sword == 1 && diamond == 3 && backpack == 1 && film == 1,
                "death item conservation mode=" + deathMode);
            if (deathMode < 2) require(deathDrops.isEmpty(), "no duplicate loose drops mode=" + deathMode);
            if (deathMode == 0) require(world.loadedEntityList.contains(collectedTombstone), "tombstone spawned");
            if (deathMode == 1) require(
                !world.loadedEntityList.contains(collectedTombstone),
                "cancelled tombstone stays with listener");
            if (collectedTombstone != null) collectedTombstone.setDead();
            deathProbe = null;
        }
        System.out.println("MAID_DEATH_INVENTORY_PASS cases=4");
    }

    private void checkTombstoneHeightBounds() {
        int actualHeight = world.getActualHeight();
        double[] startHeights = { -100.0D, actualHeight + 20.0D };
        double[] expectedHeights = { 5.0D, actualHeight };
        for (int i = 0; i < startHeights.length; i++) {
            deathDrops.clear();
            collectedTombstone = null;
            deathMode = 0;
            deathProbe = new EntityMaid(world);
            deathProbe.setPosition(30.5D, startHeights[i], 30.5D);
            deathProbe.setTamed(true);
            deathProbe.func_152115_b(
                UUID.randomUUID()
                    .toString());
            deathProbe.setMaidBackpackId("small_backpack");
            deathProbe.getMaidInventory()
                .setInventorySlotContents(MaidInventory.OFF_HAND, new ItemStack(Items.diamond, 3));
            deathProbe.setHealth(0.0F);
            deathProbe.onDeath(DamageSource.outOfWorld);

            EntityTombstone tombstone = collectedTombstone;
            require(tombstone != null && world.loadedEntityList.contains(tombstone), "bounded grave spawns case=" + i);
            require(tombstone.posY == expectedHeights[i], "grave y clamped case=" + i + " y=" + tombstone.posY);
            int diamonds = 0;
            int backpacks = 0;
            int films = 0;
            for (ItemStack stack : tombstone.getItems()) {
                if (stack == null) continue;
                if (stack.getItem() == Items.diamond) diamonds += stack.stackSize;
                if (stack.getItem() == ModItems.MAID_BACKPACK_SMALL) backpacks += stack.stackSize;
                if (stack.getItem() == ModItems.FILM) films += stack.stackSize;
            }
            require(diamonds == 3 && backpacks == 1 && films == 1, "grave contents survive clamp case=" + i);
            require(deathDrops.isEmpty(), "clamped grave does not duplicate loose drops case=" + i);
            tombstone.onUpdate();
            require(tombstone.isEntityAlive(), "clamped grave survives update case=" + i);
            tombstone.setDead();
            deathProbe = null;
        }
        System.out.println("MAID_TOMBSTONE_HEIGHT_PASS cases=2 lower=5 upper=" + actualHeight);
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        EntityRegistry.registerModEntity(BrainTarget.class, "brain_target", 0, this, 64, 1, false);
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
        ForgeChunkManager.setForcedChunkLoadingCallback(
            this,
            (tickets, loadedWorld) -> {
                for (ForgeChunkManager.Ticket old : tickets) ForgeChunkManager.releaseTicket(old);
            });
    }

    @SubscribeEvent
    public void setupBrain(MaidBrainSetupEvent event) {
        if (event.getMaid() != maid) return;
        event.addBehavior(MaidActivity.CORE, 9, new CounterGoal(true));
        event.addBehavior(MaidActivity.WORK, 9, new CounterGoal(false));
    }

    @SubscribeEvent
    public void hurt(LivingHurtEvent event) {
        if (event.entityLiving == damageTarget && event.source.getEntity() == maid) rawDamage = event.ammount;
        if (event.entityLiving == aiTarget && event.source.getEntity() == maid) {
            require(event.ammount == 8, "serial AI raw damage=" + event.ammount);
            aiHits++;
        }
    }

    private void setup() {
        world = MinecraftServer.getServer()
            .worldServerForDimension(0);
        world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        world.getGameRules()
            .setOrCreateGameRule("doDaylightCycle", "false");
        world.setWorldTime(1000);
        ticket = ForgeChunkManager.requestTicket(this, world, ForgeChunkManager.Type.NORMAL);
        require(ticket != null, "chunk ticket");
        for (int x = 0; x <= 4; x++) {
            for (int z = 0; z <= 4; z++) {
                ForgeChunkManager.forceChunk(ticket, new ChunkCoordIntPair(x, z));
                world.theChunkProviderServer.loadChunk(x, z);
            }
        }
        for (int x = 16; x <= 64; x++) {
            for (int z = 16; z <= 64; z++) world.setBlock(x, 79, z, Blocks.stone);
        }
        maid = new EntityMaid(world);
        maid.getRNG()
            .setSeed(Long.getLong("tlm.brain.seed", 0));
        maid.setPosition(32.5, 80, 32.5);
        maid.setSchedule(MaidSchedule.DAY);
        maid.setPickupEnabled(false);
        require(world.spawnEntityInWorld(maid), "spawn maid");
        maidId = maid.getUniqueID();
        checkMilkReachBoundary();
        checkShearReachBoundary();
        checkFollowOwnerStopDistance();
        equip(MaidInventory.MAIN_HAND, new ItemStack(Items.iron_sword));
        equip(MaidInventory.OFF_HAND, new ItemStack(Items.bread, 2));
        maid.startWorkMeal(MaidInventory.OFF_HAND);
        require(maid.isUsingItem(), "start work meal");
    }

    private void equip(int slot, ItemStack stack) {
        maid.getMaidInventory()
            .setInventorySlotContents(slot, stack);
    }

    private void checkFollowOwnerStopDistance() {
        int oldRange = GeneralConfig.maidNonHomeRange;
        EntityPlayer owner = FakePlayerFactory.getMinecraft(world);
        double ownerX = owner.posX;
        double ownerY = owner.posY;
        double ownerZ = owner.posZ;
        EntityMaid probe = new EntityMaid(world) {

            @Override
            public EntityPlayer getOwner() {
                return owner;
            }
        };
        probe.setMaidOwner(owner);
        probe.setPosition(38.4D, 80.0D, 40.5D);
        require(world.spawnEntityInWorld(probe), "spawn follow stop probe");
        // This synchronous probe runs before its first physics tick on the prepared floor.
        probe.onGround = true;
        // Center the search range + 16-block chunk guard within the loaded 0..4 chunks.
        owner.setPosition(40.5D, 80.0D, 40.5D);
        try {
            for (int[] followCase : new int[][] { { 3, 2 }, { 8, 6 } }) {
                int range = followCase[0];
                GeneralConfig.maidNonHomeRange = range;
                EntityAIMaidFollowOwner follow = new EntityAIMaidFollowOwner(probe);
                EntityAITasks scheduler = new EntityAITasks(world.theProfiler);
                scheduler.addTask(0, follow);
                double startDistance = followCase[1];
                probe.setPosition(owner.posX - startDistance - 0.1D, owner.posY, owner.posZ);
                scheduler.onUpdateTasks();
                require(follow.continueExecuting(), "follow continues outside stop range=" + range);
                require(
                    !probe.getNavigator()
                        .noPath(),
                    "follow installs real path range=" + range);

                probe.setPosition(owner.posX - 2.0D, owner.posY, owner.posZ);
                require(!follow.continueExecuting(), "follow stops at exactly two blocks range=" + range);
                require(!follow.shouldExecute(), "follow does not restart at exactly two blocks range=" + range);
                for (int i = 0; i < 6; i++) {
                    scheduler.onUpdateTasks();
                    require(
                        probe.getNavigator()
                            .noPath(),
                        "follow stays stopped at exactly two blocks range=" + range + " tick=" + i);
                }

                probe.setPosition(owner.posX - 1.5D, owner.posY, owner.posZ);
                require(!follow.shouldExecute(), "follow does not restart at 1.5 blocks range=" + range);
                for (int i = 0; i < 6; i++) {
                    scheduler.onUpdateTasks();
                    require(
                        probe.getNavigator()
                            .noPath(),
                        "scheduler stays stopped within two blocks range=" + range + " tick=" + i);
                }

                probe.setPosition(owner.posX - startDistance - 0.1D, owner.posY, owner.posZ);
                for (int i = 0; i < 3; i++) scheduler.onUpdateTasks();
                require(
                    !probe.getNavigator()
                        .noPath(),
                    "follow resumes outside start distance range=" + range);
                probe.setPosition(owner.posX - 2.1D, owner.posY, owner.posZ);
                require(follow.continueExecuting(), "follow keeps moving at 2.1 blocks range=" + range);
                probe.setPosition(owner.posX - 1.5D, owner.posY, owner.posZ);
                for (int i = 0; i < 6; i++) {
                    scheduler.onUpdateTasks();
                    require(
                        probe.getNavigator()
                            .noPath(),
                        "follow stops without scheduler restart range=" + range + " tick=" + i);
                }

                probe.setPosition(owner.posX - startDistance + 0.1D, owner.posY, owner.posZ);
                require(!follow.shouldExecute(), "follow preserves configured start distance range=" + range);
                scheduler.removeTask(follow);
            }
            System.out.println("MAID_BRAIN_FOLLOW_STOP_PASS ranges=3,8 near=1.5 exact=2.0 far=2.1 scheduler=true");
        } finally {
            GeneralConfig.maidNonHomeRange = oldRange;
            probe.getNavigator()
                .clearPathEntity();
            probe.setDead();
            owner.setPosition(ownerX, ownerY, ownerZ);
        }
    }

    private void checkMilkReachBoundary() {
        EntityMaid probe = new EntityMaid(world);
        EntityCow cow = new EntityCow(world);
        probe.setPosition(40.5D, 80.0D, 40.5D);
        cow.setPosition(42.7D, 80.0D, 40.5D);
        require(world.spawnEntityInWorld(probe), "spawn milk probe");
        require(world.spawnEntityInWorld(cow), "spawn milk cow");
        // Settle through native collision on the fixture's actual floor before querying navigation.
        probe.moveEntity(0.0D, -0.1D, 0.0D);
        require(probe.onGround, "milk distance probe rests on the real floor");
        probe.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.bucket));
        probe.getBrain()
            .setMemory(MaidBrain.NEARBY_LIVING, Collections.singletonList(cow));
        EntityAIMaidMilk milk = new EntityAIMaidMilk(probe);
        require(milk.shouldExecute(), "milk target found at reach boundary");
        milk.updateTask();
        require(
            probe.getMaidInventory()
                .getStackInSlot(MaidInventory.MAIN_HAND)
                .getItem() == Items.bucket,
            "milk does not consume a bucket at 2.2 blocks");

        cow.setPosition(42.5D, 80.0D, 40.5D);
        milk.updateTask();
        require(
            probe.getMaidInventory()
                .getStackInSlot(MaidInventory.MAIN_HAND)
                .getItem() == Items.bucket,
            "milk keeps the strict less-than-two-block boundary");

        cow.setPosition(42.4D, 80.0D, 40.5D);
        milk.updateTask();
        require(
            countInventoryItem(probe, Items.bucket) == 0 && countInventoryItem(probe, Items.milk_bucket) == 1,
            "milk consumes a bucket below two blocks");
        System.out.println("MAID_BRAIN_MILK_REACH_PASS far=2.2 exact=2.0 near=1.9");
        probe.setDead();
        cow.setDead();
    }

    private static int countInventoryItem(EntityMaid maid, net.minecraft.item.Item item) {
        int count = 0;
        for (int slot = 0; slot < MaidInventory.SIZE; slot++) {
            ItemStack stack = maid.getMaidInventory()
                .getStackInSlot(slot);
            if (stack != null && stack.getItem() == item) {
                count += stack.stackSize;
            }
        }
        return count;
    }

    private void checkShearReachBoundary() {
        checkShearReachCase(2.2D, false, "far");
        checkShearReachCase(2.0D, false, "exact");
        checkShearReachCase(1.9D, true, "near");
        System.out.println("MAID_BRAIN_SHEAR_REACH_PASS far=2.2 exact=2.0 near=1.9");
    }

    private void checkShearReachCase(double distance, boolean shouldShear, String label) {
        EntityMaid probe = new EntityMaid(world);
        EntitySheep sheep = new EntitySheep(world);
        probe.setPosition(50.5D, 80.0D, 50.5D);
        sheep.setPosition(50.5D + distance, 80.0D, 50.5D);
        sheep.setGrowingAge(0);
        require(world.spawnEntityInWorld(probe), "spawn shear probe " + label);
        require(world.spawnEntityInWorld(sheep), "spawn shear sheep " + label);
        probe.moveEntity(0.0D, -0.1D, 0.0D);
        require(probe.onGround, "shear distance probe rests on the real floor: " + label);
        probe.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.shears));
        probe.getBrain()
            .setMemory(MaidBrain.NEARBY_LIVING, Collections.singletonList(sheep));
        EntityAIMaidShears shears = new EntityAIMaidShears(probe);
        boolean executes = shears.shouldExecute();
        // Reach gates the actual shearing action, while visible reachable targets can be selected farther away.
        require(executes, "shear selects the reachable target: " + label);
        if (executes) {
            shears.startExecuting();
            shears.updateTask();
        }
        int damage = probe.getMaidInventory()
            .getStackInSlot(MaidInventory.MAIN_HAND)
            .getItemDamage();
        net.minecraft.item.Item wool = net.minecraft.item.Item.getItemFromBlock(Blocks.wool);
        int drops = countWorldItem(sheep.worldObj, wool);
        require(
            (shouldShear && damage == 1 && drops > 0 && sheep.getSheared())
                || (!shouldShear && damage == 0 && drops == 0 && !sheep.getSheared()),
            "shear reach " + label + " damage=" + damage + " drops=" + drops + " sheared=" + sheep.getSheared());
        shears.resetTask();
        probe.setDead();
        sheep.setDead();
        removeWorldItems(wool);
    }

    private int countWorldItem(World worldIn, net.minecraft.item.Item item) {
        int count = 0;
        for (Object object : worldIn.loadedEntityList) {
            if (object instanceof EntityItem && ((EntityItem) object).getEntityItem()
                .getItem() == item) {
                count += ((EntityItem) object).getEntityItem().stackSize;
            }
        }
        return count;
    }

    private void removeWorldItems(net.minecraft.item.Item item) {
        for (Object object : new java.util.ArrayList<>(world.loadedEntityList)) {
            if (object instanceof EntityItem && ((EntityItem) object).getEntityItem()
                .getItem() == item) {
                ((EntityItem) object).setDead();
            }
        }
    }

    private void activity(MaidActivity expected) {
        require(
            maid.getBrain()
                .getActivity() == expected,
            "activity expected=" + expected
                + " actual="
                + maid.getBrain()
                    .getActivity());
    }

    private void checkDamage(String label) {
        double attribute = maid.getEntityAttribute(SharedMonsterAttributes.attackDamage)
            .getAttributeValue();
        require(Math.abs(attribute - 8) < 0.0001, label + " sword attribute=" + attribute);
        damageTarget = new EntityCow(world);
        rawDamage = 0;
        require(maid.attackEntityAsMob(damageTarget), label + " attack");
        require(rawDamage == 8, label + " raw damage=" + rawDamage);
        require(damageTarget.getMaxHealth() - damageTarget.getHealth() == 8, label + " unarmored damage");
        // Vanilla zombies have two armor points; eight raw damage becomes 7.36 health damage.
        System.out.println("MAID_BRAIN_DAMAGE_PASS " + label + " raw=" + rawDamage);
    }

    private void water() {
        maid.setTask(TaskIdle.ID);
        maid.setSitting(false);
        // Roofed pool with an east exit, reached by the same maid after its meal and panic.
        for (int x = 40; x <= 47; x++) {
            for (int z = 30; z <= 35; z++) {
                for (int y = 80; y <= 83; y++) world.setBlock(x, y, z, Blocks.water);
                world.setBlock(x, 84, z, Blocks.stone);
            }
        }
        for (int y = 80; y <= 83; y++) {
            for (int z = 29; z <= 36; z++) world.setBlock(39, y, z, Blocks.stone);
            for (int x = 39; x <= 47; x++) {
                world.setBlock(x, y, 29, Blocks.stone);
                world.setBlock(x, y, 36, Blocks.stone);
            }
        }
        maid.setPosition(44.5, 80, 32.5);
        maid.setAir(80);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END) return;
        try {
            ++tick;
            switch (tick) {
                case 40:
                    setup();
                    break;
                case 90:
                    require(!maid.isUsingItem(), "work meal completed");
                    require(
                        maid.getItemInHand(MaidInventory.OFF_HAND) == null && maid.getMaidInventory()
                            .findBackpackItem(stack -> stack.getItem() == Items.bread && stack.stackSize == 1)
                            >= MaidInventory.EQUIPMENT_SLOTS,
                        "consume one bread and collect the offhand remainder into storage");
                    checkDamage("after meal");
                    equip(MaidInventory.OFF_HAND, null);
                    world.setWorldTime(18000);
                    workBeforeRest = workTicks;
                    coreBeforeRest = coreTicks;
                    break;
                case 120:
                    activity(MaidActivity.REST);
                    require(coreTicks > coreBeforeRest, "CORE continues during rest");
                    require(workTicks <= workBeforeRest + 1 && workResets > 0, "WORK reset on rest");
                    world.setWorldTime(13000);
                    break;
                case 150:
                    activity(MaidActivity.IDLE);
                    world.setWorldTime(1000);
                    break;
                case 180:
                    activity(MaidActivity.WORK);
                    require(workTicks > workBeforeRest + 1, "WORK resumes");
                    maid.getBrain()
                        .startPanic();
                    break;
                case 190:
                    activity(MaidActivity.PANIC);
                    break;
                case 300:
                    activity(MaidActivity.WORK);
                    require(!maid.isPanicActive(), "panic expires");
                    water();
                    break;
                case 550:
                    require(escaped, "reached air at least once; air=" + maid.getAir());
                    require(
                        !maid.getBrain()
                            .getMemory(MaidBrain.GOING_TO_BREATH)
                            .orElse(false),
                        "clear breath memory");
                    maid.setPosition(32.5, 80, 32.5);
                    maid.getNavigator()
                        .clearPathEntity();
                    require(maid.setTask(TaskAttack.ID), "switch to melee after water");
                    aiTarget = new BrainTarget(world);
                    aiTarget.getEntityAttribute(SharedMonsterAttributes.maxHealth)
                        .setBaseValue(1000);
                    aiTarget.setHealth(1000);
                    aiTarget.setPosition(34, 80, 32.5);
                    require(world.spawnEntityInWorld(aiTarget), "spawn serial AI target");
                    require(maid.canAttackTarget(aiTarget), "registered serial AI target accepted");
                    break;
                case 650:
                    activity(MaidActivity.WORK);
                    require(
                        maid.getUniqueID()
                            .equals(maidId),
                        "preserve same maid across serial scenarios");
                    require(maid.ticksExisted >= 610 && maid.isEntityAlive(), "actual world ticks");
                    require(!maid.isUsingItem() && maid.getUsedItemHand() < 0, "no stale item use");
                    checkDamage("serial tick 650");
                    require(aiHits > 0, "serial melee AI attacks after swimming");
                    require(
                        Math.abs(aiTarget.getHealth() - (1000 - aiHits * 7.36)) < 0.01,
                        "zombie armor accounted for hits=" + aiHits + " health=" + aiTarget.getHealth());
                    aiTarget.setDead();
                    aiTarget = null;
                    NBTTagCompound tag = new NBTTagCompound();
                    maid.writeToNBT(tag);
                    checkDamage("live after save");
                    break;
                case 680:
                    // Every selectable mode gets real ticks on the same entity, then exits to rest.
                    break;
                case 1260:
                    require(maid.setTask(TaskIdle.ID), "restore idle");
                    maid.setSitting(true);
                    break;
                case 1280:
                    activity(MaidActivity.RIDE_WORK);
                    maid.setSitting(false);
                    EntityBoat boat = new EntityBoat(world, 32.5, 80, 32.5);
                    require(world.spawnEntityInWorld(boat), "spawn rideable");
                    maid.mountEntity(boat);
                    break;
                case 1300:
                    activity(MaidActivity.RIDE_WORK);
                    maid.mountEntity(null);
                    break;
                case 1320:
                    activity(MaidActivity.WORK);
                    require(maid.getAttackTarget() == null && !maid.isUsingItem(), "no final task state");
                    checkDeathInventory();
                    checkTombstoneHeightBounds();
                    System.out.println(
                        "MAID_BRAIN_SERIAL_PASS seed=" + Long
                            .getLong("tlm.brain.seed", 0) + " coreTicks=" + coreTicks + " workResets=" + workResets);
                    Files.write(Paths.get("result.txt"), "PASS".getBytes(StandardCharsets.UTF_8));
                    stop();
                    break;
                default:
                    break;
            }
            if (maid != null) {
                require(maid.isEntityAlive(), "maid alive");
                require(maid.getHealth() == maid.getMaxHealth(), "no drowning damage");
                if (aiTarget != null) {
                    aiTarget.setPosition(34, 80, 32.5);
                    aiTarget.motionX = aiTarget.motionY = aiTarget.motionZ = 0;
                }
                if (tick > 300 && tick < 550 && maid.getAir() == 300) escaped = true;
                if (tick >= 680 && tick < 1220) {
                    int index = (tick - 680) / 30;
                    int phase = (tick - 680) % 30;
                    java.util.List<IMaidTask> tasks = MaidTaskManager.getNotHiddenTaskList(maid);
                    require(tasks.size() == 18, "18 selectable tasks");
                    if (phase == 0) {
                        world.setWorldTime(1000);
                        require(
                            maid.setTask(
                                tasks.get(index)
                                    .getId()),
                            "select " + tasks.get(index)
                                .getId());
                    } else if (phase == 14) {
                        activity(MaidActivity.WORK);
                        world.setWorldTime(18000);
                    } else if (phase == 29) {
                        activity(MaidActivity.REST);
                        require(!maid.isUsingItem(), "task exit clears use " + maid.getTaskId());
                        System.out.println("MAID_BRAIN_TASK_EXIT_PASS " + maid.getTaskId());
                    }
                }
                if (tick == 1220) world.setWorldTime(1000);
            }
        } catch (Throwable failure) {
            System.out.println("MAID_BRAIN_SERIAL_FAIL tick=" + tick);
            failure.printStackTrace();
            stop();
        }
    }

    private void stop() {
        done = true;
        if (ticket != null) ForgeChunkManager.releaseTicket(ticket);
        MinecraftServer.getServer()
            .initiateShutdown();
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private final class CounterGoal extends EntityAIBase {

        private final boolean core;

        private CounterGoal(boolean core) {
            this.core = core;
        }

        @Override
        public boolean shouldExecute() {
            return true;
        }

        @Override
        public void updateTask() {
            if (core) coreTicks++;
            else workTicks++;
        }

        @Override
        public void resetTask() {
            if (!core) workResets++;
        }
    }

    public static final class BrainTarget extends EntityZombie {

        public BrainTarget(World world) {
            super(world);
        }

        @Override
        protected boolean isAIEnabled() {
            return false;
        }

        @Override
        protected void updateEntityActionState() {}

        @Override
        protected boolean canDespawn() {
            return false;
        }

        @Override
        public void setFire(int seconds) {}
    }
}
