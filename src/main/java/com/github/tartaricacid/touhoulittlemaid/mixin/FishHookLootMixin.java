package com.github.tartaricacid.touhoulittlemaid.mixin;

import java.util.List;
import java.util.Random;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityFishHook;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.github.tartaricacid.touhoulittlemaid.loot.PowerPointLoot;

// PORT: upstream GlobalLootModifier#fishing_power_point — preserve junk and append the independent reward.
@Mixin(EntityFishHook.class)
public abstract class FishHookLootMixin {

    @Redirect(
        method = "func_146033_f",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraftforge/common/FishingHooks;getRandomFishable(Ljava/util/Random;FII)Lnet/minecraft/item/ItemStack;",
            remap = false))
    private ItemStack touhou_little_maid$addFishingLoot(Random random, float chance, int luck, int lure) {
        List<ItemStack> loot = PowerPointLoot.getFishingLoot(random, chance, luck, lure);
        EntityFishHook hook = (EntityFishHook) (Object) this;
        EntityPlayer owner = hook.field_146042_b;
        if (!hook.worldObj.isRemote && owner != null) {
            for (int index = 1; index < loot.size(); index++) {
                EntityItem drop = new EntityItem(hook.worldObj, hook.posX, hook.posY, hook.posZ, loot.get(index));
                double dx = owner.posX - hook.posX;
                double dy = owner.posY - hook.posY;
                double dz = owner.posZ - hook.posZ;
                double distance = MathHelper.sqrt_double(dx * dx + dy * dy + dz * dz);
                drop.motionX = dx * 0.1D;
                drop.motionY = dy * 0.1D + Math.sqrt(distance) * 0.08D;
                drop.motionZ = dz * 0.1D;
                hook.worldObj.spawnEntityInWorld(drop);
                hook.worldObj.spawnEntityInWorld(
                    new EntityXPOrb(hook.worldObj, owner.posX, owner.posY + 0.5D, owner.posZ, 1 + random.nextInt(6)));
            }
        }
        return loot.isEmpty() ? null : loot.get(0);
    }
}
