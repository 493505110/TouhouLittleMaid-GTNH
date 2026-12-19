package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.compat.backhand.BackhandCompat;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidGuiHandler;
import com.github.tartaricacid.touhoulittlemaid.inventory.chest.ChestManager;
import com.github.tartaricacid.touhoulittlemaid.network.ServerTasks;

/**
 * PORT: upstream {@code item/ItemWirelessIO.java}. The item stores its IO
 * mode, filter mode, a nine-slot filter list and the bound container position.
 *
 * <p>
 * Chest types adapt 1.7.10 tile entities to {@link IInventory}. The maid-side
 * transfer that upstream runs from a bauble lives in {@code WirelessIOHelper}.
 * </p>
 */
public class ItemWirelessIO extends Item {

    public static final int FILTER_LIST_SIZE = 9;
    public static final int MAIN_HAND_CONFIG_SLOT = MaidInventory.BACKPACK_SLOTS;
    public static final int OFF_HAND_CONFIG_SLOT = MAIN_HAND_CONFIG_SLOT + 1;
    public static final int SLOT_CONFIG_SIZE = OFF_HAND_CONFIG_SLOT + 1;
    public static final String FILTER_LIST_TAG = "ItemFilterList";
    public static final String FILTER_MODE_TAG = "ItemFilterMode";
    public static final String IO_MODE_TAG = "ItemIOMode";
    public static final String BINDING_POS = "BindingPos";
    private static final String SLOT_CONFIG_TAG = "SlotConfigData";

    public static boolean isSlotDisabled(ItemStack stack, int slot) {
        return slot >= 0 && slot < SLOT_CONFIG_SIZE && (getSlotConfig(stack) & (1L << slot)) != 0;
    }

    public static long getSlotConfig(ItemStack stack) {
        if (!isWirelessIO(stack) || !stack.hasTagCompound()) {
            return 0;
        }
        NBTTagCompound tag = stack.getTagCompound();
        byte[] config = tag.getByteArray(SLOT_CONFIG_TAG);
        long disabledSlots = 0;
        for (int slot = 0; slot < Math.min(config.length, SLOT_CONFIG_SIZE); slot++) {
            if (config[slot] != 0) {
                disabledSlots |= 1L << slot;
            }
        }
        // Legacy items only transfer from storage. Preserve each missing hand's old behavior.
        if (tag.hasKey(SLOT_CONFIG_TAG, 7) || tag.hasKey(BINDING_POS, 11)) {
            for (int slot = Math.max(config.length, MAIN_HAND_CONFIG_SLOT); slot < SLOT_CONFIG_SIZE; slot++) {
                disabledSlots |= 1L << slot;
            }
        }
        return disabledSlots;
    }

    public static void setSlotConfig(ItemStack stack, long disabledSlots) {
        if (isWirelessIO(stack)) {
            byte[] config = new byte[SLOT_CONFIG_SIZE];
            for (int slot = 0; slot < config.length; slot++) {
                config[slot] = (byte) (disabledSlots >>> slot & 1L);
            }
            getOrCreateTag(stack).setByteArray(SLOT_CONFIG_TAG, config);
        }
    }

    public ItemWirelessIO() {
        setMaxStackSize(1);
        setCreativeTab(ModItems.TAB);
        setUnlocalizedName("touhou_little_maid.wireless_io");
        setTextureName(TouhouLittleMaid.MOD_ID + ":wireless_io");
    }

    public static boolean isWirelessIO(ItemStack stack) {
        return stack != null && stack.getItem() instanceof ItemWirelessIO;
    }

    public static void setMode(ItemStack stack, boolean maidToChest) {
        if (isWirelessIO(stack)) {
            getOrCreateTag(stack).setBoolean(IO_MODE_TAG, maidToChest);
        }
    }

    public static boolean isMaidToChest(ItemStack stack) {
        return isWirelessIO(stack) && stack.hasTagCompound()
            && stack.getTagCompound()
                .getBoolean(IO_MODE_TAG);
    }

    public static void setFilterMode(ItemStack stack, boolean blacklist) {
        if (isWirelessIO(stack)) {
            getOrCreateTag(stack).setBoolean(FILTER_MODE_TAG, blacklist);
        }
    }

    public static boolean isBlacklist(ItemStack stack) {
        return isWirelessIO(stack) && stack.hasTagCompound()
            && stack.getTagCompound()
                .getBoolean(FILTER_MODE_TAG);
    }

    /** Returns {@code {x, y, z}} or {@code null} when unbound. */
    public static int[] getBindingPos(ItemStack stack) {
        if (!isWirelessIO(stack) || !stack.hasTagCompound()) {
            return null;
        }
        NBTTagCompound tag = stack.getTagCompound();
        if (!tag.hasKey(BINDING_POS, 11)) {
            return null;
        }
        int[] pos = tag.getIntArray(BINDING_POS);
        return pos != null && pos.length == 3 ? pos : null;
    }

    public static void setBindingPos(ItemStack stack, int x, int y, int z) {
        if (isWirelessIO(stack)) {
            NBTTagCompound tag = getOrCreateTag(stack);
            if (!tag.hasKey(BINDING_POS, 11) && !tag.hasKey(SLOT_CONFIG_TAG, 7)) {
                setSlotConfig(stack, 0);
            }
            tag.setIntArray(BINDING_POS, new int[] { x, y, z });
        }
    }

    /** Nine filter slots, each holding at most one item. */
    public static ItemStack[] getFilterList(ItemStack stack) {
        ItemStack[] filter = new ItemStack[FILTER_LIST_SIZE];
        if (!isWirelessIO(stack) || !stack.hasTagCompound()) {
            return filter;
        }
        NBTTagList list = stack.getTagCompound()
            .getTagList(FILTER_LIST_TAG, 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound entry = list.getCompoundTagAt(i);
            int slot = entry.getByte("Slot") & 255;
            if (slot < FILTER_LIST_SIZE) {
                ItemStack filterStack = ItemStack.loadItemStackFromNBT(entry);
                if (filterStack != null) {
                    filterStack.stackSize = 1;
                }
                filter[slot] = filterStack;
            }
        }
        return filter;
    }

    public static void setFilterList(ItemStack stack, ItemStack[] filter) {
        if (!isWirelessIO(stack)) {
            return;
        }
        NBTTagList list = new NBTTagList();
        for (int i = 0; i < FILTER_LIST_SIZE && i < filter.length; i++) {
            if (filter[i] == null) {
                continue;
            }
            NBTTagCompound entry = new NBTTagCompound();
            entry.setByte("Slot", (byte) i);
            filter[i].writeToNBT(entry);
            list.appendTag(entry);
        }
        getOrCreateTag(stack).setTag(FILTER_LIST_TAG, list);
    }

    private static NBTTagCompound getOrCreateTag(ItemStack stack) {
        if (!stack.hasTagCompound()) {
            stack.setTagCompound(new NBTTagCompound());
        }
        return stack.getTagCompound();
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (BackhandCompat.isOffhandUse(player)) {
            return false;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        var chestType = ChestManager.INSTANCE.find(tile);
        if (chestType == null || chestType.getInventory(world, x, y, z, tile) == null
            || !chestType.canOpenByPlayer(tile, player)) {
            return false;
        }
        if (!world.isRemote) {
            setBindingPos(stack, x, y, z);
            getOrCreateTag(stack).setInteger("BindingDimension", world.provider.dimensionId);
            getOrCreateTag(stack).setInteger("BindingSide", Math.max(0, Math.min(5, side)));
            player.addChatMessage(
                new net.minecraft.util.ChatComponentTranslation(
                    "message.touhou_little_maid.wireless_io.bound",
                    x,
                    y,
                    z));
        }
        return true;
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (BackhandCompat.isOffhandUse(player)) {
            return stack;
        }
        if (player instanceof EntityPlayerMP serverPlayer && player.getHeldItem() == stack) {
            int handSlot = player.inventory.currentItem;
            ItemStack beforeUse = stack.copy();
            // The vanilla use packet replaces the held stack with a copy after this callback.
            ServerTasks.submit(() -> {
                if (serverPlayer.worldObj == world && serverPlayer.isEntityAlive()
                    && serverPlayer.playerNetServerHandler != null
                    && serverPlayer.playerNetServerHandler.netManager.isChannelOpen()
                    && serverPlayer.inventory.currentItem == handSlot
                    && ItemStack.areItemStacksEqual(beforeUse, serverPlayer.getHeldItem())) {
                    serverPlayer.openGui(TouhouLittleMaid.INSTANCE, MaidGuiHandler.WIRELESS_IO, world, handSlot, 0, 0);
                }
            });
        }
        return stack;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        String ioMode = isMaidToChest(stack) ? "tooltips.touhou_little_maid.wireless_io.io_mode.input"
            : "tooltips.touhou_little_maid.wireless_io.io_mode.output";
        String filterMode = isBlacklist(stack) ? "tooltips.touhou_little_maid.wireless_io.filter_mode.blacklist"
            : "tooltips.touhou_little_maid.wireless_io.filter_mode.whitelist";
        list.add(EnumChatFormatting.GREEN + "▍ " + EnumChatFormatting.GRAY + StatCollector.translateToLocal(ioMode));
        list.add(
            EnumChatFormatting.GREEN + "▍ " + EnumChatFormatting.GRAY + StatCollector.translateToLocal(filterMode));
        int[] pos = getBindingPos(stack);
        if (pos != null) {
            list.add(
                EnumChatFormatting.GREEN + "▍ "
                    + EnumChatFormatting.GRAY
                    + StatCollector.translateToLocalFormatted(
                        "tooltips.touhou_little_maid.wireless_io.binding_pos.has",
                        pos[0],
                        pos[1],
                        pos[2]));
        } else {
            list.add(
                EnumChatFormatting.GREEN + "▍ "
                    + EnumChatFormatting.GRAY
                    + StatCollector.translateToLocal("tooltips.touhou_little_maid.wireless_io.binding_pos.none"));
        }
        list.add("");
        list.add(
            EnumChatFormatting.GRAY
                + StatCollector.translateToLocal("tooltips.touhou_little_maid.wireless_io.usage.1"));
        list.add(
            EnumChatFormatting.GRAY
                + StatCollector.translateToLocal("tooltips.touhou_little_maid.wireless_io.usage.2"));
    }
}
