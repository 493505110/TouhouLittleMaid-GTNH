package com.github.tartaricacid.touhoulittlemaid.smoke;

import com.github.tartaricacid.touhoulittlemaid.api.ILittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.LittleMaidExtension;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackManager;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;

/** MIT. Independent test addon, not a published third-party integration. */
@Mod(
    modid = "tlm_independent_backpack_addon",
    name = "Independent backpack contract fixture",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
@LittleMaidExtension
public final class IndependentBackpackAddon implements ILittleMaid {

    public static int discoveredCallbacks;

    public IndependentBackpackAddon() {}

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        BackpackExtensionFixture.registerItems();
    }

    @Override
    public void addMaidBackpack(BackpackManager manager) {
        if (++discoveredCallbacks != 1) throw new AssertionError("Independent addon callback repeated");
        BackpackExtensionFixture.registerBackpack();
        System.out.println(
            "REAL_COMPAT_INDEPENDENT_ADDON_DISCOVERED source=" + getClass().getProtectionDomain()
                .getCodeSource()
                .getLocation());
    }
}
