package com.github.tartaricacid.touhoulittlemaid.util;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemSlab;
import net.minecraft.item.ItemSnow;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayer;

import com.mojang.authlib.GameProfile;

/** MIT. PORT: upstream EntityMaid#placeItemBlock with 1.7.10 placement hooks. */
public final class MaidBlockPlacement {

    private static final GameProfile PLACEMENT_PROFILE = new GameProfile(
        UUID.nameUUIDFromBytes("touhou_little_maid:block_placement".getBytes(StandardCharsets.UTF_8)),
        "[TLMPlacement]");

    private MaidBlockPlacement() {}

    public static boolean place(World world, int x, int y, int z, ItemStack stack) {
        if (!(world instanceof WorldServer server) || world.isRemote
            || stack == null
            || stack.stackSize <= 0
            || !(stack.getItem() instanceof ItemBlock itemBlock)) {
            return false;
        }
        // The upstream null-player context looks NORTH. Old callbacks require a player,
        // so use an unspawned, uncached actor, independent of the maid and her owner.
        FakePlayer actor = new FakePlayer(server, PLACEMENT_PROFILE);
        actor.setPositionAndRotation(x + 0.5D, y, z + 4.5D, 180.0F, 0.0F);
        actor.rotationYawHead = 180.0F;
        actor.renderYawOffset = 180.0F;
        actor.inventory.setInventorySlotContents(0, stack);

        if (isVanillaLayerItem(itemBlock)) {
            // Native slab/snow merging lives in onItemUse rather than block state hooks.
            // Only these exact vanilla implementations guarantee consumption on success;
            // they can return true after a failed merge, so also inspect their detached stack.
            int count = stack.stackSize;
            return itemBlock.onItemUse(stack, actor, world, x, y, z, 1, 0.5F, 1.0F, 0.5F) && stack.stackSize < count;
        }

        int clickedY = y;
        if (!world.getBlock(x, y, z)
            .isReplaceable(world, x, y, z)) {
            y++;
        }
        Block block = itemBlock.field_150939_a;
        if (y < 0 || y >= world.getHeight()
            || !world.blockExists(x, y, z)
            || !world.canPlaceEntityOnSide(block, x, y, z, false, 1, null, stack)) {
            return false;
        }
        // The world-space hit remains on the originally clicked block's upper face.
        float hitY = clickedY + 1 - y;
        int metadata = block
            .onBlockPlaced(world, x, y, z, 1, 0.5F, hitY, 0.5F, itemBlock.getMetadata(stack.getItemDamage()));
        if (!itemBlock.placeBlockAt(stack, actor, world, x, y, z, 1, 0.5F, hitY, 0.5F, metadata)) {
            return false;
        }
        world.playSoundEffect(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            block.stepSound.func_150496_b(),
            (block.stepSound.getVolume() + 1.0F) / 2.0F,
            block.stepSound.getPitch() * 0.8F);
        stack.stackSize = Math.max(0, stack.stackSize - 1);
        return true;
    }

    private static boolean isVanillaLayerItem(ItemBlock item) {
        return item.getClass() == ItemSlab.class
            && (item == Item.getItemFromBlock(Blocks.stone_slab) || item == Item.getItemFromBlock(Blocks.wooden_slab))
            || item.getClass() == ItemSnow.class && item == Item.getItemFromBlock(Blocks.snow_layer);
    }
}
