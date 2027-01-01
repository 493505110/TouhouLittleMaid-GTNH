package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.stats.Achievement;
import net.minecraft.stats.StatBase;
import net.minecraft.stats.StatList;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.entity.player.PlayerDestroyItemEvent;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import com.github.tartaricacid.touhoulittlemaid.api.backpack.IMaidBackpack;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidTamedEvent;
import com.github.tartaricacid.touhoulittlemaid.capability.MaidNumCapability;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackManager;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackTank;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.registry.GameRegistry;
import io.netty.channel.embedded.EmbeddedChannel;

/** MIT. Shared synchronous native completion checks; lifecycle and runtime provenance belong to the host controller. */
public final class DedicatedNativeCompletionChecks implements AutoCloseable {

    private static final String PROBE_ID = "native_completion_smoke:stacked";
    private static final Item PROBE_ITEM = new Item().setMaxStackSize(16)
        .setUnlocalizedName("native_completion_smoke.stacked");
    private static final int X = 992;
    private static final int Y = 100;
    private static final int Z = 720;

    private final List<Entity> fixtures = new ArrayList<>();
    private final List<EmbeddedChannel> channels = new ArrayList<>();
    private WorldServer world;
    private TrackingPlayer player;
    private TrackingPlayer formerOwner;
    private EntityMaid activeMaid;
    private ItemStack activeStack;
    private EntityCow callbackTarget;
    private String label = "setup";
    private int checks;
    private int tamingCases;
    private int backpackCases;
    private int controlCases;
    private boolean observing;
    private int destroys;
    private boolean destroyedOriginal;
    private boolean destroyAfterAchievement;
    private int tameEvents;
    private int tameHeldCount;
    private boolean tameOriginalHeld;
    private int tameAcquisitions;
    private boolean tameNoPath;
    private boolean tameNoTarget;
    private boolean tameAchievement;
    private boolean tameConversion;
    private boolean callbackMutation;
    private int putEvents;
    private int takeEvents;
    private int destroysAtPut;
    private boolean originalHeldAtPut;
    private boolean putOriginal;
    private int putCount;
    private boolean originalHeldAtTake;
    private int takeCount;
    private Item rejectedReturn;
    private int rejectedReturns;
    private int acceptedReturns;

    private final String mode;
    private final IMaidBackpack probeBackpack = new ProbeBackpack();
    private boolean started;

    public DedicatedNativeCompletionChecks(String mode) {
        this.mode = mode;
    }

    public void registerItems() {
        GameRegistry.registerItem(PROBE_ITEM, "stacked_backpack");
    }

    public void registerBackpack() {
        BackpackManager.add(this.probeBackpack);
    }

    public void run(WorldServer world) {
        if (this.started) throw new IllegalStateException("native completion checks run only once");
        this.started = true;
        this.world = world;
        require(
            BackpackManager.find(PROBE_ID) == this.probeBackpack
                && BackpackManager.find(PROBE_ITEM) == this.probeBackpack,
            "native completion probe registered after production backpack initialization");
        int originalLimit = GeneralConfig.ownerMaxMaidNum;
        String originalTamingItem = GeneralConfig.maidTamedItem;
        MinecraftForge.EVENT_BUS.register(this);
        try {
            require(
                List.of("all", "taming", "taming-destroy", "backpack", "backpack-events", "backpack-hooks")
                    .contains(mode),
                "known mode");
            GeneralConfig.ownerMaxMaidNum = 16;
            GeneralConfig.maidTamedItem = "minecraft:bread";
            world.getGameRules()
                .setOrCreateGameRule("doMobSpawning", "false");
            for (int cx = (X - 3) >> 4; cx <= (X + 5) >> 4; cx++) {
                for (int cz = (Z - 3) >> 4; cz <= (Z + 5) >> 4; cz++) world.theChunkProviderServer.loadChunk(cx, cz);
            }
            for (int x = X - 3; x <= X + 5; x++) for (int z = Z - 3; z <= Z + 5; z++) {
                world.setBlock(x, Y - 1, z, Blocks.stone, 0, 2);
                for (int dy = 0; dy <= 2; dy++) world.setBlockToAir(x, Y + dy, z);
            }
            player = player("NativeComplete");
            formerOwner = player("PriorOwner");
            if (mode.equals("all") || mode.startsWith("taming")) {
                taming();
                tamingControls();
            }
            if (mode.equals("all") || mode.startsWith("backpack")) {
                backpacks();
                backpackControls();
                sneakInteractions();
            }
            System.out.println(
                "MAID_NATIVE_COMPLETION_PASS mode=" + mode
                    + " tamingCases="
                    + tamingCases
                    + " backpackCases="
                    + backpackCases
                    + " controls="
                    + controlCases
                    + " checks="
                    + checks
                    + " nativePlayerInteraction=true realDestroyEvents=true actualSocket=false");
        } finally {
            GeneralConfig.ownerMaxMaidNum = originalLimit;
            GeneralConfig.maidTamedItem = originalTamingItem;
        }
    }

    public String failureDetails() {
        return "mode=" + mode
            + " completedTaming="
            + tamingCases
            + " completedBackpacks="
            + backpackCases
            + " label="
            + label;
    }

    @Override
    public void close() {
        MinecraftForge.EVENT_BUS.unregister(this);
        observing = false;
        if (world != null) for (Entity entity : fixtures) {
            world.removeEntity(entity);
            entity.setDead();
        }
        fixtures.clear();
        for (EmbeddedChannel channel : channels) channel.finish();
        channels.clear();
    }

    @SubscribeEvent
    public void tamed(MaidTamedEvent event) {
        if (!observing || event.getMaid() != activeMaid || event.getPlayer() != player) return;
        tameEvents++;
        tameOriginalHeld = player.getHeldItem() == activeStack;
        tameHeldCount = activeStack.stackSize;
        tameAcquisitions = MaidNumCapability.get(player);
        tameNoPath = event.getMaid()
            .getNavigator()
            .noPath();
        tameNoTarget = event.getMaid()
            .getAttackTarget() == null;
        tameAchievement = player.func_147099_x()
            .hasAchievementUnlocked(achievement("tamed_maid"));
        tameConversion = event.isOwnerConversion();
        if (callbackMutation) event.getMaid()
            .setAttackTarget(callbackTarget);
    }

    @SubscribeEvent
    public void destroyed(PlayerDestroyItemEvent event) {
        if (!observing || event.entityPlayer != player) return;
        destroys++;
        destroyedOriginal &= event.original == activeStack && activeStack.stackSize == 0;
        String name = activeStack.getItem() == Items.cake || activeStack.getItem() == Items.bread
            || activeStack.getItem() == ModItems.OWNER_CONVERSION_TOOL ? "tamed_maid" : "maid_backpack";
        destroyAfterAchievement &= player.func_147099_x()
            .hasAchievementUnlocked(achievement(name));
    }

    @SubscribeEvent
    public void join(EntityJoinWorldEvent event) {
        if (event.world != world || rejectedReturn == null
            || !(event.entity instanceof EntityItem drop)
            || drop.getEntityItem()
                .getItem() != rejectedReturn)
            return;
        if (rejectReturn) {
            rejectedReturns++;
            event.setCanceled(true);
        } else {
            acceptedReturns++;
            fixtures.add(drop);
        }
    }

    private boolean rejectReturn;

    private void taming() {
        for (boolean creative : new boolean[] { false, true }) {
            tame(Items.cake, 1, false, creative);
            tame(Items.bread, 3, false, creative);
            tame(ModItems.OWNER_CONVERSION_TOOL, 1, true, creative);
        }
    }

    private void tame(Item item, int count, boolean conversion, boolean creative) {
        label = "taming conversion=" + conversion + " creative=" + creative + " count=" + count;
        resetPlayer(creative);
        MaidNumCapability.set(player, 4);
        player.func_147099_x()
            .func_150873_a(player, achievement("tamed_maid"), 0);
        EntityMaid maid = maid(conversion ? formerOwner : null);
        ItemStack held = tagged(item, count);
        player.inventory.setInventorySlotContents(0, held);
        NBTTagCompound originalTag = (NBTTagCompound) held.getTagCompound()
            .copy();
        callbackTarget = new EntityCow(world);
        callbackTarget.setPosition(X + 3.5D, Y, Z + 0.5D);
        maid.setAttackTarget(callbackTarget);
        check(maid.getAttackTarget() == callbackTarget, "starts with native attack target");
        check(
            maid.getNavigator()
                .setPath(
                    new PathEntity(new PathPoint[] { new PathPoint(X + 1, Y, Z), new PathPoint(X + 2, Y, Z) }),
                    1.0D),
            "native path accepts fixture nodes");
        check(
            !maid.getNavigator()
                .noPath(),
            "starts with native path");
        begin(maid, held);
        callbackMutation = !mode.equals("taming-destroy");
        try {
            check(player.interactWith(maid), "native taming interaction succeeds");
        } finally {
            observing = false;
        }
        check(tameEvents == 1, "one MaidTamedEvent");
        if (!mode.equals("taming-destroy")) {
            check(tameHeldCount == (creative ? count : count - 1), "MaidTamedEvent sees completed held count");
            check(tameOriginalHeld, "MaidTamedEvent sees original held reference before native completion");
            check(tameAcquisitions == (creative ? 4 : 5), "MaidTamedEvent sees completed acquisition count");
            check(tameNoPath && tameNoTarget, "MaidTamedEvent sees cleared navigation and target");
            check(tameAchievement, "MaidTamedEvent sees native achievement");
            check(tameConversion == conversion, "MaidTamedEvent conversion flag");
            check(maid.getAttackTarget() == callbackTarget, "MaidTamedEvent callback target survives completion");
        }
        int expectedDestroys = !creative && count == 1 ? 1 : 0;
        check(
            destroys == expectedDestroys,
            "native taming item-destroy event count expected=" + expectedDestroys + " actual=" + destroys);
        check(destroyedOriginal && destroyAfterAchievement, "destroy event carries source after completed taming");
        check(
            maid.isTamed() && player.getUniqueID()
                .toString()
                .equals(maid.func_152113_b()),
            "new ownership retained");
        check(MaidNumCapability.get(player) == (creative ? 4 : 5), "acquisition final count");
        verifyHeld(held, count, creative);
        check(originalTag.equals(held.getTagCompound()), "taming preserves item name and NBT");
        check(player.guiOpens == 0, "taming opens no GUI");
        finished("taming");
        tamingCases++;
    }

    private void tamingControls() {
        resetPlayer(false);
        MaidNumCapability.set(player, GeneralConfig.ownerMaxMaidNum);
        EntityMaid limited = maid(null);
        ItemStack cake = tagged(Items.cake, 1);
        player.inventory.setInventorySlotContents(0, cake);
        begin(limited, cake);
        try {
            check(!player.interactWith(limited), "survival acquisition limit rejects native interaction");
        } finally {
            observing = false;
        }
        check(
            !limited.isTamed() && player.getHeldItem() == cake && cake.stackSize == 1,
            "limit preserves ownership and material");
        check(tameEvents == 0 && destroys == 0, "limit emits no completed events");
        check(MaidNumCapability.get(player) == GeneralConfig.ownerMaxMaidNum, "limit preserves acquisition count");
        controlCases++;
        resetPlayer(false);
        EntityMaid wrong = maid(null);
        ItemStack stick = tagged(Items.stick, 2);
        player.inventory.setInventorySlotContents(0, stick);
        int before = player.limitMessages;
        begin(wrong, stick);
        try {
            check(!player.interactWith(wrong), "non-taming item declines native interaction");
        } finally {
            observing = false;
        }
        check(
            !wrong.isTamed() && stick.stackSize == 2 && tameEvents == 0 && destroys == 0,
            "wrong item preserves all state");
        check(player.limitMessages == before + 1, "limit feedback precedes item matching");
        controlCases++;
    }

    private void backpacks() {
        if (mode.equals("backpack-events")) {
            equip(PROBE_ITEM, 1, false);
            equip(PROBE_ITEM, 3, false);
            return;
        }
        if (mode.equals("backpack-hooks")) {
            equip(PROBE_ITEM, 3, false);
            return;
        }
        Item[] items = { ModItems.MAID_BACKPACK_SMALL, ModItems.MAID_BACKPACK_MIDDLE, ModItems.MAID_BACKPACK_BIG,
            ModItems.CRAFTING_TABLE_BACKPACK, ModItems.ENDER_CHEST_BACKPACK, ModItems.FURNACE_BACKPACK,
            ModItems.TANK_BACKPACK };
        // The old creative loss is an independent first negative baseline, before any survival event assertions.
        for (boolean creative : new boolean[] { true, false }) {
            for (Item item : items) equip(item, 1, creative);
            equip(PROBE_ITEM, 1, creative);
            equip(PROBE_ITEM, 3, creative);
        }
    }

    private void equip(Item item, int count, boolean creative) {
        IMaidBackpack backpack = BackpackManager.find(item);
        label = "backpack id=" + backpack.getId() + " creative=" + creative + " count=" + count;
        resetPlayer(creative);
        EntityMaid maid = maid(player);
        ItemStack held = tagged(item, count);
        if (item == ModItems.TANK_BACKPACK) {
            BackpackTank.writeToItem(held, new FluidStack(FluidRegistry.WATER, 2500));
            tag(held);
        }
        NBTTagCompound originalTag = (NBTTagCompound) held.getTagCompound()
            .copy();
        if (item == PROBE_ITEM) originalTag.setInteger("NativePutMutation", 101);
        player.inventory.setInventorySlotContents(0, held);
        player.func_147099_x()
            .func_150873_a(player, achievement("maid_backpack"), 0);
        begin(maid, held);
        try {
            check(player.interactWith(maid), "native backpack interaction succeeds");
        } finally {
            observing = false;
        }
        check(
            backpack.getId()
                .equals(maid.getMaidBackpackId()),
            "production backpack equipped");
        verifyHeld(held, count, creative);
        if (item == PROBE_ITEM) {
            check(putEvents == 1 && takeEvents == 0, "real extension put-on hook once");
            check(destroysAtPut == 0 && originalHeldAtPut, "put-on hook precedes native stack destruction");
            check(putOriginal && putCount == count - 1, "put-on hook sees actual original remainder");
            check(
                held.getTagCompound()
                    .getInteger("NativePutMutation") == 101,
                "put-on NBT edits reach original held stack");
        }
        check(originalTag.equals(held.getTagCompound()), "backpack input NBT and hook edits retained");
        check(destroys == (!creative && count == 1 ? 1 : 0), "native backpack destroy count");
        check(destroyedOriginal && destroyAfterAchievement, "backpack destroy event occurs after achievement");
        if (item == ModItems.TANK_BACKPACK) {
            FluidStack fluid = maid.getBackpackTank()
                .getFluid();
            check(
                fluid != null && fluid.getFluid() == FluidRegistry.WATER && fluid.amount == 2500,
                "tank loads exact source fluid");
        }
        check(player.guiOpens == 0, "successful equip opens no GUI");
        check(
            player.getUniqueID()
                .toString()
                .equals(maid.func_152113_b()),
            "backpack equip preserves ownership");
        check(
            player.getEntityData()
                .getLong("TLMBackpackItemReady") == world.getTotalWorldTime() + 20,
            "player cooldown established");
        finished("backpack");
        backpackCases++;
    }

    private void backpackControls() {
        for (boolean creative : new boolean[] { false, true }) {
            replaceTank(creative);
            replaceCustom(creative);
            rejectedReplacement(creative);
        }
        resetPlayer(false);
        EntityMaid stranger = maid(formerOwner);
        ItemStack bag = tagged(ModItems.MAID_BACKPACK_SMALL, 1);
        player.inventory.setInventorySlotContents(0, bag);
        begin(stranger, bag);
        try {
            check(!player.interactWith(stranger), "non-owner backpack equip declines");
        } finally {
            observing = false;
        }
        check(
            stranger.getMaidBackpackId()
                .isEmpty() && bag.stackSize == 1
                && destroys == 0,
            "non-owner state conserved");
        controlCases++;

        resetPlayer(false);
        EntityMaid first = maid(player);
        EntityMaid second = maid(player);
        ItemStack firstBag = tagged(ModItems.MAID_BACKPACK_SMALL, 1);
        player.inventory.setInventorySlotContents(0, firstBag);
        check(player.interactWith(first), "first cooldown setup equip");
        ItemStack secondBag = tagged(ModItems.MAID_BACKPACK_MIDDLE, 1);
        player.inventory.setInventorySlotContents(0, secondBag);
        check(player.interactWith(second), "cooldown falls back to owner GUI");
        check(
            second.getMaidBackpackId()
                .isEmpty() && player.getHeldItem() == secondBag
                && secondBag.stackSize == 1,
            "global player cooldown blocks second-maid equip without material loss");
        controlCases++;
    }

    private void sneakInteractions() {
        label = "sneak priority";
        resetPlayer(false);
        EntityMaid maid = maid(player);
        maid.setFavorability(64);
        var slots = maid.getBaubleInventory();
        slots.setInventorySlotContents(19, new ItemStack(ModItems.MUTE_BAUBLE));
        slots.setInventorySlotContents(20, new ItemStack(ModItems.MUTE_BAUBLE));
        maid.setFavorability(192);
        check(
            slots.getStackInSlot(19) != null && slots.getStackInSlot(20) == null,
            "level two keeps only unlocked slots");
        maid.setFavorability(64);
        check(slots.getStackInSlot(19) == null, "level one releases the second row");
        maid.setHomeMode(true);
        player.setSneaking(true);
        player.inventory.setInventorySlotContents(0, new ItemStack(ModItems.CAMERA));
        check(player.interactWith(maid) && maid.isSitting() && !maid.isDead, "sit before camera");
        maid.getBrain()
            .eraseMemory(MaidBrain.HOME_SCHEDULE_WALK);
        player.inventory.setInventorySlotContents(0, new ItemStack(ModItems.SERVANT_BELL));
        check(player.interactWith(maid) && !maid.isSitting() && player.guiOpens == 0, "stand before bell");
        check(
            maid.getBrain()
                .getMemory(MaidBrain.HOME_SCHEDULE_WALK)
                .isPresent(),
            "standing requests home");
        EntityMaid mount = maid(player);
        maid.mountEntity(mount);
        check(maid.ridingEntity == mount && player.interactWith(maid), "mounted sneak");
        check(maid.ridingEntity == null && !maid.isSitting() && player.guiOpens == 0, "dismount before bell or sit");
        player.inventory.setInventorySlotContents(0, new ItemStack(ModItems.KAPPA_COMPASS));
        maid.setScheduleConfigured(true);
        check(player.interactWith(maid) && !maid.isScheduleConfigured() && !maid.isSitting(), "compass exception");
        player.inventory.setInventorySlotContents(0, new ItemStack(ModItems.MAID_BACKPACK_SMALL));
        check(
            player.interactWith(maid) && !maid.isSitting() && "small_backpack".equals(maid.getMaidBackpackId()),
            "backpack before sit");
        resetPlayer(false);
    }

    private void replaceTank(boolean creative) {
        label = "tank replacement creative=" + creative;
        resetPlayer(creative);
        EntityMaid maid = maid(player);
        maid.setMaidBackpackId("tank_backpack");
        ItemStack stored = new ItemStack(ModItems.TANK_BACKPACK);
        BackpackTank.writeToItem(stored, new FluidStack(FluidRegistry.WATER, 3750));
        maid.getBackpackTank()
            .readFromItem(stored);
        ItemStack held = tagged(ModItems.MAID_BACKPACK_SMALL, 1);
        player.inventory.setInventorySlotContents(0, held);
        begin(maid, held);
        try {
            check(player.interactWith(maid), "native tank replacement succeeds");
        } finally {
            observing = false;
        }
        verifyHeld(held, 1, creative);
        check("small_backpack".equals(maid.getMaidBackpackId()), "tank replaced with requested bag");
        check(countInventory(ModItems.TANK_BACKPACK) == 1, "old tank body returns once");
        FluidStack returned = BackpackTank.getStoredFluid(findInventory(ModItems.TANK_BACKPACK));
        check(
            returned != null && returned.getFluid() == FluidRegistry.WATER && returned.amount == 3750,
            "return preserves exact fluid");
        check(
            maid.getBackpackTank()
                .getFluid() == null,
            "old tank runtime fluid clears");
        controlCases++;
    }

    private void rejectedReplacement(boolean creative) {
        label = "canceled return and retry creative=" + creative;
        resetPlayer(creative);
        EntityMaid maid = maid(player);
        maid.setMaidBackpackId("small_backpack");
        for (int i = 0; i < player.inventory.mainInventory.length; i++)
            player.inventory.setInventorySlotContents(i, new ItemStack(Items.stick, 64));
        ItemStack held = tagged(ModItems.MAID_BACKPACK_BIG, 1);
        player.inventory.setInventorySlotContents(0, held);
        rejectedReturn = ModItems.MAID_BACKPACK_SMALL;
        rejectedReturns = 0;
        acceptedReturns = 0;
        rejectReturn = true;
        begin(maid, held);
        try {
            check(player.interactWith(maid), "canceled return is handled");
            check(rejectedReturns == 1 && acceptedReturns == 0, "actual body drop was canceled once");
            check("small_backpack".equals(maid.getMaidBackpackId()), "canceled return retains equipped bag");
            check(
                player.getHeldItem() == held && held.stackSize == 1 && destroys == 0,
                "canceled return preserves input");
            check(
                !player.getEntityData()
                    .hasKey("TLMBackpackItemReady"),
                "canceled return sets no player cooldown");
            rejectReturn = false;
            check(player.interactWith(maid), "same native input retries immediately after canceled return");
            check(rejectedReturns == 1 && acceptedReturns == 1, "retry returns exactly one old body as actual drop");
            check("big_backpack".equals(maid.getMaidBackpackId()), "retry equips replacement");
            verifyHeld(held, 1, creative);
            check(destroys == (creative ? 0 : 1), "retry completes source once");
        } finally {
            observing = false;
            rejectReturn = false;
            rejectedReturn = null;
        }
        controlCases++;
    }

    private void replaceCustom(boolean creative) {
        label = "custom backpack replacement creative=" + creative;
        resetPlayer(creative);
        EntityMaid maid = maid(player);
        maid.setMaidBackpackId(PROBE_ID);
        ItemStack held = tagged(ModItems.MAID_BACKPACK_SMALL, 1);
        player.inventory.setInventorySlotContents(0, held);
        begin(maid, held);
        try {
            check(player.interactWith(maid), "native custom backpack replacement succeeds");
        } finally {
            observing = false;
        }
        check(takeEvents == 1 && putEvents == 0, "actual old extension take-off hook once");
        check(originalHeldAtTake && takeCount == 1, "take-off sees actual incoming stack before decrement");
        check(countInventory(PROBE_ITEM) == 1, "old custom backpack returns once");
        check("small_backpack".equals(maid.getMaidBackpackId()), "custom replaced with requested bag");
        verifyHeld(held, 1, creative);
        controlCases++;
    }

    private void begin(EntityMaid maid, ItemStack stack) {
        activeMaid = maid;
        activeStack = stack;
        observing = true;
        destroys = 0;
        destroyedOriginal = true;
        destroyAfterAchievement = true;
        tameEvents = 0;
        callbackMutation = false;
        putEvents = 0;
        takeEvents = 0;
        destroysAtPut = -1;
        originalHeldAtPut = false;
        putOriginal = false;
        putCount = -1;
        originalHeldAtTake = false;
        takeCount = -1;
    }

    private void resetPlayer(boolean creative) {
        observing = false;
        player.theItemInWorldManager
            .setGameType(creative ? WorldSettings.GameType.CREATIVE : WorldSettings.GameType.SURVIVAL);
        player.inventory.currentItem = 0;
        player.inventory.setItemStack(null);
        for (int i = 0; i < player.inventory.getSizeInventory(); i++)
            player.inventory.setInventorySlotContents(i, null);
        player.setSneaking(false);
        player.guiOpens = 0;
        player.getEntityData()
            .removeTag("TLMBackpackItemReady");
    }

    private EntityMaid maid(TrackingPlayer owner) {
        EntityMaid maid = new EntityMaid(world);
        maid.setPosition(X + 0.5D, Y, Z + 0.5D);
        maid.setNoAi(true);
        maid.setPickupEnabled(false);
        if (owner != null) maid.setMaidOwner(owner);
        check(world.spawnEntityInWorld(maid), "fixture maid joins native world");
        fixtures.add(maid);
        return maid;
    }

    private TrackingPlayer player(String name) {
        MinecraftServer server = MinecraftServer.getServer();
        TrackingPlayer result = new TrackingPlayer(
            server,
            world,
            new GameProfile(UUID.randomUUID(), name),
            new ItemInWorldManager(world));
        result.setPosition(X + 2.5D, Y, Z + 0.5D);
        NetworkManager network = new NetworkManager(false);
        result.playerNetServerHandler = new NetHandlerPlayServer(server, network, result) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        channels.add(new EmbeddedChannel(network));
        check(world.spawnEntityInWorld(result), "real fixture player resolves from world");
        fixtures.add(result);
        return result;
    }

    private static ItemStack tagged(Item item, int count) {
        ItemStack stack = new ItemStack(item, count);
        require(count <= stack.getMaxStackSize(), "valid gameplay stack size");
        tag(stack);
        return stack;
    }

    private static void tag(ItemStack stack) {
        if (!stack.hasTagCompound()) stack.setTagCompound(new NBTTagCompound());
        stack.getTagCompound()
            .setString("NativeCompletionProbe", "same-reference");
        stack.setStackDisplayName("Native Completion Source");
    }

    private void verifyHeld(ItemStack held, int count, boolean creative) {
        if (creative) check(
            player.getHeldItem() == held && held.stackSize == count,
            "native creative restores original held reference and count");
        else if (count == 1)
            check(player.getHeldItem() == null && held.stackSize == 0, "native survival destroys exhausted held stack");
        else check(
            player.getHeldItem() == held && held.stackSize == count - 1,
            "native survival retains original remainder");
    }

    private int countInventory(Item item) {
        int count = 0;
        for (ItemStack stack : player.inventory.mainInventory)
            if (stack != null && stack.getItem() == item) count += stack.stackSize;
        return count;
    }

    private ItemStack findInventory(Item item) {
        for (ItemStack stack : player.inventory.mainInventory)
            if (stack != null && stack.getItem() == item && stack.stackSize > 0) return stack;
        throw new AssertionError(label + ": expected returned item");
    }

    private static Achievement achievement(String name) {
        StatBase stat = StatList.func_151177_a("achievement.touhou_little_maid." + name);
        if (stat instanceof Achievement achievement) return achievement;
        throw new AssertionError("registered achievement: " + name);
    }

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(mode + "/" + label + ": " + message);
    }

    private void finished(String kind) {
        System.out.println("MAID_NATIVE_COMPLETION_CASE_PASS kind=" + kind + " " + label);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private final class ProbeBackpack implements IMaidBackpack {

        @Override
        public String getId() {
            return PROBE_ID;
        }

        @Override
        public Item getItem() {
            return PROBE_ITEM;
        }

        @Override
        public int getAvailableMaxContainerIndex() {
            return 21;
        }

        @Override
        public void onPutOn(ItemStack stack, EntityPlayer owner, EntityMaid maid) {
            if (!observing || maid != activeMaid || owner != player) return;
            putEvents++;
            destroysAtPut = destroys;
            originalHeldAtPut = owner.getHeldItem() == activeStack;
            putOriginal = stack == activeStack;
            putCount = stack.stackSize;
            stack.getTagCompound()
                .setInteger("NativePutMutation", 101);
        }

        @Override
        public void onTakeOff(ItemStack stack, EntityPlayer owner, EntityMaid maid) {
            if (observing && maid == activeMaid && owner == player) {
                takeEvents++;
                originalHeldAtTake = stack == activeStack && owner.getHeldItem() == activeStack;
                takeCount = stack.stackSize;
            }
        }
    }

    private static final class TrackingPlayer extends EntityPlayerMP {

        private int guiOpens;
        private int limitMessages;

        @Override
        public void addChatMessage(net.minecraft.util.IChatComponent message) {
            if (message instanceof net.minecraft.util.ChatComponentTranslation translated
                && "message.touhou_little_maid.owner_maid_num.can_not_add".equals(translated.getKey())) {
                limitMessages++;
            }
            super.addChatMessage(message);
        }

        private TrackingPlayer(MinecraftServer server, WorldServer world, GameProfile profile,
            ItemInWorldManager manager) {
            super(server, world, profile, manager);
        }

        @Override
        public void openGui(Object mod, int id, World world, int x, int y, int z) {
            guiOpens++;
        }
    }
}
