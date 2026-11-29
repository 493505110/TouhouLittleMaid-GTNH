package com.github.tartaricacid.touhoulittlemaid.init;

import net.minecraft.entity.item.EntityPainting;
import net.minecraftforge.common.util.EnumHelper;

// PORT: upstream init/InitPainting — Forge EnumArt keeps vanilla placement, drops, NBT and spawn packets.
public final class InitPainting {

    public static EntityPainting.EnumArt WINE_FOX;

    private InitPainting() {}

    public static void register() {
        // S10PacketSpawnPainting reads at most EnumArt.maxArtTitleLength (13) characters.
        WINE_FOX = EnumHelper.addArt("TOUHOU_LITTLE_MAID_WINE_FOX", "tlm_wine_fox", 32, 48, 0, 0);
        if (WINE_FOX == null) {
            throw new IllegalStateException("Could not register the wine fox painting");
        }
    }
}
