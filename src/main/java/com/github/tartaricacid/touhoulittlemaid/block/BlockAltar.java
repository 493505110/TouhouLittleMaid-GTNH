package com.github.tartaricacid.touhoulittlemaid.block;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.particle.EffectRenderer;
import net.minecraft.client.particle.EntityDiggingFX;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.Explosion;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.common.util.ForgeDirection;

import com.github.tartaricacid.touhoulittlemaid.capability.PowerCapability;
import com.github.tartaricacid.touhoulittlemaid.crafting.AltarRecipe;
import com.github.tartaricacid.touhoulittlemaid.crafting.AltarRecipes;
import com.github.tartaricacid.touhoulittlemaid.init.InitSounds;
import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityAltar;
import com.github.tartaricacid.touhoulittlemaid.util.PlayerItemReturn;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * PORT: upstream {@code block/BlockAltar.java}. Built by the gohei from red
 * wool and logs; each cell stores the original block so the whole altar can
 * be restored. Only the cell the player clicked renders the altar model.
 *
 * <p>
 * Upstream loads altar recipes from a JSON datapack; the 1.7.10 port defines
 * them in {@link AltarRecipes} and matches the raw materials placeholders by
 * hand-translated ore dictionary names.
 * </p>
 */
public class BlockAltar extends Block {

    public BlockAltar() {
        super(Material.rock);
        setBlockName("touhou_little_maid.altar");
        setBlockTextureName("wool_colored_red");
        setHardness(2.0F);
        setResistance(ModBlocks.legacyResistance(2.0F));
        setStepSound(Block.soundTypeStone);
    }

    @Override
    public int getRenderType() {
        return -1;
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    @Override
    public boolean hasTileEntity(int metadata) {
        return true;
    }

    /** PORT: upstream BlockAltar#isPathfindable always returns false. */
    @Override
    public boolean getBlocksMovement(IBlockAccess world, int x, int y, int z) {
        return false;
    }

    @Override
    public TileEntity createTileEntity(World world, int metadata) {
        return new TileEntityAltar();
    }

    @Override
    @SideOnly(Side.CLIENT)
    public boolean addHitEffects(World world, MovingObjectPosition target, EffectRenderer effectRenderer) {
        TileEntity tile = world.getTileEntity(target.blockX, target.blockY, target.blockZ);
        if (!(tile instanceof TileEntityAltar altar)) {
            return super.addHitEffects(world, target, effectRenderer);
        }
        Block originalBlock = altar.getStorageBlock();
        if (originalBlock == Blocks.air || originalBlock.getRenderType() == -1) {
            return true;
        }

        int x = target.blockX;
        int y = target.blockY;
        int z = target.blockZ;
        int originalMetadata = altar.getStorageMeta();
        StoredBlockAccess blockAccess = new StoredBlockAccess(world, x, y, z, originalBlock, originalMetadata);
        float minX = (float) originalBlock.getBlockBoundsMinX();
        float minY = (float) originalBlock.getBlockBoundsMinY();
        float minZ = (float) originalBlock.getBlockBoundsMinZ();
        float maxX = (float) originalBlock.getBlockBoundsMaxX();
        float maxY = (float) originalBlock.getBlockBoundsMaxY();
        float maxZ = (float) originalBlock.getBlockBoundsMaxZ();
        double particleX;
        double particleY;
        double particleZ;
        double shapeMinX;
        double shapeMinY;
        double shapeMinZ;
        double shapeMaxX;
        double shapeMaxY;
        double shapeMaxZ;
        try {
            originalBlock.setBlockBoundsBasedOnState(blockAccess, x, y, z);
            shapeMinX = originalBlock.getBlockBoundsMinX();
            shapeMinY = originalBlock.getBlockBoundsMinY();
            shapeMinZ = originalBlock.getBlockBoundsMinZ();
            shapeMaxX = originalBlock.getBlockBoundsMaxX();
            shapeMaxY = originalBlock.getBlockBoundsMaxY();
            shapeMaxZ = originalBlock.getBlockBoundsMaxZ();
            particleX = x + world.rand.nextDouble() * (shapeMaxX - shapeMinX - 0.2D) + 0.1D + shapeMinX;
            particleY = y + world.rand.nextDouble() * (shapeMaxY - shapeMinY - 0.2D) + 0.1D + shapeMinY;
            particleZ = z + world.rand.nextDouble() * (shapeMaxZ - shapeMinZ - 0.2D) + 0.1D + shapeMinZ;
        } finally {
            originalBlock.setBlockBounds(minX, minY, minZ, maxX, maxY, maxZ);
        }
        switch (target.sideHit) {
            case 0 -> particleY = y + shapeMinY - 0.1D;
            case 1 -> particleY = y + shapeMaxY + 0.1D;
            case 2 -> particleZ = z + shapeMinZ - 0.1D;
            case 3 -> particleZ = z + shapeMaxZ + 0.1D;
            case 4 -> particleX = x + shapeMinX - 0.1D;
            case 5 -> particleX = x + shapeMaxX + 0.1D;
            default -> {}
        }
        EntityDiggingFX particle = new EntityDiggingFX(
            world,
            particleX,
            particleY,
            particleZ,
            0.0D,
            0.0D,
            0.0D,
            originalBlock,
            originalMetadata,
            target.sideHit);
        effectRenderer.addEffect(
            particle.applyColourMultiplier(x, y, z)
                .multipleParticleScaleBy(0.6F)
                .multiplyVelocity(0.2F));
        return true;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public boolean addDestroyEffects(World world, int x, int y, int z, int metadata, EffectRenderer effectRenderer) {
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof TileEntityAltar altar)) {
            return super.addDestroyEffects(world, x, y, z, metadata, effectRenderer);
        }
        Block originalBlock = altar.getStorageBlock();
        if (originalBlock != Blocks.air) {
            effectRenderer.addBlockDestroyEffects(x, y, z, originalBlock, altar.getStorageMeta());
        }
        return true;
    }

    private static final class StoredBlockAccess implements IBlockAccess {

        private final World world;
        private final int x;
        private final int y;
        private final int z;
        private final Block block;
        private final int metadata;

        private StoredBlockAccess(World world, int x, int y, int z, Block block, int metadata) {
            this.world = world;
            this.x = x;
            this.y = y;
            this.z = z;
            this.block = block;
            this.metadata = metadata;
        }

        @Override
        public Block getBlock(int x, int y, int z) {
            return isStoredPos(x, y, z) ? this.block : this.world.getBlock(x, y, z);
        }

        @Override
        public TileEntity getTileEntity(int x, int y, int z) {
            return this.world.getTileEntity(x, y, z);
        }

        @Override
        public int getLightBrightnessForSkyBlocks(int x, int y, int z, int minBlockLight) {
            return this.world.getLightBrightnessForSkyBlocks(x, y, z, minBlockLight);
        }

        @Override
        public int getBlockMetadata(int x, int y, int z) {
            return isStoredPos(x, y, z) ? this.metadata : this.world.getBlockMetadata(x, y, z);
        }

        @Override
        public int isBlockProvidingPowerTo(int x, int y, int z, int side) {
            return this.world.isBlockProvidingPowerTo(x, y, z, side);
        }

        @Override
        public boolean isAirBlock(int x, int y, int z) {
            return isStoredPos(x, y, z) ? this.block == Blocks.air : this.world.isAirBlock(x, y, z);
        }

        @Override
        public BiomeGenBase getBiomeGenForCoords(int x, int z) {
            return this.world.getBiomeGenForCoords(x, z);
        }

        @Override
        public int getHeight() {
            return this.world.getHeight();
        }

        @Override
        public boolean extendedLevelsInChunkCache() {
            return this.world.extendedLevelsInChunkCache();
        }

        @Override
        public boolean isSideSolid(int x, int y, int z, ForgeDirection side, boolean defaultValue) {
            return isStoredPos(x, y, z) ? this.block.isSideSolid(this, x, y, z, side)
                : this.world.isSideSolid(x, y, z, side, defaultValue);
        }

        private boolean isStoredPos(int x, int y, int z) {
            return x == this.x && y == this.y && z == this.z;
        }
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof TileEntityAltar)) {
            return false;
        }
        TileEntityAltar altar = (TileEntityAltar) tile;
        if (!altar.isCanPlaceItem()) {
            return false;
        }
        ItemStack held = player.getCurrentEquippedItem();
        if (player.isSneaking() || held == null) {
            return takeOutItem(world, altar, player, x, y, z);
        }
        return takeInItem(world, altar, player, x, y, z);
    }

    private boolean takeOutItem(World world, TileEntityAltar altar, EntityPlayer player, int x, int y, int z) {
        if (altar.getStorageItem() == null) {
            return false;
        }
        if (!world.isRemote) {
            ItemStack extracted = altar.decrStackSize(0, 1);
            if (extracted != null) {
                if (!PlayerItemReturn.giveOrDrop(player, extracted)) {
                    altar.setInventorySlotContents(0, extracted);
                    return true;
                }
                world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "random.pop", 1.0F, 1.0F);
                altarCraft(world, altar, player, x, y, z);
            }
        }
        return true;
    }

    private boolean takeInItem(World world, TileEntityAltar altar, EntityPlayer player, int x, int y, int z) {
        if (altar.getStorageItem() != null) {
            if (!world.isRemote) {
                altarCraft(world, altar, player, x, y, z);
            }
            return true;
        }
        if (!world.isRemote) {
            ItemStack held = player.getCurrentEquippedItem();
            ItemStack stored = held.copy();
            stored.stackSize = 1;
            altar.setInventorySlotContents(0, stored);
            if (!player.capabilities.isCreativeMode) {
                --held.stackSize;
                if (held.stackSize <= 0) {
                    player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
                }
            }
            world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "random.click", 1.0F, 1.0F);
            altarCraft(world, altar, player, x, y, z);
        }
        return true;
    }

    /**
     * PORT: upstream {@code altarCraft}. Collects the six pillar items,
     * matches {@link AltarRecipes}, spends power and spawns the result.
     */
    private void altarCraft(World world, TileEntityAltar altar, EntityPlayer player, int x, int y, int z) {
        if (world.isRemote) {
            return;
        }
        List<ItemStack> inputs = collectInputs(world, altar);
        if (inputs.isEmpty()) {
            return;
        }
        AltarRecipe recipe = AltarRecipes.findMatch(inputs);
        if (recipe == null) {
            return;
        }
        if (PowerCapability.get(player) < recipe.getPowerCost()) {
            player.addChatMessage(new ChatComponentTranslation("message.touhou_little_maid.altar.not_enough_power"));
            return;
        }
        double[] centre = getCentrePos(altar, x, y, z);
        if (!recipe.spawnOutput(world, centre[0], centre[1] + 2.0D, centre[2], inputs, player)) {
            return;
        }
        PowerCapability.min(player, recipe.getPowerCost());
        clearInputs(world, altar);
        spawnCraftParticles(world, MathHelper.floor_double(centre[0]), y - 2, MathHelper.floor_double(centre[2]));
        world.playSoundEffect(centre[0], centre[1] + 0.5D, centre[2], InitSounds.ALTAR_CRAFT, 1.0F, 1.0F);
        if ("reborn_maid".equals(recipe.getId())) {
            MaidAchievements.REBORN_MAID.award(player);
        } else if ("spawn_box".equals(recipe.getId())) {
            MaidAchievements.SPAWN_MAID.award(player);
        }
    }

    private List<ItemStack> collectInputs(World world, TileEntityAltar altar) {
        List<ItemStack> inputs = new ArrayList<>();
        int[] placePos = altar.getCanPlaceItemPosList();
        for (int i = 0; i + 2 < placePos.length; i += 3) {
            TileEntity tile = world.getTileEntity(placePos[i], placePos[i + 1], placePos[i + 2]);
            if (tile instanceof TileEntityAltar) {
                ItemStack stack = ((TileEntityAltar) tile).getStorageItem();
                if (stack != null) {
                    inputs.add(stack);
                }
            }
        }
        return inputs;
    }

    private void clearInputs(World world, TileEntityAltar altar) {
        int[] placePos = altar.getCanPlaceItemPosList();
        for (int i = 0; i + 2 < placePos.length; i += 3) {
            TileEntity tile = world.getTileEntity(placePos[i], placePos[i + 1], placePos[i + 2]);
            if (tile instanceof TileEntityAltar) {
                TileEntityAltar other = (TileEntityAltar) tile;
                other.setInventorySlotContents(0, null);
                spawnCraftParticles(world, placePos[i], placePos[i + 1], placePos[i + 2]);
            }
        }
    }

    /** Use the structure bounds so the result is always centred, including at negative coordinates. */
    private double[] getCentrePos(TileEntityAltar altar, int clickedX, int clickedY, int clickedZ) {
        int[] list = altar.getBlockPosList();
        int minX = clickedX;
        int maxX = clickedX;
        int minZ = clickedZ;
        int maxZ = clickedZ;
        for (int i = 0; i + 2 < list.length; i += 3) {
            minX = Math.min(minX, list[i]);
            maxX = Math.max(maxX, list[i]);
            minZ = Math.min(minZ, list[i + 2]);
            maxZ = Math.max(maxZ, list[i + 2]);
        }
        return new double[] { (minX + maxX + 1) / 2.0D, clickedY - 2, (minZ + maxZ + 1) / 2.0D };
    }

    private void spawnCraftParticles(World world, int x, int y, int z) {
        if (world instanceof WorldServer server) {
            server.func_147487_a("cloud", x + 0.5D, y + 1.0D, z + 0.5D, 5, 0.4D, 0.25D, 0.4D, 0.02D);
            server.func_147487_a("largesmoke", x + 0.5D, y + 1.0D, z + 0.5D, 5, 0.4D, 0.25D, 0.4D, 0.02D);
        }
    }

    @Override
    public boolean removedByPlayer(World world, EntityPlayer player, int x, int y, int z, boolean willHarvest) {
        ItemStack original = world.getTileEntity(x, y, z) instanceof TileEntityAltar altar ? originalStack(altar)
            : null;
        boolean removed = super.removedByPlayer(world, player, x, y, z, willHarvest);
        if (removed && !world.isRemote && !player.capabilities.isCreativeMode && original != null) {
            dropBlockAsItem(world, x, y, z, original);
        }
        return removed;
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int metadata) {
        if (!world.isRemote && world.getBlock(x, y, z) != this
            && world.getTileEntity(x, y, z) instanceof TileEntityAltar altar) {
            ItemStack storage = altar.getStorageItem();
            if (storage != null) {
                dropBlockAsItem(world, x, y + 1, z, storage);
            }
            if (!altar.isRestoringOriginal()) {
                restoreStorageBlock(world, x, y, z, altar);
            }
        }
        super.breakBlock(world, x, y, z, block, metadata);
    }

    @Override
    public boolean canDropFromExplosion(Explosion explosion) {
        return false;
    }

    @Override
    public void harvestBlock(World world, EntityPlayer player, int x, int y, int z, int metadata) {
        // removedByPlayer handles the original block drop.
    }

    @Override
    public ItemStack getPickBlock(MovingObjectPosition target, World world, int x, int y, int z, EntityPlayer player) {
        return world.getTileEntity(x, y, z) instanceof TileEntityAltar altar ? originalStack(altar) : null;
    }

    private static ItemStack originalStack(TileEntityAltar altar) {
        Block original = altar.getStorageBlock();
        Item item = Item.getItemFromBlock(original);
        return item == null ? null : new ItemStack(item, 1, original.damageDropped(altar.getStorageMeta()));
    }

    private void restoreStorageBlock(World world, int x, int y, int z, TileEntityAltar altar) {
        int[] list = altar.getBlockPosList();
        for (int i = 0; i + 2 < list.length; i += 3) {
            int px = list[i];
            int py = list[i + 1];
            int pz = list[i + 2];
            if (px == x && py == y && pz == z) {
                continue;
            }
            TileEntity other = world.getTileEntity(px, py, pz);
            if (other instanceof TileEntityAltar) {
                ((TileEntityAltar) other).restoreOriginal();
            }
        }
        world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "random.fizz", 1.5F, 1.0F);
    }
}
