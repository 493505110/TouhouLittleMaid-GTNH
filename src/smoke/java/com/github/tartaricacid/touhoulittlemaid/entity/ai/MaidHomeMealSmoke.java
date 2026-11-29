package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.Set;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.Item;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidAfterEatEvent;
import com.github.tartaricacid.touhoulittlemaid.api.task.meal.IMaidMeal;
import com.github.tartaricacid.touhoulittlemaid.api.task.meal.MaidMealType;
import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidSchedule;
import com.github.tartaricacid.touhoulittlemaid.entity.task.meal.MaidMealManager;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityPicnicMat;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntitySnackCabinet;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.registry.GameRegistry;

/** MIT. Real entity item-use and home AI regression; compiled only by maid-home-meal-smoke.gradle. */
@Mod(
    modid = "tlm_home_meal_smoke",
    name = "Maid home meal smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidHomeMealSmoke {

    private static final ItemFood LONG_MEAL = new ItemFood(6, 0.6F, false) {

        @Override
        public int getMaxItemUseDuration(ItemStack stack) {
            return 160;
        }
    };

    private WorldServer world;
    private int serverTicks;
    private int checks;
    private int eatEvents;
    private int customCompletions;
    private boolean cancelMealDrops;
    private int cancelledMealDrops;
    private EntityItem rejectedMealDrop;
    private boolean done;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        GameRegistry.registerItem(LONG_MEAL, "long_home_meal");
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
        MaidMealManager.register(MaidMealType.HOME_MEAL, new IMaidMeal() {

            @Override
            public boolean canMaidEat(EntityMaid maid, ItemStack stack, int hand) {
                return stack.getItem() == Items.paper || stack.getItem() == Items.book;
            }

            @Override
            public void onMaidEat(EntityMaid maid, ItemStack stack, int hand) {
                if (stack.getItem() == Items.book) {
                    maid.getMaidInventory()
                        .decrStackSize(hand, 1);
                } else {
                    maid.startUsingItem(hand, 8);
                }
            }

            @Override
            public boolean onMaidFinishEating(EntityMaid maid, ItemStack stack, int hand) {
                customCompletions++;
                maid.getMaidInventory()
                    .decrStackSize(hand, 1);
                return true;
            }
        });
    }

    @SubscribeEvent
    public void ate(MaidAfterEatEvent event) {
        eatEvents++;
    }

    @SubscribeEvent
    public void joining(EntityJoinWorldEvent event) {
        if (cancelMealDrops && event.entity instanceof EntityItem) {
            EntityItem item = (EntityItem) event.entity;
            if (item.getEntityItem()
                .getItem() == Items.bread) {
                rejectedMealDrop = item;
                cancelledMealDrops++;
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END || ++serverTicks < 40) {
            return;
        }
        done = true;
        try {
            world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            world.getGameRules()
                .setOrCreateGameRule("doMobSpawning", "false");
            world.getGameRules()
                .setOrCreateGameRule("doDaylightCycle", "false");
            world.setWorldTime(13000);
            for (int x = 0; x < 5; x++) {
                for (int z = 0; z < 5; z++) {
                    world.theChunkProviderServer.loadChunk(x, z);
                }
            }
            for (int x = 28; x <= 37; x++) {
                for (int z = 28; z <= 37; z++) {
                    world.setBlock(x, 79, z, Blocks.stone);
                }
            }
            timingAndRestore();
            capacityAndFeedback();
            cancellationAndChangedHand();
            cancelledDropRetainsFood(false);
            cancelledDropRetainsFood(true);
            soupAndFoodEffects();
            customMealCallbacks();
            randomSelection();
            cabinetGoal();
            emptyPicnicGoalAndRetry();
            longPicnicGoal();
            picnicGoalAndInterruption();
            System.out.println("MAID_HOME_MEAL_PASS checks=" + checks + " eatEvents=" + eatEvents);
            Files.write(Paths.get("result.txt"), "PASS".getBytes(StandardCharsets.UTF_8));
        } catch (Throwable failure) {
            System.out.println("MAID_HOME_MEAL_FAIL checks=" + checks);
            failure.printStackTrace();
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }

    private EntityMaid maid() {
        EntityMaid maid = new EntityMaid(world);
        maid.setPosition(33.5D, 80.0D, 32.5D);
        maid.setSchedule(MaidSchedule.DAY);
        maid.setPickupEnabled(false);
        maid.setChatBubbleShow(true);
        maid.getRNG()
            .setSeed(Long.getLong("tlm.homeMeal.seed", 0L));
        return maid;
    }

    private void timingAndRestore() {
        EntityMaid maid = maid();
        MaidInventory inventory = maid.getMaidInventory();
        ItemStack sword = new ItemStack(Items.iron_sword, 1, 17);
        ItemStack original = tagged(Items.stick, 16);
        inventory.setInventorySlotContents(MaidInventory.MAIN_HAND, sword);
        inventory.setInventorySlotContents(MaidInventory.OFF_HAND, original.copy());
        fill(inventory);
        int first = MaidInventory.EQUIPMENT_SLOTS;
        inventory.setInventorySlotContents(first, tagged(Items.stick, 60));
        inventory.setInventorySlotContents(first + 1, tagged(Items.stick, 52));
        InventoryBasic table = food(Items.bread, 3);
        MaidHomeMeal meal = new MaidHomeMeal(maid);
        maid.setHealth(maid.getMaxHealth() - 10.0F);
        float health = maid.getHealth();
        int beforeEvents = eatEvents;
        require(meal.start(table, 0), "start with split merge capacity");
        require(maid.getUsedItemHand() == MaidInventory.OFF_HAND, "occupied hands use offhand");
        require(maid.getHeldItem() == sword, "main hand identity preserved");
        require(table.getStackInSlot(0).stackSize == 2, "borrow exactly one portion");
        int duration = maid.getItemInHand(MaidInventory.OFF_HAND)
            .getMaxItemUseDuration();
        for (int tick = 1; tick < duration; tick++) {
            maid.onUpdate();
            require(meal.isActive(), "food remains in hand until use tick " + tick);
            require(maid.getHealth() == health && eatEvents == beforeEvents, "no early completion " + tick);
        }
        maid.onUpdate();
        require(!maid.isUsingItem(), "full use duration completes");
        require(maid.getHealth() > health && eatEvents == beforeEvents + 1, "completion heals and emits once");
        meal.reset();
        require(
            ItemStack.areItemStacksEqual(original, maid.getItemInHand(MaidInventory.OFF_HAND)),
            "restore original NBT/count");
        require(
            inventory.getStackInSlot(first).stackSize == 60 && inventory.getStackInSlot(first + 1).stackSize == 52,
            "restore merged backpack quantities");
        require(table.getStackInSlot(0).stackSize == 2, "consume one portion only");
        meal.reset();
        require(count(inventory, Items.stick) == 128, "reset is idempotent");
    }

    private void capacityAndFeedback() {
        EntityMaid maid = maid();
        MaidInventory inventory = maid.getMaidInventory();
        inventory.setInventorySlotContents(0, new ItemStack(Items.iron_sword));
        inventory.setInventorySlotContents(1, tagged(Items.stick, 16));
        fill(inventory);
        inventory.setInventorySlotContents(MaidInventory.EQUIPMENT_SLOTS, tagged(Items.stick, 60));
        InventoryBasic table = food(Items.bread, 2);
        MaidHomeMeal meal = new MaidHomeMeal(maid);
        require(!meal.start(table, 0), "reject partial storage capacity");
        require(
            table.getStackInSlot(0).stackSize == 2 && inventory.getStackInSlot(1).stackSize == 16,
            "no extraction or hand mutation without full capacity");
        require(
            maid.getChatBubble()
                .endsWith("two_hand_is_full"),
            "full hands feedback");
        inventory.setInventorySlotContents(0, null);
        require(meal.start(table, 0), "empty main hand works with full backpack");
        require(maid.getUsedItemHand() == 0, "prefer empty main hand");
        meal.reset();
        require(
            table.getStackInSlot(0).stackSize == 2 && inventory.getStackInSlot(0) == null,
            "cancel empty-hand meal returns portion");
        EntityMaid empty = maid();
        require(!new MaidHomeMeal(empty).start(new InventoryBasic("empty", false, 2), 0), "no food rejects");
        require(
            empty.getChatBubble()
                .endsWith("meal_is_empty"),
            "empty food feedback");
    }

    private void cancellationAndChangedHand() {
        EntityMaid maid = maid();
        MaidInventory inventory = maid.getMaidInventory();
        ItemStack original = tagged(Items.stick, 7);
        inventory.setInventorySlotContents(0, new ItemStack(Items.iron_sword));
        inventory.setInventorySlotContents(1, original.copy());
        InventoryBasic table = food(Items.bread, 2);
        MaidHomeMeal meal = new MaidHomeMeal(maid);
        int events = eatEvents;
        require(meal.start(table, 0), "start cancellation meal");
        maid.onUpdate();
        meal.reset();
        require(!maid.isUsingItem() && eatEvents == events, "cancel does not consume or apply effects");
        require(table.getStackInSlot(0).stackSize == 2, "cancel returns portion to source");
        require(ItemStack.areItemStacksEqual(original, inventory.getStackInSlot(1)), "cancel restores original hand");
        require(meal.start(table, 0), "restart after cancellation");
        ItemStack removedFood = inventory.getStackInSlot(1);
        ItemStack replacement = new ItemStack(Items.iron_pickaxe);
        inventory.setInventorySlotContents(1, replacement);
        maid.onUpdate();
        require(!maid.isUsingItem(), "changed hand cancels native use");
        meal.reset();
        require(inventory.getStackInSlot(1) == replacement, "do not overwrite a changed hand");
        require(
            count(inventory, Items.stick) == 7 && table.getStackInSlot(0).stackSize == 1
                && removedFood.stackSize == 1
                && eatEvents == events,
            "changed-hand items remain conserved");
    }

    private void cancelledDropRetainsFood(boolean originalInHand) {
        world.setBlock(32, 80, 32, ModBlocks.SNACK_CABINET);
        TileEntitySnackCabinet cabinet = (TileEntitySnackCabinet) world.getTileEntity(32, 80, 32);
        ItemStack portion = tagged(Items.bread, 1);
        cabinet.setInventorySlotContents(0, portion.copy());
        EntityMaid maid = maid();
        MaidInventory inventory = maid.getMaidInventory();
        fill(inventory);
        ItemStack sword = new ItemStack(Items.iron_sword, 1, 19);
        if (originalInHand) {
            inventory.setInventorySlotContents(0, sword);
            inventory.setInventorySlotContents(1, tagged(Items.stick, 4));
            inventory.setInventorySlotContents(MaidInventory.EQUIPMENT_SLOTS, tagged(Items.stick, 60));
        }
        MaidHomeMeal meal = new MaidHomeMeal(maid);
        require(meal.start(cabinet, 0), "meal starts before cancelled drop original=" + originalInHand);
        int usedHand = maid.getUsedItemHand();
        require(cabinet.getStackInSlot(0) == null, "exactly one portion borrowed before source invalidation");
        cabinet.invalidate();
        int beforeDrops = cancelledMealDrops;
        int beforeEvents = eatEvents;
        cancelMealDrops = true;
        try {
            meal.reset();
        } finally {
            cancelMealDrops = false;
        }
        require(
            cancelledMealDrops == beforeDrops + 1 && rejectedMealDrop != null,
            "real EntityJoinWorldEvent cancelled fallback drop");
        require(!world.loadedEntityList.contains(rejectedMealDrop), "cancelled drop never entered world");
        require(!maid.isUsingItem() && eatEvents == beforeEvents, "rejected return did not consume food");
        require(
            ItemStack.areItemStacksEqual(portion, inventory.getStackInSlot(usedHand)),
            "cancelled food return keeps full portion and NBT in hand");
        require(count(inventory, Items.bread) == 1, "cancelled food return conserves one portion");
        if (originalInHand) {
            require(inventory.getStackInSlot(0) == sword, "unrelated main hand remains intact");
            require(
                count(inventory, Items.stick) == 64
                    && inventory.getStackInSlot(MaidInventory.EQUIPMENT_SLOTS).stackSize == 64,
                "original offhand stays safely parked when drop is cancelled");
        }
        meal.reset();
        require(count(inventory, Items.bread) == 1, "repeat reset cannot duplicate or discard rejected food");
        NBTTagCompound saved = new NBTTagCompound();
        maid.writeToNBT(saved);
        EntityMaid restored = maid();
        restored.readFromNBT(saved);
        require(
            ItemStack.areItemStacksEqual(
                portion,
                restored.getMaidInventory()
                    .getStackInSlot(usedHand)),
            "rejected portion survives entity NBT reload");
        require(
            !originalInHand || count(restored.getMaidInventory(), Items.stick) == 64,
            "parked original survives entity NBT reload");
        world.setBlockToAir(32, 80, 32);
    }

    private void soupAndFoodEffects() {
        EntityMaid maid = maid();
        MaidHomeMeal meal = new MaidHomeMeal(maid);
        InventoryBasic soup = food(Items.mushroom_stew, 1);
        require(meal.start(soup, 0), "start soup");
        finish(maid);
        meal.reset();
        require(
            count(maid.getMaidInventory(), Items.bowl) == 1 && soup.getStackInSlot(0) == null,
            "one soup yields one bowl");
        EntityMaid golden = maid();
        MaidHomeMeal goldenMeal = new MaidHomeMeal(golden);
        InventoryBasic apples = food(Items.golden_apple, 1);
        require(goldenMeal.start(apples, 0), "start golden apple");
        require(!golden.isPotionActive(Potion.regeneration), "no food effect at start");
        finish(golden);
        goldenMeal.reset();
        require(
            golden.isPotionActive(Potion.regeneration) && golden.getAbsorptionAmount() >= 4.0F,
            "retain golden apple effects");
        EntityMaid drinking = maid();
        drinking.setHealth(drinking.getMaxHealth() - 10.0F);
        float health = drinking.getHealth();
        drinking.getMaidInventory()
            .setInventorySlotContents(1, new ItemStack(Items.potionitem, 1, 8197));
        require(drinking.startUsingItem(1, 0), "generic potion regression starts");
        finish(drinking);
        require(
            drinking.getHealth() > health && count(drinking.getMaidInventory(), Items.glass_bottle) == 1,
            "retain potion completion/container");
    }

    private void customMealCallbacks() {
        EntityMaid maid = maid();
        MaidHomeMeal meal = new MaidHomeMeal(maid);
        InventoryBasic table = food(Items.paper, 2);
        int previous = customCompletions;
        require(meal.start(table, 0), "custom timed home meal starts");
        for (int tick = 1; tick < 8; tick++) {
            maid.onUpdate();
            require(meal.isActive() && customCompletions == previous, "custom timer tick " + tick);
        }
        maid.onUpdate();
        meal.reset();
        require(
            customCompletions == previous + 1 && table.getStackInSlot(0).stackSize == 1 && maid.getHeldItem() == null,
            "custom completion consumes exactly once");
        EntityMaid instant = maid();
        InventoryBasic books = food(Items.book, 2);
        require(new MaidHomeMeal(instant).start(books, 0), "custom immediate meal remains supported");
        require(
            !instant.isUsingItem() && instant.getHeldItem() == null
                && books.getStackInSlot(0).stackSize == 1
                && !instant.canTakeHomeMeal(),
            "immediate meal conserves items and starts home cooldown");
    }

    private void randomSelection() {
        Set<Item> selected = new HashSet<Item>();
        for (int seed = 0; seed < 32; seed++) {
            EntityMaid maid = maid();
            maid.getRNG()
                .setSeed(seed);
            InventoryBasic table = food(Items.bread, 2);
            table.setInventorySlotContents(1, new ItemStack(Items.apple, 2));
            table.setInventorySlotContents(2, new ItemStack(Items.carrot, 2));
            MaidHomeMeal meal = new MaidHomeMeal(maid);
            require(meal.start(table, 0), "random meal starts " + seed);
            selected.add(
                maid.getHeldItem()
                    .getItem());
            meal.reset();
            require(
                table.getStackInSlot(0).stackSize == 2 && table.getStackInSlot(1).stackSize == 2
                    && table.getStackInSlot(2).stackSize == 2,
                "random cancellation conserves " + seed);
        }
        require(selected.size() == 3, "random selection reaches every candidate");
    }

    private void cabinetGoal() {
        world.setBlock(32, 80, 32, ModBlocks.SNACK_CABINET);
        TileEntitySnackCabinet cabinet = (TileEntitySnackCabinet) world.getTileEntity(32, 80, 32);
        cabinet.setInventorySlotContents(0, new ItemStack(Items.bread, 2));
        EntityMaid maid = maid();
        maid.setTamed(true);
        maid.setHealth(maid.getMaxHealth() - 10.0F);
        maid.getBrain()
            .tick();
        EntityAIMaidHome goal = new EntityAIMaidHome(maid);
        require(goal.shouldExecute(), "cabinet AI locates food");
        goal.startExecuting();
        goal.updateTask();
        require(maid.isUsingItem() && goal.continueExecuting(), "cabinet goal holds during real item use");
        finish(maid);
        require(!goal.continueExecuting(), "cabinet goal ends after completion");
        goal.resetTask();
        require(
            maid.getHeldItem() == null && cabinet.getStackInSlot(0).stackSize == 1,
            "cabinet AI restores empty hand after one meal");
        world.setBlockToAir(32, 80, 32);
    }

    private void picnicGoalAndInterruption() {
        world.setBlock(32, 80, 32, ModBlocks.PICNIC_MAT, 8, 3);
        TileEntityPicnicMat mat = (TileEntityPicnicMat) world.getTileEntity(32, 80, 32);
        mat.setCenterPos(32, 80, 32);
        mat.setInventorySlotContents(TileEntityPicnicMat.FIRST_FOOD_SLOT, new ItemStack(Items.bread, 2));
        EntityMaid maid = maid();
        maid.setTamed(true);
        maid.getBrain()
            .tick();
        EntityAIMaidHome goal = new EntityAIMaidHome(maid);
        require(goal.shouldExecute(), "picnic AI locates table at idle");
        goal.startExecuting();
        goal.updateTask();
        require(maid.ridingEntity instanceof EntitySit && maid.isUsingItem(), "picnic sits and holds meal");
        maid.getBrain()
            .tick();
        require(goal.continueExecuting(), "mounted idle activity keeps picnic meal active");
        maid.hurtTime = 5;
        require(!goal.continueExecuting(), "injury interrupts picnic");
        goal.resetTask();
        require(
            !maid.isUsingItem() && maid.getHeldItem() == null
                && mat.getStackInSlot(TileEntityPicnicMat.FIRST_FOOD_SLOT).stackSize == 2,
            "interrupted picnic returns uneaten food");
        if (maid.ridingEntity != null) {
            maid.ridingEntity.setDead();
        }
        world.setBlockToAir(32, 80, 32);
    }

    private void emptyPicnicGoalAndRetry() {
        world.setBlock(32, 80, 32, ModBlocks.SNACK_CABINET);
        EntityMaid hungry = maid();
        hungry.setTamed(true);
        hungry.setHealth(hungry.getMaxHealth() - 10.0F);
        hungry.getBrain()
            .tick();
        require(!new EntityAIMaidHome(hungry).shouldExecute(), "empty cabinet is not a healing target");
        world.setBlockToAir(32, 80, 32);

        world.setBlock(32, 80, 32, ModBlocks.PICNIC_MAT, 8, 3);
        TileEntityPicnicMat mat = (TileEntityPicnicMat) world.getTileEntity(32, 80, 32);
        mat.setCenterPos(32, 80, 32);
        EntityMaid maid = maid();
        maid.setTamed(true);
        ItemStack sword = new ItemStack(Items.iron_sword);
        ItemStack original = tagged(Items.stick, 3);
        maid.getMaidInventory()
            .setInventorySlotContents(0, sword);
        maid.getMaidInventory()
            .setInventorySlotContents(1, original);
        maid.getBrain()
            .tick();
        EntityAIMaidHome goal = new EntityAIMaidHome(maid);
        require(goal.shouldExecute(), "empty picnic mat can be selected by the real goal");
        goal.startExecuting();
        goal.updateTask();
        require(maid.ridingEntity instanceof EntitySit && !maid.isUsingItem(), "empty picnic sits without item use");
        require(
            maid.getChatBubble()
                .endsWith("meal_is_empty"),
            "real picnic goal reports empty food");
        require(
            maid.getHeldItem() == sword && maid.getItemInHand(1) == original
                && count(maid.getMaidInventory(), Items.stick) == 3,
            "empty picnic does not move either original hand");
        require(!goal.continueExecuting(), "empty meal attempt finishes immediately");
        goal.resetTask();
        EntitySit seat = (EntitySit) maid.ridingEntity;
        for (int tick = 1; tick <= 101; tick++) {
            maid.ticksExisted = tick;
            seat.onUpdate();
        }
        require(seat.isDead && maid.ridingEntity == null, "empty picnic seat releases normally");
        mat.setInventorySlotContents(TileEntityPicnicMat.FIRST_FOOD_SLOT, new ItemStack(Items.bread, 2));
        for (int tick = 102; tick < 200; tick++) {
            maid.ticksExisted = tick;
            require(!goal.shouldExecute(), "failed meal retry stays throttled at tick " + tick);
        }
        maid.ticksExisted = 200;
        boolean retry = false;
        for (int check = 0; check < 5 && !retry; check++) {
            retry = goal.shouldExecute();
        }
        require(retry, "replenished picnic becomes selectable after the retry delay");
        goal.startExecuting();
        goal.updateTask();
        require(maid.isUsingItem(), "replenished picnic starts real timed item use");
        finish(maid);
        goal.resetTask();
        require(
            mat.getStackInSlot(TileEntityPicnicMat.FIRST_FOOD_SLOT).stackSize == 1
                && ItemStack.areItemStacksEqual(original, maid.getItemInHand(1))
                && maid.getHeldItem() == sword,
            "replenished picnic consumes once and restores original hands");
        if (maid.ridingEntity != null) {
            maid.ridingEntity.setDead();
        }
        world.setBlockToAir(32, 80, 32);
    }

    private void longPicnicGoal() {
        world.setBlock(32, 80, 32, ModBlocks.PICNIC_MAT, 8, 3);
        TileEntityPicnicMat mat = (TileEntityPicnicMat) world.getTileEntity(32, 80, 32);
        mat.setCenterPos(32, 80, 32);
        mat.setInventorySlotContents(TileEntityPicnicMat.FIRST_FOOD_SLOT, new ItemStack(LONG_MEAL, 2));
        EntityMaid maid = maid();
        maid.setTamed(true);
        maid.getMaidInventory()
            .setInventorySlotContents(0, new ItemStack(Items.iron_sword));
        ItemStack original = tagged(Items.stick, 3);
        maid.getMaidInventory()
            .setInventorySlotContents(1, original.copy());
        maid.getBrain()
            .tick();
        EntityAIMaidHome goal = new EntityAIMaidHome(maid);
        require(goal.shouldExecute(), "long picnic AI locates table");
        goal.startExecuting();
        goal.updateTask();
        require(maid.ridingEntity instanceof EntitySit && maid.isUsingItem(), "long picnic starts seated");
        EntitySit seat = (EntitySit) maid.ridingEntity;
        int events = eatEvents;
        for (int tick = 1; tick <= 160; tick++) {
            seat.onUpdate();
            require(maid.ridingEntity == seat && !seat.isDead, "long meal retains seat tick " + tick);
            require(goal.continueExecuting(), "long picnic goal remains active tick " + tick);
            maid.onUpdate();
            if (tick < 160) {
                require(maid.isUsingItem() && eatEvents == events, "no long meal completion at tick " + tick);
            }
        }
        require(!maid.isUsingItem() && eatEvents == events + 1, "long picnic completes at full duration");
        require(!goal.continueExecuting(), "long picnic goal stops after consumption");
        goal.resetTask();
        require(
            ItemStack.areItemStacksEqual(
                original,
                maid.getMaidInventory()
                    .getStackInSlot(1)),
            "long picnic restores original hand");
        require(mat.getStackInSlot(TileEntityPicnicMat.FIRST_FOOD_SLOT).stackSize == 1, "long picnic consumes once");
        seat.onUpdate();
        require(seat.isDead && maid.ridingEntity == null, "long meal seat releases after completion");
        world.setBlockToAir(32, 80, 32);
    }

    private static InventoryBasic food(Item food, int count) {
        InventoryBasic inventory = new InventoryBasic("home meal test", false, 9);
        inventory.setInventorySlotContents(0, new ItemStack(food, count));
        return inventory;
    }

    private static ItemStack tagged(Item item, int count) {
        ItemStack stack = new ItemStack(item, count);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("meal_restore", "preserve this tag");
        stack.setTagCompound(tag);
        return stack;
    }

    private void fill(MaidInventory inventory) {
        require(
            inventory.getAvailableMaxIndex() >= MaidInventory.EQUIPMENT_SLOTS + 2,
            "default backpack test capacity");
        for (int slot = MaidInventory.EQUIPMENT_SLOTS; slot < inventory.getAvailableMaxIndex(); slot++) {
            inventory.setInventorySlotContents(slot, new ItemStack(Blocks.cobblestone, 64));
        }
    }

    private void finish(EntityMaid maid) {
        for (int tick = 0; tick < 80 && maid.isUsingItem(); tick++) {
            maid.onUpdate();
        }
        require(!maid.isUsingItem(), "item use completes within duration bound");
    }

    private static int count(MaidInventory inventory, Item item) {
        int count = 0;
        for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack != null && stack.getItem() == item) {
                count += stack.stackSize;
            }
        }
        return count;
    }

    private void require(boolean value, String label) {
        checks++;
        if (!value) {
            throw new AssertionError(label);
        }
    }
}
