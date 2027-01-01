package com.github.tartaricacid.touhoulittlemaid.mixin.client;

import net.minecraft.client.renderer.entity.RenderPainting;
import net.minecraft.entity.item.EntityPainting;
import net.minecraft.util.ResourceLocation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.github.tartaricacid.touhoulittlemaid.client.resource.WineFoxPaintingTexture;
import com.github.tartaricacid.touhoulittlemaid.init.InitPainting;

// PORT: upstream InitPainting — replace only this art's atlas, retaining vanilla geometry and lighting.
@Mixin(RenderPainting.class)
public abstract class PaintingRendererMixin {

    @Inject(
        method = "getEntityTexture(Lnet/minecraft/entity/item/EntityPainting;)Lnet/minecraft/util/ResourceLocation;",
        at = @At("HEAD"),
        cancellable = true)
    private void touhou_little_maid$wineFoxTexture(EntityPainting painting,
        CallbackInfoReturnable<ResourceLocation> callback) {
        if (painting.art == InitPainting.WINE_FOX) {
            callback.setReturnValue(WineFoxPaintingTexture.INSTANCE.getTexture());
        }
    }
}
