package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * PORT: upstream {@code item/ItemFilm.java}. A film stores a stripped-down
 * maid snapshot (no inventory, equipment or experience) and is the altar
 * ingredient for a maid smart slab.
 */
public class ItemFilm extends AbstractStoreMaidItem {

    public ItemFilm() {
        super("film");
        setMaxStackSize(1);
    }

    /** Strips gameplay data from the snapshot and stores it on a fresh film. */
    public static ItemStack maidToFilm(EntityMaid maid) {
        ItemStack film = new ItemStack(ModItems.FILM);
        NBTTagCompound data = new NBTTagCompound();
        maid.writeToNBT(data);
        data.removeTag("Pos");
        data.removeTag("Motion");
        data.removeTag("Rotation");
        data.removeTag("FallDistance");
        data.removeTag("Fire");
        data.removeTag("Air");
        data.removeTag("Equipment");
        // The inventory is stored separately (tombstone or death drops); keeping
        // it in the film would duplicate the maid's items on rebirth.
        data.removeTag("MaidInventory");
        data.removeTag("Leash");
        data.removeTag("Health");
        data.removeTag("HurtTime");
        data.removeTag("DeathTime");
        data.removeTag("HurtByTimestamp");
        setMaidData(film, data);
        return film;
    }

    /** Restores the maid stored in {@code film} at the given block. */
    public static void filmToMaid(ItemStack film, World world, int x, int y, int z, EntityPlayer player) {
        if (!hasMaidData(film)) {
            if (!world.isRemote) {
                player.addChatMessage(new ChatComponentTranslation("tooltips.touhou_little_maid.film.no_data.desc"));
            }
            return;
        }
        if (!world.isRemote) {
            spawnMaid(world, getMaidData(film), x + 0.5, y, z + 0.5);
            world.playSoundEffect(x + 0.5, y, z + 0.5, "random.splash", 1.0F, 0.9F);
        }
        film.stackSize--;
    }

    @Override
    public boolean hasEffect(ItemStack stack) {
        return true;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        if (!hasMaidData(stack)) {
            list.add(
                EnumChatFormatting.DARK_RED
                    + StatCollector.translateToLocal("tooltips.touhou_little_maid.film.no_data.desc"));
        }
    }
}
