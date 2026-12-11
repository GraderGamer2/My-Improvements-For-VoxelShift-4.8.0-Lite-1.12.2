package com.darkhunter.voxelshift.client;

import com.darkhunter.voxelshift.morph.MorphData;
import com.darkhunter.voxelshift.morph.MorphManager;
import com.darkhunter.voxelshift.morph.MorphTraits;
import com.darkhunter.voxelshift.network.VoxelShiftNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Keyboard;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@SideOnly(Side.CLIENT)
public final class VoxelShiftClient {
    private static final String CAT = "key.categories.voxelshift";
    private static final Map<UUID, EntityLivingBase> DUMMY_CACHE = new ConcurrentHashMap<UUID, EntityLivingBase>();
    private static final Map<UUID, String> DUMMY_ID = new ConcurrentHashMap<UUID, String>();
    private static boolean rendering = false;
    private static boolean scaledHumanPush = false;
    private static boolean showHud = true;
    private static final Map<UUID, Boolean> ELYTRA_WORN = new ConcurrentHashMap<UUID, Boolean>();
    private static final Map<UUID, Long> ELYTRA_LAST_WORN_MS = new ConcurrentHashMap<UUID, Long>();
    private static final class ElytraLiteState {
        long lastFrameMs;
        long lastFlyMs;
        float blend;
        float stardustAge;
        float smoothSpd = 0.65F;
    }
    private static final Map<UUID, ElytraLiteState> ELYTRA_STATES = new ConcurrentHashMap<UUID, ElytraLiteState>();

    private static KeyBinding keyOpenMenu;
    private static KeyBinding keySkill;
    private static KeyBinding keyQuickMorph;
    private static KeyBinding keyScaleDown;
    private static KeyBinding keyScaleUp;
    private static KeyBinding keyToggleBaby;
    private static KeyBinding keyRide;
    private static KeyBinding keyToggleHud;

    public static void init() {
        keyOpenMenu = new KeyBinding("key.voxelshift.open_menu", Keyboard.KEY_M, CAT);
        keySkill = new KeyBinding("key.voxelshift.primary_skill", Keyboard.KEY_Z, CAT);
        keyQuickMorph = new KeyBinding("key.voxelshift.quick_morph", Keyboard.KEY_B, CAT);
        keyScaleDown = new KeyBinding("key.voxelshift.scale_down", Keyboard.KEY_LBRACKET, CAT);
        keyScaleUp = new KeyBinding("key.voxelshift.scale_up", Keyboard.KEY_RBRACKET, CAT);
        keyToggleBaby = new KeyBinding("key.voxelshift.toggle_baby", Keyboard.KEY_V, CAT);
        keyRide = new KeyBinding("key.voxelshift.ride_target", Keyboard.KEY_K, CAT);
        keyToggleHud = new KeyBinding("key.voxelshift.toggle_hud", Keyboard.KEY_RMENU, CAT);
        for (KeyBinding kb : new KeyBinding[]{keyOpenMenu, keySkill, keyQuickMorph, keyScaleDown, keyScaleUp, keyToggleBaby, keyRide, keyToggleHud}) {
            ClientRegistry.registerKeyBinding(kb);
        }
        MinecraftForge.EVENT_BUS.register(new VoxelShiftClient());
    }

    public static void onSync(UUID uuid, MorphData data) {
        Minecraft mc = Minecraft.getMinecraft();
        MorphManager.setClientState(uuid, data);
        if (mc.world != null) {
            EntityPlayer p = mc.world.getPlayerEntityByUUID(uuid);
            if (p != null) {
                MorphManager.applyDimensions(p, data);
                if (mc.player != null && uuid.equals(mc.player.getUniqueID()) && !p.capabilities.isCreativeMode && !p.isSpectator()) {
                    boolean fly = !data.isHuman() && MorphTraits.of(data.entityKey(), mc.world).canFly;
                    p.capabilities.allowFlying = fly;
                    if (!fly) p.capabilities.isFlying = false;
                }
            }
        }
    }

    public static EntityLivingBase getOrCreateDummy(UUID key, ResourceLocation id, World world) {
        if (key == null || id == null || world == null) return null;
        String want = id.toString();
        EntityLivingBase cur = DUMMY_CACHE.get(key);
        if (cur != null && cur.world == world && want.equals(DUMMY_ID.get(key))) return cur;
        try {
            Entity created = EntityList.createEntityByIDFromName(id, world);
            if (created instanceof EntityLivingBase) {
                EntityLivingBase lv = (EntityLivingBase) created;
                DUMMY_CACHE.put(key, lv);
                DUMMY_ID.put(key, want);
                return lv;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    @SubscribeEvent
    public void onDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        MorphManager.clearClientStates();
        DUMMY_CACHE.clear();
        DUMMY_ID.clear();
        ELYTRA_WORN.clear();
        ELYTRA_LAST_WORN_MS.clear();
            ELYTRA_STATES.clear();
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null) return;
        tickElytraParticles(mc);
        MorphData cur = MorphManager.getClient(mc.player.getUniqueID());
        if (!cur.isDefaultHuman()) {
            MorphManager.applyDimensions(mc.player, cur);
        }
        if (keyOpenMenu.isPressed()) mc.displayGuiScreen(new MorphCatalogScreen());
        if (keySkill.isPressed()) VoxelShiftNetwork.sendAction(VoxelShiftNetwork.ACTION_SKILL, "", 0.0F, false);
        if (keyQuickMorph.isPressed()) {
            EntityLivingBase target = findLookTarget(mc.player);
            if (target != null) {
                ResourceLocation id = EntityList.getKey(target);
                if (id != null) {
                    VoxelShiftNetwork.sendAction(VoxelShiftNetwork.ACTION_MORPH, id.toString(), cur.scale(), target.isChild());
                }
            } else {
                VoxelShiftNetwork.sendAction(VoxelShiftNetwork.ACTION_UNMORPH, "", 1.0F, false);
            }
        }
        if (keyScaleDown.isPressed()) {
            VoxelShiftNetwork.sendAction(VoxelShiftNetwork.ACTION_SCALE, "", Math.max(MorphData.MIN_SCALE, cur.scale() * 0.75F), false);
        }
        if (keyScaleUp.isPressed()) {
            VoxelShiftNetwork.sendAction(VoxelShiftNetwork.ACTION_SCALE, "", Math.min(MorphData.MAX_SCALE, cur.scale() * 1.333F), false);
        }
        if (keyToggleBaby.isPressed()) VoxelShiftNetwork.sendAction(VoxelShiftNetwork.ACTION_BABY, "", 0.0F, false);
        if (keyRide.isPressed()) VoxelShiftNetwork.sendAction(VoxelShiftNetwork.ACTION_RIDE, "", 0.0F, false);
        if (keyToggleHud.isPressed()) showHud = !showHud;
    }

    @SubscribeEvent
    public void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        scaledHumanPush = false;
        if (rendering) return;
        EntityPlayer player = event.getEntityPlayer();
        net.minecraft.item.ItemStack chest = player.getItemStackFromSlot(net.minecraft.inventory.EntityEquipmentSlot.CHEST);
        boolean wearingElytra = !chest.isEmpty() && chest.getItem() == net.minecraft.init.Items.ELYTRA;
        long nowE = System.currentTimeMillis();
        ElytraLiteState est = ELYTRA_STATES.get(player.getUniqueID());
        boolean flyingNow = wearingElytra && player.isElytraFlying();
        if (flyingNow || est != null) {
            if (est == null) {
                est = new ElytraLiteState();
                est.lastFrameMs = nowE;
                ELYTRA_STATES.put(player.getUniqueID(), est);
            }
            float dtE = est.lastFrameMs > 0L ? Math.min(0.05F, Math.max(0.0F, (nowE - est.lastFrameMs) * 0.001F)) : 0.016F;
            est.lastFrameMs = nowE;
            if (flyingNow) est.lastFlyMs = nowE;
            boolean effFly = flyingNow || (!player.onGround && est.lastFlyMs > 0L && (nowE - est.lastFlyMs) < 400L);
            if (effFly) {
                est.blend = Math.min(1.0F, est.blend + dtE / 0.38F);
                est.stardustAge += dtE * (0.46F + 0.34F * est.smoothSpd);
            } else {
                est.blend = Math.max(0.0F, est.blend - dtE / 0.58F);
                est.stardustAge += dtE * 0.25F;
            }
            if (est.blend > 0.01F) {
                renderElytraParticleCloud(player, event.getX(), event.getY(), event.getZ(), est);
                if (est.blend >= 0.22F) {
                    event.setCanceled(true);
                    return;
                }
            } else if (!effFly) {
                ELYTRA_STATES.remove(player.getUniqueID());
            }
        }
        MorphData data = MorphManager.getClient(player.getUniqueID());
        if (data.isDefaultHuman()) return;

        if (data.isHuman()) {
            float sc = data.scale();
            GlStateManager.pushMatrix();
            GlStateManager.translate(event.getX(), event.getY(), event.getZ());
            GlStateManager.scale(sc, sc, sc);
            GlStateManager.translate(-event.getX(), -event.getY(), -event.getZ());
            scaledHumanPush = true;
            return;
        }

        EntityLivingBase dummy = getOrCreateDummy(player.getUniqueID(), data.entityKey(), player.world);
        if (dummy == null) return;

        syncDummy(dummy, player, data);
        event.setCanceled(true);
        rendering = true;
        try {
            GlStateManager.pushMatrix();
            GlStateManager.translate(event.getX(), event.getY(), event.getZ());
            float sc = data.scale();
            if (Math.abs(sc - 1.0F) > 0.002F) GlStateManager.scale(sc, sc, sc);
            Minecraft.getMinecraft().getRenderManager().renderEntity(dummy, 0.0, 0.0, 0.0, player.rotationYaw, event.getPartialRenderTick(), false);
            GlStateManager.popMatrix();
        } catch (Throwable ignored) {
        } finally {
            rendering = false;
        }
    }

    @SubscribeEvent
    public void onRenderPlayerPost(RenderPlayerEvent.Post event) {
        if (scaledHumanPush) {
            GlStateManager.popMatrix();
            scaledHumanPush = false;
        }
    }

    @SubscribeEvent
    public void onRenderName(RenderLivingEvent.Specials.Pre<EntityLivingBase> event) {
        if (event.getEntity() instanceof EntityPlayer) {
            MorphData d = MorphManager.getClient(event.getEntity().getUniqueID());
            if (!d.isHuman()) event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onRenderHud(RenderGameOverlayEvent.Post event) {
        if (!showHud || event.getType() != RenderGameOverlayEvent.ElementType.ALL) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.gameSettings.hideGUI) return;
        MorphData data = MorphManager.getClient(mc.player.getUniqueID());
        if (data.isDefaultHuman()) return;

        String name = data.isHuman() ? "Human" : MorphTraits.prettyName(data.entityKey());
        if (data.baby() && !data.isHuman()) name = "Baby " + name;
        String scaleTxt = data.hasCustomScale() ? (" " + MorphData.formatScale(data.scale()) + "x") : "";
        String line1 = "VoxelShift Lite: " + name + scaleTxt;
        String line2;
        if (!data.isHuman()) {
            MorphTraits.Profile p = MorphTraits.of(data.entityKey(), mc.world);
            line2 = data.cooldownTicks() > 0
                    ? ("[Z] " + p.skillName + " (" + ((data.cooldownTicks() + 19) / 20) + "s)")
                    : ("[Z] " + p.skillName + " READY");
        } else {
            line2 = "";
        }
        int w = Math.max(mc.fontRenderer.getStringWidth(line1), mc.fontRenderer.getStringWidth(line2)) + 14;
        Gui.drawRect(6, 6, 6 + w, 32, 0xB8111827);
        Gui.drawRect(6, 6, 8, 32, 0xFF38BDF8);
        mc.fontRenderer.drawStringWithShadow(line1, 12, 10, 0xFFF8FAFC);
        mc.fontRenderer.drawStringWithShadow(line2, 12, 20, data.cooldownTicks() > 0 ? 0xFFFBBF24 : 0xFF38BDF8);
    }

    private static void syncDummy(EntityLivingBase dummy, EntityPlayer p, MorphData data) {
        dummy.posX = p.posX; dummy.posY = p.posY; dummy.posZ = p.posZ;
        dummy.prevPosX = p.prevPosX; dummy.prevPosY = p.prevPosY; dummy.prevPosZ = p.prevPosZ;
        dummy.lastTickPosX = p.lastTickPosX; dummy.lastTickPosY = p.lastTickPosY; dummy.lastTickPosZ = p.lastTickPosZ;
        dummy.rotationYaw = p.rotationYaw; dummy.prevRotationYaw = p.prevRotationYaw;
        dummy.rotationPitch = p.rotationPitch; dummy.prevRotationPitch = p.prevRotationPitch;
        dummy.renderYawOffset = p.renderYawOffset; dummy.prevRenderYawOffset = p.prevRenderYawOffset;
        dummy.rotationYawHead = p.rotationYawHead; dummy.prevRotationYawHead = p.prevRotationYawHead;
        dummy.limbSwing = p.limbSwing; dummy.limbSwingAmount = p.limbSwingAmount; dummy.prevLimbSwingAmount = p.prevLimbSwingAmount;
        dummy.swingProgress = p.swingProgress; dummy.prevSwingProgress = p.prevSwingProgress;
        dummy.hurtTime = p.hurtTime; dummy.maxHurtTime = p.maxHurtTime;
        dummy.deathTime = p.deathTime; dummy.ticksExisted = p.ticksExisted;
        dummy.onGround = p.onGround; dummy.setSneaking(p.isSneaking());
        dummy.setItemStackToSlot(net.minecraft.inventory.EntityEquipmentSlot.CHEST, p.getItemStackFromSlot(net.minecraft.inventory.EntityEquipmentSlot.CHEST).copy());
        if (dummy instanceof EntityAgeable) ((EntityAgeable) dummy).setGrowingAge(data.baby() ? -24000 : 0);
        else if (dummy instanceof EntityZombie) ((EntityZombie) dummy).setChild(data.baby());
    }

    private static EntityLivingBase findLookTarget(EntityPlayer player) {
        Vec3d eye = player.getPositionEyes(1.0F);
        Vec3d look = player.getLookVec().normalize();
        AxisAlignedBB box = player.getEntityBoundingBox().grow(16.0);
        EntityLivingBase best = null;
        double bestDist = 256.0;
        for (EntityLivingBase e : player.world.getEntitiesWithinAABB(EntityLivingBase.class, box)) {
            if (e == player || !e.isEntityAlive()) continue;
            Vec3d to = e.getPositionEyes(1.0F).subtract(eye).normalize();
            double d = e.getDistanceSq(player);
            if (to.dotProduct(look) > 0.90 && d < bestDist) {
                bestDist = d;
                best = e;
            }
        }
        return best;
    }

    private static void tickElytraParticles(Minecraft mc) {
        long now = System.currentTimeMillis();
        for (EntityPlayer p : mc.world.playerEntities) {
            net.minecraft.item.ItemStack chest = p.getItemStackFromSlot(net.minecraft.inventory.EntityEquipmentSlot.CHEST);
            boolean wearing = !chest.isEmpty() && chest.getItem() == net.minecraft.init.Items.ELYTRA;
            Boolean prev = ELYTRA_WORN.get(p.getUniqueID());
            Long lastWorn = ELYTRA_LAST_WORN_MS.get(p.getUniqueID());
            if (wearing) {
                boolean freshEquip = (prev != null && !prev) && (lastWorn == null || (now - lastWorn) > 500L) && !p.isElytraFlying();
                ELYTRA_WORN.put(p.getUniqueID(), true);
                ELYTRA_LAST_WORN_MS.put(p.getUniqueID(), now);
                if (freshEquip) {
                    for (int i = 0; i < 16; i++) {
                        double ox = (p.getRNG().nextDouble() - 0.5) * 0.95;
                        double oy = 0.55 + p.getRNG().nextDouble() * 0.95;
                        double oz = (p.getRNG().nextDouble() - 0.5) * 0.95;
                        mc.world.spawnParticle(net.minecraft.util.EnumParticleTypes.END_ROD, p.posX + ox, p.posY + oy, p.posZ + oz, ox * 0.08, 0.03, oz * 0.08);
                    }
                }
            } else if (lastWorn == null || (now - lastWorn) > 500L) {
                ELYTRA_WORN.put(p.getUniqueID(), false);
            }
            if (wearing && p.isElytraFlying()) {
                for (int i = 0; i < 6; i++) {
                    double ox = (p.getRNG().nextDouble() - 0.5) * 4.4;
                    double oy = (p.getRNG().nextDouble() - 0.5) * 3.0 + 0.6;
                    double oz = (p.getRNG().nextDouble() - 0.5) * 4.4;
                    double trail = 0.6 + p.getRNG().nextDouble() * 2.4;
                    mc.world.spawnParticle(
                            net.minecraft.util.EnumParticleTypes.END_ROD,
                            p.posX + ox - p.motionX * trail, p.posY + oy - p.motionY * trail, p.posZ + oz - p.motionZ * trail,
                            (p.getRNG().nextDouble() - 0.5) * 0.06, (p.getRNG().nextDouble() - 0.5) * 0.05, (p.getRNG().nextDouble() - 0.5) * 0.06
                    );
                }
            }
        }
    }

    private static void renderElytraParticleCloud(EntityPlayer player, double x, double y, double z, ElytraLiteState est) {
        Minecraft mc = Minecraft.getMinecraft();
        if (player == mc.player && mc.gameSettings.thirdPersonView == 0 && mc.currentScreen == null) return;
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        net.minecraft.client.renderer.Tessellator tess = net.minecraft.client.renderer.Tessellator.getInstance();
        net.minecraft.client.renderer.BufferBuilder bb = tess.getBuffer();
        bb.begin(org.lwjgl.opengl.GL11.GL_QUADS, net.minecraft.client.renderer.vertex.DefaultVertexFormats.POSITION_COLOR);
        float timeSec = (System.currentTimeMillis() % 1000000L) * 0.001F;
        float vx = (float) player.motionX, vy = (float) player.motionY, vz = (float) player.motionZ;
        float spd = (float) Math.sqrt(vx * vx + vy * vy + vz * vz);
        est.smoothSpd = est.smoothSpd * 0.95F + Math.min(2.0F, Math.max(0.30F, spd)) * 0.05F;
        float fx = spd > 0.05F ? vx / spd : 0.0F;
        float fy = spd > 0.05F ? vy / spd : -0.15F;
        float fz = spd > 0.05F ? vz / spd : 1.0F;
        float rx = -fz, rz = fx;
        float rLen = (float) Math.sqrt(rx * rx + rz * rz);
        if (rLen < 0.001F) { rx = 1.0F; rz = 0.0F; } else { rx /= rLen; rz /= rLen; }
        float ux = -rz * fy;
        float uy = rz * fx - rx * fz;
        float uz = rx * fy;
        float scatter = est.blend;
        float age = est.stardustAge;
        float trailScale = 0.85F + 0.22F * est.smoothSpd;
        for (int i = 0; i < 320; i++) {
            float h1 = ((i * 73 + 11) % 101) / 101.0F;
            float h2 = ((i * 37 + 19) % 97) / 97.0F;
            float h3 = ((i * 53 + 7) % 89) / 89.0F;
            float h4 = ((i * 83 + 29) % 83) / 83.0F;
            float h5 = ((i * 41 + 3) % 79) / 79.0F;
            float h6 = ((i * 67 + 17) % 73) / 73.0F;
            float life = (age * (0.38F + h5 * 0.65F) + h1 * 17.3F) % 1.0F;
            if (life < 0.0F) life += 1.0F;
            float driftLat = ((h1 + h6) - 1.0F) * (1.8F + h2 * 2.4F);
            float driftVert = ((h3 + h5) - 1.0F) * (1.4F + h4 * 1.9F);
            float driftBack = (0.35F + (h2 * 0.55F + h6 * 0.45F) * 5.2F) * trailScale;
            float wLat = (float) Math.sin(timeSec * (1.0F + h1 * 2.1F) + h2 * 41.0F) * 0.36F;
            float wVert = (float) Math.cos(timeSec * (1.2F + h4 * 1.9F) + h6 * 37.0F) * 0.32F;
            float lat = ((h2 - 0.5F) * 0.8F + driftLat * life + wLat * (0.2F + life * 0.85F)) * scatter;
            float vert = ((h3 - 0.5F) * 0.7F + driftVert * life + wVert * (0.2F + life * 0.85F)) * scatter;
            float back = (driftBack * life) * scatter;
            float cx = -fx * back + rx * lat + ux * vert;
            float cy = 0.75F - fy * back + uy * vert;
            float cz = -fz * back + rz * lat + uz * vert;
            float twinkle = 0.58F + 0.42F * (float) Math.sin(timeSec * (3.5F + h5 * 6.0F) + h6 * 47.0F);
            float env = Math.min(1.0F, life / 0.12F) * Math.min(1.0F, Math.max(0.0F, (1.0F - life) / 0.25F));
            float h = (0.016F + 0.020F * h6) * (0.76F + 0.32F * twinkle);
            boolean star = h5 > 0.58F;
            int rCol = star ? 255 : (int) (110 + h1 * 125);
            int gCol = star ? (h6 > 0.5F ? 250 : 240) : (int) (130 + h2 * 105);
            int bCol = star ? (h6 > 0.5F ? 255 : 205) : (int) (155 + h3 * 90);
            int aCol = (int) (240.0F * Math.min(1.0F, Math.max(0.0F, env * scatter * (0.70F + 0.30F * twinkle))));
            if (aCol <= 8) continue;
            float x0 = cx - h, x1 = cx + h, y0 = cy - h, y1 = cy + h, z0 = cz - h, z1 = cz + h;
            bb.pos(x0, y1, z0).color(rCol, gCol, bCol, aCol).endVertex(); bb.pos(x0, y1, z1).color(rCol, gCol, bCol, aCol).endVertex(); bb.pos(x1, y1, z1).color(rCol, gCol, bCol, aCol).endVertex(); bb.pos(x1, y1, z0).color(rCol, gCol, bCol, aCol).endVertex();
            bb.pos(x0, y0, z1).color(rCol, gCol, bCol, aCol).endVertex(); bb.pos(x0, y0, z0).color(rCol, gCol, bCol, aCol).endVertex(); bb.pos(x1, y0, z0).color(rCol, gCol, bCol, aCol).endVertex(); bb.pos(x1, y0, z1).color(rCol, gCol, bCol, aCol).endVertex();
            bb.pos(x1, y1, z0).color(rCol, gCol, bCol, aCol).endVertex(); bb.pos(x1, y0, z0).color(rCol, gCol, bCol, aCol).endVertex(); bb.pos(x0, y0, z0).color(rCol, gCol, bCol, aCol).endVertex(); bb.pos(x0, y1, z0).color(rCol, gCol, bCol, aCol).endVertex();
            bb.pos(x0, y1, z1).color(rCol, gCol, bCol, aCol).endVertex(); bb.pos(x0, y0, z1).color(rCol, gCol, bCol, aCol).endVertex(); bb.pos(x1, y0, z1).color(rCol, gCol, bCol, aCol).endVertex(); bb.pos(x1, y1, z1).color(rCol, gCol, bCol, aCol).endVertex();
            bb.pos(x0, y1, z0).color(rCol, gCol, bCol, aCol).endVertex(); bb.pos(x0, y0, z0).color(rCol, gCol, bCol, aCol).endVertex(); bb.pos(x0, y0, z1).color(rCol, gCol, bCol, aCol).endVertex(); bb.pos(x0, y1, z1).color(rCol, gCol, bCol, aCol).endVertex();
            bb.pos(x1, y1, z1).color(rCol, gCol, bCol, aCol).endVertex(); bb.pos(x1, y0, z1).color(rCol, gCol, bCol, aCol).endVertex(); bb.pos(x1, y0, z0).color(rCol, gCol, bCol, aCol).endVertex(); bb.pos(x1, y1, z0).color(rCol, gCol, bCol, aCol).endVertex();
        }
        tess.draw();
        GlStateManager.disableBlend();
        GlStateManager.enableLighting();
        GlStateManager.enableTexture2D();
        GlStateManager.popMatrix();
    }
}
