package com.github.tartaricacid.touhoulittlemaid.gui;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.SlotFurnace;
import net.minecraft.item.ItemStack;
import net.minecraft.stats.AchievementList;

import cpw.mods.fml.common.FMLCommonHandler;

// PORT: upstream FurnaceBackpackContainer uses FurnaceResultSlot with a SimpleContainer; recipe XP belongs to the maid.
public class MaidFurnaceResultSlot extends SlotFurnace {

    private final EntityPlayer player;
    private int removedCount;

    public MaidFurnaceResultSlot(EntityPlayer player, IInventory inventory, int index, int x, int y) {
        super(player, inventory, index, x, y);
        this.player = player;
    }

    @Override
    public ItemStack decrStackSize(int count) {
        if (getHasStack()) {
            this.removedCount += Math.min(count, getStack().stackSize);
        }
        // SlotFurnace's private counter feeds its player XP payout, so keep the plain Slot extraction here.
        return this.inventory.decrStackSize(getSlotIndex(), count);
    }

    @Override
    protected void onCrafting(ItemStack stack, int count) {
        this.removedCount += count;
        onCrafting(stack);
    }

    @Override
    protected void onCrafting(ItemStack stack) {
        // Keep native item / Forge / achievement callbacks, without SlotFurnace's second experience payment.
        stack.onCrafting(this.player.worldObj, this.player, this.removedCount);
        this.removedCount = 0;
        FMLCommonHandler.instance()
            .firePlayerSmeltedEvent(this.player, stack);
        if (stack.getItem() == Items.iron_ingot) {
            this.player.addStat(AchievementList.acquireIron, 1);
        }
        if (stack.getItem() == Items.cooked_fished) {
            this.player.addStat(AchievementList.cookFish, 1);
        }
    }
}
