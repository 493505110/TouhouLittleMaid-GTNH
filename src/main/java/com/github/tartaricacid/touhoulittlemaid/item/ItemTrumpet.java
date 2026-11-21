package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * PORT: upstream {@code ItemTrumpet}. 1.7.10 has no item cooldown API and no
 * {@code MaidWorldData} (which tracks unloaded maids), so this port recalls only
 * loaded maids and skips the "N maids are not loaded" message and the
 * 200-tick cooldown. The use-duration gate is copied from upstream as-is.
 */
public class ItemTrumpet extends Item {

    private static final int MIN_USE_DURATION = 20;
    private static final int USE_DURATION = 100;

    public ItemTrumpet() {
        setMaxStackSize(1);
        setCreativeTab(ModItems.TAB);
        setUnlocalizedName("touhou_little_maid.trumpet");
        setTextureName(TouhouLittleMaid.MOD_ID + ":trumpet");
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        player.setItemInUse(stack, getMaxItemUseDuration(stack));
        return stack;
    }

    @Override
    public int getMaxItemUseDuration(ItemStack stack) {
        return USE_DURATION;
    }

    @Override
    public void onPlayerStoppedUsing(ItemStack stack, World world, EntityPlayer player, int timeLeft) {
        if (timeLeft < MIN_USE_DURATION || world.isRemote) {
            return;
        }
        List<EntityMaid> maids = world
            .getEntitiesWithinAABB(EntityMaid.class, player.boundingBox.expand(64.0D, 32.0D, 64.0D));
        int recalled = 0;
        for (EntityMaid maid : maids) {
            if (maid.isEntityAlive() && maid.isOwnedBy(player)) {
                teleportToOwner(maid, player);
                recalled++;
            }
        }
        player.addChatMessage(new ChatComponentTranslation("message.touhou_little_maid.trumpet.recalled", recalled));
    }

    private static void teleportToOwner(EntityMaid maid, EntityPlayer player) {
        maid.setHomeMode(false);
        if (maid.ridingEntity != null) {
            maid.mountEntity(null);
        }
        int dx = maid.worldObj.rand.nextInt(3) - 1;
        int dz = maid.worldObj.rand.nextInt(3) - 1;
        maid.setPosition(player.posX + dx, player.posY, player.posZ + dz);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        list.add(StatCollector.translateToLocal("tooltips.touhou_little_maid.trumpet.desc.usage"));
        list.add(StatCollector.translateToLocal("tooltips.touhou_little_maid.trumpet.desc.note"));
    }
}
