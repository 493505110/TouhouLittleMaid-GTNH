package com.github.tartaricacid.touhoulittlemaid.command;

import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ChatComponentText;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * Development command surface. Spawn is the only supported subcommand in P1.
 */
public class CommandTLM extends CommandBase {

    @Override
    public String getCommandName() {
        return "tlm";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/tlm spawn";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        if (args.length == 0 || !"spawn".equals(args[0])) {
            sender.addChatMessage(new ChatComponentText(getCommandUsage(sender)));
            return;
        }

        EntityPlayerMP player = getCommandSenderAsPlayer(sender);
        EntityMaid maid = new EntityMaid(player.worldObj);
        maid.setPosition(player.posX, player.posY, player.posZ);
        maid.setTamed(true);
        maid.setMaidOwner(player.getCommandSenderName());
        player.worldObj.spawnEntityInWorld(maid);
        sender.addChatMessage(new ChatComponentText("Spawned maid"));
    }
}
