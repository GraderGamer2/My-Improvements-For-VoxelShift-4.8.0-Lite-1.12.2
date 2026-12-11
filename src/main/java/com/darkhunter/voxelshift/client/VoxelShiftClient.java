package com.darkhunter.voxelshift.client;

import com.darkhunter.voxelshift.VoxelShiftMod;
import com.darkhunter.voxelshift.morph.MorphConfig;
import com.darkhunter.voxelshift.morph.MorphData;
import com.darkhunter.voxelshift.morph.MorphManager;
import com.darkhunter.voxelshift.morph.MorphTarget;
import com.darkhunter.voxelshift.morph.MorphTargets;
import com.darkhunter.voxelshift.morph.MorphTraits;
import com.darkhunter.voxelshift.morph.PlayerMorph;
import com.darkhunter.voxelshift.network.VoxelShiftNetwork;
import com.darkhunter.voxelshift.network.VoxelShiftNetwork.Action;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.IReloadableResourceManager;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.INetHandler;
import net.minecraft.util.math.RayTraceResult;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.config.Config;
import net.minecraftforge.common.config.ConfigManager;
import net.minecraftforge.fml.client.event.ConfigChangedEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.input.Keyboard;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Objects;
import java.util.UUID;

public final class VoxelShiftClient {
    private static final String CATEGORY = "key.categories.voxelshift";
    private static final int MAX_PENDING = 128;
    private static final LinkedHashMap<UUID, Pending> PENDING = new LinkedHashMap<>();
    private static long clientTicks;
    private static boolean showHud = true;
    private static MorphData hudForm = MorphData.HUMAN;
    private static int hudSeconds = -1;
    private static int hudKey = -1;
    private static String hudName = "";
    private static String hudSkill = "";
    private static int hudWidth;

    private static KeyBinding menu;
    private static KeyBinding skill;
    private static KeyBinding quickMorph;
    private static KeyBinding scaleDown;
    private static KeyBinding scaleUp;
    private static KeyBinding baby;
    private static KeyBinding ride;
    private static KeyBinding toggleHud;
    private static KeyBinding heldItem;
    private static KeyBinding disguise;

    private record Pending(MorphData form, int cooldown, boolean transition, long tick) {}

    public static void init() {
        menu = register("open_menu", Keyboard.KEY_M);
        skill = register("primary_skill", Keyboard.KEY_Z);
        quickMorph = register("quick_morph", Keyboard.KEY_B);
        scaleDown = register("scale_down", Keyboard.KEY_LBRACKET);
        scaleUp = register("scale_up", Keyboard.KEY_RBRACKET);
        baby = register("toggle_baby", Keyboard.KEY_V);
        ride = register("ride_target", Keyboard.KEY_K);
        toggleHud = register("toggle_hud", Keyboard.KEY_RMENU);
        heldItem = register("held_item", Keyboard.KEY_NONE);
        disguise = register("disguise", Keyboard.KEY_NONE);
        MinecraftForge.EVENT_BUS.register(new VoxelShiftClient());
        var resources = Minecraft.getMinecraft().getResourceManager();
        if (resources instanceof IReloadableResourceManager reloadable) {
            reloadable.registerReloadListener(ignored -> {
                MorphRenderer.clear();
                MorphCatalogIndex.invalidate();
                hudForm = MorphData.HUMAN;
            });
        }
    }

    private static KeyBinding register(String name, int key) {
        var binding = new KeyBinding("key.voxelshift." + name, key, CATEGORY);
        ClientRegistry.registerKeyBinding(binding);
        return binding;
    }

    public static void onSync(INetHandler handler, UUID id, MorphData form, int cooldown, boolean transition) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.getConnection() != handler) return;
        EntityPlayer player = mc.world == null ? null : mc.world.getPlayerEntityByUUID(id);
        if (player != null) {
            accept(player, form, cooldown, transition);
        } else {
            PENDING.put(id, new Pending(form, cooldown, transition, clientTicks));
            if (PENDING.size() > MAX_PENDING) PENDING.pollFirstEntry();
        }
    }

    private static void accept(EntityPlayer player, MorphData form, int cooldown, boolean transition) {
        var state = PlayerMorph.of(player);
        if (state == null) return;
        MorphData before = state.form();
        float width = player.width;
        float height = player.height;
        boolean changed = !Objects.equals(before.target(), form.target());
        if (changed) MorphRenderer.invalidate(player.getUniqueID());
        MorphManager.updateClient(player, form, cooldown);
        if (transition && changed) {
            MorphPixels.begin(player, before, form, width, height);
        }
    }

    @SubscribeEvent
    public void onConfigChanged(ConfigChangedEvent.OnConfigChangedEvent event) {
        if (!VoxelShiftMod.MOD_ID.equals(event.getModID())) return;
        ConfigManager.sync(VoxelShiftMod.MOD_ID, Config.Type.INSTANCE);
        MorphCatalogIndex.invalidate();
    }

    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        if (event.getWorld().isRemote) {
            PENDING.clear();
            MorphRenderer.clear();
            ElytraParticles.clear();
            MorphPixels.clear();
            hudForm = MorphData.HUMAN;
        }
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        clientTicks++;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) return;
        var pending = PENDING.entrySet().iterator();
        while (pending.hasNext()) {
            var entry = pending.next();
            var player = mc.world.getPlayerEntityByUUID(entry.getKey());
            if (player != null) {
                Pending value = entry.getValue();
                accept(player, value.form, value.cooldown, value.transition && clientTicks - value.tick < 10);
                pending.remove();
            } else if (clientTicks - entry.getValue().tick > 100) {
                pending.remove();
            }
        }
        if (clientTicks % 40 == 0) {
            var loaded = new HashSet<UUID>();
            for (EntityPlayer player : mc.world.playerEntities) loaded.add(player.getUniqueID());
            MorphRenderer.retain(loaded);
            ElytraParticles.retain(loaded);
        }
        ElytraParticles.tick(mc);
        MorphManager.tickClientCooldown(mc.player);
        var state = PlayerMorph.of(mc.player);
        if (state == null) return;
        MorphData form = state.form();

        if (menu.isPressed()) mc.displayGuiScreen(new MorphCatalogScreen());
        if (skill.isPressed() && form.entityKey() != null) VoxelShiftNetwork.sendAction(Action.SKILL);
        if (quickMorph.isPressed()) {
            if (net.minecraft.client.gui.GuiScreen.isShiftKeyDown()) morphHeld(mc, form);
            else morphTarget(mc, form);
        }
        if (heldItem.isPressed()) morphHeld(mc, form);
        if (scaleDown.isPressed()) VoxelShiftNetwork.sendScale(form.scale() * 0.75F);
        if (scaleUp.isPressed()) VoxelShiftNetwork.sendScale(form.scale() * 1.333F);
        if (baby.isPressed() && form.entityKey() != null) VoxelShiftNetwork.sendAction(Action.BABY);
        if (ride.isPressed()) VoxelShiftNetwork.sendAction(Action.RIDE);
        if (disguise.isPressed() && form.isProp()) VoxelShiftNetwork.sendAction(Action.DISGUISE);
        if (toggleHud.isPressed()) showHud = !showHud;
    }

    private static void morphTarget(Minecraft mc, MorphData form) {
        RayTraceResult hit = mc.objectMouseOver;
        if (hit == null || hit.typeOfHit == RayTraceResult.Type.MISS) {
            VoxelShiftNetwork.sendAction(Action.UNMORPH);
        } else if (hit.typeOfHit == RayTraceResult.Type.ENTITY) {
            var entity = hit.entityHit;
            var id = EntityList.getKey(entity);
            if (id == null) return;
            var living = MorphTraits.isSupported(id);
            int variant = entity instanceof net.minecraft.entity.item.EntityBoat boat ? boat.getBoatType().ordinal() : 0;
            sendTarget(new MorphTarget(living ? MorphTarget.Kind.LIVING : MorphTarget.Kind.OBJECT, id, variant),
                    form.scale(), living && entity instanceof EntityLivingBase mob && mob.isChild());
        } else if (hit.typeOfHit == RayTraceResult.Type.BLOCK) {
            var state = mc.world.getBlockState(hit.getBlockPos());
            var id = state.getBlock().getRegistryName();
            if (id != null) {
                int meta = state.getBlock().getMetaFromState(state);
                if (meta >= 0 && meta <= 15) {
                    sendTarget(new MorphTarget(MorphTarget.Kind.BLOCK, id, meta), form.scale(), false);
                }
            }
        }
    }

    private static void morphHeld(Minecraft mc, MorphData form) {
        var stack = mc.player.getHeldItemMainhand();
        if (stack.isEmpty() || stack.getItem().getRegistryName() == null) return;
        int variant = stack.getHasSubtypes() ? stack.getMetadata() : 0;
        if (variant >= 0 && variant <= MorphTarget.MAX_VARIANT) {
            sendTarget(new MorphTarget(MorphTarget.Kind.ITEM, stack.getItem().getRegistryName(), variant), form.scale(), false);
        }
    }

    private static void sendTarget(MorphTarget target, float scale, boolean baby) {
        if (MorphTargets.support(target) != MorphTargets.Support.UNSUPPORTED) {
            VoxelShiftNetwork.sendMorph(new MorphData(target, scale, baby, false));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onRenderPlayer(RenderPlayerEvent.Pre event) {
        var player = event.getEntityPlayer();
        Minecraft mc = Minecraft.getMinecraft();
        if (player == mc.player && mc.currentScreen instanceof MorphCatalogScreen) return;
        if (MorphPixels.hidesModel(player)) {
            event.setCanceled(true);
            return;
        }
        if (ElytraParticles.render(player, event.getX(), event.getY(), event.getZ())) {
            event.setCanceled(true);
            return;
        }

        var state = PlayerMorph.of(player);
        if (state == null || state.form().isHuman()) return;
        var form = state.form();
        if (MorphRenderer.drawPlayer(player, form, event.getX(), event.getY(), event.getZ(), event.getPartialRenderTick())) {
            event.setCanceled(true);
            if (form.isProp() && (!form.disguise() || !MorphConfig.hideDisguiseNameplate)) {
                try (var ignored = new RenderScope()) {
                    event.getRenderer().renderName((AbstractClientPlayer) player, event.getX(), event.getY(), event.getZ());
                }
            }
        }
    }

    public static void renderScaledHuman(AbstractClientPlayer player, double x, double y, double z, float yaw,
                                         float partialTicks, Operation<Void> original) {
        var state = PlayerMorph.of(player);
        if (state == null || !state.form().isHuman() || !state.form().hasCustomScale()) {
            original.call(player, x, y, z, yaw, partialTicks);
            return;
        }
        try (var ignored = new RenderScope()) {
            float scale = state.form().scale();
            GlStateManager.translate(x, y, z);
            GlStateManager.scale(scale, scale, scale);
            GlStateManager.translate(-x, -y, -z);
            original.call(player, x, y, z, yaw, partialTicks);
        }
    }

    @SubscribeEvent
    public void onRenderPixels(RenderWorldLastEvent event) {
        MorphPixels.renderWorld(event.getPartialTicks());
    }

    @SubscribeEvent
    public void onRenderHud(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL) return;
        MorphPixels.renderFirstPerson(event.getResolution().getScaledWidth(), event.getResolution().getScaledHeight());
        if (!showHud) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.gameSettings.hideGUI) return;
        var state = PlayerMorph.of(mc.player);
        if (state == null || state.form().isDefaultHuman()) return;

        MorphData form = state.form();
        int seconds = (state.cooldown() + 19) / 20;
        int key = skill.getKeyCode();
        if (!form.equals(hudForm) || seconds != hudSeconds || key != hudKey) {
            hudForm = form;
            hudSeconds = seconds;
            hudKey = key;
            String name = form.isHuman() ? "Human" : MorphCatalogIndex.name(form.target());
            hudName = (form.baby() ? "Baby " : "") + name
                    + (form.hasCustomScale() ? " " + MorphData.formatScale(form.scale()) + "x" : "");
            var profile = MorphManager.profile(mc.player);
            hudSkill = profile == null ? (form.disguise() ? "Disguise" : "")
                    : "[" + GameSettings.getKeyDisplayString(key) + "] " + profile.skill().label()
                      + (seconds == 0 ? " Ready" : " " + seconds + "s");
            hudWidth = Math.max(mc.fontRenderer.getStringWidth(hudName), mc.fontRenderer.getStringWidth(hudSkill)) + 14;
        }
        int bottom = hudSkill.isEmpty() ? 22 : 32;
        Gui.drawRect(6, 6, 6 + hudWidth, bottom, 0xB8111827);
        Gui.drawRect(6, 6, 8, bottom, 0xFF38BDF8);
        mc.fontRenderer.drawStringWithShadow(hudName, 12, 10, 0xFFF8FAFC);
        if (!hudSkill.isEmpty()) mc.fontRenderer.drawStringWithShadow(hudSkill, 12, 20, hudSeconds > 0 ? 0xFFFBBF24 : 0xFF38BDF8);
    }
}
