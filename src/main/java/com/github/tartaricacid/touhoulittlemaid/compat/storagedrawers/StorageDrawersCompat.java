package com.github.tartaricacid.touhoulittlemaid.compat.storagedrawers;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.minecraft.inventory.IInventory;
import net.minecraft.tileentity.TileEntity;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.bauble.IChestType;
import com.github.tartaricacid.touhoulittlemaid.inventory.chest.ChestManager;

import cpw.mods.fml.common.Loader;

/** MIT. Storage Drawers 2.2.31 controller networks and their real GUI inventory identities. */
public final class StorageDrawersCompat implements IChestType {

    private final Class<?> controller;
    private final Class<?> slave;
    private final Class<?> drawers;
    private final Field storage;
    private final Field recordStorage;
    private final Field controllerCoord;
    private final Field coordX;
    private final Field coordY;
    private final Field coordZ;
    private final Map<Class<?>, MethodHandle> wrappers;

    private StorageDrawersCompat() throws ReflectiveOperationException {
        controller = type("block.tile.TileEntityController");
        slave = type("block.tile.TileEntitySlave");
        drawers = type("block.tile.TileEntityDrawers");
        storage = field(controller, "storage");
        recordStorage = field(type("block.tile.TileEntityController$StorageRecord"), "storage");
        controllerCoord = field(slave, "controllerCoord");
        Class<?> coord = type("block.tile.BlockCoord");
        coordX = field(coord, "x");
        coordY = field(coord, "y");
        coordZ = field(coord, "z");
        wrappers = Map.of(
            type("inventory.InventoryContainerProxy"),
            getter(type("inventory.InventoryContainerProxy"), "parent", IInventory.class),
            type("inventory.InventoryStorage"),
            getter(type("inventory.InventoryStorage"), "tile", drawers),
            type("inventory.InventoryUpgrade"),
            getter(type("inventory.InventoryUpgrade"), "tile", drawers));
    }

    public static void register(ChestManager manager) {
        if (Loader.isModLoaded("StorageDrawers")) {
            try {
                manager.add(new StorageDrawersCompat());
            } catch (ReflectiveOperationException | LinkageError exception) {
                throw new IllegalStateException("Unsupported Storage Drawers inventory API", exception);
            }
        }
    }

    @Override
    public boolean isChest(TileEntity chest) {
        return controller.isInstance(chest) || slave.isInstance(chest) || drawers.isInstance(chest);
    }

    @Override
    public List<IInventory> getInventoryParts(TileEntity chest, IInventory inventory) {
        try {
            List<IInventory> parts = new ArrayList<>();
            parts.add(inventory);
            TileEntity root = chest;
            if (slave.isInstance(chest)) {
                Object coord = controllerCoord.get(chest);
                if (coord == null || !chest.getWorldObj()
                    .blockExists(coordX.getInt(coord), coordY.getInt(coord), coordZ.getInt(coord))) {
                    return List.of();
                }
                root = chest.getWorldObj()
                    .getTileEntity(coordX.getInt(coord), coordY.getInt(coord), coordZ.getInt(coord));
                if (!controller.isInstance(root)) return List.of();
                parts.add((IInventory) root);
            }
            if (controller.isInstance(root)) {
                for (Object record : ((Map<?, ?>) storage.get(root)).values()) {
                    Object group = recordStorage.get(record);
                    // Cache entries that are only routing nodes have no inventory.
                    if (group == null) continue;
                    if (!(group instanceof TileEntity tile) || !(group instanceof IInventory part)
                        || tile.isInvalid()
                        || tile.getWorldObj() != chest.getWorldObj()
                        || !tile.getWorldObj()
                            .blockExists(tile.xCoord, tile.yCoord, tile.zCoord)
                        || tile.getWorldObj()
                            .getTileEntity(tile.xCoord, tile.yCoord, tile.zCoord) != tile) {
                        return List.of();
                    }
                    parts.add(part);
                }
            }
            return parts;
        } catch (ReflectiveOperationException exception) {
            TouhouLittleMaid.LOGGER.warn("Unable to resolve Storage Drawers network; pausing wireless IO", exception);
            return List.of();
        }
    }

    @Override
    public IInventory getInventoryIdentity(IInventory inventory) {
        try {
            for (int depth = 0; depth < 4; depth++) {
                MethodHandle parent = wrappers.get(inventory.getClass());
                if (parent == null) break;
                Object next = parent.invoke(inventory);
                if (!(next instanceof IInventory backing) || backing == inventory) break;
                inventory = backing;
            }
            return inventory;
        } catch (Throwable exception) {
            if (exception instanceof Error error) throw error;
            throw new IllegalStateException("Unable to resolve Storage Drawers GUI inventory", exception);
        }
    }

    private static Class<?> type(String name) throws ClassNotFoundException {
        return Class.forName(
            "com.jaquadro.minecraft.storagedrawers." + name,
            false,
            StorageDrawersCompat.class.getClassLoader());
    }

    private static Field field(Class<?> type, String name) throws NoSuchFieldException {
        Field result = type.getDeclaredField(name);
        result.setAccessible(true);
        return result;
    }

    private static MethodHandle getter(Class<?> type, String name, Class<?> result)
        throws ReflectiveOperationException {
        // InventoryStorage also declares a client RenderItem field. Enumerating its reflected
        // fields resolves that unrelated class on dedicated servers; resolve only our getter.
        return MethodHandles.privateLookupIn(type, MethodHandles.lookup())
            .findGetter(type, name, result);
    }
}
