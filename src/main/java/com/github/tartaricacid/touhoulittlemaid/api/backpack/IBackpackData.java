package com.github.tartaricacid.touhoulittlemaid.api.backpack;

import net.minecraft.nbt.NBTTagCompound;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/** MIT. PORT: upstream api/backpack/IBackpackData — Container progress fields replace ContainerData. */
public interface IBackpackData {

    void load(NBTTagCompound tag, EntityMaid maid);

    void save(NBTTagCompound tag, EntityMaid maid);

    default void serverTick(EntityMaid maid) {}

    /** Up to 256 signed 16-bit fields synchronized while the standard backpack container is open. */
    default int getFieldCount() {
        return 0;
    }

    default int getField(int index) {
        return 0;
    }

    default void setField(int index, int value) {}
}
