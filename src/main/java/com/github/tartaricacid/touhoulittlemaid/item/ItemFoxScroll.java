package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.util.MaidWorldHelper;

/**
 * PORT: upstream {@code item/ItemFoxScroll.java}. Upstream opens a GUI that
 * lists every maid the player owns (including unloaded chunks) and teleports
 * to the selection. The 1.7.10 port has no maid world index yet, so the red
 * scroll prints the loaded maids in chat and sneaking teleports to the
 * nearest one. The white scroll only looks for tombstones, which the port has
 * not implemented.
 */
public class ItemFoxScroll extends Item {

    private static final int MAX_LISTED = 10;

    private final boolean red;

    public ItemFoxScroll(String name, boolean red) {
        this.red = red;
        setMaxStackSize(1);
        setCreativeTab(ModItems.TAB);
        setUnlocalizedName("touhou_little_maid." + name);
        setTextureName(TouhouLittleMaid.MOD_ID + ":" + name);
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (world.isRemote) {
            return stack;
        }
        if (!this.red) {
            player.addChatMessage(new ChatComponentTranslation("message.touhou_little_maid.fox_scroll.no_tombstone"));
            return stack;
        }
        List<EntityMaid> maids = MaidWorldHelper.findAll(player);
        if (maids.isEmpty()) {
            player.addChatMessage(new ChatComponentTranslation("message.touhou_little_maid.fox_scroll.no_result"));
            return stack;
        }
        if (player.isSneaking()) {
            EntityMaid nearest = nearest(player, maids);
            if (nearest.dimension != player.dimension) {
                player.addChatMessage(
                    new ChatComponentTranslation("message.touhou_little_maid.fox_scroll.not_same_dimension"));
                return stack;
            }
            player.setPositionAndUpdate(nearest.posX, nearest.posY, nearest.posZ);
            player.addChatMessage(
                new ChatComponentTranslation(
                    "message.touhou_little_maid.fox_scroll.teleported",
                    nearest.getCommandSenderName()));
            return stack;
        }
        for (int i = 0; i < maids.size() && i < MAX_LISTED; i++) {
            EntityMaid maid = maids.get(i);
            String line = EnumChatFormatting.GOLD + maid.getCommandSenderName()
                + EnumChatFormatting.GRAY
                + "  "
                + maid.worldObj.provider.getDimensionName()
                + "  ["
                + (int) maid.posX
                + ", "
                + (int) maid.posY
                + ", "
                + (int) maid.posZ
                + "]";
            player.addChatMessage(new ChatComponentText(line));
        }
        if (maids.size() > MAX_LISTED) {
            player.addChatMessage(
                new ChatComponentTranslation("message.touhou_little_maid.fox_scroll.more", maids.size() - MAX_LISTED));
        }
        return stack;
    }

    private static EntityMaid nearest(EntityPlayer player, List<EntityMaid> maids) {
        EntityMaid nearest = maids.get(0);
        double best = Double.MAX_VALUE;
        for (EntityMaid maid : maids) {
            double distance = maid.worldObj == player.worldObj ? player.getDistanceSqToEntity(maid) : Double.MAX_VALUE;
            if (distance < best) {
                best = distance;
                nearest = maid;
            }
        }
        return nearest;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        String key = this.red ? "tooltips.touhou_little_maid.fox_scroll.red"
            : "tooltips.touhou_little_maid.fox_scroll.white";
        list.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal(key));
    }
}
