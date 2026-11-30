package com.github.tartaricacid.touhoulittlemaid.entity.passive;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.oredict.OreDictionary;

import com.github.tartaricacid.touhoulittlemaid.api.event.InteractMaidEvent;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidTamedEvent;
import com.github.tartaricacid.touhoulittlemaid.capability.MaidNumCapability;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;
import com.github.tartaricacid.touhoulittlemaid.item.ItemKappaCompass;
import com.github.tartaricacid.touhoulittlemaid.item.ItemOwnerConversionTool;
import com.github.tartaricacid.touhoulittlemaid.item.ItemServantBell;

/** MIT. PORT: upstream entity/passive/EntityMaid.java — owner checks, taming and 1.7.10 interaction routing. */
final class MaidInteraction {

    private MaidInteraction() {}

    static boolean interact(EntityMaid maid, EntityPlayer player, java.util.function.BooleanSupplier fallback) {
        if (player instanceof net.minecraftforge.common.util.FakePlayer) {
            return false;
        }
        // getOwner() only resolves players in maid world; an offline owner still owns the maid.
        if (maid.isTamed() && player.getUniqueID()
            .toString()
            .equals(maid.func_152113_b())) {
            if (MinecraftForge.EVENT_BUS.post(new InteractMaidEvent(player, maid, player.getHeldItem()))) {
                return true;
            }
            if (!maid.worldObj.isRemote && maid.interactBackpack(player)) {
                return true;
            }
            ItemStack held = player.getHeldItem();
            if (held != null && held.getItem() instanceof ItemServantBell) {
                // 1.7.10 invokes itemInteractionForEntity only after the entity returns false.
                return false;
            }
            if (held != null && held.getItem() == Items.name_tag && held.hasDisplayName()) {
                // Let vanilla apply the name from an anvil-named tag.
                return false;
            }
            // PORT: upstream event/maid/DismountMaidEvent and SwitchSittingEvent run after item interactions.
            if (player.isSneaking()) {
                if (held != null && held.getItem() instanceof ItemKappaCompass) {
                    // Let EntityPlayer.interactWith fall through to the compass's schedule action.
                    return false;
                }
                if (maid.ridingEntity != null || maid.riddenByEntity != null) {
                    if (!maid.worldObj.isRemote) {
                        if (maid.ridingEntity != null) {
                            maid.dismountByOwner();
                        }
                        if (maid.riddenByEntity instanceof EntityMaid passenger) {
                            passenger.dismountByOwner();
                        } else if (maid.riddenByEntity != null) {
                            maid.riddenByEntity.mountEntity(null);
                        }
                    }
                    return true;
                }
                if (!maid.worldObj.isRemote) {
                    maid.setSitting(!maid.isSitting());
                    if (maid.isSitting()) {
                        maid.getNavigator()
                            .clearPathEntity();
                        maid.setAttackTarget(null);
                    }
                    maid.playSound(
                        "random.pop",
                        0.2F,
                        ((maid.getRNG()
                            .nextFloat()
                            - maid.getRNG()
                                .nextFloat())
                            * 0.7F + 1.0F) * 2.0F);
                }
                return true;
            }
            if (!maid.worldObj.isRemote) {
                maid.openMaidGui(player);
                return true;
            }
        }
        if (maid.worldObj.isRemote) {
            return fallback.getAsBoolean();
        }
        ItemStack held = player.getHeldItem();
        boolean conversion = held != null && held.stackSize > 0 && held.getItem() instanceof ItemOwnerConversionTool;
        if ((!maid.isTamed() && isTamingItem(held)) || conversion) {
            if (!MaidNumCapability.checkLimit(player)) {
                return false;
            }
            maid.setMaidOwner(player);
            MinecraftForge.EVENT_BUS.post(new MaidTamedEvent(maid, player, conversion));
            if (!player.capabilities.isCreativeMode) {
                --held.stackSize;
                if (held.stackSize == 0) {
                    player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
                }
            }
            MaidNumCapability.recordAcquisition(player);
            maid.getNavigator()
                .clearPathEntity();
            maid.setAttackTarget(null);
            maid.worldObj.setEntityState(maid, EntityMaid.STATUS_HEARTS);
            maid.worldObj.playSoundAtEntity(player, maid.maidSound("ai", "tamed"), 1.0F, 1.0F);
            MaidAchievements.TAMED_MAID.award(player);
            if (conversion) {
                player.addChatMessage(
                    new ChatComponentTranslation("message.touhou_little_maid.owner_conversion_tool.success"));
            }
            return true;
        }
        return fallback.getAsBoolean();
    }

    public static boolean isTemptationItem(ItemStack held) {
        if (held == null || held.stackSize <= 0) {
            return false;
        }
        String name = GeneralConfig.maidTemptationItem;
        if (name.startsWith("#")) {
            String ore = name.substring(1);
            if (OreDictionary.doesOreNameExist(ore)) {
                int acceptedId = OreDictionary.getOreID(ore);
                for (int candidate : OreDictionary.getOreIDs(held)) {
                    if (candidate == acceptedId) {
                        return true;
                    }
                }
                return false;
            }
            return held.getItem() == Items.cake;
        }
        Object item = Item.itemRegistry.getObject(name);
        return held.getItem() == (item instanceof Item ? item : Items.cake);
    }

    private static boolean isTamingItem(ItemStack held) {
        if (held == null || held.stackSize <= 0) {
            return false;
        }
        if (held.getItem() == Items.cake) {
            return true;
        }
        String configured = GeneralConfig.maidTamedItem;
        boolean oreConfigured = configured.startsWith("#");
        for (int oreId : OreDictionary.getOreIDs(held)) {
            String name = OreDictionary.getOreName(oreId);
            if ("foodCake".equals(name) || oreConfigured && name.equals(configured.substring(1))) {
                return true;
            }
        }
        Object item = Item.itemRegistry.getObject(configured);
        return !oreConfigured && held.getItem() == (item instanceof Item ? item : Items.cake);
    }

}
