package com.github.tartaricacid.touhoulittlemaid.block;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.ShapelessOreRecipe;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ItemBlockScarecrow;
import com.github.tartaricacid.touhoulittlemaid.item.ItemGarageKit;
import com.github.tartaricacid.touhoulittlemaid.item.ItemMaidBeacon;
import com.github.tartaricacid.touhoulittlemaid.item.ItemMaidBed;
import com.github.tartaricacid.touhoulittlemaid.item.ItemModelSwitcher;
import com.github.tartaricacid.touhoulittlemaid.item.ItemPicnicBasket;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityAltar;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityBookshelf;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityCChess;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityComputer;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityGarageKit;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityGomoku;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityKeyboard;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityMaidBeacon;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityMaidBed;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityModelSwitcher;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityPicnicMat;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityShrine;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntitySnackCabinet;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityStatue;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityWChess;

import cpw.mods.fml.common.registry.GameRegistry;

/**
 * 1.7.10 block registry. Upstream uses a {@code DeferredRegister}; on 1.7.10
 * blocks, their {@code ItemBlock}s and tile entities are registered through
 * {@code GameRegistry}.
 */
public final class ModBlocks {

    public static Block KEYBOARD;
    public static Block BOOKSHELF;
    public static Block COMPUTER;
    public static Block SCARECROW;
    public static Block MAID_BED;
    public static Block SNACK_CABINET;
    public static Block MAID_BEACON;
    public static Block GOMOKU;
    public static Block CCHESS;
    public static Block WCHESS;
    public static Block PICNIC_MAT;
    public static Block STATUE;
    public static Block GARAGE_KIT;
    public static Block MODEL_SWITCHER;
    public static Block SHRINE;
    public static Block ALTAR;

    private ModBlocks() {}

    public static void register() {
        KEYBOARD = new BlockKeyboard();
        BOOKSHELF = new BlockBookshelf();
        COMPUTER = new BlockComputer();
        SCARECROW = new BlockScarecrow();
        MAID_BED = new BlockMaidBed();
        SNACK_CABINET = new BlockSnackCabinet();
        MAID_BEACON = new BlockMaidBeacon();
        GOMOKU = new BlockGomoku();
        CCHESS = new BlockCChess();
        WCHESS = new BlockWChess();
        PICNIC_MAT = new BlockPicnicMat();
        STATUE = new BlockStatue();
        GARAGE_KIT = new BlockGarageKit();
        MODEL_SWITCHER = new BlockModelSwitcher();
        SHRINE = new BlockShrine();
        ALTAR = new BlockAltar();

        GameRegistry.registerBlock(KEYBOARD, "keyboard");
        GameRegistry.registerBlock(BOOKSHELF, "bookshelf");
        GameRegistry.registerBlock(COMPUTER, "computer");
        GameRegistry.registerBlock(SCARECROW, ItemBlockScarecrow.class, "scarecrow");
        GameRegistry.registerBlock(MAID_BED, ItemMaidBed.class, "maid_bed");
        GameRegistry.registerBlock(SNACK_CABINET, "snack_cabinet");
        GameRegistry.registerBlock(MAID_BEACON, ItemMaidBeacon.class, "maid_beacon");
        GameRegistry.registerBlock(GOMOKU, "gomoku");
        GameRegistry.registerBlock(CCHESS, "cchess");
        GameRegistry.registerBlock(WCHESS, "wchess");
        // ItemPicnicBasket is the block's ItemBlock; the item id in upstream is
        // "picnic_basket", the 1.7.10 item name follows the block.
        GameRegistry.registerBlock(PICNIC_MAT, ItemPicnicBasket.class, "picnic_mat");
        ModItems.PICNIC_BASKET = Item.getItemFromBlock(PICNIC_MAT);
        // Statues have no item form upstream (the chisel creates them).
        GameRegistry.registerBlock(STATUE, "statue");
        Item.getItemFromBlock(STATUE)
            .setCreativeTab(null);
        GameRegistry.registerBlock(GARAGE_KIT, ItemGarageKit.class, "garage_kit");
        GameRegistry.registerBlock(MODEL_SWITCHER, ItemModelSwitcher.class, "model_switcher");
        GameRegistry.registerBlock(SHRINE, "shrine");
        // The altar is built by the gohei and never dropped as an item.
        GameRegistry.registerBlock(ALTAR, "altar");
        Item.getItemFromBlock(ALTAR)
            .setCreativeTab(null);

        GameRegistry.registerTileEntity(TileEntityKeyboard.class, TouhouLittleMaid.MOD_ID + ":keyboard");
        GameRegistry.registerTileEntity(TileEntityBookshelf.class, TouhouLittleMaid.MOD_ID + ":bookshelf");
        GameRegistry.registerTileEntity(TileEntityComputer.class, TouhouLittleMaid.MOD_ID + ":computer");
        GameRegistry.registerTileEntity(TileEntityMaidBed.class, TouhouLittleMaid.MOD_ID + ":maid_bed");
        GameRegistry.registerTileEntity(TileEntitySnackCabinet.class, TouhouLittleMaid.MOD_ID + ":snack_cabinet");
        GameRegistry.registerTileEntity(TileEntityMaidBeacon.class, TouhouLittleMaid.MOD_ID + ":maid_beacon");
        GameRegistry.registerTileEntity(TileEntityGomoku.class, TouhouLittleMaid.MOD_ID + ":gomoku");
        GameRegistry.registerTileEntity(TileEntityCChess.class, TouhouLittleMaid.MOD_ID + ":cchess");
        GameRegistry.registerTileEntity(TileEntityWChess.class, TouhouLittleMaid.MOD_ID + ":wchess");
        GameRegistry.registerTileEntity(TileEntityPicnicMat.class, TouhouLittleMaid.MOD_ID + ":picnic_mat");
        GameRegistry.registerTileEntity(TileEntityStatue.class, TouhouLittleMaid.MOD_ID + ":statue");
        GameRegistry.registerTileEntity(TileEntityGarageKit.class, TouhouLittleMaid.MOD_ID + ":garage_kit");
        GameRegistry.registerTileEntity(TileEntityModelSwitcher.class, TouhouLittleMaid.MOD_ID + ":model_switcher");
        GameRegistry.registerTileEntity(TileEntityShrine.class, TouhouLittleMaid.MOD_ID + ":shrine");
        GameRegistry.registerTileEntity(TileEntityAltar.class, TouhouLittleMaid.MOD_ID + ":altar");

        // PORT: upstream picnic_basket is an altar recipe (chest + 4 bamboo +
        // wool carpet). 1.7.10 has no bamboo, so sugar cane stands in and the
        // recipe is mirrored on a crafting table until the altar exists.
        GameRegistry.addRecipe(
            new ShapelessOreRecipe(
                new ItemStack(PICNIC_MAT),
                Blocks.chest,
                Items.reeds,
                Items.reeds,
                Items.reeds,
                Items.reeds,
                new ItemStack(Blocks.carpet, 1, 0)));
    }
}
