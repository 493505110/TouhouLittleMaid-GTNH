package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;
import com.github.tartaricacid.touhoulittlemaid.network.FoxScrollListMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;
import com.github.tartaricacid.touhoulittlemaid.world.data.MaidWorldData;

/**
 * PORT: upstream {@code item/ItemFoxScroll.java}. A paged GUI reads the
 * persistent maid/tombstone index and stores the selected tracking position.
 */
public class ItemFoxScroll extends Item {

    private static final String TRACK_INFO = "TrackInfo";
    private final boolean red;

    public ItemFoxScroll(String name, boolean red) {
        this.red = red;
        setMaxStackSize(1);
        setCreativeTab(ModItems.TAB);
        setUnlocalizedName("touhou_little_maid." + name);
        setTextureName(TouhouLittleMaid.MOD_ID + ":" + name);
    }

    public boolean isRed() {
        return red;
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (!world.isRemote && player instanceof EntityPlayerMP serverPlayer && MaidWorldData.get(world) != null) {
            CommonProxy.NETWORK.sendTo(new FoxScrollListMessage(player, !red, 0), serverPlayer);
            (red ? MaidAchievements.USE_RED_FOX_SCROLL : MaidAchievements.USE_WHITE_FOX_SCROLL).award(serverPlayer);
        }
        return stack;
    }

    public static void setTrackInfo(ItemStack scroll, TrackInfo target) {
        if (!scroll.hasTagCompound()) {
            scroll.setTagCompound(new NBTTagCompound());
        }
        NBTTagCompound data = new NBTTagCompound();
        data.setInteger("Dimension", target.dimension());
        data.setInteger("X", target.x());
        data.setInteger("Y", target.y());
        data.setInteger("Z", target.z());
        scroll.getTagCompound()
            .setTag(TRACK_INFO, data);
    }

    public static TrackInfo getTrackInfo(ItemStack scroll) {
        if (scroll == null || !(scroll.getItem() instanceof ItemFoxScroll)
            || !scroll.hasTagCompound()
            || !scroll.getTagCompound()
                .hasKey(TRACK_INFO, 10)) {
            return null;
        }
        NBTTagCompound data = scroll.getTagCompound()
            .getCompoundTag(TRACK_INFO);
        if (!data.hasKey("Dimension", 3) || !data.hasKey("X", 3) || !data.hasKey("Y", 3) || !data.hasKey("Z", 3)) {
            return null;
        }
        return new TrackInfo(
            data.getInteger("Dimension"),
            data.getInteger("X"),
            data.getInteger("Y"),
            data.getInteger("Z"));
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        TrackInfo target = getTrackInfo(stack);
        if (target != null) {
            list.add(
                StatCollector
                    .translateToLocalFormatted("tooltips.touhou_little_maid.fox_scroll.dimension", target.dimension()));
            list.add(
                EnumChatFormatting.RED + StatCollector.translateToLocalFormatted(
                    "tooltips.touhou_little_maid.fox_scroll.position",
                    target.x(),
                    target.y(),
                    target.z()));
            list.add("");
        }
        String key = this.red ? "tooltips.touhou_little_maid.fox_scroll.red"
            : "tooltips.touhou_little_maid.fox_scroll.white";
        list.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal(key));
    }

    public record TrackInfo(int dimension, int x, int y, int z) {}
}
