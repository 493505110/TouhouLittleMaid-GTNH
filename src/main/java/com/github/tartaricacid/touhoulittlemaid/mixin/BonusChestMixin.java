package com.github.tartaricacid.touhoulittlemaid.mixin;

import java.util.Random;

import net.minecraft.inventory.IInventory;
import net.minecraft.util.WeightedRandomChestContent;
import net.minecraft.world.gen.feature.WorldGeneratorBonusChest;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.github.tartaricacid.touhoulittlemaid.loot.MaidChestLoot;

// PORT: upstream GlobalLootModifier#spawn_bonus_chest — append independent rolls to the 1.7.10 bonus chest.
@Mixin(WorldGeneratorBonusChest.class)
public abstract class BonusChestMixin {

    @Redirect(
        method = "generate",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/util/WeightedRandomChestContent;generateChestContents(Ljava/util/Random;[Lnet/minecraft/util/WeightedRandomChestContent;Lnet/minecraft/inventory/IInventory;I)V"))
    private void touhou_little_maid$generateBonusLoot(Random random, WeightedRandomChestContent[] contents,
        IInventory chest, int rolls) {
        WeightedRandomChestContent.generateChestContents(random, contents, chest, rolls);
        MaidChestLoot.addSpawnBonusLoot(random, chest);
    }
}
