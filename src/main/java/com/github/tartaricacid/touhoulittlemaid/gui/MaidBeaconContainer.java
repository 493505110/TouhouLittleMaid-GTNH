package com.github.tartaricacid.touhoulittlemaid.gui;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.ICrafting;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.capability.PowerCapability;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityMaidBeacon;

// PORT: upstream MaidBeaconContainer -- vanilla enchant-button packets perform server-validated actions.
public class MaidBeaconContainer extends Container {

    private final TileEntityMaidBeacon beacon;
    public int effect;
    public float power;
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
            beacon.setPotionIndex(action - 1);
        } else if (action == 6 || action == 8) {
            float amount = Math
                .min(PowerCapability.get(player), TileEntityMaidBeacon.MAX_STORAGE - beacon.getStoragePower());
            if (action == 6) {
                amount = Math.min(amount, 1);
            }
            PowerCapability.min(player, amount);
            beacon.setStoragePower(beacon.getStoragePower() + amount);
        } else if (action == 7 || action == 10) {
            float amount = Math.min(beacon.getStoragePower(), 5 - PowerCapability.get(player));
            if (action == 7) {
                amount = Math.min(amount, 1);
            }
            PowerCapability.add(player, amount);
            beacon.setStoragePower(beacon.getStoragePower() - amount);
        } else if (action == 9) {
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
        for (Object listener : crafters) {
            ICrafting crafting = (ICrafting) listener;
            crafting.sendProgressBarUpdate(this, 0, beacon.getPotionIndex());
            crafting.sendProgressBarUpdate(this, 1, Math.round(beacon.getStoragePower() * 100));
            crafting.sendProgressBarUpdate(this, 2, beacon.isOverflowDelete() ? 1 : 0);
        }
    }

    @Override
    public void updateProgressBar(int id, int value) {
        switch (id) {
            case 0 -> effect = value;
            case 1 -> power = value / 100.0F;
            case 2 -> overflow = value != 0;
            default -> {}
        }
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int slot) {
        return null;
    }
}
