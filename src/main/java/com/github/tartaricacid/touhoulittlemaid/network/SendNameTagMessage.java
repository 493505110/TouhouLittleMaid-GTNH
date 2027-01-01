package com.github.tartaricacid.touhoulittlemaid.network;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatAllowedCharacters;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.util.Utf16Text;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

// PORT: upstream network/message/SendNameTagMessage — validate the held tag and target on the 1.7.10 server tick.
public final class SendNameTagMessage implements IMessage {

    public static final int MAX_NAME_LENGTH = 32;

    private int maidId;
    private String name;
    private boolean alwaysShow;

    public SendNameTagMessage() {}

    public SendNameTagMessage(int maidId, String name, boolean alwaysShow) {
        this.maidId = maidId;
        this.name = name;
        this.alwaysShow = alwaysShow;
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        this.maidId = buffer.readInt();
        this.name = ByteBufUtils.readUTF8String(buffer);
        this.alwaysShow = buffer.readBoolean();
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        buffer.writeInt(this.maidId);
        ByteBufUtils.writeUTF8String(buffer, this.name);
        buffer.writeBoolean(this.alwaysShow);
    }

    public static final class Handler implements IMessageHandler<SendNameTagMessage, IMessage> {

        @Override
        public IMessage onMessage(SendNameTagMessage message, MessageContext context) {
            if (context.side.isServer() && isValidName(message.name)) {
                EntityPlayerMP player = context.getServerHandler().playerEntity;
                ServerTasks.submit(() -> apply(message, player));
            }
            return null;
        }

        private static boolean isValidName(String name) {
            return Utf16Text.isWellFormed(name) && !name.isBlank()
                && name.length() <= MAX_NAME_LENGTH
                && name.chars()
                    .allMatch(character -> ChatAllowedCharacters.isAllowedCharacter((char) character));
        }

        private static void apply(SendNameTagMessage message, EntityPlayerMP player) {
            if (player == null || !player.isEntityAlive()
                || !player.worldObj.playerEntities.contains(player)
                || !(player.worldObj.getEntityByID(message.maidId) instanceof EntityMaid maid)
                || !maid.isEntityAlive()
                || !maid.isOwnedBy(player)
                || player.getDistanceSqToEntity(maid) > 64.0D) {
                return;
            }
            ItemStack held = player.getHeldItem();
            if (held == null || held.getItem() != Items.name_tag || held.stackSize <= 0 || held.hasDisplayName()) {
                return;
            }
            maid.setCustomNameTag(message.name);
            maid.setAlwaysRenderNameTag(message.alwaysShow);
            maid.func_110163_bv();
            if (!player.capabilities.isCreativeMode && --held.stackSize == 0) {
                player.inventory.setInventorySlotContents(player.inventory.currentItem, null);
            }
        }
    }
}
