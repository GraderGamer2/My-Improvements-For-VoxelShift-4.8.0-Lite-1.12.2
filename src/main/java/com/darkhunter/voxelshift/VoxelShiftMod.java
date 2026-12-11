package com.darkhunter.voxelshift;

import com.darkhunter.voxelshift.client.VoxelShiftClient;
import com.darkhunter.voxelshift.command.VoxelShiftCommand;
import com.darkhunter.voxelshift.morph.MorphManager;
import com.darkhunter.voxelshift.morph.MorphTraits;
import com.darkhunter.voxelshift.morph.PlayerMorph;
import com.darkhunter.voxelshift.network.VoxelShiftNetwork;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

@Mod(modid = VoxelShiftMod.MOD_ID, name = "VoxelShift Lite", useMetadata = true, acceptedMinecraftVersions = "[1.12.2]",
        guiFactory = "com.darkhunter.voxelshift.client.VoxelShiftGuiFactory")
public final class VoxelShiftMod {
    public static final String MOD_ID = "voxelshift";
    public static final Logger LOG = LogManager.getLogger(MOD_ID);

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        PlayerMorph.register();
        VoxelShiftNetwork.init();
        MinecraftForge.EVENT_BUS.register(this);
        if (event.getSide().isClient()) {
            VoxelShiftClient.init();
        }
    }

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        MorphTraits.initializeCatalog();
    }

    @Mod.EventHandler
    public void serverStarting(FMLServerStartingEvent event) {
        event.registerServerCommand(new VoxelShiftCommand());
    }

    @SubscribeEvent
    public void onAttach(AttachCapabilitiesEvent<Entity> event) {
        PlayerMorph.attach(event);
    }

    @SubscribeEvent
    public void onClone(net.minecraftforge.event.entity.player.PlayerEvent.Clone event) {
        MorphManager.clonePlayer(event.getOriginal(), event.getEntityPlayer());
    }

    @SubscribeEvent
    public void onTracking(net.minecraftforge.event.entity.player.PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof EntityPlayerMP subject && event.getEntityPlayer() instanceof EntityPlayerMP receiver) {
            var state = PlayerMorph.of(subject);
            if (state != null && !state.form().isDefaultHuman()) {
                VoxelShiftNetwork.sendSync(receiver, subject, state.form(), 0);
            }
        }
    }

    @SubscribeEvent
    public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.player instanceof EntityPlayerMP player) MorphManager.playerJoined(player);
    }

    @SubscribeEvent
    public void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.player instanceof EntityPlayerMP player) MorphManager.playerJoined(player);
    }

    @SubscribeEvent
    public void onDimensionChanged(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.player instanceof EntityPlayerMP player) MorphManager.playerJoined(player);
    }

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof EntityPlayerMP player) {
            MorphManager.tickServerPlayer(player);
        }
    }

    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        MorphTraits.unload(event.getWorld());
    }

    @SubscribeEvent
    public void onLivingFall(LivingFallEvent event) {
        if (event.getEntityLiving() instanceof EntityPlayer player) {
            var profile = MorphManager.profile(player);
            if (profile != null && profile.noFallDamage()) event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onLivingAttack(LivingAttackEvent event) {
        if (event.getEntityLiving() instanceof EntityPlayer player && event.getSource().isFireDamage()) {
            var profile = MorphManager.profile(player);
            if (profile != null && profile.fireImmune()) event.setCanceled(true);
        }
    }
}
