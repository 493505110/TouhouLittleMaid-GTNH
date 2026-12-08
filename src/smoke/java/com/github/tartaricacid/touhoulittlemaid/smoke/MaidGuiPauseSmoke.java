package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackFurnace;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidSchedule;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidContainer;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidGuiHandler;
import com.github.tartaricacid.touhoulittlemaid.task.TaskAttack;
import com.github.tartaricacid.touhoulittlemaid.task.TaskTorch;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.netty.channel.embedded.EmbeddedChannel;

/** MIT. Actual FML menu lifecycle and native production torch/Brain updates. */
@Mod(
    modid = "tlm_gui_pause_smoke",
    name = "Maid GUI pause smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidGuiPauseSmoke {

    private int ticks;
    private int checks;
    private boolean done;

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
                "MAID_GUI_PAUSE_PASS checks=" + checks
                    + " nativeFml=true brainSensors=true nativeTorch=true resume=true furnaceTicks=true sleepCloses=true actualSocket=false");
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

    private void verify() {
        MinecraftServer server = MinecraftServer.getServer();
        WorldServer world = server.worldServerForDimension(0);
        long oldTime = world.getWorldTime();
        int oldRange = GeneralConfig.maidWorkRange;
        EntityPlayerMP owner = new EntityPlayerMP(
            server,
            world,
            new GameProfile(UUID.randomUUID(), "GuiPauseOwner"),
            new ItemInWorldManager(world));
        owner.playerNetServerHandler = new NetHandlerPlayServer(server, new NetworkManager(false), owner) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        EmbeddedChannel channel = new EmbeddedChannel(owner.playerNetServerHandler.netManager);
        EntityMaid maid = new EntityMaid(world);
        try {
            GeneralConfig.maidWorkRange = 3;
            world.setWorldTime(18000L);
            world.skylightSubtracted = world.calculateSkylightSubtracted(1.0F);
            for (int cx = 3; cx <= 13; cx++)
                for (int cz = 3; cz <= 13; cz++) world.theChunkProviderServer.loadChunk(cx, cz);
            for (int x = 124; x <= 132; x++) for (int z = 124; z <= 132; z++) {
                world.setBlock(x, 79, z, Blocks.stone);
                for (int y = 80; y <= 83; y++) world.setBlockToAir(x, y, z);
            }
            owner.setPosition(127.5D, 80, 128.5D);
            check(world.spawnEntityInWorld(owner), "spawn actual menu owner");
            maid.setPosition(128.5D, 80, 128.5D);
            maid.setMaidOwner(owner);
            maid.setSchedule(MaidSchedule.ALL);
            maid.setHomeMode(true);
            maid.setPickupEnabled(false);
            maid.setMaidBackpackId("furnace_backpack");
            check(maid.setTask(TaskTorch.ID), "select registered torch task");
            maid.getMaidInventory()
                .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Blocks.torch, 16));
            maid.onGround = true;
            check(world.spawnEntityInWorld(maid), "spawn production maid");
            check(world.getBlockLightValue_do(128, 80, 128, false) < 9, "native night is dark enough to place torches");
            final int[] sensors = { 0 };
            maid.getBrain()
                .addSensor(1, entity -> ++sensors[0]);
            maid.getBrain()
                .tick();
            int beforeSensors = sensors[0];
            check(beforeSensors > 0, "Brain sensor is live before opening");
            new MaidContainer(owner.inventory, maid);
            check(!maid.isMaidGuiOpen(), "constructing an unused menu does not pause the maid");

            BackpackFurnace furnace = maid.getBackpackFurnace();
            furnace.setInventorySlotContents(0, new ItemStack(Blocks.iron_ore, 4));
            furnace.furnaceBurnTime = furnace.currentItemBurnTime = 400;
            check(owner.interactWith(maid), "ordinary owner interaction opens registered FML menu");
            int[] tabs = { MaidGuiHandler.MAIN, MaidGuiHandler.BACKPACK, MaidGuiHandler.BAUBLE,
                MaidGuiHandler.MAID_CONFIG, MaidGuiHandler.TASK_CONFIG };
            for (int tab : tabs) {
                Container previous = owner.openContainer;
                maid.openMaidGui(owner, tab);
                check(
                    owner.openContainer != previous && owner.openContainer.windowId > 0,
                    "FML replaces native window: " + tab);
                check(maid.isMaidGuiOpen(), "replacement retains open state: " + tab);
                advance(maid, 8);
                check(sensors[0] == beforeSensors, "Brain sensors paused while tab remains open: " + tab);
                check(torchCount(maid) == 16, "production torch goal consumes nothing during GUI: " + tab);
                check(countTorches(world) == 0, "production torch goal places nothing during GUI: " + tab);
            }
            check(
                furnace.furnaceCookTime == 40 && furnace.furnaceBurnTime == 360,
                "furnace still ticks during all open menus");
            maid.setTask(TaskAttack.ID);
            maid.openMaidGui(owner, MaidGuiHandler.TASK_CONFIG);
            advance(maid, 4);
            check(sensors[0] == beforeSensors && maid.isMaidGuiOpen(), "task-config rebuild keeps Brain paused");
            maid.setTask(TaskTorch.ID);
            owner.closeContainer();
            check(!maid.isMaidGuiOpen(), "native close resumes eligibility immediately");
            for (int i = 0; i < 300 && torchCount(maid) == 16; i++) advance(maid, 1);
            check(sensors[0] > beforeSensors, "Brain sensors resume after close");
            check(
                torchCount(maid) < 16 && countTorches(world) > 0,
                "registered torch goal naturally places and consumes after close");

            maid.openMaidGui(owner, MaidGuiHandler.MAID_CONFIG);
            EntitySit bed = new EntitySit(world);
            bed.setPosition(maid.posX, maid.posY, maid.posZ);
            bed.setJoyType(EntitySit.MAID_BED);
            check(world.spawnEntityInWorld(bed), "spawn native sleeping seat");
            try {
                maid.mountEntity(bed);
                check(
                    maid.isSleeping() && !owner.openContainer.canInteractWith(owner),
                    "sleep makes the existing container invalid");
                owner.onUpdate();
                check(
                    owner.openContainer == owner.inventoryContainer && !maid.isMaidGuiOpen(),
                    "native player tick closes sleeping menu");
            } finally {
                maid.mountEntity(null);
                bed.setDead();
            }
            maid.openMaidGui(owner, MaidGuiHandler.MAID_CONFIG);
            check(maid.isMaidGuiOpen(), "waking permits another native menu");
            owner.setPosition(160.5D, 80, 128.5D);
            owner.onUpdate();
            check(
                owner.openContainer == owner.inventoryContainer && !maid.isMaidGuiOpen(),
                "native distance expiry releases pause");
        } finally {
            owner.closeContainer();
            maid.setDead();
            world.removePlayerEntityDangerously(owner);
            channel.finish();
            GeneralConfig.maidWorkRange = oldRange;
            world.setWorldTime(oldTime);
        }
    }

    private static int torchCount(EntityMaid maid) {
        ItemStack stack = maid.getMaidInventory()
            .getStackInSlot(MaidInventory.MAIN_HAND);
        return stack == null ? 0 : stack.stackSize;
    }

    private static int countTorches(WorldServer world) {
        int count = 0;
        for (int x = 124; x <= 132; x++) for (int z = 124; z <= 132; z++) for (int y = 80; y <= 82; y++) {
            if (world.getBlock(x, y, z) == Blocks.torch) ++count;
        }
        return count;
    }

    private static void advance(EntityMaid maid, int ticks) {
        for (int i = 0; i < ticks; i++) {
            // World owns this counter; direct entity updates must advance it just as World#updateEntity does.
            ++maid.ticksExisted;
            maid.onUpdate();
        }
    }

    private void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
        ++checks;
    }
}
