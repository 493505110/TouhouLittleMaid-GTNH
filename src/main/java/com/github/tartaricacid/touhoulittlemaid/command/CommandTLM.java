package com.github.tartaricacid.touhoulittlemaid.command;

import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.PlayerSelector;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.Vec3;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.capability.MaidNumCapability;
import com.github.tartaricacid.touhoulittlemaid.capability.PowerCapability;
import com.github.tartaricacid.touhoulittlemaid.command.subcommand.BackupCommand;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.model.MaidModelSpawnCatalog;
import com.github.tartaricacid.touhoulittlemaid.task.MaidTaskManager;

/**
 * Development and operator command surface.
 */
public class CommandTLM extends CommandBase {

    @Override
    public String getCommandName() {
        return "tlm";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/tlm spawn | /tlm status | /tlm task <id> | /tlm <maid_num|power> <get|set|add|min> <player> [count]"
            + " | /tlm maid <entityId> <xp count|no_ai true/false> | /tlm pack reload"
            + " | /tlm backup get <player> [maidUUID [file]]";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        if (args.length > 0 && "backup".equals(args[0])) {
            BackupCommand.execute(sender, args);
            return;
        }
        if (args.length > 0 && "pack".equals(args[0])) {
            reloadServerModelCatalog(sender, args);
            return;
        }
        if (args.length > 0 && "maid".equals(args[0])) {
            handleMaid(sender, args);
            return;
        }
        if (args.length > 0 && "power".equals(args[0])) {
            handlePower(sender, args);
            return;
        }
        if (args.length > 0 && "maid_num".equals(args[0])) {
            handleMaidNum(sender, args);
            return;
        }
        if (args.length > 0 && "status".equals(args[0])) {
            EntityPlayerMP player = getCommandSenderAsPlayer(sender);
            java.util.List<EntityMaid> maids = player.worldObj
                .getEntitiesWithinAABB(EntityMaid.class, player.boundingBox.expand(16.0D, 16.0D, 16.0D));
            if (maids.isEmpty()) {
                sender.addChatMessage(new ChatComponentText("No maid within 16 blocks"));
                return;
            }
            for (EntityMaid maid : maids) {
                net.minecraft.entity.EntityLivingBase owner = maid.getOwner();
                sender.addChatMessage(
                    new ChatComponentText(
                        String.format(
                            "maid tamed=%s sitting=%s owner=%s dist=%.1f onGround=%s noPath=%s pos=(%.1f, %.1f, %.1f)",
                            maid.isTamed(),
                            maid.isSitting(),
                            owner == null ? "null" : owner.getCommandSenderName(),
                            Math.sqrt(maid.getDistanceSqToEntity(player)),
                            maid.onGround,
                            maid.getNavigator()
                                .noPath(),
                            maid.posX,
                            maid.posY,
                            maid.posZ)));
            }
            return;
        }

        if (args.length > 0 && "task".equals(args[0])) {
            if (args.length < 2) {
                sender.addChatMessage(new ChatComponentText("Available tasks: " + join(MaidTaskManager.ids())));
                return;
            }
            EntityPlayerMP player = getCommandSenderAsPlayer(sender);
            EntityMaid nearest = null;
            double nearestSq = Double.MAX_VALUE;
            for (EntityMaid maid : player.worldObj
                .getEntitiesWithinAABB(EntityMaid.class, player.boundingBox.expand(32.0D, 32.0D, 32.0D))) {
                double distSq = maid.getDistanceSqToEntity(player);
                if (distSq < nearestSq) {
                    nearestSq = distSq;
                    nearest = maid;
                }
            }
            if (nearest == null) {
                sender.addChatMessage(new ChatComponentText("No maid within 32 blocks"));
                return;
            }
            if (!nearest.setTask(args[1])) {
                sender.addChatMessage(new ChatComponentText("Unknown task: " + args[1]));
                sender.addChatMessage(new ChatComponentText("Available tasks: " + join(MaidTaskManager.ids())));
                return;
            }
            sender.addChatMessage(new ChatComponentText("Maid task set to " + args[1]));
            return;
        }

        if (args.length == 0 || !"spawn".equals(args[0])) {
            sender.addChatMessage(new ChatComponentText(getCommandUsage(sender)));
            return;
        }

        EntityPlayerMP player = getCommandSenderAsPlayer(sender);

        // Spawn two blocks ahead instead of inside the player: an overlapping
        // entity is nearly impossible to right-click.
        Vec3 look = player.getLookVec();
        double dx = look.xCoord;
        double dz = look.zCoord;
        double length = Math.sqrt(dx * dx + dz * dz);
        if (length < 0.1D) {
            dx = 0.0D;
            dz = 1.0D;
        } else {
            dx /= length;
            dz /= length;
        }
        double x = player.posX + dx * 2.0D;
        double y = player.posY;
        double z = player.posZ + dz * 2.0D;

        EntityMaid maid = new EntityMaid(player.worldObj);
        maid.setPosition(x, y, z);
        maid.setMaidOwner(player);
        if (!player.worldObj.spawnEntityInWorld(maid)) {
            sender.addChatMessage(new ChatComponentText("Maid spawn rejected"));
            return;
        }
        sender.addChatMessage(new ChatComponentText(String.format("Spawned maid at %.1f %.1f %.1f", x, y, z)));
    }

    private void reloadServerModelCatalog(ICommandSender sender, String[] args) {
        if (args.length != 2 || !"reload".equals(args[1])) {
            sender.addChatMessage(new ChatComponentText("Usage: /tlm pack reload"));
            return;
        }
        MaidModelSpawnCatalog.reload();
        TouhouLittleMaid.PROXY.reloadClientMaidModelPacks();
        sender.addChatMessage(new ChatComponentText("Reloaded server maid model catalog"));
    }

    private void handleMaid(ICommandSender sender, String[] args) {
        if (args.length != 4 || !("xp".equals(args[2]) || "no_ai".equals(args[2]))) {
            sender.addChatMessage(new ChatComponentText(getCommandUsage(sender)));
            return;
        }
        int entityId = parseInt(sender, args[1]);
        Entity target = sender.getEntityWorld()
            .getEntityByID(entityId);
        if (target == null) {
            sender.addChatMessage(
                new ChatComponentTranslation("commands.touhou_little_maid.maid.entity_not_found", entityId));
            return;
        }
        if (!(target instanceof EntityMaid maid)) {
            sender.addChatMessage(new ChatComponentTranslation("commands.touhou_little_maid.maid.not_maid"));
            return;
        }
        if ("no_ai".equals(args[2])) {
            boolean noAi = parseBoolean(sender, args[3]);
            maid.setNoAi(noAi);
            sender.addChatMessage(new ChatComponentTranslation("commands.touhou_little_maid.maid.no_ai.success", noAi));
        } else {
            maid.setExperience(parseInt(sender, args[3]));
            sender.addChatMessage(
                new ChatComponentTranslation("commands.touhou_little_maid.maid.xp.success", maid.getExperience()));
        }
    }

    private static String join(Iterable<String> values) {
        StringBuilder builder = new StringBuilder();
        for (String value : values) {
            if (builder.length() > 0) {
                builder.append(", ");
            }
            builder.append(value);
        }
        return builder.toString();
    }

    // PORT: upstream command/subcommand/MaidNumCommand — 1.7.10 player selectors return arrays.
    private void handleMaidNum(ICommandSender sender, String[] args) {
        boolean query = args.length == 3 && "get".equals(args[1]);
        boolean change = args.length == 4 && ("set".equals(args[1]) || "add".equals(args[1]) || "min".equals(args[1]));
        if (!query && !change) {
            sender.addChatMessage(new ChatComponentText(getCommandUsage(sender)));
            return;
        }
        int count = query ? 0 : parseIntBounded(sender, args[3], 0, Integer.MAX_VALUE);
        EntityPlayerMP[] targets = PlayerSelector.matchPlayers(sender, args[2]);
        if (targets == null || targets.length == 0) {
            targets = new EntityPlayerMP[] { getPlayer(sender, args[2]) };
        }
        for (EntityPlayerMP target : targets) {
            switch (args[1]) {
                case "set" -> MaidNumCapability.set(target, count);
                case "add" -> MaidNumCapability.add(target, count);
                case "min" -> MaidNumCapability.min(target, count);
                default -> {}
            }
            sender.addChatMessage(
                new ChatComponentText(
                    target.getCommandSenderName() + ": "
                        + MaidNumCapability.get(target)
                        + "/"
                        + GeneralConfig.ownerMaxMaidNum));
        }
    }

    private void handlePower(ICommandSender sender, String[] args) {
        boolean query = args.length == 3 && "get".equals(args[1]);
        boolean change = args.length == 4 && ("set".equals(args[1]) || "add".equals(args[1]) || "min".equals(args[1]));
        if (!query && !change) {
            sender.addChatMessage(new ChatComponentText(getCommandUsage(sender)));
            return;
        }
        float amount = query ? 0 : (float) parseDoubleBounded(sender, args[3], 0, PowerCapability.MAX_POWER);
        EntityPlayerMP[] targets = PlayerSelector.matchPlayers(sender, args[2]);
        if (targets == null || targets.length == 0) {
            targets = new EntityPlayerMP[] { getPlayer(sender, args[2]) };
        }
        for (EntityPlayerMP target : targets) {
            switch (args[1]) {
                case "set" -> PowerCapability.set(target, amount);
                case "add" -> PowerCapability.add(target, amount);
                case "min" -> PowerCapability.min(target, amount);
                default -> sender.addChatMessage(
                    new ChatComponentTranslation(
                        "commands.touhou_little_maid.power.get.info",
                        target.getCommandSenderName(),
                        PowerCapability.get(target)));
            }
        }
        if (change) {
            sender.addChatMessage(
                new ChatComponentTranslation("commands.touhou_little_maid.power.handle.info", targets.length));
        }
    }
}
