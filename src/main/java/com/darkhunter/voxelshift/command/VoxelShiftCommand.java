package com.darkhunter.voxelshift.command;

import com.darkhunter.voxelshift.morph.MorphData;
import com.darkhunter.voxelshift.morph.MorphManager;
import com.darkhunter.voxelshift.network.VoxelShiftNetwork;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextComponentString;

public class VoxelShiftCommand extends CommandBase {
    @Override
    public String getName() {
        return "vs";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/vs <morph <id> | unmorph | scale <val> | baby | random>";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 0;
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        EntityPlayerMP sp = getCommandSenderAsPlayer(sender);
        if (args.length == 0) {
            sp.sendMessage(new TextComponentString(getUsage(sender)));
            return;
        }
        String sub = args[0].toLowerCase();
        if ("unmorph".equals(sub)) {
            MorphManager.applyMorph(sp, MorphData.HUMAN, true);
        } else if ("random".equals(sub)) {
            MorphManager.handleAction(sp, VoxelShiftNetwork.ACTION_RANDOM, "", 0.0F, false);
        } else if ("baby".equals(sub)) {
            MorphManager.handleAction(sp, VoxelShiftNetwork.ACTION_BABY, "", 0.0F, false);
        } else if ("scale".equals(sub) && args.length >= 2) {
            float v = (float) parseDouble(args[1], MorphData.MIN_SCALE, MorphData.MAX_SCALE);
            MorphManager.handleAction(sp, VoxelShiftNetwork.ACTION_SCALE, "", v, false);
        } else if ("morph".equals(sub) && args.length >= 2) {
            String raw = args[1].contains(":") ? args[1] : ("minecraft:" + args[1]);
            ResourceLocation id = new ResourceLocation(raw);
            if (!EntityList.isRegistered(id)) {
                throw new CommandException("Unknown entity: " + raw);
            }
            MorphData cur = MorphManager.getServer(sp.getUniqueID());
            MorphManager.applyMorph(sp, new MorphData(id.toString(), cur.scale(), cur.baby(), 0), true);
        } else {
            sp.sendMessage(new TextComponentString(getUsage(sender)));
        }
    }
}
