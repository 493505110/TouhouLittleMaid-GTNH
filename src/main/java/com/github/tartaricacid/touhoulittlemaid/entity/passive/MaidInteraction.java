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
import com.github.tartaricacid.touhoulittlemaid.item.ItemOwnerConversionTool;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/** MIT. PORT: upstream entity/passive/EntityMaid.java — owner checks, taming and 1.7.10 interaction routing. */
public final class MaidInteraction {

    // PORT: HandleBackpackEvent runs before DismountMaidEvent and SwitchSittingEvent.
    @SubscribeEvent
    public void backpack(InteractMaidEvent event) {
        if (!event.getWorld().isRemote && event.getMaid()
            .interactBackpack(event.getPlayer())) {
            event.setCanceled(true);
        }
    }

    private static boolean sneakAction(InteractMaidEvent event) {
        ItemStack held = event.getPlayer()
            .getHeldItem();
        return event.getPlayer()
            .isSneaking() && (held == null || held.getItem() != ModItems.KAPPA_COMPASS);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public void dismount(InteractMaidEvent event) {
        EntityMaid maid = event.getMaid();
        if (!sneakAction(event) || (maid.ridingEntity == null && maid.riddenByEntity == null)) return;
        if (!event.getWorld().isRemote) {
            if (maid.ridingEntity != null) maid.dismountByOwner();
            if (maid.riddenByEntity instanceof EntityMaid passenger) {
                passenger.dismountByOwner();
            } else if (maid.riddenByEntity != null) {
                maid.riddenByEntity.mountEntity(null);
            }
        }
        event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void switchSitting(InteractMaidEvent event) {
        if (!sneakAction(event)) return;
        EntityMaid maid = event.getMaid();
        if (!event.getWorld().isRemote) {
            maid.setSitting(!maid.isSitting());
            if (maid.isSitting()) {
                maid.getNavigator()
                    .clearPathEntity();
                maid.setAttackTarget(null);
            } else if (maid.hasHome() && maid.isHomeMode() && !maid.isSleeping() && !maid.getLeashed()) {
                maid.requestScheduleWalk();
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
        event.setCanceled(true);
    }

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
            ItemStack held = player.getHeldItem();
            if (held != null) {
                // PORT: upstream EntityMaid#mobInteract runs the held item's entity callback before opening the GUI.
                // 1.7.10 normally calls it only after this method returns false, so invoke it here and retain the
                // owner GUI behavior when the item declines the interaction.
                // Keep callback NBT changes on the real held stack, as upstream does. EntityPlayer#interactWith
                // restores creative stack consumption after a handled entity interaction; ItemStack#damageItem
                // already skips creative players, so copying here would only discard binding/name changes.
                if (held.interactWithEntity(player, maid)) {
                    return true;
                }
            }
            if (!maid.worldObj.isRemote) {
                maid.openMaidGui(player);
            }
            // Match upstream openMaidGui on both sides. Returning false lets the client use the held item too.
            return true;
        }
        if (maid.worldObj.isRemote) {
            return fallback.getAsBoolean();
        }
        ItemStack held = player.getHeldItem();
        // PORT: EntityMaid#tameMaid checks the owner limit before testing either item.
        if (!MaidNumCapability.checkLimit(player)) {
            return false;
        }
        boolean conversion = held != null && held.stackSize > 0 && held.getItem() instanceof ItemOwnerConversionTool;
        if ((!maid.isTamed() && isTamingItem(held)) || conversion) {
            maid.setMaidOwner(player);
            if (!player.capabilities.isCreativeMode) {
                // Keep the original stack for EntityPlayer's native completion and destroy event.
                --held.stackSize;
            }
            MaidNumCapability.recordAcquisition(player);
            maid.getNavigator()
                .clearPathEntity();
            maid.setAttackTarget(null);
            maid.worldObj.setEntityState(maid, EntityMaid.STATUS_HEARTS);
            maid.playSound(maid.maidSound("ai", "tamed"), 1.0F, 1.0F);
            MaidAchievements.TAMED_MAID.award(player);
            if (conversion) {
                player.addChatMessage(
                    new ChatComponentTranslation("message.touhou_little_maid.owner_conversion_tool.success"));
            }
            // PORT: upstream EntityMaid#tameMaid publishes the completed acquisition state.
            MinecraftForge.EVENT_BUS.post(new MaidTamedEvent(maid, player, conversion));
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
