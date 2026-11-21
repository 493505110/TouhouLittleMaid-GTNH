package com.github.tartaricacid.touhoulittlemaid.network;

import net.minecraft.entity.player.EntityPlayerMP;

import com.github.tartaricacid.touhoulittlemaid.gui.ModelSwitcherContainer;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityModelSwitcher;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

public class ModelSwitcherMessage implements IMessage {

    private int action;
    private String model = "";
    private String name = "";
    private int facing;

    public ModelSwitcherMessage() {}

    public ModelSwitcherMessage(int action, String model, String name, int facing) {
        this.action = action;
        this.model = model;
        this.name = name;
        this.facing = facing;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        action = buf.readInt();
        model = ByteBufUtils.readUTF8String(buf);
        name = ByteBufUtils.readUTF8String(buf);
        facing = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(action);
        ByteBufUtils.writeUTF8String(buf, model);
        ByteBufUtils.writeUTF8String(buf, name);
        buf.writeInt(facing);
    }

    public static class Handler implements IMessageHandler<ModelSwitcherMessage, IMessage> {

        @Override
        public IMessage onMessage(ModelSwitcherMessage message, MessageContext context) {
            EntityPlayerMP player = context.getServerHandler().playerEntity;
            ServerTasks.submit(() -> {
                if (player.openContainer instanceof ModelSwitcherContainer container
                    && container.canInteractWith(player)) {
                    TileEntityModelSwitcher tile = container.switcher;
                    switch (message.action) {
                        case 0 -> tile.savePreset(
                            tile.getIndex(),
                            new TileEntityModelSwitcher.Preset(message.model, message.name, message.facing));
                        case 1 -> tile.capturePreset();
                        case 2 -> tile.removePreset();
                        case 3 -> tile.applyPreset(false);
                        case 4, 5 -> {
                            if (!tile.getPresets()
                                .isEmpty()) {
                                tile.setIndex(
                                    Math.floorMod(
                                        tile.getIndex() + (message.action == 4 ? -1 : 1),
                                        tile.getPresets()
                                            .size()));
                            }
                        }
                        default -> {}
                    }
                }
            });
            return null;
        }
    }
}
