package com.github.tartaricacid.touhoulittlemaid.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.util.MaidPotionContainerBridge;
import com.github.tartaricacid.touhoulittlemaid.util.MaidPotionContainerBridge.Scope;

// MIT. PORT: upstream ApplyPotionEffectEvent / Player#interactOn — keep native comparison and completion semantics.
@Mixin(EntityPlayer.class)
public abstract class MaidPotionContainerMixin {

    @Redirect(
        method = "interactWith",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/Entity;interactFirst(Lnet/minecraft/entity/player/EntityPlayer;)Z"),
        require = 1)
    private boolean touhou_little_maid$scopePotionContainer(Entity target, EntityPlayer player) {
        if (!(target instanceof EntityMaid)) return target.interactFirst(player);
        Scope scope = MaidPotionContainerBridge.begin(player);
        boolean handled = false;
        try {
            handled = target.interactFirst(player);
            return handled;
        } finally {
            MaidPotionContainerBridge.complete(scope, handled);
            MaidPotionContainerBridge.end(scope);
        }
    }

    @Redirect(
        method = "interactWith",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/player/EntityPlayer;getCurrentEquippedItem()Lnet/minecraft/item/ItemStack;",
            ordinal = 1),
        require = 1)
    private ItemStack touhou_little_maid$compareOriginalPotion(EntityPlayer player) {
        Scope scope = MaidPotionContainerBridge.beginNativeCompletion(player);
        return scope == null ? player.getCurrentEquippedItem() : scope.original();
    }

    @Redirect(
        method = "interactWith",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/player/EntityPlayer;destroyCurrentEquippedItem()V",
            ordinal = 1),
        require = 1)
    private void touhou_little_maid$destroyOriginalPotion(EntityPlayer player) {
        Scope scope = MaidPotionContainerBridge.takeDestroying(player);
        if (scope == null) player.destroyCurrentEquippedItem();
        else scope.destroyOriginal();
    }
}
