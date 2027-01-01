package com.github.tartaricacid.touhoulittlemaid.item;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.EntityMinecartCommandBlock;
import net.minecraft.entity.ai.EntityMinecartMobSpawner;
import net.minecraft.entity.item.EntityFallingBlock;
import net.minecraft.entity.item.EntityMinecart;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

// PORT: upstream SpawnEggItem#getType and EntityType#appendDefaultStackConfig use target-native entity NBT.
final class SpawnEggEntityData {

    private SpawnEggEntityData() {}

    static Class<? extends Entity> type(ItemStack stack, Class<? extends Entity> fallback) {
        NBTTagCompound data = entityTag(stack);
        if (data != null && data.hasKey("id", 8)) {
            String name = data.getString("id");
            Class<? extends Entity> selected = EntityList.stringToClassMapping.get(name);
            if (selected == null && name.indexOf(':') > 0) {
                // Forge's target registration prefixes mod entities with "modid." rather than ResourceLocation ':'.
                selected = EntityList.stringToClassMapping.get(name.replace(':', '.'));
            }
            if (selected != null) {
                return selected;
            }
        }
        return fallback;
    }

    static Entity create(ItemStack stack, World world, Class<? extends Entity> fallback) {
        String name = EntityList.classToStringMapping.get(type(stack, fallback));
        return name == null ? null : EntityList.createEntityByName(name, world);
    }

    static void initialize(Entity entity) {
        if (entity instanceof EntityLiving living) {
            living.rotationYawHead = living.rotationYaw;
            living.renderYawOffset = living.rotationYaw;
            living.onSpawnWithEgg(null);
            living.playLivingSound();
        }
    }

    static void position(Entity entity, World world, int x, int y, int z, boolean offset, boolean extendDown) {
        double offsetY = 0.0D;
        if (offset) {
            // Entity#setPosition uses posY - yOffset + ySize for the box bottom.
            // EntityType#getYOffset is expressed from the box bottom, so compensate
            // before asking 1.7.10 to construct the collision box.
            entity.setPosition(x + 0.5D, y + 1.0D + entity.yOffset - entity.ySize, z + 0.5D);
            double descent = extendDown ? -2.0D : -1.0D;
            AxisAlignedBB query = AxisAlignedBB.getBoundingBox(x, extendDown ? y - 1 : y, z, x + 1, y + 1, z + 1);
            for (AxisAlignedBB collision : world.func_147461_a(query)) {
                descent = collision.calculateYOffset(entity.boundingBox, descent);
            }
            // Modern getCollisions(null, query) also includes solid entities. The target equivalent is the
            // optional getBoundingBox collision surface; ordinary living entities return null.
            for (Entity existing : world
                .getEntitiesWithinAABBExcludingEntity(null, query.expand(1.0E-7D, 1.0E-7D, 1.0E-7D))) {
                AxisAlignedBB collision = existing.getBoundingBox();
                if (!existing.isDead && collision != null) {
                    descent = collision.calculateYOffset(entity.boundingBox, descent);
                }
            }
            offsetY = 1.0D + descent;
        }
        entity.setLocationAndAngles(
            x + 0.5D,
            // setLocationAndAngles adds yOffset itself, unlike setPosition above.
            y + offsetY - entity.ySize,
            z + 0.5D,
            MathHelper.wrapAngleTo180_float(world.rand.nextFloat() * 360.0F),
            0.0F);
    }

    static void configure(Entity entity, ItemStack stack, EntityPlayer player) {
        if (stack.hasDisplayName()) {
            setName(entity, stack.getDisplayName());
        }
        NBTTagCompound data = entityTag(stack);
        if (data == null || !canSetNbt(entity, player)) {
            return;
        }
        NBTTagCompound snapshot = new NBTTagCompound();
        entity.writeToNBT(snapshot);
        snapshot = (NBTTagCompound) snapshot.copy();
        merge(snapshot, data);
        // 1.7.10 saves both fields and reads HealF first. A native Health override must not be shadowed by the
        // snapshot.
        if (entity instanceof EntityLivingBase && data.hasKey("Health", 99) && !data.hasKey("HealF", 99)) {
            snapshot.setFloat("HealF", data.getFloat("Health"));
        }
        // Native living/minecart readers ignore an empty name, so clear it before loading an explicit empty override.
        if (data.hasKey("CustomName", 8)) {
            setName(entity, data.getString("CustomName"));
        }
        // Upstream 1.20.1 also loads an explicitly supplied UUID; native UUIDMost/UUIDLeast and Forge legacy keys
        // apply.
        entity.readFromNBT(snapshot);
    }

    private static NBTTagCompound entityTag(ItemStack stack) {
        NBTTagCompound root = stack.getTagCompound();
        return root != null && root.hasKey("EntityTag", 10) ? root.getCompoundTag("EntityTag") : null;
    }

    private static boolean canSetNbt(Entity entity, EntityPlayer player) {
        if (!(entity instanceof EntityMinecartCommandBlock) && !(entity instanceof EntityMinecartMobSpawner)
            && !(entity instanceof EntityFallingBlock)) {
            return true;
        }
        MinecraftServer server = MinecraftServer.getServer();
        return player != null && server != null
            && server.getConfigurationManager()
                .func_152596_g(player.getGameProfile());
    }

    private static void setName(Entity entity, String name) {
        if (entity instanceof EntityLiving living) {
            living.setCustomNameTag(name);
        } else if (entity instanceof EntityMinecart minecart) {
            minecart.setMinecartName(name);
        }
    }

    private static void merge(NBTTagCompound target, NBTTagCompound source) {
        for (String key : source.func_150296_c()) {
            NBTBase value = source.getTag(key);
            if (value instanceof NBTTagCompound nested && target.hasKey(key, 10)) {
                merge(target.getCompoundTag(key), nested);
            } else {
                target.setTag(key, value.copy());
            }
        }
    }
}
