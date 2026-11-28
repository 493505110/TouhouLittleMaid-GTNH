package com.github.tartaricacid.touhoulittlemaid.api.entity.data;

import net.minecraft.nbt.NBTTagCompound;

/**
 * A typed key for custom data stored on a maid.
 *
 * <p>
 * Implementations should use a stable namespaced key and return independent
 * NBT compounds from their serialization methods.
 * </p>
 */
public interface TaskDataKey<T> {

    /** Stable key used to identify this value in maid NBT. */
    String getKey();

    /** Serialize this value for the maid's saved data. */
    NBTTagCompound writeSaveData(T data);

    /** Deserialize this value from the maid's saved data. */
    T readSaveData(NBTTagCompound data);

    /** Serialize the client-visible part of this value. */
    default NBTTagCompound writeSyncData(T data) {
        return writeSaveData(data);
    }

    /** Deserialize the client-visible part of this value. */
    default T readSyncData(NBTTagCompound data) {
        return readSaveData(data);
    }
}
