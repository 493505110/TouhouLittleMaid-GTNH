package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroom;

/**
 * PORT: upstream {@code item/ItemBroom}. Places the broom entity on the
 * clicked face, using the broom's real collision box.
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
        if (side <= 0 || side > 5) {
            return false;
        }
        if (!world.getBlock(x, y, z)
            .isReplaceable(world, x, y, z)) {
            ForgeDirection face = ForgeDirection.getOrientation(side);
            x += face.offsetX;
            y += face.offsetY;
            z += face.offsetZ;
        }
        if (!player.canPlayerEdit(x, y, z, side, stack)) {
            return false;
        }
        EntityBroom broom = new EntityBroom(world, x + 0.5D, y, z + 0.5D);
        if (!world.getCollidingBoundingBoxes(broom, broom.boundingBox)
            .isEmpty()
            || !world.getEntitiesWithinAABBExcludingEntity(null, broom.boundingBox)
                .isEmpty()) {
            return false;
        }
        if (world.isRemote) {
            return true;
        }
        broom.copyNameFrom(stack);
        broom.setOwner(
            player.getUniqueID()
                .toString());
        // PORT: upstream ItemBroom#useOn ignores addFreshEntity's return value;
        // Forge cancellation still consumes the successful use below.
        world.spawnEntityInWorld(broom);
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
