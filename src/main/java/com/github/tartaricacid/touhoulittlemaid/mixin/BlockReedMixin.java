package com.github.tartaricacid.touhoulittlemaid.mixin;

import net.minecraft.block.Block;
import net.minecraft.block.BlockReed;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.github.tartaricacid.touhoulittlemaid.compat.etfuturum.EtFuturumBlockCompat;

@Mixin(BlockReed.class)
public abstract class BlockReedMixin {

    private static final ForgeDirection[] HORIZONTAL_DIRECTIONS = { ForgeDirection.NORTH, ForgeDirection.EAST,
        ForgeDirection.SOUTH, ForgeDirection.WEST };

    @Inject(method = "canBlockStay", at = @At("RETURN"), cancellable = true)
    private void touhou_little_maid$allowAdditionalIrrigation(World world, int x, int y, int z,
        CallbackInfoReturnable<Boolean> callback) {
        if (callback.getReturnValue()) {
            return;
        }
        Block soil = world.getBlock(x, y - 1, z);
        if (soil != Blocks.grass && soil != Blocks.dirt && soil != Blocks.mycelium && soil != Blocks.sand) {
            return;
        }
        for (ForgeDirection direction : HORIZONTAL_DIRECTIONS) {
            Block adjacent = world.getBlock(x + direction.offsetX, y - 1, z + direction.offsetZ);
            if ((soil == Blocks.mycelium && adjacent.getMaterial() == Material.water)
                || EtFuturumBlockCompat.isFrostedIce(adjacent)) {
                callback.setReturnValue(true);
                return;
            }
        }
    }
}
