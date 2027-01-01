package com.github.tartaricacid.touhoulittlemaid.item;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidAndItemTransformEvent;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.ObfuscationReflectionHelper;

/**
 * PORT: upstream {@code item/AbstractStoreMaidItem.java}. Upstream stores the
 * maid with {@code saveWithoutId}/{@code EntityType.create}; the port uses
 * native {@link EntityList} registered names and {@link EntityMaid#writeToNBT} /
 * {@link EntityMaid#readFromNBT} round-trips.
 */
public abstract class AbstractStoreMaidItem extends Item {

    public static final String MAID_INFO = "MaidInfo";
    private static final String VOID_SUSPENDED = "TouhouLittleMaidVoidSuspended";

    protected AbstractStoreMaidItem(String name) {
        setMaxStackSize(1);
        setCreativeTab(ModItems.TAB);
        setUnlocalizedName("touhou_little_maid." + name);
        setTextureName(TouhouLittleMaid.MOD_ID + ":" + name);
    }

    @Override
    public boolean onEntityItemUpdate(EntityItem entity) {
        // PORT: upstream AbstractStoreMaidItem#onEntityItemUpdate. Entity has no invulnerability setter in 1.7.10.
        if (!entity.isEntityInvulnerable()) {
            ObfuscationReflectionHelper.setPrivateValue(Entity.class, entity, true, "invulnerable", "field_83001_bt");
        }
        NBTTagCompound data = entity.getEntityData();
        if (entity.posY < 0.0D) {
            data.setBoolean(VOID_SUSPENDED, true);
            entity.motionX = 0.0D;
            entity.motionY = 0.0D;
            entity.motionZ = 0.0D;
            entity.setPosition(entity.posX, 0.0D, entity.posZ);
        }
        if (data.getBoolean(VOID_SUSPENDED)) {
            // EntityItem subtracts this exact gravity after the hook; keep its pickup, age and Forge expiry updates.
            entity.motionY += 0.03999999910593033D;
        }
        return super.onEntityItemUpdate(entity);
    }

    public static boolean hasMaidData(ItemStack stack) {
        if (stack == null || !stack.hasTagCompound()) {
            return false;
        }
        NBTTagCompound tag = stack.getTagCompound();
        return tag.hasKey(MAID_INFO, 10) && !tag.getCompoundTag(MAID_INFO)
            .hasNoTags();
    }

    public static NBTTagCompound getMaidData(ItemStack stack) {
        if (!hasMaidData(stack)) {
            return new NBTTagCompound();
        }
        return migrateLegacyMaidData(
            (NBTTagCompound) stack.getTagCompound()
                .getCompoundTag(MAID_INFO)
                .copy());
    }

    /** Adds the missing registered type only to complete maid snapshots written by earlier port versions. */
    public static NBTTagCompound migrateLegacyMaidData(NBTTagCompound data) {
        if (data == null || data.hasKey("id")
            || !data.hasKey("UUIDMost", 4)
            || !data.hasKey("UUIDLeast", 4)
            || !data.hasKey("MaidSkin", 8)
            || !data.hasKey("MaidFlags", 99)
            || !data.hasKey("MaidExperience", 99)) {
            return data;
        }
        String id = EntityList.classToStringMapping.get(EntityMaid.class);
        if (id == null) {
            return data;
        }
        NBTTagCompound migrated = (NBTTagCompound) data.copy();
        migrated.setString("id", id);
        return migrated;
    }

    /** Returns whether stored data names the registered maid type. */
    public static boolean hasMaidEntityId(NBTTagCompound data) {
        String maidId = EntityList.classToStringMapping.get(EntityMaid.class);
        return data != null && data.hasKey("id", 8) && maidId != null && maidId.equals(data.getString("id"));
    }

    /** PORT: upstream ItemPhoto#useOn constructs the registered type before its transform event and NBT load. */
    protected static EntityMaid restorePhotoMaid(World world, ItemStack source, NBTTagCompound data, double x, double y,
        double z) {
        if (data == null || !data.hasKey("id", 8)) {
            return null;
        }
        String id = data.getString("id");
        Class<? extends Entity> entityType = EntityList.stringToClassMapping.get(id);
        if (entityType == null || !EntityMaid.class.isAssignableFrom(entityType)) {
            return null;
        }
        Entity entity = EntityList.createEntityByName(id, world);
        if (!(entity instanceof EntityMaid maid)) {
            return null;
        }
        MinecraftForge.EVENT_BUS.post(new MaidAndItemTransformEvent.ToMaid(maid, source, data));
        maid.readFromNBT(data);
        // PORT: photo restoration uses the destination world even when its stored Dimension differs.
        maid.dimension = world.provider.dimensionId;
        maid.setPosition(x, y, z);
        return maid;
    }

    public static void setMaidData(ItemStack stack, NBTTagCompound data) {
        if (stack == null) {
            return;
        }
        if (!stack.hasTagCompound()) {
            stack.setTagCompound(new NBTTagCompound());
        }
        stack.getTagCompound()
            .setTag(MAID_INFO, data);
    }

    /** Serializes {@code maid} into the item's {@code MaidInfo} compound. */
    public static void storeMaidData(ItemStack stack, EntityMaid maid) {
        NBTTagCompound data = writeMaidData(maid);
        setMaidData(stack, data);
        MinecraftForge.EVENT_BUS.post(new MaidAndItemTransformEvent.ToItem(maid, stack, data));
    }

    protected static NBTTagCompound writeMaidData(EntityMaid maid) {
        NBTTagCompound data = new NBTTagCompound();
        maid.writeToNBT(data);
        // PORT: upstream ItemCamera adds the registered entity id after saveWithoutId.
        String id = EntityList.getEntityString(maid);
        if (id != null) {
            data.setString("id", id);
        }
        // Every stored-item release overrides the destination position. Preserve root motion and
        // fall distance like upstream saveWithoutId/load; only film/altar rebirth resets those fields.
        data.removeTag("Pos");
        data.removeTag("Riding");
        return data;
    }

    protected static void storeMaidData(ItemStack stack, EntityMaid maid, NBTTagCompound data) {
        MinecraftForge.EVENT_BUS.post(new MaidAndItemTransformEvent.ToItem(maid, stack, data));
        setMaidData(stack, data);
    }

    /**
     * Restores a maid from {@code data}. The entity is only added to the world
     * on the server side; the caller still has to play the spawn effects.
     */
    public static EntityMaid spawnMaid(World world, NBTTagCompound data, double x, double y, double z) {
        return spawnMaid(world, null, data, x, y, z);
    }

    protected static EntityMaid spawnMaid(World world, ItemStack source, NBTTagCompound data, double x, double y,
        double z) {
        EntityMaid maid = new EntityMaid(world);
        if (source != null) {
            MinecraftForge.EVENT_BUS.post(new MaidAndItemTransformEvent.ToMaid(maid, source, data));
        }
        readMaidAdditionalData(maid, data);
        maid.dimension = world.provider.dimensionId;
        maid.setPosition(x, y, z);
        maid.motionX = 0;
        maid.motionY = 0;
        maid.motionZ = 0;
        maid.fallDistance = 0;
        return world.isRemote || addMaidToWorld(maid) ? maid : null;
    }

    /** PORT: film/altar restore living and maid data without loading Entity root identity or names. */
    public static void readMaidAdditionalData(EntityMaid maid, NBTTagCompound data) {
        maid.readMaidAdditionalData(data);
    }

    /** Keep duplicate-identity protection while preserving the upstream permissive spawn call. */
    protected static boolean addMaidToWorld(EntityMaid maid) {
        World world = maid.worldObj;
        var index = com.github.tartaricacid.touhoulittlemaid.world.data.MaidWorldData.get(world);
        if (index != null && index.hasLiveMaid(maid.getUniqueID())) {
            return false;
        }
        for (net.minecraft.world.WorldServer loaded : net.minecraftforge.common.DimensionManager.getWorlds()) {
            for (Object entry : loaded.loadedEntityList) {
                if (entry instanceof EntityMaid existing && !existing.isDead
                    && existing.getUniqueID()
                        .equals(maid.getUniqueID())) {
                    return false;
                }
            }
        }
        return world.spawnEntityInWorld(maid);
    }

    /** PORT: upstream EntityMaid#spawnExplosionParticle creates its cloud burst on the client. */
    public static void spawnMaidReleaseParticles(World world, double x, double y, double z) {
        if (world.isRemote) {
            for (int i = 0; i < 20; i++) {
                float motionX = (world.rand.nextFloat() - 0.5F) * 0.02F;
                float motionY = (world.rand.nextFloat() - 0.5F) * 0.02F;
                float motionZ = (world.rand.nextFloat() - 0.5F) * 0.02F;
                world.spawnParticle(
                    "cloud",
                    x + world.rand.nextFloat() - 0.5F,
                    y + world.rand.nextFloat() - 0.5F,
                    z + world.rand.nextFloat() - 0.5F,
                    motionX,
                    motionY,
                    motionZ);
            }
        }
    }
}
