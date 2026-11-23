package com.github.tartaricacid.touhoulittlemaid.network;

import net.minecraft.entity.player.EntityPlayerMP;

import com.github.tartaricacid.touhoulittlemaid.entity.data.inner.AttackListData;
import com.github.tartaricacid.touhoulittlemaid.gui.AttackTaskConfigContainer;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/** PORT: upstream SetAttackListMessage — apply a single edit to the active server window. */
public final class EditMaidAttackListMessage implements IMessage {

    public enum Edit {
        ADD,
        PREVIOUS,
        NEXT,
        REMOVE
    }

    private int windowId;
    private int maidId;
    private String entityType;
    private Edit edit;

    public EditMaidAttackListMessage() {}

    public EditMaidAttackListMessage(int windowId, int maidId, String entityType, Edit edit) {
        this.windowId = windowId;
        this.maidId = maidId;
        this.entityType = entityType;
        this.edit = edit;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.windowId = buf.readInt();
        this.maidId = buf.readInt();
        int operation = buf.readUnsignedByte();
        Edit[] edits = Edit.values();
        this.edit = operation < edits.length ? edits[operation] : null;
        this.entityType = ByteBufUtils.readUTF8String(buf);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(this.windowId);
        buf.writeInt(this.maidId);
        buf.writeByte(this.edit.ordinal());
        ByteBufUtils.writeUTF8String(buf, this.entityType);
    }

    private void apply(EntityPlayerMP player) {
        if (player.isDead || !player.worldObj.playerEntities.contains(player)
            || !(player.openContainer instanceof AttackTaskConfigContainer container)
            || container.windowId != this.windowId
            || container.getMaid()
                .getEntityId() != this.maidId
            || !container.canInteractWith(player)) {
            return;
        }
        AttackListData list = container.getMaid()
            .getAttackList();
        switch (this.edit) {
            case ADD -> list.add(this.entityType);
            case PREVIOUS -> list.cycle(this.entityType, -1);
            case NEXT -> list.cycle(this.entityType, 1);
            case REMOVE -> list.remove(this.entityType);
        }
    }

    public static class Handler implements IMessageHandler<EditMaidAttackListMessage, IMessage> {

        @Override
        public IMessage onMessage(EditMaidAttackListMessage message, MessageContext context) {
            EntityPlayerMP player = context.getServerHandler().playerEntity;
            if (player != null && message.edit != null
                && !message.entityType.isEmpty()
                && message.entityType.length() <= AttackListData.MAX_ID_LENGTH) {
                ServerTasks.submit(() -> message.apply(player));
            }
            return null;
        }
    }
}
