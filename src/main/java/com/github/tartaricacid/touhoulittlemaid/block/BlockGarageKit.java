package com.github.tartaricacid.touhoulittlemaid.block;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.particle.EffectRenderer;
import net.minecraft.client.particle.EntityDiggingFX;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemMonsterPlacer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.monster.EntityFairy;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ItemFairySpawnEgg;
import com.github.tartaricacid.touhoulittlemaid.item.ItemGarageKit;
import com.github.tartaricacid.touhoulittlemaid.item.ItemMaidSpawnEgg;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityGarageKit;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * PORT: upstream {@code block/BlockGarageKit.java}. A one-block display stand
 * rendered by {@link com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity.TileEntityGarageKitRenderer}.
 * Spawn eggs replace the display without adding a live entity to the world.
 */
public class BlockGarageKit extends Block {

    public BlockGarageKit() {
        super(Material.clay);
        setBlockName("touhou_little_maid.garage_kit");
        setBlockTextureName(TouhouLittleMaid.MOD_ID + ":statue");
        setHardness(1.0F);
        setResistance(ModBlocks.legacyResistance(2.0F));
        setStepSound(Block.soundTypeGravel);
        setBlockBounds(0.25F, 0.0F, 0.25F, 0.75F, 1.0F, 0.75F);
        // 1.7.10 ItemBlock#getCreativeTab delegates to the block, so the block
        // has to point at the garage kit tab for the item to show up there.
        setCreativeTab(ModItems.GARAGE_KIT_TAB);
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
    public int getRenderType() {
        return -1;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public boolean addHitEffects(World world, MovingObjectPosition target, EffectRenderer effectRenderer) {
        if (target == null || target.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) {
            return true;
        }
        int x = target.blockX;
        int y = target.blockY;
        int z = target.blockZ;
        int side = target.sideHit;
        // PORT: upstream BlockGarageKit#crack samples the full clay block, not the display stand's narrower box.
        double inset = 0.1D;
        double particleX = x + world.rand.nextDouble() * (1.0D - inset * 2.0D) + inset;
        double particleY = y + world.rand.nextDouble() * (1.0D - inset * 2.0D) + inset;
        double particleZ = z + world.rand.nextDouble() * (1.0D - inset * 2.0D) + inset;
        if (side == 0) particleY = y - inset;
        if (side == 1) particleY = y + 1.0D + inset;
        if (side == 2) particleZ = z - inset;
        if (side == 3) particleZ = z + 1.0D + inset;
        if (side == 4) particleX = x - inset;
        if (side == 5) particleX = x + 1.0D + inset;
        effectRenderer.addEffect(
            new EntityDiggingFX(world, particleX, particleY, particleZ, 0.0D, 0.0D, 0.0D, Blocks.clay, 0, side)
                .applyColourMultiplier(x, y, z)
                .multiplyVelocity(0.2F)
                .multipleParticleScaleBy(0.6F));
        return true;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public boolean addDestroyEffects(World world, int x, int y, int z, int metadata, EffectRenderer effectRenderer) {
        effectRenderer.addBlockDestroyEffects(x, y, z, Blocks.clay, 0);
        return true;
    }

    @Override
    public boolean hasTileEntity(int metadata) {
        return true;
    }

    @Override
    public TileEntity createTileEntity(World world, int metadata) {
        return new TileEntityGarageKit();
    }

    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityGarageKit) {
            int facing = 0;
            if (placer != null) {
                facing = ItemGarageKit.facingFromPlayer(placer);
            }
            ((TileEntityGarageKit) tile).setData(facing, ItemGarageKit.getMaidData(stack));
        }
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        ItemStack held = player.getHeldItem();
        if (held == null || !player.canPlayerEdit(x, y, z, side, held)) {
            return false;
        }
        boolean fairyEgg = held.getItem() instanceof ItemFairySpawnEgg;
        boolean maidEgg = held.getItem() instanceof ItemMaidSpawnEgg;
        boolean vanillaEgg = held.getItem() instanceof ItemMonsterPlacer
            && EntityList.entityEggs.containsKey(held.getItemDamage());
        if (!fairyEgg && !maidEgg && !vanillaEgg) {
            return false;
        }
        if (!(world.getTileEntity(x, y, z) instanceof TileEntityGarageKit garageKit)) {
            return false;
        }
        if (!world.isRemote) {
            Entity display = fairyEgg ? new EntityFairy(world)
                : maidEgg ? new EntityMaid(world) : EntityList.createEntityByID(held.getItemDamage(), world);
            if (display == null || EntityList.getEntityString(display) == null) {
                return false;
            }
            // Do not call onSpawnWithEgg: vanilla/mod spawn initializers can add real jockeys or other entities.
            NBTTagCompound data = new NBTTagCompound();
            display.writeToNBT(data);
            data.setString("id", EntityList.getEntityString(display));
            garageKit.setData(garageKit.getFacing(), data);
        }
        return true;
    }

    @Override
    public ItemStack getPickBlock(MovingObjectPosition target, World world, int x, int y, int z, EntityPlayer player) {
        if (world.getTileEntity(x, y, z) instanceof TileEntityGarageKit garageKit) {
            return ItemGarageKit.createItemStack(garageKit);
        }
        return new ItemStack(this);
    }

    @Override
    public java.util.ArrayList<ItemStack> getDrops(World world, int x, int y, int z, int meta, int fortune) {
        // breakBlock owns the NBT-bearing drop, including creative removal and explosions.
        return new java.util.ArrayList<>();
    }

    @Override
    public void breakBlock(World world, int x, int y, int z, Block block, int meta) {
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof TileEntityGarageKit && !world.isRemote) {
            dropBlockAsItem(world, x, y, z, ItemGarageKit.createItemStack((TileEntityGarageKit) tile));
        }
        super.breakBlock(world, x, y, z, block, meta);
    }
}
