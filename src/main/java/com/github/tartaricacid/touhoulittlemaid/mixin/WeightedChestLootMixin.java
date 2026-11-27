package com.github.tartaricacid.touhoulittlemaid.mixin;

import java.util.Random;

import net.minecraft.inventory.IInventory;
import net.minecraft.util.WeightedRandomChestContent;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.github.tartaricacid.touhoulittlemaid.loot.MaidChestLoot;

@Mixin(WeightedRandomChestContent.class)
public abstract class WeightedChestLootMixin {

    @Inject(method = "generateChestContents", at = @At("RETURN"))
    private static void touhou_little_maid$addVillageLoot(Random random, WeightedRandomChestContent[] contents,
        IInventory chest, int rolls, CallbackInfo callback) {
        MaidChestLoot.addVillageLoot(random, chest, contents);
    }
}
