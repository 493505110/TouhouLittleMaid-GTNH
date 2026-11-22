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
    public float capacity;
    private int powerBitsLow;
    private int capacityBitsLow;
    public boolean overflow;

    public MaidBeaconContainer(TileEntityMaidBeacon beacon) {
        this.beacon = beacon;
        effect = beacon.getPotionIndex();
        power = beacon.getStoragePower();
        capacity = TileEntityMaidBeacon.getMaxStorage();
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
            float amount = Math.min(
                PowerCapability.get(player),
                Math.max(0, TileEntityMaidBeacon.getMaxStorage() - beacon.getStoragePower()));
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
            sendFloat(crafting, 3, beacon.getStoragePower());
            sendFloat(crafting, 5, TileEntityMaidBeacon.getMaxStorage());
            crafting.sendProgressBarUpdate(this, 2, beacon.isOverflowDelete() ? 1 : 0);
        }
    }

    // Forge 1.7.10 window properties carry signed shorts, including for float-backed settings.
    private void sendFloat(ICrafting crafting, int id, float value) {
        int bits = Float.floatToIntBits(value);
        crafting.sendProgressBarUpdate(this, id, bits & 0xFFFF);
        crafting.sendProgressBarUpdate(this, id + 1, bits >>> 16);
    }

    @Override
    public void updateProgressBar(int id, int value) {
        switch (id) {
            case 0 -> effect = value;
            case 3 -> powerBitsLow = value & 0xFFFF;
            case 4 -> power = Float.intBitsToFloat((value << 16) | powerBitsLow);
            case 5 -> capacityBitsLow = value & 0xFFFF;
            case 6 -> capacity = Float.intBitsToFloat((value << 16) | capacityBitsLow);
            case 2 -> overflow = value != 0;
            default -> {}
        }
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int slot) {
        return null;
    }
}
