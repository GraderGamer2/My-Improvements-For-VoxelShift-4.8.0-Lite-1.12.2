package com.darkhunter.voxelshift.morph;

import com.darkhunter.voxelshift.VoxelShiftMod;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityFlying;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.boss.EntityDragon;
import net.minecraft.entity.boss.EntityWither;
import net.minecraft.entity.monster.EntityElderGuardian;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.passive.EntityWaterMob;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

import java.util.Comparator;
import java.util.List;

public final class MorphTraits {
    public static final int MAX_SKILL_COOLDOWN = 90;
    public static final float BABY_FALLBACK_SCALE = 0.55F;

    private static final WorldProfileCache<World, ResourceLocation, Profile> CACHE =
            new WorldProfileCache<>(MorphTraits::sample);
    private static List<ResourceLocation> catalog = List.of();

    public enum Category { HOSTILE, PASSIVE, BOSS }

    public record Profile(Category category, boolean canFly, boolean waterBreathing, boolean fireImmune,
                          boolean noFallDamage, boolean wallClimb, boolean bouncyHop, boolean sunlightBurn,
                          double maxHealth, double speedMult, double attackBonus, double armorBonus, float stepHeight,
                          float width, float height, float babyWidth, float babyHeight, boolean nativeBaby,
                          MorphSkill skill) {
        float width(boolean baby) {
            return baby ? babyWidth : width;
        }

        float height(boolean baby) {
            return baby ? babyHeight : height;
        }
    }

    public static void initializeCatalog() {
        catalog = EntityList.getEntityNameList().stream()
                .filter(MorphTraits::isSupported)
                .sorted(Comparator.comparing(ResourceLocation::getPath).thenComparing(ResourceLocation::getNamespace))
                .toList();
    }

    public static List<ResourceLocation> catalog() {
        return catalog;
    }

    public static boolean isSupported(ResourceLocation id) {
        if (id == null || "minecraft:armor_stand".equals(id.toString())) {
            return false;
        }
        Class<? extends Entity> type = EntityList.getClass(id);
        return type != null && EntityLivingBase.class.isAssignableFrom(type);
    }

    public static Category category(ResourceLocation id) {
        Class<? extends Entity> type = EntityList.getClass(id);
        if (type == null) return Category.PASSIVE;
        if (EntityDragon.class.isAssignableFrom(type) || EntityWither.class.isAssignableFrom(type)
                || EntityElderGuardian.class.isAssignableFrom(type)) {
            return Category.BOSS;
        }
        return IMob.class.isAssignableFrom(type) ? Category.HOSTILE : Category.PASSIVE;
    }

    public static String prettyName(ResourceLocation id) {
        if (id == null) {
            return "Human";
        }
        var label = new StringBuilder();
        for (String part : id.getPath().split("_+")) {
            if (!part.isEmpty()) {
                if (!label.isEmpty()) {
                    label.append(' ');
                }
                label.append(Character.toUpperCase(part.charAt(0))).append(part, 1, part.length());
            }
        }
        return label.isEmpty() ? id.getPath() : label.toString();
    }

    public static Profile of(ResourceLocation id, World world) {
        return id == null || world == null ? null : CACHE.get(world, id);
    }

    public static void unload(World world) {
        CACHE.unload(world);
    }

    public static void setBaby(EntityLivingBase entity, boolean baby) {
        if (entity.isChild() != baby) {
            switch (entity) {
                case EntityAgeable mob -> mob.setGrowingAge(baby ? -24000 : 0);
                case EntityZombie zombie -> zombie.setChild(baby);
                default -> { }
            }
        }
    }

    private static Profile sample(World world, ResourceLocation id) {
        if (!isSupported(id)) {
            return null;
        }
        try {
            if (EntityList.createEntityByIDFromName(id, world) instanceof EntityLivingBase entity) {
                return profile(id, entity);
            }
        } catch (RuntimeException | LinkageError | AssertionError failure) {
            VoxelShiftMod.LOG.warn("Unable to sample VoxelShift form {} in dimension {}", id,
                    world.provider.getDimension(), failure);
        }
        return null;
    }

    private static float dimension(float value, float fallback) {
        return Float.isFinite(value) && value > 0.0F ? value : fallback;
    }

    private static Profile profile(ResourceLocation id, EntityLivingBase sample) {
        String p = "minecraft".equals(id.getNamespace()) ? id.getPath() : "";
        setBaby(sample, false);
        double hp = Math.max(2.0, dimension(sample.getMaxHealth(), 20.0F));
        float width = dimension(sample.width, 0.6F);
        float height = dimension(sample.height, 1.8F);
        boolean fire = sample.isImmuneToFire();
        setBaby(sample, true);
        boolean nativeBaby = sample.isChild();
        float babyWidth = sample.width == width ? width * BABY_FALLBACK_SCALE
                : dimension(sample.width, width * BABY_FALLBACK_SCALE);
        float babyHeight = sample.height == height ? height * BABY_FALLBACK_SCALE
                : dimension(sample.height, height * BABY_FALLBACK_SCALE);
        boolean fly = "bat".equals(p) || "blaze".equals(p) || "ender_dragon".equals(p)
                || "ghast".equals(p) || "parrot".equals(p) || "vex".equals(p) || "wither".equals(p);
        boolean aqua = sample instanceof EntityWaterMob || "squid".equals(p)
                || "guardian".equals(p) || "elder_guardian".equals(p);
        fire = fire || "blaze".equals(p) || "ghast".equals(p) || "magma_cube".equals(p)
                || "wither".equals(p) || "wither_skeleton".equals(p) || "zombie_pigman".equals(p);
        boolean noFall = fly || "ocelot".equals(p) || "chicken".equals(p) || "villager_golem".equals(p)
                || "snowman".equals(p) || "slime".equals(p) || "magma_cube".equals(p) || "shulker".equals(p);
        boolean climb = "spider".equals(p) || "cave_spider".equals(p);
        boolean hop = "slime".equals(p) || "magma_cube".equals(p) || "rabbit".equals(p);
        boolean sun = "zombie".equals(p) || "skeleton".equals(p) || "stray".equals(p) || "zombie_villager".equals(p);

        double spd = 1.0;
        if ("horse".equals(p) || "ocelot".equals(p) || "wolf".equals(p)) spd = 1.25;
        else if (climb || "enderman".equals(p)) spd = 1.15;
        else if ("villager_golem".equals(p)) spd = 0.85;

        double dmg = 0.0;
        double arm = 0.0;
        float step = 0.6F;
        if ("villager_golem".equals(p)) { dmg = 12.0; arm = 6.0; step = 1.0F; }
        else if ("ender_dragon".equals(p) || "wither".equals(p)) { dmg = 10.0; arm = 6.0; step = 1.2F; }
        else if ("wither_skeleton".equals(p)) { dmg = 6.0; arm = 2.0; }
        else if ("horse".equals(p) || "donkey".equals(p) || "mule".equals(p)) { step = 1.1F; }

        var skill = MorphSkill.forForm(id, aqua, fly || sample instanceof EntityFlying, climb,
                hop, width >= 1.2F || hp >= 40.0, sample instanceof IMob);

        return new Profile(category(id), fly, aqua, fire, noFall, climb, hop, sun, hp, spd, dmg, arm, step,
                width, height, babyWidth, babyHeight, nativeBaby, skill);
    }
}
