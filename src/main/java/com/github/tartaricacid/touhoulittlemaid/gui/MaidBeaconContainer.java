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
    public float maxStorage;
    public float hourlyCost;
    public boolean overflow;
    private int powerLowBits;
    private int capacityLowBits;
    private int hourlyCostLowBits;

    public MaidBeaconContainer(TileEntityMaidBeacon beacon) {
        this.beacon = beacon;
        effect = beacon.getPotionIndex();
        power = beacon.getStoragePower();
        maxStorage = beacon.getMaxStorage();
        hourlyCost = beacon.getEffectCost() * 900;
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
        } else if (action == STORE_ONE) {
            float available = PowerCapability.get(player);
            if (available < 1) {
                return false;
            }
            float amount = Math.min(1, beacon.getMaxStorage() - beacon.getStoragePower());
            if (amount <= 0) {
                return false;
            }
            PowerCapability.min(player, amount);
            beacon.setStoragePower(beacon.getStoragePower() + amount);
        } else if (action == TAKE_ONE) {
            float available = beacon.getStoragePower();
            if (available < 1) {
                return false;
            }
            float amount = Math.min(1, PowerCapability.MAX_POWER - PowerCapability.get(player));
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
            sendFloat(crafting, 4, beacon.getStoragePower());
            crafting.sendProgressBarUpdate(this, 2, beacon.isOverflowDelete() ? 1 : 0);
            if (crafting instanceof EntityPlayer player) {
                crafting.sendProgressBarUpdate(this, 3, Math.round(PowerCapability.get(player) * 100));
            }
            sendFloat(crafting, 6, beacon.getMaxStorage());
            sendFloat(crafting, 8, beacon.getEffectCost() * 900);
        }
    }

    private void sendFloat(ICrafting crafting, int firstId, float value) {
        int bits = Float.floatToIntBits(value);
        crafting.sendProgressBarUpdate(this, firstId, bits & 0xffff);
        crafting.sendProgressBarUpdate(this, firstId + 1, bits >>> 16);
    }

    @Override
    public void updateProgressBar(int id, int value) {
        switch (id) {
            case 0 -> effect = value;
            case 2 -> overflow = value != 0;
            case 3 -> playerPower = value / 100.0F;
            case 4 -> powerLowBits = value & 0xffff;
            case 5 -> power = Float.intBitsToFloat(value << 16 | powerLowBits);
            case 6 -> capacityLowBits = value & 0xffff;
            case 7 -> maxStorage = Float.intBitsToFloat(value << 16 | capacityLowBits);
            case 8 -> hourlyCostLowBits = value & 0xffff;
            case 9 -> hourlyCost = Float.intBitsToFloat(value << 16 | hourlyCostLowBits);
            default -> {}
        }
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int slot) {
        return null;
    }
}
