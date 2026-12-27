package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumAction;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.MathHelper;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.compat.backhand.BackhandCompat;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;
import com.github.tartaricacid.touhoulittlemaid.util.MaidWorldHelper;
import com.github.tartaricacid.touhoulittlemaid.world.data.MaidWorldData;

/**
 * PORT: upstream {@code item/ItemServantBell.java}. Both sides track the temporary
 * cooldown. Only the server records last known positions on the bell.
 */
public class ItemServantBell extends Item {

    private static final String UUID_TAG = "ServantBellUuid";
    private static final String TIP_TAG = "ServantBellTip";
    private static final String SHOW_TAG = "ServantBellShow";
    private static final int USE_DURATION = 100;
    private static final int MIN_REMAINING_USE_TICKS = 20;
    private static final String CLIENT_READY = "TlmServantBellReady";
    private static final int COOLDOWN_TICKS = 20;

    private final Map<EntityPlayer, Long> readyAt = new WeakHashMap<>();

    public ItemServantBell() {
        setMaxStackSize(1);
        setCreativeTab(ModItems.TAB);
        setUnlocalizedName("touhou_little_maid.servant_bell");
        setTextureName(TouhouLittleMaid.MOD_ID + ":servant_bell");
    }

    public static void recordMaidInfo(ItemStack stack, EntityMaid maid, String tip) {
        if (stack != null && stack.getItem() instanceof ItemServantBell) {
            if (!stack.hasTagCompound()) {
                stack.setTagCompound(new NBTTagCompound());
            }
            NBTTagCompound tag = stack.getTagCompound();
            tag.setString(
                UUID_TAG,
                maid.getUniqueID()
                    .toString());
            tag.setString(TIP_TAG, tip);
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

    public static TrackingPosition getTrackingPosition(ItemStack bell) {
        return bell != null && bell.getItem() instanceof ItemServantBell ? TrackingPosition.read(bell, SHOW_TAG) : null;
    }

    @Override
    public boolean itemInteractionForEntity(ItemStack stack, EntityPlayer player, EntityLivingBase target) {
        if (BackhandCompat.isOffhandUse(player)) {
            return false;
        }
        if (target instanceof EntityMaid && ((EntityMaid) target).isOwnedBy(player)) {
            if (player.worldObj.isRemote) {
                TouhouLittleMaid.PROXY.openServantBellSetGui((EntityMaid) target);
            }
            return true;
        }
        return false;
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (getMaidUuid(stack) != null) {
            if (canRing(world, player)) {
                player.setItemInUse(stack, getMaxItemUseDuration(stack));
            }
            return stack;
        }
        if (!world.isRemote) {
            player
                .addChatMessage(new ChatComponentTranslation("message.touhou_little_maid.servant_bell.data_is_empty"));
        }
        return stack;
    }

    @Override
    public void onPlayerStoppedUsing(ItemStack stack, World world, EntityPlayer player, int timeLeft) {
        if (timeLeft < MIN_REMAINING_USE_TICKS || !canRing(world, player)) {
            return;
        }
        UUID uuid = getMaidUuid(stack);
        if (world.isRemote) {
            if (uuid != null) player.getEntityData()
                .setLong(CLIENT_READY, world.getTotalWorldTime() + COOLDOWN_TICKS);
            return;
        }
        if (uuid == null) {
            player
                .addChatMessage(new ChatComponentTranslation("message.touhou_little_maid.servant_bell.data_is_empty"));
            return;
        }
        recallOrLocate(stack, world, player, uuid);
        world.playSoundEffect(player.posX, player.posY, player.posZ, "random.orb", 2.0F, 1.0F);
        MaidAchievements.USE_SERVANT_BELL.award(player);
        readyAt.put(player, world.getTotalWorldTime() + COOLDOWN_TICKS);
    }

    private boolean canRing(World world, EntityPlayer player) {
        // Integrated client and server share the item singleton, but their clocks are independent.
        long ready = world.isRemote ? player.getEntityData()
            .getLong(CLIENT_READY) : readyAt.getOrDefault(player, 0L);
        return world.getTotalWorldTime() >= ready;
    }

    private static void recallOrLocate(ItemStack bell, World world, EntityPlayer player, UUID uuid) {
        for (EntityMaid maid : MaidWorldHelper.findAll(player)) {
            if (!uuid.equals(maid.getUniqueID())) {
                continue;
            }
            if (maid.worldObj == world) {
                clearLocation(bell, player);
                teleportMaid(player, maid);
            } else {
                showLocation(bell, player, maid.dimension, maid.posX, maid.posY, maid.posZ);
            }
            return;
        }
        MaidWorldData data = MaidWorldData.get(world);
        if (data != null) {
            for (MaidWorldData.Entry entry : data.list(player, false)) {
                if (uuid.equals(entry.id())) {
                    showLocation(bell, player, entry.dimension(), entry.x(), entry.y(), entry.z());
                    return;
                }
            }
        }
        player.addChatMessage(new ChatComponentTranslation("message.touhou_little_maid.servant_bell.no_result"));
    }

    private static void clearLocation(ItemStack bell, EntityPlayer player) {
        NBTTagCompound tag = bell.getTagCompound();
        if (tag.hasKey(SHOW_TAG)) {
            tag.removeTag(SHOW_TAG);
            player.inventory.markDirty();
        }
    }

    private static void showLocation(ItemStack bell, EntityPlayer player, int dimension, double x, double y, double z) {
        TrackingPosition target = new TrackingPosition(
            dimension,
            MathHelper.floor_double(x),
            MathHelper.floor_double(y),
            MathHelper.floor_double(z));
        target.write(bell, SHOW_TAG);
        player.inventory.markDirty();
        String key = dimension == player.dimension ? "message.touhou_little_maid.servant_bell.show_pos"
            : "message.touhou_little_maid.servant_bell.not_same_dimension";
        player.addChatMessage(new ChatComponentTranslation(key, target.x(), target.y(), target.z(), dimension));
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
        if (maid.worldObj instanceof WorldServer server) {
            server.func_147487_a("happyVillager", maid.posX, maid.posY + 0.8D, maid.posZ, 12, 0.3D, 0.5D, 0.3D, 0.0D);
        }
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
