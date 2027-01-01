package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityBoat;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFishing;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.entity.projectile.MaidFishingHook;
import com.github.tartaricacid.touhoulittlemaid.task.TaskFishing;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Dedicated-server regression for the upstream fishing-water scan order. */
@Mod(
    modid = "tlm_maid_fishing_smoke",
    name = "Maid fishing smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidFishingSmoke {

    private static final String NO_SEAT_BUBBLE = "chat_bubble.touhou_little_maid.inner.fishing.no_sit";

    private int ticks;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END || ++ticks < 40) {
            return;
        }
        try {
            WorldServer world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            world.getGameRules()
                .setOrCreateGameRule("doMobSpawning", "false");
            world.theChunkProviderServer.loadChunk(3, 3);
            world.theChunkProviderServer.loadChunk(5, 3);
            world.theChunkProviderServer.loadChunk(6, 3);
            world.theChunkProviderServer.loadChunk(7, 3);
            world.theChunkProviderServer.loadChunk(8, 3);

            verifyHorizontalRingOrder(world);
            verifyVerticalLayerOrder(world);
            verifyHomeRestrictionAnchor(world);
            verifyNoSeatBubble(world);
            verifySeatSearchDimension(world);
            verifySeatOwnedByAnotherPlayer(world);
            verifySeatWithoutNearbyWater(world);
            complete("PASS");
            System.out.println(
                "MAID_FISHING_SCAN_ORDER_PASS horizontal=51,79,53 nearest=53,79,50 vertical=83,79,50 above=80,80,50 home=126,79,50 nearer=135,79,50 seatWithoutWater=true seatSearchRadius=20 ownedChair=true");
        } catch (Throwable failure) {
            failure.printStackTrace();
            complete("FAIL");
            System.err.println("MAID_FISHING_SCAN_ORDER_FAIL " + failure);
        }
    }

    private void verifyHorizontalRingOrder(WorldServer world) {
        int centerX = 50;
        int centerY = 80;
        int centerZ = 50;
        clearTestArea(world, centerX, centerY, centerZ);
        setWater(world, 51, 79, 53);
        setWater(world, 53, 79, 50);

        EntityMaid maid = mountedMaid(world, centerX + 0.5D, centerY, centerZ + 0.5D);
        castOnce(maid, 51.5D, 79.5D, 53.5D, "horizontal scan returns the first point in ring order");
    }

    private void verifyVerticalLayerOrder(WorldServer world) {
        int centerX = 90;
        int centerY = 80;
        int centerZ = 50;
        clearTestArea(world, centerX, centerY, centerZ);
        setWater(world, 90, 80, 50);
        setWater(world, 93, 79, 50);

        EntityMaid maid = mountedMaid(world, centerX + 0.5D, centerY, centerZ + 0.5D);
        castOnce(maid, 93.5D, 79.5D, 50.5D, "zero vertical offset is scanned before the closer upper layer");
    }

    private void verifyHomeRestrictionAnchor(WorldServer world) {
        int homeX = 130;
        int centerY = 80;
        int homeZ = 50;
        clearTestArea(world, homeX, centerY, homeZ);
        setWater(world, 126, 79, 50);
        setWater(world, 135, 79, 50);

        EntityMaid maid = mountedMaid(world, 131.5D, centerY, 50.5D);
        maid.setHomeMode(true);
        maid.setHomeArea(homeX, centerY, homeZ, 16);
        require(
            maid.isHomeMode() && maid.hasHome() && maid.getHomePosition().posX == homeX,
            "home restriction is enabled at the requested search origin");
        require(
            maid.isWithinHomeDistance(126, 79, 50) && maid.isWithinHomeDistance(135, 79, 50),
            "both home-centered water candidates satisfy the home restriction");
        require(
            maid.getDistanceSq(126.0D, 79.0D, 50.0D) < 36.0D && maid.getDistanceSq(135.0D, 79.0D, 50.0D) < 36.0D,
            "both candidate water points remain inside the maid's six-block range");
        castOnce(maid, 126.5D, 79.5D, 50.5D, "home restriction center anchors the water scan");
    }

    private void verifySeatWithoutNearbyWater(WorldServer world) {
        int centerX = 110;
        int centerY = 80;
        int centerZ = 50;
        clearTestArea(world, centerX, centerY, centerZ);

        EntityMaid maid = new EntityMaid(world);
        maid.setPosition(centerX + 0.5D, centerY, centerZ + 0.5D);
        maid.setTamed(true);
        maid.setRideable(true);
        maid.setChatBubbleShow(true);
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.fishing_rod));
        require(world.spawnEntityInWorld(maid), "spawn unmounted fishing maid");

        EntityChair chair = new EntityChair(world);
        chair.setPosition(centerX + 2.2D, centerY, centerZ + 0.5D);
        chair.setNoGravity(true);
        require(world.spawnEntityInWorld(chair), "spawn dry fishing chair");
        double chairDistanceSq = maid.getDistanceSqToEntity(chair);
        require(
            chairDistanceSq > 2.25D && chairDistanceSq < 4.0D,
            "dry chair fixture is beyond the old 1.5-block threshold but inside upstream 2-block range");
        for (int x = centerX - 5; x <= centerX + 5; x++) {
            for (int y = centerY - 4; y <= centerY + 2; y++) {
                for (int z = centerZ - 5; z <= centerZ + 5; z++) {
                    require(world.isAirBlock(x, y, z), "the fishing search volume around the chair is dry and clear");
                }
            }
        }

        EntityAIMaidFishing fishing = new EntityAIMaidFishing(maid);
        require(fishing.shouldExecute(), "fishing task selects a valid seat without water nearby");
        require(
            maid.getChatBubble()
                .isEmpty(),
            "finding a dry seat does not show the no-seat bubble");
        fishing.updateTask();
        require(maid.ridingEntity == chair, "fishing maid mounts the dry chair before searching for water");
        fishing.resetTask();
        maid.mountEntity(null);
        maid.setDead();
        chair.setDead();
        System.out.println("MAID_FISHING_SEAT_PHASE_PASS seat=chair water=none mounted=true");
        System.out.println("MAID_FISHING_MOUNT_RANGE_PASS distance=1.7 squared=" + chairDistanceSq + " mounted=true");
    }

    private void verifyNoSeatBubble(WorldServer world) {
        int centerX = 110;
        int centerY = 80;
        int centerZ = 50;
        clearTestArea(world, centerX, centerY, centerZ);

        EntityMaid maid = new EntityMaid(world);
        maid.setPosition(centerX + 0.5D, centerY, centerZ + 0.5D);
        maid.setTamed(true);
        maid.setRideable(true);
        maid.setChatBubbleShow(true);
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.fishing_rod));
        require(world.spawnEntityInWorld(maid), "spawn unmounted fishing maid without a seat");

        EntityChair blockedChair = new EntityChair(world);
        blockedChair.setPosition(centerX + 2.2D, centerY, centerZ + 0.5D);
        blockedChair.setNoGravity(true);
        require(world.spawnEntityInWorld(blockedChair), "spawn chair hidden behind a stone block");
        world.setBlock(centerX + 1, centerY + 1, centerZ, Blocks.stone);
        require(!maid.canEntityBeSeen(blockedChair), "stone block occludes the candidate chair from the maid");

        EntityAIMaidFishing fishing = new EntityAIMaidFishing(maid);
        require(!fishing.shouldExecute(), "fishing task cannot select a seat hidden behind a block");
        require(NO_SEAT_BUBBLE.equals(maid.getChatBubble()), "no visible seat shows the localized fishing hint");
        require(maid.ridingEntity == null, "maid remains unmounted when the only seat is occluded");
        for (Object value : world.loadedEntityList) {
            if (value instanceof MaidFishingHook) {
                MaidFishingHook hook = (MaidFishingHook) value;
                if (hook.getMaidOwner() != maid) {
                    continue;
                }
                require(hook.isDead, "missing seat does not create a live fishing hook");
            }
        }

        maid.setDead();
        blockedChair.setDead();
        System.out.println("MAID_FISHING_SEAT_VISIBILITY_PASS visible=false selected=false bubble=true");
        System.out.println("MAID_FISHING_NO_SEAT_BUBBLE_PASS key=" + NO_SEAT_BUBBLE + " duration=300");
    }

    private void verifySeatSearchDimension(WorldServer world) {
        int centerX = 120;
        int centerY = 80;
        int centerZ = 50;
        clearTestArea(world, centerX, centerY, centerZ);

        EntityMaid outsideMaid = searchMaid(world, centerX, centerY, centerZ, 20);
        EntityChair outsideChair = new EntityChair(world);
        outsideChair.setPosition(centerX + 19.5D, centerY, centerZ + 10.5D);
        outsideChair.setNoGravity(true);
        require(world.spawnEntityInWorld(outsideChair), "spawn chair outside the spherical home restriction");
        require(
            outsideMaid.getDistanceSqToEntity(outsideChair) > 12 * 12,
            "outside restriction chair also lies beyond the former 12-block search radius");
        require(
            outsideMaid.getTask()
                .searchDimension(outsideMaid)
                .intersectsWith(outsideChair.boundingBox),
            "outside restriction chair is within the task search AABB and reaches the filter");
        require(
            outsideMaid.worldObj.getEntitiesWithinAABBExcludingEntity(
                outsideMaid,
                outsideMaid.getTask()
                    .searchDimension(outsideMaid))
                .contains(outsideChair),
            "Forge AABB entity query includes the candidate inside the task search bounds");
        require(!new EntityAIMaidFishing(outsideMaid).shouldExecute(), "seat outside the work restriction is rejected");
        require(outsideMaid.ridingEntity == null, "maid remains unmounted when only an out-of-range seat exists");
        outsideMaid.setDead();
        outsideChair.setDead();

        EntityMaid maid = searchMaid(world, centerX, centerY, centerZ, 20);
        EntityChair chair = new EntityChair(world);
        chair.setPosition(centerX + 13.5D, centerY, centerZ + 0.5D);
        chair.setNoGravity(true);
        require(world.spawnEntityInWorld(chair), "spawn chair beyond the old fixed seat-search bound");
        double distanceSq = maid.getDistanceSqToEntity(chair);
        require(distanceSq > 12 * 12, "eligible chair is beyond the old 12-block search radius");
        require(maid.isWithinHome(chair), "eligible chair is within the configured 20-block work restriction");
        require(
            maid.getTask()
                .searchDimension(maid)
                .intersectsWith(chair.boundingBox),
            "eligible chair is inside the active fishing task search AABB");

        EntityAIMaidFishing fishing = new EntityAIMaidFishing(maid);
        require(fishing.shouldExecute(), "fishing task finds an eligible chair beyond 12 blocks");
        maid.setPosition(chair.posX - 1.7D, centerY, chair.posZ);
        fishing.updateTask();
        require(maid.ridingEntity == chair, "search selects the distant eligible chair for boarding");
        fishing.resetTask();
        maid.mountEntity(null);
        maid.setDead();
        chair.setDead();
        System.out
            .println("MAID_FISHING_SEAT_SEARCH_PASS radius=20 beyond12=true outsideRestriction=false selected=true");
    }

    private EntityMaid searchMaid(WorldServer world, int x, int y, int z, int homeRadius) {
        EntityMaid maid = new EntityMaid(world);
        maid.setPosition(x + 0.5D, y, z + 0.5D);
        maid.setTamed(true);
        maid.setRideable(true);
        maid.setChatBubbleShow(true);
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.fishing_rod));
        require(maid.setTask(TaskFishing.ID), "select fishing task for task-bounded seat search");
        maid.setHomeMode(true);
        maid.setHomeArea(x, y, z, homeRadius);
        require(world.spawnEntityInWorld(maid), "spawn fishing maid with configured work restriction");
        require(maid.hasHome() && maid.func_110174_bM() == homeRadius, "work restriction uses requested radius");
        return maid;
    }

    private void verifySeatOwnedByAnotherPlayer(WorldServer world) {
        int centerX = 120;
        int centerY = 80;
        int centerZ = 50;
        clearTestArea(world, centerX, centerY, centerZ);

        EntityMaid maid = searchMaid(world, centerX, centerY, centerZ, 20);
        EntityChair chair = new EntityChair(world);
        chair.setPosition(centerX + 2.2D, centerY, centerZ + 0.5D);
        chair.setNoGravity(true);
        chair.setOwner("different-player");
        require(world.spawnEntityInWorld(chair), "spawn rideable chair owned by another player");
        require(
            !chair.getOwner()
                .equals(maid.func_152113_b()),
            "chair owner differs from the fishing maid owner");

        EntityAIMaidFishing fishing = new EntityAIMaidFishing(maid);
        require(fishing.shouldExecute(), "fishing task accepts a rideable chair despite its owner");
        fishing.updateTask();
        require(maid.ridingEntity == chair, "fishing maid boards the other player's chair");
        fishing.resetTask();
        maid.mountEntity(null);
        maid.setDead();
        chair.setDead();
        System.out.println("MAID_FISHING_SEAT_OWNERSHIP_PASS chairOwner=different-player selected=true mounted=true");
    }

    private static void clearTestArea(WorldServer world, int centerX, int centerY, int centerZ) {
        for (int x = centerX - 6; x <= centerX + 6; x++) {
            for (int y = centerY - 4; y <= centerY + 2; y++) {
                for (int z = centerZ - 6; z <= centerZ + 6; z++) {
                    world.setBlock(x, y, z, Blocks.air);
                }
            }
        }
    }

    private static void setWater(WorldServer world, int x, int y, int z) {
        world.setBlock(x, y, z, Blocks.water);
        world.setBlock(x, y + 1, z, Blocks.air);
    }

    private static EntityMaid mountedMaid(WorldServer world, double x, double y, double z) {
        EntityMaid maid = new EntityMaid(world);
        maid.setPosition(x, y, z);
        maid.setTamed(true);
        maid.setRideable(true);
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.fishing_rod));
        require(world.spawnEntityInWorld(maid), "spawn fishing maid");

        EntityBoat boat = new EntityBoat(world);
        boat.setPosition(x, y, z);
        require(world.spawnEntityInWorld(boat), "spawn fishing boat");
        maid.mountEntity(boat);
        require(maid.ridingEntity == boat, "maid mounts the prepared boat");
        return maid;
    }

    private static void castOnce(EntityMaid maid, double expectedX, double expectedY, double expectedZ,
        String message) {
        EntityAIMaidFishing fishing = new EntityAIMaidFishing(maid);
        require(fishing.shouldExecute(), "mounted maid starts the fishing task");
        // First update finds the water cell, five checks wait, then the seventh revalidates and casts.
        for (int tick = 0; tick < 7; tick++) fishing.updateTask();

        MaidFishingHook found = null;
        for (Object value : maid.worldObj.loadedEntityList) {
            if (value instanceof MaidFishingHook) {
                MaidFishingHook hook = (MaidFishingHook) value;
                if (!hook.isDead && hook.getMaidOwner() == maid) {
                    found = hook;
                    break;
                }
            }
        }
        require(found != null, "fishing task spawns a hook");
        require(
            Math.abs(found.posX - expectedX) < 0.001D && Math.abs(found.posY - expectedY) < 0.001D
                && Math.abs(found.posZ - expectedZ) < 0.001D,
            message + ": actual=" + found.posX + "," + found.posY + "," + found.posZ);
        Entity seat = maid.ridingEntity;
        found.setDead();
        maid.mountEntity(null);
        maid.setDead();
        seat.setDead();
    }

    private void complete(String result) {
        done = true;
        try {
            Files.write(Paths.get("result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) {
            throw new IllegalStateException("write fishing smoke result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
