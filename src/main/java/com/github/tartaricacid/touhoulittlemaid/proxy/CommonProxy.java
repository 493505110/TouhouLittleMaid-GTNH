package com.github.tartaricacid.touhoulittlemaid.proxy;

import com.github.tartaricacid.touhoulittlemaid.Tags;
import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.command.CommandTLM;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartingEvent;
import cpw.mods.fml.common.registry.EntityRegistry;

/**
 * Server-side / common proxy. Client-only registrations live in
 * {@link com.github.tartaricacid.touhoulittlemaid.client.ClientProxy}.
 */
public class CommonProxy {

    public void preInit(FMLPreInitializationEvent event) {
        GeneralConfig.load(event.getSuggestedConfigurationFile());
        registerEntities();
        TouhouLittleMaid.LOGGER.info("Touhou Little Maid {} (GTNH 1.7.10 port) preInit", Tags.VERSION);
    }

    protected void registerEntities() {
        // 80 blocks tracking range, 3 updates per second, send velocity.
        EntityRegistry.registerModEntity(EntityMaid.class, "maid", 0, TouhouLittleMaid.INSTANCE, 80, 3, true);
    }

    public void init(FMLInitializationEvent event) {}

    public void postInit(FMLPostInitializationEvent event) {}

    public void serverStarting(FMLServerStartingEvent event) {
        event.registerServerCommand(new CommandTLM());
    }
}
