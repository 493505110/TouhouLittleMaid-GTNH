package com.github.tartaricacid.touhoulittlemaid.loot;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.FishingHooks;

import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

// PORT: upstream datagen/GlobalLootModifier and LootTableGenerator — append rewards after the 1.7.10 draw.
public final class PowerPointLoot {

    private PowerPointLoot() {}

    public static void addChestLoot(Random random, IInventory inventory) {
        if (random.nextInt(3) != 0) {
            return;
        }
        ItemStack bonus = new ItemStack(ModItems.POWER_POINT, 1 + random.nextInt(2));
        List<Integer> emptySlots = new ArrayList<>();
        for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
            if (inventory.getStackInSlot(slot) == null) {
                emptySlots.add(slot);
            }
        }
        if (!emptySlots.isEmpty()) {
            inventory.setInventorySlotContents(emptySlots.get(random.nextInt(emptySlots.size())), bonus);
        }
    }

    public static List<ItemStack> getFishingLoot(Random random, float chance, int luck, int lure) {
        List<ItemStack> loot = new ArrayList<>();
        ItemStack original = FishingHooks.getRandomFishable(random, chance, luck, lure);
        if (original != null) {
            loot.add(original);
        }
        if (FishingHooks.getFishableCategory(chance, luck, lure) == FishingHooks.FishableCategory.JUNK
            && random.nextInt(10) == 0) {
            loot.add(new ItemStack(ModItems.POWER_POINT));
        }
        return loot;
    }
}
