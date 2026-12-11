package com.darkhunter.voxelshift.command;

import com.darkhunter.voxelshift.morph.MorphData;
import com.darkhunter.voxelshift.morph.MorphManager;
import com.darkhunter.voxelshift.morph.MorphTarget;
import com.darkhunter.voxelshift.network.VoxelShiftNetwork.Action;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextComponentString;

import java.util.Locale;

public final class VoxelShiftCommand extends CommandBase {
    @Override
    public String getName() {
        return "vs";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/vs morph [mob|block|item|object] <id> [variant] | unmorph | scale <value> | baby | random | disguise";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 0;
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        EntityPlayerMP player = getCommandSenderAsPlayer(sender);
        if (args.length == 0) {
            player.sendMessage(new TextComponentString(getUsage(sender)));
            return;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "unmorph" -> action(player, Action.UNMORPH);
            case "baby" -> action(player, Action.BABY);
            case "random" -> action(player, Action.RANDOM);
            case "disguise" -> action(player, Action.DISGUISE);
            case "scale" -> {
                if (args.length != 2) throw new CommandException(getUsage(sender));
                float scale = (float) parseDouble(args[1], MorphData.MIN_SCALE, MorphData.MAX_SCALE);
                MorphManager.handleAction(player, Action.SCALE, null, scale, false, false);
            }
            case "morph" -> {
                if (args.length < 2 || args.length > 4) throw new CommandException(getUsage(sender));
                var kind = args.length > 2 ? MorphTarget.Kind.fromToken(args[1]) : MorphTarget.Kind.LIVING;
                var id = MorphData.parseKey(args[args.length > 2 ? 2 : 1].toLowerCase(Locale.ROOT));
                if (kind == null || id == null) throw new CommandException(getUsage(sender));
                int variant = args.length == 4 ? parseInt(args[3], 0, MorphTarget.MAX_VARIANT) : 0;
                MorphManager.handleAction(player, Action.MORPH, new MorphTarget(kind, id, variant), 0.0F, false, false);
            }
            default -> player.sendMessage(new TextComponentString(getUsage(sender)));
        }
    }

    private static void action(EntityPlayerMP player, Action action) {
        MorphManager.handleAction(player, action, null, 0.0F, false, false);
    }
}
