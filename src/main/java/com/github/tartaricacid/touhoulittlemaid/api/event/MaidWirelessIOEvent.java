package com.github.tartaricacid.touhoulittlemaid.api.event;

import net.minecraft.inventory.IInventory;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.eventhandler.Cancelable;
import cpw.mods.fml.common.eventhandler.Event;

/** PORT: upstream MaidWirelessIOEvent. Posted before either direction of a wireless transfer. */
@Cancelable
public class MaidWirelessIOEvent extends Event {

    private final EntityMaid maid;
    private final IInventory maidInv;
    private final IInventory chestInv;
    private final IInventory filterInv;
    private final boolean blacklist;
    private final boolean[] slotConfig;

    protected MaidWirelessIOEvent(EntityMaid maid, IInventory maidInv, IInventory chestInv, IInventory filterInv,
        boolean blacklist, boolean[] slotConfig) {
        this.maid = maid;
        this.maidInv = maidInv;
        this.chestInv = chestInv;
        this.filterInv = filterInv;
        this.blacklist = blacklist;
        this.slotConfig = slotConfig;
    }

    public EntityMaid getMaid() {
        return this.maid;
    }

    /** Live inventory ordered by available backpack slots, main hand, then offhand. */
    public IInventory getMaidInv() {
        return this.maidInv;
    }

    public IInventory getChestInv() {
        return this.chestInv;
    }

    /** A detached filter inventory. Edits apply to this transfer attempt. */
    public IInventory getFilterInv() {
        return this.filterInv;
    }

    public boolean isBlacklist() {
        return this.blacklist;
    }

    /** Mutable flags indexed by the maid inventory view. True excludes a slot for this transfer attempt. */
    public boolean[] getSlotConfig() {
        return this.slotConfig;
    }

    public static final class MaidToChest extends MaidWirelessIOEvent {

        public MaidToChest(EntityMaid maid, IInventory maidInv, IInventory chestInv, IInventory filterInv,
            boolean blacklist, boolean[] slotConfig) {
            super(maid, maidInv, chestInv, filterInv, blacklist, slotConfig);
        }
    }

    public static final class ChestToMaid extends MaidWirelessIOEvent {

        public ChestToMaid(EntityMaid maid, IInventory maidInv, IInventory chestInv, IInventory filterInv,
            boolean blacklist, boolean[] slotConfig) {
            super(maid, maidInv, chestInv, filterInv, blacklist, slotConfig);
        }
    }
}
