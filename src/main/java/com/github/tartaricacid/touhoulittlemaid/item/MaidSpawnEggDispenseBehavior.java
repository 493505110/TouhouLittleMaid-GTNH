package com.github.tartaricacid.touhoulittlemaid.item;

import net.minecraft.block.BlockDispenser;
import net.minecraft.dispenser.BehaviorDefaultDispenseItem;
import net.minecraft.dispenser.IBlockSource;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.entity.monster.EntityFairy;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// PORT: ForgeSpawnEggItem#DEFAULT_DISPENSE_BEHAVIOR — native 1.7.10 registry and collision boxes.
final class MaidSpawnEggDispenseBehavior extends BehaviorDefaultDispenseItem {

    @Override
    protected ItemStack dispenseStack(IBlockSource source, ItemStack stack) {
        World world = source.getWorld();
        EnumFacing facing = BlockDispenser.func_149937_b(source.getBlockMetadata());
        int x = source.getXInt() + facing.getFrontOffsetX();
        int y = source.getYInt() + facing.getFrontOffsetY();
        int z = source.getZInt() + facing.getFrontOffsetZ();
        Entity entity = SpawnEggEntityData
            .create(stack, world, stack.getItem() == ModItems.FAIRY_SPAWN_EGG ? EntityFairy.class : EntityMaid.class);
        if (entity == null) {
            --stack.stackSize;
            return stack;
        }
        SpawnEggEntityData.position(entity, world, x, y, z, facing.getFrontOffsetY() != 1, false);
        SpawnEggEntityData.initialize(entity);
        SpawnEggEntityData.configure(entity, stack, null);
        world.spawnEntityInWorld(entity);
        // Forge's dispenser consumes an egg even when joining the world is canceled.
        --stack.stackSize;
        return stack;
    }
}
