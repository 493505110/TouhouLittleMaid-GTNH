package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;
import java.util.UUID;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumAction;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.util.MaidWorldHelper;

/**
 * PORT: upstream {@code item/ItemServantBell.java}. Right-clicking an owned
 * maid records her UUID, then holding and releasing the bell teleports her to
 * the player. Upstream supports unloaded chunks through {@code MaidWorldData};
 * the port only finds loaded maids.
 */
public class ItemServantBell extends Item {

    private static final String UUID_TAG = "ServantBellUuid";
    private static final String TIP_TAG = "ServantBellTip";
    private static final int USE_DURATION = 100;

    public ItemServantBell() {
        setMaxStackSize(1);
        setCreativeTab(ModItems.TAB);
        setUnlocalizedName("touhou_little_maid.servant_bell");
        setTextureName(TouhouLittleMaid.MOD_ID + ":servant_bell");
    }

    public static void recordMaidInfo(ItemStack stack, EntityMaid maid) {
        if (stack != null && stack.getItem() instanceof ItemServantBell) {
            if (!stack.hasTagCompound()) {
                stack.setTagCompound(new NBTTagCompound());
            }
            NBTTagCompound tag = stack.getTagCompound();
            tag.setString(
                UUID_TAG,
                maid.getUniqueID()
                    .toString());
            tag.setString(TIP_TAG, maid.getCommandSenderName());
        }
    }

    public static UUID getMaidUuid(ItemStack stack) {
        if (stack == null || !stack.hasTagCompound()) {
            return null;
        }
        String uuid = stack.getTagCompound()
            .getString(UUID_TAG);
        if (uuid.isEmpty()) {
            return null;
        }
        try {
            return UUID.fromString(uuid);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    @Override
    public boolean itemInteractionForEntity(ItemStack stack, EntityPlayer player, EntityLivingBase target) {
        if (target instanceof EntityMaid && ((EntityMaid) target).isOwnedBy(player)) {
            if (!player.worldObj.isRemote) {
                recordMaidInfo(stack, (EntityMaid) target);
                player.addChatMessage(new ChatComponentTranslation("message.touhou_little_maid.servant_bell.bound"));
            }
            return true;
        }
        return false;
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (getMaidUuid(stack) != null) {
            player.setItemInUse(stack, getMaxItemUseDuration(stack));
            return stack;
        }
        if (!world.isRemote) {
            player
                .addChatMessage(new ChatComponentTranslation("message.touhou_little_maid.servant_bell.data_is_empty"));
        }
        return stack;
    }

    @Override
    public ItemStack onEaten(ItemStack stack, World world, EntityPlayer player) {
        UUID uuid = getMaidUuid(stack);
        if (uuid == null) {
            if (!world.isRemote) {
                player.addChatMessage(
                    new ChatComponentTranslation("message.touhou_little_maid.servant_bell.data_is_empty"));
            }
            return stack;
        }
        if (!world.isRemote) {
            EntityMaid maid = MaidWorldHelper.findById(player, uuid);
            if (maid == null) {
                player
                    .addChatMessage(new ChatComponentTranslation("message.touhou_little_maid.servant_bell.no_result"));
            } else if (maid.worldObj != world) {
                player.addChatMessage(
                    new ChatComponentTranslation("message.touhou_little_maid.fox_scroll.not_same_dimension"));
            } else {
                teleportMaid(player, maid);
                world.playSoundEffect(player.posX, player.posY, player.posZ, "random.orb", 2.0F, 1.0F);
            }
        }
        return stack;
    }

    private static void teleportMaid(EntityPlayer player, EntityMaid maid) {
        maid.setHomeMode(false);
        if (maid.ridingEntity != null) {
            maid.mountEntity(null);
        }
        maid.setPositionAndUpdate(
            player.posX + player.worldObj.rand.nextInt(3) - 1,
            player.posY,
            player.posZ + player.worldObj.rand.nextInt(3) - 1);
    }

    @Override
    public int getMaxItemUseDuration(ItemStack stack) {
        return USE_DURATION;
    }

    @Override
    public EnumAction getItemUseAction(ItemStack stack) {
        return EnumAction.block;
    }

    @Override
    public String getItemStackDisplayName(ItemStack stack) {
        if (stack.hasTagCompound() && stack.getTagCompound()
            .hasKey(TIP_TAG, 8)) {
            String tip = stack.getTagCompound()
                .getString(TIP_TAG);
            if (!tip.isEmpty()) {
                return EnumChatFormatting.GOLD + "" + EnumChatFormatting.UNDERLINE + tip;
            }
        }
        return super.getItemStackDisplayName(stack);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        UUID uuid = getMaidUuid(stack);
        if (uuid != null) {
            list.add(
                EnumChatFormatting.GRAY + StatCollector
                    .translateToLocalFormatted("tooltips.touhou_little_maid.servant_bell.uuid", uuid.toString()));
            list.add("");
        }
        list.add(
            EnumChatFormatting.GRAY
                + StatCollector.translateToLocal("tooltips.touhou_little_maid.servant_bell.desc.1"));
        list.add(
            EnumChatFormatting.GRAY
                + StatCollector.translateToLocal("tooltips.touhou_little_maid.servant_bell.desc.2"));
    }
}
