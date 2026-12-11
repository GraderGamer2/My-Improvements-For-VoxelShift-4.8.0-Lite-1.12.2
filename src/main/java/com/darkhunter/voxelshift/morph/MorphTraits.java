package com.darkhunter.voxelshift.morph;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.IMob;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class MorphTraits {
    public enum Category { HOSTILE, PASSIVE, BOSS }

    public static final class Profile {
        public final Category category;
        public final boolean canFly;
        public final boolean waterBreathing;
        public final boolean fireImmune;
        public final boolean noFallDamage;
        public final boolean wallClimb;
        public final boolean bouncyHop;
        public final boolean sunlightBurn;
        public final double maxHealth;
        public final double speedMult;
        public final double attackBonus;
        public final double armorBonus;
        public final float stepHeight;
        public final float width;
        public final float height;
        public final String skillName;
        public final int skillCooldown;

        public Profile(Category category, boolean canFly, boolean waterBreathing, boolean fireImmune,
                       boolean noFallDamage, boolean wallClimb, boolean bouncyHop, boolean sunlightBurn,
                       double maxHealth, double speedMult, double attackBonus, double armorBonus,
                       float stepHeight, float width, float height, String skillName, int skillCooldown) {
            this.category = category;
            this.canFly = canFly;
            this.waterBreathing = waterBreathing;
            this.fireImmune = fireImmune;
            this.noFallDamage = noFallDamage;
            this.wallClimb = wallClimb;
            this.bouncyHop = bouncyHop;
            this.sunlightBurn = sunlightBurn;
            this.maxHealth = maxHealth;
            this.speedMult = speedMult;
            this.attackBonus = attackBonus;
            this.armorBonus = armorBonus;
            this.stepHeight = stepHeight;
            this.width = width;
            this.height = height;
            this.skillName = skillName;
            this.skillCooldown = skillCooldown;
        }
    }

    public static List<ResourceLocation> getAllLivingEntities(World world) {
        List<ResourceLocation> list = new ArrayList<ResourceLocation>();
        for (ResourceLocation id : EntityList.getEntityNameList()) {
            if (id == null) continue;
            Class<? extends Entity> cls = EntityList.getClass(id);
            if (cls != null && EntityLivingBase.class.isAssignableFrom(cls)) {
                String p = id.getPath();
                if ("armor_stand".equals(p)) continue;
                list.add(id);
            }
        }
        list.sort(Comparator.comparing(ResourceLocation::getPath));
        return list;
    }

    public static String prettyName(ResourceLocation id) {
        if (id == null) return "Human";
        String raw = id.getPath().replace('_', ' ');
        StringBuilder sb = new StringBuilder();
        for (String part : raw.split(" ")) {
            if (part.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return sb.toString();
    }

    public static Profile of(ResourceLocation id, World world) {
        if (id == null) {
            return new Profile(Category.PASSIVE, false, false, false, false, false, false, false,
                    20.0, 1.0, 0.0, 0.0, 0.6F, 0.6F, 1.8F, "", 0);
        }
        String p = id.getPath();
        double hp = 20.0;
        float w = 0.6F;
        float h = 1.8F;
        boolean fire = false;
        boolean hostile = false;
        if (world != null) {
            try {
                Entity sample = EntityList.createEntityByIDFromName(id, world);
                if (sample instanceof EntityLivingBase) {
                    EntityLivingBase lv = (EntityLivingBase) sample;
                    hp = Math.max(2.0, lv.getMaxHealth());
                    w = Math.max(0.25F, lv.width);
                    h = Math.max(0.25F, lv.height);
                    fire = lv.isImmuneToFire();
                    hostile = (lv instanceof IMob);
                }
            } catch (Throwable ignored) {
            }
        }
        boolean boss = "ender_dragon".equals(p) || "wither".equals(p) || "elder_guardian".equals(p) || hp >= 100.0;
        Category cat = boss ? Category.BOSS : (hostile ? Category.HOSTILE : Category.PASSIVE);
        boolean fly = "bat".equals(p) || "blaze".equals(p) || "ender_dragon".equals(p)
                || "ghast".equals(p) || "parrot".equals(p) || "vex".equals(p) || "wither".equals(p);
        boolean aqua = "squid".equals(p) || "guardian".equals(p) || "elder_guardian".equals(p);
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

        String skill = "Creature Surge";
        int cd = 40;
        if ("enderman".equals(p)) { skill = "Ender Blink"; cd = 30; }
        else if ("creeper".equals(p)) { skill = "Creeper Blast"; cd = 90; }
        else if ("blaze".equals(p)) { skill = "Fireball Volley"; cd = 25; }
        else if ("ghast".equals(p)) { skill = "Ghast Fireball"; cd = 45; }
        else if ("wither".equals(p)) { skill = "Wither Skull"; cd = 25; }
        else if ("ender_dragon".equals(p)) { skill = "Dragon Breath"; cd = 45; }
        else if ("skeleton".equals(p) || "stray".equals(p) || "illusion_illager".equals(p)) { skill = "Arrow Shot"; cd = 20; }
        else if ("snowman".equals(p)) { skill = "Snowball Burst"; cd = 12; }
        else if ("villager_golem".equals(p)) { skill = "Seismic Slam"; cd = 60; }
        else if ("spider".equals(p) || "cave_spider".equals(p)) { skill = "Predator Leap"; cd = 35; }
        else if (hop) { skill = "Mega Bounce"; cd = 30; }

        return new Profile(cat, fly, aqua, fire, noFall, climb, hop, sun, hp, spd, dmg, arm, step, w, h, skill, cd);
    }
}
