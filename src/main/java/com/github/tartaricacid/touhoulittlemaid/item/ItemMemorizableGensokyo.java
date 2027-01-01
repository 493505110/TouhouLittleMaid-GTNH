package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.patchouli.api.PatchouliAPI;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.BookRegistry;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

// PORT: upstream InitCreativeTabs and Patchouli ItemModBook — register the embedded guide as a TLM item.
public final class ItemMemorizableGensokyo extends Item {

    public static final String ID = "memorizable_gensokyo";

    public ItemMemorizableGensokyo() {
        setMaxStackSize(1);
        setCreativeTab(ModItems.TAB);
        setUnlocalizedName(TouhouLittleMaid.MOD_ID + "." + ID);
        setTextureName(TouhouLittleMaid.MOD_ID + ":" + ID);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public String getItemStackDisplayName(ItemStack stack) {
        String name = BookRegistry.bookInfo(PatchouliAPI.getBookId(stack))
            .localizedName();
        return name.isEmpty() ? super.getItemStackDisplayName(stack) : name;
    }

    @Override
    @SideOnly(Side.CLIENT)
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        ResourceLocation id = PatchouliAPI.getBookId(stack);
        String subtitle = BookRegistry.bookInfo(id)
            .localizedSubtitle();
        if (!subtitle.isEmpty()) tooltip.add(EnumChatFormatting.GRAY + subtitle);
        if (advanced) tooltip.add(
            EnumChatFormatting.GRAY
                + StatCollector.translateToLocalFormatted("gui.touhou_little_maid.guide.book_id", id));
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (world.isRemote) {
            TouhouLittleMaid.PROXY.openPatchouliBook(PatchouliAPI.getBookId(stack), null, 0);
        }
        return stack;
    }
}
