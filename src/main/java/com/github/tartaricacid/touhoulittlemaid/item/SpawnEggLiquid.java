package com.github.tartaricacid.touhoulittlemaid.item;

import net.minecraft.block.BlockLiquid;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.entity.monster.EntityFairy;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// PORT: upstream SpawnEggItem#use — use the native 1.7.10 source-liquid ray and permission checks.
final class SpawnEggLiquid {

    private SpawnEggLiquid() {}

    static ItemStack use(ItemStack stack, World world, EntityPlayer player, MovingObjectPosition hit) {
        if (world.isRemote || stack.stackSize <= 0
            || hit == null
            || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) {
            return stack;
        }
        int x = hit.blockX;
        int y = hit.blockY;
        int z = hit.blockZ;
        if (!(world.getBlock(x, y, z) instanceof BlockLiquid) || !world.canMineBlock(player, x, y, z)
            || !player.canPlayerEdit(x, y, z, hit.sideHit, stack)) {
            return stack;
        }
        EntityLiving entity = stack.getItem() == ModItems.FAIRY_SPAWN_EGG ? new EntityFairy(world)
            : new EntityMaid(world);
        entity.setLocationAndAngles(
            x + 0.5D,
            y,
            z + 0.5D,
            MathHelper.wrapAngleTo180_float(world.rand.nextFloat() * 360.0F),
            0.0F);
        entity.rotationYawHead = entity.rotationYaw;
        entity.renderYawOffset = entity.rotationYaw;
        entity.onSpawnWithEgg(null);
        entity.playLivingSound();
        if (stack.hasDisplayName()) {
            entity.setCustomNameTag(stack.getDisplayName());
        }
        world.spawnEntityInWorld(entity);
        // EntityType#spawn returns the created entity even when Forge cancels its world insertion.
        if (!player.capabilities.isCreativeMode) {
            --stack.stackSize;
        }
        return stack;
    }
}
