package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Method;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityBoat;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.api.bauble.IChestType;
import com.github.tartaricacid.touhoulittlemaid.api.entity.IMaidVehicle;
import com.github.tartaricacid.touhoulittlemaid.compat.storagedrawers.StorageDrawersCompat;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFollowOwnerVehicle;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.VehicleManager;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.inventory.chest.ChestManager;
import com.github.tartaricacid.touhoulittlemaid.item.ItemWirelessIO;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.util.WirelessIOHelper;

import cpw.mods.fml.common.Loader;

/** MIT. Optional real GTNH dependency checks; no simulated third-party implementation. */
final class MaidCompatibilitySmoke {

    static void run(WorldServer world, EntityPlayer player) throws Exception {
        extensionVehicles(world, player);
        if (Loader.isModLoaded("StorageDrawers")) drawers(world, player);
        if (Loader.isModLoaded("etfuturum")) boats(world, player);
        if (Loader.isModLoaded("EnderStorage")) enderStorage(world, player);
    }

    private static void enderStorage(WorldServer world, EntityPlayer player) throws Exception {
        Block block = (Block) Class.forName("codechicken.enderstorage.EnderStorage")
            .getField("blockEnderChest")
            .get(null);
        world.setBlock(36, 80, 38, block, 0, 3);
        world.setBlock(37, 80, 38, block, 0, 3);
        TileEntity first = world.getTileEntity(36, 80, 38);
        TileEntity second = world.getTileEntity(37, 80, 38);
        first.getClass()
            .getMethod("setFreq", int.class)
            .invoke(first, 123);
        second.getClass()
            .getMethod("setFreq", int.class)
            .invoke(second, 123);
        IInventory shared = ChestManager.INSTANCE.getInventoryIdentity((IInventory) first);
        require(
            shared != first && shared == ChestManager.INSTANCE.getInventoryIdentity((IInventory) second),
            "real shared EnderStorage frequency");
        EntityMaid maid = new EntityMaid(world);
        maid.setMaidOwner(player);
        maid.setPosition(36, 80, 37);
        maid.ticksExisted = 100;
        ItemStack link = new ItemStack(ModItems.WIRELESS_IO);
        ItemWirelessIO.setBindingPos(link, first.xCoord, first.yCoord, first.zCoord);
        ItemWirelessIO.setFilterMode(link, true);
        ItemWirelessIO.setMode(link, true);
        ItemWirelessIO.setSlotConfig(link, (1L << ItemWirelessIO.SLOT_CONFIG_SIZE) - 2);
        maid.getBaubleInventory()
            .setInventorySlotContents(0, link);
        maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.EQUIPMENT_SLOTS, new ItemStack(Items.stick, 31));
        WirelessIOHelper.tick(maid);
        require(total(shared) == 31 && total(maid.getMaidInventory()) == 0, "shared-frequency export");
        ItemWirelessIO.setMode(link, false);
        java.lang.reflect.Constructor<?> guiConstructor = Class
            .forName("codechicken.enderstorage.storage.item.ContainerEnderItemStorage")
            .getConstructor(IInventory.class, shared.getClass(), boolean.class);
        Container remoteGui = (Container) guiConstructor
            .newInstance(player.inventory, ChestManager.INSTANCE.getInventoryIdentity((IInventory) second), false);
        try {
            WirelessIOHelper.tick(maid);
            require(
                total(shared) == 31 && total(maid.getMaidInventory()) == 0,
                "remote same-frequency chest pauses transfer");
        } finally {
            remoteGui.onContainerClosed(player);
        }
        shared.openInventory();
        try {
            WirelessIOHelper.tick(maid);
            require(total(shared) == 31, "native shared/pouch inventory viewer pauses transfer");
        } finally {
            shared.closeInventory();
        }
        WirelessIOHelper.tick(maid);
        require(total(shared) == 0 && total(maid.getMaidInventory()) == 31, "shared-frequency import resumes");
        second.getClass()
            .getMethod("setFreq", int.class)
            .invoke(second, 124);
        Container unrelatedGui = (Container) guiConstructor
            .newInstance(player.inventory, ChestManager.INSTANCE.getInventoryIdentity((IInventory) second), false);
        try {
            ItemWirelessIO.setMode(link, true);
            WirelessIOHelper.tick(maid);
            require(total(shared) == 31 && total(maid.getMaidInventory()) == 0, "unrelated frequency does not block");
        } finally {
            unrelatedGui.onContainerClosed(player);
            for (int slot = 0; slot < shared.getSizeInventory(); slot++) shared.setInventorySlotContents(slot, null);
            maid.setDead();
        }
        System.out
            .println("MAID_ENDER_STORAGE_PASS cases=6 remoteChest=true pouchIdentity=true separateFrequency=true");
    }

    static IMaidVehicle extensionVehicle() {
        return new IMaidVehicle() {

            public Entity getVehicle(Entity entity) {
                if (entity instanceof ProbeVehicle) return entity;
                return entity instanceof ProbeSeat ? ((ProbeSeat) entity).vehicle : null;
            }

            public boolean canAddMaid(Entity entity) {
                return ((ProbeVehicle) entity).seat.riddenByEntity == null;
            }

            public boolean addMaid(Entity entity, EntityMaid maid) {
                maid.mountEntity(((ProbeVehicle) entity).seat);
                return maid.ridingEntity == ((ProbeVehicle) entity).seat;
            }

            public boolean hasPlayerPassenger(Entity entity) {
                return entity.riddenByEntity instanceof EntityPlayer;
            }
        };
    }

    private static void extensionVehicles(WorldServer world, EntityPlayer player) {
        ProbeVehicle vehicle = new ProbeVehicle(world);
        vehicle.setPosition(32, 80, 32);
        EntityMaid maid = new EntityMaid(world);
        maid.setMaidOwner(player);
        maid.setPosition(32, 80, 32);
        maid.setRideable(true);
        player.mountEntity(vehicle);
        try {
            require(VehicleManager.INSTANCE.getVehicle(vehicle.seat) == vehicle, "extension discovery resolves seat");
            require(VehicleManager.INSTANCE.hasPlayerPassenger(vehicle.seat), "shared Brain passenger query");
            require(VehicleManager.INSTANCE.addMaid(vehicle, maid), "extension native boarding");
            EntityMaid extra = new EntityMaid(world);
            extra.setRideable(true);
            require(!VehicleManager.INSTANCE.addMaid(vehicle, extra), "extension full seat");
            maid.mountEntity(null);
            maid.setRideable(false);
            require(!VehicleManager.INSTANCE.addMaid(vehicle, maid), "ride toggle respected");
            require(
                VehicleManager.INSTANCE.getVehicle(new EntityBoat(world)) == null,
                "unadapted vanilla single-seat boat");
            vehicle.setDead();
            require(VehicleManager.INSTANCE.getVehicle(vehicle.seat) == null, "dead vehicle rejected");
            System.out.println("MAID_VEHICLE_EXTENSION_PASS cases=7 discovery=true nativeSeat=true");
        } finally {
            player.mountEntity(null);
            maid.mountEntity(null);
            maid.setDead();
            vehicle.seat.setDead();
            vehicle.setDead();
        }
    }

    private static final class ProbeVehicle extends EntityBoat {

        private final ProbeSeat seat;

        ProbeVehicle(World world) {
            super(world);
            seat = new ProbeSeat(world, this);
        }
    }

    private static final class ProbeSeat extends EntityBoat {

        private final Entity vehicle;

        ProbeSeat(World world, Entity vehicle) {
            super(world);
            this.vehicle = vehicle;
        }
    }

    private static void drawers(WorldServer world, EntityPlayer player) throws Exception {
        Class<?> blocks = Class.forName("com.jaquadro.minecraft.storagedrawers.core.ModBlocks");
        world.setBlock(
            33,
            80,
            38,
            (Block) blocks.getField("controller")
                .get(null));
        world.setBlock(
            34,
            80,
            38,
            (Block) blocks.getField("fullDrawers1")
                .get(null));
        world.setBlock(
            35,
            80,
            38,
            (Block) blocks.getField("controllerSlave")
                .get(null));
        TileEntity controller = world.getTileEntity(33, 80, 38);
        TileEntity drawer = world.getTileEntity(34, 80, 38);
        TileEntity slave = world.getTileEntity(35, 80, 38);
        drawer.getClass()
            .getMethod("setDrawerCount", int.class)
            .invoke(drawer, 1);
        drawer.getClass()
            .getMethod("setDirection", int.class)
            .invoke(drawer, 2);
        controller.getClass()
            .getMethod("updateCache")
            .invoke(controller);
        slave.getClass()
            .getMethod("bindController", int.class, int.class, int.class)
            .invoke(slave, 33, 80, 38);
        IChestType adapter = ChestManager.INSTANCE.find(controller);
        require(adapter instanceof StorageDrawersCompat, "actual Storage Drawers adapter");
        List<IInventory> parts = adapter.getInventoryParts(controller, (IInventory) controller);
        require(parts.contains(drawer), "controller exposes actual drawer identity");
        require(
            ChestManager.INSTANCE.find(slave)
                .getInventoryParts(slave, (IInventory) slave)
                .contains(drawer),
            "slave exposes drawer identity");
        EntityMaid maid = new EntityMaid(world);
        maid.setMaidOwner(player);
        maid.setPosition(33.5, 80, 37.5);
        maid.setMaidBackpackId("big_backpack");
        maid.ticksExisted = 100;
        Object data = drawer.getClass()
            .getMethod("getDrawer", int.class)
            .invoke(drawer, 0);
        Class<?> drawerApi = Class.forName("com.jaquadro.minecraft.storagedrawers.api.storage.IDrawer");
        Method stored = drawerApi.getMethod("getStoredItemCount");
        Container original = player.openContainer;
        boolean listed = world.playerEntities.contains(player);
        if (!listed) world.playerEntities.add(player);
        int cases = 0;
        try {
            for (TileEntity target : new TileEntity[] { controller, slave, drawer }) {
                ItemStack link = new ItemStack(ModItems.WIRELESS_IO);
                ItemWirelessIO.setBindingPos(link, target.xCoord, target.yCoord, target.zCoord);
                ItemWirelessIO.setFilterMode(link, true);
                ItemWirelessIO.setMode(link, true);
                ItemWirelessIO.setSlotConfig(link, (1L << ItemWirelessIO.SLOT_CONFIG_SIZE) - 2);
                maid.getBaubleInventory()
                    .setInventorySlotContents(0, link);
                maid.getMaidInventory()
                    .setInventorySlotContents(MaidInventory.EQUIPMENT_SLOTS, new ItemStack(Items.stick, 37));
                WirelessIOHelper.tick(maid);
                require(
                    ((Number) stored.invoke(data)).intValue() == 37 && total(maid.getMaidInventory()) == 0,
                    "real drawer export " + target.getClass()
                        .getSimpleName());
                ItemWirelessIO.setMode(link, false);
                WirelessIOHelper.tick(maid);
                require(
                    ((Number) stored.invoke(data)).intValue() == 0 && total(maid.getMaidInventory()) == 37,
                    "real drawer import");
                ItemWirelessIO.setMode(link, true);
                Container gui = (Container) Class
                    .forName("com.jaquadro.minecraft.storagedrawers.inventory.ContainerDrawers")
                    .getConstructor(
                        net.minecraft.entity.player.InventoryPlayer.class,
                        Class.forName("com.jaquadro.minecraft.storagedrawers.block.tile.TileEntityDrawers"))
                    .newInstance(player.inventory, drawer);
                player.openContainer = gui;
                boolean identity = false;
                for (Object value : gui.inventorySlots) {
                    IInventory viewed = ((Slot) value).inventory;
                    if (ChestManager.INSTANCE.getInventoryIdentity(viewed) == drawer) identity = true;
                }
                require(identity, "native drawer GUI wrappers resolve");
                WirelessIOHelper.tick(maid);
                require(
                    total(maid.getMaidInventory()) == 37 && ((Number) stored.invoke(data)).intValue() == 0,
                    "drawer GUI pauses controller/slave/direct transfer");
                player.openContainer = original;
                WirelessIOHelper.tick(maid);
                require(
                    total(maid.getMaidInventory()) == 0 && ((Number) stored.invoke(data)).intValue() == 37,
                    "closing drawer GUI resumes");
                ItemWirelessIO.setMode(link, false);
                WirelessIOHelper.tick(maid);
                maid.getMaidInventory()
                    .setInventorySlotContents(MaidInventory.EQUIPMENT_SLOTS, null);
                cases += 4;
            }
            drawer.invalidate();
            require(
                adapter.getInventoryParts(controller, (IInventory) controller)
                    .isEmpty(),
                "stale drawer cache pauses");
            drawer.validate();
            System.out.println(
                "MAID_STORAGE_DRAWERS_PASS cases=" + (cases + 1) + " controller=true slave=true nativeGui=true");
        } finally {
            player.openContainer = original;
            if (!listed) world.playerEntities.remove(player);
            maid.setDead();
        }
    }

    private static void boats(WorldServer world, EntityPlayer player) throws Exception {
        Class<?> boatType = Class.forName("ganymedes01.etfuturum.entities.EntityNewBoat");
        Class<?> seatType = Class.forName("ganymedes01.etfuturum.entities.EntityNewBoatSeat");
        Method board = boatType.getMethod("addToBoat", Entity.class);
        Entity boat = (Entity) boatType.getConstructor(World.class)
            .newInstance(world);
        boat.setPosition(32, 81, 38);
        require(world.spawnEntityInWorld(boat), "spawn real Et Futurum boat");
        // Native onUpdate creates the actual secondary seat on the server.
        boat.onUpdate();
        Entity seat = (Entity) boatType.getMethod("getSeat")
            .invoke(boat);
        require(seat != null && seatType.isInstance(seat), "native secondary seat");
        EntityMaid maid = new EntityMaid(world);
        maid.setMaidOwner(player);
        maid.setPosition(boat.posX, boat.posY, boat.posZ);
        maid.setRideable(true);
        EntityMaid extra = new EntityMaid(world);
        extra.setRideable(true);
        boolean listed = world.playerEntities.contains(player);
        if (!listed) world.playerEntities.add(player);
        try {
            board.invoke(boat, player);
            require(VehicleManager.INSTANCE.hasPlayerPassenger(boat), "driver is owner");
            EntityAIMaidFollowOwnerVehicle ai = new EntityAIMaidFollowOwnerVehicle(maid);
            maid.setPosition(boat.posX + 3.0D, boat.posY, boat.posZ);
            require(ai.shouldExecute(), "follow owner exact range approaches");
            ai.startExecuting();
            require(maid.ridingEntity == null, "exact range does not board");
            maid.setPosition(boat.posX + 2.9D, boat.posY, boat.posZ);
            require(ai.shouldExecute(), "follow owner inside range boards");
            ai.startExecuting();
            require(VehicleManager.INSTANCE.getVehicle(maid.ridingEntity) == boat, "maid in real secondary seat");
            require(
                !VehicleManager.INSTANCE.addMaid(boat, extra) && player.ridingEntity == boat,
                "full boat preserves passengers");
            player.mountEntity(null);
            maid.setPosition(boat.posX, boat.posY, boat.posZ);
            player.setPosition(boat.posX + 3.0D, boat.posY, boat.posZ);
            require(!ai.shouldExecute() && maid.ridingEntity != null, "exact range keeps maid aboard");
            player.setPosition(boat.posX + 2.9D, boat.posY, boat.posZ);
            require(ai.shouldExecute(), "owner dismount inside range detected");
            ai.startExecuting();
            require(maid.ridingEntity == null, "maid follows owner off boat");
            // Storage boats inherit the same class but intentionally have only one seat.
            Entity chestBoat = (Entity) Class.forName("ganymedes01.etfuturum.entities.EntityNewBoatWithChest")
                .getConstructor(World.class)
                .newInstance(world);
            require(
                !VehicleManager.INSTANCE.canAddMaid(chestBoat),
                "single-seat chest boat not treated as two-seat boat");
            chestBoat.setDead();
            System.out.println(
                "MAID_REAL_VEHICLE_PASS cases=10 secondarySeat=true full=true dismount=true "
                    + "rangeExact3=true rangeNear29=true chestBoat=true");
        } finally {
            player.mountEntity(null);
            maid.mountEntity(null);
            maid.setDead();
            extra.setDead();
            seat.setDead();
            boat.setDead();
            if (!listed) world.playerEntities.remove(player);
        }
    }

    private static int total(IInventory inventory) {
        int count = 0;
        for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack != null) count += stack.stackSize;
        }
        return count;
    }

    private static void require(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }
}
