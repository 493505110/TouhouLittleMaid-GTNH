package com.github.tartaricacid.touhoulittlemaid.item.bauble;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.api.bauble.BaubleManager;
import com.github.tartaricacid.touhoulittlemaid.api.bauble.IMaidBauble;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;
import com.github.tartaricacid.touhoulittlemaid.inventory.handler.BaubleInventory;

import cpw.mods.fml.common.registry.GameRegistry;

// PORT: upstream item/bauble/UndyingTotemBauble — bind the optional Et Futurum item and use 1.7.10 particles.
public final class UndyingTotemBauble implements IMaidBauble {

    private static Item totem;

    private UndyingTotemBauble() {}

    public static void register() {
        totem = GameRegistry.findItem("etfuturum", "totem_of_undying");
        if (totem != null) {
            BaubleManager.bind(totem, new UndyingTotemBauble());
        }
    }

    public static boolean isEquipped(BaubleInventory inventory) {
        return inventory.findEquipped(totem) >= 0;
    }

    @Override
    public boolean onDeath(EntityMaid maid, ItemStack baubleItem, DamageSource source) {
        if (source == null || source.canHarmInCreative()) {
            return false;
        }
        BaubleInventory inventory = maid.getBaubleInventory();
        int slot = inventory.findEquipped(baubleItem.getItem());
        if (slot < 0) {
            return false;
        }
        inventory.decrStackSize(slot, 1);
        maid.setHealth(1.0F);
        maid.clearActivePotions();
        maid.addPotionEffect(new PotionEffect(Potion.regeneration.id, 900, 1));
        maid.addPotionEffect(new PotionEffect(Potion.field_76444_x.id, 100, 1));
        maid.addPotionEffect(new PotionEffect(Potion.fireResistance.id, 800, 0));
        if (maid.worldObj instanceof WorldServer server) {
            server.func_147487_a("happyVillager", maid.posX, maid.posY + 0.8D, maid.posZ, 30, 0.3D, 0.5D, 0.3D, 0.0D);
            server.playSoundEffect(maid.posX, maid.posY, maid.posZ, "random.levelup", 1.0F, 1.0F);
        }
        MaidAchievements.USE_UNDEAD_BAUBLE.award(maid.getOwner());
        return true;
    }
}
