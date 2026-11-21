package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MathHelper;
import net.minecraft.util.StatCollector;

import com.github.tartaricacid.touhoulittlemaid.model.MaidSkins;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityGarageKit;

/**
 * PORT: upstream {@code item/ItemGarageKit.java}. Upstream renders a 3D
 * preview through a custom item renderer; the 1.7.10 item uses the statue
 * base icon instead and shows the skin name in the tooltip.
 */
public class ItemGarageKit extends ItemBlock {

    private static final String ENTITY_INFO = "EntityInfo";
    private static final String MODEL_ID_TAG = "MaidSkin";

    public ItemGarageKit(Block block) {
        super(block);
        setMaxStackSize(1);
        setCreativeTab(ModItems.TAB);
        setUnlocalizedName("touhou_little_maid.garage_kit");
    }

    public static NBTTagCompound getMaidData(ItemStack stack) {
        if (stack != null && stack.hasTagCompound()
            && stack.getTagCompound()
                .hasKey(ENTITY_INFO, 10)) {
            return stack.getTagCompound()
                .getCompoundTag(ENTITY_INFO);
        }
        return defaultData();
    }

    private static NBTTagCompound defaultData() {
        NBTTagCompound data = new NBTTagCompound();
        data.setString(MODEL_ID_TAG, MaidSkins.DEFAULT);
        return data;
    }

    public static ItemStack createItemStack(TileEntityGarageKit garageKit) {
        ItemStack stack = new ItemStack(com.github.tartaricacid.touhoulittlemaid.block.ModBlocks.GARAGE_KIT);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag(ENTITY_INFO, garageKit.getExtraData());
        stack.setTagCompound(tag);
        return stack;
    }

    /** 0 = north, 1 = east, 2 = south, 3 = west. */
    public static int facingFromPlayer(EntityLivingBase player) {
        int index = MathHelper.floor_double((player.rotationYaw * 4.0F / 360.0F) + 0.5D) & 3;
        switch (index) {
            case 0:
                return 2;
            case 1:
                return 3;
            case 2:
                return 0;
            default:
                return 1;
        }
    }

    @Override
    public String getItemStackDisplayName(ItemStack stack) {
        String skin = getMaidData(stack).getString(MODEL_ID_TAG);
        String prefix = StatCollector.translateToLocal("block.touhou_little_maid.garage_kit.prefix");
        String name = StatCollector.translateToLocal("skin.touhou_little_maid." + skin);
        if (name.equals("skin.touhou_little_maid." + skin)) {
            name = skin;
        }
        return prefix + name;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, net.minecraft.entity.player.EntityPlayer player, List list,
        boolean advanced) {
        list.add(
            EnumChatFormatting.GRAY + StatCollector.translateToLocal("tooltips.touhou_little_maid.garage_kit.desc"));
    }

}
