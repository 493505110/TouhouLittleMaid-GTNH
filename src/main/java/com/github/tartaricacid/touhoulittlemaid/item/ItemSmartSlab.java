package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidAndItemTransformEvent;
import com.github.tartaricacid.touhoulittlemaid.capability.MaidNumCapability;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.util.PlaceHelper;

/**
 * PORT: upstream {@code item/ItemSmartSlab.java}. Three variants share one
 * class: {@code INIT} spawns a fresh maid, {@code EMPTY} captures an owned maid
 * and {@code HAS_MAID} releases a stored maid.
 *
 * <p>
 * The altar locks INIT slabs to the crafting player UUID. Stored maids
 * require a matching owner before attempting restoration.
 * </p>
 */
public class ItemSmartSlab extends AbstractStoreMaidItem {

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return EnumRarity.rare;
    }

    private static final String NIL_UUID = new UUID(0L, 0L).toString();
    private static final String INIT_MAID_OWNER = "InitMaidOwner";
    private static final String EMPTY_SLAB_READY = "TlmEmptySlabReady";
    private static final String FILLED_SLAB_READY = "TlmFilledSlabReady";
    private static final int SLAB_COOLDOWN = 20;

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

    public static void captureMaid(EntityPlayer player, EntityMaid maid) {
        World world = maid.worldObj;
        if (player.worldObj != world || !maid.isEntityAlive()
            || !maid.isOwnedBy(player)
            || isOnCooldown(player, EMPTY_SLAB_READY)) {
            return;
        }
        ItemStack held = player.getHeldItem();
        if (held == null || held.getItem() != ModItems.SMART_SLAB_EMPTY || held.stackSize != 1) {
            return;
        }
        if (world.isRemote) {
            startCooldown(player, FILLED_SLAB_READY);
            spawnMaidReleaseParticles(world, maid.posX, maid.posY, maid.posZ);
            return;
        }
        if (!(world instanceof WorldServer)) {
            return;
        }
        ItemStack stored = new ItemStack(ModItems.SMART_SLAB_HAS_MAID);
        maid.setHomeMode(false);
        storeMaidData(stored, maid);
        double x = maid.posX;
        double y = maid.posY;
        double z = maid.posZ;
        world.removeEntity(maid);
        player.inventory.setInventorySlotContents(player.inventory.currentItem, stored);
        startCooldown(player, FILLED_SLAB_READY);
        spawnEffects(world, x, y, z);
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (player == null) {
            return false;
        }
        if (type == Type.HAS_MAID && isOnCooldown(player, FILLED_SLAB_READY)) return false;
        if (side != 1 || PlaceHelper.notSuitableForPlaceMaid(world, x, y, z)) {
            if (world.isRemote) {
                player.addChatMessage(
                    new ChatComponentTranslation("message.touhou_little_maid.photo.not_suitable_for_place_maid"));
            }
            return false;
        }
        if (type == Type.INIT) {
            String initOwner = getInitMaidOwner(stack);
            if (!initOwner.isEmpty() && !NIL_UUID.equals(initOwner) && !isOwner(player, initOwner)) {
                return denyRelease(player);
            }
            if (!world.isRemote) {
                if (!MaidNumCapability.checkLimit(player)) {
                    return false;
                }
                EntityMaid maid = new EntityMaid(world);
                maid.initializeSpawnModel();
                maid.setMaidOwner(player);
                maid.setPosition(x + 0.5, y + 1, z + 0.5);
                // PORT: upstream counts acquisition before attempting addFreshEntity, then always replaces the slab.
                MaidNumCapability.recordAcquisition(player);
                addMaidToWorld(maid);
                replaceWithEmpty(player);
            } else {
                startCooldown(player, EMPTY_SLAB_READY);
            }
            spawnEffects(world, x + 0.5D, y + 1.0D, z + 0.5D);
            return true;
        }
        if (type == Type.HAS_MAID && hasMaidData(stack)) {
            NBTTagCompound data = getMaidData(stack);
            String owner = data.getString("OwnerUUID");
            if (!isOwner(player, owner)) {
                return denyRelease(player);
            }
            if (!world.isRemote) {
                // PORT: retain the only stored copy if the 1.7.10 identity check or Forge rejects release.
                if (!spawnStoredMaid(world, stack, data, x + 0.5, y + 1, z + 0.5)) return false;
                replaceWithEmpty(player);
            } else {
                startCooldown(player, EMPTY_SLAB_READY);
            }
            spawnEffects(world, x + 0.5D, y + 1.0D, z + 0.5D);
            return true;
        }
        return false;
    }

    private static boolean isOwner(EntityPlayer player, String owner) {
        return player.getUniqueID()
            .toString()
            .equalsIgnoreCase(owner);
    }

    private static boolean denyRelease(EntityPlayer player) {
        if (!player.worldObj.isRemote) {
            ChatComponentTranslation message = new ChatComponentTranslation(
                "tooltips.touhou_little_maid.smart_slab.not_your_maid");
            message.getChatStyle()
                .setColor(EnumChatFormatting.DARK_RED);
            player.addChatMessage(message);
        }
        return false;
    }

    /** PORT: upstream ItemSmartSlab#spawnFromStore loads a base maid, then moveTo(..., 0, 0). */
    private static boolean spawnStoredMaid(World world, ItemStack source, NBTTagCompound data, double x, double y,
        double z) {
        EntityMaid maid = new EntityMaid(world);
        MinecraftForge.EVENT_BUS.post(new MaidAndItemTransformEvent.ToMaid(maid, source, data));
        maid.readFromNBT(data);
        maid.dimension = world.provider.dimensionId;
        maid.setPositionAndRotation(x, y, z, 0.0F, 0.0F);
        return addMaidToWorld(maid);
    }

    private static void replaceWithEmpty(EntityPlayer player) {
        player.inventory
            .setInventorySlotContents(player.inventory.currentItem, new ItemStack(ModItems.SMART_SLAB_EMPTY));
        startCooldown(player, EMPTY_SLAB_READY);
    }

    private static boolean isOnCooldown(EntityPlayer player, String tag) {
        return player.worldObj.getTotalWorldTime() < player.getEntityData()
            .getLong(tag);
    }

    private static void startCooldown(EntityPlayer player, String tag) {
        player.getEntityData()
            .setLong(tag, player.worldObj.getTotalWorldTime() + SLAB_COOLDOWN);
    }

    private static void spawnEffects(World world, double x, double y, double z) {
        if (world.isRemote) {
            spawnMaidReleaseParticles(world, x, y, z);
        } else {
            world.playSoundEffect(x, y, z, "random.splash", 1.0F, world.rand.nextFloat() * 0.1F + 0.9F);
        }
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
