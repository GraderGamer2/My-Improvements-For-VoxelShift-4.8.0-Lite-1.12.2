package com.darkhunter.voxelshift.morph;

import com.darkhunter.voxelshift.network.VoxelShiftNetwork;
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
import net.minecraft.util.DamageSource;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.Loader;

import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.UUID;

public final class MorphManager {
    private static final UUID MOD_HEALTH = modifierId("hp");
    private static final UUID MOD_SPEED = modifierId("speed");
    private static final UUID MOD_DAMAGE = modifierId("dmg");
    private static final UUID MOD_ARMOR = modifierId("armor");
    private static final UUID MOD_SCALE_HP = modifierId("scale_hp");

    private static UUID modifierId(String name) {
        return UUID.nameUUIDFromBytes(("voxelshift:lite_" + name).getBytes(StandardCharsets.UTF_8));
    }

    public static MorphTraits.Profile profile(EntityPlayer player) {
        PlayerMorph state = PlayerMorph.of(player);
        return state == null ? null : state.profile;
    }

    public static void clonePlayer(EntityPlayer original, EntityPlayer replacement) {
        PlayerMorph old = PlayerMorph.of(original);
        PlayerMorph next = PlayerMorph.of(replacement);
        if (old != null && next != null) {
            next.copyFrom(old);
        }
    }

    public static void playerJoined(EntityPlayerMP player) {
        PlayerMorph state = PlayerMorph.of(player);
        if (state == null) {
            return;
        }
        restore(player, state);
        VoxelShiftNetwork.broadcastSync(player, state.form, state.cooldown, false);
    }

    private static void restore(EntityPlayerMP player, PlayerMorph state) {
        if (!state.form.isHuman() && MorphTargets.support(state.form.target()) == MorphTargets.Support.UNSUPPORTED) {
            state.form = MorphData.HUMAN;
        }
        state.profile = MorphTraits.of(state.form.entityKey(), player.world);
        if (state.form.entityKey() != null && state.profile == null) {
            state.form = MorphData.HUMAN;
        }
        state.propSize = state.form.isProp() ? MorphTargets.dimensions(state.form.target()) : null;
        state.initialized = true;
        applyAttributes(player, state, false);
        if (!state.form.isDefaultHuman() && Float.isFinite(state.savedHealth) && state.savedHealth > 0.0F
                && player.isEntityAlive()) {
            player.setHealth(Math.min(state.savedHealth, player.getMaxHealth()));
        }
        state.savedHealth = Float.NaN;
        updateMovement(player, state);
        if (!state.form.isDefaultHuman()) {
            PlayerDimensions.refresh(player, state, true);
        }
    }

    public static void updateClient(EntityPlayer player, MorphData form, int cooldown) {
        PlayerMorph state = PlayerMorph.of(player);
        if (state == null) {
            return;
        }
        state.cooldown = cooldown;
        if (form.equals(state.form)) {
            return;
        }
        state.form = form;
        state.profile = MorphTraits.of(form.entityKey(), player.world);
        state.propSize = form.isProp() ? MorphTargets.dimensions(form.target()) : null;
        PlayerDimensions.refresh(player, state, false);
    }

    public static void tickClientCooldown(EntityPlayer player) {
        PlayerMorph state = PlayerMorph.of(player);
        if (state != null) state.tickCooldown();
    }

    public static void handleAction(EntityPlayerMP player, VoxelShiftNetwork.Action action, MorphTarget target,
                                    float scale, boolean baby, boolean disguise) {
        PlayerMorph state = PlayerMorph.of(player);
        if (state == null || !player.isEntityAlive() || player.isSpectator()) {
            return;
        }
        if (!state.initialized) {
            restore(player, state);
        }
        MorphData current = state.form;
        switch (action) {
            case UNMORPH -> applyMorph(player, state, MorphData.HUMAN, true);
            case MORPH -> {
                if (target != null) {
                    applyMorph(player, state, new MorphData(target, scale > 0.0F ? scale : current.scale(), baby, disguise), true);
                }
            }
            case SCALE -> applyMorph(player, state, current.withScale(scale), false);
            case BABY -> {
                if (current.entityKey() != null) {
                    applyMorph(player, state, current.withBaby(!current.baby()), false);
                }
            }
            case DISGUISE -> {
                if (current.isProp()) {
                    applyMorph(player, state, current.withDisguise(!current.disguise()), false);
                }
            }
            case SKILL -> executeSkill(player, state);
            case RIDE -> tryRideLookTarget(player);
            case RANDOM -> {
                var forms = MorphTraits.catalog();
                if (!forms.isEmpty()) {
                    ResourceLocation id = forms.get(player.getRNG().nextInt(forms.size()));
                    applyMorph(player, state, new MorphData(new MorphTarget(MorphTarget.Kind.LIVING, id, 0), current.scale(), false, false), true);
                }
            }
        }
    }

    private static void applyMorph(EntityPlayerMP player, PlayerMorph state, MorphData next, boolean announce) {
        if (next.equals(state.form)) {
            return;
        }
        boolean sameTarget = Objects.equals(next.target(), state.form.target());
        if (!sameTarget && !next.isHuman() && MorphTargets.support(next.target()) == MorphTargets.Support.UNSUPPORTED) {
            player.sendStatusMessage(new TextComponentString("This form is unavailable."), true);
            return;
        }
        var profile = sameTarget ? state.profile : MorphTraits.of(next.entityKey(), player.world);
        if (next.entityKey() != null && profile == null) {
            player.sendStatusMessage(new TextComponentString("This creature cannot be morphed into."), true);
            return;
        }
        var propSize = sameTarget ? state.propSize : next.isProp() ? MorphTargets.dimensions(next.target()) : null;
        if (!PlayerDimensions.fits(player, next, profile, propSize)) {
            player.sendStatusMessage(new TextComponentString("There is too little room for that form."), true);
            return;
        }

        state.form = next;
        state.profile = profile;
        state.propSize = propSize;
        applyAttributes(player, state, true);
        updateMovement(player, state);
        PlayerDimensions.refresh(player, state, false);
        VoxelShiftNetwork.broadcastSync(player, next, state.cooldown, !sameTarget);

        if (announce) {
            WorldServer world = player.getServerWorld();
            world.playSound(null, player.getPosition(), SoundEvents.ENTITY_ENDERMEN_TELEPORT,
                    SoundCategory.PLAYERS, 0.6F, 1.35F);
        }
    }

    private static void applyAttributes(EntityPlayerMP player, PlayerMorph state, boolean preserveRatio) {
        var profile = state.profile;
        float oldMax = player.getMaxHealth();
        float health = player.getHealth();
        setModifier(player, SharedMonsterAttributes.MAX_HEALTH, MOD_HEALTH, profile == null ? 0 : profile.maxHealth() - 20, 0);
        setModifier(player, SharedMonsterAttributes.MOVEMENT_SPEED, MOD_SPEED, profile == null ? 0 : profile.speedMult() - 1, 2);
        setModifier(player, SharedMonsterAttributes.ATTACK_DAMAGE, MOD_DAMAGE, profile == null ? 0 : profile.attackBonus(), 0);
        setModifier(player, SharedMonsterAttributes.ARMOR, MOD_ARMOR, profile == null ? 0 : profile.armorBonus(), 0);
        float scale = state.form.scale();
        double scaledHealth = scale > 1.0F ? Math.min(8.0, Math.pow(scale, 0.55) - 1.0)
                : Math.max(-0.75, Math.pow(scale, 0.35) - 1.0);
        setModifier(player, SharedMonsterAttributes.MAX_HEALTH, MOD_SCALE_HP, scaledHealth, 2);
        float newMax = player.getMaxHealth();
        if (preserveRatio && oldMax > 0.0F && newMax != oldMax && health > 0.0F) {
            player.setHealth(MathHelper.clamp(health / oldMax, 0.0F, 1.0F) * newMax);
        } else if (health > newMax) {
            player.setHealth(newMax);
        }
    }

    private static void setModifier(EntityPlayer player, IAttribute attribute, UUID id, double value, int operation) {
        IAttributeInstance instance = player.getEntityAttribute(attribute);
        if (instance == null) {
            return;
        }
        AttributeModifier old = instance.getModifier(id);
        if (old != null) {
            if (old.getAmount() == value && old.getOperation() == operation && !old.isSaved()) {
                return;
            }
            instance.removeModifier(id);
        }
        if (value != 0.0) {
            instance.applyModifier(new AttributeModifier(id, "voxelshift_lite", value, operation).setSaved(false));
        }
    }

    private static void updateMovement(EntityPlayerMP player, PlayerMorph state) {
        float step = state.profile == null ? 0.6F : state.profile.stepHeight();
        float scale = state.form.scale();
        if (scale > 1.0F) {
            step = Math.max(step, Math.min(4.0F, 0.6F + (scale - 1.0F) * 0.7F));
        }
        float baseline = player.stepHeight == state.appliedStep ? state.previousStep : player.stepHeight;
        if (step > 0.6F && step > baseline) {
            state.previousStep = baseline;
            state.appliedStep = step;
            player.stepHeight = step;
        } else if (!Float.isNaN(state.appliedStep)) {
            player.stepHeight = baseline;
            state.appliedStep = Float.NaN;
        }
        updateFlight(player, state);
    }

    private static void updateFlight(EntityPlayerMP player, PlayerMorph state) {
        boolean morphFlight = state.profile != null && state.profile.canFly();
        // Everlasting Abilities keeps the marker while its flight ability is active.
        boolean everlastingFlight = state.grantedFlight && !morphFlight && Loader.isModLoaded("everlastingabilities")
                && player.getEntityData().hasKey("everlastingabilities:lastFlight");
        if (state.updateFlight(player.capabilities, player.isSpectator(), morphFlight, everlastingFlight)) {
            player.sendPlayerAbilities();
        }
    }

    public static void tickServerPlayer(EntityPlayerMP player) {
        PlayerMorph state = PlayerMorph.of(player);
        if (state == null || !player.isEntityAlive()) {
            return;
        }
        if (!state.initialized) {
            playerJoined(player);
        }
        if (state.tickCooldown()) {
            VoxelShiftNetwork.sendSync(player, player, state.form, 0);
        }
        var profile = state.profile;
        if (state.grantedFlight || profile != null && profile.canFly()) {
            updateFlight(player, state);
        }
        if (profile == null || player.isSpectator()) {
            return;
        }
        if (profile.fireImmune() && player.isBurning()) {
            player.extinguish();
        }
        if (profile.waterBreathing() && player.isInWater()) {
            player.setAir(300);
            if (player.ticksExisted % 20 == 0) {
                player.addPotionEffect(new PotionEffect(MobEffects.NIGHT_VISION, 260, 0, true, false));
            }
        }
        if (profile.wallClimb() && player.collidedHorizontally && !player.isSneaking()) {
            player.motionY = 0.22;
            player.fallDistance = 0.0F;
            player.velocityChanged = true;
        }
        if (profile.canFly() && player.capabilities.isFlying) {
            player.fallDistance = 0.0F;
        }
        if (profile.bouncyHop() && player.onGround && !player.isInWater()
                && player.motionX * player.motionX + player.motionZ * player.motionZ > 0.002) {
            player.motionY = 0.44;
            player.velocityChanged = true;
        }
        if (profile.sunlightBurn() && !player.capabilities.isCreativeMode && player.ticksExisted % 20 == 0
                && player.world.isDaytime() && !player.world.isRaining() && !player.isInWater()
                && player.world.canSeeSky(player.getPosition())
                && player.getItemStackFromSlot(EntityEquipmentSlot.HEAD).isEmpty()) {
            player.setFire(4);
        }
    }

    private static void executeSkill(EntityPlayerMP player, PlayerMorph state) {
        if (state.profile == null) return;
        if (state.cooldown > 0) {
            VoxelShiftNetwork.sendSync(player, player, state.form, state.cooldown);
            return;
        }
        MorphSkill skill = state.profile.skill();
        WorldServer ws = player.getServerWorld();
        Vec3d eye = player.getPositionEyes(1.0F);
        Vec3d look = player.getLookVec();
        float sc = Math.max(0.5F, state.form.scale());

        switch (skill) {
            case ENDER_BLINK -> {
                if (!blink(player, eye, look)) {
                    player.sendStatusMessage(new TextComponentString("No room to blink there."), true);
                    return;
                }
                ws.playSound(null, player.getPosition(), SoundEvents.ENTITY_ENDERMEN_TELEPORT, SoundCategory.PLAYERS, 1.0F, 1.0F);
            }
            case CREEPER_BLAST -> {
                player.addPotionEffect(new PotionEffect(MobEffects.RESISTANCE, 15, 4, true, false));
                ws.createExplosion(player, player.posX, player.posY + 0.5, player.posZ, MathHelper.clamp(3.2F * sc, 2.0F, 8.0F), true);
            }
            case BLAZE_FIREBALL -> {
                EntitySmallFireball fb = new EntitySmallFireball(ws, player, look.x, look.y, look.z);
                fb.setPosition(eye.x + look.x, eye.y + look.y, eye.z + look.z);
                ws.spawnEntity(fb);
                ws.playSound(null, player.getPosition(), SoundEvents.ENTITY_BLAZE_SHOOT, SoundCategory.PLAYERS, 0.9F, 1.0F);
            }
            case GHAST_FIREBALL -> {
                EntityLargeFireball lf = new EntityLargeFireball(ws, player, look.x, look.y, look.z);
                lf.explosionPower = MathHelper.clamp(Math.round(2.0F * sc), 1, 6);
                lf.setPosition(eye.x + look.x * 1.6, eye.y + look.y * 1.6, eye.z + look.z * 1.6);
                ws.spawnEntity(lf);
                ws.playSound(null, player.getPosition(), SoundEvents.ENTITY_GHAST_SHOOT, SoundCategory.PLAYERS, 1.0F, 1.0F);
            }
            case WITHER_SKULL -> {
                EntityWitherSkull sk = new EntityWitherSkull(ws, player, look.x, look.y, look.z);
                sk.setPosition(eye.x + look.x * 1.2, eye.y + look.y * 1.2, eye.z + look.z * 1.2);
                ws.spawnEntity(sk);
                ws.playSound(null, player.getPosition(), SoundEvents.ENTITY_WITHER_SHOOT, SoundCategory.PLAYERS, 1.0F, 1.0F);
            }
            case DRAGON_BREATH -> {
                EntityDragonFireball df = new EntityDragonFireball(ws, player, look.x, look.y, look.z);
                df.setPosition(eye.x + look.x * 1.6, eye.y + look.y * 1.6, eye.z + look.z * 1.6);
                ws.spawnEntity(df);
                ws.playSound(null, player.getPosition(), SoundEvents.ENTITY_ENDERDRAGON_SHOOT, SoundCategory.PLAYERS, 1.0F, 1.0F);
            }
            case ARROW_SHOT -> {
                EntityTippedArrow arr = new EntityTippedArrow(ws, player);
                arr.shoot(player, player.rotationPitch, player.rotationYaw, 0.0F, 2.7F, 0.4F);
                ws.spawnEntity(arr);
                ws.playSound(null, player.getPosition(), SoundEvents.ENTITY_SKELETON_SHOOT, SoundCategory.PLAYERS, 1.0F, 1.0F);
            }
            case SNOWBALL_THROW -> {
                EntitySnowball sb = new EntitySnowball(ws, player);
                sb.shoot(player, player.rotationPitch, player.rotationYaw, 0.0F, 1.8F, 0.5F);
                ws.spawnEntity(sb);
                ws.playSound(null, player.getPosition(), SoundEvents.ENTITY_SNOWBALL_THROW, SoundCategory.PLAYERS, 0.8F, 1.1F);
            }
            case SEISMIC_SLAM -> {
                AxisAlignedBB box = player.getEntityBoundingBox().grow(5.5 * Math.min(2.5, sc));
                for (EntityLivingBase e : ws.getEntitiesWithinAABB(EntityLivingBase.class, box)) {
                    if (e == player || !e.isEntityAlive()) continue;
                    e.attackEntityFrom(DamageSource.causePlayerDamage(player), 10.0F * Math.min(3.0F, sc));
                    e.motionY += 0.75;
                    e.velocityChanged = true;
                }
                ws.playSound(null, player.getPosition(), SoundEvents.ENTITY_IRONGOLEM_ATTACK, SoundCategory.PLAYERS, 1.2F, 0.8F);
            }
            case PREDATOR_LEAP -> propel(player, look, 1.05, 0.58, SoundEvents.ENTITY_WOLF_GROWL);
            case MEGA_BOUNCE -> propel(player, look, 0.45, 0.86, SoundEvents.ENTITY_SLIME_JUMP);
            case WINGBEAT -> propel(player, look, 0.86, 0.48 + look.y * 0.45, SoundEvents.ENTITY_ENDERDRAGON_FLAP);
            case SWIM_DASH -> {
                if (player.isInWater()) {
                    propel(player, look, 1.2, look.y * 1.1, SoundEvents.ENTITY_PLAYER_SPLASH);
                } else {
                    propel(player, look, 0.30, 0.30, SoundEvents.ENTITY_PLAYER_SMALL_FALL);
                }
            }
            case CHARGE -> propel(player, look, 1.45, 0.15, SoundEvents.ENTITY_HORSE_GALLOP);
            case QUICK_STEP -> propel(player, look, 0.96, 0.23, SoundEvents.ENTITY_PLAYER_SMALL_FALL);
        }

        state.cooldown = skill.cooldown();
        VoxelShiftNetwork.sendSync(player, player, state.form, state.cooldown);
    }

    private static void propel(EntityPlayerMP player, Vec3d look, double forward, double lift, net.minecraft.util.SoundEvent sound) {
        double x = look.x;
        double z = look.z;
        double horizontal = Math.sqrt(x * x + z * z);
        if (horizontal < 0.01) {
            double yaw = Math.toRadians(player.rotationYaw);
            x = -Math.sin(yaw);
            z = Math.cos(yaw);
            horizontal = 1.0;
        }
        player.motionX += x * forward / horizontal;
        player.motionY = Math.max(0.0, player.motionY) + lift;
        player.motionZ += z * forward / horizontal;
        player.velocityChanged = true;
        player.getServerWorld().playSound(null, player.getPosition(), sound, SoundCategory.PLAYERS, 0.7F, 1.15F);
    }

    private static boolean blink(EntityPlayerMP player, Vec3d eye, Vec3d look) {
        var world = player.getServerWorld();
        Vec3d end = eye.add(look.scale(24.0));
        RayTraceResult hit = world.rayTraceBlocks(eye, end, false, true, false);
        Vec3d contact = hit == null ? end : hit.hitVec;
        double backoff = hit == null ? 0.0 : player.width * 0.5 + 0.25;
        for (int offset = 0; offset <= 4; offset++) {
            Vec3d destination = contact.subtract(look.scale(backoff + offset));
            double y = destination.y - player.getEyeHeight();
            if (world.isBlockLoaded(new net.minecraft.util.math.BlockPos(destination.x, y, destination.z)) &&
                    PlayerDimensions.fits(player, player.getEntityBoundingBox()
                            .offset(destination.x - player.posX, y - player.posY, destination.z - player.posZ))) {
                player.setPositionAndUpdate(destination.x, y, destination.z);
                return true;
            }
        }
        return false;
    }

    private static void tryRideLookTarget(EntityPlayerMP player) {
        if (player.isRiding()) {
            player.dismountRidingEntity();
            return;
        }
        Vec3d eye = player.getPositionEyes(1.0F);
        Vec3d look = player.getLookVec();
        AxisAlignedBB box = player.getEntityBoundingBox().grow(8.0);
        EntityLivingBase best = null;
        double bestDist = 64.0;
        for (EntityLivingBase e : player.world.getEntitiesWithinAABB(EntityLivingBase.class, box)) {
            if (e instanceof EntityPlayer || !e.isEntityAlive()) continue;
            double d = e.getDistanceSq(player);
            if (d < bestDist && e.getPositionEyes(1.0F).subtract(eye).normalize().dotProduct(look) > 0.82
                    && player.canEntityBeSeen(e)) {
                bestDist = d;
                best = e;
            }
        }
        if (best != null) {
            player.startRiding(best, true);
        }
    }

}
