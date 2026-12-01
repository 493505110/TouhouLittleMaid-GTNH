package com.github.tartaricacid.touhoulittlemaid.smoke;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;

/** MIT. Independent bootstrap keeps the UI-08 fixture out of the production artifact. */
@Mod(
    modid = "fox_scroll_smoke",
    name = "Fox scroll smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class FoxScrollSmoke {

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        if (FMLCommonHandler.instance()
            .getSide()
            .isClient()) MaidUiFoxSmoke.install();
        else FoxScrollServerSmoke.install();
    }
}
