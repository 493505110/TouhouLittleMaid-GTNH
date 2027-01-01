package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.util.PlaceHelper;

/**
 * PORT: upstream {@code item/ItemPhoto.java}. A photo stores a maid's NBT and
 * can spawn it back on top of a block.
 */
public class ItemPhoto extends AbstractStoreMaidItem {

    public ItemPhoto() {
        super("photo");
        setMaxStackSize(1);
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (player == null) {
            return false;
        }
        if (side != 1 || PlaceHelper.notSuitableForPlaceMaid(world, x, y, z)) {
            if (world.isRemote) {
                player.addChatMessage(
                    new ChatComponentTranslation("message.touhou_little_maid.photo.not_suitable_for_place_maid"));
            }
            return false;
        }
        if (!hasMaidData(stack)) {
            if (world.isRemote) {
                player
                    .addChatMessage(new ChatComponentTranslation("message.touhou_little_maid.photo.have_no_nbt_data"));
            }
            return false;
        }
        NBTTagCompound data = getMaidData(stack);
        EntityMaid maid = restorePhotoMaid(world, stack, data, x + hitX, y + hitY, z + hitZ);
        if (maid == null) {
            return false;
        }
        if (!world.isRemote) {
            // PORT: upstream UseOnContext#getClickLocation; 1.7.10 supplies the same relative hit coordinates.
            // Upstream consumes a valid photo after attempting addFreshEntity, regardless of Forge rejection.
            addMaidToWorld(maid);
        }
        spawnMaidReleaseParticles(world, x + hitX, y + hitY, z + hitZ);
        stack.stackSize--;
        return true;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        if (!hasMaidData(stack)) {
            list.add(
                EnumChatFormatting.DARK_RED
                    + StatCollector.translateToLocal("tooltips.touhou_little_maid.photo.no_data.desc"));
        }
    }
}
