package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.capability.MaidNumCapability;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.util.PlaceHelper;

/**
 * PORT: upstream {@code item/ItemSmartSlab.java}. Three variants share one
 * class: {@code INIT} spawns a fresh maid, {@code EMPTY} is the used-up slab
 * and {@code HAS_MAID} releases a stored maid.
 *
 * <p>
 * The altar locks INIT slabs to the crafting player UUID. Stored maids
 * keep their owner, and failed restoration preserves the slab.
 * </p>
 */
public class ItemSmartSlab extends AbstractStoreMaidItem {

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return EnumRarity.rare;
    }

    private static final String INIT_MAID_OWNER = "InitMaidOwner";

    private final Type type;

    public ItemSmartSlab(String name, Type type) {
        super(name);
        this.type = type;
        setMaxStackSize(1);
    }

    public Type getType() {
        return type;
    }

    public static boolean setInitMaidOwner(ItemStack stack, String ownerUuid) {
        if (stack != null && stack.getItem() instanceof ItemSmartSlab) {
            ItemSmartSlab slab = (ItemSmartSlab) stack.getItem();
            if (slab.type == Type.INIT) {
                if (!stack.hasTagCompound()) {
                    stack.setTagCompound(new NBTTagCompound());
                }
                stack.getTagCompound()
                    .setString(INIT_MAID_OWNER, ownerUuid);
                return true;
            }
        }
        return false;
    }

    public static String getInitMaidOwner(ItemStack stack) {
        if (stack != null && stack.hasTagCompound()) {
            return stack.getTagCompound()
                .getString(INIT_MAID_OWNER);
        }
        return "";
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (side != 1) {
            return false;
        }
        if (PlaceHelper.notSuitableForPlaceMaid(world, x, y, z)) {
            if (!world.isRemote) {
                player.addChatMessage(
                    new ChatComponentTranslation("message.touhou_little_maid.photo.not_suitable_for_place_maid"));
            }
            return false;
        }
        if (type == Type.INIT) {
            String initOwner = getInitMaidOwner(stack);
            if (!initOwner.isEmpty() && !initOwner.equals(
                player.getUniqueID()
                    .toString())) {
                if (!world.isRemote) {
                    player.addChatMessage(
                        new ChatComponentTranslation("tooltips.touhou_little_maid.smart_slab.not_your_maid"));
                }
                return false;
            }
            if (!world.isRemote) {
                if (!MaidNumCapability.checkLimit(player)) {
                    return false;
                }
                EntityMaid maid = new EntityMaid(world);
                maid.setMaidOwner(player);
                maid.setPosition(x + 0.5, y + 1, z + 0.5);
                if (!addMaidToWorld(maid)) {
                    return false;
                }
                MaidNumCapability.recordAcquisition(player);
                spawnEffects(world, x, y, z);
                replaceWithEmpty(player);
            }
            return true;
        }
        if (type == Type.HAS_MAID && hasMaidData(stack)) {
            NBTTagCompound data = getMaidData(stack);
            String owner = data.getString("OwnerUUID");
            if (!owner.isEmpty() && !owner.equals(
                player.getUniqueID()
                    .toString())) {
                if (!world.isRemote) {
                    player.addChatMessage(
                        new ChatComponentTranslation("tooltips.touhou_little_maid.smart_slab.not_your_maid"));
                }
                return false;
            }
            if (!world.isRemote) {
                if (spawnMaid(world, data, x + 0.5, y + 1, z + 0.5) == null) {
                    return false;
                }
                spawnEffects(world, x, y, z);
                replaceWithEmpty(player);
            }
            return true;
        }
        return false;
    }

    private static void replaceWithEmpty(EntityPlayer player) {
        player.inventory
            .setInventorySlotContents(player.inventory.currentItem, new ItemStack(ModItems.SMART_SLAB_EMPTY));
    }

    private static void spawnEffects(World world, int x, int y, int z) {
        for (int i = 0; i < 12; i++) {
            world.spawnParticle(
                "explode",
                x + 0.5 + world.rand.nextGaussian() * 0.4,
                y + 1 + world.rand.nextDouble() * 0.8,
                z + 0.5 + world.rand.nextGaussian() * 0.4,
                0,
                0,
                0);
        }
        world.playSoundEffect(x + 0.5, y + 1, z + 0.5, "random.splash", 1.0F, 0.9F);
    }

    @Override
    public boolean hasEffect(ItemStack stack) {
        return type != Type.EMPTY;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        if (type == Type.INIT) {
            list.add(
                EnumChatFormatting.GRAY + StatCollector.translateToLocalFormatted(
                    "tooltips.touhou_little_maid.smart_slab.maid_name",
                    StatCollector.translateToLocal("tooltips.touhou_little_maid.smart_slab.maid_name.unknown")));
        }
        list.add(
            EnumChatFormatting.GRAY + StatCollector.translateToLocal("tooltips.touhou_little_maid.smart_slab.desc"));
    }

    public enum Type {
        INIT,
        EMPTY,
        HAS_MAID
    }
}
