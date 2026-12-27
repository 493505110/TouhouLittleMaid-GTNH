package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumAction;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;
import com.github.tartaricacid.touhoulittlemaid.util.MaidWorldHelper;
import com.github.tartaricacid.touhoulittlemaid.world.data.MaidWorldData;

/**
 * PORT: upstream {@code ItemTrumpet}. The player NBT stores the cooldown and
 * the shared maid index counts maids outside the current world's loaded set.
 */
public class ItemTrumpet extends Item {

    private static final int MIN_USE_DURATION = 20;
    private static final int USE_DURATION = 100;

    public ItemTrumpet() {
        setMaxStackSize(1);
        setCreativeTab(ModItems.TAB);
        setUnlocalizedName("touhou_little_maid.trumpet");
        setTextureName(TouhouLittleMaid.MOD_ID + ":trumpet");
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (world.getTotalWorldTime() >= player.getEntityData()
            .getLong("TlmTrumpetReady")) {
            player.setItemInUse(stack, getMaxItemUseDuration(stack));
        }
        return stack;
    }

    @Override
    public int getMaxItemUseDuration(ItemStack stack) {
        return USE_DURATION;
    }

    @Override
    public EnumAction getItemUseAction(ItemStack stack) {
        return EnumAction.bow;
    }

    @Override
    public void onPlayerStoppedUsing(ItemStack stack, World world, EntityPlayer player, int timeLeft) {
        if (timeLeft < MIN_USE_DURATION || world.getTotalWorldTime() < player.getEntityData()
            .getLong("TlmTrumpetReady")) {
            return;
        }
        player.getEntityData()
            .setLong("TlmTrumpetReady", world.getTotalWorldTime() + 200);
        if (world.isRemote) return;
        List<EntityMaid> maids = MaidWorldHelper.findAll(player);
        MaidWorldData index = MaidWorldData.get(world);
        Set<UUID> loadedMaidIds = new HashSet<>();
        for (EntityMaid maid : maids) {
            loadedMaidIds.add(maid.getUniqueID());
        }
        int remaining = 0;
        if (index != null) {
            for (MaidWorldData.Entry entry : index.list(player, false)) {
                if (!loadedMaidIds.contains(entry.id())) {
                    remaining++;
                }
            }
        }
        for (EntityMaid maid : maids) {
            if (maid.worldObj == world) {
                teleportToOwner(maid, player);
            }
        }
        if (remaining > 0) {
            ChatComponentTranslation message = new ChatComponentTranslation(
                "message.touhou_little_maid.trumpet.unloaded_maid",
                remaining);
            message.getChatStyle()
                .setColor(EnumChatFormatting.DARK_RED);
            player.addChatMessage(message);
        }
        MaidAchievements.USE_TRUMPET.award(player);
    }

    private static void teleportToOwner(EntityMaid maid, EntityPlayer player) {
        maid.setHomeMode(false);
        if (maid.ridingEntity != null) {
            maid.mountEntity(null);
        }
        int dx = maid.worldObj.rand.nextInt(3) - 1;
        int dz = maid.worldObj.rand.nextInt(3) - 1;
        maid.setPositionAndUpdate(player.posX + dx, player.posY, player.posZ + dz);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        list.add(
            EnumChatFormatting.GRAY + StatCollector.translateToLocal("tooltips.touhou_little_maid.trumpet.desc.usage"));
        list.add(
            EnumChatFormatting.DARK_RED
                + StatCollector.translateToLocal("tooltips.touhou_little_maid.trumpet.desc.note"));
    }
}
