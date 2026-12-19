package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityMaidBeacon;

/**
 * PORT: upstream {@code ItemMaidBeacon}. The 1.20 item stores the beacon's
 * settings; the port keeps power, selected potion and overflow handling in
 * top-level item NBT tags.
 */
public class ItemMaidBeacon extends ItemMultiBlock {

    private static final String STORAGE_POWER_TAG = TileEntityMaidBeacon.STORAGE_POWER_TAG;
    // PORT: upstream ItemMaidBeacon uses the modern main-hand attack-speed modifier.
    private static final UUID ATTACK_SPEED_UUID = UUID.fromString("fa233e1c-4180-4865-b01b-bcce9785aca3");

    public ItemMaidBeacon(Block block) {
        super(block);
        setMaxStackSize(1);
    }

    @Override
    public com.google.common.collect.Multimap<String, AttributeModifier> getItemAttributeModifiers() {
        com.google.common.collect.Multimap<String, AttributeModifier> modifiers = super.getItemAttributeModifiers();
        modifiers.put(
            SharedMonsterAttributes.attackDamage.getAttributeUnlocalizedName(),
            new AttributeModifier(field_111210_e, "Tool modifier", 3.0D, 0));
        modifiers.put("generic.attackSpeed", new AttributeModifier(ATTACK_SPEED_UUID, "Tool modifier", -3.2F, 0));
        return modifiers;
    }

    public static void setStoragePower(ItemStack stack, float storagePower) {
        if (stack.stackTagCompound == null) {
            stack.stackTagCompound = new NBTTagCompound();
        }
        stack.stackTagCompound.setFloat(STORAGE_POWER_TAG, storagePower);
    }

    public static void saveSettings(ItemStack stack, TileEntityMaidBeacon beacon) {
        setStoragePower(stack, beacon.getStoragePower());
        stack.getTagCompound()
            .setInteger(TileEntityMaidBeacon.POTION_INDEX_TAG, beacon.getPotionIndex());
        stack.getTagCompound()
            .setBoolean(TileEntityMaidBeacon.OVERFLOW_DELETE_TAG, beacon.isOverflowDelete());
    }

    public static void loadSettings(ItemStack stack, TileEntityMaidBeacon beacon) {
        beacon.restoreStoragePower(getStoragePower(stack));
        if (stack.hasTagCompound()) {
            NBTTagCompound tag = stack.getTagCompound();
            beacon.setPotionIndex(
                tag.hasKey(TileEntityMaidBeacon.POTION_INDEX_TAG)
                    ? tag.getInteger(TileEntityMaidBeacon.POTION_INDEX_TAG)
                    : -1);
            beacon.setOverflowDelete(tag.getBoolean(TileEntityMaidBeacon.OVERFLOW_DELETE_TAG));
        }
    }

    public static float getStoragePower(ItemStack stack) {
        if (stack.stackTagCompound != null && stack.stackTagCompound.hasKey(STORAGE_POWER_TAG)) {
            return stack.stackTagCompound.getFloat(STORAGE_POWER_TAG);
        }
        return 0.0F;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        list.add(
            EnumChatFormatting.GRAY + StatCollector.translateToLocalFormatted(
                "tooltips.touhou_little_maid.maid_beacon.desc",
                String.format("%.2f", getStoragePower(stack))));
    }
}
