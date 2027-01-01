package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.edible.CakeEdible;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.gui.AttackTaskConfigContainer;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidConfigContainer;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidContainer;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidGuiHandler;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidTaskConfigContainer;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.network.MaidConfigMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidConfigMessageHandler;
import com.github.tartaricacid.touhoulittlemaid.network.MaidSoundPackMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidSoundPackMessageHandler;
import com.github.tartaricacid.touhoulittlemaid.network.MaidTaskMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidTaskMessageHandler;
import com.github.tartaricacid.touhoulittlemaid.network.MaidToggleTabMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidToggleTabMessageHandler;
import com.github.tartaricacid.touhoulittlemaid.network.SendNameTagMessage;
import com.github.tartaricacid.touhoulittlemaid.task.TaskAttack;
import com.github.tartaricacid.touhoulittlemaid.task.TaskIdle;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

/** MIT. Real server containers and the decoded production task-apply entry point. */
@Mod(
    modid = "tlm_task_page_smoke",
    name = "Maid task page smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidTaskPageSmoke {

    private int ticks;
    private boolean done;
    private int checks;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END || ++ticks < 40) return;
        String result = "FAIL";
        try {
            verify();
            result = "PASS";
            System.out.println(
                "MAID_TASK_PAGE_PASS checks=" + checks
                    + " nativeContainers=true decodedPacket=true directServerApply=true sleepGate=true openStopsPath=true");
        } catch (Throwable failure) {
            failure.printStackTrace();
        } finally {
            done = true;
            try {
                Files.write(Paths.get("result.txt"), result.getBytes(StandardCharsets.UTF_8));
            } catch (Exception failure) {
                throw new IllegalStateException(failure);
            }
            MinecraftServer.getServer()
                .initiateShutdown();
        }
    }

    private void verify() throws Exception {
        MinecraftServer server = MinecraftServer.getServer();
        WorldServer world = server.worldServerForDimension(0);
        world.theChunkProviderServer.loadChunk(2, 2);
        TrackingPlayer player = new TrackingPlayer(server, world);
        player.setPosition(33.5, 80, 33.5);
        player.playerNetServerHandler = new NetHandlerPlayServer(server, new NetworkManager(false), player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        check(world.spawnEntityInWorld(player), "spawn owner");
        EntityMaid maid = new EntityMaid(world);
        maid.setPosition(34.5, 80, 33.5);
        maid.setMaidOwner(player);
        maid.setSitting(true);
        check(world.spawnEntityInWorld(maid), "spawn maid");

        verifyOpenLifecycle(world, player, maid);
        Method flags = MaidConfigMessageHandler.class
            .getDeclaredMethod("apply", MaidConfigMessage.class, EntityPlayerMP.class);
        flags.setAccessible(true);
        PathEntity path = setPath(maid);
        for (int bit : new int[] { 2, 4, 2, 4 }) {
            byte next = (byte) (maid.getFlags() ^ bit);
            flags.invoke(new MaidConfigMessageHandler(), MaidConfigMessage.flags(maid.getEntityId(), next), player);
            check(
                maid.getFlags() == next && maid.getNavigator()
                    .getPath() == path,
                "toggle retains path " + bit);
        }
        maid.getNavigator()
            .clearPathEntity();
        CakeEdible cake = new CakeEdible();
        ItemStack stack = new ItemStack(Items.cake);
        int slot = MaidInventory.EQUIPMENT_SLOTS;
        maid.getMaidInventory()
            .setInventorySlotContents(slot, stack);
        world.setBlock(36, 79, 33, ModBlocks.SNACK_CABINET);
        world.getGameRules()
            .setOrCreateGameRule("mobGriefing", "true");
        check(cake.canPlaceAsFood(maid, stack, slot), "cake candidate");
        world.getGameRules()
            .setOrCreateGameRule("mobGriefing", "false");
        check(
            !cake.canPlaceAsFood(maid, stack, slot) && !cake.placeAsFood(maid, 36, 80, 33, stack, slot)
                && stack.stackSize == 1
                && world.isAirBlock(36, 80, 33),
            "rule changed before placement");
        world.getGameRules()
            .setOrCreateGameRule("mobGriefing", "true");
        check(
            cake.placeAsFood(maid, 36, 80, 33, stack, slot) && maid.getMaidInventory()
                .getStackInSlot(slot) == null,
            "cake placed once");

        Container main = new MaidContainer(player.inventory, maid);
        player.openContainer = main;
        apply(player, maid, TaskAttack.ID);
        check(TaskAttack.ID.equals(maid.getTaskId()), "main-page task applied");
        check(player.openContainer == main && player.opens == 0, "main page retained");
        java.lang.reflect.Field goals = EntityMaid.class.getDeclaredField("workGoals");
        goals.setAccessible(true);
        Object work = goals.get(maid);
        Object brain = maid.getBrain();
        MaidTaskConfigContainer config = new MaidTaskConfigContainer(player.inventory, maid);
        config.onContainerClosed(player);
        check(goals.get(maid) == work, "stale close leaves goals intact");
        player.openContainer = config;
        player.closeContainer();
        check(goals.get(maid) != work && maid.getBrain() == brain, "active close rebuilds work only");
        player.openContainer = main;
        apply(player, maid, "touhou_little_maid:missing_task");
        check(TaskIdle.ID.equals(maid.getTaskId()), "unknown task falls back to idle");
        apply(player, maid, TaskAttack.ID);

        Container settings = new MaidConfigContainer(player.inventory, maid);
        player.openContainer = settings;
        apply(player, maid, TaskIdle.ID);
        check(TaskIdle.ID.equals(maid.getTaskId()), "maid-config task applied");
        check(player.openContainer == settings && player.opens == 0, "maid config retained");

        player.openContainer = player.inventoryContainer;
        apply(player, maid, TaskAttack.ID);
        check(TaskAttack.ID.equals(maid.getTaskId()), "task applied after close");
        check(player.openContainer == player.inventoryContainer && player.opens == 0, "closed GUI stays closed");

        player.openContainer = new MaidTaskConfigContainer(player.inventory, maid);
        apply(player, maid, TaskAttack.ID);
        check(
            player.openContainer instanceof AttackTaskConfigContainer && player.opens == 1,
            "task config rebuilt for attack even on same-task selection");
        apply(player, maid, TaskIdle.ID);
        check(
            player.openContainer.getClass() == MaidTaskConfigContainer.class && player.opens == 2,
            "attack config replaced by default config");

        Container before = player.openContainer;
        apply(player, maid, "touhou_little_maid:missing_task");
        check(
            player.openContainer == before && player.opens == 2 && TaskIdle.ID.equals(maid.getTaskId()),
            "unknown task leaves task and page untouched");
        player.setPosition(60, 80, 33.5);
        apply(player, maid, TaskAttack.ID);
        check(
            player.openContainer == before && player.opens == 2 && TaskIdle.ID.equals(maid.getTaskId()),
            "out-of-range request rejected");
        Method voice = MaidSoundPackMessageHandler.class
            .getDeclaredMethod("apply", MaidSoundPackMessage.class, EntityPlayerMP.class);
        Method name = SendNameTagMessage.Handler.class
            .getDeclaredMethod("apply", SendNameTagMessage.class, EntityPlayerMP.class);
        voice.setAccessible(true);
        name.setAccessible(true);
        String initial = maid.getSoundPackId();
        String valid = new String(new char[64]).replace('\0', 'v');
        MaidSoundPackMessage pack = new MaidSoundPackMessage(maid.getEntityId(), valid);
        SendNameTagMessage rename = new SendNameTagMessage(maid.getEntityId(), "Shift", true);
        ItemStack tag = new ItemStack(Items.name_tag);
        player.inventory.setInventorySlotContents(player.inventory.currentItem, tag);
        voice.invoke(null, pack, player);
        name.invoke(null, rename, player);
        check(
            maid.getSoundPackId()
                .equals(initial) && !maid.hasCustomNameTag()
                && tag.stackSize == 1,
            "far edits refused");
        player.setPosition(maid.posX + 8, maid.posY, maid.posZ);
        for (String invalid : new String[] { "", "Upper", "bad/path", valid + "x" }) {
            voice.invoke(null, new MaidSoundPackMessage(maid.getEntityId(), invalid), player);
            check(
                maid.getSoundPackId()
                    .equals(initial),
                "reject invalid sound id");
        }
        voice.invoke(null, pack, player);
        name.invoke(null, rename, player);
        check(valid.equals(maid.getSoundPackId()) && "Shift".equals(maid.getCustomNameTag()), "eight block edits");
    }

    private void verifyOpenLifecycle(WorldServer world, TrackingPlayer player, EntityMaid maid) throws Exception {
        player.inventory.setInventorySlotContents(0, null);
        setPath(maid);
        check(player.interactWith(maid), "awake owner interaction handled");
        check(player.openContainer.getClass() == MaidContainer.class, "awake owner opens main page");
        check(
            maid.getNavigator()
                .noPath(),
            "owner interaction clears old path");
        check(player.pathWasClearOnOpen, "navigation stopped before opening the container");

        maid.setMaidBackpackId("furnace_backpack");
        int[] tabs = { MaidGuiHandler.MAIN, MaidGuiHandler.BACKPACK, MaidGuiHandler.BAUBLE, MaidGuiHandler.TASK_CONFIG,
            MaidGuiHandler.MAID_CONFIG };
        for (int tab : tabs) {
            int opens = player.opens;
            setPath(maid);
            openTab(player, maid, tab);
            check(player.opens == opens + 1, "awake tab opens: " + tab);
            check(
                maid.getNavigator()
                    .noPath(),
                "awake tab clears path: " + tab);
            if (tab == MaidGuiHandler.MAIN || tab == MaidGuiHandler.BACKPACK) {
                check(player.lastGuiId == MaidGuiHandler.BACKPACK, "main resolves equipped furnace provider");
                check(player.lastGuiType == Item.getIdFromItem(ModItems.FURNACE_BACKPACK), "backpack item id retained");
            }
        }
        check(player.pathWasClearOnOpen, "all tab containers open after clearing navigation");

        PathEntity rejectedPath = setPath(maid);
        int opens = player.opens;
        openTab(player, maid, 99);
        check(
            player.opens == opens && maid.getNavigator()
                .getPath() == rejectedPath,
            "invalid tab leaves navigation");

        EntitySit bed = new EntitySit(world);
        bed.setPosition(maid.posX, maid.posY, maid.posZ);
        bed.setJoyType(EntitySit.MAID_BED);
        check(world.spawnEntityInWorld(bed), "spawn native bed seat");
        maid.mountEntity(bed);
        check(maid.isSleeping(), "production bed seat reports sleeping");
        ItemStack stored = new ItemStack(Items.diamond, 3);
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.EQUIPMENT_SLOTS, stored);
        Container before = player.openContainer;
        PathEntity sleepingPath = setPath(maid);
        check(player.interactWith(maid), "sleeping owner interaction consumed");
        check(player.opens == opens && player.openContainer == before, "sleeping owner does not open a page");
        for (int tab : tabs) {
            openTab(player, maid, tab);
            check(player.opens == opens && player.openContainer == before, "sleeping tab does not open: " + tab);
        }
        maid.openMaidGui(player);
        check(player.opens == opens && player.openContainer == before, "direct sleeping entry does not open");
        Container sleepingTaskPage = new MaidTaskConfigContainer(player.inventory, maid);
        player.openContainer = sleepingTaskPage;
        apply(player, maid, TaskAttack.ID);
        check(TaskAttack.ID.equals(maid.getTaskId()), "sleeping task change still applies");
        check(
            player.opens == opens && player.openContainer == sleepingTaskPage,
            "sleeping task change does not rebuild its existing page");
        check(
            maid.getNavigator()
                .getPath() == sleepingPath,
            "rejected sleeping open leaves path intact");
        check(
            maid.getMaidInventory()
                .getStackInSlot(MaidInventory.EQUIPMENT_SLOTS) == stored && stored.stackSize == 3,
            "sleeping rejected interaction preserves inventory");

        player.setSneaking(true);
        check(player.interactWith(maid), "sleeping sneak interaction still handled");
        check(!maid.isSleeping() && maid.ridingEntity == null, "sneaking still dismounts the bed seat");
        player.setSneaking(false);
        setPath(maid);
        check(player.interactWith(maid), "awake again interaction handled");
        check(player.opens == opens + 1 && player.lastGuiId == MaidGuiHandler.BACKPACK, "awake backpack reopens");
        check(
            maid.getNavigator()
                .noPath(),
            "awake again opening stops path");
        bed.setDead();
        maid.setTask(TaskIdle.ID);
        maid.setMaidBackpackId("empty");
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.EQUIPMENT_SLOTS, null);
        player.openContainer = player.inventoryContainer;
        player.opens = 0;
    }

    private PathEntity setPath(EntityMaid maid) {
        PathEntity path = new PathEntity(new PathPoint[] { new PathPoint(35, 80, 33), new PathPoint(38, 80, 33) });
        check(
            maid.getNavigator()
                .setPath(path, 0.7D),
            "set unfinished native path");
        check(
            !maid.getNavigator()
                .noPath(),
            "path is active before interaction");
        return maid.getNavigator()
            .getPath();
    }

    private static void openTab(TrackingPlayer player, EntityMaid maid, int tab) throws Exception {
        ByteBuf buffer = Unpooled.buffer();
        try {
            new MaidToggleTabMessage(maid.getEntityId(), tab).toBytes(buffer);
            MaidToggleTabMessage decoded = new MaidToggleTabMessage();
            decoded.fromBytes(buffer);
            Method open = MaidToggleTabMessageHandler.class
                .getDeclaredMethod("openTab", MaidToggleTabMessage.class, EntityPlayerMP.class);
            open.setAccessible(true);
            open.invoke(null, decoded, player);
        } finally {
            buffer.release();
        }
    }

    private static void apply(TrackingPlayer player, EntityMaid maid, String task) throws Exception {
        ByteBuf buffer = Unpooled.buffer();
        try {
            new MaidTaskMessage(maid.getEntityId(), task).toBytes(buffer);
            MaidTaskMessage decoded = new MaidTaskMessage();
            decoded.fromBytes(buffer);
            Method apply = MaidTaskMessageHandler.class
                .getDeclaredMethod("apply", MaidTaskMessage.class, EntityPlayerMP.class);
            apply.setAccessible(true);
            apply.invoke(new MaidTaskMessageHandler(), decoded, player);
        } finally {
            buffer.release();
        }
    }

    private void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
        ++checks;
    }

    private static final class TrackingPlayer extends EntityPlayerMP {

        private int opens;
        private int lastGuiId;
        private int lastGuiType;
        private boolean pathWasClearOnOpen = true;

        private TrackingPlayer(MinecraftServer server, WorldServer world) {
            super(server, world, new GameProfile(UUID.randomUUID(), "TaskPageOwner"), new ItemInWorldManager(world));
        }

        @Override
        public void openGui(Object mod, int id, World world, int x, int y, int z) {
            ++opens;
            lastGuiId = id;
            lastGuiType = y;
            EntityMaid maid = (EntityMaid) world.getEntityByID(x);
            pathWasClearOnOpen &= maid.getNavigator()
                .noPath();
            openContainer = (Container) new MaidGuiHandler().getServerGuiElement(id, this, world, x, y, z);
            if (openContainer == null) throw new AssertionError("target page unavailable");
        }
    }
}
