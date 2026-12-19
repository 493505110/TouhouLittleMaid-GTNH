package com.github.tartaricacid.touhoulittlemaid.gui;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.ICrafting;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryCraftResult;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.inventory.Slot;
import net.minecraft.inventory.SlotCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.FurnaceRecipes;

import com.github.tartaricacid.touhoulittlemaid.api.backpack.IBackpackData;
import com.github.tartaricacid.touhoulittlemaid.api.backpack.IMaidBackpack;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackFurnace;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackTank;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.util.PlayerItemReturn;

// PORT: upstream inventory/container/backpack — 1.7.10 shares the maid layout and vanilla slots.
public class MaidBackpackContainer extends MaidContainer {

    private final String backpackId;
    private final int storageEnd;
    private final InventoryCrafting grid;
    private final IInventory result;
    private final BackpackFurnace furnace;
    private final IBackpackData customData;
    private final int[] customFields;
    private static final int CUSTOM_FIELD_OFFSET = 16;
    private int flame;
    private int cooking;

    public MaidBackpackContainer(InventoryPlayer player, EntityMaid maid, IMaidBackpack backpack) {
        super(player, maid);
        this.backpackId = backpack.getId();
        this.customData = maid.getBackpackData();
        this.customFields = new int[customData == null ? 0 : Math.max(0, Math.min(256, customData.getFieldCount()))];
        boolean ender = "ender_chest_backpack".equals(backpackId);
        int size = ender ? player.player.getInventoryEnderChest()
            .getSizeInventory() : backpack.getAvailableMaxContainerIndex() - MaidInventory.EQUIPMENT_SLOTS - 6;
        IInventory storage = ender ? player.player.getInventoryEnderChest() : maid.getMaidInventory();
        // The six base storage slots remain in the top row, above the expanded backpack.
        int offset = ender ? 0 : MaidInventory.EQUIPMENT_SLOTS + 6;
        for (int i = 0; i < size; i++) {
            int x = 143 + 18 * (i % 6);
            int y = 57 + 18 * (i / 6);
            if (ender) {
                // PORT: upstream EnderChestBackpackContainer — six / five / five / five / six slots.
                x = i < 6 ? 143 + 18 * i : i >= 21 ? 143 + 18 * (i - 21) : 161 + 18 * ((i - 6) % 5);
                y = i < 6 ? 61 : i >= 21 ? 133 : 79 + 18 * ((i - 6) / 5);
            } else if ("small_backpack".equals(backpackId) || "middle_backpack".equals(backpackId)
                || "big_backpack".equals(backpackId)) {
                    int row = i / 6;
                    y = 59 + 18 * row + (row >= 1 ? 5 : 0) + (row >= 3 ? 5 : 0);
                }
            Slot slot = ender ? new MaidSlot(storage, offset + i, x, y) : new MaidBackpackSlot(maid, offset + i, x, y);
            addSlotToContainer(slot);
        }
        storageEnd = inventorySlots.size();

        if ("crafting_table_backpack".equals(backpackId)) {
            grid = new InventoryCrafting(this, 3, 3);
            result = new InventoryCraftResult();
            addSlotToContainer(new SlotCrafting(player.player, grid, result, 0, 229, 119));
            for (int i = 0; i < 9; i++) {
                addSlotToContainer(new Slot(grid, i, 152 + 18 * (i % 3), 101 + 18 * (i / 3)));
            }
        } else {
            grid = null;
            result = null;
        }

        furnace = "furnace_backpack".equals(backpackId) ? maid.getBackpackFurnace() : null;
        if (furnace != null) {
            addSlotToContainer(new FurnaceInputSlot(furnace));
            addSlotToContainer(new FurnaceFuelSlot(furnace, player));
            addSlotToContainer(new MaidFurnaceResultSlot(player.player, furnace, 2, 221, 121));
        }
        if ("tank_backpack".equals(backpackId)) {
            BackpackTank tank = maid.getBackpackTank();
            addSlotToContainer(new MaidSlot(tank, 0, 161, 101));
            addSlotToContainer(new MaidSlot(tank, 1, 161, 140));
        }
    }

    public String getBackpackId() {
        return backpackId;
    }

    @Override
    protected boolean usesLimitedHotbarSwap(Slot slot) {
        return slot instanceof FurnaceFuelSlot || super.usesLimitedHotbarSwap(slot);
    }

    // PORT: upstream FurnaceBackpackContainer.FurnaceBackpackFuelSlot accepts one empty bucket.
    private static final class FurnaceFuelSlot extends MaidSlot {

        private final InventoryPlayer player;

        private FurnaceFuelSlot(BackpackFurnace furnace, InventoryPlayer player) {
            super(furnace, 1, 161, 142);
            this.player = player;
        }

        @Override
        public boolean isItemValid(ItemStack stack) {
            return stack != null && (stack.getItem() == Items.bucket || super.isItemValid(stack));
        }

        @Override
        public int getSlotStackLimit() {
            // Native cursor clicks and drag placement have no incoming-stack parameter in 1.7.10.
            return getItemStackLimit(this.player.getItemStack());
        }

        @Override
        protected int getItemStackLimit(ItemStack stack) {
            return stack != null && stack.getItem() == Items.bucket ? 1 : super.getSlotStackLimit();
        }
    }

    // PORT: upstream Slot#tryRemove calls setByPlayer(EMPTY) after removing the last input.
    private static final class FurnaceInputSlot extends MaidSlot {

        private FurnaceInputSlot(BackpackFurnace furnace) {
            super(furnace, 0, 161, 101);
        }

        @Override
        public boolean isItemValid(ItemStack stack) {
            // PORT: upstream FurnaceBackpackContainer checks the same blacklist as maid hand/storage slots.
            return !GeneralConfig.containsItem(GeneralConfig.maidBackpackBlacklist, stack) && super.isItemValid(stack);
        }

        @Override
        public ItemStack decrStackSize(int amount) {
            ItemStack taken = super.decrStackSize(amount);
            if (taken != null && getStack() == null) {
                putStack(null);
            }
            return taken;
        }
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return super.canInteractWith(player) && backpackId.equals(maid.getMaidBackpackId());
    }

    @Override
    public void onCraftMatrixChanged(IInventory inventory) {
        if (inventory == grid && result != null) {
            result.setInventorySlotContents(
                0,
                CraftingManager.getInstance()
                    .findMatchingRecipe(grid, maid.worldObj));
        }
    }

    @Override
    public void onContainerClosed(EntityPlayer player) {
        super.onContainerClosed(player);
        if (grid != null && !player.worldObj.isRemote) {
            for (int i = 0; i < grid.getSizeInventory(); i++) {
                ItemStack item = grid.getStackInSlotOnClosing(i);
                if (item == null) continue;
                // PORT: AbstractContainerMenu.clearContainer drops directly on death or disconnect.
                if (player.isEntityAlive() && player instanceof EntityPlayerMP serverPlayer
                    && serverPlayer.playerNetServerHandler != null
                    && serverPlayer.playerNetServerHandler.netManager.isChannelOpen()) {
                    PlayerItemReturn.insert(player, item);
                }
                if (item.stackSize > 0) {
                    player.dropPlayerItemWithRandomChoice(item, false);
                }
            }
        }
    }

    @Override
    public boolean func_94530_a(ItemStack item, Slot slot) {
        return slot.inventory != result && super.func_94530_a(item, slot);
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        if (!canInteractWith(player)) {
            return null;
        }
        if (index < PLAYER_INVENTORY_SIZE) {
            Slot slot = inventorySlots.get(index);
            ItemStack item = slot.getStack();
            if (item != null && furnace != null) {
                int target = FurnaceRecipes.smelting()
                    .getSmeltingResult(item) != null ? storageEnd : storageEnd + 1;
                ItemStack transferred = moveSlot(player, index, target, target + 1, false);
                if (transferred != null) {
                    return transferred;
                }
            }
            return moveSlot(player, index, PLAYER_INVENTORY_SIZE, storageEnd, false);
        }
        return moveSlot(player, index, 0, PLAYER_INVENTORY_SIZE, true);
    }

    @Override
    public void addCraftingToCrafters(ICrafting listener) {
        super.addCraftingToCrafters(listener);
        if (furnace != null) {
            listener.sendProgressBarUpdate(this, 0, flame);
            listener.sendProgressBarUpdate(this, 1, cooking);
        }
        for (int i = 0; i < customFields.length; i++) {
            listener.sendProgressBarUpdate(this, CUSTOM_FIELD_OFFSET + i, customData.getField(i));
        }
    }

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        if (maid.worldObj.isRemote || !backpackId.equals(maid.getMaidBackpackId())) {
            return;
        }
        for (int i = 0; i < customFields.length; i++) {
            int value = customData.getField(i);
            if (value != customFields[i]) {
                for (Object entry : crafters) {
                    ((ICrafting) entry).sendProgressBarUpdate(this, CUSTOM_FIELD_OFFSET + i, value);
                }
                customFields[i] = value;
            }
        }
        if (furnace == null) return;
        // PORT: vanilla's scaled progress methods are client-only and absent from a dedicated server.
        // Synchronize from its common fields, keeping the native 200-tick fallback without changing fuel state.
        int fuelDuration = furnace.currentItemBurnTime == 0 ? 200 : furnace.currentItemBurnTime;
        int nextFlame = furnace.isBurning() ? 1 + furnace.furnaceBurnTime * 13 / fuelDuration : 0;
        int nextCooking = furnace.furnaceCookTime * 24 / 200;
        for (Object entry : crafters) {
            ICrafting listener = (ICrafting) entry;
            if (flame != nextFlame) {
                listener.sendProgressBarUpdate(this, 0, nextFlame);
            }
            if (cooking != nextCooking) {
                listener.sendProgressBarUpdate(this, 1, nextCooking);
            }
        }
        flame = nextFlame;
        cooking = nextCooking;
    }

    @Override
    public void updateProgressBar(int id, int value) {
        if (id == 0) {
            flame = value;
        } else if (id == 1) {
            cooking = value;
        } else if (id >= CUSTOM_FIELD_OFFSET && id - CUSTOM_FIELD_OFFSET < customFields.length) {
            customData.setField(id - CUSTOM_FIELD_OFFSET, value);
        }
    }

    public int getFlame() {
        return flame;
    }

    public int getCooking() {
        return cooking;
    }
}
