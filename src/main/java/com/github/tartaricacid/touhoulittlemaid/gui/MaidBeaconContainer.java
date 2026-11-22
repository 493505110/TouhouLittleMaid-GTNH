package com.github.tartaricacid.touhoulittlemaid.gui;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.ICrafting;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.capability.PowerCapability;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityMaidBeacon;

// PORT: upstream client/gui/block/MaidBeaconGui — vanilla enchant-button packets perform server-validated actions.
public class MaidBeaconContainer extends Container {

    public static final int STORE_ONE = 6;
    public static final int TAKE_ONE = 7;
    public static final int TOGGLE_OVERFLOW = 9;

    private final TileEntityMaidBeacon beacon;
    public int effect;
    public float power;
    public float playerPower;
    public boolean overflow;

    public MaidBeaconContainer(TileEntityMaidBeacon beacon) {
        this.beacon = beacon;
        effect = beacon.getPotionIndex();
        power = beacon.getStoragePower();
        overflow = beacon.isOverflowDelete();
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return !beacon.isInvalid() && player.worldObj == beacon.getWorldObj()
            && player.worldObj.getTileEntity(beacon.xCoord, beacon.yCoord, beacon.zCoord) == beacon
            && player.getDistanceSq(beacon.xCoord + 0.5D, beacon.yCoord + 0.5D, beacon.zCoord + 0.5D) <= 64;
    }

    @Override
    public boolean enchantItem(EntityPlayer player, int action) {
        if (!canInteractWith(player) || player.worldObj.isRemote) {
            return false;
        }
        if (action >= 0 && action <= 5) {
            int requestedEffect = action - 1;
            beacon.setPotionIndex(beacon.getPotionIndex() == requestedEffect ? -1 : requestedEffect);
        } else if (action == STORE_ONE || action == 8) {
            float available = PowerCapability.get(player);
            if (action == STORE_ONE && available < 1) {
                return false;
            }
            float amount = Math
                .min(action == STORE_ONE ? 1 : available, TileEntityMaidBeacon.MAX_STORAGE - beacon.getStoragePower());
            PowerCapability.min(player, amount);
            beacon.setStoragePower(beacon.getStoragePower() + amount);
        } else if (action == TAKE_ONE || action == 10) {
            float available = beacon.getStoragePower();
            if (action == TAKE_ONE && available < 1) {
                return false;
            }
            float amount = Math
                .min(action == TAKE_ONE ? 1 : available, PowerCapability.MAX_POWER - PowerCapability.get(player));
            PowerCapability.add(player, amount);
            beacon.setStoragePower(beacon.getStoragePower() - amount);
        } else if (action == TOGGLE_OVERFLOW) {
            beacon.setOverflowDelete(!beacon.isOverflowDelete());
        } else {
            return false;
        }
        detectAndSendChanges();
        return true;
    }

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        for (ICrafting crafting : crafters) {
            crafting.sendProgressBarUpdate(this, 0, beacon.getPotionIndex());
            crafting.sendProgressBarUpdate(this, 1, Math.round(beacon.getStoragePower() * 100));
            crafting.sendProgressBarUpdate(this, 2, beacon.isOverflowDelete() ? 1 : 0);
            if (crafting instanceof EntityPlayer player) {
                crafting.sendProgressBarUpdate(this, 3, Math.round(PowerCapability.get(player) * 100));
            }
        }
    }

    @Override
    public void updateProgressBar(int id, int value) {
        switch (id) {
            case 0 -> effect = value;
            case 1 -> power = value / 100.0F;
            case 2 -> overflow = value != 0;
            case 3 -> playerPower = value / 100.0F;
            default -> {}
        }
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int slot) {
        return null;
    }
}
