package com.github.tartaricacid.touhoulittlemaid.api.event;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask.Condition;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.eventhandler.Cancelable;
import cpw.mods.fml.common.eventhandler.Event;

/** PORT: upstream MaidTaskEnableEvent with evaluated 1.7.10 condition entries. */
@Cancelable
public final class MaidTaskEnableEvent extends Event {

    private final IMaidTask targetTask;
    private final EntityMaid entityMaid;
    private final List<Condition> enableConditions;
    private final Map<Condition, Predicate<EntityMaid>> pending = new IdentityHashMap<>();

    public MaidTaskEnableEvent(IMaidTask targetTask, EntityMaid entityMaid, List<Condition> enableConditions) {
        this.targetTask = targetTask;
        this.entityMaid = entityMaid;
        this.enableConditions = enableConditions;
    }

    public MaidTaskEnableEvent(IMaidTask targetTask, EntityMaid entityMaid) {
        this(targetTask, entityMaid, new java.util.ArrayList<>());
    }

    public IMaidTask getTargetTask() {
        return this.targetTask;
    }

    public EntityMaid getEntityMaid() {
        return this.entityMaid;
    }

    public List<Condition> getEnableConditions() {
        return this.enableConditions;
    }

    public void addEnableConditionDesc(String key, boolean met) {
        this.enableConditions.add(new Condition(key, met));
    }

    public void addEnableConditionDesc(String key, Predicate<EntityMaid> predicate) {
        Condition entry = new Condition(key, false);
        this.enableConditions.add(entry);
        this.pending.put(entry, predicate);
    }

    /** Evaluate surviving entries after all listeners have finished, preserving order and duplicate keys. */
    public void resolveConditions() {
        if (this.pending.isEmpty()) return;
        this.enableConditions.replaceAll(entry -> {
            Predicate<EntityMaid> test = this.pending.get(entry);
            return test == null ? entry : new Condition(entry.key(), test.test(this.entityMaid));
        });
        this.pending.clear();
    }
}
