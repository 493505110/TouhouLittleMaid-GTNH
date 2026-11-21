package com.github.tartaricacid.touhoulittlemaid.proxy;

import com.github.tartaricacid.touhoulittlemaid.Tags;
import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.command.CommandTLM;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.network.NetworkHandler;
import com.github.tartaricacid.touhoulittlemaid.gui.MaidGuiHandler;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.network.MaidConfigMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidConfigMessageHandler;
import com.github.tartaricacid.touhoulittlemaid.network.MaidEquipmentMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidEquipmentMessageHandler;
import com.github.tartaricacid.touhoulittlemaid.network.MaidSkinMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidSkinMessageHandler;
import com.github.tartaricacid.touhoulittlemaid.network.MaidSoundPackMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidSoundPackMessageHandler;
import com.github.tartaricacid.touhoulittlemaid.network.MaidTaskMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidTaskMessageHandler;
import com.github.tartaricacid.touhoulittlemaid.network.MaidToggleTabMessage;
import com.github.tartaricacid.touhoulittlemaid.network.MaidToggleTabMessageHandler;
import com.github.tartaricacid.touhoulittlemaid.task.MaidTasks;

import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartingEvent;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.common.registry.EntityRegistry;
import cpw.mods.fml.relauncher.Side;

/**
 * Server-side / common proxy. Client-only registrations live in
 * {@link com.github.tartaricacid.touhoulittlemaid.client.ClientProxy}.
 */
public class CommonProxy {

    public static final SimpleNetworkWrapper NETWORK = NetworkRegistry.INSTANCE
        .newSimpleChannel(TouhouLittleMaid.MOD_ID);

    public void preInit(FMLPreInitializationEvent event) {
        GeneralConfig.load(event.getSuggestedConfigurationFile());
        NetworkHandler.init();
        registerEntities();
        ModItems.register();
        MaidTasks.register();
        NETWORK.registerMessage(MaidTaskMessageHandler.class, MaidTaskMessage.class, 0, Side.SERVER);
        NETWORK.registerMessage(MaidConfigMessageHandler.class, MaidConfigMessage.class, 1, Side.SERVER);
        NETWORK.registerMessage(MaidToggleTabMessageHandler.class, MaidToggleTabMessage.class, 2, Side.SERVER);
        NETWORK.registerMessage(MaidSkinMessageHandler.class, MaidSkinMessage.class, 3, Side.SERVER);
        NETWORK.registerMessage(MaidSoundPackMessageHandler.class, MaidSoundPackMessage.class, 4, Side.SERVER);
        NETWORK.registerMessage(MaidEquipmentMessageHandler.class, MaidEquipmentMessage.class, 5, Side.CLIENT);
        NetworkRegistry.INSTANCE.registerGuiHandler(TouhouLittleMaid.INSTANCE, new MaidGuiHandler());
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
