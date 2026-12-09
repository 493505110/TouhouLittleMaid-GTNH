package com.github.tartaricacid.touhoulittlemaid.item;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.MobSpawnerBaseLogic;
import net.minecraft.tileentity.TileEntityMobSpawner;
import net.minecraft.world.World;

// PORT: upstream ForgeSpawnEggItem -> SpawnEggItem#useOn changes only the spawner's next entity type.
final class SpawnEggSpawner {

    private SpawnEggSpawner() {}

    static boolean use(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        Class<? extends Entity> entityType) {
        if (stack.stackSize <= 0 || !world.canMineBlock(player, x, y, z)
            || !player.canPlayerEdit(x, y, z, side, stack)
            || !(world.getTileEntity(x, y, z) instanceof TileEntityMobSpawner spawner)) {
            return false;
        }
        String name = EntityList.classToStringMapping.get(SpawnEggEntityData.type(stack, entityType));
        if (name == null) {
            return false;
        }
        MobSpawnerBaseLogic logic = spawner.func_145881_a();
        logic.setEntityName(name);
        if (logic.getRandomEntity() != null) {
            NBTTagCompound properties = (NBTTagCompound) logic.getRandomEntity().field_98222_b.copy();
            if (properties.hasKey("id", 8)) {
                properties.setString("id", name);
            }
            // The 1.7.10 SpawnData entry takes precedence over the plain EntityId field.
            logic.setRandomEntity(logic.new WeightedRandomMinecart(properties, name));
        }
        spawner.markDirty();
        world.markBlockForUpdate(x, y, z);
        // Both vanilla generations restore creative stacks in the outer player-use manager.
        --stack.stackSize;
        return true;
    }
}
