package com.github.tartaricacid.touhoulittlemaid.client;

import net.minecraft.item.Item;
import net.minecraftforge.client.MinecraftForgeClient;

import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.client.model.geo.MaidAssetLoader;
import com.github.tartaricacid.touhoulittlemaid.client.model.geo.MaidGeoModel;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderEntityBroom;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderEntityChair;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderEntityFairy;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderEntityPowerPoint;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderEntitySit;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderEntityThrowPowerPoint;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderEntityTombstone;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderMaid;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.item.GarageKitItemRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.item.GeoBlockItemRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity.BlockJoyRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity.TileEntityAltarRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity.TileEntityCChessRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity.TileEntityGarageKitRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity.TileEntityGomokuRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity.TileEntityMaidBedRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity.TileEntityPicnicMatRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity.TileEntityShrineRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity.TileEntitySnackCabinetRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity.TileEntityStatueRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity.TileEntityWChessRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroom;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityPowerPoint;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityTombstone;
import com.github.tartaricacid.touhoulittlemaid.entity.monster.EntityFairy;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.projectile.EntityThrowPowerPoint;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityAltar;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityBookshelf;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityCChess;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityComputer;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityGarageKit;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityGomoku;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityKeyboard;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityMaidBed;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityPicnicMat;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityShrine;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntitySnackCabinet;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityStatue;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityWChess;

import cpw.mods.fml.client.registry.ClientRegistry;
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
        MaidAssetLoader.load(MaidGeoModel.MODEL, MaidGeoModel.ANIMATION);
        // PORT: upstream CustomPackLoader#reloadPacks; scans tlm_custom_pack
        // for Gecko model packs. Built-in skins stay available either way.
        MaidModelPacks.load();
        RenderingRegistry.registerEntityRenderingHandler(EntityMaid.class, new RenderMaid());
        RenderingRegistry.registerEntityRenderingHandler(EntitySit.class, new RenderEntitySit());
        RenderingRegistry.registerEntityRenderingHandler(EntityChair.class, new RenderEntityChair());
        RenderingRegistry.registerEntityRenderingHandler(EntityBroom.class, new RenderEntityBroom());
        RenderingRegistry.registerEntityRenderingHandler(EntityFairy.class, new RenderEntityFairy());
        RenderingRegistry.registerEntityRenderingHandler(EntityTombstone.class, new RenderEntityTombstone());
        RenderingRegistry.registerEntityRenderingHandler(EntityPowerPoint.class, new RenderEntityPowerPoint());
        RenderingRegistry
            .registerEntityRenderingHandler(EntityThrowPowerPoint.class, new RenderEntityThrowPowerPoint());
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityKeyboard.class, new BlockJoyRenderer("keyboard"));
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityBookshelf.class, new BlockJoyRenderer("bookshelf"));
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityComputer.class, new BlockJoyRenderer("computer"));
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityGomoku.class, new TileEntityGomokuRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityCChess.class, new TileEntityCChessRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityWChess.class, new TileEntityWChessRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityMaidBed.class, new TileEntityMaidBedRenderer());
        ClientRegistry
            .bindTileEntitySpecialRenderer(TileEntitySnackCabinet.class, new TileEntitySnackCabinetRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityPicnicMat.class, new TileEntityPicnicMatRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityStatue.class, new TileEntityStatueRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityGarageKit.class, new TileEntityGarageKitRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityShrine.class, new TileEntityShrineRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(TileEntityAltar.class, new TileEntityAltarRenderer());

        registerBlockItemIcon(ModBlocks.KEYBOARD, "keyboard");
        registerBlockItemIcon(ModBlocks.BOOKSHELF, "bookshelf");
        registerBlockItemIcon(ModBlocks.COMPUTER, "computer");
        registerBlockItemIcon(ModBlocks.GOMOKU, "gomoku");
        registerBlockItemIcon(ModBlocks.CCHESS, "cchess");
        registerBlockItemIcon(ModBlocks.WCHESS, "wchess");
        registerBlockItemIcon(ModBlocks.SNACK_CABINET, "snack_cabinet");
        registerBlockItemIcon(ModBlocks.MAID_BED, "maid_bed");
        registerBlockItemIcon(ModBlocks.MAID_BEACON, "maid_beacon");
        registerBlockItemIcon(ModBlocks.SCARECROW, "scarecrow");
        registerBlockItemIcon(ModBlocks.PICNIC_MAT, "picnic_basket");
        // PORT: upstream TileEntityItemStackGarageKitRenderer; the garage kit
        // has no 2D icon, so the item is drawn from the same bedrock models
        // as the block TESR.
        MinecraftForgeClient
            .registerItemRenderer(Item.getItemFromBlock(ModBlocks.GARAGE_KIT), new GarageKitItemRenderer());
    }

    private static void registerBlockItemIcon(net.minecraft.block.Block block, String name) {
        Item item = Item.getItemFromBlock(block);
        if (item != null) {
            MinecraftForgeClient.registerItemRenderer(item, new GeoBlockItemRenderer(name));
        }
    }
}
