package com.github.tartaricacid.touhoulittlemaid.network;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ChatComponentTranslation;

import com.github.tartaricacid.touhoulittlemaid.gui.ModelSwitcherContainer;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityModelSwitcher;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

public class ModelSwitcherMessage implements IMessage {

    public static final int SAVE_DRAFT = 8;
    public static final int APPLY_DRAFT = 9;

    private int action;
    private String model = "";
    private String name = "";
    private int facing;
    private int x;
    private int y;
    private int z;
    private UUID editSessionId;
    private long editRevision;
    private int selectedIndex;
    private List<TileEntityModelSwitcher.Preset> presets = List.of();
    private boolean validSnapshot = true;

    public ModelSwitcherMessage() {}

    public ModelSwitcherMessage(int action, String model, String name, int facing) {
        this.action = action;
        this.model = model;
        this.name = name;
        this.facing = facing;
    }

    public ModelSwitcherMessage(int action, TileEntityModelSwitcher tile, UUID editSessionId,
        List<TileEntityModelSwitcher.Preset> presets, int selectedIndex) {
        this(action, tile, editSessionId, tile.getEditRevision(), presets, selectedIndex);
    }

    public ModelSwitcherMessage(int action, TileEntityModelSwitcher tile, UUID editSessionId, long editRevision,
        List<TileEntityModelSwitcher.Preset> presets, int selectedIndex) {
        this.action = action;
        this.x = tile.xCoord;
        this.y = tile.yCoord;
        this.z = tile.zCoord;
        this.editSessionId = editSessionId;
        this.editRevision = editRevision;
        this.presets = List.copyOf(presets);
        this.selectedIndex = selectedIndex;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        action = buf.readInt();
        if (action == SAVE_DRAFT || action == APPLY_DRAFT) {
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            editSessionId = new UUID(buf.readLong(), buf.readLong());
            editRevision = buf.readLong();
            selectedIndex = buf.readInt();
            int count = buf.readInt();
            if (count < 0 || count > TileEntityModelSwitcher.MAX_PRESETS) {
                validSnapshot = false;
                return;
            }
            List<TileEntityModelSwitcher.Preset> values = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                values.add(
                    new TileEntityModelSwitcher.Preset(
                        ByteBufUtils.readUTF8String(buf),
                        ByteBufUtils.readUTF8String(buf),
                        buf.readInt()));
            }
            presets = values;
            return;
        }
        model = ByteBufUtils.readUTF8String(buf);
        name = ByteBufUtils.readUTF8String(buf);
        facing = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(action);
        if (action == SAVE_DRAFT || action == APPLY_DRAFT) {
            buf.writeInt(x);
            buf.writeInt(y);
            buf.writeInt(z);
            buf.writeLong(editSessionId.getMostSignificantBits());
            buf.writeLong(editSessionId.getLeastSignificantBits());
            buf.writeLong(editRevision);
            buf.writeInt(selectedIndex);
            buf.writeInt(presets.size());
            for (TileEntityModelSwitcher.Preset preset : presets) {
                ByteBufUtils.writeUTF8String(buf, preset.model());
                ByteBufUtils.writeUTF8String(buf, preset.name());
                buf.writeInt(preset.facing());
            }
            return;
        }
        ByteBufUtils.writeUTF8String(buf, model);
        ByteBufUtils.writeUTF8String(buf, name);
        buf.writeInt(facing);
    }

    public static class Handler implements IMessageHandler<ModelSwitcherMessage, IMessage> {

        @Override
        public IMessage onMessage(ModelSwitcherMessage message, MessageContext context) {
            if (!context.side.isServer()) {
                return null;
            }
            EntityPlayerMP player = context.getServerHandler().playerEntity;
            ServerTasks.submit(() -> {
                if (player == null || !player.isEntityAlive() || !player.worldObj.playerEntities.contains(player)) {
                    return;
                }
                if (message.action == SAVE_DRAFT || message.action == APPLY_DRAFT) {
                    applyDraft(message, player);
                    return;
                }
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

        private static void applyDraft(ModelSwitcherMessage message, EntityPlayerMP player) {
            // The close-window packet can run before this queued task: validate the live block, not openContainer.
            if (!message.validSnapshot
                || player.getDistanceSq(message.x + 0.5D, message.y + 0.5D, message.z + 0.5D) > 64
                || !player.worldObj.blockExists(message.x, message.y, message.z)
                || !(player.worldObj
                    .getTileEntity(message.x, message.y, message.z) instanceof TileEntityModelSwitcher tile)
                || tile.isInvalid()
                || !tile.getEditSessionId()
                    .equals(message.editSessionId)
                || !tile.canEdit(player)) {
                return;
            }
            if (message.editRevision != tile.getEditRevision()) {
                player.addChatMessage(new ChatComponentTranslation("gui.touhou_little_maid.switcher.conflict"));
                player.playerNetServerHandler.sendPacket(tile.getDescriptionPacket());
                return;
            }
            if (!tile.replacePresets(message.presets, message.selectedIndex)) return;
            if (message.action == APPLY_DRAFT) {
                tile.applyPreset(false);
            }
        }
    }
}
