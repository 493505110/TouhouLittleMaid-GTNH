package com.github.tartaricacid.touhoulittlemaid.client;

import java.io.File;

import net.minecraft.client.Minecraft;

import com.github.tartaricacid.touhoulittlemaid.client.animation.molang.MaidMolangBindings;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderMaid;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModels;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.GeckoLib;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.particles.BedrockLibrary;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.common.event.FMLInitializationEvent;

/**
 * Client-only proxy. Rendering, model loading and client key bindings are
 * registered here.
 */
public class ClientProxy extends CommonProxy {

    @Override
    public void init(FMLInitializationEvent event) {
        super.init(event);
        // GeckoLibCache's reload listener dereferences BedrockLibrary.instance,
        // so create it before registering the listener.
        if (BedrockLibrary.instance == null) {
            new BedrockLibrary(
                new File(Minecraft.getMinecraft().mcDataDir, "config/touhou_little_maid/geckolib_particles"));
        }
        GeckoLib.initialize();
        MaidMolangBindings.init();
        MaidModels.init();
        RenderingRegistry.registerEntityRenderingHandler(EntityMaid.class, new RenderMaid());
    }
}
