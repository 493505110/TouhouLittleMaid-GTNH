package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.util.List;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.ForgeDirection;

import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.block.multiblock.MultiBlockAltar;
import com.github.tartaricacid.touhoulittlemaid.capability.PowerCapability;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBox;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityAltar;
import com.github.tartaricacid.touhoulittlemaid.util.MultiBlockStructure;

/** MIT. P2 survival altar: real block activation, failed spawn, ingredients, box and dismantling. */
final class MaidContentSmoke {

    private MaidContentSmoke() {}

    static void run(WorldServer world, EntityPlayer player) {
        player.inventory.currentItem = 0;
        int ox = -20;
        int oy = 80;
        int oz = -20;
        MultiBlockAltar altar = new MultiBlockAltar();
        ForgeDirection dir = ForgeDirection.WEST;
        MultiBlockStructure structure = altar.getStructure(dir);
        for (int x = 0; x < 8; x++) {
            for (int y = 0; y < 6; y++) {
                for (int z = 0; z < 8; z++) {
                    int cell = structure.get(x, y, z);
                    if (cell == MultiBlockStructure.TORII) world.setBlock(ox + x, oy + y, oz + z, Blocks.wool, 14, 3);
                    if (cell == MultiBlockStructure.PILLAR) world.setBlock(ox + x, oy + y, oz + z, Blocks.log, 1, 3);
                }
            }
        }
        check(altar.isMatch(world, ox, oy, oz, dir, structure), "recognize altar");
        altar.build(world, ox, oy, oz, dir, structure);
        int[] origin = altar.getCenterOffset(dir);
        TileEntityAltar core = (TileEntityAltar) world.getTileEntity(ox - origin[0], oy - origin[1], oz - origin[2]);
        check(core != null && core.isRender(), "render core");
        int[] slots = core.getCanPlaceItemPosList();
        check(slots.length == 18, "six slots");
        AxisAlignedBB area = AxisAlignedBB.getBoundingBox(ox - 1, oy - 1, oz - 1, ox + 9, oy + 8, oz + 9);

        ItemStack[] items = { new ItemStack(Items.diamond), new ItemStack(Items.dye, 1, 4),
            new ItemStack(Items.gold_ingot), new ItemStack(Items.redstone), new ItemStack(Items.iron_ingot),
            new ItemStack(Items.coal) };
        PowerCapability.set(player, 1.0F);
        world.setBlock(ox + 4, oy + 2, oz + 4, Blocks.stone);
        for (int i = 0; i < 6; i++) {
            player.inventory.setInventorySlotContents(0, items[i]);
            ModBlocks.ALTAR
                .onBlockActivated(world, slots[3 * i], slots[3 * i + 1], slots[3 * i + 2], player, 1, 0, 0, 0);
        }
        check(PowerCapability.get(player) == 1.0F, "blocked spawn preserves P points");
        check(
            world.getEntitiesWithinAABB(EntityBox.class, area)
                .isEmpty(),
            "blocked spawn leaves no box");
        for (int i = 0; i < 6; i++) {
            TileEntityAltar slot = (TileEntityAltar) world
                .getTileEntity(slots[i * 3], slots[i * 3 + 1], slots[i * 3 + 2]);
            check(slot.getStorageItem() != null, "blocked spawn preserves ingredient " + i);
        }

        world.setBlockToAir(ox + 4, oy + 2, oz + 4);
        player.inventory.setInventorySlotContents(0, new ItemStack(Items.stick));
        ModBlocks.ALTAR.onBlockActivated(world, slots[0], slots[1], slots[2], player, 1, 0, 0, 0);
        check(PowerCapability.get(player) == 0.5F, "craft cost");
        List boxes = world.getEntitiesWithinAABB(EntityBox.class, area);
        check(boxes.size() == 1, "one summon box");
        EntityBox box = (EntityBox) boxes.get(0);
        check(box.posX == ox + 4 && box.posZ == oz + 4, "negative-coordinate spawn is centred");
        for (int i = 0; i < 6; i++) {
            TileEntityAltar slot = (TileEntityAltar) world
                .getTileEntity(slots[i * 3], slots[i * 3 + 1], slots[i * 3 + 2]);
            check(slot.getStorageItem() == null, "spent ingredient " + i);
        }

        box.interactFirst(player);
        check(box.getStage() == EntityBox.OPEN, "first opening");
        List maids = world.getEntitiesWithinAABB(EntityMaid.class, area);
        check(maids.size() == 1 && !((EntityMaid) maids.get(0)).isTamed(), "release one untamed maid");
        NBTTagCompound tag = new NBTTagCompound();
        box.writeToNBT(tag);
        EntityBox reloaded = new EntityBox(world);
        reloaded.readFromNBT(tag);
        check(reloaded.getStage() == EntityBox.OPEN && reloaded.getColorIndex() == box.getColorIndex(), "save state");
        reloaded.interactFirst(player);
        reloaded.interactFirst(player);
        check(
            reloaded.isDead && world.getEntitiesWithinAABB(EntityMaid.class, area)
                .size() == 1,
            "no duplicate maid");

        for (int i = 0; i < 6; i++) {
            TileEntityAltar slot = (TileEntityAltar) world
                .getTileEntity(slots[i * 3], slots[i * 3 + 1], slots[i * 3 + 2]);
            slot.setInventorySlotContents(0, new ItemStack(Items.stick));
        }
        int[] cells = core.getBlockPosList();
        int count = world.getEntitiesWithinAABB(EntityItem.class, area)
            .size();
        ModBlocks.ALTAR.removedByPlayer(world, player, slots[0], slots[1], slots[2], true);
        for (int i = 0; i < cells.length; i += 3) {
            int x = cells[i], y = cells[i + 1], z = cells[i + 2];
            if (x == slots[0] && y == slots[1] && z == slots[2]) {
                check(world.isAirBlock(x, y, z), "removed position");
            } else {
                check(world.getBlock(x, y, z) != ModBlocks.ALTAR && !world.isAirBlock(x, y, z), "restore cell");
            }
        }
        check(
            world.getEntitiesWithinAABB(EntityItem.class, area)
                .size() - count == 7,
            "six ingredients and one block dropped");
    }

    private static void check(boolean state, String note) {
        if (!state) throw new AssertionError(note);
    }
}
