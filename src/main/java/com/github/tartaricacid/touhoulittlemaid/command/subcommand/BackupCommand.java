package com.github.tartaricacid.touhoulittlemaid.command.subcommand;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.event.ClickEvent;
import net.minecraft.event.HoverEvent;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.ChatStyle;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;

import com.github.tartaricacid.touhoulittlemaid.item.ItemCamera;
import com.github.tartaricacid.touhoulittlemaid.world.backups.MaidBackupsManager;

// PORT: upstream command/subcommand/BackupCommand — CommandBase and 1.7.10 chat replace Brigadier.
public final class BackupCommand {

    private static final String KEY = "message.touhou_little_maid.maid_backup.";
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("(MM/dd HH:mm 'UTC')", Locale.ROOT)
        .withZone(ZoneOffset.UTC);

    private BackupCommand() {}

    public static void execute(ICommandSender sender, String[] args) {
        if (!sender.canCommandSenderUseCommand(2, "tlm")) {
            send(sender, EnumChatFormatting.RED, "commands.generic.permission");
            return;
        }
        if (args.length < 3 || args.length > 5 || !"get".equals(args[1])) {
            send(sender, EnumChatFormatting.RED, KEY + "usage");
            return;
        }
        EntityPlayerMP player = CommandBase.getPlayer(sender, args[2]);
        UUID ownerId = player.getUniqueID();
        Map<UUID, MaidBackupsManager.IndexEntry> index = MaidBackupsManager.getMaidIndex(player.worldObj, ownerId);
        if (args.length == 3) {
            listMaids(sender, player, index);
            return;
        }
        UUID maidId;
        try {
            maidId = UUID.fromString(args[3]);
        } catch (IllegalArgumentException invalid) {
            send(sender, EnumChatFormatting.RED, KEY + "maid.invalid_uuid", args[3]);
            return;
        }
        MaidBackupsManager.IndexEntry entry = index.get(maidId);
        if (entry == null) {
            send(sender, EnumChatFormatting.RED, KEY + "maid.not_found", maidId);
            return;
        }
        if (args.length == 4) {
            List<String> files = MaidBackupsManager.getMaidBackupFiles(player.worldObj, ownerId, maidId);
            if (files.isEmpty()) {
                send(sender, EnumChatFormatting.RED, KEY + "maid.no_data", entry.name());
                return;
            }
            send(sender, EnumChatFormatting.DARK_GREEN, KEY + "maid.separator", entry.name());
            for (String file : files) {
                IChatComponent row = new ChatComponentText(file);
                row.setChatStyle(clickable(EnumChatFormatting.DARK_PURPLE, command(player, maidId) + " " + file));
                sender.addChatMessage(row);
            }
            return;
        }
        NBTTagCompound data = MaidBackupsManager.readBackup(player.worldObj, ownerId, maidId, args[4]);
        if (data == null || data.hasNoTags()) {
            send(sender, EnumChatFormatting.RED, KEY + "file.not_found", args[4]);
            return;
        }
        if (!ItemCamera.giveMaidPhoto(player.worldObj, data, player)) {
            send(sender, EnumChatFormatting.RED, KEY + "file.delivery_failed", player.getCommandSenderName());
            return;
        }
        send(sender, EnumChatFormatting.GREEN, KEY + "file.success", player.getCommandSenderName(), args[4]);
    }

    private static void listMaids(ICommandSender sender, EntityPlayerMP player,
        Map<UUID, MaidBackupsManager.IndexEntry> index) {
        if (index.isEmpty()) {
            send(sender, EnumChatFormatting.RED, KEY + "player.no_data", player.getCommandSenderName());
            return;
        }
        List<Map.Entry<UUID, MaidBackupsManager.IndexEntry>> entries = new ArrayList<>(index.entrySet());
        entries.sort(
            (first, second) -> Long.compare(
                second.getValue()
                    .timestamp(),
                first.getValue()
                    .timestamp()));
        send(sender, EnumChatFormatting.DARK_GREEN, KEY + "player.separator", player.getCommandSenderName());
        int number = 1;
        for (Map.Entry<UUID, MaidBackupsManager.IndexEntry> maid : entries) {
            MaidBackupsManager.IndexEntry entry = maid.getValue();
            IChatComponent hover = new ChatComponentText(maid.getKey() + "\n")
                .appendSibling(
                    new ChatComponentTranslation("tooltips.touhou_little_maid.fox_scroll.dimension", entry.dimension()))
                .appendText("\n")
                .appendSibling(
                    new ChatComponentTranslation(
                        "tooltips.touhou_little_maid.fox_scroll.position",
                        (int) Math.floor(entry.x()),
                        (int) Math.floor(entry.y()),
                        (int) Math.floor(entry.z())));
            IChatComponent row = new ChatComponentTranslation(
                KEY + "player.row",
                number++,
                entry.name(),
                TIME.format(Instant.ofEpochMilli(entry.timestamp())));
            row.setChatStyle(
                clickable(EnumChatFormatting.GOLD, command(player, maid.getKey()))
                    .setChatHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, hover)));
            sender.addChatMessage(row);
        }
    }

    private static String command(EntityPlayerMP player, UUID maidId) {
        return "/tlm backup get " + player.getCommandSenderName() + " " + maidId;
    }

    private static ChatStyle clickable(EnumChatFormatting color, String command) {
        return new ChatStyle().setColor(color)
            .setUnderlined(true)
            .setChatClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command));
    }

    private static void send(ICommandSender sender, EnumChatFormatting color, String key, Object... args) {
        IChatComponent component = new ChatComponentTranslation(key, args);
        component.setChatStyle(new ChatStyle().setColor(color));
        sender.addChatMessage(component);
    }
}
