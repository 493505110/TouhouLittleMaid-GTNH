package com.github.tartaricacid.touhoulittlemaid.entity.data;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;

import net.minecraft.nbt.NBTTagCompound;

import com.github.tartaricacid.touhoulittlemaid.api.entity.data.TaskDataKey;

/** Per-maid storage for extension task data. */
public final class MaidTaskDataMaps {

    private static final String TAG_NAME = "MaidTaskDataMaps";

    private final Map<TaskDataKey<?>, Object> values = new IdentityHashMap<>();

    @SuppressWarnings("unchecked")
    public <T> T getData(TaskDataKey<T> key) {
        return (T) values.get(key);
    }

    public <T> T getOrCreateData(TaskDataKey<T> key, T defaultValue) {
        Objects.requireNonNull(defaultValue, "defaultValue");
        T value = getData(key);
        if (value != null || values.containsKey(key)) {
            return value;
        }
        values.put(key, defaultValue);
        return defaultValue;
    }

    public <T> void setData(TaskDataKey<T> key, T value) {
        values.put(key, Objects.requireNonNull(value, "value"));
    }

    public NBTTagCompound writeSaveData() {
        NBTTagCompound result = new NBTTagCompound();
        for (Map.Entry<TaskDataKey<?>, Object> entry : values.entrySet()) {
            writeSaveEntry(result, entry.getKey(), entry.getValue());
        }
        return result;
    }

    public void readSaveData(NBTTagCompound entityTag) {
        readData(entityTag.getCompoundTag(TAG_NAME), false);
    }

    public NBTTagCompound getSyncData() {
        NBTTagCompound result = new NBTTagCompound();
        for (Map.Entry<TaskDataKey<?>, Object> entry : values.entrySet()) {
            writeSyncEntry(result, entry.getKey(), entry.getValue());
        }
        return result;
    }

    public void readSyncData(NBTTagCompound syncTag) {
        readData(syncTag, true);
    }

    public void writeToEntityTag(NBTTagCompound entityTag) {
        entityTag.setTag(TAG_NAME, writeSaveData());
    }

    private void readData(NBTTagCompound dataTag, boolean sync) {
        values.clear();
        for (Object keyObject : dataTag.func_150296_c()) {
            String id = (String) keyObject;
            TaskDataKey<?> key = TaskDataRegister.INSTANCE.getValue(id);
            if (key != null) {
                readEntry(key, dataTag.getCompoundTag(id), sync);
            }
        }
    }

    @SuppressWarnings({ "rawtypes", "unchecked" })
    private static void writeSaveEntry(NBTTagCompound result, TaskDataKey key, Object value) {
        NBTTagCompound data = key.writeSaveData(value);
        if (data != null) {
            result.setTag(key.getKey(), data);
        }
    }

    @SuppressWarnings({ "rawtypes", "unchecked" })
    private static void writeSyncEntry(NBTTagCompound result, TaskDataKey key, Object value) {
        NBTTagCompound data = key.writeSyncData(value);
        if (data != null) {
            result.setTag(key.getKey(), data);
        }
    }

    @SuppressWarnings({ "rawtypes", "unchecked" })
    private void readEntry(TaskDataKey key, NBTTagCompound data, boolean sync) {
        Object value = sync ? key.readSyncData(data) : key.readSaveData(data);
        if (value != null) {
            values.put(key, value);
        }
    }
}
