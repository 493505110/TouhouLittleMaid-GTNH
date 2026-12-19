package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.EnumAction;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.block.IMultiBlock;
import com.github.tartaricacid.touhoulittlemaid.block.multiblock.MultiBlockAltar;
import com.github.tartaricacid.touhoulittlemaid.block.multiblock.MultiBlockManager;
import com.github.tartaricacid.touhoulittlemaid.compat.backhand.BackhandCompat;
import com.github.tartaricacid.touhoulittlemaid.init.PowerAchievements;
import com.github.tartaricacid.touhoulittlemaid.util.MultiBlockStructure;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;

/**
 * PORT: upstream {@code ItemHakureiGohei} is a {@code ProjectileWeaponItem}
 * that also builds the altar multi-block. The maid's ranged task launches
 * projectiles directly through the 1.7.10 entity API.
 *
 * <p>
 * Upstream registers two instances of the same class ({@code hakurei_gohei}
 * and {@code sanae_gohei}); 1.7.10 items carry their texture on the instance,
 * so the registry name is a constructor argument here.
 * </p>
 */
public class ItemGohei extends Item {

    private static final ForgeDirection[] HORIZONTAL = { ForgeDirection.NORTH, ForgeDirection.EAST,
        ForgeDirection.SOUTH, ForgeDirection.WEST };
    // PORT: 1.7.10 has no attack-speed attribute; EntityMaid reads the modern key from item modifiers.
    private static final UUID ATTACK_SPEED_UUID = UUID.fromString("fa233e1c-4180-4865-b01b-bcce9785aca3");
    private static final Multimap<String, AttributeModifier> ATTRIBUTES = ImmutableMultimap.of(
        SharedMonsterAttributes.attackDamage.getAttributeUnlocalizedName(),
        new AttributeModifier(field_111210_e, "Weapon modifier", 4.0D, 0),
        "generic.attackSpeed",
        new AttributeModifier(ATTACK_SPEED_UUID, "Tool modifier", -2.0D, 0));

    public ItemGohei(String name) {
        setMaxStackSize(1);
        setMaxDamage(1200);
        setNoRepair();
        setCreativeTab(ModItems.TAB);
        setUnlocalizedName("touhou_little_maid." + name);
        setTextureName(TouhouLittleMaid.MOD_ID + ":" + name);
    }

    @Override
    public int getItemEnchantability() {
        return 1;
    }

    @Override
    public int getMaxItemUseDuration(ItemStack stack) {
        return 500;
    }

    @Override
    public EnumAction getItemUseAction(ItemStack stack) {
        return EnumAction.bow;
    }

    @Override
    public Multimap<String, AttributeModifier> getItemAttributeModifiers() {
        return ATTRIBUTES;
    }

    public static boolean isGohei(ItemStack stack) {
        return stack != null && stack.getItem() instanceof ItemGohei;
    }

    /**
     * PORT: upstream {@code useOn} checks the clicked block and the block to
     * its clockwise side against every registered multiblock, then builds the
     * structure when the footprint matches.
     */
    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (BackhandCompat.isLoaded() && BackhandCompat.isUsingOffhand(player)) {
            return false;
        }
        if (world.isRemote) {
            return false;
        }
        List<IMultiBlock> multiBlockList = MultiBlockManager.getMultiBlockList();
        Block clickedBlock = world.getBlock(x, y, z);
        int clickedMeta = world.getBlockMetadata(x, y, z);
        for (ForgeDirection direction : HORIZONTAL) {
            ForgeDirection clockWise = clockWise(direction);
            int leftX = x + clockWise.offsetX;
            int leftZ = z + clockWise.offsetZ;
            Block leftBlock = world.getBlock(leftX, y, leftZ);
            int leftMeta = world.getBlockMetadata(leftX, y, leftZ);
            for (IMultiBlock multiBlock : multiBlockList) {
                if (multiBlock.isCoreBlock(clickedBlock, clickedMeta) && multiBlock.directionIsSuitable(direction)
                    && checkAndBuild(world, player, multiBlock, x, y, z, direction)) {
                    return true;
                }
                if (multiBlock.isCoreBlock(leftBlock, leftMeta) && multiBlock.directionIsSuitable(direction)
                    && checkAndBuild(world, player, multiBlock, leftX, y, leftZ, direction)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean checkAndBuild(World world, EntityPlayer player, IMultiBlock multiBlock, int x, int y, int z,
        ForgeDirection direction) {
        int[] offset = multiBlock.getCenterOffset(direction);
        int originX = x + offset[0];
        int originY = y + offset[1];
        int originZ = z + offset[2];
        MultiBlockStructure structure = multiBlock.getStructure(direction);
        if (multiBlock.isMatch(world, originX, originY, originZ, direction, structure)) {
            multiBlock.build(world, originX, originY, originZ, direction, structure);
            world.playSoundEffect(x + 0.5D, y + 0.5D, z + 0.5D, "random.levelup", 1.5F, 1.0F);
            if (multiBlock instanceof MultiBlockAltar && player instanceof EntityPlayerMP serverPlayer) {
                PowerAchievements.onBuildAltar(serverPlayer);
            }
            return true;
        }
        return false;
    }

    private static ForgeDirection clockWise(ForgeDirection direction) {
        switch (direction) {
            case NORTH:
                return ForgeDirection.EAST;
            case EAST:
                return ForgeDirection.SOUTH;
            case SOUTH:
                return ForgeDirection.WEST;
            case WEST:
                return ForgeDirection.NORTH;
            default:
                return direction;
        }
    }

    @Override
    public boolean hitEntity(ItemStack stack, EntityLivingBase target, EntityLivingBase attacker) {
        ToolDurability.hurtAndBreak(stack, 2, attacker);
        return true;
    }

    /** Upstream {@code appendHoverText} with the {@code <item>.tip} lang key. */
    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        list.add(StatCollector.translateToLocal(getUnlocalizedName(stack) + ".tip"));
    }
}
