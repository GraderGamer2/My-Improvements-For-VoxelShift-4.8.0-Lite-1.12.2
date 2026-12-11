package com.darkhunter.voxelshift.network;

import com.darkhunter.voxelshift.client.VoxelShiftClient;
import com.darkhunter.voxelshift.morph.MorphData;
import com.darkhunter.voxelshift.morph.MorphManager;
import com.darkhunter.voxelshift.morph.MorphTarget;
import com.darkhunter.voxelshift.morph.MorphTraits;
import com.darkhunter.voxelshift.morph.PlayerMorph;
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

import java.nio.charset.StandardCharsets;
import java.util.UUID;

public final class VoxelShiftNetwork {
    private static final int PROTOCOL = 2;
    private static final int TRANSITION = 0x80;
    private static final int FORM_BYTES = Float.BYTES + 1;
    private static final int MAX_TARGET_BYTES = MorphData.MAX_ID_LENGTH + 5;
    private static final SimpleNetworkWrapper CHANNEL = NetworkRegistry.INSTANCE.newSimpleChannel("voxelshift2");

    public enum Action {
        UNMORPH, MORPH, SCALE, BABY, SKILL, RIDE, RANDOM, DISGUISE;

        private static final Action[] WIRE = values();

        static Action fromWire(int id) {
            return id < WIRE.length ? WIRE[id] : null;
        }
    }

    public static void init() {
        CHANNEL.registerMessage(ActionHandler.class, ActionMessage.class, 0, Side.SERVER);
        CHANNEL.registerMessage(SyncHandler.class, SyncMessage.class, 1, Side.CLIENT);
    }

    public static void sendSync(EntityPlayerMP receiver, EntityPlayerMP subject, MorphData form, int cooldown) {
        CHANNEL.sendTo(new SyncMessage(subject.getUniqueID(), form, cooldown, false), receiver);
    }

    public static void broadcastSync(EntityPlayerMP subject, MorphData form, int cooldown, boolean transition) {
        UUID id = subject.getUniqueID();
        CHANNEL.sendToAllTracking(new SyncMessage(id, form, 0, transition), subject);
        CHANNEL.sendTo(new SyncMessage(id, form, cooldown, transition), subject);
    }

    public static void sendAction(Action action) {
        CHANNEL.sendToServer(new ActionMessage(action, MorphData.HUMAN));
    }

    public static void sendScale(float scale) {
        CHANNEL.sendToServer(new ActionMessage(Action.SCALE, MorphData.HUMAN.withScale(scale)));
    }

    public static void sendMorph(MorphData form) {
        CHANNEL.sendToServer(new ActionMessage(Action.MORPH, form));
    }

    static void writeForm(ByteBuf buf, MorphData form) {
        MorphTarget target = form.target();
        buf.writeByte(target == null ? 0 : target.kind().wireId());
        if (target != null) {
            ByteBufUtils.writeUTF8String(buf, target.id().toString());
            buf.writeShort(target.variant());
        }
        buf.writeFloat(form.scale());
        buf.writeByte((form.baby() ? 1 : 0) | (form.disguise() ? 2 : 0));
    }

    static MorphData readForm(ByteBuf buf) {
        if (buf.readableBytes() < 1 + FORM_BYTES || buf.readableBytes() > MAX_TARGET_BYTES + FORM_BYTES) {
            return null;
        }
        MorphTarget target = null;
        int kind = buf.readUnsignedByte();
        if (kind != 0) {
            var type = MorphTarget.Kind.fromWire(kind);
            int length = buf.readUnsignedByte();
            if ((length & 0x80) != 0 && buf.isReadable()) {
                length = (length & 0x7F) | (buf.readUnsignedByte() << 7);
            }
            if (type == null || length < 1 || length > MorphData.MAX_ID_LENGTH
                    || buf.readableBytes() != length + Short.BYTES + FORM_BYTES) {
                return null;
            }
            var id = MorphData.parseKey(buf.readCharSequence(length, StandardCharsets.US_ASCII).toString());
            int variant = buf.readUnsignedShort();
            if (id == null || variant > MorphTarget.MAX_VARIANT) {
                return null;
            }
            target = new MorphTarget(type, id, variant);
        }
        if (buf.readableBytes() != FORM_BYTES) {
            return null;
        }
        float scale = buf.readFloat();
        int flags = buf.readUnsignedByte();
        if (!Float.isFinite(scale) || scale < MorphData.MIN_SCALE || scale > MorphData.MAX_SCALE
                || (flags & ~3) != 0 || target == null && flags != 0
                || target != null && (target.kind() == MorphTarget.Kind.LIVING ? (flags & 2) != 0 : (flags & 1) != 0)) {
            return null;
        }
        return new MorphData(target, scale, (flags & 1) != 0, (flags & 2) != 0);
    }

    public static final class ActionMessage implements IMessage {
        private Action action;
        private MorphData form;

        public ActionMessage() {}

        ActionMessage(Action action, MorphData form) {
            this.action = action;
            this.form = form;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            if (buf.readableBytes() < 2 || buf.readUnsignedByte() != PROTOCOL) return;
            action = Action.fromWire(buf.readUnsignedByte());
            form = readForm(buf);
            if (form != null && (action == Action.MORPH) != (form.target() != null)) {
                form = null;
            }
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeByte(PROTOCOL);
            buf.writeByte(action.ordinal());
            writeForm(buf, form);
        }
    }

    public static final class ActionHandler implements IMessageHandler<ActionMessage, IMessage> {
        @Override
        public IMessage onMessage(ActionMessage message, MessageContext context) {
            if (message.action == null || message.form == null) return null;
            var connection = context.getServerHandler();
            EntityPlayerMP player = connection.player;
            PlayerMorph state = PlayerMorph.of(player);
            if (state == null || !state.queueAction()) return null;
            player.getServerWorld().addScheduledTask(() -> {
                try {
                    if (connection.player == player && player.getServer() != null
                            && player.getServer().getPlayerList().getPlayerByUUID(player.getUniqueID()) == player
                            && state.allowAction(player.getServer().getTickCounter())) {
                        var form = message.form;
                        MorphManager.handleAction(player, message.action, form.target(), form.scale(), form.baby(), form.disguise());
                    }
                } finally {
                    state.finishAction();
                }
            });
            return null;
        }
    }

    public static final class SyncMessage implements IMessage {
        private UUID player;
        private MorphData form;
        private int cooldown;
        private boolean transition;

        public SyncMessage() {}

        SyncMessage(UUID player, MorphData form, int cooldown, boolean transition) {
            this.player = player;
            this.form = form;
            this.cooldown = cooldown;
            this.transition = transition;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            if (buf.readableBytes() < 18 || buf.readUnsignedByte() != PROTOCOL) return;
            player = new UUID(buf.readLong(), buf.readLong());
            int status = buf.readUnsignedByte();
            transition = (status & TRANSITION) != 0;
            cooldown = status & ~TRANSITION;
            if (cooldown <= MorphTraits.MAX_SKILL_COOLDOWN) {
                form = readForm(buf);
            }
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeByte(PROTOCOL);
            buf.writeLong(player.getMostSignificantBits());
            buf.writeLong(player.getLeastSignificantBits());
            buf.writeByte(cooldown | (transition ? TRANSITION : 0));
            writeForm(buf, form);
        }
    }

    public static final class SyncHandler implements IMessageHandler<SyncMessage, IMessage> {
        @Override
        public IMessage onMessage(SyncMessage message, MessageContext context) {
            if (message.form != null) {
                var handler = context.netHandler;
                FMLCommonHandler.instance().getWorldThread(handler).addScheduledTask(() ->
                        VoxelShiftClient.onSync(handler, message.player, message.form, message.cooldown, message.transition));
            }
            return null;
        }
    }
}
