package com.github.tartaricacid.touhoulittlemaid;

import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.github.tartaricacid.touhoulittlemaid.api.ILittleMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLMissingMappingsEvent;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartingEvent;
import cpw.mods.fml.common.event.FMLServerStoppedEvent;
import cpw.mods.fml.common.registry.GameRegistry;

/**
 * Main entry point of the unofficial 1.7.10 / GTNH port of Touhou Little Maid.
 *
 * <p>
 * Upstream reference: TartaricAcid/TouhouLittleMaid, branch {@code 1.20},
 * version {@code 1.5.3-forge+mc1.20.1}.
 * </p>
 */
@Mod(
    modid = TouhouLittleMaid.MOD_ID,
    name = TouhouLittleMaid.MOD_NAME,
    version = Tags.VERSION,
    acceptedMinecraftVersions = "[1.7.10]",
    dependencies = "required-after:gtnhlib",
    guiFactory = "com.github.tartaricacid.touhoulittlemaid.compat.cloth.ClothConfigGuiFactory")
public class TouhouLittleMaid {

    public static final String MOD_ID = "touhou_little_maid";
    public static final String MOD_NAME = "Touhou Little Maid";
    public static final Logger LOGGER = LogManager.getLogger(MOD_ID);
    public static List<ILittleMaid> EXTENSIONS = List.of();

    /** FML instantiates the mod class once; entity registration needs the instance. */
    public static TouhouLittleMaid INSTANCE;

    public TouhouLittleMaid() {
        INSTANCE = this;
    }

    @SidedProxy(
        clientSide = "com.github.tartaricacid.touhoulittlemaid.client.ClientProxy",
        serverSide = "com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy")
    public static CommonProxy PROXY;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        PROXY.preInit(event);
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        PROXY.init(event);
    }

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        PROXY.postInit(event);
    }

    @Mod.EventHandler
    public void missingMappings(FMLMissingMappingsEvent event) {
        for (FMLMissingMappingsEvent.MissingMapping mapping : event.get()) {
            if (mapping.type == GameRegistry.Type.ITEM && mapping.name.equals(MOD_ID + ":picnic_mat")) {
                mapping.remap(ModItems.PICNIC_BASKET);
            }
        }
    }

    @Mod.EventHandler
    public void serverStarting(FMLServerStartingEvent event) {
        PROXY.serverStarting(event);
    }

    @Mod.EventHandler
    public void serverStopped(FMLServerStoppedEvent event) {
        com.github.tartaricacid.touhoulittlemaid.world.backups.MaidBackupsManager.awaitPendingWrites();
    }
}
