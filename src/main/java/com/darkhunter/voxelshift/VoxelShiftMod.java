package com.darkhunter.voxelshift;

import com.darkhunter.voxelshift.client.VoxelShiftClient;
import com.darkhunter.voxelshift.command.VoxelShiftCommand;
import com.darkhunter.voxelshift.morph.MorphData;
import com.darkhunter.voxelshift.morph.MorphManager;
import com.darkhunter.voxelshift.morph.MorphTraits;
import com.darkhunter.voxelshift.network.VoxelShiftNetwork;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;

@Mod(modid = VoxelShiftMod.MOD_ID, name = "VoxelShift Lite", version = "4.8.0-lite", acceptedMinecraftVersions = "[1.12.2]")
public class VoxelShiftMod {
    public static final String MOD_ID = "voxelshift";

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        VoxelShiftNetwork.init();
        MinecraftForge.EVENT_BUS.register(this);
        if (FMLCommonHandler.instance().getSide() == Side.CLIENT) {
            VoxelShiftClient.init();
        }
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
    }

    @Mod.EventHandler
    public void serverStarting(FMLServerStartingEvent event) {
        event.registerServerCommand(new VoxelShiftCommand());
    }

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof EntityPlayerMP) {
            MorphManager.tickServerPlayer((EntityPlayerMP) event.player);
        }
    }

    @SubscribeEvent
    public void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            MorphManager.syncAllToJoining((EntityPlayerMP) event.player);
        }
    }

    @SubscribeEvent
    public void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.player != null) {
            MorphManager.clearServerPlayer(event.player.getUniqueID());
        }
    }

    @SubscribeEvent
    public void onLivingFall(LivingFallEvent event) {
        if (event.getEntityLiving() instanceof EntityPlayer) {
            EntityPlayer p = (EntityPlayer) event.getEntityLiving();
            MorphData d = MorphManager.get(p);
            if (!d.isHuman() && MorphTraits.of(d.entityKey(), p.world).noFallDamage) {
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public void onLivingAttack(LivingAttackEvent event) {
        if (event.getEntityLiving() instanceof EntityPlayer && event.getSource().isFireDamage()) {
            EntityPlayer p = (EntityPlayer) event.getEntityLiving();
            MorphData d = MorphManager.get(p);
            if (!d.isHuman() && MorphTraits.of(d.entityKey(), p.world).fireImmune) {
                event.setCanceled(true);
            }
        }
    }
}
