// MIT. Notify the embedded book only after native synchronized statistics have been applied.
package com.github.tartaricacid.touhoulittlemaid.mixin.client;

import net.minecraft.client.network.NetHandlerPlayClient;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.github.tartaricacid.touhoulittlemaid.patchouli.client.handler.BookToastHandler;

@Mixin(NetHandlerPlayClient.class)
public abstract class PatchouliStatisticsMixin {

    @Unique
    private boolean touhou_little_maid$receivedStatistics;

    @Inject(method = "handleStatistics", at = @At("RETURN"))
    private void touhou_little_maid$bookStatistics(CallbackInfo callback) {
        BookToastHandler.statisticsUpdated(!touhou_little_maid$receivedStatistics);
        touhou_little_maid$receivedStatistics = true;
    }
}
