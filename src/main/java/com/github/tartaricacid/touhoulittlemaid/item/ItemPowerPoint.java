package com.github.tartaricacid.touhoulittlemaid.item;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.projectile.EntityThrowPowerPoint;

/**
 * PORT: upstream {@code item/ItemPowerPoint}. Throws a power point orb 20
 * degrees above the player's look direction.
 */
public class ItemPowerPoint extends Item {

    public ItemPowerPoint() {
        setCreativeTab(ModItems.TAB);
        setUnlocalizedName("touhou_little_maid.power_point");
        setTextureName(TouhouLittleMaid.MOD_ID + ":power_point");
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (!world.isRemote) {
            world
                .playSoundAtEntity(player, "random.bow", 0.5F, 0.4F / (player.worldObj.rand.nextFloat() * 0.4F + 0.8F));
            EntityThrowPowerPoint projectile = new EntityThrowPowerPoint(world, player);
            float pitch = player.rotationPitch - 20.0F;
            float yawRad = player.rotationYaw * (float) Math.PI / 180.0F;
            float pitchRad = pitch * (float) Math.PI / 180.0F;
            double mx = -Math.sin(yawRad) * Math.cos(pitchRad);
            double my = -Math.sin(pitchRad);
            double mz = Math.cos(yawRad) * Math.cos(pitchRad);
            projectile.setThrowableHeading(mx, my, mz, 0.7F, 1.0F);
            world.spawnEntityInWorld(projectile);
        }
        if (!player.capabilities.isCreativeMode) {
            --stack.stackSize;
        }
        return stack;
    }
}
