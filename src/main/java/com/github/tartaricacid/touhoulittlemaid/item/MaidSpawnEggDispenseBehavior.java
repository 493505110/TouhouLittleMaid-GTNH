package com.github.tartaricacid.touhoulittlemaid.item;

import net.minecraft.block.BlockDispenser;
import net.minecraft.dispenser.BehaviorDefaultDispenseItem;
import net.minecraft.dispenser.IBlockSource;
import net.minecraft.entity.EntityLiving;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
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
        EntityLiving entity = stack.getItem() == ModItems.FAIRY_SPAWN_EGG ? new EntityFairy(world)
            : new EntityMaid(world);
        double offsetY = 0.0D;
        if (facing.getFrontOffsetY() != 1) {
            entity.setPosition(x + 0.5D, y + 1.0D, z + 0.5D);
            double descent = -1.0D;
            // EntityType#getYOffset queries the target cell, then lowers the entity onto that surface.
            for (AxisAlignedBB collision : world
                .func_147461_a(AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 1, z + 1))) {
                descent = collision.calculateYOffset(entity.boundingBox, descent);
            }
            offsetY = 1.0D + descent;
        }
        entity.setLocationAndAngles(
            x + 0.5D,
            y + offsetY,
            z + 0.5D,
            MathHelper.wrapAngleTo180_float(world.rand.nextFloat() * 360.0F),
            0.0F);
        entity.rotationYawHead = entity.rotationYaw;
        entity.renderYawOffset = entity.rotationYaw;
        entity.onSpawnWithEgg(null);
        if (stack.hasDisplayName()) {
            entity.setCustomNameTag(stack.getDisplayName());
        }
        world.spawnEntityInWorld(entity);
        // Forge's dispenser consumes an egg even when joining the world is canceled.
        --stack.stackSize;
        return stack;
    }
}
