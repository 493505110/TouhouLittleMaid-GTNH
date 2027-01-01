package com.github.tartaricacid.touhoulittlemaid.gui;

import net.minecraft.client.gui.inventory.GuiChest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.ContainerChest;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.api.backpack.IMaidBackpack;
import com.github.tartaricacid.touhoulittlemaid.api.task.IAttackTask;
import com.github.tartaricacid.touhoulittlemaid.client.gui.GuiChair;
import com.github.tartaricacid.touhoulittlemaid.client.gui.GuiPicnicBasket;
import com.github.tartaricacid.touhoulittlemaid.client.gui.GuiWirelessIO;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackManager;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ItemPicnicBasket;
import com.github.tartaricacid.touhoulittlemaid.item.ItemWirelessIO;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntitySnackCabinet;

import cpw.mods.fml.common.network.IGuiHandler;

/**
 * 1.7.10 replacement for upstream's MenuProvider/NetworkHooks.openScreen.
 * The maid entity id travels in the x coordinate, the GUI id selects the tab
 * (main / task config / maid config) like upstream {@code TabIndex}.
 */
public class MaidGuiHandler implements IGuiHandler {

    public static final int MAIN = 0;
    public static final int TASK_CONFIG = 1;
    public static final int MAID_CONFIG = 2;
    /** Block GUI: the x/y/z arguments are the block coordinates. */
    public static final int SNACK_CABINET = 3;
    /** Chair GUI: the x coordinate is the chair entity id. */
    public static final int CHAIR = 4;
    /** Picnic basket GUI: the x coordinate is the hotbar slot holding it. */
    public static final int PICNIC_BASKET = 5;
    /** Wireless IO GUI: the x coordinate is the hotbar slot holding it. */
    public static final int WIRELESS_IO = 6;
    /** Maid GUI: x is the entity id, y is the backpack's item id. */
    public static final int BACKPACK = 7;
    public static final int MAID_BEACON = 8;
    public static final int MODEL_SWITCHER = 9;
    /** Maid GUI: x is the entity id, y is the server's unlocked accessory slot count. */
    public static final int BAUBLE = 10;
    public static final int ATTACK_CONFIG = 11;
    /** Kept for older call sites. */
    public static final int MAID_GUI = MAIN;

    public static int taskConfigId(EntityMaid maid) {
        return maid.getTask() instanceof IAttackTask ? ATTACK_CONFIG : TASK_CONFIG;
    }

    @Override
    public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (id == MODEL_SWITCHER) {
            TileEntity tile = world.getTileEntity(x, y, z);
            return tile instanceof com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityModelSwitcher switcher
                && switcher.canEdit(player) ? new ModelSwitcherContainer(switcher) : null;
        }
        if (id == MAID_BEACON) {
            TileEntity tile = world.getTileEntity(x, y, z);
            return tile instanceof com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityMaidBeacon beacon
                ? new MaidBeaconContainer(beacon)
                : null;
        }
        if (id == SNACK_CABINET) {
            TileEntity tile = world.getTileEntity(x, y, z);
            return tile instanceof TileEntitySnackCabinet
                ? new ContainerChest(player.inventory, (TileEntitySnackCabinet) tile)
                : null;
        }
        if (id == CHAIR) {
            Entity entity = world.getEntityByID(x);
            return entity instanceof EntityChair chair ? new ChairContainer(chair) : null;
        }
        if (id == PICNIC_BASKET) {
            ItemStack basket = basketAt(player, x);
            return basket != null ? new PicnicBasketContainer(player.inventory, basket, x) : null;
        }
        if (id == WIRELESS_IO) {
            ItemStack wirelessIO = wirelessAt(player, x);
            return wirelessIO != null ? new WirelessIOContainer(player.inventory, wirelessIO, x) : null;
        }
        EntityMaid maid = findMaid(world, x);
        if (maid == null) {
            return null;
        }
        switch (id) {
            case ATTACK_CONFIG:
                AttackTaskConfigContainer attack = new AttackTaskConfigContainer(player.inventory, maid);
                return attack.canInteractWith(player) ? attack : null;
            case BAUBLE:
                if (y != maid.getBaubleInventory()
                    .getUnlockedSlots()) {
                    return null;
                }
                MaidBaubleContainer bauble = new MaidBaubleContainer(player.inventory, maid, y);
                return bauble.canInteractWith(player) ? bauble : null;
            case MAIN:
                return new MaidContainer(player.inventory, maid);
            case TASK_CONFIG:
                return new MaidTaskConfigContainer(player.inventory, maid);
            case MAID_CONFIG:
                return new MaidConfigContainer(player.inventory, maid);
            case BACKPACK:
                IMaidBackpack backpack = BackpackManager.find(Item.getItemById(y));
                if (backpack != null && backpack.getId()
                    .equals(maid.getMaidBackpackId())
                    && maid.isEntityAlive()
                    && maid.isOwnedBy(player)
                    && player.getDistanceSqToEntity(maid) <= 64.0D) {
                    Container custom = backpack.createContainer(player, maid);
                    return custom == null ? new MaidBackpackContainer(player.inventory, maid, backpack)
                        : custom.canInteractWith(player) ? custom : null;
                }
                return null;
            default:
                return null;
        }
    }

    @Override
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        if (id == MODEL_SWITCHER) {
            TileEntity tile = world.getTileEntity(x, y, z);
            return tile instanceof com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityModelSwitcher switcher
                ? new com.github.tartaricacid.touhoulittlemaid.client.gui.GuiModelSwitcher(switcher)
                : null;
        }
        if (id == MAID_BEACON) {
            TileEntity tile = world.getTileEntity(x, y, z);
            return tile instanceof com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityMaidBeacon beacon
                ? new com.github.tartaricacid.touhoulittlemaid.client.gui.GuiMaidBeacon(beacon)
                : null;
        }
        if (id == SNACK_CABINET) {
            TileEntity tile = world.getTileEntity(x, y, z);
            return tile instanceof TileEntitySnackCabinet
                ? new GuiChest(player.inventory, (TileEntitySnackCabinet) tile)
                : null;
        }
        if (id == CHAIR) {
            Entity entity = world.getEntityByID(x);
            return entity instanceof EntityChair chair ? new GuiChair(chair) : null;
        }
        if (id == PICNIC_BASKET) {
            ItemStack basket = basketAt(player, x);
            return basket != null ? new GuiPicnicBasket(player.inventory, basket, x) : null;
        }
        if (id == WIRELESS_IO) {
            ItemStack wirelessIO = wirelessAt(player, x);
            return wirelessIO != null ? new GuiWirelessIO(player.inventory, wirelessIO, x) : null;
        }
        EntityMaid maid = findMaid(world, x);
        if (maid == null) {
            return null;
        }
        switch (id) {
            case ATTACK_CONFIG:
                return new GuiMaidAttackConfig(player.inventory, maid);
            case BAUBLE:
                return y == 10 || y == 20 || y == 30 ? new GuiMaid(player.inventory, maid, y) : null;
            case MAIN:
                return new GuiMaid(player.inventory, maid);
            case TASK_CONFIG:
                return new GuiMaidTaskConfig(player.inventory, maid);
            case MAID_CONFIG:
                return new GuiMaidConfig(player.inventory, maid);
            case BACKPACK:
                IMaidBackpack backpack = BackpackManager.find(Item.getItemById(y));
                if (backpack == null || !backpack.getId()
                    .equals(maid.getMaidBackpackId())
                    || !maid.isEntityAlive()
                    || !maid.isOwnedBy(player)
                    || player.getDistanceSqToEntity(maid) > 64.0D) {
                    return null;
                }
                Object custom = backpack.createClientGui(player, maid);
                return custom == null ? new GuiMaid(player.inventory, maid, backpack) : custom;
            default:
                return null;
        }
    }

    private static EntityMaid findMaid(World world, int entityId) {
        Entity entity = world.getEntityByID(entityId);
        return entity instanceof EntityMaid ? (EntityMaid) entity : null;
    }

    private static ItemStack basketAt(EntityPlayer player, int slot) {
        if (slot < 0 || slot > 8) {
            return null;
        }
        ItemStack stack = player.inventory.getStackInSlot(slot);
        return ItemPicnicBasket.isBasket(stack) ? stack : null;
    }

    private static ItemStack wirelessAt(EntityPlayer player, int slot) {
        if (slot < 0 || slot > 8) {
            return null;
        }
        ItemStack stack = player.inventory.getStackInSlot(slot);
        return ItemWirelessIO.isWirelessIO(stack) ? stack : null;
    }
}
