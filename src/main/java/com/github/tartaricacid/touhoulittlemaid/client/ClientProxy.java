package com.github.tartaricacid.touhoulittlemaid.client;

import com.github.tartaricacid.touhoulittlemaid.client.animation.molang.MaidMolangBindings;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderMaid;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModels;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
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
        MaidMolangBindings.init();
        MaidModels.init();
        RenderingRegistry.registerEntityRenderingHandler(EntityMaid.class, new RenderMaid());
    }
}
