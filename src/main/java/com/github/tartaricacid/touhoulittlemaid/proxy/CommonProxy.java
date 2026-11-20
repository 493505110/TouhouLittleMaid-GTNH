package com.github.tartaricacid.touhoulittlemaid.proxy;

import com.github.tartaricacid.touhoulittlemaid.Tags;
import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;

import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartingEvent;

/**
 * Server-side / common proxy. Client-only registrations live in
 * {@link com.github.tartaricacid.touhoulittlemaid.client.ClientProxy}.
 */
public class CommonProxy {

    public void preInit(FMLPreInitializationEvent event) {
        GeneralConfig.load(event.getSuggestedConfigurationFile());
        TouhouLittleMaid.LOGGER.info("Touhou Little Maid {} (GTNH 1.7.10 port) preInit", Tags.VERSION);
    }

    public void init(FMLInitializationEvent event) {}

    public void postInit(FMLPostInitializationEvent event) {}

    public void serverStarting(FMLServerStartingEvent event) {}
}
