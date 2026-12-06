package com.github.tartaricacid.touhoulittlemaid.network;

import java.util.Objects;

import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

// MIT. PORT: Patchouli network/MessageOpenBookGui — server requests use the client proxy's task queue.
public final class OpenPatchouliBookMessage implements IMessage {

    private static final int MAX_ID_BYTES = 512;
    private static final int MAX_PAGE = 1_000_000;
    public ResourceLocation book;
    public String entry;
    public int page;

    public OpenPatchouliBookMessage() {}

    public OpenPatchouliBookMessage(ResourceLocation book, String entry, int page) {
        this.book = Objects.requireNonNull(book, "book");
        this.entry = entry;
        this.page = Math.max(0, page);
        validate();
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        String id = readString(buffer);
        if (!id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) throw new IllegalArgumentException("Invalid book ID");
        book = new ResourceLocation(id);
        entry = buffer.readBoolean() ? readString(buffer) : null;
        page = buffer.readInt();
        validate();
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        validate();
        ByteBufUtils.writeUTF8String(buffer, book.toString());
        buffer.writeBoolean(entry != null);
        if (entry != null) ByteBufUtils.writeUTF8String(buffer, entry);
        buffer.writeInt(page);
    }

    private static String readString(ByteBuf buffer) {
        int start = buffer.readerIndex();
        int length = ByteBufUtils.readVarInt(buffer, 2);
        if (length < 0 || length > MAX_ID_BYTES || length > buffer.readableBytes()) {
            throw new IllegalArgumentException("Invalid book packet string length");
        }
        buffer.readerIndex(start);
        return ByteBufUtils.readUTF8String(buffer);
    }

    private void validate() {
        String id = Objects.requireNonNull(book, "book")
            .toString();
        if (id.length() > MAX_ID_BYTES || !id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
            throw new IllegalArgumentException("Invalid book ID");
        }
        if (entry != null && (entry.length() > MAX_ID_BYTES
            || !entry.isEmpty() && !entry.matches("(?:[a-z0-9_.-]+:)?[a-z0-9_./-]+(?:#[a-zA-Z0-9_./-]+)?"))) {
            throw new IllegalArgumentException("Invalid book entry ID");
        }
        if (page < 0 || page > MAX_PAGE) throw new IllegalArgumentException("Invalid book page");
    }

    public static final class Handler implements IMessageHandler<OpenPatchouliBookMessage, IMessage> {

        @Override
        public IMessage onMessage(OpenPatchouliBookMessage message, MessageContext context) {
            if (context.side.isClient()) {
                TouhouLittleMaid.PROXY.openPatchouliBook(message.book, message.entry, message.page);
            }
            return null;
        }
    }
}
