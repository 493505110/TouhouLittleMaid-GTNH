package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityModelSwitcher;

/**
 * PORT: upstream {@code item/ItemModelSwitcher.java}. Right-clicking a maid
 * records her UUID; placing the block transfers the UUID into the tile entity.
 */
public class ItemModelSwitcher extends ItemBlock {

    private static final String STORAGE_DATA_TAG = "StorageData";
    private static final String FORGE_DATA_TAG = "ForgeData";

    public ItemModelSwitcher(Block block) {
        super(block);
        setMaxStackSize(1);
        setCreativeTab(ModItems.TAB);
        setUnlocalizedName("touhou_little_maid.model_switcher");
    }

    public static UUID getBoundUuid(ItemStack stack) {
        if (stack == null || !stack.hasTagCompound()) {
            return null;
        }
        NBTTagCompound storage = stack.getTagCompound()
            .getCompoundTag(STORAGE_DATA_TAG);
        String uuid = storage.getCompoundTag(FORGE_DATA_TAG)
            .getString(TileEntityModelSwitcher.ENTITY_UUID);
        if (uuid.isEmpty()) {
            return null;
        }
        try {
            return UUID.fromString(uuid);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public static ItemStack createItemStack(TileEntityModelSwitcher switcher) {
        ItemStack stack = new ItemStack(com.github.tartaricacid.touhoulittlemaid.block.ModBlocks.MODEL_SWITCHER);
        NBTTagCompound storage = new NBTTagCompound();
        NBTTagCompound forgeData = new NBTTagCompound();
        switcher.writeSettings(forgeData);
        storage.setTag(FORGE_DATA_TAG, forgeData);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag(STORAGE_DATA_TAG, storage);
        stack.setTagCompound(tag);
        return stack;
    }

    public static void restore(ItemStack stack, TileEntityModelSwitcher tile) {
        if (stack.hasTagCompound()) {
            tile.readSettings(
                stack.getTagCompound()
                    .getCompoundTag(STORAGE_DATA_TAG)
                    .getCompoundTag(FORGE_DATA_TAG));
        }
    }

    @Override
    public boolean itemInteractionForEntity(ItemStack stack, EntityPlayer player, EntityLivingBase target) {
        if (target instanceof EntityMaid maid && maid.isOwnedBy(player)) {
            if (!player.worldObj.isRemote) {
                if (!stack.hasTagCompound()) {
                    stack.setTagCompound(new NBTTagCompound());
                }
                NBTTagCompound storage = stack.getTagCompound()
                    .getCompoundTag(STORAGE_DATA_TAG);
                NBTTagCompound forgeData = storage.getCompoundTag(FORGE_DATA_TAG);
                forgeData.setString(
                    TileEntityModelSwitcher.ENTITY_UUID,
                    target.getUniqueID()
                        .toString());
                storage.setTag(FORGE_DATA_TAG, forgeData);
                stack.getTagCompound()
                    .setTag(STORAGE_DATA_TAG, storage);
                player.addChatMessage(
                    new net.minecraft.util.ChatComponentTranslation("message.touhou_little_maid.model_switcher.bound"));
            }
            return true;
        }
        return false;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        if (getBoundUuid(stack) != null) {
            list.add(
                EnumChatFormatting.GRAY
                    + StatCollector.translateToLocal("tooltips.touhou_little_maid.model_switcher.bounded"));
        } else {
            list.add(
                EnumChatFormatting.DARK_RED
                    + StatCollector.translateToLocal("gui.touhou_little_maid.model_switcher.uuid.empty"));
        }
    }
}
