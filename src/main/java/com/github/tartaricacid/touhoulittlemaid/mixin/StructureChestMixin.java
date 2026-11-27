package com.github.tartaricacid.touhoulittlemaid.mixin;

import java.util.Random;

import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.WeightedRandomChestContent;
import net.minecraft.world.World;
import net.minecraft.world.gen.structure.StructureBoundingBox;
import net.minecraft.world.gen.structure.StructureComponent;
import net.minecraft.world.gen.structure.StructureNetherBridgePieces.Corridor;
import net.minecraft.world.gen.structure.StructureNetherBridgePieces.Corridor2;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.github.tartaricacid.touhoulittlemaid.loot.MaidChestLoot;

// PORT: upstream GlobalLootModifier#nether_bridge — the fortress has no ChestGenHooks pool in 1.7.10.
@Mixin(StructureComponent.class)
public abstract class StructureChestMixin {

    @Shadow
    protected abstract int getXWithOffset(int x, int z);

    @Shadow
    protected abstract int getYWithOffset(int y);

    @Shadow
    protected abstract int getZWithOffset(int x, int z);

    @Inject(method = "generateStructureChestContents", at = @At("RETURN"))
    private void touhou_little_maid$addFortressLoot(World world, StructureBoundingBox bounds, Random random, int x,
        int y, int z, WeightedRandomChestContent[] contents, int rolls, CallbackInfoReturnable<Boolean> result) {
        Object piece = this;
        if (!world.isRemote && result.getReturnValueZ()
            && (piece instanceof Corridor || piece instanceof Corridor2)
            && world.getTileEntity(
                getXWithOffset(x, z),
                getYWithOffset(y),
                getZWithOffset(x, z)) instanceof TileEntityChest chest) {
            MaidChestLoot.addNetherFortressLoot(random, chest);
        }
    }
}
