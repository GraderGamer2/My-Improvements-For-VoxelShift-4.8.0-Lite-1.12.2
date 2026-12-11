package com.darkhunter.voxelshift.morph;

import com.darkhunter.voxelshift.network.VoxelShiftNetwork;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttribute;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.projectile.EntityDragonFireball;
import net.minecraft.entity.projectile.EntityLargeFireball;
import net.minecraft.entity.projectile.EntitySmallFireball;
import net.minecraft.entity.projectile.EntitySnowball;
import net.minecraft.entity.projectile.EntityTippedArrow;
import net.minecraft.entity.projectile.EntityWitherSkull;
import net.minecraft.init.MobEffects;
import net.minecraft.init.SoundEvents;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.potion.PotionEffect;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.WorldServer;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class MorphManager {
    private static final Map<UUID, MorphData> SERVER_STATES = new ConcurrentHashMap<UUID, MorphData>();
    private static final Map<UUID, MorphData> CLIENT_STATES = new ConcurrentHashMap<UUID, MorphData>();

    private static final UUID MOD_HEALTH = UUID.nameUUIDFromBytes("voxelshift:lite_hp".getBytes());
    private static final UUID MOD_SPEED = UUID.nameUUIDFromBytes("voxelshift:lite_speed".getBytes());
    private static final UUID MOD_DAMAGE = UUID.nameUUIDFromBytes("voxelshift:lite_dmg".getBytes());
    private static final UUID MOD_ARMOR = UUID.nameUUIDFromBytes("voxelshift:lite_armor".getBytes());
    private static final UUID MOD_SCALE_HP = UUID.nameUUIDFromBytes("voxelshift:lite_scale_hp".getBytes());

    private static Method SET_SIZE_METHOD = null;
    private static boolean SET_SIZE_INIT = false;

    public static MorphData get(EntityPlayer player) {
        if (player == null) return MorphData.HUMAN;
        return player.world.isRemote ? getClient(player.getUniqueID()) : getServer(player.getUniqueID());
    }

    public static MorphData getServer(UUID uuid) {
        return uuid == null ? MorphData.HUMAN : SERVER_STATES.getOrDefault(uuid, MorphData.HUMAN);
    }

    public static MorphData getClient(UUID uuid) {
        return uuid == null ? MorphData.HUMAN : CLIENT_STATES.getOrDefault(uuid, MorphData.HUMAN);
    }

    public static void setClientState(UUID uuid, MorphData data) {
        if (uuid == null) return;
        if (data == null || data.isDefaultHuman()) CLIENT_STATES.remove(uuid);
        else CLIENT_STATES.put(uuid, data);
    }

    public static void clearClientStates() {
        CLIENT_STATES.clear();
    }

    public static void clearServerPlayer(UUID uuid) {
        if (uuid != null) SERVER_STATES.remove(uuid);
    }

    public static void applyDimensions(EntityPlayer player, MorphData data) {
        if (player == null || data == null) return;
        float w = 0.6F;
        float h = 1.8F;
        if (!data.isHuman()) {
            MorphTraits.Profile prof = MorphTraits.of(data.entityKey(), player.world);
            float bm = data.baby() ? 0.55F : 1.0F;
            w = prof.width * bm;
            h = prof.height * bm;
        }
        float sc = data.scale();
        float fw = MathHelper.clamp(w * sc, 0.12F, 12.0F);
        float fh = MathHelper.clamp(h * sc, 0.15F, 24.0F);
        if (Math.abs(player.width - fw) > 0.02F || Math.abs(player.height - fh) > 0.02F) {
            invokeSetSize(player, fw, fh);
        }
        float eye = data.isDefaultHuman() ? player.getDefaultEyeHeight() : MathHelper.clamp(fh * 0.85F, 0.08F, Math.max(0.08F, fh - 0.06F));
        player.eyeHeight = eye;
    }

    private static void invokeSetSize(Entity entity, float w, float h) {
        if (!SET_SIZE_INIT) {
            SET_SIZE_INIT = true;
            for (String name : new String[]{"func_70105_a", "setSize"}) {
                try {
                    Method m = Entity.class.getDeclaredMethod(name, float.class, float.class);
                    m.setAccessible(true);
                    SET_SIZE_METHOD = m;
                    break;
                } catch (Throwable ignored) {
                }
            }
        }
        if (SET_SIZE_METHOD != null) {
            try {
                SET_SIZE_METHOD.invoke(entity, w, h);
                double hw = w * 0.5;
                entity.setEntityBoundingBox(new AxisAlignedBB(
                        entity.posX - hw, entity.posY, entity.posZ - hw,
                        entity.posX + hw, entity.posY + h, entity.posZ + hw));
            } catch (Throwable ignored) {
            }
        }
    }

    public static void handleAction(EntityPlayerMP player, int actionId, String str, float fl, boolean bl) {
        if (player == null || !player.isEntityAlive()) return;
        MorphData cur = getServer(player.getUniqueID());
        if (actionId == VoxelShiftNetwork.ACTION_UNMORPH) {
            applyMorph(player, MorphData.HUMAN, true);
        } else if (actionId == VoxelShiftNetwork.ACTION_MORPH) {
            ResourceLocation id = new ResourceLocation(str);
            if (EntityList.isRegistered(id)) {
                float sc = fl > 0.0F ? fl : cur.scale();
                applyMorph(player, new MorphData(id.toString(), sc, bl, 0), true);
            }
        } else if (actionId == VoxelShiftNetwork.ACTION_SCALE) {
            applyMorph(player, cur.withScale(fl), false);
        } else if (actionId == VoxelShiftNetwork.ACTION_BABY) {
            if (!cur.isHuman()) {
                MorphData next = cur.withBaby(!cur.baby());
                applyMorph(player, next, false);
            }
        } else if (actionId == VoxelShiftNetwork.ACTION_SKILL) {
            executeSkill(player, cur);
        } else if (actionId == VoxelShiftNetwork.ACTION_RIDE) {
            tryRideLookTarget(player);
        } else if (actionId == VoxelShiftNetwork.ACTION_RANDOM) {
            List<ResourceLocation> all = MorphTraits.getAllLivingEntities(player.world);
            if (!all.isEmpty()) {
                ResourceLocation pick = all.get(player.getRNG().nextInt(all.size()));
                applyMorph(player, new MorphData(pick.toString(), cur.scale(), false, 0), true);
            }
        }
    }

    public static void applyMorph(EntityPlayerMP player, MorphData next, boolean announce) {
        if (player == null) return;
        MorphData clean = next == null ? MorphData.HUMAN : next;
        if (clean.isDefaultHuman()) SERVER_STATES.remove(player.getUniqueID());
        else SERVER_STATES.put(player.getUniqueID(), clean);

        applyAttributesAndFlight(player, clean);
        applyDimensions(player, clean);
        VoxelShiftNetwork.broadcastSync(player, clean);

        if (announce && player.world instanceof WorldServer) {
            WorldServer ws = (WorldServer) player.world;
            ws.spawnParticle(EnumParticleTypes.ENCHANTMENT_TABLE, player.posX, player.posY + 1.0, player.posZ, 18, 0.4, 0.5, 0.4, 0.2);
            ws.playSound(null, player.getPosition(), SoundEvents.ENTITY_ENDERMEN_TELEPORT, SoundCategory.PLAYERS, 0.6F, 1.35F);
            if (clean.isHuman()) {
            } else {
            }
        }
    }

    public static void applyAttributesAndFlight(EntityPlayerMP player, MorphData data) {
        float oldMax = Math.max(1.0F, player.getMaxHealth());
        float ratio = MathHelper.clamp(player.getHealth() / oldMax, 0.05F, 1.0F);
        clearMods(player);

        boolean shouldFly = false;
        float step = 0.6F;

        if (!data.isHuman()) {
            MorphTraits.Profile prof = MorphTraits.of(data.entityKey(), player.world);
            double hpDelta = prof.maxHealth - 20.0;
            if (Math.abs(hpDelta) > 0.01) putMod(player, SharedMonsterAttributes.MAX_HEALTH, MOD_HEALTH, hpDelta, 0);
            if (Math.abs(prof.speedMult - 1.0) > 0.01) putMod(player, SharedMonsterAttributes.MOVEMENT_SPEED, MOD_SPEED, prof.speedMult - 1.0, 2);
            if (prof.attackBonus > 0.01) putMod(player, SharedMonsterAttributes.ATTACK_DAMAGE, MOD_DAMAGE, prof.attackBonus, 0);
            if (prof.armorBonus > 0.01) putMod(player, SharedMonsterAttributes.ARMOR, MOD_ARMOR, prof.armorBonus, 0);
            step = Math.max(step, prof.stepHeight);
            shouldFly = prof.canFly;
        }
        if (data.hasCustomScale()) {
            float sc = data.scale();
            if (sc > 1.0F) {
                putMod(player, SharedMonsterAttributes.MAX_HEALTH, MOD_SCALE_HP, Math.min(8.0, Math.pow(sc, 0.55) - 1.0), 2);
                step = Math.max(step, Math.min(4.0F, 0.6F + (sc - 1.0F) * 0.7F));
            } else {
                putMod(player, SharedMonsterAttributes.MAX_HEALTH, MOD_SCALE_HP, Math.max(-0.75, Math.pow(sc, 0.35) - 1.0), 2);
            }
        }
        player.stepHeight = step;

        float newMax = Math.max(2.0F, player.getMaxHealth());
        player.setHealth(MathHelper.clamp(newMax * ratio, 1.0F, newMax));

        if (!player.capabilities.isCreativeMode && !player.isSpectator()) {
            if (shouldFly && !player.capabilities.allowFlying) {
                player.capabilities.allowFlying = true;
                player.sendPlayerAbilities();
            } else if (!shouldFly && player.capabilities.allowFlying) {
                player.capabilities.allowFlying = false;
                player.capabilities.isFlying = false;
                player.sendPlayerAbilities();
            }
        }
    }

    private static void clearMods(EntityPlayer p) {
        p.stepHeight = 0.6F;
        removeMod(p, SharedMonsterAttributes.MAX_HEALTH, MOD_HEALTH);
        removeMod(p, SharedMonsterAttributes.MOVEMENT_SPEED, MOD_SPEED);
        removeMod(p, SharedMonsterAttributes.ATTACK_DAMAGE, MOD_DAMAGE);
        removeMod(p, SharedMonsterAttributes.ARMOR, MOD_ARMOR);
        removeMod(p, SharedMonsterAttributes.MAX_HEALTH, MOD_SCALE_HP);
    }

    private static void putMod(EntityPlayer p, IAttribute attr, UUID id, double val, int op) {
        IAttributeInstance inst = p.getEntityAttribute(attr);
        if (inst != null) {
            inst.removeModifier(id);
            inst.applyModifier(new AttributeModifier(id, "voxelshift_lite", val, op));
        }
    }

    private static void removeMod(EntityPlayer p, IAttribute attr, UUID id) {
        IAttributeInstance inst = p.getEntityAttribute(attr);
        if (inst != null) inst.removeModifier(id);
    }

    public static void tickServerPlayer(EntityPlayerMP player) {
        if (player == null || !player.isEntityAlive()) return;
        MorphData cur = getServer(player.getUniqueID());
        if (!cur.isDefaultHuman()) {
            applyDimensions(player, cur);
        }
        if (cur.cooldownTicks() > 0) {
            MorphData next = cur.withCooldown(cur.cooldownTicks() - 1);
            SERVER_STATES.put(player.getUniqueID(), next);
            if (next.cooldownTicks() == 0 || player.ticksExisted % 5 == 0) {
                VoxelShiftNetwork.sendSync(player, player.getUniqueID(), next);
            }
            cur = next;
        }
        if (cur.isHuman()) return;
        MorphTraits.Profile prof = MorphTraits.of(cur.entityKey(), player.world);

        if (prof.fireImmune && player.isBurning()) player.extinguish();
        if (prof.waterBreathing && player.isInWater()) {
            player.setAir(300);
            if (player.ticksExisted % 20 == 0) {
                player.addPotionEffect(new PotionEffect(MobEffects.NIGHT_VISION, 260, 0, true, false));
            }
        }
        if (prof.wallClimb && player.collidedHorizontally && !player.isSneaking()) {
            player.motionY = 0.22;
            player.fallDistance = 0.0F;
            player.velocityChanged = true;
        }
        if (prof.canFly && player.capabilities.isFlying) {
            player.fallDistance = 0.0F;
        }
        if (prof.bouncyHop && player.onGround && !player.isInWater()) {
            if (player.motionX * player.motionX + player.motionZ * player.motionZ > 0.002) {
                player.motionY = 0.44;
                player.velocityChanged = true;
            }
        }
        if (prof.sunlightBurn && !player.capabilities.isCreativeMode && player.ticksExisted % 20 == 0
                && player.world.isDaytime() && !player.world.isRaining()
                && !player.isInWater() && player.world.canSeeSky(player.getPosition())) {
            if (player.getItemStackFromSlot(EntityEquipmentSlot.HEAD).isEmpty()) {
                player.setFire(4);
            }
        }
    }

    public static void executeSkill(EntityPlayerMP player, MorphData cur) {
        if (cur == null || cur.isHuman()) return;
        if (cur.cooldownTicks() > 0) {
            return;
        }
        ResourceLocation key = cur.entityKey();
        if (key == null) return;
        String p = key.getPath();
        MorphTraits.Profile prof = MorphTraits.of(key, player.world);
        WorldServer ws = player.getServerWorld();
        Vec3d eye = player.getPositionEyes(1.0F);
        Vec3d look = player.getLookVec().normalize();
        float sc = Math.max(0.5F, cur.scale());

        if ("enderman".equals(p)) {
            Vec3d end = eye.add(look.scale(24.0));
            RayTraceResult hit = ws.rayTraceBlocks(eye, end, false, true, false);
            Vec3d dst = hit != null && hit.hitVec != null ? hit.hitVec : end;
            player.setPositionAndUpdate(dst.x, dst.y + 0.2, dst.z);
            ws.playSound(null, player.getPosition(), SoundEvents.ENTITY_ENDERMEN_TELEPORT, SoundCategory.PLAYERS, 1.0F, 1.0F);
        } else if ("creeper".equals(p)) {
            player.addPotionEffect(new PotionEffect(MobEffects.RESISTANCE, 15, 4, true, false));
            ws.createExplosion(player, player.posX, player.posY + 0.5, player.posZ, MathHelper.clamp(3.2F * sc, 2.0F, 8.0F), true);
        } else if ("blaze".equals(p)) {
            EntitySmallFireball fb = new EntitySmallFireball(ws, player, look.x, look.y, look.z);
            fb.setPosition(eye.x + look.x, eye.y + look.y, eye.z + look.z);
            ws.spawnEntity(fb);
            ws.playSound(null, player.getPosition(), SoundEvents.ENTITY_BLAZE_SHOOT, SoundCategory.PLAYERS, 0.9F, 1.0F);
        } else if ("ghast".equals(p)) {
            EntityLargeFireball lf = new EntityLargeFireball(ws, player, look.x, look.y, look.z);
            lf.explosionPower = MathHelper.clamp(Math.round(2.0F * sc), 1, 6);
            lf.setPosition(eye.x + look.x * 1.6, eye.y + look.y * 1.6, eye.z + look.z * 1.6);
            ws.spawnEntity(lf);
            ws.playSound(null, player.getPosition(), SoundEvents.ENTITY_GHAST_SHOOT, SoundCategory.PLAYERS, 1.0F, 1.0F);
        } else if ("wither".equals(p)) {
            EntityWitherSkull sk = new EntityWitherSkull(ws, player, look.x, look.y, look.z);
            sk.setPosition(eye.x + look.x * 1.2, eye.y + look.y * 1.2, eye.z + look.z * 1.2);
            ws.spawnEntity(sk);
            ws.playSound(null, player.getPosition(), SoundEvents.ENTITY_WITHER_SHOOT, SoundCategory.PLAYERS, 1.0F, 1.0F);
        } else if ("ender_dragon".equals(p)) {
            EntityDragonFireball df = new EntityDragonFireball(ws, player, look.x, look.y, look.z);
            df.setPosition(eye.x + look.x * 1.6, eye.y + look.y * 1.6, eye.z + look.z * 1.6);
            ws.spawnEntity(df);
            ws.playSound(null, player.getPosition(), SoundEvents.ENTITY_ENDERDRAGON_SHOOT, SoundCategory.PLAYERS, 1.0F, 1.0F);
        } else if ("skeleton".equals(p) || "stray".equals(p) || "illusion_illager".equals(p)) {
            EntityTippedArrow arr = new EntityTippedArrow(ws, player);
            arr.shoot(player, player.rotationPitch, player.rotationYaw, 0.0F, 2.7F, 0.4F);
            ws.spawnEntity(arr);
            ws.playSound(null, player.getPosition(), SoundEvents.ENTITY_SKELETON_SHOOT, SoundCategory.PLAYERS, 1.0F, 1.0F);
        } else if ("snowman".equals(p)) {
            EntitySnowball sb = new EntitySnowball(ws, player);
            sb.shoot(player, player.rotationPitch, player.rotationYaw, 0.0F, 1.8F, 0.5F);
            ws.spawnEntity(sb);
            ws.playSound(null, player.getPosition(), SoundEvents.ENTITY_SNOWBALL_THROW, SoundCategory.PLAYERS, 0.8F, 1.1F);
        } else if ("villager_golem".equals(p)) {
            AxisAlignedBB box = player.getEntityBoundingBox().grow(5.5 * Math.min(2.5, sc));
            for (EntityLivingBase e : ws.getEntitiesWithinAABB(EntityLivingBase.class, box)) {
                if (e == player || !e.isEntityAlive()) continue;
                e.attackEntityFrom(DamageSource.causePlayerDamage(player), 10.0F * Math.min(3.0F, sc));
                e.motionY += 0.75;
                e.velocityChanged = true;
            }
            ws.playSound(null, player.getPosition(), SoundEvents.ENTITY_IRONGOLEM_ATTACK, SoundCategory.PLAYERS, 1.2F, 0.8F);
        } else {
            player.motionX += look.x * 1.15;
            player.motionY += Math.max(0.45, look.y * 0.8 + 0.4);
            player.motionZ += look.z * 1.15;
            player.velocityChanged = true;
            ws.playSound(null, player.getPosition(), SoundEvents.ENTITY_ENDERDRAGON_FLAP, SoundCategory.PLAYERS, 0.7F, 1.25F);
        }

        MorphData cooled = cur.withCooldown(prof.skillCooldown);
        SERVER_STATES.put(player.getUniqueID(), cooled);
        VoxelShiftNetwork.sendSync(player, player.getUniqueID(), cooled);
    }

    private static void tryRideLookTarget(EntityPlayerMP player) {
        if (player.isRiding()) {
            player.dismountRidingEntity();
            return;
        }
        Vec3d eye = player.getPositionEyes(1.0F);
        Vec3d look = player.getLookVec().normalize();
        AxisAlignedBB box = player.getEntityBoundingBox().grow(8.0);
        EntityLivingBase best = null;
        double bestDist = 64.0;
        for (EntityLivingBase e : player.world.getEntitiesWithinAABB(EntityLivingBase.class, box)) {
            if (e == player || !e.isEntityAlive()) continue;
            Vec3d to = e.getPositionEyes(1.0F).subtract(eye).normalize();
            double d = e.getDistanceSq(player);
            if (to.dotProduct(look) > 0.82 && d < bestDist) {
                bestDist = d;
                best = e;
            }
        }
        if (best != null) {
            player.startRiding(best, true);
        }
    }

    public static void syncAllToJoining(EntityPlayerMP joining) {
        MinecraftServer srv = joining.getServer();
        if (srv == null) return;
        for (EntityPlayerMP other : srv.getPlayerList().getPlayers()) {
            MorphData d = getServer(other.getUniqueID());
            if (!d.isDefaultHuman()) {
                VoxelShiftNetwork.sendSync(joining, other.getUniqueID(), d);
            }
        }
        VoxelShiftNetwork.sendSync(joining, joining.getUniqueID(), getServer(joining.getUniqueID()));
    }
}
