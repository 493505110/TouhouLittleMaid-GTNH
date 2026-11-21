package com.github.tartaricacid.touhoulittlemaid.network;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

/** Toggles the wireless IO and filter modes from the container GUI. */
public class WirelessIOModeMessage implements IMessage {

    public boolean maidToChest;
    public boolean blacklist;

    public WirelessIOModeMessage() {}

    public WirelessIOModeMessage(boolean maidToChest, boolean blacklist) {
        this.maidToChest = maidToChest;
        this.blacklist = blacklist;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.maidToChest = buf.readBoolean();
        this.blacklist = buf.readBoolean();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeBoolean(this.maidToChest);
        buf.writeBoolean(this.blacklist);
    }
}
