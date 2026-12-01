package com.github.tartaricacid.touhoulittlemaid.network;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.potion.PotionEffect;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask.Condition;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.task.MaidTaskManager;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

// PORT: upstream network/message/SendEffectMessage — sync from the open 1.7.10 container,
// including tooltip conditions that depend on server-only inventory slots.
public class MaidStatusMessage implements IMessage {

    private int windowId;
    private int maidId;
    private boolean invulnerable;
    private int gomokuWinCount;
    private final List<Effect> effects = new ArrayList<>();
    private final Map<String, TaskStatus> tasks = new HashMap<>();

    public MaidStatusMessage() {}

    public MaidStatusMessage(int windowId, EntityMaid maid) {
        this.windowId = windowId;
        this.maidId = maid.getEntityId();
        this.invulnerable = maid.isEntityInvulnerable();
        this.gomokuWinCount = maid.getGomokuWinCount();
        for (PotionEffect effect : maid.getActivePotionEffects()) {
            this.effects.add(new Effect(effect.getPotionID(), effect.getAmplifier(), effect.getDuration()));
        }
        for (IMaidTask task : MaidTaskManager.getNotHiddenTaskList(maid)) {
            MaidTaskManager.TaskEnableStatus status = MaidTaskManager.evaluateEnable(task, maid);
            boolean enabled = status.enabled();
            List<Condition> conditions = task.getConditions(maid);
            if (!enabled || !status.conditions()
                .isEmpty() || !conditions.isEmpty()) {
                this.tasks.put(task.getId(), new TaskStatus(enabled, status.conditions(), conditions));
            }
        }
    }

    public boolean matches(int windowId, int maidId) {
        return this.windowId == windowId && this.maidId == maidId;
    }

    public boolean isInvulnerable() {
        return this.invulnerable;
    }

    public int getGomokuWinCount() {
        return this.gomokuWinCount;
    }

    public List<Effect> getEffects() {
        return this.effects;
    }

    public TaskStatus getTaskStatus(String taskId) {
        return this.tasks.get(taskId);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.windowId = buf.readInt();
        this.maidId = buf.readInt();
        this.invulnerable = buf.readBoolean();
        this.gomokuWinCount = Math.max(0, buf.readInt());
        int effectCount = buf.readUnsignedShort();
        for (int i = 0; i < effectCount; i++) {
            this.effects.add(new Effect(buf.readInt(), buf.readInt(), buf.readInt()));
        }
        int taskCount = buf.readUnsignedShort();
        for (int i = 0; i < taskCount; i++) {
            this.tasks.put(
                ByteBufUtils.readUTF8String(buf),
                new TaskStatus(buf.readBoolean(), readConditions(buf), readConditions(buf)));
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(this.windowId);
        buf.writeInt(this.maidId);
        buf.writeBoolean(this.invulnerable);
        buf.writeInt(this.gomokuWinCount);
        buf.writeShort(this.effects.size());
        for (Effect effect : this.effects) {
            buf.writeInt(effect.id());
            buf.writeInt(effect.amplifier());
            buf.writeInt(effect.duration());
        }
        buf.writeShort(this.tasks.size());
        this.tasks.forEach((id, task) -> {
            ByteBufUtils.writeUTF8String(buf, id);
            buf.writeBoolean(task.enabled());
            writeConditions(buf, task.enableConditions());
            writeConditions(buf, task.conditions());
        });
    }

    private static List<Condition> readConditions(ByteBuf buf) {
        int size = buf.readUnsignedShort();
        List<Condition> conditions = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            conditions.add(new Condition(ByteBufUtils.readUTF8String(buf), buf.readBoolean()));
        }
        return conditions;
    }

    private static void writeConditions(ByteBuf buf, List<Condition> conditions) {
        buf.writeShort(conditions.size());
        for (Condition condition : conditions) {
            ByteBufUtils.writeUTF8String(buf, condition.key());
            buf.writeBoolean(condition.met());
        }
    }

    public record Effect(int id, int amplifier, int duration) {}

    public record TaskStatus(boolean enabled, List<Condition> enableConditions, List<Condition> conditions) {}

    public static class Handler implements IMessageHandler<MaidStatusMessage, IMessage> {

        @Override
        public IMessage onMessage(MaidStatusMessage message, MessageContext context) {
            TouhouLittleMaid.PROXY.applyMaidStatus(message);
            return null;
        }
    }
}
