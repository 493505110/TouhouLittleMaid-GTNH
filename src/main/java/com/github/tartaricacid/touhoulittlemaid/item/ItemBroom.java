package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroom;

/**
 * PORT: upstream {@code item/ItemBroom}. Places the broom entity on the
 * clicked block. The 1.20 item copies a custom hover name onto the entity;
 * 1.7.10 {@code Entity} has no custom name API (only {@code EntityLiving}),
 * so the name is dropped (recorded in PORTING_TODO).
 */
public class ItemBroom extends Item {

    public ItemBroom() {
        setCreativeTab(ModItems.TAB);
        setUnlocalizedName("touhou_little_maid.broom");
        setTextureName(TouhouLittleMaid.MOD_ID + ":broom");
        setMaxStackSize(1);
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (world.isRemote) {
            return true;
        }
        if (side <= 0 || side > 5 || !player.canPlayerEdit(x, y, z, side, stack)) {
            return false;
        }
        if (!world.getBlock(x, y, z)
            .isReplaceable(world, x, y, z)) {
            y++;
        }
        AxisAlignedBB box = AxisAlignedBB.getBoundingBox(x + 0.1D, y, z + 0.1D, x + 0.9D, y + 1.0D, z + 0.9D);
        if (!world.checkNoEntityCollision(box) || !world.getCollidingBoundingBoxes(player, box)
            .isEmpty()) {
            return false;
        }
        EntityBroom broom = new EntityBroom(world, x + 0.5D, y, z + 0.5D);
        broom.setOwner(
            player.getUniqueID()
                .toString());
        if (!world.spawnEntityInWorld(broom)) {
            return false;
        }
        world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "dig.cloth", 0.75F, 0.8F);
        if (!player.capabilities.isCreativeMode) {
            --stack.stackSize;
        }
        return true;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        tooltip.add(StatCollector.translateToLocal("tooltips.touhou_little_maid.broom.desc"));
        tooltip.add(StatCollector.translateToLocal("tooltips.touhou_little_maid.broom.control"));
    }
}
