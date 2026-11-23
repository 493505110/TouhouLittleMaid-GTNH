package com.github.tartaricacid.touhoulittlemaid.api.event;

import java.util.List;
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
        this.enableConditions.add(new Condition(key, predicate.test(this.entityMaid)));
    }
}
