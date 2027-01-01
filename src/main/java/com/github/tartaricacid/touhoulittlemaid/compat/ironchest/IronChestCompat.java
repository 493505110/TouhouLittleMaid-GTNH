package com.github.tartaricacid.touhoulittlemaid.compat.ironchest;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.tileentity.TileEntity;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.bauble.IChestType;
import com.github.tartaricacid.touhoulittlemaid.inventory.chest.ChestManager;

import cpw.mods.fml.common.Loader;

// PORT: upstream compat/ironchest/IronChestType — bind the 1.7.10 IronChest inventory without a hard dependency.
public final class IronChestCompat implements IChestType {

    private static final AtomicBoolean OPEN_COUNT_WARNING_LOGGED = new AtomicBoolean();

    private IronChestCompat() {}

    public static void register(ChestManager manager) {
        if (Api.CHEST_TYPE != null) {
            manager.add(new IronChestCompat());
        }
    }

    @Override
    public boolean isChest(TileEntity chest) {
        return chest != null && Api.CHEST_TYPE != null && Api.CHEST_TYPE.isInstance(chest);
    }

    @Override
    public boolean canOpenByPlayer(TileEntity chest, EntityPlayer player) {
        return isChest(chest) && chest instanceof IInventory inventory && inventory.isUseableByPlayer(player);
    }

    @Override
    public int getOpenCount(TileEntity chest) {
        if (!isChest(chest)) {
            return 0;
        }
        try {
            return ((Number) Api.GET_OPEN_COUNT.invoke(chest)).intValue();
        } catch (IllegalAccessException | InvocationTargetException exception) {
            if (OPEN_COUNT_WARNING_LOGGED.compareAndSet(false, true)) {
                TouhouLittleMaid.LOGGER.warn(
                    "Unable to read the Iron Chest viewer count; wireless IO will stay disabled for those chests",
                    exception);
            }
            return Integer.MAX_VALUE;
        }
    }

    private static final class Api {

        private static final Class<?> CHEST_TYPE;
        private static final Method GET_OPEN_COUNT;

        static {
            Class<?> chestType = null;
            Method getOpenCount = null;
            if (Loader.isModLoaded("IronChest")) {
                try {
                    chestType = Class.forName(
                        "cpw.mods.ironchest.TileEntityIronChest",
                        false,
                        IronChestCompat.class.getClassLoader());
                    getOpenCount = chestType.getMethod("getNumUsingPlayers");
                } catch (ReflectiveOperationException | LinkageError exception) {
                    TouhouLittleMaid.LOGGER.warn("Iron Chest wireless IO integration is unavailable", exception);
                    chestType = null;
                    getOpenCount = null;
                }
            }
            CHEST_TYPE = chestType;
            GET_OPEN_COUNT = getOpenCount;
        }
    }
}
