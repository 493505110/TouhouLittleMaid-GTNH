package com.github.tartaricacid.touhoulittlemaid.api.backpack;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityTombstone;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * MIT. PORT: upstream {@code api/backpack/IMaidBackpack} — native containers and
 * Bedrock resource locations replace MenuProvider and baked EntityModel APIs.
 * Client callbacks execute inside the backpack locator's protected GL matrix.
 */
public interface IMaidBackpack {

    String getId();

    Item getItem();

    /** First inventory index that is no longer available with this backpack. */
    int getAvailableMaxContainerIndex();

    default void onPutOn(ItemStack stack, EntityPlayer player, EntityMaid maid) {}

    default void onTakeOff(ItemStack stack, EntityPlayer player, EntityMaid maid) {}

    /**
     * Pure snapshot; replacement/shears and player are null on death. Null returns no item.
     * As upstream, this runs before onSpawnTombstone: custom inventory must belong either
     * to this item's NBT or the tombstone, never both. Use the null player to distinguish death.
     */
    default ItemStack getTakeOffItemStack(ItemStack replacement, EntityPlayer player, EntityMaid maid) {
        return getItem() == null ? null : new ItemStack(getItem());
    }

    /** Move custom inventory not already included in the removal snapshot before its data is detached. */
    default void onSpawnTombstone(EntityMaid maid, EntityTombstone tombstone) {}

    default boolean hasBackpackData() {
        return false;
    }

    /** Factory called once per attachment and side; retrieve the cached instance via the maid. */
    default IBackpackData getBackpackData(EntityMaid maid) {
        return null;
    }

    /** Null uses the standard storage page. The GUI handler checks owner, distance and current ID first. */
    default Container createContainer(EntityPlayer player, EntityMaid maid) {
        return null;
    }

    /** Return a GuiScreen matching createContainer; Object keeps client classes out of common descriptors. */
    @SideOnly(Side.CLIENT)
    default Object createClientGui(EntityPlayer player, EntityMaid maid) {
        return null;
    }

    /** Bedrock geometry JSON loaded by the port's existing model loader; null hides the backpack mesh. */
    default ResourceLocation getBackpackModel() {
        return null;
    }

    default ResourceLocation getBackpackTexture() {
        return null;
    }

    /** Additional transform applied to the display item after the built-in placement. */
    @SideOnly(Side.CLIENT)
    default void offsetBackpackItem(EntityMaid maid) {}
}
