package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.entity.EntityList;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidAndItemTransformEvent;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.init.InitSounds;
import com.github.tartaricacid.touhoulittlemaid.inventory.handler.BaubleInventory;
import com.github.tartaricacid.touhoulittlemaid.network.MaidReleaseParticleMessage;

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
        maid.setHomeMode(false);
        maid.writeToNBT(data);
        stripDeathData(data);
        // PORT: upstream ItemFilm always writes the base maid type, including for subclass deaths.
        String id = EntityList.classToStringMapping.get(EntityMaid.class);
        if (id != null) {
            data.setString("id", id);
        }
        storeMaidData(film, maid, data);
        return film;
    }

    /** Also sanitize old films written before the 1.7.10 HealF field was handled. */
    public static NBTTagCompound getRebornData(ItemStack film) {
        NBTTagCompound data = getMaidData(film);
        // Films from releases before entity IDs were written had already stripped MaidExperience,
        // so the generic photo migration cannot identify them. Their stable maid identity fields
        // still distinguish those snapshots from empty or unrelated NBT.
        if (!data.hasKey("id") && data.hasKey("UUIDMost", 4)
            && data.hasKey("UUIDLeast", 4)
            && data.hasKey("MaidSkin", 8)
            && data.hasKey("MaidFlags", 99)) {
            String maidId = EntityList.classToStringMapping.get(EntityMaid.class);
            if (maidId != null) data.setString("id", maidId);
        }
        stripDeathData(data);
        return data;
    }

    private static void stripDeathData(NBTTagCompound data) {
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
        data.removeTag(BaubleInventory.NBT_KEY);
        data.removeTag("MaidExperience");
        data.removeTag("MaidBackpack");
        data.removeTag("ActiveEffects");
        data.removeTag("Riding");
        // PORT: MaidFlags bit 0 is home mode; resurrection resumes following.
        data.setByte("MaidFlags", (byte) (data.getByte("MaidFlags") & ~1));
        data.removeTag(EntityMaid.FURNACE_BACKPACK_NBT);
        data.removeTag(EntityMaid.TANK_BACKPACK_NBT);
        data.removeTag("Leash");
        data.removeTag("Health");
        data.removeTag("HealF");
        data.removeTag("HurtTime");
        data.removeTag("DeathTime");
        data.removeTag("HurtByTimestamp");
    }

    /** Restores the maid stored in {@code film} at the given block. */
    public static boolean filmToMaid(ItemStack film, World world, int x, int y, int z, EntityPlayer player) {
        if (!hasMaidData(film)) {
            if (!world.isRemote) {
                player.addChatMessage(new ChatComponentTranslation("tooltips.touhou_little_maid.film.no_data.desc"));
            }
            return false;
        }
        NBTTagCompound data = getRebornData(film);
        if (!hasMaidEntityId(data)) {
            if (!world.isRemote) {
                player.addChatMessage(new ChatComponentTranslation("tooltips.touhou_little_maid.film.no_data.desc"));
            }
            return false;
        }
        if (!world.isRemote) {
            // PORT: upstream ItemFilm#filmToMaid consumes after attempting addFreshEntity, even if Forge rejects it.
            // Films restore only living/maid data, like readAdditionalSaveData upstream. A resurrection
            // keeps the new constructor UUID rather than loading the dead entity's root identity.
            EntityMaid maid = new EntityMaid(world);
            MinecraftForge.EVENT_BUS.post(new MaidAndItemTransformEvent.ToMaid(maid, film, data));
            readMaidAdditionalData(maid, data);
            maid.setPosition(x, y, z);
            boolean joined = addMaidToWorld(maid);
            // The upstream entity-ID packet naturally produces no burst if Forge rejected the maid.
            if (joined) MaidReleaseParticleMessage.sendToNearby(world, x, y, z);
            // The upstream BlockPos sound overload uses the centre of all three block axes.
            world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, InitSounds.ALTAR_CRAFT, 1.0F, 1.0F);
            film.stackSize--;
        }
        return true;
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
