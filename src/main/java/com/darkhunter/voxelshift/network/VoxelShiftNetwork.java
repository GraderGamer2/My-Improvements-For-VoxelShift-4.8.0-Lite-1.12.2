package com.darkhunter.voxelshift.network;

import com.darkhunter.voxelshift.VoxelShiftMod;
import com.darkhunter.voxelshift.client.VoxelShiftClient;
import com.darkhunter.voxelshift.morph.MorphData;
import com.darkhunter.voxelshift.morph.MorphManager;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

import java.util.UUID;

public final class VoxelShiftNetwork {
    public static final int ACTION_UNMORPH = 0;
    public static final int ACTION_MORPH = 1;
    public static final int ACTION_SCALE = 2;
    public static final int ACTION_BABY = 3;
    public static final int ACTION_SKILL = 4;
    public static final int ACTION_RIDE = 5;
    public static final int ACTION_RANDOM = 6;

    public static final SimpleNetworkWrapper CHANNEL = NetworkRegistry.INSTANCE.newSimpleChannel(VoxelShiftMod.MOD_ID);

    public static void init() {
        CHANNEL.registerMessage(ActionHandler.class, ActionMessage.class, 0, Side.SERVER);
        CHANNEL.registerMessage(SyncHandler.class, SyncMessage.class, 1, Side.CLIENT);
    }

    public static void sendSync(EntityPlayerMP target, UUID morphedUuid, MorphData data) {
        if (target != null && morphedUuid != null && data != null) {
            CHANNEL.sendTo(new SyncMessage(morphedUuid, data), target);
        }
    }

    public static void broadcastSync(EntityPlayerMP subject, MorphData data) {
        if (subject != null && data != null) {
            CHANNEL.sendToAll(new SyncMessage(subject.getUniqueID(), data));
        }
    }

    public static void sendAction(int actionId, String str, float fl, boolean bl) {
        CHANNEL.sendToServer(new ActionMessage(actionId, str == null ? "" : str, fl, bl));
    }

    public static class ActionMessage implements IMessage {
        public int actionId;
        public String str = "";
        public float fl;
        public boolean bl;

        public ActionMessage() {}

        public ActionMessage(int actionId, String str, float fl, boolean bl) {
            this.actionId = actionId;
            this.str = str;
            this.fl = fl;
            this.bl = bl;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            actionId = buf.readInt();
            str = ByteBufUtils.readUTF8String(buf);
            fl = buf.readFloat();
            bl = buf.readBoolean();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(actionId);
            ByteBufUtils.writeUTF8String(buf, str);
            buf.writeFloat(fl);
            buf.writeBoolean(bl);
        }
    }

    public static class ActionHandler implements IMessageHandler<ActionMessage, IMessage> {
        @Override
        public IMessage onMessage(final ActionMessage msg, final MessageContext ctx) {
            final EntityPlayerMP player = ctx.getServerHandler().player;
            player.getServerWorld().addScheduledTask(new Runnable() {
                @Override
                public void run() {
                    MorphManager.handleAction(player, msg.actionId, msg.str, msg.fl, msg.bl);
                }
            });
            return null;
        }
    }

    public static class SyncMessage implements IMessage {
        public UUID uuid;
        public MorphData data;

        public SyncMessage() {}

        public SyncMessage(UUID uuid, MorphData data) {
            this.uuid = uuid;
            this.data = data;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            uuid = new UUID(buf.readLong(), buf.readLong());
            data = MorphData.fromBytes(buf);
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeLong(uuid.getMostSignificantBits());
            buf.writeLong(uuid.getLeastSignificantBits());
            data.toBytes(buf);
        }
    }

    public static class SyncHandler implements IMessageHandler<SyncMessage, IMessage> {
        @Override
        public IMessage onMessage(final SyncMessage msg, MessageContext ctx) {
            FMLCommonHandler.instance().getWorldThread(ctx.netHandler).addScheduledTask(new Runnable() {
                @Override
                public void run() {
                    VoxelShiftClient.onSync(msg.uuid, msg.data);
                }
            });
            return null;
        }
    }
}
