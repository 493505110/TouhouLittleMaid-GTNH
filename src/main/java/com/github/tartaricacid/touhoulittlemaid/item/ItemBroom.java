package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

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
        EntityBroom broom = new EntityBroom(world);
        if (!MountPlacement.prepare(broom, player, stack, x, y, z, side)) {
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
        world.playSoundEffect(broom.posX, broom.posY, broom.posZ, "dig.cloth", 0.75F, 0.8F);
        if (!player.capabilities.isCreativeMode) {
            --stack.stackSize;
        }
        return true;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        tooltip.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal("tooltips.touhou_little_maid.broom.desc"));
    }
}
