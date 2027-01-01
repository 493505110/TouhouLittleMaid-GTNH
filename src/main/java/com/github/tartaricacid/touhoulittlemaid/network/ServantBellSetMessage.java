package com.github.tartaricacid.touhoulittlemaid.network;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatAllowedCharacters;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ItemServantBell;
import com.github.tartaricacid.touhoulittlemaid.util.Utf16Text;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

// PORT: upstream network/message/ServantBellSetMessage.
public final class ServantBellSetMessage implements IMessage {

    private int maidId;
    private String tip = "";

    public ServantBellSetMessage() {}

    public ServantBellSetMessage(int maidId, String tip) {
        this.maidId = maidId;
        this.tip = tip;
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        this.maidId = buffer.readInt();
        this.tip = ByteBufUtils.readUTF8String(buffer);
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        buffer.writeInt(this.maidId);
        ByteBufUtils.writeUTF8String(buffer, this.tip);
    }

    public static final class Handler implements IMessageHandler<ServantBellSetMessage, IMessage> {

        @Override
        public IMessage onMessage(ServantBellSetMessage message, MessageContext context) {
            if (context.side.isServer() && validTip(message.tip)) {
                EntityPlayerMP player = context.getServerHandler().playerEntity;
                ServerTasks.submit(() -> apply(message, player));
            }
            return null;
        }

        private static boolean validTip(String tip) {
            return tip != null && Utf16Text.isWellFormed(tip)
                && !tip.isBlank()
                && tip.length() <= 32
                && tip.chars()
                    .allMatch(character -> ChatAllowedCharacters.isAllowedCharacter((char) character));
        }

        private static void apply(ServantBellSetMessage message, EntityPlayerMP player) {
            if (player == null || !player.isEntityAlive()
                || !player.worldObj.playerEntities.contains(player)
                || !(player.worldObj.getEntityByID(message.maidId) instanceof EntityMaid maid)
                || !maid.isEntityAlive()
                || !maid.isOwnedBy(player)
                || player.getDistanceSqToEntity(maid) > 64.0D) {
                return;
            }
            ItemStack held = player.getHeldItem();
            if (held == null || !(held.getItem() instanceof ItemServantBell)) {
                return;
            }
            ItemServantBell.recordMaidInfo(held, maid, message.tip);
            player.addChatMessage(
                new net.minecraft.util.ChatComponentTranslation("message.touhou_little_maid.servant_bell.bound"));
        }
    }
}
