package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.Item;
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
 * preview through a custom item renderer; the port shares the selected
 * maid geometry and texture with the statue renderer.
 */
public class ItemGarageKit extends ItemBlock {

    private static final String ENTITY_INFO = "EntityInfo";
    private static final String MODEL_ID_TAG = "MaidSkin";

    public ItemGarageKit(Block block) {
        super(block);
        setMaxStackSize(1);
        setCreativeTab(ModItems.GARAGE_KIT_TAB);
        setUnlocalizedName("touhou_little_maid.garage_kit");
    }

    /**
     * PORT: upstream {@code BlockGarageKit.fillItemCategory} lists one garage
     * kit per loaded maid model. The port has a fixed skin list instead of a
     * model pack, so it lists every known skin.
     */
    @Override
    @SuppressWarnings("unchecked")
    public void getSubItems(Item item, CreativeTabs tab, List list) {
        for (String skin : MaidSkins.getAll()) {
            ItemStack stack = createStack(skin);
            if (stack != null) {
                list.add(stack);
            }
        }
    }

    /** One creative-tab garage kit for the given maid skin. */
    public static ItemStack createStack(String skin) {
        Block block = com.github.tartaricacid.touhoulittlemaid.block.ModBlocks.GARAGE_KIT;
        if (block == null) {
            return null;
        }
        ItemStack stack = new ItemStack(block);
        NBTTagCompound entityInfo = new NBTTagCompound();
        entityInfo.setString(MODEL_ID_TAG, skin);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag(ENTITY_INFO, entityInfo);
        stack.setTagCompound(tag);
        return stack;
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
        tag.setTag(
            ENTITY_INFO,
            garageKit.getExtraData()
                .copy());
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
        NBTTagCompound data = getMaidData(stack);
        String skin = data.getString(MODEL_ID_TAG);
        String prefix = StatCollector.translateToLocal("block.touhou_little_maid.garage_kit.prefix");
        if (!data.hasKey(MODEL_ID_TAG, 8) && data.hasKey("id", 8)) {
            String id = data.getString("id");
            String key = "entity." + id + ".name";
            String entityName = StatCollector.translateToLocal(key);
            return prefix + (entityName.equals(key) ? id : entityName);
        }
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
