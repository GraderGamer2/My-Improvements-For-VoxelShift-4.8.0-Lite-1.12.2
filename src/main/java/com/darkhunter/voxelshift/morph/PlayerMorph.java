package com.darkhunter.voxelshift.morph;

import com.darkhunter.voxelshift.VoxelShiftMod;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.PlayerCapabilities;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityInject;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.event.AttachCapabilitiesEvent;

import java.util.concurrent.atomic.AtomicInteger;

public final class PlayerMorph implements ICapabilitySerializable<NBTTagCompound> {
    private static final ResourceLocation KEY = new ResourceLocation(VoxelShiftMod.MOD_ID, "morph");
    private static final int ACTIONS_PER_SECOND = 8;

    @CapabilityInject(PlayerMorph.class)
    private static Capability<PlayerMorph> capability;

    // The connection thread only holds queue slots. Minecraft's thread owns the morph and rate window.
    private final AtomicInteger queuedActions = new AtomicInteger();

    private EntityPlayer player;
    MorphData form = MorphData.HUMAN;
    int cooldown;
    boolean grantedFlight;
    float savedHealth = Float.NaN;
    float previousStep = Float.NaN;
    float appliedStep = Float.NaN;
    boolean ownsSize;
    boolean initialized;
    MorphTraits.Profile profile;
    MorphTargets.Dimensions propSize;

    private int rateWindowStart;
    private int rateWindowCount;

    public static void register() {
        CapabilityManager.INSTANCE.register(PlayerMorph.class, new Capability.IStorage<PlayerMorph>() {
            @Override
            public NBTTagCompound writeNBT(Capability<PlayerMorph> type, PlayerMorph value, EnumFacing side) {
                return value.serializeNBT();
            }

            @Override
            public void readNBT(Capability<PlayerMorph> type, PlayerMorph value, EnumFacing side,
                                net.minecraft.nbt.NBTBase tag) {
                if (tag instanceof NBTTagCompound data) {
                    value.deserializeNBT(data);
                }
            }
        }, PlayerMorph::new);
    }

    public static void attach(AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof EntityPlayer player) {
            var state = new PlayerMorph();
            state.player = player;
            event.addCapability(KEY, state);
        }
    }

    public static PlayerMorph of(EntityPlayer player) {
        return capability == null ? null : player.getCapability(capability, null);
    }

    public MorphData form() {
        return form;
    }

    public int cooldown() {
        return cooldown;
    }

    boolean tickCooldown() {
        return cooldown > 0 && --cooldown == 0;
    }

    public boolean queueAction() {
        if (queuedActions.getAndIncrement() < ACTIONS_PER_SECOND) {
            return true;
        }
        queuedActions.decrementAndGet();
        return false;
    }

    public void finishAction() {
        queuedActions.decrementAndGet();
    }

    public boolean allowAction(int tick) {
        if (tick < rateWindowStart || tick - rateWindowStart >= 20) {
            rateWindowStart = tick;
            rateWindowCount = 0;
        }
        if (rateWindowCount >= ACTIONS_PER_SECOND) {
            return false;
        }
        rateWindowCount++;
        return true;
    }

    boolean updateFlight(PlayerCapabilities abilities, boolean spectator, boolean morphFlight, boolean externalFlight) {
        if (abilities.isCreativeMode || spectator) {
            grantedFlight = false;
        } else if (morphFlight && !abilities.allowFlying) {
            abilities.allowFlying = true;
            grantedFlight = true;
            return true;
        } else if (!morphFlight && grantedFlight && !externalFlight) {
            grantedFlight = false;
            if (abilities.allowFlying) {
                abilities.allowFlying = false;
                abilities.isFlying = false;
                return true;
            }
        }
        return false;
    }

    void copyFrom(PlayerMorph original) {
        form = original.form;
        cooldown = original.cooldown;
        grantedFlight = original.grantedFlight;
    }

    @Override
    public boolean hasCapability(Capability<?> type, EnumFacing facing) {
        return type == capability;
    }

    @Override
    public <T> T getCapability(Capability<T> type, EnumFacing facing) {
        return hasCapability(type, facing) ? capability.cast(this) : null;
    }

    @Override
    public NBTTagCompound serializeNBT() {
        var tag = new NBTTagCompound();
        if (!form.isHuman()) {
            tag.setInteger("Version", 1);
            tag.setString("Kind", form.target().kind().token());
            tag.setString("Entity", form.entityId());
            tag.setInteger("Variant", form.target().variant());
            tag.setBoolean("Baby", form.baby());
            tag.setBoolean("Disguise", form.disguise());
        }
        if (form.hasCustomScale()) {
            tag.setFloat("Scale", form.scale());
        }
        if (player != null && !form.isDefaultHuman()) {
            tag.setFloat("MorphHealth", player.getHealth());
        }
        if (cooldown > 0) {
            tag.setInteger("Cooldown", cooldown);
        }
        if (grantedFlight) {
            tag.setBoolean("GrantedFlight", true);
        }
        return tag;
    }

    @Override
    public void deserializeNBT(NBTTagCompound tag) {
        int version = tag.getInteger("Version");
        var kind = version == 0 ? MorphTarget.Kind.LIVING : version == 1
                ? MorphTarget.Kind.fromToken(tag.getString("Kind")) : null;
        var id = MorphData.parseKey(tag.getString("Entity"));
        int variant = tag.getInteger("Variant");
        var target = kind == null || id == null || variant < 0 || variant > MorphTarget.MAX_VARIANT
                ? null : new MorphTarget(kind, id, variant);
        form = new MorphData(target, tag.getFloat("Scale"), tag.getBoolean("Baby"), tag.getBoolean("Disguise"));
        cooldown = Math.clamp(tag.getInteger("Cooldown"), 0, MorphTraits.MAX_SKILL_COOLDOWN);
        grantedFlight = tag.getBoolean("GrantedFlight");
        savedHealth = tag.hasKey("MorphHealth", 5) ? tag.getFloat("MorphHealth") : Float.NaN;
        initialized = false;
        profile = null;
        propSize = null;
    }
}
